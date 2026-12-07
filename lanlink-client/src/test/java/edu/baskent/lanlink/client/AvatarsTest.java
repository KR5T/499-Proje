package edu.baskent.lanlink.client;

import edu.baskent.lanlink.common.Constants;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Profil fotoğrafı her durumda 64x64'e iner ve AVATAR satırı 4096 bayta sığar. */
class AvatarsTest {
    @BeforeAll static void headless() { System.setProperty("java.awt.headless", "true"); }

    @Test void largeNoisyImageFitsProtocolLine(@TempDir Path dir) throws IOException {
        BufferedImage img = new BufferedImage(1200, 800, BufferedImage.TYPE_INT_RGB);
        Random rnd = new Random(1);
        for (int y = 0; y < img.getHeight(); y++)                 // gürültü: JPEG için en kötü durum
            for (int x = 0; x < img.getWidth(); x++) img.setRGB(x, y, rnd.nextInt());
        Path file = dir.resolve("foto.png");
        ImageIO.write(img, "png", file.toFile());

        String b64 = Avatars.encode(file);
        assertTrue(b64.length() <= Avatars.MAX_BASE64);
        String line = "AVATAR " + "n".repeat(16) + " " + b64;
        assertTrue(line.getBytes(StandardCharsets.UTF_8).length < Constants.MAX_LINE_BYTES);

        BufferedImage back = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(b64)));
        assertEquals(Avatars.SIZE, back.getWidth());
        assertEquals(Avatars.SIZE, back.getHeight());
    }

    @Test void nonImageIsRejected(@TempDir Path dir) throws IOException {
        Path file = Files.writeString(dir.resolve("not-image.png"), "merhaba");
        assertThrows(IOException.class, () -> Avatars.encode(file));
    }
}
