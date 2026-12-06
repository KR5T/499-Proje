package edu.baskent.lanlink.client;

/** Keşifte bulunan bir sunucu; discoveryMs = DISCOVER gönderiminden cevaba kadar geçen süre. */
public record ServerInfo(String ip, int port, String name, long discoveryMs) {}
