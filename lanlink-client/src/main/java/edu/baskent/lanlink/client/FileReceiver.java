package edu.baskent.lanlink.client;

import edu.baskent.lanlink.common.Constants;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.function.LongConsumer;

/** Alıcı taraf: kullanıcı kabul edince FILE_ACCEPT gönderilir ve receive() çağrılır. */
public final class FileReceiver {
    private FileReceiver() {}

    /**
     * Gönderenin veri portuna bağlanır, dosyayı targetDir'e yazar, SHA-256'yı karşılaştırır.
     * Hash tutmazsa dosya silinir ve false döner.
     */
    public static boolean receive(String ip, int port, Path targetDir, LongConsumer progress) throws Exception {
        Files.createDirectories(targetDir);
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(ip, port), 5_000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            String[] head = readLineRaw(in).split(" ");           // FILE <ad> <boyut>
            if (head.length != 3 || !head[0].equals("FILE")) throw new IOException("bad header");
            String name = Path.of(head[1]).getFileName().toString();   // "../" ile klasör dışına yazmayı engelle
            long size = Long.parseLong(head[2]);
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            Path out = targetDir.resolve(name);
            try (OutputStream fout = new BufferedOutputStream(Files.newOutputStream(out))) {
                byte[] block = new byte[Constants.FILE_BLOCK_BYTES];
                long left = size;
                while (left > 0) {                                      // tam size bayt; fazlası SHA256 satırıdır
                    int n = in.read(block, 0, (int) Math.min(block.length, left));
                    if (n == -1) throw new EOFException("transfer cut");
                    fout.write(block, 0, n);
                    sha.update(block, 0, n);
                    left -= n;
                    progress.accept(size - left);
                }
            }
            String trailer = readLineRaw(in);                           // SHA256 <hex>
            boolean ok = trailer.equals("SHA256 " + HexFormat.of().formatHex(sha.digest()));
            s.getOutputStream().write((ok ? "FILE_OK\n" : "FILE_BAD\n").getBytes(StandardCharsets.UTF_8));
            s.getOutputStream().flush();
            if (!ok) Files.deleteIfExists(out);
            return ok;
        }
    }

    /**
     * LF'ye kadar ham bayt okur. Veri bağlantısında BufferedReader kullanılmaz:
     * başlığı okurken dosyanın ilk baytlarını da kendi tamponuna çeker ve bunlar kaybolur.
     */
    static String readLineRaw(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1 && b != '\n') {
            buf.write(b);
            if (buf.size() > Constants.MAX_LINE_BYTES) throw new IOException("line too long");
        }
        if (b == -1 && buf.size() == 0) throw new EOFException();
        return buf.toString(StandardCharsets.UTF_8).strip();
    }
}
