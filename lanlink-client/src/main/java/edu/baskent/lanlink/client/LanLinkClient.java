package edu.baskent.lanlink.client;

import edu.baskent.lanlink.common.Command;
import edu.baskent.lanlink.common.Constants;
import edu.baskent.lanlink.common.Message;
import edu.baskent.lanlink.common.Parser;
import edu.baskent.lanlink.common.ProtocolException;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

/**
 * Client'ın ağ kısmı: bağlanır, okuma thread'ini başlatır, gönderme metotlarını sunar.
 * GUI'den tamamen ayrıdır; gelen her şeyi {@link ClientListener} ile bildirir.
 */
public class LanLinkClient {
    public static final int RECONNECT_TRIES = 3;
    public static final int RECONNECT_DELAY_MS = 2_000;

    private final ClientListener listener;
    private Socket socket;
    private BufferedWriter out;
    private volatile boolean running;
    private volatile boolean closedByUser;
    private String host, nick;
    private int port;
    private HeartbeatSender heartbeat;
    private volatile String avatar;                           // base64 JPEG; JOIN onaylanınca gönderilir
    private volatile boolean joinOk, avatarPending;
    int heartbeatUdpPort = Constants.UDP_PORT;                // testler kendi UDP portunu ve
    long heartbeatIntervalMs = Constants.HEARTBEAT_INTERVAL_MS; // daha kısa aralığı verir

    public LanLinkClient(ClientListener l) { this.listener = l; }

    public void connect(String host, int port, String nick) throws IOException {
        this.host = host; this.port = port; this.nick = nick;
        closedByUser = false;
        joinOk = false;
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 3_000);   // 3 s bağlantı zaman aşımı
        socket.setTcpNoDelay(true);
        out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        running = true;
        Thread reader = new Thread(() -> readLoop(in), "lanlink-reader");
        reader.setDaemon(true);
        reader.start();
        send(Message.of(Command.JOIN, nick));
        stopHeartbeat();
        heartbeat = new HeartbeatSender(host, nick, heartbeatUdpPort, heartbeatIntervalMs);
    }

    private synchronized void stopHeartbeat() {
        if (heartbeat != null) { heartbeat.close(); heartbeat = null; }
    }

    /**
     * Kopan bağlantıyı aynı adres ve nick ile en fazla 3 kez, 2 saniye arayla yeniden kurar.
     * Sunucu eski kaydı henüz silmediyse ilk JOIN 409 alabilir; bekleme bunun içindir.
     */
    public boolean reconnect() {
        for (int i = 1; i <= RECONNECT_TRIES && !closedByUser; i++) {
            try {
                Thread.sleep(RECONNECT_DELAY_MS);
                connect(host, port, nick);
                return true;
            } catch (IOException e) {
                // bir sonraki deneme
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    public boolean closedByUser() { return closedByUser; }

    public String nick() { return nick; }

    private void readLoop(BufferedReader in) {
        try {
            String line;
            while (running && (line = in.readLine()) != null) {
                try { dispatch(Parser.parseLine(line)); }
                catch (ProtocolException | NumberFormatException e) { /* bozuk satırı atla */ }
            }
        } catch (IOException ignored) {
        } finally {
            running = false;
            stopHeartbeat();
            listener.onDisconnected();
        }
    }

    private void dispatch(Message m) throws ProtocolException {
        switch (m.command()) {
            case MSG -> {
                String[] f = m.fields(3);
                listener.onChat(f[0], f[1].equals("PM"), f[2]);
            }
            case USERS -> listener.onUsers(m.rest().isEmpty() ? List.of() : List.of(m.rest().split(",")));
            case ERR -> {
                String[] f = m.fields(2);
                if (avatarPending && f[0].equals("400")) {      // eski sunucu AVATAR'ı bilmiyor
                    avatarPending = false;
                    listener.onAvatarRejected();
                    return;
                }
                listener.onError(Integer.parseInt(f[0]), f[1]);
            }
            case PONG -> {
                String[] f = m.fields(2);
                listener.onRtt(Long.parseLong(f[0]), System.currentTimeMillis() - Long.parseLong(f[1]));
            }
            case FILE_OFFER -> {
                String[] f = m.fields(5);
                listener.onFileOffer(f[0], f[1], Long.parseLong(f[2]), f[3], Integer.parseInt(f[4]));
            }
            case FILE_ACCEPT, FILE_REJECT -> {
                String[] f = m.fields(2);
                listener.onFileAnswer(f[0], f[1], m.command() == Command.FILE_ACCEPT);
            }
            case OK -> {
                if (m.rest().equals("JOIN")) {                   // yeniden bağlanınca da fotoğraf tekrar gider
                    joinOk = true;
                    if (avatar != null) sendAvatarQuietly();
                } else if (m.rest().equals("AVATAR")) avatarPending = false;
            }
            case AVATAR -> {
                String[] f = m.fields(2);
                byte[] img;
                try { img = Base64.getDecoder().decode(f[1]); } catch (IllegalArgumentException e) { return; }
                listener.onAvatar(f[0], img);
            }
        }
    }

    public synchronized void send(Message m) throws IOException {
        out.write(m.toLine());
        out.flush();
    }

    public void sendChat(String to, String text) throws IOException { send(Message.of(Command.MSG, to, text)); }

    /** Profil fotoğrafını ayarlar; bağlıysa hemen, değilse JOIN onaylanınca gönderilir. */
    public void setAvatar(String base64) throws IOException {
        avatar = base64;
        if (joinOk && base64 != null) {
            avatarPending = true;
            send(Message.of(Command.AVATAR, base64));
        }
    }

    private void sendAvatarQuietly() {
        try {
            avatarPending = true;
            send(Message.of(Command.AVATAR, avatar));
        } catch (IOException ignored) { /* bağlantı koptuysa okuma döngüsü bildirir */ }
    }

    public void requestUsers() throws IOException { send(new Message(Command.LIST, "")); }

    public void ping(long seq) throws IOException { send(Message.of(Command.PING, seq, System.currentTimeMillis())); }

    /** FILE_OFFER <alıcı> <ad> <boyut> <dataPort>; sunucu gönderenin IP'sini ekleyip alıcıya iletir. */
    public void offerFile(String to, FileSender sender) throws IOException {
        send(Message.of(Command.FILE_OFFER, to, sender.name(), sender.size(), sender.port()));
    }

    /** Gelen teklife cevap: FILE_ACCEPT / FILE_REJECT <gönderen> <ad>. */
    public void answerFile(String from, String fileName, boolean accept) throws IOException {
        send(Message.of(accept ? Command.FILE_ACCEPT : Command.FILE_REJECT, from, fileName));
    }

    public void close() {
        closedByUser = true;
        running = false;
        stopHeartbeat();
        try { send(new Message(Command.BYE, "")); } catch (IOException ignored) {}
        try { socket.close(); } catch (IOException ignored) {}
    }
}
