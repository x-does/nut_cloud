package cloud.nut.worker;

import java.io.*;

public class PairingTest {
    public static void main(String[] args) throws Exception {
        String fragment="/pair#token=test%2Babc_123-45";
        String expected="http://127.0.0.1:3773"+fragment;
        String cli="QR placeholder\n\033[32mPairing URL: http://192.168.1.10:3773"+fragment+"\033[0m\nToken: test";
        assert Pairing.readLink(new BufferedReader(new StringReader(cli))).equals(expected);
        assert Pairing.localUrl(expected).equals(expected);
        for (String invalid : new String[]{"http://127.0.0.1:3773/pair", "http://host:3773/pair#token=", "http://host:3773/pair#token=a&other=b", "http://host:8080"+fragment}) {
            assert Pairing.localUrl(invalid).isEmpty();
        }
        assert Pairing.fresh(new ProcessBuilder("echo",cli).start()).equals(expected);
        assert Pairing.fresh(new ProcessBuilder("false").start()).isEmpty();
    }
}
