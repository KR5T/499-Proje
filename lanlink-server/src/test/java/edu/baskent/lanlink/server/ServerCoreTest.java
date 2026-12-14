package edu.baskent.lanlink.server;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** Adım 4'ün "bitti" kontrolleri: gerçek soketlerle, telnet'te elle yapılanın otomatiği. */
class ServerCoreTest {
    private ServerSocket listening;

    /** Telnet penceresi gibi: satır yazar, satır okur. */
    private static final class Peer implements AutoCloseable {
        final Socket s;
        final BufferedReader in;
        final BufferedWriter out;

        Peer(int port) throws IOException {
            s = new Socket("127.0.0.1", port);
            s.setSoTimeout(3_000);
            in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
        }

        void say(String line) throws IOException { out.write(line + "\n"); out.flush(); }
        String hear() throws IOException { return in.readLine(); }
        @Override public void close() throws IOException { s.close(); }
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

    private Peer joined(String nick) throws IOException {
        Peer p = new Peer(listening.getLocalPort());
        p.say("JOIN " + nick);
        assertEquals("OK JOIN", p.hear());
        assertTrue(p.hear().startsWith("USERS "));
        return p;
    }

    @Test void groupAndPrivateMessage() throws IOException {
        try (Peer ali = joined("ali"); Peer ayse = joined("ayse")) {
            assertEquals("USERS ali,ayse", ali.hear());          // ayşe katılınca ali'ye de gider

            ali.say("MSG ALL selam herkese");
            assertEquals("MSG ali ALL selam herkese", ali.hear());
            assertEquals("MSG ali ALL selam herkese", ayse.hear());

            ali.say("MSG ayse şişli çiçek");
            assertEquals("MSG ali PM şişli çiçek", ayse.hear());
        }
    }

    @Test void duplicateNickGets409() throws IOException {
        try (Peer ali = joined("ali"); Peer other = new Peer(listening.getLocalPort())) {
            other.say("JOIN ali");
            assertEquals("ERR 409 NICK_TAKEN", other.hear());
        }
    }

    @Test void msgBeforeJoinGets401() throws IOException {
        try (Peer p = new Peer(listening.getLocalPort())) {
            p.say("MSG ALL selam");
            assertEquals("ERR 401 NOT_JOINED", p.hear());
            p.say("PING 1 123");                                  // JOIN'siz PING serbest
            assertEquals("PONG 1 123", p.hear());
        }
    }

    @Test void errorsKeepConnectionOpen() throws IOException {
        try (Peer ali = joined("ali")) {
            ali.say("HELLO");
            assertEquals("ERR 400 BAD_REQUEST", ali.hear());
            ali.say("MSG nobody selam");
            assertEquals("ERR 404 USER_NOT_FOUND", ali.hear());
            ali.say("MSG ALL " + "a".repeat(5000));
            assertEquals("ERR 413 LINE_TOO_LONG", ali.hear());
            ali.say("LIST");
            assertEquals("USERS ali", ali.hear());
        }
    }

    @Test void invalidNickGets400() throws IOException {
        try (Peer p = new Peer(listening.getLocalPort())) {
            p.say("JOIN al");
            assertEquals("ERR 400 BAD_REQUEST", p.hear());
        }
    }

    @Test void disconnectUpdatesUserList() throws IOException {
        try (Peer ali = joined("ali")) {
            Peer ayse = joined("ayse");
            assertEquals("USERS ali,ayse", ali.hear());
            ayse.close();                                         // BYE demeden kopma
            assertEquals("USERS ali", ali.hear());
        }
    }

    @Test void byeRemovesUser() throws IOException {
        try (Peer ali = joined("ali"); Peer ayse = joined("ayse")) {
            assertEquals("USERS ali,ayse", ali.hear());
            ayse.say("BYE");
            assertEquals("USERS ali", ali.hear());
        }
    }

    @Test void fileOfferIsRelayedWithSenderIp() throws IOException {
        try (Peer ali = joined("ali"); Peer ayse = joined("ayse")) {
            assertEquals("USERS ali,ayse", ali.hear());
            ali.say("FILE_OFFER ayse report.pdf 10485760 6001");
            assertEquals("OK FILE_OFFER", ali.hear());
            assertEquals("FILE_OFFER ali report.pdf 10485760 127.0.0.1 6001", ayse.hear());

            ayse.say("FILE_ACCEPT ali report.pdf");
            assertEquals("OK FILE_ACCEPT", ayse.hear());
            assertEquals("FILE_ACCEPT ayse report.pdf", ali.hear());
        }
    }

    @Test void avatarIsRelayedAndSentToNewcomers() throws IOException {
        try (Peer ali = joined("ali")) {
            ali.say("AVATAR QUJD");                               // "ABC" base64
            assertEquals("OK AVATAR", ali.hear());
            assertEquals("AVATAR ali QUJD", ali.hear());          // herkese, kendisi dahil
            ali.say("AVATAR !!!");
            assertEquals("ERR 400 BAD_REQUEST", ali.hear());      // base64 değil
            try (Peer ayse = joined("ayse")) {
                assertEquals("AVATAR ali QUJD", ayse.hear());     // sonradan gelen eski fotoğrafları alır
                assertEquals("USERS ali,ayse", ali.hear());
            }
        }
    }

    @Test void statusIsBroadcastAndSentToNewcomers() throws IOException {
        try (Peer ali = joined("ali"); Peer ayse = joined("ayse")) {
            assertEquals("USERS ali,ayse", ali.hear());
            ali.say("STATUS DND");
            assertEquals("OK STATUS", ali.hear());
            assertEquals("STATUS ali DND", ali.hear());
            assertEquals("STATUS ali DND", ayse.hear());

            ali.say("STATUS UYKUDA");
            assertEquals("ERR 400 BAD_REQUEST", ali.hear());

            try (Peer mert = joined("mert")) {                 // sonradan gelen, ali'nin durumunu JOIN'den sonra alır
                assertEquals("STATUS ali DND", mert.hear());
            }
        }
    }

    @Test void invisibleUserIsHiddenFromOthers() throws IOException {
        try (Peer ali = joined("ali"); Peer ayse = joined("ayse")) {
            assertEquals("USERS ali,ayse", ali.hear());
            ali.say("STATUS INVISIBLE");
            assertEquals("OK STATUS", ali.hear());
            assertEquals("USERS ali,ayse", ali.hear());        // kendini görür
            assertEquals("USERS ayse", ayse.hear());           // başkası görmez
            assertEquals("STATUS ali INVISIBLE", ali.hear());  // durum yalnızca kendisine

            ayse.say("LIST");
            assertEquals("USERS ayse", ayse.hear());

            ali.say("MSG ayse gizliden selam");                // görünmezken de yazabilir
            assertEquals("MSG ali PM gizliden selam", ayse.hear());

            ali.say("STATUS ONLINE");
            assertEquals("OK STATUS", ali.hear());
            assertEquals("USERS ali,ayse", ayse.hear());       // listeye geri döner
            assertEquals("STATUS ali ONLINE", ayse.hear());
        }
    }

    @Test void publicFileOfferKeepsAllMarker() throws IOException {
        try (Peer ali = joined("ali"); Peer ayse = joined("ayse")) {
            assertEquals("USERS ali,ayse", ali.hear());
            ali.say("FILE_OFFER ayse foto.jpg 1234 6001 ALL");
            assertEquals("OK FILE_OFFER", ali.hear());
            assertEquals("FILE_OFFER ali foto.jpg 1234 127.0.0.1 6001 ALL", ayse.hear());

            ali.say("FILE_OFFER ayse foto.jpg 1234 6001 HERKES");
            assertEquals("ERR 400 BAD_REQUEST", ali.hear());
        }
    }
}
