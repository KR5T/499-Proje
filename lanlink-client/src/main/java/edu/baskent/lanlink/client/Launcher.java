package edu.baskent.lanlink.client;

import java.util.Arrays;

/** JAR'ın main sınıfı. --cli ile komut satırı client'ı; GUI (LanLinkApp) Adım 8'de eklenecek. */
public class Launcher {
    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--cli")) CliMain.main(Arrays.copyOfRange(args, 1, args.length));
        else System.out.println("GUI henüz yok. Kullanım: java -jar lanlink-client.jar --cli [sunucuIP] <nick>");
    }
}
