package edu.baskent.lanlink.client;

import edu.baskent.lanlink.common.UserStatus;

import java.util.List;

/** Ağ katmanının (LanLinkClient) dışarıya bildirdiği olaylar; CLI ve GUI bunu uygular. */
public interface ClientListener {
    void onChat(String from, boolean privateMsg, String text);
    void onUsers(List<String> users);
    void onError(int code, String reason);
    void onFileOffer(String from, String fileName, long size, String ip, int port);
    void onFileAnswer(String from, String fileName, boolean accepted);
    void onRtt(long seq, long rttMs);
    void onDisconnected();

    /** Bir kullanıcının profil fotoğrafı geldi (JPEG baytları). CLI kullanmaz. */
    default void onAvatar(String nick, byte[] image) {}

    /** Sunucu AVATAR komutunu tanımadı (eski sürüm sunucu). */
    default void onAvatarRejected() {}

    /** Dosya teklifi; toAll = gönderen bunu herkese açık sohbetten herkese yolladı. */
    default void onFileOffer(String from, String fileName, long size, String ip, int port, boolean toAll) {
        onFileOffer(from, fileName, size, ip, port);
    }

    /** Bir kullanıcının durumu değişti (çevrimiçi, rahatsız etmeyin, uzakta, görünmez). CLI kullanmaz. */
    default void onStatus(String nick, UserStatus status) {}

    /** Sunucu STATUS komutunu tanımadı (eski sürüm sunucu). */
    default void onStatusRejected() {}
}
