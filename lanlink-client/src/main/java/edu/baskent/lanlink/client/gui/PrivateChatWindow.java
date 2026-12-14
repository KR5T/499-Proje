package edu.baskent.lanlink.client.gui;

import edu.baskent.lanlink.common.UserStatus;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Tek bir kişiyle özel sohbet penceresi. Ağ kodu yok: gönderme ve dosya işi LanLinkApp'e
 * geri çağrı olarak verilir. Bütün metotlar JavaFX thread'inde çağrılmalı.
 */
final class PrivateChatWindow {
    final String peer;
    final Stage stage = new Stage();
    private final ChatView log = new ChatView();
    private final TextField input = new TextField();
    private final Button send = new Button("Gönder");
    private final Button file = new Button("Dosya gönder");
    private final HBox header;
    private final Label state = new Label();

    PrivateChatWindow(String peer, Node avatar, Consumer<String> onSend, Runnable onFile) {
        this.peer = peer;
        input.setPromptText(peer + " kişisine özel mesaj, Enter ile gönderin");
        Runnable doSend = () -> {
            String text = input.getText().strip();
            if (text.isEmpty()) return;
            input.clear();
            onSend.accept(text);
        };
        input.setOnAction(e -> doSend.run());
        send.setOnAction(e -> doSend.run());
        file.setOnAction(e -> onFile.run());

        Label name = new Label(peer);
        name.getStyleClass().add("peer-name");
        state.getStyleClass().add("muted");
        header = new HBox(10, avatar, new VBox(2, name, state));
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(0, 0, 10, 0));

        HBox.setHgrow(input, Priority.ALWAYS);
        HBox inputRow = new HBox(8, input, send, file);
        inputRow.setAlignment(Pos.CENTER_LEFT);
        inputRow.setPadding(new Insets(10, 0, 0, 0));

        BorderPane root = new BorderPane(log, header, null, inputRow, null);
        root.setPadding(new Insets(12));
        stage.setScene(new Scene(root, 460, 400));
        stage.setTitle("Özel sohbet — " + peer);
        setPresence(true, UserStatus.ONLINE);
    }

    void append(String line) { log.appendText(line); }

    void appendImage(String caption, Path file) { log.appendImage(caption, file); }

    void setAvatar(Node avatar) { header.getChildren().set(0, avatar); }

    /** Kişi çıkınca (veya görünmez olunca) yazma kapanır, geri gelince açılır. */
    void setPresence(boolean online, UserStatus status) {
        state.setText(online ? LanLinkApp.statusText(status).toLowerCase(java.util.Locale.forLanguageTag("tr")) : "çevrimdışı");
        input.setDisable(!online);
        send.setDisable(!online);
        file.setDisable(!online);
    }

    void show() {
        stage.show();
        stage.toFront();
        input.requestFocus();
    }
}
