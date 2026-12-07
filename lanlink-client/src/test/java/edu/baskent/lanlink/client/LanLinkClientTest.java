package edu.baskent.lanlink.client;

import edu.baskent.lanlink.common.Command;
import edu.baskent.lanlink.common.Message;
import edu.baskent.lanlink.server.LanLinkServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Adım 5'in "bitti" kontrolleri: iki LanLinkClient gerçek sunucu üzerinden konuşur. */
class LanLinkClientTest {
    private ServerSocket listening;

    /** Gelen olayları sırayla kuyruğa yazan listener; testler kuyruktan bekleyerek okur. */
    private static final class Recorder implements ClientListener {
        final BlockingQueue<String> events = new LinkedBlockingQueue<>();

        public void onChat(String from, boolean pm, String text) { events.add((pm ? "PM " : "ALL ") + from + ": " + text); }
        public void onUsers(List<String> users) { events.add("USERS " + users); }
        public void onError(int code, String reason) { events.add("ERR " + code + " " + reason); }
        public void onFileOffer(String from, String name, long size, String ip, int port) { events.add("OFFER " + from + " " + name + " " + size + " " + ip + " " + port); }
        public void onFileAnswer(String from, String name, boolean ok) { events.add((ok ? "ACCEPT " : "REJECT ") + from + " " + name); }
        public void onRtt(long seq, long rttMs) { events.add("RTT " + seq + " " + (rttMs >= 0)); }
        public void onDisconnected() { events.add("DISCONNECTED"); }
        @Override public void onAvatar(String nick, byte[] image) { events.add("AVATAR " + nick + " " + new String(image, java.nio.charset.StandardCharsets.UTF_8)); }

        String next() throws InterruptedException {
            String e = events.poll(3, TimeUnit.SECONDS);
            assertNotNull(e, "3 saniye içinde olay gelmedi");
            return e;
        }

        /** Belirtilen önekle başlayan ilk olaya kadar diğerlerini atlar. */
        String nextStartingWith(String prefix) throws InterruptedException {
            while (true) {
                String e = next();
                if (e.startsWith(prefix)) return e;
            }
        }
    }

    @BeforeEach void start() throws IOException {
        listening = new ServerSocket(0);
        Thread t = new Thread(() -> {
            try { new LanLinkServer().serve(listening); } catch (IOException ignored) {}
        });
        t.setDaemon(true);
        t.start();
    }

    @AfterEach void stop() throws IOException { listening.close(); }

    private LanLinkClient connect(Recorder r, String nick) throws IOException {
        LanLinkClient c = new LanLinkClient(r);
        c.connect("127.0.0.1", listening.getLocalPort(), nick);
        return c;
    }

    @Test void chatUsersAndPrivateMessage() throws Exception {
        Recorder ali = new Recorder(), ayse = new Recorder();
        LanLinkClient a = connect(ali, "ali");
        assertEquals("USERS [ali]", ali.next());
        LanLinkClient b = connect(ayse, "ayse");
        assertEquals("USERS [ali, ayse]", ayse.next());
        assertEquals("USERS [ali, ayse]", ali.next());

        a.sendChat("ALL", "selam herkese");
        assertEquals("ALL ali: selam herkese", ali.next());
        assertEquals("ALL ali: selam herkese", ayse.next());

        b.sendChat("ali", "şişli çiçek");
        assertEquals("PM ayse: şişli çiçek", ali.next());

        a.requestUsers();
        assertEquals("USERS [ali, ayse]", ali.next());

        b.close();
        assertEquals("USERS [ali]", ali.nextStartingWith("USERS"));
        a.close();
    }

    @Test void pingGivesRtt() throws Exception {
        Recorder r = new Recorder();
        LanLinkClient c = connect(r, "ali");
        c.ping(7);
        assertEquals("RTT 7 true", r.nextStartingWith("RTT"));
        c.close();
    }

    @Test void errorsReachListener() throws Exception {
        Recorder ali = new Recorder(), other = new Recorder();
        LanLinkClient a = connect(ali, "ali");
        LanLinkClient o = connect(other, "ali");
        assertEquals("ERR 409 NICK_TAKEN", other.next());
        a.sendChat("nobody", "selam");
        assertEquals("ERR 404 USER_NOT_FOUND", ali.nextStartingWith("ERR"));
        o.close();
        a.close();
    }

    @Test void fileOfferAndAnswerReachListener() throws Exception {
        Recorder ali = new Recorder(), ayse = new Recorder();
        LanLinkClient a = connect(ali, "ali");
        LanLinkClient b = connect(ayse, "ayse");
        ayse.nextStartingWith("USERS");

        a.send(Message.of(Command.FILE_OFFER, "ayse", "report.pdf", 1024, 6001));
        assertEquals("OFFER ali report.pdf 1024 127.0.0.1 6001", ayse.nextStartingWith("OFFER"));

        b.send(Message.of(Command.FILE_REJECT, "ali", "report.pdf"));
        assertEquals("REJECT ayse report.pdf", ali.nextStartingWith("REJECT"));
        a.close();
        b.close();
    }

    @Test void avatarIsSentAfterJoinAndReachesNewcomers() throws Exception {
        Recorder ali = new Recorder(), ayse = new Recorder();
        LanLinkClient a = new LanLinkClient(ali);
        a.setAvatar(java.util.Base64.getEncoder().encodeToString("foto".getBytes()));   // bağlanmadan önce ayarlanır
        a.connect("127.0.0.1", listening.getLocalPort(), "ali");
        assertEquals("AVATAR ali foto", ali.nextStartingWith("AVATAR"));             // OK JOIN'den sonra kendiliğinden gider

        LanLinkClient b = connect(ayse, "ayse");
        assertEquals("AVATAR ali foto", ayse.nextStartingWith("AVATAR"));            // sonradan gelen de alır

        b.setAvatar(java.util.Base64.getEncoder().encodeToString("ayse".getBytes())); // bağlıyken değiştirme
        assertEquals("AVATAR ayse ayse", ali.nextStartingWith("AVATAR"));
        a.close();
        b.close();
    }

    @Test void serverGoneReportsDisconnect() throws Exception {
        Recorder r = new Recorder();
        LanLinkClient c = connect(r, "ali");
        r.nextStartingWith("USERS");
        listening.close();                                        // yeni bağlantı kabul edilmez
        c.close();                                                // kullanıcı kapattı → yeniden bağlanma yok
        assertEquals("DISCONNECTED", r.nextStartingWith("DISCONNECTED"));
        assertTrue(c.closedByUser());
    }
}
