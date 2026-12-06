package edu.baskent.lanlink.common;

/**
 * Bir protokol satırı: komut + komuttan sonra gelen ham metin.
 * Alanlar ancak alan sayısını bilen kod {@link #fields(int)} çağırınca bölünür,
 * böylece serbest metin (sohbet) her zaman son alanda boşluklarıyla kalır.
 */
public record Message(Command command, String rest) {

    /** Tam n alan bekler; son alan boşluk içerebilir (ör. sohbet metni). */
    public String[] fields(int n) throws ProtocolException {
        if (n == 0) return new String[0];
        String[] f = rest.isEmpty() ? new String[0] : rest.split(" ", n);
        if (f.length != n) throw new ProtocolException(ErrorCode.BAD_REQUEST);
        return f;
    }

    public static Message of(Command c, Object... fields) {
        StringBuilder sb = new StringBuilder();
        for (Object f : fields) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(f);
        }
        return new Message(c, sb.toString());
    }

    /** Tek satır, LF ile biter. */
    public String toLine() {
        return command.name() + (rest.isEmpty() ? "" : " " + rest) + "\n";
    }
}
