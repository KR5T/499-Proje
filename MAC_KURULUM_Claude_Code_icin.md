# LANLink — macOS Kurulum Talimatı (Claude Code için)

> **Bu dosya kim için?** Bir Mac'te çalışan Claude Code oturumu için.
> Kullanıcı bu dosyayı sana verdiyse görevin: aşağıdaki programların Mac'te
> kurulu olup olmadığını kontrol etmek, **önce kurulu olanları ve olmayanları
> bir tabloyla kullanıcıya bildirmek**, onay aldıktan sonra eksikleri kurmak ve
> en sonda "Doğrulama" bölümündeki komutların hepsini çalıştırıp sonuçlarını raporlamak.

## Proje bağlamı (kısa)

- **LANLink**: Java 17 + Maven ile yazılan, LAN üzerinde sohbet ve dosya transferi yapan bir uygulama.
  Sunucu ve client var. Client arayüzü JavaFX ile yazılıyor. Bilgisayar ağları dersi projesi.
- Portlar: **TCP 5050** (kontrol kanalı), **UDP 5051** (broadcast keşif), dosya transferi için client'lar arasında doğrudan TCP.
- Ekip hem Windows hem Mac kullanıyor. Kaynak belgeler: `LANLink — 2 Günlük Yol Haritası (Windows + Mac).pdf`
  ve `LANLink Implementasyon Rehberi.pdf`.
- **Herkes aynı sürümleri kurmalı.** Derleme hatalarının çoğu farklı Java sürümünden çıkıyor.
  Hedef **Java 17 (Eclipse Temurin)**. Bilgisayarda daha yeni bir JDK olsa bile 17 kurulacak ve varsayılan yapılacak.

## Adım 0 — Önce ortamı tanı (hiçbir şey kurmadan)

```bash
uname -m                      # arm64 = Apple Silicon (M1/M2/M3/M4), x86_64 = Intel
sw_vers                       # macOS sürümü
df -h /                       # boş disk alanı (IntelliJ ~2 GB, Wireshark ~200 MB)
which brew && brew --version  # Homebrew var mı
/usr/libexec/java_home -V 2>&1   # kurulu tüm JDK'lar
java -version 2>&1
echo "JAVA_HOME=$JAVA_HOME"
mvn -v 2>&1
git --version 2>&1
xcode-select -p 2>&1          # Command Line Tools kurulu mu
ls /Applications | grep -i -E "intellij|wireshark|utm|virtualbox"
which nc
echo $SHELL                   # genelde /bin/zsh → profil dosyası ~/.zshrc
```

Sonuçlara göre kullanıcıya şu formatta bir tablo ver: **Program | Durum (Var / Yok / Yanlış sürüm) | Bulunan sürüm | Yapılacak iş**.
Kullanıcı onay vermeden kurulum yapma.

## Gerekli programlar

| # | Program | Gerekli mi | Mac'te kurulum | Kontrol |
|---|---|---|---|---|
| 1 | **Xcode Command Line Tools** (git ve nc ile gelir) | Evet | `xcode-select --install` (bir pencere açılır, kullanıcı onaylar) | `xcode-select -p` |
| 2 | **Homebrew** | Evet (diğer kurulumlar için) | https://brew.sh adresindeki resmi tek satırlık komut. Kurulum sonunda yazdırdığı `eval "$(/opt/homebrew/bin/brew shellenv)"` satırlarını da çalıştır. Bu komut `sudo` şifresi ister, kullanıcıya terminalde `! <komut>` ile kendisinin çalıştırmasını öner. | `brew --version` |
| 3 | **Java 17 – Temurin JDK** | Evet | `brew install --cask temurin@17` (yedek: adoptium.net'ten .pkg. Apple Silicon için **aarch64**, Intel için **x64**) | `java -version` → `17.x` |
| 4 | **Maven 3.9+** | Evet* | `brew install maven` | `mvn -v` → "Java version: 17" görünmeli |
| 5 | **Git** | Evet | Command Line Tools ile gelir (veya `brew install git`). Kullanıcının GitHub hesabıyla giriş yapması gerekiyor. | `git --version` |
| 6 | **IntelliJ IDEA Community** | Evet | `brew install --cask intellij-idea-ce` | `/Applications/IntelliJ IDEA CE.app` var mı |
| 7 | **Wireshark** (+ ChmodBPF) | Evet | Cask adını önce `brew search wireshark` ile doğrula. Güncel Homebrew'da GUI cask'ı `wireshark-app`, eski sürümlerde `wireshark`; ChmodBPF de `wireshark-chmodbpf` cask'ı olarak geliyor. Yedek: wireshark.org'dan .dmg indirip içindeki **"Install ChmodBPF.pkg"** paketini de kurmak. | Wireshark açılınca Wi-Fi (`en0`) arayüzünde kayıt başlıyor. Terminalden: `ls -l /dev/bpf*` → grup `access_bpf` |
| 8 | **nc (netcat)** | Evet | macOS'ta hazır gelir, kurulum gerekmez | `nc -h` |
| 9 | **JavaFX** | — | **KURMA.** Maven bağımlılığı olarak gelir (`org.openjfx:javafx-controls:21.0.2`) | — |
| 10 | **UTM + Ubuntu ARM** | Sadece ekipte Windows netem makinesi yoksa | `brew install --cask utm`. Network Mode = **Bridged (Advanced)** | VM içinde `tc -V` |

\* **Maven notu:** Yol haritası "repoda `mvnw` (Maven Wrapper) olacak, Maven kurulmasın" diyor. Rehber ise Maven 3.9+ kurulmasını istiyor.
Repoya `mvnw` eklenene kadar `mvn` gerekiyor, ayrıca hafif bir kurulum. **Kur.** Repoda `mvnw` varsa iki yol da çalışır.

**netem kararı:** Ekibin netem makinesi bir Windows laptoptaki VirtualBox + Ubuntu VM. Kullanıcı bu Mac'in netem makinesi olacağını söylemedikçe UTM kurma.
Apple Silicon Mac'lerde **VirtualBox kullanma**. **WSL2 / NAT ağ kullanma**: broadcast LAN'a çıkmaz.

## Adım — JAVA_HOME'u 17'ye sabitle

Mac'te başka bir JDK (21, 23, 25 gibi) varsa `java` komutu en yenisini seçer. 17'ye sabitlemek için:

```bash
/usr/libexec/java_home -v 17          # 17'nin yolunu basmalı
# ~/.zshrc'ye ekle (satır yoksa):
grep -q 'java_home -v 17' ~/.zshrc || cat >> ~/.zshrc <<'EOF'
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
export PATH="$JAVA_HOME/bin:$PATH"
EOF
source ~/.zshrc
java -version && mvn -v
```

`mvn -v` çıktısındaki "Java version" satırında **17** görünmeli. Başka bir sürüm görünüyorsa JAVA_HOME doğru ayarlanmamıştır.

## Git ayarı

```bash
git config --global user.name  >/dev/null || echo "user.name eksik"
git config --global user.email >/dev/null || echo "user.email eksik"
```

Eksikse adı ve e-postayı **kullanıcıya sor**, kendin uydurma. GitHub girişi için `gh auth login` (`brew install gh`) veya GitHub Desktop kullanılabilir. Bu adım interaktif, kullanıcı yapar.

## Mac'e özel tuzaklar (kullanıcıya da söyle)

1. **JavaFX client JAR'ı işletim sistemine özeldir.** Windows'ta derlenen client JAR'ı Mac'te açılmaz.
   **Intel Mac'te derlenen JAR da M serisi Mac'te açılmaz** (tersi de geçerli). Her Mac client'ı kendisi derler:
   `mvn package` (veya `./mvnw package`). Sunucu JAR'ı JavaFX kullanmadığı için her yerde çalışır.
2. **macOS Güvenlik Duvarı:** Açıksa ve Java ilk kez ağ dinlediğinde "gelen bağlantılara izin verilsin mi?" sorarsa **İzin Ver** seçilmeli.
   Yoksa UDP 5051 keşfi ve TCP 5050 engellenir. Kontrol: Sistem Ayarları → Ağ → Güvenlik Duvarı.
3. **Yerel Ağ izni (macOS 15+):** Terminal / IntelliJ / Java için Sistem Ayarları → Gizlilik ve Güvenlik → **Yerel Ağ** izni açık olmalı.
   Kapalıysa broadcast ve LAN bağlantıları sessizce başarısız olur.
4. **Okul Wi-Fi'ı kullanılmaz.** Bütün testler telefon hotspot'unda yapılır. İlk iş diğer laptoplara `ping` atmak.
   Mac'in IP'sini görmek için `ipconfig getifaddr en0`.
5. **Wireshark izni:** ChmodBPF kurulmazsa Wireshark arayüz listesini boş gösterir. Kurulumdan sonra oturumu kapatıp açmak gerekebilir.

## Proje için yardımcı komutlar (Mac)

```bash
shasum -a 256 dosya.bin           # SHA-256 (Windows karşılığı: certutil -hashfile dosya.bin SHA256)
mkfile -n 50m test50.bin          # 50 MB test dosyası
nc localhost 5050                 # sunucuya elle bağlanıp JOIN ali, MSG ALL selam yazmak için
```

## Doğrulama (hepsini çalıştır ve çıktıları raporla)

```bash
uname -m
java -version            # 17.x
echo $JAVA_HOME          # .../temurin-17.../Contents/Home
mvn -v                   # Apache Maven 3.9.x, Java version: 17.x
git --version
nc -h 2>&1 | head -1
ls /Applications | grep -i -E "intellij|wireshark"
ls -l /dev/bpf0          # grup access_bpf olmalı (ChmodBPF)
```

Repo açıldığında yapılacak son kontrol:

```bash
git clone <repo-url> lanlink && cd lanlink
mvn package      # veya ./mvnw package  → BUILD SUCCESS
```

**Bitti sayılır:** `java -version` 17 gösteriyor, `mvn -v` Java 17 ile çalışıyor, `git` çalışıyor, IntelliJ açılıyor,
Wireshark Wi-Fi arayüzünde kayıt alabiliyor, repo klonlanıp `BUILD SUCCESS` alınıyor.

Sonunda kullanıcıya şu formatta kısa bir rapor ver: **kurulanlar**, **zaten var olanlar**, **sorun çıkanlar / kullanıcının elle yapması gerekenler**
(şifre isteyen komutlar, GitHub girişi, güvenlik izinleri gibi).
