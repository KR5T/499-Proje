package edu.baskent.lanlink.client;

import edu.baskent.lanlink.client.gui.LanLinkApp;
import javafx.application.Application;

import java.util.Arrays;

/**
 * JAR'ın main sınıfı. Application'dan türeyen sınıf shaded JAR'da doğrudan main olursa
 * "JavaFX runtime components are missing" hatası verir; bu yüzden ayrı bir başlatıcı.
 */
public class Launcher {
    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");   // Avatars ImageIO kullanır; AWT pencere açmasın, JavaFX'le çakışmasın
        if (args.length > 0 && args[0].equals("--cli")) CliMain.main(Arrays.copyOfRange(args, 1, args.length));
        else Application.launch(LanLinkApp.class, args);
    }
}
