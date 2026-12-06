package edu.baskent.lanlink.client;

import edu.baskent.lanlink.common.Command;
import edu.baskent.lanlink.common.Constants;
import edu.baskent.lanlink.common.Message;
import edu.baskent.lanlink.common.Parser;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Bağlantıdan sonra 5 saniyede bir UDP HEARTBEAT yollar; close()'ta durur. */
public class HeartbeatSender {
    private final ScheduledExecutorService hb = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "lanlink-heartbeat");
        t.setDaemon(true);
        return t;
    });
    private final DatagramSocket udp;

    public HeartbeatSender(String serverIp, String nick) throws IOException {
        this(serverIp, nick, Constants.UDP_PORT, Constants.HEARTBEAT_INTERVAL_MS);
    }

    HeartbeatSender(String serverIp, String nick, int udpPort, long intervalMs) throws IOException {
        udp = new DatagramSocket();
        byte[] beat = Parser.toDatagram(Message.of(Command.HEARTBEAT, nick)).getBytes(StandardCharsets.UTF_8);
        InetAddress server = InetAddress.getByName(serverIp);
        hb.scheduleAtFixedRate(() -> {
            try { udp.send(new DatagramPacket(beat, beat.length, server, udpPort)); }
            catch (IOException ignored) {}
        }, 0, intervalMs, TimeUnit.MILLISECONDS);
    }

    public void close() {
        hb.shutdownNow();
        udp.close();
    }
}
