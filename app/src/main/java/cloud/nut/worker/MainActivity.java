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
    Button setup, vpn;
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
        label(header,"NUT CLOUD     /     01",13,LIME,true);
        label(header,"Agent worker",30,Color.WHITE,true);
        long gb = Environment.getDataDirectory().getUsableSpace() / (1L << 30);
        label(header,Build.MODEL + "   ·   " + Build.SUPPORTED_ABIS[0] + "   ·   " + gb + " GB free",14,Color.WHITE,false);
        status = label(header,"",14,LIME,true);
        setup = button(header,"Connect Termux",v -> connect());
        setup.setBackground(shape(LIME)); setup.setTextColor(INK);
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

    @Override protected void onResume() {
        super.onResume();
        boolean installed = installed(TERMUX);
        boolean supported = Arrays.asList(Build.SUPPORTED_ABIS).contains("arm64-v8a") || Arrays.asList(Build.SUPPORTED_ABIS).contains("x86_64");
        status.setText(!supported ? "Requires 64-bit ARM or x86 Android" : !installed ? "Termux required" : granted() ? "Termux permission granted" : "Termux setup needed");
        setup.setText(!installed ? "Get Termux" : "Termux setup & permissions");
        vpn.setText(installed(VPN) ? "Open Tailscale" : "Get Tailscale");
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

    void run(String action) {
        if (Build.SUPPORTED_64_BIT_ABIS.length == 0) { message("A 64-bit Android installation is required."); return; }
        if (!installed(TERMUX) || !granted()) { connect(); return; }
        try (BufferedReader in = new BufferedReader(new InputStreamReader(getAssets().open("worker.sh"), StandardCharsets.UTF_8))) {
            StringBuilder script = new StringBuilder();
            for (String line; (line=in.readLine())!=null;) script.append(line).append('\n');
            List<String> args = new ArrayList<>(Arrays.asList("-c",script.toString(),"nut",action));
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
