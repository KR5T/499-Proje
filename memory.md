# LANLink — Proje Hafızası (memory.md)

> **Bu dosya ne?** Bu klasörde çalışan her Claude (veya ekip üyesi) için ortak hafıza.
> Yeni bir konuşmaya başlarken **önce bu dosyayı oku**. İş bitince "Yapılanlar" bölümüne ekle,
> "Yapılacaklar" listesini güncelle. Tarihler mutlak yazılır (ör. 2026-12-06).
>
> Son güncelleme: **2026-12-06** (KR5T'nin Windows PC'sindeki ilk kurulum oturumu)

---

## 1. Proje özeti

- **LANLink**: Java 17 + Maven ile yazılan bir LAN sohbet ve dosya transferi uygulaması. Bilgisayar ağları dersi projesi, 6 kişilik ekip.
- Mimari: sunucu (`lanlink-server`), client (`lanlink-client`, JavaFX GUI + `--cli`), ortak protokol kütüphanesi (`lanlink-common`).
- Portlar: **TCP 5050** (kontrol), **UDP 5051** (broadcast keşif, `LANLINK/1` öneki); dosyalar client'lar arasında doğrudan TCP ile gider. Paket adı `edu.baskent.lanlink`.
- Takvim: **Gün 1 = 2026-12-06 (Pazar)** kod, **Gün 2 = 2026-12-07** ölçüm + rapor + prova, **2026-12-08 (Salı)** sunum.
- Kaynak belgeler (bu klasörde):
  - `LANLink — 2 Günlük Yol Haritası (Windows + Mac).pdf`: plan, görev dağılımı (K1–K6), T1–T9 testleri, teslim listesi
  - `LANLink Implementasyon Rehberi.pdf`: 12 adımlık kod rehberi (34 sayfa, tüm sınıfların örnek kodu)
  - `MAC_KURULUM_Claude_Code_icin.md`: Mac'teki Claude Code'a verilecek kurulum talimatı
- **Not:** Bu ortamda PDF okuma aracı yok. Okumak için: `py -3.12 -m pip install --target <geçici klasör> pypdf`, sonra `PYTHONPATH` ile `pypdf.PdfReader(...).pages[i].extract_text()`.

## 2. Kullanıcı ve çalışma kuralları

- Kullanıcı: GitHub kullanıcı adı `KR5T`. Türkçe ve samimi konuşuyor. Windows 11 kullanıyor, Mac'i yok.
- **Hiçbir dosyayı kullanıcıya sormadan silme.** mp3, mp4 ve kişisel dosyalar asla silinmez. Yer açmak gerekirse D'ye **taşımayı** öner: kopyala → doğrula → kaynağı kaldır.
- Kullanıcı işletim sistemleriyle uğraşmak istemiyor. **Bu PC'ye Ubuntu/VM kurulmayacak.**
- Hafıza bu dosyada tutulur, Claude'un genel hafızasında değil (kullanıcının tercihi).

## 3. Bu PC'nin durumu (Windows)

- **C diski çok doluydu** (~0,7 GB boş). Temizlikten sonra ~13,8 GB boş. **Her şey `D:\Dev` altına kurulur.**
  MSI kurulumları yine de `C:\Windows\Installer`'a kopya yazar, kurmadan önce C'deki boş yeri kontrol et.
- D'de ~97 GB boş. RAM 6,9 GB (VM için yetersiz).
- Kurulumlar UAC ister. Sessiz MSI kurulumu yönetici izni olmadan **1603** hatası veriyor. Çözüm: `Start-Process msiexec -Verb RunAs`.

| Program | Sürüm | Yer | Not |
|---|---|---|---|
| Temurin JDK | 17.0.21 | `D:\Dev\Java\jdk-17` | `JAVA_HOME` (makine düzeyi) buraya ayarlı, PATH'te en başta |
| Oracle JDK 25, Java 8 JRE | — | `C:\Program Files\Java` | Önceden kuruluydu, dokunulmadı. PATH'te 17'nin arkasında. |
| Maven | 3.9.16 | `D:\Dev\maven` | Kullanıcı PATH'inde. `MAVEN_HOME` ayarlı. |
| Maven yerel deposu | — | `D:\Dev\m2-repository` | `%USERPROFILE%\.m2\settings.xml` → `localRepository` |
| IntelliJ IDEA | 2025.3 (birleşik sürüm, ücretsiz kullanım) | `D:\Dev\JetBrains\IntelliJ IDEA` | `bin\idea.properties` → config/system yolları `D:\Dev\JetBrains\data` |
| Wireshark + tshark | 4.6.10 | `D:\Dev\Wireshark` | Kullanıcı PATH'inde. Wi-Fi arayüzü görünüyor. |
| Npcap | 1.90 | (sürücü) | Servis çalışıyor |
| Telnet Client | — | Windows özelliği | `telnet localhost 5050` ile elle test için |
| Git | 2.51.2 | `C:\Program Files\Git` | Global kullanıcı adı ve e-posta ayarlı. GitHub Desktop da kurulu. |
| Python | 3.12 | `py -3.12` ile | `python` komutu Microsoft Store kısayoluna gidiyor, **`py` kullan** |
| VS Code | — | D'de | |

## 4. Yapılanlar (sırayla)

1. **2026-12-06:** Yol Haritası PDF'i okundu. Gereken programlar listelendi: JDK 17, Git, IntelliJ, Wireshark + Npcap, nc/telnet, (sadece netem makinesine) VirtualBox + Ubuntu.
2. PC tarandı. Git ve Python vardı. Java 25 vardı ama proje **17** istiyor. Geri kalanlar eksikti.
3. Mac için ayrı bir kurulum talimatı yazıldı: `MAC_KURULUM_Claude_Code_icin.md`.
4. Implementasyon Rehberi PDF'i okundu. Değerlendirme değişti: **Maven 3.9+ da kurulacak** (repoda henüz `mvnw` yok) ve **Telnet** açılacak.
5. **Ubuntu kararı:** Bu PC'ye kurulmayacak. Ubuntu sadece netem (T2–T8 testleri) için lazım. Seçenekler: hocaya clumsy'yi sormak ya da VM'i RAM'i yüksek başka bir ekip üyesinin kurması.
6. Temurin JDK 17 → `D:\Dev\Java\jdk-17` kuruldu. `JAVA_HOME` ve PATH ayarlandı.
7. Maven 3.9.16 indirildi (SHA-512 doğrulandı) → `D:\Dev\maven`. `settings.xml` ile kütüphane deposu D'ye alındı.
8. IntelliJ IDEA 2025.3 → `D:\Dev\JetBrains\IntelliJ IDEA` kuruldu. Önbellek yolları D'ye alındı.
9. Wireshark ilk denemede C dolu olduğu için başarısız oldu (hata 112). C tarandı. Önbellekler ve hiberfil.sys için kullanıcıdan onay çıkmadı, **dokunulmadı**.
10. C'de yer açmak için kullanıcının onayıyla kişisel dosyalar D'ye **taşındı** (hiçbir şey silinmedi, her dosya doğrulandı). C'de ~13,8 GB boş yer açıldı.
11. Wireshark 4.6.10 → `D:\Dev\Wireshark`, Npcap 1.90 ve Telnet Client kuruldu.
$1$114. Proje iskeleti (Rehber Adım 2) kuruldu: parent pom + `lanlink-common`/`lanlink-server`/`lanlink-client`, `Constants`, Maven Wrapper, shade eklentisi. `mvnw.cmd package` → BUILD SUCCESS. Sıradaki iş: Adım 3 (protokol kütüphanesi).

## 5. Yapılacaklar

### 5.1 Hemen (Gün 0 / Gün 1 sabahı)
- [ ] Açık terminalleri ve VS Code'u kapatıp yeniden aç. `java -version` 17 göstermeli.
- [ ] IntelliJ'i ilk kez aç ve ücretsiz kullanımı seç.
- [x] GitHub reposu: **https://github.com/KR5T/499-Proje** (public). `D:\499 Proje` buna bağlı, ilk commit gönderildi.
- [ ] 5 kişiyi collaborator ekle (davetleri kabul etmeleri gerekiyor), `main` branch'ini korumaya al.
- [ ] Mac'li ekip üyelerine `MAC_KURULUM_Claude_Code_icin.md` dosyasını gönder.
- [ ] Hocaya sor: "netem yerine **clumsy** (Windows) kullanabilir miyiz?" Cevap hayırsa VM'i kimin kuracağını belirle (K6, RAM'i 8 GB üstü olan biri).
- [ ] Hocanın **Word rapor şablonunu** iste.
- [ ] K1–K6 görev dağılımında isimleri doldur (Yol Haritası, Bölüm 4).

### 5.2 Proje iskeleti (Rehber Adım 2)
- [x] Repo kökü = `D:\499 Proje` (rehberdeki `lanlink/` klasörü burası).
- [x] Parent `pom.xml` + 3 modül (`lanlink-common`, `lanlink-server`, `lanlink-client`). Java 17, JUnit 5.10.2, JavaFX 21.0.2.
- [x] **Maven Wrapper eklendi** (3.9.16): `mvn wrapper:wrapper`. Böylece Mac'liler ve VM Maven kurmadan `./mvnw` kullanabilir.
- [x] `Constants` sınıfı, `.gitignore`, `.gitattributes` (`mvnw` LF), `README`. Shade eklentisi şimdiden pom'larda (main sınıfları henüz yok).
- [x] Kontrol: `mvnw.cmd package` → **BUILD SUCCESS** (2026-12-06).

### 5.3 Kod (Gün 1, Rehber Adım 3–9)
- [ ] Adım 3: Protokol kütüphanesi (`ErrorCode`, `ProtocolException`, `Command`, `Message`, `Parser`) + `ParserTest` (Türkçe "şişli çiçek" testi dahil). Sorumlu: K1.
- [ ] Adım 4: Sunucu çekirdeği (`LanLinkServer`, `ClientHandler`, `ClientRegistry`). Telnet ile elle test. Sorumlu: K2.
- [ ] Adım 5: Client çekirdeği + CLI (`LanLinkClient`, `ClientListener`, `CliMain`). Sorumlu: K5.
- [ ] Adım 6: UDP keşif + heartbeat (`DiscoveryResponder`, `PresenceMonitor`, `Discovery`, `HeartbeatSender`). Sorumlu: K3.
- [ ] Adım 7: Dosya transferi (`FileSender`, `FileReceiver`, `readLineRaw`, SHA-256). CLI'a `/send <nick> <dosya>` eklenecek. Sorumlu: K4.
- [ ] Adım 8: JavaFX GUI (`LanLinkApp`, `Launcher`). Sorumlu: K5.
- [ ] Adım 9: Shade JAR'ları. **Client JAR'ı her işletim sisteminde ayrı derlenir** (Windows, Intel Mac, M serisi Mac). Sunucu JAR'ı her yerde çalışır.
- [ ] Her önemli metodun üstüne `// Kaynak: <link>` yorumu (Yol Haritası, Bölüm 6). Link uydurulmayacak.

### 5.4 Ağ ve test (Gün 1 akşamı)
- [ ] Hepsi telefon hotspot'unda olacak (okul Wi-Fi'ı kullanılmaz). Herkes birbirine `ping` atabilmeli.
- [ ] Windows Firewall'da Java için "Özel ağlar" izni verilecek, hotspot ağ profili **Özel** yapılacak.
- [ ] LAN kontrol listesi (Yol Haritası, Bölüm 7): IP yazmadan bağlanma < 3 s, ERR 409/401, 50 MB dosyada SHA-256 eşleşmesi, heartbeat ile ~16 s'de listeden düşme, yeniden bağlanma, 10 client aynı anda.
- [ ] Adım 10: JUnit testleri + `LoadTest` (T9: 6 client × 10 mesaj/s × 60 s → 3600/3600, duplicates = 0). Sorumlu: K6.
- [ ] JAR'ları GitHub Releases'a yükle.

### 5.5 Ölçüm (Gün 2, 2026-12-07)
- [ ] T1–T8, her biri 5 tekrar. CSV'ler `results/` klasörüne, `.pcapng` kayıtları `captures/` klasörüne.
- [ ] Wireshark filtreleri: `tcp.port == 5050`, `udp.port == 5051`, `tcp.flags.syn == 1 or tcp.flags.fin == 1`, `tcp.analysis.retransmission`, `tcp.analysis.duplicate_ack`, `tcp.analysis.out_of_order`.
- [ ] İstatistik: ortalama ± standart sapma (`py -3.12` + pandas/matplotlib veya Excel). Grafikler: kayıp oranı → throughput, T1/T2/T3 RTT.

### 5.6 Teslim ve sunum
- [ ] İngilizce final raporu (hocanın şablonuna göre, 10 bölüm; Yol Haritası Bölüm 8). Editör: K1.
- [ ] 10–12 slaytlık sunum, kişi başı ~2 slayt.
- [ ] `docs/PROTOCOL.md`, README (derleme, çalıştırma, ekran görüntüsü).
- [ ] 2 dakikalık yedek demo videosu (USB + telefon), hazır `.pcapng` kayıtları, iki şarjlı hotspot telefonu.
- [ ] Tam prova (2026-12-07 akşamı).

### 5.7 Ertelenenler (projeyle ilgisiz)
- [ ] C diskindeki önbellekler (VS Code ~2,5 GB, `$WINDOWS.~BT` 455 MB vb.) ve `hiberfil.sys` (2,8 GB): kullanıcı "sonra bakarız" dedi. **Onaysız silinmez.**
