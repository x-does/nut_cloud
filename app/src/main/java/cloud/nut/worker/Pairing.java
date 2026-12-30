package cloud.nut.worker;

import java.io.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;

final class Pairing {
    private static final Pattern LINK = Pattern.compile(
        "http://[a-zA-Z0-9.\\[\\]:_-]+:3773/pair#token=([A-Za-z0-9._~+%=/\\-]+)");

    static String localUrl(String url) {
        Matcher m = LINK.matcher(url);
        return m.matches() ? "http://127.0.0.1:3773/pair#token=" + m.group(1) : "";
    }

    static String readLink(BufferedReader reader) throws IOException {
        for (String line; (line=reader.readLine())!=null;) {
            String clean=line.replaceAll("\u001b\\[[0-9;]*m", "").trim();
            if (clean.startsWith("Pairing URL: ")) return localUrl(clean.substring(13).trim());
        }
        return "";
    }

    static String fresh(Process process) throws IOException, InterruptedException {
        try {
            process.getOutputStream().close();
            // Drain the CLI's terminal QR output while it runs, without logging credentials.
            try (BufferedReader r=new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String link=readLink(r);
                while (r.readLine()!=null) { /* discard token and notes */ }
                return process.waitFor(5,TimeUnit.SECONDS) && process.exitValue()==0 ? link : "";
            }
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }
}
