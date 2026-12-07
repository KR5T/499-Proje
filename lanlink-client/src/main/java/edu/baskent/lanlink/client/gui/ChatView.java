package edu.baskent.lanlink.client.gui;

import javafx.geometry.Insets;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * Sohbet akışı: TextArea yerine alt alta satırlar; böylece metnin arasına resim de girebilir.
 * Gönderilen/alınan resim dosyaları küçük önizleme olarak görünür, tıklayınca büyük açılır.
 * Bütün metotlar JavaFX thread'inde çağrılmalı.
 */
final class ChatView extends ScrollPane {
    static final Set<String> IMAGE_EXT = Set.of("jpg", "jpeg", "png", "gif", "bmp");
    private static final double PREVIEW = 240;

    private final VBox lines = new VBox(4);

    ChatView() {
        lines.setPadding(new Insets(8));
        lines.getStyleClass().add("chat-lines");
        setContent(lines);
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        getStyleClass().add("chat-view");
        lines.heightProperty().addListener((o, old, h) -> setVvalue(1.0));   // hep en alta kaydır
    }

    static boolean isImage(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 && IMAGE_EXT.contains(fileName.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    /** Eski TextArea kodu "\n" ile bitirerek ekliyordu; sondaki satır sonu atılır. */
    void appendText(String text) {
        Label l = new Label(text.endsWith("\n") ? text.substring(0, text.length() - 1) : text);
        l.setWrapText(true);
        l.getStyleClass().add("chat-line");
        lines.getChildren().add(l);
    }

    /** Başlık satırı + tıklanabilir önizleme. Resim arka planda yüklenir, pencere donmaz. */
    void appendImage(String caption, Path file) {
        appendText(caption);
        Image img = new Image(file.toUri().toString(), PREVIEW * 2, PREVIEW * 2, true, true, true);
        ImageView view = new ImageView(img);
        view.setPreserveRatio(true);
        view.setFitWidth(PREVIEW);
        view.setFitHeight(PREVIEW);
        view.setSmooth(true);
        view.setCursor(Cursor.HAND);
        Tooltip.install(view, new Tooltip("Büyük görmek için tıklayın"));
        view.setOnMouseClicked(e -> openFull(file));
        lines.getChildren().add(view);
    }

    /** Resmi ayrı pencerede, ekrana sığacak boyutta gösterir. */
    private static void openFull(Path file) {
        ImageView full = new ImageView(new Image(file.toUri().toString(), true));
        full.setPreserveRatio(true);
        StackPane root = new StackPane(full);
        root.setStyle("-fx-background-color: black;");
        full.fitWidthProperty().bind(root.widthProperty());
        full.fitHeightProperty().bind(root.heightProperty());
        Stage s = new Stage();
        s.setTitle(file.getFileName().toString());
        s.setScene(new Scene(root, 800, 600));
        s.show();
    }
}
