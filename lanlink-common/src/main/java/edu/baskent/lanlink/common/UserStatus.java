package edu.baskent.lanlink.common;

/**
 * Kullanıcının görünen durumu (STATUS komutu). Varsayılan ONLINE.
 * INVISIBLE: sunucu bu kullanıcıyı başkalarına giden USERS listesinden çıkarır; kullanıcı yine yazabilir.
 */
public enum UserStatus {
    ONLINE, DND, AFK, INVISIBLE;

    public static UserStatus parse(String s) throws ProtocolException {
        try { return valueOf(s); }
        catch (IllegalArgumentException e) { throw new ProtocolException(ErrorCode.BAD_REQUEST); }
    }
}
