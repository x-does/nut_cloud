package cloud.nut.worker;

import android.app.*;
import android.content.*;
import android.os.IBinder;
import java.io.*;

public final class WorkerService extends Service {
    static volatile String status="Ready for setup", output="";
    static volatile boolean running, ready;
    static volatile String localLink="", remoteLink="";
    static volatile long localExpiry;
    static volatile boolean openWhenReady;
    static volatile String qr="";
    private volatile Process process;
    private Thread worker;
    private volatile boolean stopping;
    private Linux linux;
    static volatile Tailscale tailscale;
    private static final String CHANNEL="worker";
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if (worker!=null) return START_NOT_STICKY;
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Linux worker",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
        startForeground(1,new Notification.Builder(this,CHANNEL).setContentTitle("Nut Cloud")
            .setSmallIcon(R.drawable.nut).setContentText("Linux worker active · tap to manage").setContentIntent(open).build());
        linux=new Linux(getApplicationContext());
        Tailscale node=new Tailscale(linux);
        tailscale=node;
        running=true; ready=false; output=""; localLink=""; remoteLink="";
        boolean lan=intent.getBooleanExtra("lan",false);
        openWhenReady=!lan; qr="";
        worker=new Thread(() -> {
            try {
                status="1/4  ·  Preparing Debian";
                synchronized (Linux.class) {
                    if (!linux.root.exists()) linux.requireSpace(3072);
                    linux.prepare();
                    if (!new File(linux.root,".nut-packages-3").exists()) {
                        status="2/4  ·  Installing Linux packages";
                        linux.requireSpace(1024);
                        run("cat /etc/debian_version; rm -rf /var/lib/apt/lists/*; apt-get update -o APT::Update::Error-Mode=any; " +
                            "dpkg --configure -a; apt-get install -y --no-install-recommends ca-certificates git openssh-client curl ripgrep less nodejs npm passwd procps python3; " +
                            "id worker >/dev/null 2>&1 || useradd -u 1000 -m -s /bin/bash worker; apt-get clean; rm -rf /var/lib/apt/lists/*",true,false);
                        linux.write(".nut-packages-3","ok");
                    }
                }
                boolean repair=intent.getBooleanExtra("repair",false);
                if (repair || !new File(linux.root,".nut-ready-3").exists()) {
                    status="3/4  ·  Installing agents and T3 Code";
                    String guest=Linux.asset(this,"worker.sh");
                    for (String tool : new String[]{"t3","codex","opencode","claude"}) {
                        String marker=".nut-"+tool+"-3";
                        if (!repair && new File(linux.root,marker).exists()) continue;
                        status="3/4  ·  Installing "+tool;
                        linux.requireSpace(tool.equals("t3")?512:1024);
                        if (tool.equals("claude") || tool.equals("opencode")) run(Linux.asset(this,"native-agent.sh"),false,false,tool);
                        else run(guest,false,false,"install",tool);
                        linux.write(marker,"ok");
                    }
                    linux.write(".nut-ready-3","ok");
                }
                if (!new File(linux.root,"home/worker/.t3/runtime").exists()) linux.requireSpace(1024);
                status="4/4  ·  Installing Linux Tailscale";
                try { run(Linux.asset(this,"tailscale.sh"),false,false,"install"); }
                catch (IOException e) {
                    node.installed=false;
                    node.status="Tailscale install failed · restart worker to retry";
                    output+=node.status+"\n";
                }
                status="4/4  ·  Starting T3 Code";
                run("export PATH=$HOME/.local/bin:$PATH; cd ~/workspace; exec t3 serve --port 3773 "+(lan?"--lan":"--host 127.0.0.1"),false,true);
                status="T3 stopped";
            } catch (Exception e) {
                if (!stopping) status="Setup stopped · "+e.getMessage();
            } finally {
                node.stop();
                ready=false; running=false; localLink=""; remoteLink=""; qr=""; openWhenReady=false;
                if (stopping) status="Stopped";
                stopSelf();
            }
        },"nut-setup");
        worker.start();
        return START_NOT_STICKY;
    }
    private void run(String script,boolean admin,boolean server,String... args) throws Exception {
        if (stopping) throw new InterruptedException();
        Process p=linux.start(script,admin,args);
        process=p;
        if (stopping) { p.destroyForcibly(); throw new InterruptedException(); }
        p.getOutputStream().close();
        try (BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            for (String line; (line=r.readLine())!=null;) {
                if (server) {
                    String clean=line.replaceAll("\u001b\\[[0-9;]*m","").trim();
                    if (clean.startsWith("Pairing URL: ")) {
                        String url=clean.substring(13).trim();
                        if (url.matches("http://[a-zA-Z0-9.\\[\\]:_-]+:3773/pair#token=[^\\s]+")) {
                            // Reserve the LAN grant for the QR code. Local opens can mint their own.
                            localExpiry=android.os.SystemClock.elapsedRealtime()+240_000;
                            if (!script.endsWith("--lan")) localLink=Pairing.localUrl(url);
                            if (script.endsWith("--lan")) remoteLink=url;
                            status="T3 ready · sign in under Providers";
                            ready=true;
                        }
                    }
                    if (ready && !remoteLink.isEmpty() && line.matches("[ █▀▄]*[█▀▄][ █▀▄]*") && qr.length()<16000) qr+=line+"\n";
                    if (ready || clean.contains("Token:") || clean.contains("#token") || clean.contains("t3code://")) continue;
                }
                String log=output+line+"\n";
                output=log.substring(Math.max(0,log.length()-6000));
            }
        }
        int rc=p.waitFor();
        if (rc!=0) throw new IOException("exit "+rc+" · see details below");
    }
    @Override public void onDestroy() {
        stopping=true;
        if (tailscale!=null) tailscale.stop();
        if (worker!=null) worker.interrupt();
        Process p=process;
        if (p!=null && p.isAlive()) p.destroyForcibly();
        super.onDestroy();
    }
}
