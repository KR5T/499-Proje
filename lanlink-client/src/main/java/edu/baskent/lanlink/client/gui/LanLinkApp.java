package edu.baskent.lanlink.client.gui;

import edu.baskent.lanlink.client.Avatars;
import edu.baskent.lanlink.client.ClientListener;
import edu.baskent.lanlink.client.Discovery;
import edu.baskent.lanlink.client.FileReceiver;
import edu.baskent.lanlink.client.FileSender;
import edu.baskent.lanlink.client.LanLinkClient;
import edu.baskent.lanlink.client.ServerInfo;
import edu.baskent.lanlink.common.Constants;
import edu.baskent.lanlink.common.Parser;
import edu.baskent.lanlink.common.UserStatus;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.InputEvent;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.prefs.Preferences;

/**
 * JavaFX arayüzü: LanLinkClient'ın üstünde ince bir katman, kendi ağ kodu yok.
 * Kural: listener metotları okuma thread'inde çalışır, ekrana her dokunuş Platform.runLater içinde;
 * ağ işi (keşif, bağlanma, dosya, fotoğraf küçültme) ise io havuzunda, yoksa pencere donar.
 * Ana pencere herkese açık sohbettir; özel mesajlar kişi başına ayrı pencerede ({@link PrivateChatWindow}) akar.
 */
public class LanLinkApp extends Application implements ClientListener {
    static final Path DOWNLOADS = Path.of("downloads");
    private static final String CSS = LanLinkApp.class.getResource("lanlink.css").toExternalForm();

    private final ExecutorService io = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "lanlink-gui-io");
        t.setDaemon(true);
        return t;
    });
    private final Map<String, FileSender> sending = new ConcurrentHashMap<>();   // "alıcı/ad" → bekleyen gönderim
    private final Map<String, Path> sendingPaths = new ConcurrentHashMap<>();   // aynı anahtar → kaynak dosya (resimse sohbette gösterilir)
    private final Set<String> publicSends = ConcurrentHashMap.newKeySet();       // "alıcı/ad": herkese açık sohbetten gönderilenler
    static final long AFK_AFTER_MS = 5 * 60_000;                                 // 5 dk hareketsizlik → otomatik Uzakta
    private final AtomicLong pingSeq = new AtomicLong();
    private final Preferences prefs = Preferences.userNodeForPackage(LanLinkApp.class);  // tema ve fotoğraf hatırlanır

    private Stage stage;
    private LanLinkClient client;
    private String myNick;
    private volatile boolean joined;
    private boolean dark;
    private String myAvatar;                                          // base64 JPEG, yoksa null

    // Yalnızca JavaFX thread'inden dokunulur
    private final Map<String, Image> avatars = new HashMap<>();                   // nick → fotoğraf
    private final Map<String, PrivateChatWindow> pms = new HashMap<>();           // nick → özel pencere (gizliyken de geçmişi tutar)
    private final Map<String, Integer> unread = new HashMap<>();                  // nick → kapalı pencereye gelen okunmamış sayısı
    private final Map<String, UserStatus> statuses = new HashMap<>();             // nick → durum (yoksa çevrimiçi)
    private final Set<String> muted = new TreeSet<>();                            // susturulanlar; mesajları gösterilmez
    private UserStatus myStatus = UserStatus.ONLINE;
    private boolean autoAfk;                                                      // Uzakta'ya hareketsizlikten geçildi
    private boolean settingStatusBox;
    private volatile long lastActivity = System.currentTimeMillis();

    // Bağlan ekranı
    private final ObservableList<ServerInfo> servers = FXCollections.observableArrayList();
    private final ListView<ServerInfo> serverList = new ListView<>(servers);
    private final TextField manualIp = new TextField();
    private final TextField nickField = new TextField();
    private final Button connectBtn = new Button("Bağlan");
    private final Button refreshBtn = new Button("Yenile");
    private final Label connectStatus = new Label();
    private final StackPane connectAvatar = new StackPane();

    // Sohbet ekranı
    private final ObservableList<String> users = FXCollections.observableArrayList();
    private final ListView<String> userList = new ListView<>(users);
    private final ChatView chat = new ChatView();                 // metin + resim önizlemeleri
    private final TextField input = new TextField();
    private final ProgressBar progress = new ProgressBar(0);
    private final Label transferStatus = new Label();
    private final Label status = new Label();
    private final ComboBox<UserStatus> statusBox = new ComboBox<>(FXCollections.observableArrayList(UserStatus.values()));
    private final Button muteBtn = new Button("Sustur");

    @Override public void start(Stage stage) {
        this.stage = stage;
        dark = prefs.getBoolean("darkTheme", false);
        myAvatar = prefs.get("avatar", null);
        try { myStatus = UserStatus.valueOf(prefs.get("status", "ONLINE")); } catch (IllegalArgumentException e) { myStatus = UserStatus.ONLINE; }
        for (String m : prefs.get("muted", "").split(",")) if (!m.isBlank()) muted.add(m);
        stage.addEventFilter(InputEvent.ANY, e -> activity());     // fare/klavye: Uzakta'dan dönüş
        Timeline idle = new Timeline(new KeyFrame(Duration.seconds(15), e -> checkIdle()));
        idle.setCycleCount(Timeline.INDEFINITE);
        idle.play();
        stage.setTitle("LANLink");
        stage.setScene(themed(new Scene(connectScreen(), 460, 540)));
        stage.setOnCloseRequest(e -> {               // BYE gitsin, kullanıcı listeden hemen düşsün
            if (client != null) client.close();
            io.shutdownNow();
            Platform.exit();
        });
        stage.show();
        discover();
    }

    // ---------- Tema ----------

    private Scene themed(Scene s) {
        theme(s.getRoot());
        return s;
    }

    /** Kök düğüme stil dosyasını ekler; koyu temada "dark" sınıfını koyar (bkz. lanlink.css). */
    private void theme(Parent root) {
        if (!root.getStylesheets().contains(CSS)) root.getStylesheets().add(CSS);
        root.getStyleClass().remove("dark");
        if (dark) root.getStyleClass().add("dark");
    }

    private Button themeButton() {
        Button b = new Button(dark ? "Açık tema" : "Koyu tema");
        b.setOnAction(e -> {
            dark = !dark;
            prefs.putBoolean("darkTheme", dark);
            theme(stage.getScene().getRoot());
            pms.values().forEach(w -> theme(w.stage.getScene().getRoot()));
            b.setText(dark ? "Açık tema" : "Koyu tema");
        });
        return b;
    }

    // ---------- Profil fotoğrafı ----------

    /** Fotoğraf varsa yuvarlak resim, yoksa renkli daire içinde baş harf. */
    private static Node avatarNode(String nick, Image img, double radius) {
        Circle c = new Circle(radius);
        if (img != null) {
            c.setFill(new ImagePattern(img));
            return c;
        }
        String n = nick == null ? "" : nick.strip();
        c.setFill(Color.hsb(Math.floorMod(n.hashCode(), 360), 0.55, 0.72));
        Label l = new Label(n.isEmpty() ? "?" : n.substring(0, 1).toUpperCase());
        l.getStyleClass().add("avatar-initial");
        l.setStyle("-fx-font-size: " + Math.round(radius * 0.95) + "px;");
        return new StackPane(c, l);
    }

    private Node avatarOf(String nick, double radius) { return avatarNode(nick, avatars.get(nick), radius); }

    private static Image decode(String base64) {
        return new Image(new ByteArrayInputStream(Base64.getDecoder().decode(base64)));
    }

    private void refreshConnectAvatar() {
        connectAvatar.getChildren().setAll(
                avatarNode(nickField.getText(), myAvatar == null ? null : decode(myAvatar), 26));
    }

    private void chooseAvatar() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Profil fotoğrafı seç");
        fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Resimler", "*.jpg", "*.jpeg", "*.png", "*.gif", "*.bmp"));
        File f = fc.showOpenDialog(stage);
        if (f == null) return;
        io.execute(() -> {
            try {
                String b64 = Avatars.encode(f.toPath());          // 64x64 JPEG, protokol satırına sığar
                Platform.runLater(() -> setMyAvatar(b64));
                LanLinkClient c = client;
                if (c != null && joined) c.setAvatar(b64);         // sunucu herkese iletir
            } catch (Exception e) {
                Platform.runLater(() -> info("Fotoğraf yüklenemedi: " + e.getMessage()));
            }
        });
    }

    private void setMyAvatar(String b64) {
        myAvatar = b64;
        if (b64 == null) prefs.remove("avatar");
        else prefs.put("avatar", b64);
        if (joined && myNick != null) {
            if (b64 == null) avatars.remove(myNick);
            else avatars.put(myNick, decode(b64));
            userList.refresh();
        }
        refreshConnectAvatar();
    }

    // ---------- Durum (çevrimiçi / rahatsız etmeyin / uzakta / görünmez) ----------

    static String statusText(UserStatus s) {
        return switch (s) {
            case ONLINE -> "Çevrimiçi";
            case DND -> "Rahatsız etmeyin";
            case AFK -> "Uzakta (AFK)";
            case INVISIBLE -> "Görünmez";
        };
    }

    /** Renkli nokta: yeşil çevrimiçi, kırmızı rahatsız etmeyin, sarı uzakta, renksiz halka görünmez (renkler lanlink.css'te). */
    static Circle statusDot(UserStatus s, double radius) {
        Circle c = new Circle(radius);
        c.getStyleClass().addAll("status-dot", switch (s) {
            case ONLINE -> "online";
            case DND -> "dnd";
            case AFK -> "afk";
            case INVISIBLE -> "invisible";
        });
        return c;
    }

    private UserStatus statusOf(String nick) { return statuses.getOrDefault(nick, UserStatus.ONLINE); }

    /** Avatar + sağ altta durum noktası. */
    private Node avatarWithStatus(String nick, double radius) {
        Circle dot = statusDot(statusOf(nick), Math.max(4, radius * 0.36));
        StackPane p = new StackPane(avatarOf(nick, radius), dot);
        StackPane.setAlignment(dot, Pos.BOTTOM_RIGHT);
        p.setMaxSize(radius * 2, radius * 2);
        return p;
    }

    private void setupStatusBox() {
        statusBox.setCellFactory(v -> statusCell());
        statusBox.setButtonCell(statusCell());
        statusBox.setMaxWidth(Double.MAX_VALUE);
        settingStatusBox = true;
        statusBox.setValue(myStatus);
        settingStatusBox = false;
        statusBox.valueProperty().addListener((o, old, v) -> {
            if (!settingStatusBox && v != null) applyStatus(v, true);
        });
    }

    private static ListCell<UserStatus> statusCell() {
        return new ListCell<>() {
            @Override protected void updateItem(UserStatus s, boolean empty) {
                super.updateItem(s, empty);
                setText(empty || s == null ? null : statusText(s));
                setGraphic(empty || s == null ? null : statusDot(s, 5));
            }
        };
    }

    /** manual = kullanıcı seçti (hatırlanır); değilse hareketsizlikten otomatik Uzakta / geri dönüş. */
    private void applyStatus(UserStatus s, boolean manual) {
        if (manual) {
            autoAfk = false;
            prefs.put("status", s.name());
        }
        myStatus = s;
        settingStatusBox = true;
        statusBox.setValue(s);
        settingStatusBox = false;
        if (joined && myNick != null) {
            statuses.put(myNick, s);
            userList.refresh();
        }
        LanLinkClient c = client;
        if (c != null && joined) io.execute(() -> {
            try { c.setStatus(s); } catch (Exception e) { onError(500, e.getMessage()); }
        });
    }

    /** Herhangi bir fare/klavye olayı; otomatik Uzakta'daysak Çevrimiçi'ne döner. */
    private void activity() {
        lastActivity = System.currentTimeMillis();
        if (autoAfk) {
            autoAfk = false;
            applyStatus(UserStatus.ONLINE, false);
        }
    }

    private void checkIdle() {
        if (joined && myStatus == UserStatus.ONLINE && System.currentTimeMillis() - lastActivity > AFK_AFTER_MS) {
            applyStatus(UserStatus.AFK, false);
            autoAfk = true;
        }
    }

    // ---------- Susturma ----------

    private void toggleMute(String u) {
        if (u == null || u.equals(myNick)) return;
        boolean now = !muted.remove(u);
        if (now) muted.add(u);
        prefs.put("muted", String.join(",", muted));
        userList.refresh();
        updateMuteBtn();
        chat.appendText(now ? "! " + u + " susturuldu: mesajları ve dosya teklifleri size gösterilmeyecek."
                            : "! " + u + " için susturma kaldırıldı.");
    }

    private void updateMuteBtn() {
        String u = selectedUser();
        muteBtn.setDisable(u == null);
        muteBtn.setText(u != null && muted.contains(u) ? "Susturmayı kaldır" : "Sustur");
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
        nickField.textProperty().addListener((o, old, v) -> { if (myAvatar == null) refreshConnectAvatar(); });
        refreshBtn.setOnAction(e -> discover());
        connectBtn.setDefaultButton(true);
        connectBtn.setOnAction(e -> connect());
        connectBtn.setMaxWidth(Double.MAX_VALUE);
        connectStatus.setWrapText(true);

        Label title = new Label("LANLink");
        title.getStyleClass().add("title");
        HBox titleRow = new HBox(8, title, spacer(), themeButton());
        titleRow.setAlignment(Pos.CENTER_LEFT);
        HBox serversHeader = new HBox(8, new Label("Bulunan sunucular"), spacer(), refreshBtn);
        serversHeader.setAlignment(Pos.CENTER_LEFT);

        refreshConnectAvatar();
        Button choosePhoto = new Button("Fotoğraf seç");
        choosePhoto.setOnAction(e -> chooseAvatar());
        Button removePhoto = new Button("Kaldır");
        removePhoto.setOnAction(e -> setMyAvatar(null));
        Label photoHint = new Label("Profil fotoğrafı (isteğe bağlı)");
        HBox photoRow = new HBox(12, connectAvatar, new VBox(6, photoHint, new HBox(8, choosePhoto, removePhoto)));
        photoRow.setAlignment(Pos.CENTER_LEFT);

        VBox box = new VBox(10, titleRow, serversHeader, serverList,
                new Label("Manuel IP"), manualIp, new Label("Takma ad"), nickField, photoRow, connectBtn, connectStatus);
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
        avatars.clear();
        String avatar = myAvatar;
        UserStatus st = myStatus;
        statuses.clear();
        io.execute(() -> {
            try {
                client = new LanLinkClient(this);
                client.setAvatar(avatar);                // JOIN onaylanınca kendiliğinden gönderilir
                client.setStatus(st);                    // çevrimiçi değilse o da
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
        userList.setPrefWidth(190);
        userList.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(String u, boolean empty) {
                super.updateItem(u, empty);
                setText(null);
                if (empty || u == null) {
                    setGraphic(null);
                    return;
                }
                Label name = new Label(u.equals(myNick) ? u + " (sen)" : u);
                name.textFillProperty().bind(textFillProperty());   // seçilince hücreyle birlikte renk değiştirsin
                HBox row = new HBox(8, avatarWithStatus(u, 14), name);
                if (muted.contains(u)) {
                    Label m = new Label("susturuldu");
                    m.getStyleClass().add("muted-tag");
                    row.getChildren().add(m);
                }
                row.getChildren().add(spacer());
                row.setAlignment(Pos.CENTER_LEFT);
                setTooltip(new Tooltip(statusText(statusOf(u))));
                if (u.equals(myNick)) setContextMenu(null);
                else {
                    MenuItem pm = new MenuItem("Özel sohbet");
                    pm.setOnAction(e -> openPm(u).show());
                    MenuItem mute = new MenuItem(muted.contains(u) ? "Susturmayı kaldır" : "Sustur");
                    mute.setOnAction(e -> toggleMute(u));
                    setContextMenu(new ContextMenu(pm, mute));
                }
                int n = unread.getOrDefault(u, 0);
                if (n > 0) {                                         // özel pencere kapalıyken gelenler: sağda sayı
                    Label badge = new Label(n > 99 ? "99+" : String.valueOf(n));
                    badge.getStyleClass().add("unread-badge");
                    row.getChildren().add(badge);
                }
                setGraphic(row);
            }
        });
        userList.setOnMouseClicked(e -> {                    // çift tıklama: özel sohbet penceresi
            if (e.getClickCount() == 2 && selectedUser() != null) openPm(selectedUser()).show();
        });
        Button privateChat = new Button("Özel sohbet");
        privateChat.setMaxWidth(Double.MAX_VALUE);
        privateChat.setOnAction(e -> {
            String u = selectedUser();
            if (u == null) info("Önce soldaki listeden bir kişi seçin (veya kişiye çift tıklayın).");
            else openPm(u).show();
        });
        Button photo = new Button("Profil fotoğrafı");
        photo.setMaxWidth(Double.MAX_VALUE);
        photo.setOnAction(e -> chooseAvatar());
        Button theme = themeButton();
        theme.setMaxWidth(Double.MAX_VALUE);
        muteBtn.setMaxWidth(Double.MAX_VALUE);
        muteBtn.setOnAction(e -> toggleMute(selectedUser()));
        userList.getSelectionModel().selectedItemProperty().addListener((o, old, v) -> updateMuteBtn());
        updateMuteBtn();
        setupStatusBox();
        Label online = new Label("Kullanıcılar");
        Label hint = new Label("Çift tıklama: özel sohbet · sağ tık: sustur");
        hint.getStyleClass().add("muted");
        VBox left = new VBox(8, new VBox(4, new Label("Durumum"), statusBox), new VBox(2, online, hint),
                userList, privateChat, muteBtn, photo, theme);
        VBox.setVgrow(userList, Priority.ALWAYS);
        left.setPadding(new Insets(0, 10, 0, 0));
        left.setMinWidth(210);                               // tam sayı genişlik: sohbet yazıları bulanık çizilmesin
        left.setMaxWidth(210);

        input.setPromptText("Herkese mesaj yazın, Enter ile gönderin");
        input.setOnAction(e -> sendChat());
        Button send = new Button("Gönder");
        send.setOnAction(e -> sendChat());
        Button file = new Button("Dosya gönder");
        file.setTooltip(new Tooltip("Dosyayı sohbetteki herkese gönderir (kişiye özel için özel sohbeti açın)"));
        file.setOnAction(e -> chooseAndOfferAll());
        Button ping = new Button("Ping");
        ping.setOnAction(e -> io.execute(() -> {
            try { client.ping(pingSeq.incrementAndGet()); } catch (Exception ex) { onError(500, ex.getMessage()); }
        }));
        HBox.setHgrow(input, Priority.ALWAYS);
        HBox inputRow = new HBox(8, new Label("Herkese:"), input, send, file, ping);
        inputRow.setAlignment(Pos.CENTER_LEFT);

        progress.setMaxWidth(Double.MAX_VALUE);
        progress.setVisible(false);
        HBox.setHgrow(progress, Priority.ALWAYS);
        HBox transferRow = new HBox(8, transferStatus, progress);
        transferRow.setAlignment(Pos.CENTER_LEFT);
        status.getStyleClass().add("muted");

        VBox bottom = new VBox(8, inputRow, transferRow, status);
        bottom.setPadding(new Insets(10, 0, 0, 0));

        BorderPane root = new BorderPane(chat, null, null, bottom, left);
        root.setPadding(new Insets(12));
        return root;
    }

    private void showChat() {
        if (myAvatar != null) avatars.put(myNick, decode(myAvatar));   // sunucu eski sürümse en azından kendimiz görelim
        statuses.put(myNick, myStatus);
        stage.setScene(themed(new Scene(chatScreen(), 860, 560)));
        stage.setTitle("LANLink — " + myNick);
        status.setText("Bağlı. İndirilen dosyalar: " + DOWNLOADS.toAbsolutePath());
        input.requestFocus();
    }

    /** Listede seçili kişi (kendimiz hariç); dosya gönderme ve özel sohbet bunu kullanır. */
    private String selectedUser() {
        String u = userList.getSelectionModel().getSelectedItem();
        return u == null || u.equals(myNick) ? null : u;
    }

    /** Ana pencere her zaman herkese yazar; özel mesajlar PrivateChatWindow'dan gider. */
    private void sendChat() {
        String text = input.getText().strip();
        if (text.isEmpty()) return;
        input.clear();
        io.execute(() -> {
            try { client.sendChat("ALL", text); } catch (Exception e) { onError(500, e.getMessage()); }
        });
    }

    // ---------- Özel sohbet pencereleri ----------

    /** Kişinin penceresini döndürür, yoksa oluşturur (göstermez). */
    private PrivateChatWindow openPm(String peer) {
        PrivateChatWindow w = pms.get(peer);
        if (w != null) return w;
        PrivateChatWindow[] self = new PrivateChatWindow[1];
        w = new PrivateChatWindow(peer, avatarOf(peer, 20),
                text -> sendPm(peer, text),
                () -> chooseAndOffer(peer, self[0].stage));
        self[0] = w;
        theme(w.stage.getScene().getRoot());
        w.setPresence(users.contains(peer), statusOf(peer));
        w.stage.addEventFilter(InputEvent.ANY, e -> activity());
        w.stage.setOnShown(e -> markRead(peer));          // kapatılınca pms'te kalır; açınca geçmiş yerinde
        pms.put(peer, w);
        return w;
    }

    private void sendPm(String to, String text) {
        openPm(to).append("Sen: " + text);
        io.execute(() -> {
            try { client.sendChat(to, text); } catch (Exception e) { onError(500, e.getMessage()); }
        });
    }

    private void closeAllPms() {
        new ArrayList<>(pms.values()).forEach(w -> w.stage.close());
        pms.clear();
        unread.clear();
        statuses.clear();
    }

    /** Pencere kapalıysa açmaz; listede kişinin yanındaki okunmamış sayısını artırır. */
    private void notifyUnread(String peer, PrivateChatWindow w) {
        if (w.stage.isShowing()) return;
        unread.merge(peer, 1, Integer::sum);
        userList.refresh();
    }

    private void markRead(String peer) {
        if (unread.remove(peer) != null) userList.refresh();
    }

    /** Dosya olayları yalnızca o kişiyle özel sohbete yazılır; ana kanal herkese açık konuşma içindir. */
    private void log(String peer, String line) {
        PrivateChatWindow w = openPm(peer);
        w.append(line);
        notifyUnread(peer, w);
    }

    /** Resim dosyası: o kişinin özel sohbetinde önizlemeyle gösterilir. */
    private void logImage(String peer, String caption, Path file) {
        PrivateChatWindow w = openPm(peer);
        w.appendImage(caption, file);
        notifyUnread(peer, w);
    }

    /** Herkese açık sohbetten gelen/giden dosya olayları ana pencereye, özeldekiler kişinin penceresine. */
    private void note(String peer, boolean pub, String line) {
        if (pub) chat.appendText(line);
        else log(peer, line);
    }

    private void noteImage(String peer, boolean pub, String caption, Path file) {
        if (pub) chat.appendImage(caption, file);
        else logImage(peer, caption, file);
    }

    /**
     * Ana penceredeki "Dosya gönder": dosya sohbetteki herkese teklif edilir.
     * Veri doğrudan client'tan client'a gittiği için her alıcıya ayrı port ve ayrı FILE_OFFER (sonunda ALL) açılır.
     */
    private void chooseAndOfferAll() {
        List<String> to = users.stream().filter(u -> !u.equals(myNick)).toList();
        if (to.isEmpty()) {
            info("Sohbette sizden başka kimse yok.");
            return;
        }
        File f = new FileChooser().showOpenDialog(stage);
        if (f == null) return;
        Path path = f.toPath();
        io.execute(() -> {
            String name = null;
            long size = 0;
            int offered = 0;
            for (String u : to) {
                try {
                    FileSender sender = new FileSender(path);
                    name = sender.name();
                    size = sender.size();
                    String key = u + "/" + sender.name();
                    sending.put(key, sender);
                    sendingPaths.put(key, path);
                    publicSends.add(key);
                    client.offerFile(u, sender, true);
                    offered++;
                } catch (Exception e) { onError(500, e.getMessage()); }
            }
            if (offered == 0) return;
            String line = "» Herkese dosya: " + name + " (" + human(size) + "), " + offered + " kişiye teklif edildi. Cevaplar bekleniyor...";
            boolean img = ChatView.isImage(name);
            Platform.runLater(() -> {
                if (img) chat.appendImage(line, path);
                else chat.appendText(line);
            });
        });
    }

    /** FileChooser → FileSender açar → FILE_OFFER; cevap onFileAnswer'da gelir. */
    private void chooseAndOffer(String to, Stage owner) {
        if (to == null) {
            info("Önce soldaki listeden dosyayı göndereceğiniz kişiyi seçin.");
            return;
        }
        File f = new FileChooser().showOpenDialog(owner);
        if (f == null) return;
        io.execute(() -> {
            try {
                FileSender sender = new FileSender(f.toPath());
                sending.put(to + "/" + sender.name(), sender);
                sendingPaths.put(to + "/" + sender.name(), f.toPath());
                client.offerFile(to, sender);
                Platform.runLater(() -> log(to, "» " + to + " kişisine dosya teklifi: " + sender.name()
                        + " (" + human(sender.size()) + "). Cevap bekleniyor..."));
            } catch (Exception e) { onError(500, e.getMessage()); }
        });
    }

    // ---------- ClientListener (okuma thread'inden çağrılır) ----------

    @Override public void onChat(String from, boolean pm, String text) {
        Platform.runLater(() -> {
            if (muted.contains(from)) return;                 // susturulan kişinin mesajları gösterilmez
            if (!pm) {
                chat.appendText(from + ": " + text + "\n");
                return;
            }
            PrivateChatWindow w = openPm(from);
            w.append(from + ": " + text);
            notifyUnread(from, w);                            // pencere kendiliğinden açılmaz, listede sayı çıkar
        });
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
            avatars.keySet().retainAll(list);                 // çıkanların (ve görünmez olanların) fotoğrafı unutulur
            statuses.keySet().retainAll(list);
            if (myNick != null) statuses.put(myNick, myStatus);
            pms.forEach((peer, w) -> w.setPresence(list.contains(peer), statusOf(peer)));
            updateMuteBtn();
        });
    }

    @Override public void onAvatar(String nick, byte[] image) {
        Image img = new Image(new ByteArrayInputStream(image));
        Platform.runLater(() -> {
            if (img.isError()) return;
            avatars.put(nick, img);
            userList.refresh();
            PrivateChatWindow w = pms.get(nick);
            if (w != null) w.setAvatar(avatarOf(nick, 20));
        });
    }

    @Override public void onAvatarRejected() {
        Platform.runLater(() -> chat.appendText(
                "! Sunucu profil fotoğrafını desteklemiyor (sunucu eski sürüm). Fotoğrafınızı yalnızca siz görüyorsunuz.\n"));
    }

    @Override public void onStatus(String nick, UserStatus s) {
        Platform.runLater(() -> {
            if (nick.equals(myNick)) return;                   // kendi durumumuzu zaten biliyoruz
            statuses.put(nick, s);
            userList.refresh();
            PrivateChatWindow w = pms.get(nick);
            if (w != null) w.setPresence(users.contains(nick), s);
        });
    }

    @Override public void onStatusRejected() {
        Platform.runLater(() -> chat.appendText(
                "! Sunucu durum modlarını desteklemiyor (sunucu eski sürüm). Durumunuzu yalnızca siz görüyorsunuz.\n"));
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
        onFileOffer(from, name, size, ip, port, false);
    }

    @Override public void onFileOffer(String from, String name, long size, String ip, int port, boolean pub) {
        Platform.runLater(() -> {
            if (muted.contains(from)) {                          // susturulan: sessizce reddet
                rejectQuietly(from, name);
                return;
            }
            if (myStatus == UserStatus.DND) {                     // rahatsız etmeyin: soru penceresi açılmaz
                note(from, pub, "« " + from + " bir dosya göndermek istedi (" + name
                        + "). Rahatsız etmeyin açık olduğu için otomatik reddedildi.");
                rejectQuietly(from, name);
                return;
            }
            Alert a = new Alert(Alert.AlertType.CONFIRMATION,
                    from + (pub ? " herkese bir dosya gönderiyor:" : " size bir dosya gönderiyor:")
                            + "\n\n" + name + " (" + human(size) + ")\n\nKabul ediyor musunuz?",
                    ButtonType.YES, ButtonType.NO);
            a.setTitle("Dosya teklifi");
            a.setHeaderText(null);
            a.initOwner(stage);
            theme(a.getDialogPane());
            boolean yes = a.showAndWait().filter(b -> b == ButtonType.YES).isPresent();
            note(from, pub, (yes ? "« Kabul edildi: " : "« Reddedildi: ") + name + " (" + from + ")");
            io.execute(() -> {
                try {
                    client.answerFile(from, name, yes);
                    if (!yes) return;
                    startProgress("Alınıyor: " + name);
                    boolean ok = FileReceiver.receive(ip, port, DOWNLOADS,
                            done -> Platform.runLater(() -> progress.setProgress(size == 0 ? 1 : (double) done / size)));
                    Path saved = DOWNLOADS.resolve(name);
                    if (ok && ChatView.isImage(name))
                        finishImage(from, pub, "« " + from + " bir resim gönderdi: " + name + " (SHA-256 eşleşti)", saved);
                    else
                        finishProgress(from, pub, ok ? "« " + from + " gönderdi: " + name + " alındı, SHA-256 eşleşti: " + saved.toAbsolutePath()
                                                     : "« " + name + " SHA-256 TUTMADI, dosya silindi.");
                } catch (Exception e) {
                    finishProgress(from, pub, "« " + name + " alınamadı: " + e.getMessage());
                }
            });
        });
    }

    private void rejectQuietly(String from, String name) {
        io.execute(() -> {
            try { client.answerFile(from, name, false); } catch (Exception ignored) {}
        });
    }

    @Override public void onFileAnswer(String from, String name, boolean accepted) {
        String key = from + "/" + name;
        FileSender sender = sending.remove(key);
        Path source = sendingPaths.remove(key);
        boolean pub = publicSends.remove(key);
        if (sender == null) return;
        if (!accepted) {
            sender.close();
            Platform.runLater(() -> note(from, pub, "» " + from + " dosyayı reddetti: " + name
                    + (statusOf(from) == UserStatus.DND ? " (rahatsız etmeyin modunda)" : "")));
            return;
        }
        Platform.runLater(() -> note(from, pub, "» " + from + " kabul etti, gönderiliyor: " + name));
        io.execute(() -> {
            try {
                if (!pub) startProgress("Gönderiliyor: " + name);    // herkese gönderimde birden çok aktarım olur, çubuk yok
                long size = sender.size();
                boolean ok = sender.sendAfterAccept(
                        done -> { if (!pub) Platform.runLater(() -> progress.setProgress(size == 0 ? 1 : (double) done / size)); });
                if (pub)
                    Platform.runLater(() -> chat.appendText(ok ? "» " + name + " → " + from + ": gönderildi, SHA-256 eşleşti."
                                                               : "» " + name + " → " + from + ": SHA-256 TUTMADI."));
                else if (ok && source != null && ChatView.isImage(name))
                    finishImage(from, false, "» " + from + " kişisine resim gönderildi: " + name + " (SHA-256 eşleşti)", source);
                else
                    finishProgress(from, false, ok ? "» " + name + " gönderildi, SHA-256 eşleşti." : "» " + name + " gönderildi ama SHA-256 TUTMADI.");
            } catch (Exception e) {
                if (pub) Platform.runLater(() -> chat.appendText("» " + name + " → " + from + ": gönderilemedi: " + e.getMessage()));
                else finishProgress(from, false, "» " + name + " gönderilemedi: " + e.getMessage());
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
                    closeAllPms();
                    stage.setScene(themed(new Scene(connectScreen(), 460, 540)));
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

    private void finishProgress(String peer, boolean pub, String chatLine) {
        Platform.runLater(() -> {
            note(peer, pub, chatLine);
            transferStatus.setText("");
            progress.setVisible(false);
        });
    }

    private void finishImage(String peer, boolean pub, String caption, Path file) {
        Platform.runLater(() -> {
            noteImage(peer, pub, caption, file);
            transferStatus.setText("");
            progress.setVisible(false);
        });
    }

    private void info(String text) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, text, ButtonType.OK);
        a.setHeaderText(null);
        a.initOwner(stage);
        theme(a.getDialogPane());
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
