# LANLink — Proje Hafızası

> Bu repoda çalışan her Claude ve ekip üyesi için ortak not defteri.
> **Yeni bir konuşmaya başlarken önce bunu oku.** İş bitince "Durum" ve "Yapılacaklar" bölümlerini güncelle.
> Son güncelleme: 2026-12-06

## Çalışma kuralları (Claude için)
- **Sormadan commit atma, push etme.** Soru sorulduysa sadece cevapla. Dosya değişikliği, commit ve push için ayrı ayrı onay al.
- **Sormadan dosya silme.** Kişisel dosyalar (mp3, mp4 vb.) asla silinmez. Yer açmak gerekirse taşımayı öner.
- Kullanıcı işletim sistemiyle uğraşmak istemiyor: **Ubuntu/VM kurulmayacak.**
- Türkçe, sade anlat. Kullanıcı Windows (PowerShell) kullanıyor, Mac'i yok.
- Hafıza bu dosyada tutulur, Claude'un genel hafızasında değil.

## Proje
- **LANLink:** LAN'da sunucu IP'si yazmadan sohbet ve client'tan client'a dosya transferi. Bilgisayar ağları dersi, 6 kişilik ekip.
- **Teknoloji:** Java 17, Maven, JavaFX 21, JUnit 5. Paket adı: `edu.baskent.lanlink`.
- **Modüller:** `lanlink-common` (protokol), `lanlink-server`, `lanlink-client` (GUI + `--cli`).
- **Portlar:** TCP 5050 (kontrol), UDP 5051 (keşif, `LANLINK/1` öneki).
- **Repo:** https://github.com/KR5T/499-Proje (public). Yerelde `D:\499 Proje`.
- **Takvim:** 2026-12-06 kod · 2026-12-07 ölçüm, rapor, prova · **2026-12-08 sunum**.
- **Kaynak PDF'ler** (repoda yok, isim içeriyor): *Yol Haritası* (plan, K1–K6 görevleri, T1–T9) ve *Implementasyon Rehberi* (12 adım, tüm sınıfların örnek kodu).
  Okumak için: `py -3.12` + `pypdf` (geçici bir klasöre `pip install --target`).

## Derleme
| Nerede | Komut |
|---|---|
| PowerShell | `.\mvnw.cmd package` |
| cmd | `mvnw.cmd package` |
| Mac | `./mvnw package` |

Başarılıysa sonda `BUILD SUCCESS` yazar. Çıktılar: `lanlink-server/target/lanlink-server.jar`, `lanlink-client/target/lanlink-client.jar`.

## Yapılanlar
- [x] **Geliştirme ortamı kuruldu (KR5T'nin Windows PC'si):** Temurin JDK 17, Maven 3.9.16, IntelliJ IDEA 2025.3, Wireshark 4.6.10 + Npcap, Telnet Client. Zaten kurulu olanlar: Git, Python 3.12 (`py` komutuyla), VS Code (Java eklentileri).
- [x] **Mac kurulum talimatı yazıldı:** `MAC_KURULUM_Claude_Code_icin.md` (Mac'teki Claude Code'a verilecek).
- [x] **Ubuntu kararı:** KR5T'nin PC'sine kurulmayacak. Sadece netem testleri (T2–T8) için gerekiyor.
- [x] **GitHub reposu açıldı** ve bağlandı. Bir ekip arkadaşı collaborator olarak eklendi.
- [x] **Proje iskeleti (Rehber Adım 2):** parent `pom.xml` + 3 modül, `Constants` sınıfı, Maven Wrapper (`mvnw`), shade eklentisi (JAR üretimi), `.gitignore`, `.gitattributes`, `README.md`. `.\mvnw.cmd package` → **BUILD SUCCESS**.

## Sıradaki iş: Adım 3, protokol kütüphanesi
- Kod rehberde hazır: *Implementasyon Rehberi* PDF'inde sayfa 6–10 (`ErrorCode`, `ProtocolException`, `Command`, `Message`, `Parser`, komut/alan tablosu, `ParserTest` örnekleri + Türkçe "şişli çiçek" testi).
- Plan: Claude yazar, `.\mvnw.cmd test` ile testleri yeşile getirir, **sonucu kullanıcıya gösterir. Commit'e kullanıcı karar verir.**

**Açık sorular (başlamadan önce kullanıcıya sor):**
- K1 (protokol sorumlusu) kim? Kullanıcının kendisi mi?
- Doğrudan `main`'e mi yazılacak, yoksa `feature/protocol` branch'i + pull request ile mi (rehberin önerdiği düzen)?

## Git notları
- Bu repoda commit e-postası gizlilik için GitHub noreply adresi (`.git/config`'te yerel ayar). **Değiştirme.**
- PDF'ler `.gitignore`'da (isim içeriyorlar, repo public).
- Commit mesajı PowerShell'de here-string ile verilemiyor; mesajı geçici bir dosyaya yazıp `git commit -F <dosya>` kullan.

## Yapılacaklar

**Ekip / organizasyon**
- [ ] Kalan ekip üyelerini collaborator ekle.
- [ ] K1–K6 görev dağılımında isimleri belirle. K1 (protokol) kimde? Henüz bilinmiyor.
- [ ] Hocaya sor: netem yerine **clumsy** olur mu? Olmazsa VM'i ekipten başka biri kursun.
- [ ] Hocadan Word rapor şablonunu iste.
- [ ] Mac'liler `MAC_KURULUM_Claude_Code_icin.md` ile kurulum yapsın.

**Kod (Rehber Adım 3–9)**
- [ ] 3: Protokol: `ErrorCode`, `ProtocolException`, `Command`, `Message`, `Parser` + `ParserTest` (K1)
- [ ] 4: Sunucu: `LanLinkServer`, `ClientHandler`, `ClientRegistry`. Telnet ile elle test. (K2)
- [ ] 5: Client + CLI: `LanLinkClient`, `ClientListener`, `CliMain` (K5)
- [ ] 6: UDP keşif + heartbeat: `DiscoveryResponder`, `PresenceMonitor`, `Discovery`, `HeartbeatSender` (K3)
- [ ] 7: Dosya transferi: `FileSender`, `FileReceiver`, SHA-256, CLI'a `/send` (K4)
- [ ] 8: JavaFX GUI: `LanLinkApp`, `Launcher` (K5)
- [ ] 9: JAR'lar. Client JAR'ı her işletim sisteminde ayrı derlenir.
- [ ] Önemli metotların üstüne `// Kaynak: <link>` (uydurma link yok).

**Test ve ölçüm**
- [ ] Telefon hotspot'unda LAN denemesi. Windows Firewall'da Java'ya "Özel ağlar" izni verilecek.
- [ ] JUnit + LoadTest (T9: 3600/3600, duplicate 0) (K6)
- [ ] T1–T8 ölçümleri, 5'er tekrar → `results/` (CSV), `captures/` (.pcapng)

**Teslim**
- [ ] İngilizce rapor, 10–12 slaytlık sunum, `docs/PROTOCOL.md`, README, 2 dakikalık demo videosu, prova (2026-12-07 akşamı)
