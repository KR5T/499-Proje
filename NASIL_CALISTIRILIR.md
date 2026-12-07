# LANLink: Nasıl çalıştırılır ve test edilir

Bu dosya projeyi ilk kez açan birinin sunucuyu başlatması, client ile bağlanması ve her şeyin çalıştığını kontrol etmesi içindir. Kurulum (Java 17) için [`README.md`](README.md)'ye bakın.

## 1. Derleme

Proje klasöründe bir terminal açın:

| Nerede | Komut |
|---|---|
| Windows PowerShell (VS Code terminali dahil) | `.\mvnw.cmd package` |
| Windows cmd | `mvnw.cmd package` |
| Mac / Linux | `./mvnw package` |

Sonda `BUILD SUCCESS` yazmalı. Bu komut otomatik testleri de çalıştırır. Çıktılar:

- `lanlink-server/target/lanlink-server.jar`
- `lanlink-client/target/lanlink-client.jar`

> **Client JAR'ı işletim sistemine özeldir** (JavaFX yüzünden). Windows'ta derlenen client Mac'te açılmaz. Her bilgisayar client'ı kendisi derler. Sunucu JAR'ı her yerde çalışır.

## 2. Sunucuyu başlatma

Ağdaki **tek bir** bilgisayarda:

```
java -jar lanlink-server/target/lanlink-server.jar lab
```

`lab` sunucunun adıdır, istediğiniz bir ad verebilirsiniz. Şunu görmelisiniz:

```
LANLink server 'lab' on TCP 5050, UDP 5051
```

Bu terminal açık kaldığı sürece sunucu çalışır. **Ctrl+C** ile kapatılır.

**Windows Firewall:** İlk çalıştırmada izin penceresi çıkar. **Özel ağlar** kutusunu işaretleyin. Ayrıca Wi-Fi bağlantısının profili "Özel" olmalı (Ayarlar → Ağ ve İnternet → Wi-Fi → bağlı ağ → Ağ profili türü: Özel). Yoksa diğer bilgisayarlar sunucuyu ne bulabilir ne de bağlanabilir.

## 3. Client ile bağlanma

### Pencereli (GUI)

```
java -jar lanlink-client/target/lanlink-client.jar
```

VS Code'dan: `lanlink-client/src/main/java/edu/baskent/lanlink/client/Launcher.java` → `main`'in üstündeki **Run**.

1. Sunucu "Bulunan sunucular" listesinde kendiliğinden çıkar (UDP broadcast ile, IP yazmadan).
2. Çıkmazsa **Yenile**'ye basın. Yine çıkmazsa sunucunun IP'sini **Manuel IP** kutusuna yazın (bkz. bölüm 5).
3. Bir **takma ad** yazın (3–16 karakter: İngilizce harf, rakam veya `_`; Türkçe karakter ve boşluk yok) ve **Bağlan**'a basın.
4. (İsteğe bağlı) **Fotoğraf seç** ile profil fotoğrafı ekleyin (JPG, PNG, GIF, BMP). Fotoğraf 64x64'e küçültülür ve bir sonraki açılışta hatırlanır.

Sohbet ekranında:

- Ana penceredeki mesajlar her zaman **herkese** gider.
- **Özel sohbet:** listede kişiye **çift tıklayın** (veya seçip **Özel sohbet**'e basın). O kişiyle konuşma **ayrı bir pencerede** açılır. Size özel mesaj gelince pencere kendiliğinden açılır. Kişi çıkarsa pencerede "çevrimdışı" yazar.
- Kullanıcı listesinde herkesin **profil fotoğrafı** (yoksa adının baş harfi) görünür. Sohbet ekranındaki **Profil fotoğrafı** düğmesiyle fotoğrafı değiştirebilirsiniz.
- **Koyu tema / Açık tema** düğmesi arka planı değiştirir (koyu temada yazılar beyaz). Seçim hatırlanır.
- **Dosya gönder**: listeden kişiyi seçin (veya özel sohbet penceresindeki **Dosya gönder**). Karşı taraf kabul ederse dosya doğrudan ona gider ve SHA-256 ile doğrulanır.
- Alınan dosyalar client'ın çalıştığı klasördeki **`downloads/`** klasörüne iner.
- Gönderilen/alınan **resimler** (JPG, PNG, GIF, BMP) sohbette küçük önizleme olarak görünür (ana sohbette ve o kişinin özel penceresi açıksa orada). Tıklayınca büyük açılır.
- **Ping**: sunucuya gidiş-dönüş süresini (RTT) en alt satırda gösterir.

### Komut satırı (CLI)

```
java -jar lanlink-client/target/lanlink-client.jar --cli ali                 # sunucuyu kendisi arar
java -jar lanlink-client/target/lanlink-client.jar --cli 192.168.1.20 ali    # IP elle verilir
```

| Komut | Ne yapar |
|---|---|
| `<metin>` | Herkese mesaj |
| `/pm <nick> <metin>` | Özel mesaj |
| `/list` | Çevrimiçi kullanıcılar |
| `/ping` | RTT ölçer |
| `/send <nick> <dosya yolu>` | Dosya teklif eder |
| `/accept <nick>` / `/reject <nick>` | Gelen dosya teklifini kabul eder / reddeder |
| `/quit` | Çıkar |

## 4. Elle test listesi (tek bilgisayarda)

Bir sunucu ve iki GUI client açın (üç ayrı terminal). İki pencere üst üste açılır, birini kenara sürükleyin.

| # | Ne yapın | Ne görmelisiniz |
|---|---|---|
| 1 | Pencereler açılınca bekleyin | Listede `'lab' 192.168.x.x:5050` kendiliğinden çıkar |
| 2 | 1. pencere: takma ad `ali` → **Bağlan** | Sohbet ekranı açılır, solda `ali (sen)` |
| 3 | 2. pencere: takma ad `ali` → **Bağlan** | "Bu isim alınmış" uyarısı |
| 4 | 2. pencere: `ayse` → **Bağlan** | İki pencerede de liste `ali`, `ayse` olur |
| 5 | ali: `merhaba şişli çiçek` yazıp Enter | İki pencerede de görünür, Türkçe karakterler düzgün |
| 6 | ali: soldan `ayse`'ye çift tıklayıp mesaj yazın | Alide "Özel sohbet — ayse" penceresi açılır; ayşede de "Özel sohbet — ali" penceresi kendiliğinden açılır, mesaj yalnızca orada görünür |
| 7 | ali: **Profil fotoğrafı** → bir resim seçin | İki pencerede de alinin adının yanında fotoğraf çıkar |
| 7b | **Koyu tema** | Arka plan koyulaşır, yazılar beyaz olur; açık özel pencereler de değişir |
| 8 | ali: `ayse` seçiliyken **Dosya gönder** → birkaç MB'lık bir dosya | Ayşede kabul/ret penceresi açılır |
| 9 | ayşe: **Evet** | İlerleme çubuğu dolar, iki tarafta "SHA-256 eşleşti" yazar |
| 10 | `downloads/` klasörüne bakın | Gönderilen dosya orada |
| 10b | Bir resim (JPG/PNG) gönderin, kabul edilsin | İki tarafta da sohbette önizleme çıkar; tıklayınca büyük açılır |
| 11 | Bir dosya daha gönderin, ayşe **Hayır** desin | Alide "dosyayı reddetti" yazar |
| 12 | **Ping** | En altta `RTT #1: 0 ms` gibi bir satır |
| 13 | Ayşenin penceresini kapatın | Alinin listesinde yalnızca `ali` kalır |
| 14 | (isteğe bağlı) Sunucu terminalinde Ctrl+C | Pencerelerde "Bağlantı koptu, yeniden deneniyor...", ~6 s sonra bağlan ekranı |

## 5. İki (veya daha fazla) bilgisayarla test

1. **Hepsi aynı ağda olmalı.** Okul/yurt Wi-Fi'ı çoğu zaman broadcast'ı ve cihazlar arası trafiği engeller. En kolayı: bir **telefon hotspot'u** açın, bütün bilgisayarlar ona bağlansın. Farklı ağlardan (internet üzerinden) bağlanılamaz; LANLink yalnızca yerel ağ içindir.
2. **Sunucu bilgisayarında** bölüm 2'deki gibi sunucuyu başlatın, firewall iznini ve "Özel" ağ profilini kontrol edin.
3. **Sunucunun IP'sini öğrenin** (keşif çalışmazsa gerekir):
   - Windows: `ipconfig` → Wi-Fi bölümündeki **IPv4 Address** (ör. `192.168.43.17`)
   - Mac: `ipconfig getifaddr en0`
4. **Diğer bilgisayarlar** projeyi klonlayıp derler (bölüm 1) ve client'ı açar (bölüm 3). Sunucu listede kendiliğinden çıkmalı; çıkmazsa IP'yi **Manuel IP** kutusuna yazın.
5. Bölüm 4'teki listeyi farklı bilgisayarlar arasında tekrarlayın. Özellikle dosya transferi: dosya iki client arasında **doğrudan** gider, bu yüzden alıcının gönderene bağlanabilmesi gerekir. Gönderen bilgisayarda da Java'ya firewall izni verilmiş olmalı.

Kısa kontrol: client bilgisayarından `ping <sunucu IP>` cevap vermiyorsa sorun LANLink'te değil ağdadır (farklı ağ, client isolation veya firewall).

## 6. Otomatik testler

```
.\mvnw.cmd test        # Mac/Linux: ./mvnw test
```

Sonuç `BUILD SUCCESS` ise hepsi geçmiştir. VS Code'da soldaki **Testing** (deney tüpü) simgesinden tek tek de çalıştırılabilir.

| Test sınıfı | Neyi kontrol eder |
|---|---|
| `ParserTest` | Protokol: her komut satırı okunup aynı satıra geri çevriliyor, Türkçe UTF-8, 4096 bayt sınırı, takma ad kuralı |
| `ServerCoreTest` | Sunucu: grup/özel mesaj, 409 (isim alınmış), 401 (JOIN'den önce mesaj), 400/404/413 hataları, kopma, BYE, dosya teklifinin iletilmesi, profil fotoğrafının (AVATAR) herkese ve sonradan gelenlere iletilmesi |
| `DiscoveryPresenceTest` | Sunucu: DISCOVER cevabı, yabancı UDP paketlerinin yok sayılması, heartbeat'siz kullanıcının düşmesi |
| `LanLinkClientTest` | Client: sohbet, kullanıcı listesi, ping, hata mesajları, dosya teklifi/cevabı, profil fotoğrafı |
| `AvatarsTest` | Profil fotoğrafı: büyük resim 64x64'e iner ve protokol satırına (4096 bayt) sığar; resim olmayan dosya reddedilir |
| `DiscoveryTest` | Client: sunucuyu IP'siz bulma (< 1 s), heartbeat ile listede kalma |
| `FileTransferTest` | Dosya: 1 KB, 10 MB, boş dosya, bozuk hash'in reddi, `../` ile klasör dışına yazma engeli, sunucu üzerinden uçtan uca gönderim |

Testler gerçek soketlerle ama yalnızca bu bilgisayar içinde (127.0.0.1) çalışır; ağ gerekmez.

## 7. Ölçüm (rapor için)

- **RTT:** `java -jar lanlink-client/target/lanlink-client.jar --cli <sunucuIP> <nick> --ping T1` → 60 saniye boyunca saniyede bir ping, sonuçlar `results/rtt_T1.csv`.
- **Throughput:** Her dosya gönderiminde gönderen tarafta `results/throughput.csv` dosyasına bir satır eklenir (dosya, boyut, süre, Mbps, hash sonucu).

## 8. Sık sorunlar

| Belirti | Sebep / çözüm |
|---|---|
| Sunucu listede çıkmıyor | Farklı ağ, okul Wi-Fi'ı broadcast engelliyor veya firewall. Hotspot deneyin; Manuel IP girin. |
| Manuel IP ile de bağlanamıyor | Sunucu bilgisayarında firewall "Özel ağlar" izni ve ağ profili "Özel" olmalı. `ping <IP>` ile ağı kontrol edin. |
| "Bu isim alınmış" | O takma ad zaten bağlı. Kopan bir bağlantıdan sonra 15 saniye kadar kayıtlı kalabilir. |
| Takma ad kabul edilmiyor | 3–16 karakter, yalnızca İngilizce harf, rakam ve `_`. |
| Dosya teklifi kabul edildi ama gelmiyor | Alıcı gönderenin bilgisayarına bağlanır: gönderende de Java'ya firewall izni gerekir. |
| `Address already in use` / port 5050 kullanımda | Başka bir sunucu zaten açık. Önceki terminali kapatın. |
| Mac'te client açılmıyor | Client JAR'ı Windows'ta derlenmiş olabilir. Mac'te `./mvnw package` ile yeniden derleyin. |
| "Sunucu profil fotoğrafını desteklemiyor" | Sunucu eski sürüm. Sunucu bilgisayarında `git pull`, yeniden derleme ve sunucuyu yeniden başlatma. |
| Telnet bağlantısı 15 saniyede kopuyor | Normal: heartbeat göndermeyen bağlantılar düşürülür. Elle deneme için `--cli` client'ı kullanın. |
