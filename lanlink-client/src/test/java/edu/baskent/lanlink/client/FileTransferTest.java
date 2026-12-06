package edu.baskent.lanlink.client;

import edu.baskent.lanlink.server.LanLinkServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/** Adım 7: iki client arasında doğrudan TCP ile dosya, SHA-256 doğrulamalı. */
class FileTransferTest {
    @TempDir Path tmp;

    @BeforeEach void results() { ResultsLog.dir = tmp.resolve("results"); }   // gerçek results/ kirlenmesin

    private Path randomFile(String name, int size) throws IOException {
        byte[] data = new byte[size];
        new Random(size).nextBytes(data);
        return Files.write(tmp.resolve(name), data);
    }

    /** Gönderen ve alıcıyı aynı makinede çalıştırır; alıcı tarafın sonucunu döner. */
    private boolean transfer(Path file, Path into, AtomicLong progress) throws Exception {
        FileSender sender = new FileSender(file);
        CompletableFuture<Boolean> sent = CompletableFuture.supplyAsync(() -> {
            try { return sender.sendAfterAccept(x -> {}); } catch (Exception e) { throw new RuntimeException(e); }
        });
        boolean received = FileReceiver.receive("127.0.0.1", sender.port(), into, progress::set);
        assertEquals(received, sent.get(10, TimeUnit.SECONDS), "iki taraf aynı sonucu görmeli");
        return received;
    }

    @Test void smallFile() throws Exception {
        Path f = randomFile("small.bin", 1024);
        AtomicLong progress = new AtomicLong();
        assertTrue(transfer(f, tmp.resolve("in"), progress));
        assertArrayEquals(Files.readAllBytes(f), Files.readAllBytes(tmp.resolve("in/small.bin")));
        assertEquals(1024, progress.get());
    }

    @Test void tenMegabytes() throws Exception {
        Path f = randomFile("big.bin", 10 * 1024 * 1024);
        assertTrue(transfer(f, tmp.resolve("in"), new AtomicLong()));
        assertEquals(Files.mismatch(f, tmp.resolve("in/big.bin")), -1L);
        assertTrue(Files.readString(tmp.resolve("results/throughput.csv")).startsWith("file,size_bytes,seconds,mbps,ok\nbig.bin,10485760,"));
    }

    @Test void emptyFile() throws Exception {
        Path f = Files.write(tmp.resolve("empty.txt"), new byte[0]);
        assertTrue(transfer(f, tmp.resolve("in"), new AtomicLong()));
        assertEquals(0, Files.size(tmp.resolve("in/empty.txt")));
    }

    @Test void spacesInNameBecomeUnderscore() throws Exception {
        Path f = randomFile("my report.pdf", 2048);
        FileSender s = new FileSender(f);
        assertEquals("my_report.pdf", s.name());
        s.close();
    }

    @Test void wrongHashIsRejectedAndDeleted() throws Exception {
        // Bozuk bir gönderen: doğru başlık ve veri, yanlış hash
        try (ServerSocket fake = new ServerSocket(0)) {
            CompletableFuture<String> answer = CompletableFuture.supplyAsync(() -> {
                try (Socket s = fake.accept(); OutputStream out = s.getOutputStream(); InputStream in = s.getInputStream()) {
                    out.write("FILE bad.bin 4\nabcdSHA256 0000\n".getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    return FileReceiver.readLineRaw(in);
                } catch (IOException e) { throw new RuntimeException(e); }
            });
            assertFalse(FileReceiver.receive("127.0.0.1", fake.getLocalPort(), tmp.resolve("in"), x -> {}));
            assertEquals("FILE_BAD", answer.get(5, TimeUnit.SECONDS));
            assertFalse(Files.exists(tmp.resolve("in/bad.bin")));
        }
    }

    @Test void pathTraversalStaysInTargetDir() throws Exception {
        try (ServerSocket fake = new ServerSocket(0)) {
            CompletableFuture.runAsync(() -> {
                try (Socket s = fake.accept(); OutputStream out = s.getOutputStream(); InputStream in = s.getInputStream()) {
                    // "abcd" baytlarının gerçek SHA-256'sı
                    out.write(("FILE ../../evil.txt 4\nabcdSHA256 88d4266fd4e6338d13b845fcf289579d209c897823b9217da3e161936f031589\n")
                            .getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    FileReceiver.readLineRaw(in);
                } catch (IOException e) { throw new RuntimeException(e); }
            });
            assertTrue(FileReceiver.receive("127.0.0.1", fake.getLocalPort(), tmp.resolve("in"), x -> {}));
            assertTrue(Files.exists(tmp.resolve("in/evil.txt")));
            assertFalse(Files.exists(tmp.resolve("evil.txt")));
        }
    }

    @Test void rejectedOfferClosesPort() throws Exception {
        FileSender s = new FileSender(randomFile("r.bin", 10));
        int port = s.port();
        s.close();
        assertThrows(IOException.class, () -> new Socket("127.0.0.1", port).close());
    }

    /** Sunucu üzerinden teklif → kabul → doğrudan transfer; CLI ve GUI'nin izleyeceği akış. */
    @Test void endToEndThroughServer() throws Exception {
        ServerSocket listening = new ServerSocket(0);
        Thread t = new Thread(() -> { try { new LanLinkServer().serve(listening); } catch (IOException ignored) {} });
        t.setDaemon(true);
        t.start();

        BlockingQueue<String> aliEvents = new LinkedBlockingQueue<>(), ayseEvents = new LinkedBlockingQueue<>();
        BlockingQueue<String[]> offers = new LinkedBlockingQueue<>();
        LanLinkClient ali = new LanLinkClient(listener(aliEvents, null));
        LanLinkClient ayse = new LanLinkClient(listener(ayseEvents, offers));
        try {
            ali.connect("127.0.0.1", listening.getLocalPort(), "ali");
            assertEquals("USERS [ali]", poll(aliEvents, "USERS"));
            ayse.connect("127.0.0.1", listening.getLocalPort(), "ayse");
            assertEquals("USERS [ali, ayse]", poll(ayseEvents, "USERS"));

            Path f = randomFile("rapor.pdf", 300_000);
            FileSender sender = new FileSender(f);
            ali.offerFile("ayse", sender);

            String[] o = offers.poll(3, TimeUnit.SECONDS);         // gönderen, ad, boyut, ip, port
            assertNotNull(o);
            assertArrayEquals(new String[]{"ali", "rapor.pdf", "300000", "127.0.0.1", String.valueOf(sender.port())}, o);
            ayse.answerFile("ali", "rapor.pdf", true);
            assertEquals("ACCEPT ayse rapor.pdf", poll(aliEvents, "ACCEPT"));

            CompletableFuture<Boolean> sent = CompletableFuture.supplyAsync(() -> {
                try { return sender.sendAfterAccept(x -> {}); } catch (Exception e) { throw new RuntimeException(e); }
            });
            assertTrue(FileReceiver.receive(o[3], Integer.parseInt(o[4]), tmp.resolve("ayse"), x -> {}));
            assertTrue(sent.get(10, TimeUnit.SECONDS));
            assertEquals(-1L, Files.mismatch(f, tmp.resolve("ayse/rapor.pdf")));
        } finally {
            ali.close();
            ayse.close();
            listening.close();
        }
    }

    private static String poll(BlockingQueue<String> q, String prefix) throws InterruptedException {
        while (true) {
            String e = q.poll(3, TimeUnit.SECONDS);
            assertNotNull(e, prefix + " gelmedi");
            if (e.startsWith(prefix)) return e;
        }
    }

    private static ClientListener listener(BlockingQueue<String> events, BlockingQueue<String[]> offers) {
        return new ClientListener() {
            public void onChat(String f, boolean pm, String t) {}
            public void onUsers(List<String> u) { events.add("USERS " + u); }
            public void onError(int c, String r) { events.add("ERR " + c); }
            public void onFileOffer(String f, String n, long s, String ip, int p) {
                if (offers != null) offers.add(new String[]{f, n, String.valueOf(s), ip, String.valueOf(p)});
            }
            public void onFileAnswer(String f, String n, boolean a) { events.add((a ? "ACCEPT " : "REJECT ") + f + " " + n); }
            public void onRtt(long s, long r) {}
            public void onDisconnected() {}
        };
    }
}
