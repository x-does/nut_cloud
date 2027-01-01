package cloud.nut.worker;

import android.content.Context;
import android.net.*;
import android.os.Build;
import android.system.Os;
import java.io.*;
import java.net.InetAddress;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

final class Linux {
    final Context ctx;
    final File root, libs;
    Linux(Context ctx) {
        this.ctx = ctx;
        root = new File(ctx.getFilesDir(), "debian");
        libs = new File(ctx.getApplicationInfo().nativeLibraryDir);
    }

    static String asset(Context ctx,String name) throws IOException {
        try (BufferedReader r=new BufferedReader(new InputStreamReader(ctx.getAssets().open(name)))) {
            StringBuilder buf=new StringBuilder();
            for (String line;(line=r.readLine())!=null;) buf.append(line).append('\n');
            return buf.toString();
        }
    }

    static String space(long bytes) {
        return String.format(Locale.US,"%.2f GiB",bytes/(double)(1L<<30));
    }

    void requireSpace(int mib) throws IOException {
        long free=ctx.getFilesDir().getUsableSpace(), need=(long)mib<<20;
        if (free<need) throw new IOException(space(free)+" free · need "+space(need)+" for this step. Free space and retry.");
    }

    void prepare() throws Exception {
        if (!root.exists()) requireSpace(768);
        unpack(root, "");
        ConnectivityManager manager = ctx.getSystemService(ConnectivityManager.class);
        LinkProperties net = manager.getLinkProperties(manager.getActiveNetwork());
        StringBuilder dns = new StringBuilder();
        if (net!=null) for (InetAddress addr : net.getDnsServers()) dns.append("nameserver ").append(addr.getHostAddress()).append('\n');
        if (dns.length()==0) throw new IOException("Connect to a network, then retry.");
        write("etc/resolv.conf",dns.toString());
        write("etc/hosts","127.0.0.1 localhost\n::1 localhost\n");
        write("etc/apt/apt.conf.d/99nut","APT::Sandbox::User \"root\";\nAcquire::Retries \"3\";\n");
        write("usr/sbin/policy-rc.d","#!/bin/sh\nexit 101\n");
        Os.chmod(new File(root,"usr/sbin/policy-rc.d").getPath(),0755);
    }

    void unpack(File root, String prefix) throws Exception {
        if (!root.exists()) {
            String abi = Build.SUPPORTED_ABIS[0];
            File stage = new File(ctx.getFilesDir(), prefix+"unpacking");
            if (stage.exists()) {
                try (var files = Files.walk(stage.toPath())) {
                    for (Path p : (Iterable<Path>)files.sorted(Comparator.reverseOrder())::iterator) Files.delete(p);
                }
            }
            stage.mkdirs();
            try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(ctx.getAssets().open(prefix+abi+".zip")))) {
                for (ZipEntry e; (e=zip.getNextEntry())!=null;) {
                    if (Thread.interrupted()) throw new InterruptedException();
                    File file = new File(stage,e.getName());
                    if (!file.getCanonicalPath().startsWith(stage.getCanonicalPath()+"/")) throw new IOException("Invalid runtime path");
                    if (e.isDirectory()) file.mkdirs();
                    else { file.getParentFile().mkdirs(); Files.copy(zip,file.toPath()); }
                }
            }
            for (String line : Files.readAllLines(new File(stage,".nut-exec").toPath())) Os.chmod(new File(stage,line).getPath(),0755);
            for (String line : Files.readAllLines(new File(stage,".nut-links").toPath())) {
                String[] pair=line.split("\t",2);
                Os.symlink(pair[1],new File(stage,pair[0]).getPath());
            }
            if (!stage.renameTo(root)) throw new IOException("Could not finish unpacking image");
        }
    }

    void write(String path,String text) throws IOException {
        File file=new File(root,path);
        Files.deleteIfExists(file.toPath());
        Files.write(file.toPath(),text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    Process start(String script, boolean admin, String... args) throws IOException {
        List<String> cmd = command(root,admin?"0:0":"1000:1000","/");
        Collections.addAll(cmd,
            "/usr/bin/env","-i","HOME="+(admin?"/root":"/home/worker"),"USER="+(admin?"root":"worker"),
            "LANG=C.UTF-8","TERM=dumb","NO_COLOR=1","DEBIAN_FRONTEND=noninteractive",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin","/bin/bash","-ec",script,"nut");
        Collections.addAll(cmd,args);
        return launch(cmd,root,Collections.emptyMap());
    }

    List<String> command(File root,String user,String cwd) {
        return new ArrayList<>(Arrays.asList(new File(libs,"libproot.so").getPath(),
            "--kill-on-exit","--link2symlink","--sysvipc","-L","-k","6.1.0","-i",user,"-r",root.getPath(),"-w",cwd,
            "-b","/dev","-b","/proc","-b","/sys","-b","/proc/self/fd:/dev/fd","-b","/dev/urandom:/dev/random"));
    }

    Process launch(List<String> cmd,File root,Map<String,String> vars) throws IOException {
        // PRoot may leave a tracee serving after Process.destroy(). Give each
        // launch its own session and report the group before running guest code.
        List<String> wrapper=new ArrayList<>(Arrays.asList("/system/bin/setsid","/system/bin/sh","-c",
            "echo $$; exec \"$@\"", "nut"));
        wrapper.addAll(cmd);
        ProcessBuilder pb = new ProcessBuilder(wrapper).directory(root).redirectErrorStream(true);
        Map<String,String> env=pb.environment();
        env.clear();
        env.putAll(vars);
        env.put("LD_LIBRARY_PATH",libs.getPath());
        env.put("PROOT_LOADER",new File(libs,"libloader.so").getPath());
        env.put("PROOT_TMP_DIR",ctx.getCacheDir().getPath());
        Process child=pb.start();
        try {
            InputStream in=child.getInputStream();
            StringBuilder first=new StringBuilder();
            for (int c;(c=in.read())!=-1 && c!='\n' && first.length()<12;) first.append((char)c);
            if (!first.toString().matches("[1-9][0-9]{0,8}")) throw new IOException("Could not create Linux session: "+first);
            return new Session(child,Integer.parseInt(first.toString()));
        } catch (IOException e) {
            child.destroyForcibly();
            throw e;
        }
    }

    // Android may restrict /proc. Sum resident pages only for this launch group.
    static long residentKiB(Process process) {
        if (!(process instanceof Session)) return 0;
        int group=((Session)process).group;
        File[] entries=new File("/proc").listFiles();
        if (entries==null) return 0;
        long total=0;
        for (File entry:entries) {
            if (!Character.isDigit(entry.getName().charAt(0))) continue;
            try (BufferedReader reader=new BufferedReader(new FileReader(new File(entry,"stat")))) {
                String stat=reader.readLine();
                if (stat==null) continue;
                String[] fields=stat.substring(stat.lastIndexOf(')')+2).split(" ");
                if (fields.length>=22 && Integer.parseInt(fields[2])==group)
                    total+=Long.parseLong(fields[21]);
            } catch (IOException | NumberFormatException ignored) { /* exited or inaccessible */ }
        }
        return total*(Os.sysconf(android.system.OsConstants._SC_PAGESIZE)/1024);
    }

    private static final class Session extends Process {
        final Process child;
        final int group;
        Session(Process child,int group) { this.child=child; this.group=group; }
        @Override public InputStream getInputStream() { return child.getInputStream(); }
        @Override public InputStream getErrorStream() { return child.getErrorStream(); }
        @Override public OutputStream getOutputStream() { return child.getOutputStream(); }
        @Override public int waitFor() throws InterruptedException { return child.waitFor(); }
        @Override public int exitValue() { return child.exitValue(); }
        @Override public void destroy() {
            if (!child.isAlive()) return;
            try { Os.kill(-group,android.system.OsConstants.SIGKILL); }
            catch (android.system.ErrnoException e) { child.destroyForcibly(); }
        }
        @Override public Process destroyForcibly() { destroy(); return this; }
    }
}
