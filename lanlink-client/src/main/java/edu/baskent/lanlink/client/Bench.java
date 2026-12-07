package edu.baskent.lanlink.client;

import edu.baskent.lanlink.common.Command;
import edu.baskent.lanlink.common.Constants;
import edu.baskent.lanlink.common.Message;
import edu.baskent.lanlink.common.Parser;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Ölçüm aracı (öneri bölüm 8, T1–T9). Sonuçlar results/ altına CSV olarak eklenir.
 * RTT ölçümü için ayrıca: Launcher --cli &lt;IP&gt; &lt;nick&gt; --ping &lt;etiket&gt;.
 *
 * <pre>
 * java -cp lanlink-client.jar edu.baskent.lanlink.client.Bench throughput &lt;host&gt; &lt;etiket&gt; &lt;MB&gt; &lt;tekrar&gt; [veriPortu]
 * java -cp lanlink-client.jar edu.baskent.lanlink.client.Bench order      &lt;host&gt; &lt;etiket&gt; &lt;adet&gt; &lt;mesaj/s&gt;
 * java -cp lanlink-client.jar edu.baskent.lanlink.client.Bench load       &lt;host&gt; &lt;client&gt; &lt;mesaj/s&gt; &lt;saniye&gt;
 * java -cp lanlink-client.jar edu.baskent.lanlink.client.Bench discovery  &lt;host&gt; &lt;etiket&gt; &lt;tekrar&gt;
 * java -cp lanlink-client.jar edu.baskent.lanlink.client.Bench presence   &lt;host&gt; &lt;etiket&gt; &lt;saniye&gt;
 * java -cp lanlink-client.jar edu.baskent.lanlink.client.Bench session    &lt;host&gt;
 * </pre>
 */
public final class Bench {
    private Bench() {}

    public static void main(String[] a) throws Exception {
        if (a.length < 2) {
            System.err.println("Kullanım: Bench throughput|order|load|discovery|presence|session <host> ...");
            System.exit(2);
        }
        switch (a[0]) {
            case "throughput" -> throughput(a[1], a[2], Integer.parseInt(a[3]), Integer.parseInt(a[4]),
                    a.length > 5 ? Integer.parseInt(a[5]) : 6001);
            case "order" -> order(a[1], a[2], Integer.parseInt(a[3]), Integer.parseInt(a[4]));
            case "load" -> load(a[1], Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4]));
            case "discovery" -> discovery(a[1], a[2], Integer.parseInt(a[3]));
            case "presence" -> presence(a[1], a[2], Integer.parseInt(a[3]));
            case "session" -> session(a[1]);
            default -> { System.err.println("Bilinmeyen ölçüm: " + a[0]); System.exit(2); }
        }
        System.exit(0);
    }

    /** Yalnızca ilgilenilen olayları ele alan listener tabanı. */
    private static class Quiet implements ClientListener {
        final CountDownLatch joined = new CountDownLatch(1);
        public void onChat(String from, boolean pm, String text) {}
        public void onUsers(List<String> users) { joined.countDown(); }
        public void onError(int code, String reason) { System.err.println("ERR " + code + " " + reason); }
        public void onFileOffer(String from, String name, long size, String ip, int port) {}
        public void onFileAnswer(String from, String name, boolean accepted) {}
        public void onRtt(long seq, long rttMs) {}
        public void onDisconnected() {}
    }

    private static LanLinkClient join(String host, String nick, Quiet l) throws Exception {
        LanLinkClient c = new LanLinkClient(l);
        c.connect(host, Constants.TCP_PORT, nick);
        if (!l.joined.await(10, TimeUnit.SECONDS)) throw new IOException(nick + " katılamadı");
        return c;
    }

    // ---------- T1, T4, T7: dosya aktarım hızı ----------

    /** Alıcı her teklifi kabul eder; gönderen tarafta FileSender results/throughput.csv'ye satır ekler. */
    static void throughput(String host, String label, int mb, int reps, int dataPort) throws Exception {
        Path dir = Files.createTempDirectory("lanlink-bench");
        Path file = dir.resolve(label + "_" + mb + "MB.bin");
        byte[] block = new byte[1 << 20];
        new Random(42).nextBytes(block);
        try (var out = Files.newOutputStream(file)) { for (int i = 0; i < mb; i++) out.write(block); }
        Path inbox = Files.createDirectories(dir.resolve("in"));

        Map<String, FileSender> pending = new ConcurrentHashMap<>();
        AtomicInteger okCount = new AtomicInteger();
        Quiet rxL = new Quiet() {
            @Override public void onFileOffer(String from, String name, long size, String ip, int port) {
                new Thread(() -> {
                    try {
                        rx[0].answerFile(from, name, true);
                        FileReceiver.receive(ip, port, inbox, d -> {});
                    } catch (Exception e) { System.err.println("alıcı: " + e); }
                }).start();
            }
        };
        LanLinkClient rxc = join(host, "bench_rx", rxL);
        rx[0] = rxc;
        CountDownLatch[] done = new CountDownLatch[1];
        Quiet txL = new Quiet() {
            @Override public void onFileAnswer(String from, String name, boolean accepted) {
                FileSender s = pending.remove(name);
                if (s == null) return;
                new Thread(() -> {
                    try { if (s.sendAfterAccept(d -> {})) okCount.incrementAndGet(); }
                    catch (Exception e) { System.err.println("gönderen: " + e); }
                    finally { done[0].countDown(); }
                }).start();
            }
        };
        LanLinkClient txc = join(host, "bench_tx", txL);
        for (int r = 1; r <= reps; r++) {
            done[0] = new CountDownLatch(1);
            FileSender s = new FileSender(file, dataPort);
            pending.put(s.name(), s);
            txc.offerFile("bench_rx", s);
            if (!done[0].await(5, TimeUnit.MINUTES)) System.err.println("tekrar " + r + " zaman aşımı");
            System.out.println(label + " tekrar " + r + "/" + reps + " bitti");
            Files.deleteIfExists(inbox.resolve(s.name()));
        }
        System.out.println(label + ": " + okCount.get() + "/" + reps + " SHA-256 eşleşti");
        txc.close();
        rxc.close();
        Files.deleteIfExists(file);
    }

    private static final LanLinkClient[] rx = new LanLinkClient[1];

    // ---------- T3, T6, T8: mesaj sırası, kayıp, tekrar ----------

    static void order(String host, String label, int count, int rate) throws Exception {
        List<Integer> got = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch all = new CountDownLatch(count);
        Quiet rxL = new Quiet() {
            @Override public void onChat(String from, boolean pm, String text) {
                if (from.equals("order_tx") && text.startsWith("seq=")) {
                    got.add(Integer.parseInt(text.substring(4)));
                    all.countDown();
                }
            }
        };
        LanLinkClient rxc = join(host, "order_rx", rxL);
        LanLinkClient txc = join(host, "order_tx", new Quiet());
        long gap = 1_000_000_000L / rate;
        long next = System.nanoTime();
        for (int i = 1; i <= count; i++) {
            txc.sendChat("ALL", "seq=" + i);
            next += gap;
            long sleep = next - System.nanoTime();
            if (sleep > 0) TimeUnit.NANOSECONDS.sleep(sleep);
        }
        all.await(30, TimeUnit.SECONDS);
        Thread.sleep(500);                                   // olası tekrarlar da gelsin
        int outOfOrder = 0, dup = 0, prev = 0;
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        synchronized (got) {
            for (int s : got) {
                if (!seen.add(s)) dup++;
                if (s < prev) outOfOrder++;
                prev = Math.max(prev, s);
            }
        }
        int missing = count - seen.size();
        ResultsLog.append("order.csv", "label,sent,received,missing,duplicates,out_of_order",
                label + "," + count + "," + got.size() + "," + missing + "," + dup + "," + outOfOrder);
        System.out.println(label + ": gönderilen " + count + ", alınan " + got.size() + ", eksik " + missing
                + ", tekrar " + dup + ", sıra dışı " + outOfOrder);
        txc.close();
        rxc.close();
    }

    // ---------- T9: eşzamanlı yük ----------

    /** N client saniyede r mesajı herkese yollar; her client her göndericinin mesajlarını sırayla almalı. */
    static void load(String host, int n, int rate, int seconds) throws Exception {
        int perClient = rate * seconds;
        int total = n * perClient;
        List<LanLinkClient> clients = new ArrayList<>();
        AtomicLong deliveries = new AtomicLong(), dups = new AtomicLong(), outOfOrder = new AtomicLong();
        List<Long> latencies = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch everything = new CountDownLatch(total * n);
        for (int i = 0; i < n; i++) {
            Map<String, Integer> last = new ConcurrentHashMap<>();
            Map<String, java.util.Set<Integer>> seen = new ConcurrentHashMap<>();
            Quiet l = new Quiet() {
                @Override public void onChat(String from, boolean pm, String text) {
                    String[] f = text.split(" ");                    // L <seq> <gönderimMs>
                    if (f.length != 3 || !f[0].equals("L")) return;
                    int seq = Integer.parseInt(f[1]);
                    latencies.add(System.currentTimeMillis() - Long.parseLong(f[2]));
                    if (!seen.computeIfAbsent(from, k -> ConcurrentHashMap.newKeySet()).add(seq)) dups.incrementAndGet();
                    else { deliveries.incrementAndGet(); everything.countDown(); }
                    Integer p = last.put(from, seq);
                    if (p != null && seq < p) outOfOrder.incrementAndGet();
                }
            };
            clients.add(join(host, "load_" + i, l));
        }
        Thread.sleep(1000);
        long t0 = System.currentTimeMillis();
        List<Thread> senders = new ArrayList<>();
        for (LanLinkClient c : clients) {
            Thread t = new Thread(() -> {
                long gap = 1_000_000_000L / rate, next = System.nanoTime();
                for (int s = 1; s <= perClient; s++) {
                    try { c.sendChat("ALL", "L " + s + " " + System.currentTimeMillis()); }
                    catch (IOException e) { System.err.println("gönderim: " + e); return; }
                    next += gap;
                    long sleep = next - System.nanoTime();
                    if (sleep > 0) {
                        try { TimeUnit.NANOSECONDS.sleep(sleep); } catch (InterruptedException e) { return; }
                    }
                }
            });
            t.start();
            senders.add(t);
        }
        for (Thread t : senders) t.join();
        everything.await(30, TimeUnit.SECONDS);
        Thread.sleep(500);
        double sec = (System.currentTimeMillis() - t0) / 1000.0;
        List<Long> lat;
        synchronized (latencies) { lat = new ArrayList<>(latencies); }
        Collections.sort(lat);
        double avg = lat.stream().mapToLong(Long::longValue).average().orElse(0);
        long p95 = lat.isEmpty() ? 0 : lat.get((int) Math.ceil(lat.size() * 0.95) - 1);
        long max = lat.isEmpty() ? 0 : lat.get(lat.size() - 1);
        long expected = (long) total * n;
        long lost = expected - deliveries.get();
        ResultsLog.append("load_T9.csv",
                "clients,msg_per_s,seconds,messages_sent,deliveries_expected,deliveries,lost,duplicates,out_of_order,avg_latency_ms,p95_latency_ms,max_latency_ms,duration_s",
                n + "," + rate + "," + seconds + "," + total + "," + expected + "," + deliveries.get() + "," + lost + ","
                        + dups.get() + "," + outOfOrder.get() + "," + String.format(java.util.Locale.ROOT, "%.2f", avg)
                        + "," + p95 + "," + max + "," + String.format(java.util.Locale.ROOT, "%.1f", sec));
        System.out.println("T9: " + total + " mesaj gönderildi, " + deliveries.get() + "/" + expected + " teslim, kayıp "
                + lost + ", tekrar " + dups.get() + ", sıra dışı " + outOfOrder.get()
                + String.format(java.util.Locale.ROOT, ", gecikme ort %.1f ms, p95 %d ms, maks %d ms", avg, p95, max));
        for (LanLinkClient c : clients) c.close();
    }

    // ---------- T1, T5: keşif süresi ----------

    /** Discovery ile aynı kural (1 s bekle, en fazla 3 deneme); ilk SERVER_HERE'e kadar geçen süre. */
    static void discovery(String host, String label, int reps) throws Exception {
        InetAddress target = InetAddress.getByName(host);
        byte[] req = Parser.toDatagram(new Message(Command.DISCOVER, "")).getBytes(StandardCharsets.UTF_8);
        int ok = 0;
        for (int r = 1; r <= reps; r++) {
            long t0 = System.nanoTime();
            int attempt = 0;
            boolean found = false;
            try (DatagramSocket sock = new DatagramSocket()) {
                sock.setSoTimeout(Constants.DISCOVER_TIMEOUT_MS);
                while (!found && attempt < Constants.DISCOVER_RETRIES) {
                    attempt++;
                    sock.send(new DatagramPacket(req, req.length, target, Constants.UDP_PORT));
                    long deadline = System.currentTimeMillis() + Constants.DISCOVER_TIMEOUT_MS;
                    try {
                        while (!found && System.currentTimeMillis() < deadline) {
                            byte[] buf = new byte[1024];
                            DatagramPacket p = new DatagramPacket(buf, buf.length);
                            sock.receive(p);
                            Message m = Parser.parseDatagram(new String(buf, 0, p.getLength(), StandardCharsets.UTF_8));
                            found = m != null && m.command() == Command.SERVER_HERE;
                        }
                    } catch (SocketTimeoutException e) { /* sonraki deneme */ }
                }
            }
            double ms = (System.nanoTime() - t0) / 1e6;
            if (found) ok++;
            ResultsLog.append("discovery.csv", "label,rep,found,attempts,ms",
                    label + "," + r + "," + found + "," + attempt + "," + String.format(java.util.Locale.ROOT, "%.2f", ms));
            Thread.sleep(200);
        }
        System.out.println(label + ": keşif " + ok + "/" + reps + " başarılı");
    }

    // ---------- T5: heartbeat kaybında yanlış "çevrimdışı" ----------

    static void presence(String host, String label, int seconds) throws Exception {
        AtomicInteger drops = new AtomicInteger();
        Quiet l = new Quiet() {
            @Override public void onDisconnected() { drops.incrementAndGet(); }
        };
        LanLinkClient c = join(host, "presence_1", l);
        long end = System.currentTimeMillis() + seconds * 1000L;
        int lastSeen = 0;
        while (System.currentTimeMillis() < end) {
            Thread.sleep(500);
            if (drops.get() != lastSeen) {                    // sunucu düşürdü: yeniden katıl ve saymaya devam et
                lastSeen = drops.get();
                System.out.println(label + ": yanlış çevrimdışı #" + lastSeen);
                Thread.sleep(1000);                            // sunucu eski kaydı silsin (yoksa 409)
                c = join(host, "presence_1", l = new Quiet() {
                    @Override public void onDisconnected() { drops.incrementAndGet(); }
                });
            }
        }
        c.close();
        Thread.sleep(300);
        int falseOffline = lastSeen;
        ResultsLog.append("presence.csv", "label,seconds,heartbeats_expected,false_offline",
                label + "," + seconds + "," + (seconds * 1000 / Constants.HEARTBEAT_INTERVAL_MS) + "," + falseOffline);
        System.out.println(label + ": " + seconds + " s içinde yanlış çevrimdışı " + falseOffline);
    }

    // ---------- Wireshark/tcpdump kaydı için örnek oturum ----------

    /** JOIN, LIST, MSG (herkese/özel), PING, FILE_OFFER/ACCEPT + veri bağlantısı, BYE: hepsi tek kayıtta görünsün. */
    static void session(String host) throws Exception {
        Path dir = Files.createTempDirectory("lanlink-session");
        Path file = Files.writeString(dir.resolve("hello.txt"), "LANLink capture demo\n".repeat(200));
        Path inbox = Files.createDirectories(dir.resolve("in"));
        Quiet ayseL = new Quiet() {
            @Override public void onFileOffer(String from, String name, long size, String ip, int port) {
                new Thread(() -> {
                    try { rx[0].answerFile(from, name, true); FileReceiver.receive(ip, port, inbox, d -> {}); }
                    catch (Exception e) { System.err.println(e); }
                }).start();
            }
        };
        LanLinkClient ayse = join(host, "ayse", ayseL);
        rx[0] = ayse;
        CountDownLatch sent = new CountDownLatch(1);
        FileSender[] fs = new FileSender[1];
        Quiet aliL = new Quiet() {
            @Override public void onFileAnswer(String from, String name, boolean accepted) {
                new Thread(() -> {
                    try { fs[0].sendAfterAccept(d -> {}); } catch (Exception e) { System.err.println(e); }
                    sent.countDown();
                }).start();
            }
        };
        LanLinkClient ali = join(host, "ali", aliL);
        ali.requestUsers();
        Thread.sleep(300);
        ali.sendChat("ALL", "Hello everyone");
        Thread.sleep(300);
        ali.sendChat("ayse", "Are you ready?");
        Thread.sleep(300);
        ali.ping(1);
        Thread.sleep(300);
        fs[0] = new FileSender(file, 6001);
        ali.offerFile("ayse", fs[0]);
        sent.await(30, TimeUnit.SECONDS);
        Thread.sleep(6000);                                    // en az bir HEARTBEAT kayda girsin
        ali.close();
        ayse.close();
        System.out.println("Örnek oturum bitti.");
    }
}
