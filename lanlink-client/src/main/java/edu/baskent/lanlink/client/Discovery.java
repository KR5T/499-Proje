package edu.baskent.lanlink.client;

import edu.baskent.lanlink.common.Command;
import edu.baskent.lanlink.common.Constants;
import edu.baskent.lanlink.common.Message;
import edu.baskent.lanlink.common.Parser;
import edu.baskent.lanlink.common.ProtocolException;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Sunucunun IP'sini bilmeden UDP broadcast ile bulur: 3 deneme, her biri 1 saniye bekler. */
public final class Discovery {
    private Discovery() {}

    /** Boş liste dönerse kullanıcıdan IP istenir. */
    public static List<ServerInfo> discover() throws IOException {
        return discover(broadcastTargets(), Constants.UDP_PORT);
    }

    /** Testler hedefi (127.0.0.1) ve portu kendisi verir. */
    static List<ServerInfo> discover(Set<InetAddress> targets, int udpPort) throws IOException {
        Map<String, ServerInfo> found = new LinkedHashMap<>();       // aynı sunucu birden çok adresten cevap verebilir
        byte[] req = Parser.toDatagram(new Message(Command.DISCOVER, "")).getBytes(StandardCharsets.UTF_8);
        try (DatagramSocket sock = new DatagramSocket()) {
            sock.setBroadcast(true);
            sock.setSoTimeout(Constants.DISCOVER_TIMEOUT_MS);
            for (int attempt = 1; attempt <= Constants.DISCOVER_RETRIES && found.isEmpty(); attempt++) {
                long start = System.currentTimeMillis();
                for (InetAddress target : targets) {
                    try { sock.send(new DatagramPacket(req, req.length, target, udpPort)); }
                    catch (IOException e) { /* bu arayüzden çıkılamadı, diğerleri denenir */ }
                }
                try {
                    while (true) {                                   // 1 s içinde gelen bütün cevaplar
                        byte[] buf = new byte[1024];
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        sock.receive(p);
                        Message m = Parser.parseDatagram(new String(buf, 0, p.getLength(), StandardCharsets.UTF_8));
                        if (m != null && m.command() == Command.SERVER_HERE) {
                            String[] f = m.fields(3);
                            String ip = p.getAddress().getHostAddress();   // gerçek kaynak adres
                            found.putIfAbsent(ip + ":" + f[1],
                                    new ServerInfo(ip, Integer.parseInt(f[1]), f[2], System.currentTimeMillis() - start));
                        }
                    }
                } catch (SocketTimeoutException | ProtocolException | NumberFormatException done) { /* bu deneme bitti */ }
            }
        }
        return new ArrayList<>(found.values());
    }

    /**
     * 255.255.255.255 + her arayüzün kendi subnet broadcast adresi (ör. 192.168.1.255).
     * Birden fazla ağ kartı (VPN, VirtualBox) varsa 255.255.255.255 yanlış karttan çıkabilir.
     */
    static Set<InetAddress> broadcastTargets() throws IOException {
        Set<InetAddress> targets = new LinkedHashSet<>();
        targets.add(InetAddress.getByName("255.255.255.255"));
        for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!ni.isUp() || ni.isLoopback()) continue;
            for (InterfaceAddress a : ni.getInterfaceAddresses()) {
                if (a.getBroadcast() != null) targets.add(a.getBroadcast());
            }
        }
        return targets;
    }
}
