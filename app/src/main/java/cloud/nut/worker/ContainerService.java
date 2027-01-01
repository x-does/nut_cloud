package cloud.nut.worker;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import org.json.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import static java.nio.charset.StandardCharsets.UTF_8;

public final class ContainerService extends Service {
    static final String WEB="BusyBox web", TOOLS="Workspace";
    static final Map<String,Job> jobs=new ConcurrentHashMap<>();
    static final class Job {
        volatile String state="Starting", log="";
        volatile Process process;
        volatile long started, memoryKiB;
        boolean running() {
            Process p=process;
            return started!=0 && active && !cancelled && p!=null && p.isAlive();
        }
        volatile boolean active=true, cancelled;
        void stop() {
            cancelled=true;
            Process p=process;
            if (p!=null && p.isAlive()) p.destroy();
        }
        void run(Process p,String status) throws Exception {
            process=p;
            state=status;
            if (status.startsWith("Running")) started=android.os.SystemClock.elapsedRealtime();
            try {
                if (cancelled) throw new InterruptedException();
                p.getOutputStream().close();
                try (Reader in=new InputStreamReader(p.getInputStream(),UTF_8)) {
                    char[] buf=new char[2048];
                    for (int n;(n=in.read(buf))!=-1;) {
                        String next=log+new String(buf,0,n);
                        log=next.substring(Math.max(0,next.length()-8000));
                    }
                }
                int code=p.waitFor();
                if (cancelled) throw new InterruptedException();
                if (code!=0) throw new IOException("Exit "+code+" · see output");
            } finally {
                if (p.isAlive()) p.destroy();
                process=null;
            }
        }
    }
    static File index(Context c) { return new File(c.getFilesDir(),"debian/var/lib/nut-images"); }
    static File site(Context c) { return new File(c.getFilesDir(),"site/index.html"); }
    static final String WELCOME="<h1>Nut Cloud</h1><p>Served by BusyBox on Android.</p>";
    private final Set<Job> active=new HashSet<>();
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("containers","Local containers",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
        startForeground(2,new Notification.Builder(this,"containers").setContentTitle("Nut Cloud")
            .setSmallIcon(R.drawable.nut).setContentText("Local workloads active · tap to manage").setContentIntent(open).build());
        String name=intent.getStringExtra("name"), action=intent.getAction();
        Job old=jobs.get(name);
        if (old!=null && old.active) return START_NOT_STICKY;
        Job job=new Job();
        active.add(job);
        jobs.put(name,job);
        new Thread(() -> {
            try {
                Linux linux=new Linux(this);
                if (name.equals(WEB)) web(linux,job,action.equals("lan"));
                else if (name.equals(TOOLS)) {
                    String script=intent.getStringExtra("script");
                    job.run(linux.start(script,action.equals("admin")),"Running");
                } else image(linux,job,name,action.equals("pull"));
                job.state=action.equals("pull")?"Installed":"Exited · 0";
            } catch (Exception e) { job.state="Failed · "+e.getMessage(); }
            finally {
                if (job.cancelled) job.state="Stopped";
                job.active=false;
                new Handler(getMainLooper()).post(() -> {
                    active.remove(job);
                    if (active.isEmpty()) stopSelf();
                });
            }
        },"nut-container").start();
        return START_NOT_STICKY;
    }
    @Override public void onDestroy() {
        for (Job job:active) job.stop();
        super.onDestroy();
    }
    private void web(Linux linux,Job job,boolean lan) throws Exception {
        File root=new File(getFilesDir(),"web");
        linux.unpack(root,"web-");
        File page=site(this);
        page.getParentFile().mkdirs();
        if (!page.exists()) Files.write(page.toPath(),WELCOME.getBytes(UTF_8));
        List<String> cmd=linux.command(root,"0:0","/");
        String address=(lan?"0.0.0.0":"127.0.0.1")+":8080";
        Collections.addAll(cmd,"-b",page.getParent()+":/www","/bin/busybox","httpd","-f","-p",address,"-h","/www");
        job.run(linux.launch(cmd,root,Collections.singletonMap("PATH","/bin")),"Running · "+address);
    }
    private void image(Linux linux,Job job,String name,boolean pull) throws Exception {
        String key=UUID.nameUUIDFromBytes(name.getBytes(UTF_8)).toString();
        File dir=new File(index(this),key), root=new File(dir,"root");
        if (!dir.exists()) {
            job.state="Preparing download";
            synchronized (Linux.class) {
                linux.prepare();
                if (!new File(linux.root,"usr/bin/python3").exists() || !new File(linux.root,"usr/bin/curl").exists()) {
                    job.run(linux.start("apt-get update -o APT::Update::Error-Mode=any; apt-get install -y --no-install-recommends python3 curl ca-certificates",true),"Installing downloader");
                }
            }
            String arch=Build.SUPPORTED_ABIS[0].equals("arm64-v8a")?"arm64":"amd64";
            String installer=Linux.asset(this,"oci.py");
            job.run(linux.start("exec python3 -I -u -c \"$@\"",true,installer,name,arch,"/var/lib/nut-images/"+key),"Pulling · linux/"+arch);
        }
        if (pull || job.cancelled) return;
        JSONObject config=new JSONObject(new String(Files.readAllBytes(new File(dir,"config.json").toPath()),UTF_8));
        String user=config.optString("User",""), cwd=config.optString("WorkingDir","");
        if (user.isEmpty() || user.equals("root")) user="0:0";
        if (user.matches("[0-9]+")) user+=":0";
        if (!user.matches("[0-9]+:[0-9]+")) throw new IOException("Image requires a named user");
        List<String> cmd=linux.command(root,user,cwd.isEmpty()?"/":cwd);
        for (String file:new String[]{"hosts","resolv.conf"}) Collections.addAll(cmd,"-b",linux.root+"/etc/"+file+":/etc/"+file);
        Map<String,String> env=new HashMap<>();
        env.put("PATH","/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin");
        JSONArray vars=config.optJSONArray("Env");
        if (vars!=null) for (int i=0;i<vars.length();i++) {
            String[] pair=vars.getString(i).split("=",2);
            if (pair.length==2 && !pair[0].equals("ENV") && !pair[0].startsWith("PROOT_") && !pair[0].startsWith("LD_")) env.put(pair[0],pair[1]);
        }
        int first=cmd.size();
        for (String field:new String[]{"Entrypoint","Cmd"}) {
            JSONArray args=config.optJSONArray(field);
            if (args!=null) for (int i=0;i<args.length();i++) cmd.add(args.getString(i));
        }
        if (cmd.size()==first || cmd.get(first).startsWith("-")) throw new IOException("No usable default command");
        JSONObject ports=config.optJSONObject("ExposedPorts");
        List<String> declared=new ArrayList<>();
        if (ports!=null) for (Iterator<String> it=ports.keys();it.hasNext() && declared.size()<12;) {
            String port=it.next();
            if (port.matches("[0-9]{1,5}/(tcp|udp|sctp)")) declared.add(port);
        }
        job.run(linux.launch(cmd,root,env),"Running · "+(declared.isEmpty()?"No declared ports":"Declared ports: "+String.join(", ",declared)));
    }
}
