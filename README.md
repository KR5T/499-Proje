# LANLink

LAN üzerinde sunucu IP'si yazmadan (UDP broadcast keşfi) sohbet ve doğrudan client'tan client'a dosya transferi yapan Java uygulaması. Bilgisayar ağları dersi projesi.

- **Kontrol kanalı:** TCP 5050 · **Keşif:** UDP 5051 (`LANLINK/1` öneki)
- **Teknolojiler:** Java 17 (Temurin), Maven, JavaFX 21, JUnit 5
- **Modüller:** `lanlink-common` (protokol), `lanlink-server`, `lanlink-client` (GUI + `--cli`)

## Kurulum

| | Windows | Mac |
|---|---|---|
| Java 17 | [Temurin 17](https://adoptium.net) (kurulumda "Set JAVA_HOME" işaretli) | `brew install --cask temurin@17` |
| Maven | Repodaki `mvnw.cmd` (eklenince) veya Maven 3.9+ | `./mvnw` veya `brew install maven` |
| Wireshark | wireshark.org (Npcap ile) | Bkz. [`MAC_KURULUM_Claude_Code_icin.md`](MAC_KURULUM_Claude_Code_icin.md) |

Kontrol: `java -version` → 17.x, `mvn -v` → Java 17.

## Derleme ve çalıştırma

Maven kurmanıza gerek yok, repodaki wrapper kullanılır (ilk çalıştırmada Maven'ı kendisi indirir).

```bash
./mvnw package          # Windows: mvnw.cmd package
java -jar lanlink-server/target/lanlink-server.jar lab
java -jar lanlink-client/target/lanlink-client.jar
```

> Client JAR'ı JavaFX yüzünden işletim sistemine özeldir. Her makine client'ı kendisi derler.

## Ekip için notlar

- Çalıştırma, bağlanma, iki bilgisayarla deneme ve test listesi: [`NASIL_CALISTIRILIR.md`](NASIL_CALISTIRILIR.md)
- Mac'ten client olarak bağlanma (kurulum, derleme, izinler): [`MAC_CLIENT_KILAVUZU.md`](MAC_CLIENT_KILAVUZU.md)
- Proje durumu ve yapılacaklar: [`memory.md`](memory.md)
- Çalışma düzeni: her iş için bir branch (`feature/...`) açılır ve pull request ile `main`'e birleştirilir.
