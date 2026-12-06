package edu.baskent.lanlink.common;

/** Sunucunun ERR satırında döndürdüğü hata kodları (HTTP'ye benzer numaralar). */
public enum ErrorCode {
    BAD_REQUEST(400), NOT_JOINED(401), USER_NOT_FOUND(404),
    NICK_TAKEN(409), LINE_TOO_LONG(413), SERVER_ERROR(500);

    public final int code;

    ErrorCode(int code) { this.code = code; }

    /** Örn. "ERR 409 NICK_TAKEN" (satır sonu yok). */
    public String toLine() { return "ERR " + code + " " + name(); }
}
