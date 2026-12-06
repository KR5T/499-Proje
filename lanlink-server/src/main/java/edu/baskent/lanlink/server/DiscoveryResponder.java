package edu.baskent.lanlink.server;

import edu.baskent.lanlink.common.Command;
import edu.baskent.lanlink.common.Constants;
import edu.baskent.lanlink.common.Message;
import edu.baskent.lanlink.common.Parser;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;

/** UDP 5051'i dinler: DISCOVER'a SERVER_HERE ile cevap verir, HEARTBEAT'te kullanıcıyı günceller. */
public class DiscoveryResponder extends Thread {
    private final String name;
    private final ClientRegistry registry;
    private final int tcpPort;
    private final DatagramSocket sock;

    public DiscoveryResponder(String name, ClientRegistry r) throws SocketException {
        this(name, r, Constants.TCP_PORT, new DatagramSocket(Constants.UDP_PORT));
    }

    /** Testler kendi soketini (port 0) ve sunucunun gerçek TCP portunu verir. */
    public DiscoveryResponder(String name, ClientRegistry r, int tcpPort, DatagramSocket sock) {
        super("lanlink-discovery");
        this.name = name;
        this.registry = r;
        this.tcpPort = tcpPort;
        this.sock = sock;
        setDaemon(true);
    }

    @Override public void run() {
        try (sock) {
            byte[] buf = new byte[1024];
            while (true) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                sock.receive(p);
                Message m = Parser.parseDatagram(new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8));
                if (m == null) continue;                               // LANLINK/1 değilse yoksay
                if (m.command() == Command.DISCOVER) {
                    String ip = localIpFor(p.getAddress());
                    byte[] reply = Parser.toDatagram(Message.of(Command.SERVER_HERE, ip, tcpPort, name))
                                         .getBytes(StandardCharsets.UTF_8);
                    sock.send(new DatagramPacket(reply, reply.length, p.getAddress(), p.getPort()));
                } else if (m.command() == Command.HEARTBEAT) {
                    registry.touch(m.rest());
                }
            }
        } catch (IOException e) {
            if (!sock.isClosed()) e.printStackTrace();
        }
    }

    /** Client'a giden arayüzün IP'si (InetAddress.getLocalHost() Linux'ta 127.0.1.1 dönebilir). */
    private static String localIpFor(InetAddress client) throws IOException {
        try (DatagramSocket probe = new DatagramSocket()) {
            probe.connect(client, Constants.UDP_PORT);
            return probe.getLocalAddress().getHostAddress();
        }
    }
}
