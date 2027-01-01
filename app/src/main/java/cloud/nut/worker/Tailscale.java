package cloud.nut.worker;

import java.io.*;

// One userspace node per worker. Only the foreground Serve process forwards T3.
final class Tailscale {
    private final Linux linux;
    private Process connection, forward;
    volatile String address="", login="", status="Tailscale disconnected";
    volatile boolean installed=true, connecting, sharing;

    Tailscale(Linux linux) { this.linux=linux; }

    synchronized void start(boolean share) {
        if (share ? address.isEmpty() || sharing : connecting || !address.isEmpty()) return;
        if (share) sharing=true;
        else {
            connecting=true;
            status="Connecting to Tailscale…";
        }
        new Thread(() -> run(share),"nut-tailscale").start();
    }

    private void run(boolean share) {
        Process p=null;
        try {
            synchronized (this) {
                if (share ? !sharing : !connecting) return;
                p=linux.start(Linux.asset(linux.ctx,"tailscale.sh"),false,share?"share":"connect");
                if (share) forward=p;
                else connection=p;
            }
            p.getOutputStream().close();
            // The CLI prints a private sign-in link on stderr. Never append it to setup logs.
            try (BufferedReader in=new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                for (String line;(line=in.readLine())!=null;) {
                    if (share) continue;
                    String value=line.trim();
                    synchronized (this) {
                        if (connection!=p) return;
                        if (value.matches("https://login\\.tailscale\\.com/a/[A-Za-z0-9_-]+")) {
                            status="Finish signing in to Tailscale";
                            login=value;
                        } else if (value.matches("Connected [0-9.]+")) {
                            login="";
                            address=value.substring(10);
                            connecting=false;
                            status="Tailscale · "+address;
                        }
                    }
                }
            }
        } catch (IOException ignored) {
            // Report the failed operation without exposing CLI output.
        } finally {
            if (p!=null) p.destroy();
            synchronized (this) {
                if (share && forward==p && sharing) {
                    forward=null;
                    sharing=false;
                    status="T3 sharing stopped · "+address;
                } else if (!share && connection==p && (connecting || !address.isEmpty())) {
                    stop();
                    status="Tailscale stopped · retry or restart the worker";
                }
            }
        }
    }

    synchronized void stopSharing() {
        sharing=false;
        if (forward!=null) forward.destroy();
        forward=null;
        if (!address.isEmpty()) status="Tailscale · "+address;
    }

    synchronized void stop() {
        stopSharing();
        connecting=false;
        login=address="";
        if (connection!=null) connection.destroy();
        connection=null;
        status="Tailscale disconnected";
    }
}
