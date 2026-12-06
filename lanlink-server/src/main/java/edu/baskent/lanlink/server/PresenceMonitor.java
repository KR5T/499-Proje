package edu.baskent.lanlink.server;

import edu.baskent.lanlink.common.Constants;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Saniyede bir kontrol: 15 saniyedir heartbeat gelmeyen kullanıcının bağlantısını kapatır.
 * Listeden çıkarma ve yeni USERS'ı ClientHandler'ın finally bloğu yapar.
 */
public class PresenceMonitor {
    private final ClientRegistry registry;
    private final long offlineAfterMs;
    private final long periodMs;
    private ScheduledExecutorService ses;

    public PresenceMonitor(ClientRegistry r) { this(r, Constants.OFFLINE_AFTER_MS, 1_000); }

    /** Testler süreleri kısaltabilsin diye. */
    public PresenceMonitor(ClientRegistry r, long offlineAfterMs, long periodMs) {
        this.registry = r;
        this.offlineAfterMs = offlineAfterMs;
        this.periodMs = periodMs;
    }

    public void start() {
        ses = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "lanlink-presence");
            t.setDaemon(true);
            return t;
        });
        ses.scheduleAtFixedRate(() -> {
            long now = System.currentTimeMillis();
            registry.lastSeen().forEach((nick, t) -> {
                if (now - t > offlineAfterMs) {
                    System.out.println(nick + " offline (heartbeat yok)");
                    ClientHandler h = registry.get(nick);
                    if (h != null) h.kick();
                }
            });
        }, periodMs, periodMs, TimeUnit.MILLISECONDS);
    }

    public void stop() { if (ses != null) ses.shutdownNow(); }
}
