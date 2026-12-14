package edu.baskent.lanlink.common;

/** Kontrol kanalındaki (TCP 5050) ve keşif kanalındaki (UDP 5051) bütün komutlar. */
public enum Command {
    DISCOVER, SERVER_HERE, HEARTBEAT,          // UDP 5051
    JOIN, MSG, LIST, USERS, PING, PONG,        // TCP 5050
    FILE_OFFER, FILE_ACCEPT, FILE_REJECT,
    AVATAR,                                    // profil fotoğrafı (base64 JPEG)
    STATUS,                                    // durum: ONLINE, DND, AFK, INVISIBLE
    OK, ERR, BYE
}
