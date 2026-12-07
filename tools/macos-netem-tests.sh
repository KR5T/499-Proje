#!/bin/bash
# LANLink T1–T9 ölçümleri, macOS'ta (öneri bölüm 8).
# Linux netem yerine macOS'un yerleşik dummynet'i (pfctl + dnctl) kullanılır.
# Emülasyon YALNIZCA loopback'te (127.0.0.1) ve YALNIZCA LANLink portlarında uygulanır:
#   TCP 5050'ye giden (client -> sunucu), TCP 6001'den çıkan (dosya verisi), UDP 5051'e giden.
# Wi-Fi ve diğer uygulamalar etkilenmez. Bitince (veya Ctrl+C ile) kurallar kaldırılır.
#
# Çalıştırma (proje klasöründe, Terminal'de):   sudo bash tools/macos-netem-tests.sh
# Önce derleme:  ./mvnw package
#
# dummynet'te karşılığı olmayanlar: jitter (yaklaşık: gecikme 0,2 s'de bir 80–120 ms arası
# rastgele yeniden ayarlanır), reordering (T6) ve duplicate (T8) desteklenmez; raporda kısıt.

set -u
if [ "$(id -u)" -ne 0 ]; then echo "sudo ile çalıştırın: sudo bash $0"; exit 1; fi
USER_NAME="${SUDO_USER:?sudo ile çalıştırın}"
REPO="$(cd "$(dirname "$0")/.." && pwd)"
CJAR="$REPO/lanlink-client/target/lanlink-client.jar"
SJAR="$REPO/lanlink-server/target/lanlink-server.jar"
[ -f "$CJAR" ] && [ -f "$SJAR" ] || { echo "Önce derleyin: ./mvnw package"; exit 1; }
cd "$REPO"
mkdir -p results captures
chown "$USER_NAME" results captures
LOG="$REPO/results/netem_run.log"
asuser() { sudo -u "$USER_NAME" "$@"; }
log() { echo "[$(date +%T)] $*" | tee -a "$LOG"; }
bench() { asuser /usr/bin/java -cp "$CJAR" edu.baskent.lanlink.client.Bench "$@" 2>&1 | tee -a "$LOG"; }
rtt() {   # rtt <etiket> <tekrar>
  for r in $(seq 1 "$2"); do
    asuser /usr/bin/java -jar "$CJAR" --cli 127.0.0.1 "rtt_$1" --ping "$1_r$r" < /dev/null 2>&1 | grep -v JavaFX | tee -a "$LOG"
  done
}

ANCHOR="com.apple/lanlink"
TOKEN=""
SERVER_PID=""
JITTER_PID=""
cleanup() {
  [ -n "$JITTER_PID" ] && kill "$JITTER_PID" 2>/dev/null
  pfctl -a "$ANCHOR" -F all >/dev/null 2>&1
  dnctl -q flush 2>/dev/null
  [ -n "$TOKEN" ] && pfctl -X "$TOKEN" >/dev/null 2>&1
  [ -n "$SERVER_PID" ] && kill "$SERVER_PID" 2>/dev/null
  pkill -f "lanlink-server.jar bench" 2>/dev/null   # sudo -u ile başlayan java alt süreci de kapansın
  chown -R "$USER_NAME" results captures 2>/dev/null
  log "Temizlendi: dummynet kuralları kaldırıldı, yerel sunucu kapatıldı."
}
trap cleanup EXIT INT TERM

shape() {   # shape "<dnctl pipe parametreleri>"
  dnctl pipe 1 config $1
  log "dummynet: $1"
}
noshape() { dnctl pipe 1 config; log "dummynet: koşul yok"; }

log "=== LANLink macOS ölçümleri başladı ==="
asuser /usr/bin/java -jar "$SJAR" bench > results/netem_server.log 2>&1 &
SERVER_PID=$!
sleep 3

dnctl pipe 1 config
pfctl -a "$ANCHOR" -f - <<'RULES'
dummynet in quick on lo0 proto tcp from any to any port 5050 pipe 1
dummynet in quick on lo0 proto tcp from any port 6001 to any pipe 1
dummynet in quick on lo0 proto udp from any to any port 5051 pipe 1
RULES
TOKEN=$(pfctl -E 2>&1 | awk '/Token/ {print $3}')
log "pf etkin (token $TOKEN), kurallar $ANCHOR çapasında"

# --- T1 (yerel karşılaştırma) + Wireshark için örnek oturum kaydı ---
noshape
tcpdump -i lo0 -s 0 -w captures/T1_local_session.pcap 'tcp port 5050 or tcp port 6001 or udp port 5051' >/dev/null 2>&1 &
TD=$!; sleep 1
bench session 127.0.0.1
sleep 1; kill $TD
bench throughput 127.0.0.1 T1L 10 5
bench discovery 127.0.0.1 T1L 5
bench order 127.0.0.1 T1L 1000 100

# --- Gerçek LAN kaydı (Wi-Fi, Windows sunucusu): DISCOVER broadcast, el sıkışma, JOIN, PING, HEARTBEAT, FIN ---
IFACE=$(route -n get default 2>/dev/null | awk '/interface/ {print $2}')
if [ -n "$IFACE" ]; then
  tcpdump -i "$IFACE" -s 0 -w captures/T1_lan_session.pcap 'tcp port 5050 or udp port 5051' >/dev/null 2>&1 &
  TD=$!; sleep 1
  asuser /usr/bin/java -jar "$CJAR" --cli capture_mac --ping T1_lan_capture < /dev/null > /dev/null 2>&1 &
  CP=$!; sleep 14; kill $CP 2>/dev/null; sleep 2; kill $TD
  log "LAN kaydı: captures/T1_lan_session.pcap ($IFACE)"
fi

# --- T2: 100 ms gecikme ---
shape "delay 100"
rtt T2 5

# --- T3: 100 ms ± 20 ms jitter (yaklaşık) ---
( while :; do dnctl pipe 1 config delay $((80 + RANDOM % 41)) >/dev/null 2>&1; sleep 0.2; done ) &
JITTER_PID=$!
log "dummynet: delay 80–120 ms rastgele (jitter yaklaşık)"
rtt T3 5
for r in 1 2 3 4 5; do bench order 127.0.0.1 "T3_r$r" 1000 50; done
kill $JITTER_PID; JITTER_PID=""

# --- T4: paket kaybı 1 %, 5 %, 10 % (10 MB dosya) ---
for loss in 1 5 10; do
  shape "plr 0.$(printf '%02d' $loss)"
  if [ "$loss" = 5 ]; then
    tcpdump -i lo0 -s 0 -w captures/T4_loss5.pcap 'tcp port 6001' >/dev/null 2>&1 &
    TD=$!; sleep 1
    bench throughput 127.0.0.1 "T4_loss${loss}c" 10 1
    sleep 1; kill $TD
    bench throughput 127.0.0.1 "T4_loss${loss}" 10 4
  else
    bench throughput 127.0.0.1 "T4_loss${loss}" 10 5
  fi
done

# --- T5: %20 kayıp, keşif ve heartbeat ---
shape "plr 0.20"
bench discovery 127.0.0.1 T5 20
bench presence 127.0.0.1 T5 120

# --- T7: 1 Mbit/s, 10 MB dosya ---
shape "bw 1Mbit/s"
bench throughput 127.0.0.1 T7 10 5

noshape
log "=== Bitti. Sonuçlar results/, kayıtlar captures/ ==="
