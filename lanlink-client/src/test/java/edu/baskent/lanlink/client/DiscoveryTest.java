package edu.baskent.lanlink.client;

import edu.baskent.lanlink.server.DiscoveryResponder;
import edu.baskent.lanlink.server.LanLinkServer;
import edu.baskent.lanlink.server.PresenceMonitor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Adım 6, client tarafı: IP yazmadan sunucuyu bulma ve heartbeat ile listede kalma. */
class DiscoveryTest {
    private ServerSocket listening;
    private DatagramSocket udp;
    private PresenceMonitor monitor;

    @BeforeEach void start() throws IOException {
        LanLinkServer server = new LanLinkServer();
        listening = new ServerSocket(0);
        udp = new DatagramSocket(0, InetAddress.getLoopbackAddress());
        new DiscoveryResponder("lab", server.registry(), listening.getLocalPort(), udp).start();
        monitor = new PresenceMonitor(server.registry(), 600, 100);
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

    @Test void findsServerWithoutIp() throws IOException {
        List<ServerInfo> found = Discovery.discover(Set.of(InetAddress.getLoopbackAddress()), udp.getLocalPort());
        assertEquals(1, found.size());
        ServerInfo s = found.get(0);
        assertEquals("127.0.0.1", s.ip());
        assertEquals(listening.getLocalPort(), s.port());
        assertEquals("lab", s.name());
        assertTrue(s.discoveryMs() < 1_000, "keşif 1 saniyeden kısa sürmeli");
    }

    @Test void nothingFoundReturnsEmpty() throws IOException {
        try (DatagramSocket nobody = new DatagramSocket(0, InetAddress.getLoopbackAddress())) {
            assertTrue(Discovery.discover(Set.of(InetAddress.getLoopbackAddress()), nobody.getLocalPort()).isEmpty());
        }
    }

    @Test void broadcastTargetsIncludeGlobalBroadcast() throws IOException {
        assertTrue(Discovery.broadcastTargets().contains(InetAddress.getByName("255.255.255.255")));
    }

    @Test void heartbeatKeepsClientOnline() throws Exception {
        BlockingQueue<String> events = new LinkedBlockingQueue<>();
        ClientListener l = new ClientListener() {
            public void onChat(String f, boolean pm, String t) {}
            public void onUsers(List<String> u) { events.add("USERS " + u); }
            public void onError(int c, String r) {}
            public void onFileOffer(String f, String n, long s, String ip, int p) {}
            public void onFileAnswer(String f, String n, boolean a) {}
            public void onRtt(long s, long r) {}
            public void onDisconnected() { events.add("DISCONNECTED"); }
        };
        LanLinkClient c = new LanLinkClient(l);
        c.heartbeatUdpPort = udp.getLocalPort();
        c.heartbeatIntervalMs = 100;
        c.connect("127.0.0.1", listening.getLocalPort(), "ali");
        assertEquals("USERS [ali]", events.poll(3, TimeUnit.SECONDS));
        // zaman aşımı 0,6 s; 1,5 s sonra hâlâ bağlı olmalı
        assertNull(events.poll(1_500, TimeUnit.MILLISECONDS), "heartbeat varken düşmemeli");
        c.close();
    }
}
