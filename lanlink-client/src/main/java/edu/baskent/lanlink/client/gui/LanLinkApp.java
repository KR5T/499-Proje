package edu.baskent.lanlink.client.gui;

import edu.baskent.lanlink.client.ClientListener;
import edu.baskent.lanlink.client.Discovery;
import edu.baskent.lanlink.client.FileReceiver;
import edu.baskent.lanlink.client.FileSender;
import edu.baskent.lanlink.client.LanLinkClient;
import edu.baskent.lanlink.client.ServerInfo;
import edu.baskent.lanlink.common.Constants;
import edu.baskent.lanlink.common.Parser;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * JavaFX arayüzü: LanLinkClient'ın üstünde ince bir katman, kendi ağ kodu yok.
 * Kural: listener metotları okuma thread'inde çalışır, ekrana her dokunuş Platform.runLater içinde;
 * ağ işi (keşif, bağlanma, dosya) ise io havuzunda, yoksa pencere donar.
 */
public class LanLinkApp extends Application implements ClientListener {
    static final Path DOWNLOADS = Path.of("downloads");

    private final ExecutorService io = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "lanlink-gui-io");
        t.setDaemon(true);
        return t;
    });
    private final Map<String, FileSender> sending = new ConcurrentHashMap<>();   // "alıcı/ad" → bekleyen gönderim
    private final AtomicLong pingSeq = new AtomicLong();

    private Stage stage;
    private LanLinkClient client;
    private String myNick;
    private volatile boolean joined;

    // Bağlan ekranı
    private final ObservableList<ServerInfo> servers = FXCollections.observableArrayList();
    private final ListView<ServerInfo> serverList = new ListView<>(servers);
    private final TextField manualIp = new TextField();
    private final TextField nickField = new TextField();
    private final Button connectBtn = new Button("Bağlan");
    private final Button refreshBtn = new Button("Yenile");
    private final Label connectStatus = new Label();

    // Sohbet ekranı
    private final ObservableList<String> users = FXCollections.observableArrayList();
    private final ListView<String> userList = new ListView<>(users);
    private final TextArea chat = new TextArea();
    private final TextField input = new TextField();
    private final Label target = new Label();
    private final ProgressBar progress = new ProgressBar(0);
    private final Label transferStatus = new Label();
    private final Label status = new Label();

    @Override public void start(Stage stage) {
        this.stage = stage;
        stage.setTitle("LANLink");
        stage.setScene(new Scene(connectScreen(), 460, 420));
        stage.setOnCloseRequest(e -> {               // BYE gitsin, kullanıcı listeden hemen düşsün
            if (client != null) client.close();
            io.shutdownNow();
            Platform.exit();
        });
        stage.show();
        discover();
    }

    // ---------- Bağlan ekranı ----------

    private VBox connectScreen() {
        serverList.setPlaceholder(new Label("Sunucu aranıyor..."));
        serverList.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(ServerInfo s, boolean empty) {
                super.updateItem(s, empty);
                setText(empty || s == null ? null
                        : "'" + s.name() + "'  " + s.ip() + ":" + s.port() + "   (" + s.discoveryMs() + " ms)");
            }
        });
        serverList.setPrefHeight(150);
        serverList.getSelectionModel().selectedItemProperty().addListener((o, old, s) -> {
            if (s != null) manualIp.clear();
        });
        manualIp.setPromptText("Bulunamazsa IP yazın, ör. 192.168.1.20");
        manualIp.textProperty().addListener((o, old, v) -> {
            if (!v.isBlank()) serverList.getSelectionModel().clearSelection();
        });
        nickField.setPromptText("3–16 harf, rakam veya _");
        refreshBtn.setOnAction(e -> discover());
        connectBtn.setDefaultButton(true);
        connectBtn.setOnAction(e -> connect());
        connectBtn.setMaxWidth(Double.MAX_VALUE);
        connectStatus.setWrapText(true);

        Label title = new Label("LANLink");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold;");
        HBox serversHeader = new HBox(8, new Label("Bulunan sunucular"), spacer(), refreshBtn);
        serversHeader.setAlignment(Pos.CENTER_LEFT);

        VBox box = new VBox(10, title, serversHeader, serverList,
                new Label("Manuel IP"), manualIp, new Label("Takma ad"), nickField, connectBtn, connectStatus);
        box.setPadding(new Insets(16));
        return box;
    }

    private void discover() {
        refreshBtn.setDisable(true);
        servers.clear();
        serverList.setPlaceholder(new Label("Sunucu aranıyor..."));
        io.execute(() -> {
            List<ServerInfo> found;
            try { found = Discovery.discover(); } catch (Exception e) { found = List.of(); }
            List<ServerInfo> result = found;
            Platform.runLater(() -> {
                servers.setAll(result);
                serverList.setPlaceholder(new Label("Sunucu bulunamadı. Manuel IP girin veya Yenile'ye basın."));
                if (!result.isEmpty()) serverList.getSelectionModel().selectFirst();
                refreshBtn.setDisable(false);
            });
        });
    }

    private void connect() {
        String nick = nickField.getText().strip();
        if (!Parser.validNick(nick)) {
            connectStatus.setText("Takma ad 3–16 karakter olmalı: harf, rakam veya _ (Türkçe karakter ve boşluk yok).");
            return;
        }
        ServerInfo sel = serverList.getSelectionModel().getSelectedItem();
        String host = !manualIp.getText().isBlank() ? manualIp.getText().strip() : sel != null ? sel.ip() : null;
        int port = manualIp.getText().isBlank() && sel != null ? sel.port() : Constants.TCP_PORT;
        if (host == null) {
            connectStatus.setText("Listeden bir sunucu seçin veya IP yazın.");
            return;
        }
        connectBtn.setDisable(true);
        connectStatus.setText("Bağlanılıyor: " + host + "...");
        myNick = nick;
        joined = false;
        io.execute(() -> {
            try {
                client = new LanLinkClient(this);
                client.connect(host, port, nick);       // başarı: ilk USERS gelince sohbet ekranı açılır
            } catch (Exception e) {
                Platform.runLater(() -> {
                    connectStatus.setText("Bağlanılamadı: " + e.getMessage());
                    connectBtn.setDisable(false);
                });
            }
        });
    }

    // ---------- Sohbet ekranı ----------

    private BorderPane chatScreen() {
        userList.setPlaceholder(new Label("Kimse yok"));
        userList.setPrefWidth(160);
        userList.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(String u, boolean empty) {
                super.updateItem(u, empty);
                setText(empty || u == null ? null : u.equals(myNick) ? u + " (sen)" : u);
            }
        });
        userList.getSelectionModel().selectedItemProperty().addListener((o, old, u) -> updateTarget());
        Button everyone = new Button("Herkese yaz");
        everyone.setMaxWidth(Double.MAX_VALUE);
        everyone.setOnAction(e -> userList.getSelectionModel().clearSelection());
        VBox left = new VBox(8, new Label("Çevrimiçi"), userList, everyone);
        VBox.setVgrow(userList, Priority.ALWAYS);
        left.setPadding(new Insets(0, 10, 0, 0));

        chat.setEditable(false);
        chat.setWrapText(true);

        input.setPromptText("Mesaj yazın, Enter ile gönderin");
        input.setOnAction(e -> sendChat());
        Button send = new Button("Gönder");
        send.setOnAction(e -> sendChat());
        Button file = new Button("Dosya gönder");
        file.setOnAction(e -> chooseAndOffer());
        Button ping = new Button("Ping");
        ping.setOnAction(e -> io.execute(() -> {
            try { client.ping(pingSeq.incrementAndGet()); } catch (Exception ex) { onError(500, ex.getMessage()); }
        }));
        HBox.setHgrow(input, Priority.ALWAYS);
        HBox inputRow = new HBox(8, target, input, send, file, ping);
        inputRow.setAlignment(Pos.CENTER_LEFT);

        progress.setMaxWidth(Double.MAX_VALUE);
        progress.setVisible(false);
        HBox.setHgrow(progress, Priority.ALWAYS);
        HBox transferRow = new HBox(8, transferStatus, progress);
        transferRow.setAlignment(Pos.CENTER_LEFT);
        status.setStyle("-fx-text-fill: gray;");

        VBox bottom = new VBox(8, inputRow, transferRow, status);
        bottom.setPadding(new Insets(10, 0, 0, 0));

        BorderPane root = new BorderPane(chat, null, null, bottom, left);
        root.setPadding(new Insets(12));
        updateTarget();
        return root;
    }

    private void showChat() {
        stage.setScene(new Scene(chatScreen(), 820, 540));
        stage.setTitle("LANLink — " + myNick);
        status.setText("Bağlı. İndirilen dosyalar: " + DOWNLOADS.toAbsolutePath());
        input.requestFocus();
    }

    /** Listede kişi seçiliyse mesaj PM gider, değilse ALL. */
    private String selectedUser() {
        String u = userList.getSelectionModel().getSelectedItem();
        return u == null || u.equals(myNick) ? null : u;
    }

    private void updateTarget() {
        String u = selectedUser();
        target.setText(u == null ? "Herkese:" : u + " (özel):");
        target.setStyle(u == null ? "" : "-fx-font-weight: bold;");
    }

    private void sendChat() {
        String text = input.getText().strip();
        if (text.isEmpty()) return;
        String to = selectedUser();
        input.clear();
        io.execute(() -> {
            try {
                client.sendChat(to == null ? "ALL" : to, text);
                if (to != null) Platform.runLater(() -> chat.appendText("[PM → " + to + "] " + text + "\n"));
            } catch (Exception e) { onError(500, e.getMessage()); }
        });
    }

    /** FileChooser → FileSender açar → FILE_OFFER; cevap onFileAnswer'da gelir. */
    private void chooseAndOffer() {
        String to = selectedUser();
        if (to == null) {
            info("Önce soldaki listeden dosyayı göndereceğiniz kişiyi seçin.");
            return;
        }
        File f = new FileChooser().showOpenDialog(stage);
        if (f == null) return;
        io.execute(() -> {
            try {
                FileSender sender = new FileSender(f.toPath());
                sending.put(to + "/" + sender.name(), sender);
                client.offerFile(to, sender);
                Platform.runLater(() -> chat.appendText("» " + to + " kişisine dosya teklifi: " + sender.name()
                        + " (" + human(sender.size()) + "). Cevap bekleniyor...\n"));
            } catch (Exception e) { onError(500, e.getMessage()); }
        });
    }

    // ---------- ClientListener (okuma thread'inden çağrılır) ----------

    @Override public void onChat(String from, boolean pm, String text) {
        Platform.runLater(() -> chat.appendText((pm ? "[PM] " : "") + from + ": " + text + "\n"));
    }

    @Override public void onUsers(List<String> list) {
        Platform.runLater(() -> {
            if (!joined) {
                joined = true;
                showChat();
            }
            String keep = userList.getSelectionModel().getSelectedItem();
            users.setAll(list);
            if (keep != null && list.contains(keep)) userList.getSelectionModel().select(keep);
            updateTarget();
        });
    }

    @Override public void onError(int code, String reason) {
        Platform.runLater(() -> {
            if (!joined) {                                 // JOIN reddedildi: bağlan ekranında kal
                connectStatus.setText(code == 409 ? "Bu isim alınmış, başka bir takma ad seçin."
                                                  : "Sunucu reddetti: " + code + " " + reason);
                connectBtn.setDisable(false);
                LanLinkClient c = client;
                if (c != null) io.execute(c::close);
                return;
            }
            String msg = switch (code) {
                case 404 -> "Kullanıcı bulunamadı (çıkmış olabilir).";
                case 413 -> "Mesaj çok uzun (en fazla 4096 bayt).";
                default -> "Hata " + code + " " + reason;
            };
            chat.appendText("! " + msg + "\n");
        });
    }

    @Override public void onFileOffer(String from, String name, long size, String ip, int port) {
        Platform.runLater(() -> {
            Alert a = new Alert(Alert.AlertType.CONFIRMATION,
                    from + " size bir dosya gönderiyor:\n\n" + name + " (" + human(size) + ")\n\nKabul ediyor musunuz?",
                    ButtonType.YES, ButtonType.NO);
            a.setTitle("Dosya teklifi");
            a.setHeaderText(null);
            a.initOwner(stage);
            boolean yes = a.showAndWait().filter(b -> b == ButtonType.YES).isPresent();
            chat.appendText((yes ? "« Kabul edildi: " : "« Reddedildi: ") + name + " (" + from + ")\n");
            io.execute(() -> {
                try {
                    client.answerFile(from, name, yes);
                    if (!yes) return;
                    startProgress("Alınıyor: " + name);
                    boolean ok = FileReceiver.receive(ip, port, DOWNLOADS,
                            done -> Platform.runLater(() -> progress.setProgress(size == 0 ? 1 : (double) done / size)));
                    finishProgress(ok ? "« " + name + " alındı, SHA-256 eşleşti: " + DOWNLOADS.resolve(name).toAbsolutePath()
                                      : "« " + name + " SHA-256 TUTMADI, dosya silindi.");
                } catch (Exception e) {
                    finishProgress("« " + name + " alınamadı: " + e.getMessage());
                }
            });
        });
    }

    @Override public void onFileAnswer(String from, String name, boolean accepted) {
        FileSender sender = sending.remove(from + "/" + name);
        if (sender == null) return;
        if (!accepted) {
            sender.close();
            Platform.runLater(() -> chat.appendText("» " + from + " dosyayı reddetti: " + name + "\n"));
            return;
        }
        Platform.runLater(() -> chat.appendText("» " + from + " kabul etti, gönderiliyor: " + name + "\n"));
        io.execute(() -> {
            try {
                startProgress("Gönderiliyor: " + name);
                long size = sender.size();
                boolean ok = sender.sendAfterAccept(
                        done -> Platform.runLater(() -> progress.setProgress(size == 0 ? 1 : (double) done / size)));
                finishProgress(ok ? "» " + name + " gönderildi, SHA-256 eşleşti." : "» " + name + " gönderildi ama SHA-256 TUTMADI.");
            } catch (Exception e) {
                finishProgress("» " + name + " gönderilemedi: " + e.getMessage());
            }
        });
    }

    @Override public void onRtt(long seq, long rttMs) {
        Platform.runLater(() -> status.setText("RTT #" + seq + ": " + rttMs + " ms"));
    }

    @Override public void onDisconnected() {
        LanLinkClient c = client;
        if (c == null || c.closedByUser() || !joined) return;
        Platform.runLater(() -> {
            chat.appendText("! Bağlantı koptu, yeniden deneniyor...\n");
            status.setText("Yeniden bağlanılıyor...");
        });
        io.execute(() -> {
            boolean ok = c.reconnect();
            Platform.runLater(() -> {
                if (ok) {
                    chat.appendText("! Yeniden bağlandı.\n");
                    status.setText("Bağlı.");
                } else {
                    joined = false;
                    stage.setScene(new Scene(connectScreen(), 460, 420));
                    stage.setTitle("LANLink");
                    connectBtn.setDisable(false);
                    connectStatus.setText("Sunucuyla bağlantı kesildi.");
                    discover();
                }
            });
        });
    }

    // ---------- yardımcılar ----------

    private void startProgress(String text) {
        Platform.runLater(() -> {
            transferStatus.setText(text);
            progress.setProgress(0);
            progress.setVisible(true);
        });
    }

    private void finishProgress(String chatLine) {
        Platform.runLater(() -> {
            chat.appendText(chatLine + "\n");
            transferStatus.setText("");
            progress.setVisible(false);
        });
    }

    private void info(String text) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, text, ButtonType.OK);
        a.setHeaderText(null);
        a.initOwner(stage);
        a.showAndWait();
    }

    private static HBox spacer() {
        HBox s = new HBox();
        HBox.setHgrow(s, Priority.ALWAYS);
        return s;
    }

    static String human(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        return String.format("%.1f MB", bytes / (1024.0 * 1024));
    }
}
