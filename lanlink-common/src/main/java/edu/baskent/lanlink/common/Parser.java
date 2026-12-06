package edu.baskent.lanlink.common;

import java.nio.charset.StandardCharsets;

/** Satır uzunluğunu, komut adını ve UDP önekini kontrol ederek metni {@link Message}'a çevirir. */
public final class Parser {
    private Parser() {}

    public static Message parseLine(String line) throws ProtocolException {
        if (line == null) throw new ProtocolException(ErrorCode.BAD_REQUEST);
        if (line.getBytes(StandardCharsets.UTF_8).length > Constants.MAX_LINE_BYTES)
            throw new ProtocolException(ErrorCode.LINE_TOO_LONG);
        line = line.strip();                       // olası \r ve boşlukları temizle
        if (line.isEmpty()) throw new ProtocolException(ErrorCode.BAD_REQUEST);
        String[] parts = line.split(" ", 2);
        Command c;
        try { c = Command.valueOf(parts[0]); }
        catch (IllegalArgumentException e) { throw new ProtocolException(ErrorCode.BAD_REQUEST); }
        return new Message(c, parts.length > 1 ? parts[1] : "");
    }

    /** UDP: LANLINK/1 ile başlamıyorsa null döner (yabancı broadcast'leri yoksay). */
    public static Message parseDatagram(String text) {
        if (text == null || !text.startsWith(Constants.UDP_PREFIX + " ")) return null;
        try { return parseLine(text.substring(Constants.UDP_PREFIX.length() + 1)); }
        catch (ProtocolException e) { return null; }
    }

    public static String toDatagram(Message m) {
        return Constants.UDP_PREFIX + " " + m.toLine().strip();
    }

    public static boolean validNick(String nick) {
        return nick != null && nick.matches(Constants.NICK_REGEX);
    }
}
