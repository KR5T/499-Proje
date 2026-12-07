package edu.baskent.lanlink.client;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Base64;

/**
 * Profil fotoğrafını protokole sığacak hale getirir: ortadan kare kırpar, 64x64'e küçültür,
 * JPEG yapar ve base64'ler. "AVATAR <nick> <base64>" satırı 4096 bayt sınırını aşmasın diye
 * base64 en fazla {@link #MAX_BASE64} karakter olur; sığmazsa JPEG kalitesi düşürülür.
 */
public final class Avatars {
    private Avatars() {}

    public static final int SIZE = 64;
    public static final int MAX_BASE64 = 3_800;

    public static String encode(Path file) throws IOException {
        BufferedImage src = ImageIO.read(file.toFile());
        if (src == null) throw new IOException("Bu resim biçimi desteklenmiyor (JPG, PNG, GIF veya BMP seçin).");
        int side = Math.min(src.getWidth(), src.getHeight());
        int x = (src.getWidth() - side) / 2, y = (src.getHeight() - side) / 2;

        BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setColor(Color.WHITE);                                  // saydam PNG'ler siyah çıkmasın
        g.fillRect(0, 0, SIZE, SIZE);
        g.drawImage(src, 0, 0, SIZE, SIZE, x, y, x + side, y + side, null);
        g.dispose();

        for (float q = 0.9f; q > 0.15f; q -= 0.1f) {
            String b64 = Base64.getEncoder().encodeToString(jpeg(img, q));
            if (b64.length() <= MAX_BASE64) return b64;
        }
        throw new IOException("Resim yeterince küçültülemedi.");
    }

    private static byte[] jpeg(BufferedImage img, float quality) throws IOException {
        ImageWriter w = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam p = w.getDefaultWriteParam();
        p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        p.setCompressionQuality(quality);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
            w.setOutput(out);
            w.write(null, new IIOImage(img, null, null), p);
        } finally {
            w.dispose();
        }
        return bytes.toByteArray();
    }
}
