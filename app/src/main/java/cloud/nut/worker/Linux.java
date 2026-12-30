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

    void prepare() throws Exception {
        if (!root.exists()) {
            if (ctx.getFilesDir().getUsableSpace() < 4L*1024*1024*1024) throw new IOException("Free at least 4 GB, then retry.");
            String abi = Build.SUPPORTED_ABIS[0];
            File stage = new File(ctx.getFilesDir(), "unpacking");
            if (stage.exists()) {
                try (var files = Files.walk(stage.toPath())) {
                    for (Path p : (Iterable<Path>)files.sorted(Comparator.reverseOrder())::iterator) Files.delete(p);
                }
            }
            stage.mkdirs();
            try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(ctx.getAssets().open(abi+".zip")))) {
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
            if (!stage.renameTo(root)) throw new IOException("Could not finish unpacking Debian");
        }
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

    void write(String path,String text) throws IOException {
        File file=new File(root,path);
        Files.deleteIfExists(file.toPath());
        Files.write(file.toPath(),text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    Process start(String script, boolean admin, String... args) throws IOException {
        List<String> cmd = new ArrayList<>(Arrays.asList(new File(libs,"libproot.so").getPath(),
            "--kill-on-exit","--link2symlink","--sysvipc","-L","-k","6.1.0","-i",admin?"0:0":"1000:1000","-r",root.getPath(),"-w","/",
            "-b","/dev","-b","/proc","-b","/sys","-b","/proc/self/fd:/dev/fd","-b","/dev/urandom:/dev/random",
            "/usr/bin/env","-i","HOME="+(admin?"/root":"/home/worker"),"USER="+(admin?"root":"worker"),
            "LANG=C.UTF-8","TERM=dumb","NO_COLOR=1","DEBIAN_FRONTEND=noninteractive",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin","/bin/bash","-ec",script,"nut"));
        Collections.addAll(cmd,args);
        ProcessBuilder pb = new ProcessBuilder(cmd).directory(root).redirectErrorStream(true);
        Map<String,String> env=pb.environment();
        env.clear();
        env.put("LD_LIBRARY_PATH",libs.getPath());
        env.put("PROOT_LOADER",new File(libs,"libloader.so").getPath());
        env.put("PROOT_TMP_DIR",ctx.getCacheDir().getPath());
        return pb.start();
    }
}
