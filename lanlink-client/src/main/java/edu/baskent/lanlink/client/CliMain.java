package edu.baskent.lanlink.client;

import edu.baskent.lanlink.common.Constants;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Komut satırı client'ı: klavyeden komut okur, gelenleri ekrana basar.
 * Kullanım: CliMain [sunucuIP] <nick> [--ping <etiket>]  (IP verilmezse UDP ile aranır)
 */
public class CliMain {
    static final String HELP = "Komutlar: <metin> herkese | /pm <nick> <metin> | /list | /ping | "
            + "/send <nick> <dosya> | /accept <nick> | /reject <nick> | /quit";
    static final Path DOWNLOADS = Path.of("downloads");

    /** Gelen bir dosya teklifinin bağlanma bilgileri. */
    record Offer(String name, long size, String ip, int port) {}
    static final String USAGE = "Kullanım: CliMain [sunucuIP] <nick> [--ping <etiket>]";

    public static void main(String[] args) throws Exception {
        List<String> pos = new ArrayList<>();
        String label = null;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--ping") && i + 1 < args.length) label = args[++i];
            else pos.add(args[i]);
        }
        final String pingLabel = label;
        if (pos.isEmpty() || pos.size() > 2) {
            System.out.println(USAGE);
            return;
        }
        String nick = pos.get(pos.size() - 1);
        String host = pos.size() == 2 ? pos.get(0) : findServer();   // ör: --cli 192.168.1.20 ali  veya  --cli ali
        if (host == null) return;

        Map<String, FileSender> sending = new ConcurrentHashMap<>();   // "alıcı/ad" → bekleyen gönderim
        Map<String, Offer> offers = new ConcurrentHashMap<>();         // gönderen → son teklifi
        LanLinkClient[] holder = new LanLinkClient[1];
        LanLinkClient c = new LanLinkClient(new ClientListener() {
            public void onChat(String from, boolean pm, String t) { System.out.println((pm ? "[PM] " : "") + from + ": " + t); }
            public void onUsers(List<String> u) { System.out.println("Online: " + u); }
            public void onError(int code, String r) { System.out.println("Hata " + code + " " + r); }
            public void onFileOffer(String f, String n, long s, String ip, int p) {
                offers.put(f, new Offer(n, s, ip, p));
                System.out.println(f + " dosya gönderiyor: " + n + " (" + s + " B). /accept " + f + " veya /reject " + f);
            }
            public void onFileAnswer(String f, String n, boolean a) {
                System.out.println(f + (a ? " kabul etti: " : " reddetti: ") + n);
                FileSender sender = sending.remove(f + "/" + n);
                if (sender == null) return;
                if (!a) { sender.close(); return; }
                new Thread(() -> {
                    try { System.out.println(n + (sender.sendAfterAccept(x -> {}) ? " gönderildi, SHA-256 eşleşti." : " gönderildi ama SHA-256 TUTMADI.")); }
                    catch (Exception e) { System.out.println(n + " gönderilemedi: " + e.getMessage()); }
                }, "lanlink-send").start();
            }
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
                else if (line.startsWith("/send ")) {
                    String[] p = line.split(" ", 3);
                    if (p.length < 3) { System.out.println("Kullanım: /send <nick> <dosya>"); continue; }
                    Path file = Path.of(p[2].replace("\"", ""));
                    if (!Files.isRegularFile(file)) { System.out.println("Dosya yok: " + file.toAbsolutePath()); continue; }
                    FileSender sender = new FileSender(file);
                    sending.put(p[1] + "/" + sender.name(), sender);
                    c.offerFile(p[1], sender);
                    System.out.println(p[1] + " kişisine teklif gitti: " + sender.name() + " (" + sender.size() + " B)");
                }
                else if (line.startsWith("/accept ") || line.startsWith("/reject ")) {
                    boolean yes = line.startsWith("/accept ");
                    String from = line.substring(8).strip();
                    Offer o = offers.remove(from);
                    if (o == null) { System.out.println(from + " kişisinden bekleyen teklif yok."); continue; }
                    c.answerFile(from, o.name(), yes);
                    if (yes) new Thread(() -> {
                        try {
                            boolean ok = FileReceiver.receive(o.ip(), o.port(), DOWNLOADS, x -> {});
                            System.out.println(ok ? o.name() + " alındı: " + DOWNLOADS.resolve(o.name()).toAbsolutePath()
                                                  : o.name() + " SHA-256 TUTMADI, dosya silindi.");
                        } catch (Exception e) { System.out.println(o.name() + " alınamadı: " + e.getMessage()); }
                    }, "lanlink-receive").start();
                }
                else if (line.startsWith("/")) System.out.println(HELP);
                else if (!line.isBlank()) c.sendChat("ALL", line);
            } catch (IOException e) {
                System.out.println("Gönderilemedi: " + e.getMessage());
            }
        }
        c.close();
    }

    /** UDP keşif; bulunamazsa null (kullanıcı IP'yi elle yazarak tekrar çalıştırır). */
    private static String findServer() throws IOException {
        System.out.println("Sunucu aranıyor (UDP " + Constants.UDP_PORT + ")...");
        List<ServerInfo> found = Discovery.discover();
        if (found.isEmpty()) {
            System.out.println("Sunucu bulunamadı. IP'yi elle verin. " + USAGE);
            return null;
        }
        for (ServerInfo s : found)
            System.out.println("Bulundu: '" + s.name() + "' " + s.ip() + ":" + s.port() + " (" + s.discoveryMs() + " ms)");
        ServerInfo s = found.get(0);
        return s.ip();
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
