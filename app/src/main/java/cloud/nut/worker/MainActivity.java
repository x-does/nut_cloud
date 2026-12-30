package cloud.nut.worker;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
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
    static final String TERMUX = "com.termux", VPN = "com.tailscale.ipn";
    static final String PERMISSION = "com.termux.permission.RUN_COMMAND";
    static final String ENABLE = "mkdir -p ~/.termux && printf '\\nallow-external-apps=true\\n' >> ~/.termux/termux.properties && termux-reload-settings";
    static final int INK = 0xff122e29, MUTE = 0xff48645c, LIME = 0xffc7ff84;
    final Map<String,CheckBox> tools = new LinkedHashMap<>();
    LinearLayout page;
    TextView status;
    Button setup, vpn, start, stop, openT3, pairing, copyToken;
    boolean requestingToken;
    TextView progress, logs;
    ProgressBar bar;
    LinearLayout remote;
    final Handler handler = new Handler(Looper.getMainLooper());
    final Runnable refresh = new Runnable() {
        public void run() {
            progress.setText(WorkerService.status);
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
        label(header,"NUT CLOUD     /     03",13,LIME,true);
        label(header,"Agents & servers",30,Color.WHITE,true);
        long gb = Environment.getDataDirectory().getUsableSpace() / (1L << 30);
        label(header,Build.MODEL + "   ·   " + Build.SUPPORTED_ABIS[0] + "   ·   " + gb + " GB free",14,Color.WHITE,false);
        progress = label(header,"Ready for setup",16,LIME,true);
        bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true); bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(LIME));
        header.addView(bar,new LinearLayout.LayoutParams(-1,dp(14)));
        label(header,"Install Debian, OpenCode, Codex, Claude Code and T3 Code. Use Wi-Fi and allow several GB. T3 opens in your browser when ready for sign-in.",15,Color.WHITE,false);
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
        CheckBox advanced = new CheckBox(this); advanced.setText("Advanced · separate Termux workspace & OCI"); page.addView(advanced);
        LinearLayout main=page;
        page=new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); main.addView(page); page.setVisibility(View.GONE);
        advanced.setOnCheckedChangeListener((b,on) -> page.setVisibility(on?View.VISIBLE:View.GONE));
        LinearLayout legacy=card(INK);
        status = label(legacy,"",14,LIME,true);
        setup = button(legacy,"Connect Termux",v -> connect());
        setup.setBackground(shape(LIME)); setup.setTextColor(INK);
        containers();
        LinearLayout install = card(Color.WHITE);
        label(install,"Debian 13",22,INK,true);
        label(install,"Choose tools to install or repair. Unchecked tools stay installed. Allow several GB and keep Termux open.",15,MUTE,false);
        tool(install,"opencode","OpenCode",true);
        tool(install,"codex","Codex",true);
        tool(install,"claude","Claude Code",true);
        tool(install,"t3","T3 Code",true);
        tool(install,"docker","Docker CLI  ·  remote engine",false);
        button(install,"Install Linux & selected tools",v -> run("install"));
        LinearLayout work = card(Color.WHITE);
        label(work,"Workspace",22,INK,true);
        label(work,"Sign in from each agent’s terminal. Keep the T3 session open while working. Ctrl+C stops it.",15,MUTE,false);
        pair(work,"Linux shell","shell","Check tools","check");
        pair(work,"OpenCode","opencode","Codex","codex");
        pair(work,"Claude Code","claude","Local T3","serve");
        button(work,"Start T3 for remote access",v -> new AlertDialog.Builder(this)
            .setTitle("Allow network connections?")
            .setMessage("T3 will listen on the local network, including Wi-Fi. Use a trusted network only. Return here to pair, and keep the pairing link private.")
            .setPositiveButton("Start on LAN",(d,w) -> run("lan"))
            .setNegativeButton("Cancel",null).show());
        button(work,"Pair with running T3",v -> run("pair"));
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
        boolean installed = installed(TERMUX);
        boolean supported = Arrays.asList(Build.SUPPORTED_ABIS).contains("arm64-v8a") || Arrays.asList(Build.SUPPORTED_ABIS).contains("x86_64");
        status.setText(!supported ? "Requires 64-bit ARM or x86 Android" : !installed ? "Termux required" : granted() ? "Termux permission granted" : "Termux setup needed");
        setup.setText(!installed ? "Get Termux" : "Termux setup & permissions");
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
    boolean granted() { return checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED; }
    void open(String pkg,String url) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        try { startActivity(launch != null ? launch : new Intent(Intent.ACTION_VIEW,Uri.parse(url))); }
        catch (ActivityNotFoundException e) { message("Open " + url + " in a browser."); }
    }

    void connect() {
        if (!installed(TERMUX)) { open(TERMUX,"https://f-droid.org/packages/com.termux/"); return; }
        new AlertDialog.Builder(this).setTitle("Connect Termux")
            .setMessage("1. Copy the command and paste it once into a fresh Termux prompt. This enables external commands for apps with Termux permission. Only grant it to trusted apps.\n\n" + ENABLE + "\n\n2. Return here and grant permission. If denied, check Android Settings → Apps → Nut Cloud → Permissions.")
            .setPositiveButton("Copy & open",(d,w) -> {
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Termux setup",ENABLE));
                open(TERMUX,"https://f-droid.org/packages/com.termux/");
            }).setNegativeButton(granted()?"Done":"Grant permission",(d,w) -> {
                if (!granted()) requestPermissions(new String[]{PERMISSION},1);
            }).show();
    }

    void containers() {
        LinearLayout panel = card(Color.WHITE);
        label(panel,"Local containers",22,INK,true);
        label(panel,"BusyBox web server  ·  port 8080",16,MUTE,true);
        label(panel,"Starts on this phone. Keep Termux open for logs. Stop ends all sessions for this container, including its shell.",15,MUTE,false);
        pair(panel,"Start web","web","Stop web","stop-web");
        button(panel,"Open http://127.0.0.1:8080",v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("http://127.0.0.1:8080/"))); }
            catch (ActivityNotFoundException e) { message("Open http://127.0.0.1:8080 in a browser."); }
        });
        button(panel,"Edit /www in shell",v -> run("edit-web"));
        button(panel,"Serve on LAN",v -> confirmContainer("lan-web","", "This serves /www on all interfaces over unencrypted HTTP without a password. Stop the local server first. Only share public files on a trusted network."));
        label(panel,"\nOther OCI images",18,INK,true);
        label(panel,"Enter a public image with a tag. Starts its default command and reuses the same files on later runs.",15,MUTE,false);
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("repository/image:tag");
        input.setText(prefs.getString("image",""));
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        panel.addView(input);
        LinearLayout row = new LinearLayout(this);
        panel.addView(row,new LinearLayout.LayoutParams(-1,-2));
        button(row,"Pull & run",v -> customImage(input,true));
        button(row,"Stop image",v -> customImage(input,false));
        button(panel,"List containers & sessions",v -> run("status"));
    }

    void customImage(EditText field,boolean start) {
        String image = field.getText().toString().trim();
        if (image.length()>180 || !image.matches("[a-z0-9]+([._-][a-z0-9]+)*(/[a-z0-9]+([._-][a-z0-9]+)*)*:[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127}")) {
            field.setError("Use a tagged image, for example busybox:1.37.0-musl"); return;
        }
        if (start) confirmContainer("start",image,"Run " + image + "? Only run images you trust. PRoot shares Termux permissions and the phone’s network. The image may expose services to other devices.");
        else dispatch("containers.sh","stop",image);
    }

    void confirmContainer(String action,String image,String text) {
        new AlertDialog.Builder(this).setTitle("Start container?").setMessage(text)
            .setPositiveButton("Start",(d,w) -> {
                if (!image.isEmpty()) prefs.edit().putString("image",image).apply();
                dispatch("containers.sh",action,image);
            }).setNegativeButton("Cancel",null).show();
    }

    void run(String action) {
        boolean container = action.equals("web") || action.equals("stop-web") || action.equals("edit-web") || action.equals("status");
        dispatch(container ? "containers.sh" : "worker.sh",action,"");
    }

    void dispatch(String asset,String action,String image) {
        if (Build.SUPPORTED_64_BIT_ABIS.length == 0) { message("A 64-bit Android installation is required."); return; }
        if (!installed(TERMUX) || !granted()) { connect(); return; }
        try (BufferedReader in = new BufferedReader(new InputStreamReader(getAssets().open(asset), StandardCharsets.UTF_8))) {
            StringBuilder script = new StringBuilder();
            for (String line; (line=in.readLine())!=null;) script.append(line).append('\n');
            List<String> args = new ArrayList<>(Arrays.asList("-c",script.toString(),"nut",action));
            if (!image.isEmpty()) args.add(image);
            if (action.equals("install")) tools.forEach((key,box) -> { if(box.isChecked()) args.add(key); });
            Intent cmd = new Intent("com.termux.RUN_COMMAND").setClassName(TERMUX,"com.termux.app.RunCommandService")
                .putExtra("com.termux.RUN_COMMAND_PATH","/data/data/com.termux/files/usr/bin/bash")
                .putExtra("com.termux.RUN_COMMAND_ARGUMENTS",args.toArray(new String[0]))
                .putExtra("com.termux.RUN_COMMAND_WORKDIR","/data/data/com.termux/files/home")
                .putExtra("com.termux.RUN_COMMAND_BACKGROUND",false)
                .putExtra("com.termux.RUN_COMMAND_SESSION_ACTION","0");
            if (startService(cmd) == null) { message("Termux service unavailable. Check your Termux version."); return; }
            open(TERMUX,"https://f-droid.org/packages/com.termux/");
        } catch (IOException | RuntimeException e) { message("Could not start Termux: " + e.getMessage()); }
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
    void tool(LinearLayout parent,String key,String title,boolean initial) {
        CheckBox box = new CheckBox(this); box.setText(title); box.setTextColor(INK); box.setMinHeight(dp(48));
        box.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff337966));
        box.setChecked(prefs.getBoolean(key,initial));
        box.setOnCheckedChangeListener((b,on) -> prefs.edit().putBoolean(key,on).apply());
        tools.put(key,box); parent.addView(box);
    }
    Button button(LinearLayout parent,String text,View.OnClickListener click) {
        Button btn = new Button(this); btn.setText(text); btn.setAllCaps(false); btn.setOnClickListener(click);
        btn.setBackground(shape(INK)); btn.setTextColor(Color.WHITE); btn.setMinHeight(dp(50));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(8);
        if(parent.getOrientation()==LinearLayout.HORIZONTAL) { lp.width=0; lp.weight=1; if(parent.getChildCount()>0) lp.leftMargin=dp(8); }
        parent.addView(btn,lp); return btn;
    }
    void pair(LinearLayout parent,String a,String x,String b,String y) {
        LinearLayout row = new LinearLayout(this); parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        button(row,a,v -> run(x)); button(row,b,v -> run(y));
    }
}
