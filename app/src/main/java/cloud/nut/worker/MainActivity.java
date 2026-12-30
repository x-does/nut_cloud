package cloud.nut.worker;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class MainActivity extends Activity {
    static final String VPN="com.tailscale.ipn";
    TextView sessions, console;
    EditText image;
    final Set<String> installedImages=new TreeSet<>();
    static final int INK = 0xff122e29, MUTE = 0xff48645c, LIME = 0xffc7ff84;
    LinearLayout page;
    Button vpn, start, stop, openT3, pairing, copyToken;
    boolean requestingToken;
    TextView progress, logs, storage;
    ProgressBar bar;
    LinearLayout remote;
    final Handler handler = new Handler(Looper.getMainLooper());
    final Runnable refresh = new Runnable() {
        public void run() {
            progress.setText(WorkerService.status);
            storage.setText(Build.MODEL+" · "+Build.SUPPORTED_ABIS[0]+" · "+Linux.space(getFilesDir().getUsableSpace())+" free");
            bar.setVisibility(WorkerService.running && !WorkerService.ready ? View.VISIBLE : View.GONE);
            start.setText(new File(getFilesDir(),"debian/.nut-ready-3").exists()?"Start worker":WorkerService.status.startsWith("Setup stopped")?"Retry setup":"Set up & start worker");
            remote.setVisibility(WorkerService.running && WorkerService.remoteLink.isEmpty()?View.GONE:View.VISIBLE);
            start.setVisibility(WorkerService.running ? View.GONE : View.VISIBLE);
            stop.setVisibility(WorkerService.running ? View.VISIBLE : View.GONE);
            openT3.setVisibility(WorkerService.ready ? View.VISIBLE : View.GONE);
            copyToken.setVisibility(WorkerService.ready ? View.VISIBLE : View.GONE);
            pairing.setVisibility(WorkerService.remoteLink.isEmpty() ? View.GONE : View.VISIBLE);
            if (WorkerService.ready && WorkerService.openWhenReady && hasWindowFocus()) {
                WorkerService.openWhenReady=false;
                openT3.performClick();
            }
            if (logs.getVisibility()==View.VISIBLE && !logs.getText().toString().equals(WorkerService.output)) {
                logs.setText(WorkerService.output);
                logs.post(() -> { if (logs.getLayout()!=null) logs.scrollTo(0,Math.max(0,logs.getLayout().getHeight()-logs.getHeight()+dp(12))); });
            }
            updateJobs();
            handler.postDelayed(this,500);
        }
    };
    SharedPreferences prefs;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getPreferences(MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xfff0f5f0);
        scroll.setOnApplyWindowInsetsListener((v,i) -> {
            v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(),
                    i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
            return i;
        });
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        page = column();
        scroll.addView(page);
        setContentView(scroll);
        LinearLayout header = card(INK);
        label(header,"NUT CLOUD     /     04",13,LIME,true);
        label(header,"Agents & servers",30,Color.WHITE,true);
        storage=label(header,"",14,Color.WHITE,false);
        progress = label(header,"Ready for setup",16,LIME,true);
        bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true); bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(LIME));
        header.addView(bar,new LinearLayout.LayoutParams(-1,dp(14)));
        label(header,"Install Debian, OpenCode, Codex, Claude Code and T3 Code. Use Wi-Fi. First setup needs 3 GiB free; 4 GiB recommended. T3 opens in your browser when ready for sign-in.",15,Color.WHITE,false);
        start = button(header,"Set up & start worker",v -> launchWorker(false));
        start.setBackground(shape(LIME)); start.setTextColor(INK);
        openT3 = button(header,"Open T3 Code",v -> requestToken(true));
        openT3.setBackground(shape(LIME)); openT3.setTextColor(INK);
        copyToken=button(header,"Copy new pairing token",v -> requestToken(false));
        copyToken.setBackground(shape(0xff35554a));
        stop = button(header,"Stop worker",v -> stopService(new Intent(this,WorkerService.class)));
        stop.setBackground(shape(0xff35554a));
        CheckBox details = new CheckBox(this); details.setText("Show setup details"); details.setTextColor(Color.WHITE); header.addView(details);
        logs = label(header,"",12,Color.WHITE,false); logs.setTextIsSelectable(true); logs.setTypeface(Typeface.MONOSPACE);
        logs.setMaxLines(10); logs.setMovementMethod(new android.text.method.ScrollingMovementMethod());
        logs.setVisibility(View.GONE);
        details.setOnCheckedChangeListener((b,on) -> logs.setVisibility(on?View.VISIBLE:View.GONE));
        remote = card(Color.WHITE);
        label(remote,"Connect another device",20,INK,true);
        label(remote,"Choose LAN instead of local setup to pair another device. The link works once for five minutes. Restart for a new link.",15,MUTE,false);
        pairing=button(remote,"Show pairing code",v -> {
            TextView link=new TextView(this); link.setTextIsSelectable(true); link.setText(WorkerService.remoteLink); link.setPadding(dp(20),dp(12),dp(20),dp(12));
            LinearLayout content=column();
            if (!WorkerService.qr.isEmpty()) {
                ImageView image=new ImageView(this);
                image.setImageBitmap(pairingCode(WorkerService.qr));
                image.setAdjustViewBounds(true);
                content.addView(image,new LinearLayout.LayoutParams(-1,-2));
            }
            content.addView(link);
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Private · grants access").setView(content).setPositiveButton("Close",null).create();
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); dialog.show();
        });
        button(remote,"Start with LAN pairing",v -> new AlertDialog.Builder(this).setTitle("Enable LAN access?")
            .setMessage("This exposes T3 on Wi-Fi. Use a trusted network and keep pairing links private.")
            .setPositiveButton("Start",(d,w) -> launchWorker(true)).setNegativeButton("Cancel",null).show());
        containers();
        LinearLayout work=card(Color.WHITE);
        label(work,"Debian workspace",22,INK,true);
        label(work,"After worker setup, check your tools or run a command in ~/workspace. For interactive agents, use T3’s terminal.",15,MUTE,false);
        button(work,"Check tools",v -> workspace("for tool in t3 opencode codex claude git node docker; do echo $tool; timeout 60 $tool --version || true; done"));
        EditText command=new EditText(this);
        command.setHint("Linux command, e.g. ls -la"); work.addView(command);
        button(work,"Run command",v -> workspace(command.getText().toString()));
        button(work,"Install Docker CLI for remote hosts",v -> {
            if (WorkerService.running) { message("Stop the worker before changing packages."); return; }
            dispatch(ContainerService.TOOLS,"admin","apt-get update -o APT::Update::Error-Mode=any; apt-get install -y --no-install-recommends docker-cli; docker --version");
        });
        button(work,"Repair coding tools",v -> {
            if (WorkerService.running) { message("Stop the worker first."); return; }
            new AlertDialog.Builder(this).setTitle("Reinstall all four tools?").setMessage("This downloads the pinned versions again and restarts T3. Projects stay in place.")
                .setPositiveButton("Repair",(d,w) -> startForegroundService(new Intent(this,WorkerService.class).putExtra("repair",true)))
                .setNegativeButton("Cancel",null).show();
        });
        console=label(work,"",14,INK,false); console.setTextIsSelectable(true);
        button(work,"Stop command",v -> stopJob(ContainerService.TOOLS));
        LinearLayout network = card(Color.WHITE);
        label(network,"Private network",21,INK,true);
        label(network,"Connect Tailscale on Android for access to private hosts. Docker needs a separate engine over SSH.",15,MUTE,false);
        vpn = button(network,"Tailscale",v -> open(VPN,"https://tailscale.com/download/android"));
    }

    // T3 prints two rows per terminal character. Preserve its one-time grant without a web QR service.
    Bitmap pairingCode(String block) {
        String[] rows=block.split("\n");
        int width=0;
        for (String line:rows) width=Math.max(width,line.length());
        int size=Math.max(width,rows.length*2)+8;
        Bitmap code=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        code.eraseColor(Color.WHITE);
        for (int y=0;y<rows.length;y++) for (int x=0;x<rows[y].length();x++) {
            char c=rows[y].charAt(x);
            if (c=='█'||c=='▀') code.setPixel(x+4,y*2+4,Color.BLACK);
            if (c=='█'||c=='▄') code.setPixel(x+4,y*2+5,Color.BLACK);
        }
        return Bitmap.createScaledBitmap(code,size*10,size*10,false);
    }

    @Override protected void onResume() {
        super.onResume();
        handler.post(refresh);
        vpn.setText(installed(VPN) ? "Open Tailscale" : "Get Tailscale");
    }

    private void requestToken(boolean open) {
        if (requestingToken || !WorkerService.ready) return;
        String initial=WorkerService.localLink;
        if (open && !initial.isEmpty() && SystemClock.elapsedRealtime()<WorkerService.localExpiry) {
            WorkerService.localLink="";
            deliverToken(initial,true);
            return;
        }
        requestingToken=true;
        openT3.setEnabled(false); copyToken.setEnabled(false);
        openT3.setText("Getting pairing token…");
        new Thread(() -> {
            String result="";
            try {
                Linux linux=new Linux(getApplicationContext());
                result=Pairing.fresh(linux.start("export PATH=$HOME/.local/bin:$PATH; cd ~/workspace; exec timeout -k 2 45 t3 pair --ttl 5m",false));
            } catch (IOException | InterruptedException ignored) { /* never log pairing output */ }
            String link=result;
            runOnUiThread(() -> {
                requestingToken=false;
                if (isDestroyed() || isFinishing()) return;
                openT3.setEnabled(true); copyToken.setEnabled(true); openT3.setText("Open T3 Code");
                if (WorkerService.ready && hasWindowFocus()) deliverToken(link,open);
            });
        },"nut-pair").start();
    }

    private void deliverToken(String link,boolean open) {
        String url=Pairing.localUrl(link);
        if (url.isEmpty()) { message("Could not get a new token. Retry or restart the worker."); return; }
        String token=Uri.decode(url.substring(url.indexOf("#token=")+7));
        ClipData clip=ClipData.newPlainText("T3 pairing token",token);
        PersistableBundle extras=new PersistableBundle();
        extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
        clip.getDescription().setExtras(extras);
        try {
            getSystemService(ClipboardManager.class).setPrimaryClip(clip);
            message(open ? "Token copied. Paste if T3 asks." : "New token copied · use within 5 minutes");
        } catch (SecurityException e) { message("Clipboard unavailable."); }
        if (open) {
            try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))); }
            catch (ActivityNotFoundException e) { message("Install a browser to open T3 Code."); }
        }
    }

    @Override protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
    void launchWorker(boolean lan) {
        if (WorkerService.running) { message("Stop the current worker first."); return; }
        startForegroundService(new Intent(this,WorkerService.class).putExtra("lan",lan));
    }

    boolean installed(String pkg) { return getPackageManager().getLaunchIntentForPackage(pkg) != null; }
    void open(String pkg,String url) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        try { startActivity(launch != null ? launch : new Intent(Intent.ACTION_VIEW,Uri.parse(url))); }
        catch (ActivityNotFoundException e) { message("Open " + url + " in a browser."); }
    }

    void updateJobs() {
        StringBuilder text=new StringBuilder();
        Set<String> names=new LinkedHashSet<>();
        names.add(ContainerService.WEB);
        names.addAll(installedImages);
        names.addAll(ContainerService.jobs.keySet());
        for (String name:names) {
            ContainerService.Job job=ContainerService.jobs.get(name);
            String state=job==null ? "Installed · stopped" : job.state;
            if (job!=null && !job.log.isEmpty()) state+="\n"+job.log.trim();
            if (name.equals(ContainerService.TOOLS)) {
                if (!console.getText().toString().equals(state)) console.setText(state);
            } else text.append(name).append(" · ").append(state).append("\n");
        }
        if (!sessions.getText().toString().contentEquals(text)) sessions.setText(text);
    }

    void stopJob(String name) {
        ContainerService.Job job=ContainerService.jobs.get(name);
        if (job==null || !job.active) message("Already stopped");
        else job.stop();
    }

    void workspace(String script) {
        if (!script.trim().isEmpty()) dispatch(ContainerService.TOOLS,"command","export PATH=$HOME/.local/bin:$PATH; cd ~/workspace; "+script);
    }

    void dispatch(String name,String action,String script) {
        if (name.equals(ContainerService.TOOLS) && !new File(getFilesDir(),"debian/.nut-ready-3").exists()) {
            message("Finish worker setup first."); return;
        }
        ContainerService.Job job=ContainerService.jobs.get(name);
        if (job!=null && job.active) { message("Already active · stop it first"); return; }
        startForegroundService(new Intent(this,ContainerService.class).setAction(action).putExtra("name",name).putExtra("script",script));
    }

    void editSite() {
        File page=ContainerService.site(this);
        EditText html=new EditText(this);
        try { html.setText(page.exists()?new String(java.nio.file.Files.readAllBytes(page.toPath()),StandardCharsets.UTF_8):ContainerService.WELCOME); }
        catch (IOException e) { message(e.getMessage()); return; }
        new AlertDialog.Builder(this).setTitle("/www/index.html").setView(html).setPositiveButton("Save",(d,w) -> {
            try {
                page.getParentFile().mkdirs();
                java.nio.file.Files.write(page.toPath(),html.getText().toString().getBytes(StandardCharsets.UTF_8));
                message("Saved · reload the page");
            } catch (IOException e) { message(e.getMessage()); }
        }).setNegativeButton("Cancel",null).show();
    }

    void containers() {
        LinearLayout panel = card(Color.WHITE);
        label(panel,"Local containers",22,INK,true);
        label(panel,"BusyBox web server  ·  port 8080",16,MUTE,true);
        label(panel,"busybox:1.37.0-musl is bundled. Start locally or share on a trusted network.",15,MUTE,false);
        LinearLayout web=new LinearLayout(this); panel.addView(web);
        button(web,"Start web",v -> dispatch(ContainerService.WEB,"web",""));
        button(web,"Stop web",v -> stopJob(ContainerService.WEB));
        button(panel,"Open http://127.0.0.1:8080",v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("http://127.0.0.1:8080/"))); }
            catch (ActivityNotFoundException e) { message("Open http://127.0.0.1:8080 in a browser."); }
        });
        button(panel,"Edit /www/index.html",v -> editSite());
        button(panel,"Serve on LAN",v -> new AlertDialog.Builder(this).setTitle("Share on all interfaces?")
            .setMessage("Anyone on the network can read your site over unencrypted HTTP. Stop the local server first.")
            .setPositiveButton("Share",(d,w) -> dispatch(ContainerService.WEB,"lan","")).setNegativeButton("Cancel",null).show());
        label(panel,"\nDocker Hub images",19,INK,true);
        label(panel,"Public Linux images for this CPU. Pull saves a writable copy. Run uses its default command. Only use trusted images.",15,MUTE,false);
        image=new EditText(this); image.setSingleLine(true); image.setHint("repository/image:tag");
        image.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        image.setText(prefs.getString("image","hello-world:latest")); panel.addView(image);
        LinearLayout row=new LinearLayout(this); panel.addView(row);
        button(row,"Pull",v -> custom("pull"));
        button(row,"Run",v -> custom("run"));
        button(row,"Stop",v -> custom("stop"));
        button(panel,"Choose installed image",v -> {
            loadImages();
            if (installedImages.isEmpty()) { message("No custom images installed yet"); return; }
            String[] list=installedImages.toArray(new String[0]);
            new AlertDialog.Builder(this).setItems(list,(d,i) -> image.setText(list[i])).show();
        });
        label(panel,"\nContainers & output",18,INK,true);
        sessions=label(panel,"",14,INK,false); sessions.setTextIsSelectable(true);
        loadImages();
    }

    void loadImages() {
        File[] dirs=ContainerService.index(this).listFiles();
        if (dirs!=null) for (File dir:dirs) {
            if (dir.getName().endsWith(".tmp")) continue;
            try { installedImages.add(new String(java.nio.file.Files.readAllBytes(new File(dir,"image").toPath()),StandardCharsets.UTF_8)); }
            catch (IOException ignored) { /* incomplete install */ }
        }
    }

    void custom(String action) {
        String name=image.getText().toString().trim();
        if (name.length()>180 || !name.matches("[a-z0-9]+([._/-][a-z0-9]+)*:[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127}")) {
            image.setError("Use a tag, e.g. hello-world:latest"); return;
        }
        prefs.edit().putString("image",name).apply();
        if (action.equals("stop")) stopJob(name);
        else if (action.equals("pull")) dispatch(name,action,"");
        else new AlertDialog.Builder(this).setTitle("Run "+name+"?")
            .setMessage("Downloads if needed. This image shares Nut Cloud’s permissions, private data and network. It may open ports on Wi-Fi.")
            .setPositiveButton("Run",(d,w) -> dispatch(name,action,"")).setNegativeButton("Cancel",null).show();
    }

    void message(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }
    int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(dp(18),dp(18),dp(18),dp(18));
        return view;
    }
    GradientDrawable shape(int color) {
        GradientDrawable bg = new GradientDrawable(); bg.setColor(color); bg.setCornerRadius(dp(16)); return bg;
    }
    LinearLayout card(int color) {
        LinearLayout view = column(); view.setBackground(shape(color));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2); lp.bottomMargin=dp(14);
        page.addView(view,lp); return view;
    }
    TextView label(LinearLayout parent,String text,int size,int color,boolean bold) {
        TextView view = new TextView(this); view.setText(text); view.setTextSize(size); view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0,0,0,dp(8)); parent.addView(view); return view;
    }
    Button button(LinearLayout parent,String text,View.OnClickListener click) {
        Button btn = new Button(this); btn.setText(text); btn.setAllCaps(false); btn.setOnClickListener(click);
        btn.setBackground(shape(INK)); btn.setTextColor(Color.WHITE); btn.setMinHeight(dp(50));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(8);
        if(parent.getOrientation()==LinearLayout.HORIZONTAL) { lp.width=0; lp.weight=1; if(parent.getChildCount()>0) lp.leftMargin=dp(8); }
        parent.addView(btn,lp); return btn;
    }
}
