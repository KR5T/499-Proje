# LANLink: Mac'ten sunucuya bağlanma kılavuzu

Bu kılavuz, Mac kullanan bir ekip üyesinin projeyi GitHub'dan indirip derlemesi ve **başka bir bilgisayarda (Windows PC) çalışan LANLink sunucusuna client olarak bağlanması** içindir. Mac'te sunucu açılmayacak, sadece client çalışacak.

Adımları sırayla yapın. Her adımın sonunda "Kontrol" satırı var; o tutmadan sonraki adıma geçmeyin.

Komutlar **Terminal** uygulamasına yazılır (Spotlight: `Cmd + Boşluk` → "Terminal").

---

## Neler gerekli? (özet)

| # | Gereken | Neden |
|---|---|---|
| 1 | **Java 17 veya daha yeni (JDK)** | Proje Java ile yazıldı; hem derlemek hem çalıştırmak için. |
| 2 | **Git** | Projeyi GitHub'dan çekmek ve güncellemek için. |
| 3 | **İnternet (ilk derlemede)** | İlk derleme Maven'ı ve JavaFX'i indirir (birkaç dakika). Sonra gerekmez. |
| 4 | **Sunucuyla aynı yerel ağ** | LANLink yalnızca yerel ağda çalışır; internet üzerinden bağlanılamaz. |
| 5 | **Yerel Ağ izni / güvenlik duvarı** | macOS'un Java'nın ağa erişmesine izin vermesi gerekir. |

Maven'ı ayrıca kurmaya **gerek yok**: projede gelen `./mvnw` betiği doğru sürümü kendisi indirir.

---

## 1. Mac'i tanı

```bash
uname -m
sw_vers
```

- `arm64` → Apple Silicon (M1/M2/M3/M4), `x86_64` → Intel. Java'yı indirirken buna göre seçeceksiniz.
- `sw_vers` macOS sürümünü gösterir (adım 6'da işe yarar).

## 2. Java (JDK 17) kurulumu

Önce zaten var mı bakın:

```bash
java -version
```

- Çıktıda `17`, `21` veya daha yüksek bir sürüm yazıyorsa **bu adımı atlayın**.
- "Unable to locate a Java Runtime" veya `1.8`, `11` gibi eski bir sürüm çıkıyorsa kurun:

**Kolay yol (önerilen):**
1. https://adoptium.net/temurin/releases/?version=17 adresine gidin.
2. İşletim sistemi **macOS**, mimari adım 1'deki gibi (**aarch64** = arm64, **x64** = Intel), paket türü **JDK**, **.pkg** dosyasını indirin.
3. `.pkg`'yi açıp kurulumu bitirin.
4. **Terminal'i kapatıp yeniden açın.**

**Homebrew varsa alternatif:** `brew install --cask temurin@17`

Bilgisayarda birden fazla Java varsa 17'yi seçmek için (isteğe bağlı):

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
```

(Bu yalnızca o Terminal penceresi için geçerlidir. Kalıcı olsun isterseniz aynı satırı `~/.zshrc` dosyasının sonuna ekleyin.)

> **Kontrol:** `java -version` → `openjdk version "17...."` (veya daha yeni).

## 3. Git

```bash
git --version
```

- Sürüm yazıyorsa tamam.
- Yoksa macOS "komut satırı geliştirici araçlarını yüklemek ister misiniz?" diye sorar → **Yükle**'ye basın, bitince komutu tekrar çalıştırın. (Sormazsa: `xcode-select --install`)

> **Kontrol:** `git --version` → `git version 2.x`

## 4. Projeyi GitHub'dan çekme

Projeyi Masaüstü'ne indirelim:

```bash
cd ~/Desktop
git clone https://github.com/KR5T/499-Proje.git
cd 499-Proje
```

Repo herkese açık olduğu için GitHub şifresi sorulmaz.

> **Kontrol:** `ls` → `pom.xml`, `mvnw`, `lanlink-client`, `lanlink-server` vb. görünmeli.

**Sonradan güncelleme** (sunucu tarafında kod değişirse; ikinizin kodu aynı olmalı):

```bash
cd ~/Desktop/499-Proje
git pull
```

Ardından 5. adımdaki derlemeyi tekrarlayın.

## 5. Derleme

Proje klasöründeyken (`~/Desktop/499-Proje`):

```bash
./mvnw package
```

- İlk seferde internetten Maven ve kütüphaneler iner; **birkaç dakika** sürebilir.
- Derlemeden sonra otomatik testler de çalışır.
- Sonda **`BUILD SUCCESS`** yazmalı.

Sorun çıkarsa:

| Hata | Çözüm |
|---|---|
| `permission denied: ./mvnw` | `chmod +x mvnw` sonra tekrar `./mvnw package` |
| `JAVA_HOME ... not defined correctly` / Java bulunamadı | 2. adıma dönün; Terminal'i yeniden açın. |
| Testlerden biri kırmızı (`Tests run ... Failures: 1`) | Önce bir kez daha çalıştırın. Yine olursa `./mvnw package -DskipTests` ile testsiz derleyin ve hata çıktısını ekibe iletin. |

> **Kontrol:** `ls lanlink-client/target/lanlink-client.jar` dosyayı göstermeli.

> **Neden kendimiz derliyoruz?** Client arayüzü (JavaFX) derlendiği işletim sistemine özel paketlenir. Windows'ta üretilen JAR Mac'te açılmaz; bu yüzden Mac client'ını Mac'te derlemek şart.

## 6. Ağ hazırlığı

1. **Sunucu bilgisayarla aynı Wi-Fi'a bağlanın.** (Okul Wi-Fi'ı cihazların birbirini görmesini engelleyebilir; o durumda herkes aynı **telefon hotspot'una** bağlanır.)
2. Mac'in IP adresine bakın:
   ```bash
   ipconfig getifaddr en0
   ```
   Sunucu bilgisayarın IP'siyle (Windows'ta `ipconfig` → IPv4 Address) **ilk üç sayısı** genelde aynı olmalı (ör. `192.168.43.20` ve `192.168.43.17`). Çok farklıysa aynı ağda değilsiniz.
3. **Sunucuya ulaşılıyor mu?** (sunucu açıkken)
   ```bash
   nc -vz <sunucu IP> 5050
   ```
   `succeeded` yazıyorsa ağ tamam. `timed out` / `refused` ise bkz. bölüm 9.
   > `ping` ile kontrol etmeyin: Windows varsayılan olarak ping'e cevap vermez, ağ sağlam olsa bile ping başarısız görünür.

### macOS izinleri

- **Yerel Ağ izni (macOS 15 Sequoia ve sonrası):** Client'ı **Terminal'den** çalıştırın (adım 7). VS Code veya IntelliJ içinden çalıştırırsanız macOS "yerel ağdaki aygıtları bulmak ve bağlanmak istiyor" diye sorar → **İzin Ver**. Sormadan engellediyse: Sistem Ayarları → Gizlilik ve Güvenlik → **Yerel Ağ** → ilgili uygulamayı açın.
- **Güvenlik duvarı:** Sistem Ayarları → Ağ → **Güvenlik Duvarı**. Kapalıysa bir şey yapmayın. Açıksa ve Mac'ten **dosya göndereceksiniz**, ilk gönderimde "java gelen bağlantıları kabul etsin mi?" penceresi çıkar → **İzin Ver**. (Dosyayı alan taraf, gönderenin bilgisayarına doğrudan bağlanır.) Sadece mesajlaşma ve dosya **alma** için gerekmez.

## 7. Client'ı çalıştırma

Sunucu, Windows PC'de açılmış olmalı (bkz. bölüm 10). Sonra Mac'te, proje klasöründe:

```bash
java -jar lanlink-client/target/lanlink-client.jar
```

Bir pencere açılır:

1. **Bulunan sunucular** listesinde sunucu kendiliğinden çıkar (ör. `'lab' 192.168.43.17:5050`). Seçin.
2. Çıkmazsa **Yenile**'ye basın. Yine çıkmazsa sunucunun IP'sini **Manuel IP** kutusuna yazın. (Okul Wi-Fi'ları otomatik bulmayı sık engeller; manuel IP yine çalışır.)
3. **Takma ad** yazın: 3–16 karakter, yalnızca İngilizce harf, rakam ve `_` (Türkçe karakter ve boşluk yok). Örn. `serdar`.
4. **Bağlan**.

Sohbet ekranı:

- Mesaj yazıp **Enter** → herkese gider. Mesajlarda Türkçe karakter kullanılabilir.
- **Özel sohbet:** listede kişiye **çift tıklayın**; konuşma ayrı bir pencerede açılır.
- **Profil fotoğrafı:** bağlan ekranında **Fotoğraf seç** veya sohbet ekranında **Profil fotoğrafı**. (iPhone'dan gelen HEIC fotoğraflar desteklenmez; önce JPG'ye çevirin.)
- **Koyu tema / Açık tema** düğmesi arka planı değiştirir.
- **Dosya gönder** → önce listeden kişiyi seçin. Karşı taraf kabul edince dosya doğrudan ona gider ve SHA-256 ile doğrulanır.
- Gelen dosyalar proje klasöründeki **`downloads/`** klasörüne iner (`open downloads` ile açabilirsiniz).
- Gönderilen/alınan resimler sohbette önizleme olarak görünür; tıklayınca büyük açılır.
- **Ping** → sunucuya gidiş-dönüş süresi (RTT) en alt satırda.

Kapatmak için pencereyi kapatın.

### Pencere yerine komut satırı (isteğe bağlı)

```bash
java -jar lanlink-client/target/lanlink-client.jar --cli <sunucu IP> serdar
```

Komutlar: `<metin>` herkese, `/pm <nick> <metin>`, `/list`, `/ping`, `/send <nick> <dosya>`, `/accept <nick>`, `/reject <nick>`, `/quit`.

## 8. Birlikte deneme listesi

| # | Ne yapın | Ne görmelisiniz |
|---|---|---|
| 1 | Mac'te client'ı açın | Sunucu listede çıkar (çıkmazsa Manuel IP) |
| 2 | Bağlanın | İki tarafta da kullanıcı listesi güncellenir |
| 3 | Türkçe karakterli mesaj (`şişli çiçek ığdır`) | İki tarafta da düzgün görünür |
| 4 | Özel mesaj (karşıdakine çift tıklayıp yazın) | İki tarafta da ayrı "Özel sohbet" penceresi açılır |
| 4b | Profil fotoğrafı seçin | Karşı tarafın listesinde fotoğrafınız görünür |
| 5 | Windows → Mac dosya gönderimi | Mac'te kabul penceresi, ilerleme çubuğu, "SHA-256 eşleşti", dosya `downloads/`'ta |
| 6 | Mac → Windows dosya gönderimi | Aynısı, Windows tarafında |
| 7 | Bir teklifi **Hayır** ile reddedin | Gönderende "dosyayı reddetti" |
| 8 | **Ping** | `RTT #1: ... ms` |
| 9 | Mac penceresini kapatın | Windows'taki listeden düşer |

## 9. Sık sorunlar

| Belirti | Sebep / çözüm |
|---|---|
| Sunucu listede çıkmıyor | Okul ağı broadcast'ı engelliyor olabilir → **Manuel IP** girin. |
| Manuel IP ile de bağlanamıyor, `nc -vz` başarısız | Ya farklı ağdasınız (IP'leri karşılaştırın) ya da okul ağı cihazları birbirinden ayırıyor → **telefon hotspot'u** kullanın. Ya da sunucu bilgisayarında güvenlik duvarı izni eksik (bölüm 10). |
| VS Code/IntelliJ'den açınca bağlanamıyor, Terminal'den bağlanıyor | macOS Yerel Ağ izni (bölüm 6). |
| "Bu isim alınmış" | O ad zaten bağlı; başka ad seçin veya 15 saniye bekleyin. |
| Takma ad kabul edilmiyor | 3–16 karakter, İngilizce harf, rakam, `_`. |
| Windows'tan gönderilen dosya Mac'e gelmiyor | Windows'ta Java'ya güvenlik duvarı izni gerekiyor (bölüm 10). |
| Mac'ten gönderilen dosya gitmiyor | Mac güvenlik duvarında java'ya izin verin (bölüm 6). |
| `Error: JavaFX runtime components are missing` veya pencere açılmıyor | JAR Mac'te derlenmemiş. 5. adımı Mac'te tekrar yapın. |
| `UnsupportedClassVersionError` | Java eski. `java -version` 17+ olmalı (adım 2). |

## 10. Sunucu tarafı (Windows PC, sunucuyu açan kişi için)

Mac'in bağlanabilmesi için sunucu bilgisayarda:

1. Proje güncel ve derlenmiş olmalı: `git pull`, sonra `.\mvnw.cmd package`.
2. Sunucuyu başlatın ve terminali açık bırakın:
   ```
   java -jar lanlink-server/target/lanlink-server.jar lab
   ```
   Çıktı: `LANLink server 'lab' on TCP 5050, UDP 5051`
3. **Güvenlik duvarı:** İlk çalıştırmadaki izin penceresinde Java'ya izin verin. Okul Wi-Fi'ı Windows'ta genelde **Ortak (Public)** profilde açılır; o durumda ya Ayarlar → Ağ ve İnternet → Wi-Fi → bağlı ağ → **Ağ profili türü: Özel** yapın, ya da Windows Defender Güvenlik Duvarı → "Bir uygulamaya izin ver" → Java için **Ortak** kutusunu da işaretleyin.
4. IP'yi Mac kullanıcısına söyleyin: `ipconfig` → Wi-Fi → **IPv4 Address**.
5. Windows'ta da bir client açın (`java -jar lanlink-client/target/lanlink-client.jar`) ve bölüm 8'deki listeyi birlikte yapın.

## Kod değiştirecekseniz

Herkes kendi branch'inde çalışır, `main`'e doğrudan commit atılmaz:

```bash
git checkout main && git pull
git checkout -b feature/<kısa-iş-adı>
# değişiklikler...
git add <dosyalar> && git commit -m "..."
git push -u origin feature/<kısa-iş-adı>
```

Sonra GitHub'da pull request açılır. Push için repoya collaborator olarak eklenmiş olmanız gerekir.
