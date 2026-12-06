package edu.baskent.lanlink.client;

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
}
