package edu.baskent.lanlink.server;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** Adım 6, sunucu tarafı: DISCOVER cevabı, HEARTBEAT ile canlı kalma, sessiz kullanıcının düşmesi. */
class DiscoveryPresenceTest {
    private ServerSocket listening;
    private DatagramSocket udp;
    private PresenceMonitor monitor;

    @BeforeEach void start() throws IOException {
        LanLinkServer server = new LanLinkServer();
        listening = new ServerSocket(0);
        udp = new DatagramSocket(0, InetAddress.getLoopbackAddress());
        new DiscoveryResponder("lab", server.registry(), listening.getLocalPort(), udp).start();
        monitor = new PresenceMonitor(server.registry(), 600, 100);   // 15 s yerine 0,6 s
        monitor.start();
        Thread t = new Thread(() -> {
            try { server.serve(listening); } catch (IOException ignored) {}
        });
        t.setDaemon(true);
        t.start();
    }

    @AfterEach void stop() throws IOException {
        monitor.stop();
        udp.close();
        listening.close();
    }

    private String udpExchange(String text) throws IOException {
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(2_000);
            byte[] b = text.getBytes(StandardCharsets.UTF_8);
            s.send(new DatagramPacket(b, b.length, InetAddress.getLoopbackAddress(), udp.getLocalPort()));
            byte[] buf = new byte[1024];
            DatagramPacket p = new DatagramPacket(buf, buf.length);
            s.receive(p);
            return new String(buf, 0, p.getLength(), StandardCharsets.UTF_8);
        }
    }

    private void udpSend(String text) throws IOException {
        try (DatagramSocket s = new DatagramSocket()) {
            byte[] b = text.getBytes(StandardCharsets.UTF_8);
            s.send(new DatagramPacket(b, b.length, InetAddress.getLoopbackAddress(), udp.getLocalPort()));
        }
    }

    private Socket join(String nick) throws IOException {
        Socket s = new Socket("127.0.0.1", listening.getLocalPort());
        s.setSoTimeout(3_000);
        BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
        out.write("JOIN " + nick + "\n");
        out.flush();
        return s;
    }

    @Test void discoverGetsServerHere() throws IOException {
        String reply = udpExchange("LANLINK/1 DISCOVER");
        assertEquals("LANLINK/1 SERVER_HERE 127.0.0.1 " + listening.getLocalPort() + " lab", reply);
    }

    @Test void foreignDatagramIsIgnored() throws IOException {
        udpSend("HELLO");                                        // cevap yok, thread çökmemeli
        assertTrue(udpExchange("LANLINK/1 DISCOVER").startsWith("LANLINK/1 SERVER_HERE"));
    }

    @Test void silentUserIsDropped() throws IOException {
        try (Socket ali = join("ali")) {
            BufferedReader in = new BufferedReader(new InputStreamReader(ali.getInputStream(), StandardCharsets.UTF_8));
            assertEquals("OK JOIN", in.readLine());
            assertEquals("USERS ali", in.readLine());
            assertNull(in.readLine(), "heartbeat yokken bağlantı kapanmalıydı");
        }
    }

    @Test void heartbeatKeepsUserAndOthersSeeDrop() throws Exception {
        try (Socket ali = join("ali")) {
            BufferedReader in = new BufferedReader(new InputStreamReader(ali.getInputStream(), StandardCharsets.UTF_8));
            assertEquals("OK JOIN", in.readLine());
            assertEquals("USERS ali", in.readLine());
            Socket ayse = join("ayse");                          // ali'nin katılması bittikten sonra
            assertEquals("USERS ali,ayse", in.readLine());
            // 1,5 s boyunca yalnızca ali heartbeat yollar: ayşe düşer, ali kalır
            for (int i = 0; i < 15; i++) {
                udpSend("LANLINK/1 HEARTBEAT ali");
                Thread.sleep(100);
            }
            assertEquals("USERS ali", in.readLine());
            assertFalse(ali.isClosed());
            ayse.close();
        }
    }
}
