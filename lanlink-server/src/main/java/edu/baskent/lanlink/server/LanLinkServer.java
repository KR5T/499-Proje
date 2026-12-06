package edu.baskent.lanlink.server;

import edu.baskent.lanlink.common.Constants;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Accept döngüsü: her TCP bağlantısı thread havuzundaki bir {@link ClientHandler}'a verilir. */
public class LanLinkServer {
    private final ClientRegistry registry = new ClientRegistry();
    private final ExecutorService pool = Executors.newFixedThreadPool(64);

    public ClientRegistry registry() { return registry; }

    /** Soket kapanana kadar bağlantı kabul eder (testler port 0 ile açılmış bir soket verir). */
    public void serve(ServerSocket server) throws IOException {
        try (server) {
            while (true) {
                Socket s = server.accept();
                s.setTcpNoDelay(true);              // küçük sohbet satırları beklemeden gitsin
                pool.execute(new ClientHandler(s, registry));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    public static void main(String[] args) throws IOException {
        String name = args.length > 0 ? args[0] : "lab";
        LanLinkServer server = new LanLinkServer();
        new DiscoveryResponder(name, server.registry()).start();
        new PresenceMonitor(server.registry()).start();
        System.out.println("LANLink server '" + name + "' on TCP " + Constants.TCP_PORT + ", UDP " + Constants.UDP_PORT);
        server.serve(new ServerSocket(Constants.TCP_PORT));
    }
}
