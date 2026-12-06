package edu.baskent.lanlink.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Ölçüm sonuçlarını results/ klasörüne CSV satırı olarak ekler (RTT, throughput). */
public final class ResultsLog {
    private ResultsLog() {}

    public static Path dir = Path.of("results");

    /** Dosya yoksa önce başlık satırını yazar, sonra satırı ekler. */
    public static synchronized void append(String file, String header, String row) {
        try {
            Files.createDirectories(dir);
            Path p = dir.resolve(file);
            if (Files.notExists(p)) Files.writeString(p, header + "\n", StandardCharsets.UTF_8);
            Files.writeString(p, row + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("results/" + file + " yazılamadı: " + e.getMessage());
        }
    }
}
