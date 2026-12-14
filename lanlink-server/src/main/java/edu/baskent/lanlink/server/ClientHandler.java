package edu.baskent.lanlink.server;

import edu.baskent.lanlink.common.Command;
import edu.baskent.lanlink.common.ErrorCode;
import edu.baskent.lanlink.common.Message;
import edu.baskent.lanlink.common.Parser;
import edu.baskent.lanlink.common.ProtocolException;
import edu.baskent.lanlink.common.UserStatus;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Bir TCP bağlantısının yaşam döngüsü: satırı okur, parse eder, komuta göre işler.
 * Hata olursa ERR döner ve bağlantıyı açık tutar.
 */
public class ClientHandler implements Runnable {
    private final Socket socket;
    private final ClientRegistry registry;
    private BufferedWriter out;
    private String nick;                          // JOIN'den sonra dolu

    public ClientHandler(Socket s, ClientRegistry r) {
        this.socket = s;
        this.registry = r;
    }

    @Override public void run() {
        try (socket;
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = in.readLine()) != null) {
                try {
                    if (!handle(Parser.parseLine(line))) break;     // BYE → false
                } catch (ProtocolException e) {
                    send(Message.of(Command.ERR, e.error.code, e.error.name()));
                }
            }
        } catch (IOException ignored) {
            // bağlantı koptu
        } finally {
            if (nick != null) {
                registry.remove(nick);
                registry.broadcastUsers();
            }
        }
    }

    private boolean handle(Message m) throws ProtocolException {
        if (nick == null && m.command() != Command.JOIN && m.command() != Command.PING)
            throw new ProtocolException(ErrorCode.NOT_JOINED);
        switch (m.command()) {
            case JOIN -> {
                String n = m.fields(1)[0];
                if (!Parser.validNick(n)) throw new ProtocolException(ErrorCode.BAD_REQUEST);
                if (nick != null || !registry.register(n, this)) throw new ProtocolException(ErrorCode.NICK_TAKEN);
                nick = n;
                send(Message.of(Command.OK, "JOIN"));
                registry.broadcastUsers();
                registry.avatars().forEach((who, img) -> {           // yeni gelen, eskilerin fotoğraflarını alsın
                    if (!who.equals(nick) && !registry.invisible(who)) send(Message.of(Command.AVATAR, who, img));
                });
                registry.statuses().forEach((who, st) -> {           // ve ONLINE dışındaki durumlarını
                    if (!who.equals(nick) && st != UserStatus.ONLINE && st != UserStatus.INVISIBLE)
                        send(Message.of(Command.STATUS, who, st));
                });
            }
            case MSG -> {
                String[] f = m.fields(2);                       // hedef, metin
                if (f[0].equals("ALL")) registry.broadcast(Message.of(Command.MSG, nick, "ALL", f[1]));
                else target(f[0]).send(Message.of(Command.MSG, nick, "PM", f[1]));
            }
            case AVATAR -> {                                      // base64 JPEG; boyutu satır sınırı (4096) keser
                String img = m.fields(1)[0];
                try { Base64.getDecoder().decode(img); }
                catch (IllegalArgumentException e) { throw new ProtocolException(ErrorCode.BAD_REQUEST); }
                registry.setAvatar(nick, img);
                send(Message.of(Command.OK, "AVATAR"));
                Message av = Message.of(Command.AVATAR, nick, img);
                if (registry.invisible(nick)) send(av);           // görünmezken yalnızca kendine
                else registry.broadcast(av);
            }
            case STATUS -> {                                      // ONLINE, DND, AFK, INVISIBLE
                UserStatus st = UserStatus.parse(m.fields(1)[0]);
                UserStatus old = registry.setStatus(nick, st);
                send(Message.of(Command.OK, "STATUS"));
                Message sm = Message.of(Command.STATUS, nick, st);
                boolean wasHidden = old == UserStatus.INVISIBLE, hidden = st == UserStatus.INVISIBLE;
                if (wasHidden != hidden) registry.broadcastUsers();   // görünmez olan listeden çıkar / geri gelir
                if (hidden) {
                    send(sm);
                    return true;
                }
                registry.broadcast(sm);
                String img = registry.avatars().get(nick);
                if (wasHidden && img != null)                     // listeye dönünce fotoğrafı tekrar görünsün
                    registry.broadcastExcept(nick, Message.of(Command.AVATAR, nick, img));
            }
            case LIST -> send(registry.usersMessageFor(nick));           // sadece isteyene
            case PING -> send(new Message(Command.PONG, m.rest()));
            case FILE_OFFER -> {                                 // alıcı, ad, boyut, port [ALL]
                String[] f = m.rest().split(" ");
                boolean toAll = f.length == 5 && f[4].equals("ALL");   // herkese açık sohbetten gönderildi
                if (f.length != 4 && !toAll) throw new ProtocolException(ErrorCode.BAD_REQUEST);
                String ip = socket.getInetAddress().getHostAddress();
                Message offer = toAll ? Message.of(Command.FILE_OFFER, nick, f[1], f[2], ip, f[3], "ALL")
                                      : Message.of(Command.FILE_OFFER, nick, f[1], f[2], ip, f[3]);
                target(f[0]).send(offer);
                send(Message.of(Command.OK, "FILE_OFFER"));
            }
            case FILE_ACCEPT, FILE_REJECT -> {                   // gönderen, ad
                String[] f = m.fields(2);
                target(f[0]).send(Message.of(m.command(), nick, f[1]));
                send(Message.of(Command.OK, m.command().name()));
            }
            case BYE -> { return false; }
            default -> throw new ProtocolException(ErrorCode.BAD_REQUEST);
        }
        return true;
    }

    private ClientHandler target(String n) throws ProtocolException {
        ClientHandler h = registry.get(n);
        if (h == null) throw new ProtocolException(ErrorCode.USER_NOT_FOUND);
        return h;
    }

    /** PresenceMonitor çağırır: soket kapanınca run() biter, finally listeyi günceller. */
    public void kick() {
        try { socket.close(); } catch (IOException ignored) {}
    }

    /** Aynı sokete iki thread aynı anda yazmasın diye synchronized. */
    public synchronized void send(Message m) {
        try {
            out.write(m.toLine());
            out.flush();
        } catch (IOException e) {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }
}
