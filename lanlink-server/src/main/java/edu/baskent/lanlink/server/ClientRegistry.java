package edu.baskent.lanlink.server;

import edu.baskent.lanlink.common.Command;
import edu.baskent.lanlink.common.Message;

import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/** Bağlı kullanıcılar: nick → handler ve son görülme zamanı (Adım 6'daki heartbeat için). */
public class ClientRegistry {
    private final ConcurrentHashMap<String, ClientHandler> clients = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> lastSeen = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> avatars = new ConcurrentHashMap<>();   // nick → base64 JPEG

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
    }

    public void setAvatar(String nick, String base64) {
        if (clients.containsKey(nick)) avatars.put(nick, base64);
    }

    public Map<String, String> avatars() { return avatars; }

    public ClientHandler get(String nick) { return clients.get(nick); }

    public void touch(String nick) {
        if (clients.containsKey(nick)) lastSeen.put(nick, System.currentTimeMillis());
    }

    public Map<String, Long> lastSeen() { return lastSeen; }

    public void broadcast(Message m) { clients.values().forEach(h -> h.send(m)); }

    /** Alfabetik sıralı "USERS a,b,c" mesajı. */
    public Message usersMessage() {
        return Message.of(Command.USERS, String.join(",", new TreeSet<>(clients.keySet())));
    }

    public void broadcastUsers() { broadcast(usersMessage()); }
}
