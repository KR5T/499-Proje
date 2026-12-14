package edu.baskent.lanlink.server;

import edu.baskent.lanlink.common.Command;
import edu.baskent.lanlink.common.Message;
import edu.baskent.lanlink.common.UserStatus;

import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/** Bağlı kullanıcılar: nick → handler, son görülme zamanı (heartbeat), profil fotoğrafı ve durum. */
public class ClientRegistry {
    private final ConcurrentHashMap<String, ClientHandler> clients = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> lastSeen = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> avatars = new ConcurrentHashMap<>();   // nick → base64 JPEG
    private final ConcurrentHashMap<String, UserStatus> statuses = new ConcurrentHashMap<>();   // yoksa ONLINE

    /** Nick boştaysa ekler; doluysa false döner (409). */
    public boolean register(String nick, ClientHandler h) {
        boolean ok = clients.putIfAbsent(nick, h) == null;
        if (ok) lastSeen.put(nick, System.currentTimeMillis());
        return ok;
    }

    public void remove(String nick) {
        clients.remove(nick);
        lastSeen.remove(nick);
        avatars.remove(nick);
        statuses.remove(nick);
    }

    public void setAvatar(String nick, String base64) {
        if (clients.containsKey(nick)) avatars.put(nick, base64);
    }

    public Map<String, String> avatars() { return avatars; }

    /** Yeni durumu kaydeder, eskisini döner. */
    public UserStatus setStatus(String nick, UserStatus s) {
        UserStatus old = statusOf(nick);
        if (clients.containsKey(nick)) statuses.put(nick, s);
        return old;
    }

    public UserStatus statusOf(String nick) { return statuses.getOrDefault(nick, UserStatus.ONLINE); }

    public boolean invisible(String nick) { return statusOf(nick) == UserStatus.INVISIBLE; }

    public Map<String, UserStatus> statuses() { return statuses; }

    public ClientHandler get(String nick) { return clients.get(nick); }

    public void touch(String nick) {
        if (clients.containsKey(nick)) lastSeen.put(nick, System.currentTimeMillis());
    }

    public Map<String, Long> lastSeen() { return lastSeen; }

    public void broadcast(Message m) { clients.values().forEach(h -> h.send(m)); }

    /** Kendisi hariç herkese. */
    public void broadcastExcept(String nick, Message m) {
        clients.forEach((n, h) -> { if (!n.equals(nick)) h.send(m); });
    }

    /** viewer'a gidecek alfabetik "USERS a,b,c": görünmezler çıkarılır, viewer kendini her zaman görür. */
    public Message usersMessageFor(String viewer) {
        TreeSet<String> visible = new TreeSet<>();
        clients.keySet().forEach(n -> { if (n.equals(viewer) || !invisible(n)) visible.add(n); });
        return Message.of(Command.USERS, String.join(",", visible));
    }

    /** Herkese kendi gözünden kullanıcı listesi. */
    public void broadcastUsers() { clients.forEach((n, h) -> h.send(usersMessageFor(n))); }
}
