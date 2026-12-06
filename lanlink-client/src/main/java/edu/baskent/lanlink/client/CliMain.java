package edu.baskent.lanlink.client;

import edu.baskent.lanlink.common.Constants;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Komut satırı client'ı: klavyeden komut okur, gelenleri ekrana basar.
 * Kullanım: CliMain <sunucuIP> <nick> [--ping <etiket>]
 */
public class CliMain {
    static final String HELP = "Komutlar: <metin> herkese | /pm <nick> <metin> | /list | /ping | /quit";

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.out.println("Kullanım: CliMain <sunucuIP> <nick> [--ping <etiket>]");
            return;
        }
        String host = args[0], nick = args[1];             // ör: java -jar client.jar --cli 192.168.1.20 ali
        String pingLabel = args.length >= 4 && args[2].equals("--ping") ? args[3] : null;

        LanLinkClient[] holder = new LanLinkClient[1];
        LanLinkClient c = new LanLinkClient(new ClientListener() {
            public void onChat(String from, boolean pm, String t) { System.out.println((pm ? "[PM] " : "") + from + ": " + t); }
            public void onUsers(List<String> u) { System.out.println("Online: " + u); }
            public void onError(int code, String r) { System.out.println("Hata " + code + " " + r); }
            public void onFileOffer(String f, String n, long s, String ip, int p) { System.out.println(f + " dosya gönderiyor: " + n + " (" + s + " B)"); }
            public void onFileAnswer(String f, String n, boolean a) { System.out.println(f + (a ? " kabul etti: " : " reddetti: ") + n); }
            public void onRtt(long seq, long rtt) {
                System.out.println("RTT #" + seq + " = " + rtt + " ms");
                if (pingLabel != null) ResultsLog.append("rtt_" + pingLabel + ".csv", "seq,rtt_ms", seq + "," + rtt);
            }
            public void onDisconnected() {
                LanLinkClient self = holder[0];
                if (self.closedByUser()) return;
                System.out.println("Bağlantı koptu, yeniden deneniyor...");
                new Thread(() -> System.out.println(self.reconnect() ? "Yeniden bağlandı." : "Bağlantı kapandı."),
                        "lanlink-reconnect").start();
            }
        });
        holder[0] = c;
        c.connect(host, Constants.TCP_PORT, nick);

        if (pingLabel != null) {
            runPingTest(c);
            c.close();
            return;
        }

        System.out.println(HELP);
        // Konsoldan yazılıyorsa konsolun kod sayfası (Windows'ta ş, ç bozulmasın), yönlendirilmiş girişte UTF-8
        BufferedReader kb = new BufferedReader(new InputStreamReader(System.in,
                System.console() != null ? System.console().charset() : StandardCharsets.UTF_8));
        String line;
        long seq = 0;
        while ((line = kb.readLine()) != null) {
            line = line.replace("﻿", "");                 // olası BOM'u at
            try {
                if (line.equals("/quit")) break;
                else if (line.equals("/list")) c.requestUsers();
                else if (line.startsWith("/pm ")) {
                    String[] p = line.split(" ", 3);
                    if (p.length < 3) System.out.println("Kullanım: /pm <nick> <metin>");
                    else c.sendChat(p[1], p[2]);
                }
                else if (line.equals("/ping")) c.ping(++seq);
                else if (line.startsWith("/")) System.out.println(HELP);
                else if (!line.isBlank()) c.sendChat("ALL", line);
            } catch (IOException e) {
                System.out.println("Gönderilemedi: " + e.getMessage());
            }
        }
        c.close();
    }

    /** T1–T3 için: 60 saniye boyunca saniyede bir PING; sonuçlar results/rtt_<etiket>.csv. */
    private static void runPingTest(LanLinkClient c) throws InterruptedException {
        System.out.println("60 saniyelik RTT ölçümü başladı...");
        ScheduledExecutorService ses = Executors.newSingleThreadScheduledExecutor();
        AtomicLong seq = new AtomicLong();
        ses.scheduleAtFixedRate(() -> {
            try { c.ping(seq.incrementAndGet()); } catch (IOException e) { ses.shutdown(); }
        }, 0, 1, TimeUnit.SECONDS);
        ses.schedule(ses::shutdown, 61, TimeUnit.SECONDS);
        ses.awaitTermination(70, TimeUnit.SECONDS);
        System.out.println("Ölçüm bitti.");
    }
}
