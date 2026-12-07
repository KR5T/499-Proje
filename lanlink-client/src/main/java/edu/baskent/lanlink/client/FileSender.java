package edu.baskent.lanlink.client;

import edu.baskent.lanlink.common.Constants;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.function.LongConsumer;

/**
 * Gönderen taraf: FILE_OFFER'dan önce boş bir port açar, kabul gelince alıcı bu porta bağlanır.
 * Akış: "FILE <ad> <boyut>\n" + tam boyut kadar bayt (8 KB bloklar) + "SHA256 <hex>\n",
 * sonra alıcının "FILE_OK" / "FILE_BAD" cevabı okunur.
 */
public class FileSender implements AutoCloseable {
    private final ServerSocket dataServer;
    private final Path file;
    private final long size;
    private final String name;

    public FileSender(Path file) throws IOException {
        this(file, 0);                                                  // portu işletim sistemi seçer
    }

    /** Ölçümler için sabit veri portu (ör. 6001): ağ emülasyonu kuralı yalnızca bu portu yavaşlatır. */
    public FileSender(Path file, int dataPort) throws IOException {
        this.file = file;
        this.size = Files.size(file);
        this.name = file.getFileName().toString().replace(' ', '_');   // ad tek alan olmalı
        this.dataServer = new ServerSocket();
        dataServer.setReuseAddress(true);                               // tekrarlarda aynı port hemen açılabilsin
        dataServer.bind(new InetSocketAddress(dataPort));
        dataServer.setSoTimeout(60_000);                                // 60 s içinde bağlanılmazsa vazgeç
    }

    public int port() { return dataServer.getLocalPort(); }
    public String name() { return name; }
    public long size() { return size; }

    /** Ayrı bir thread'de çağırın. true = alıcı FILE_OK dedi. */
    public boolean sendAfterAccept(LongConsumer progress) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        long t0 = System.nanoTime();
        try (dataServer; Socket s = dataServer.accept();
             OutputStream out = new BufferedOutputStream(s.getOutputStream());
             InputStream fin = Files.newInputStream(file)) {
            out.write(("FILE " + name + " " + size + "\n").getBytes(StandardCharsets.UTF_8));
            byte[] block = new byte[Constants.FILE_BLOCK_BYTES];
            long sent = 0;
            int n;
            while ((n = fin.read(block)) != -1) {
                out.write(block, 0, n);
                sha.update(block, 0, n);
                sent += n;
                progress.accept(sent);
            }
            out.write(("SHA256 " + HexFormat.of().formatHex(sha.digest()) + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            boolean ok = FileReceiver.readLineRaw(s.getInputStream()).equals("FILE_OK");
            double sec = (System.nanoTime() - t0) / 1e9;
            ResultsLog.append("throughput.csv", "file,size_bytes,seconds,mbps,ok",
                    name + "," + size + "," + sec + "," + (size * 8 / sec / 1e6) + "," + ok);
            return ok;
        }
    }

    /** Teklif reddedilince portu kapatır. */
    @Override public void close() {
        try { dataServer.close(); } catch (IOException ignored) {}
    }
}
