# Measurement results

All files are CSV and are appended to by the tools themselves. To re-run the measurements, see `tools/macos-netem-tests.sh` and the `Bench` class.

| File | Test | Environment |
|---|---|---|
| `rtt_T1_r1..r5.csv` | **T1** RTT, 60 pings (1/s) per run, 5 runs (`--cli <ip> <nick> --ping T1_rN`) | **Real LAN, 2026-12-07:** Windows server (`lab`, 10.247.220.12) and macOS client on the same Wi-Fi |
| `discovery.csv`, rows `T1_LAN` | **T1** discovery time (DISCOVER → SERVER_HERE), 5 runs | Same real LAN. Values are from the client log; every run succeeded on the first attempt. |
| `throughput.csv`, rows `WIN_20261207_*.jpg` | File transfer of a 154 KB photo | Real LAN, Mac → Windows, sent from the GUI |
| `throughput.csv`, rows `demo50_50MB.bin` | 50 MB transfer for demo step 4 (SHA-256 check), 3 runs | One Mac, loopback (server and both clients local) |
| `load_T9.csv`, rows with `clients=6` | **T9** 6 clients × 10 msg/s × 60 s, 5 runs (`Bench load`) | One Mac, loopback |
| `load_T9.csv`, row with `clients=12` | Success criterion "at least 10 simultaneous clients": 12 clients × 10 msg/s × 30 s | One Mac, loopback |

## T2–T7 (macOS dummynet, loopback, 2026-12-07)

Produced by `sudo bash tools/macos-netem-tests.sh`. The script shapes only traffic going to TCP 5050, coming from TCP 6001 (file data) and going to UDP 5051.

| File / rows | Test | Result |
|---|---|---|
| `throughput.csv`, rows `T1L_*`; `discovery.csv`, rows `T1L`; `order.csv`, row `T1L` | Loopback baseline | 10 MB 5/5 SHA OK (~1333 Mbit/s), discovery 5/5, 1000/1000 messages in order |
| `rtt_T2_r1..r5.csv` | **T2** delay 100 ms | RTT 101.3 ± 0.7 ms (305 probes) |
| `rtt_T3_r1..r5.csv`, `order.csv` rows `T3_r*` | **T3** delay re-drawn every 0.2 s between 80 and 120 ms (approximates jitter) | RTT 101.3 ± 11.8 ms; 5 × 1000 messages, 0 missing / duplicate / out of order |
| `throughput.csv`, rows `T4_loss1/5/5c/10` | **T4** loss 1 / 5 / 10 % (10 MB, 5 runs each) | ~1136 / 478 / 144 Mbit/s; SHA-256 15/15 |
| `discovery.csv` rows `T5`; `presence.csv` | **T5** loss 20 % | Discovery 19/20 (6 needed a retry); 0 false offline in 120 s |
| `throughput.csv`, row `T7_10MB.bin` | **T7** rate 1 Mbit/s | 1 run, 110 s (0.76 Mbit/s), SHA OK. The other 4 runs failed: the transfer filled the pipe, heartbeats waited > 15 s and the server dropped both clients (finding, see report). |

T6 (reorder) and T8 (duplicate) cannot be emulated with dummynet.

## Captures (`captures/`)

| File | Contents |
|---|---|
| `T1_local_session.pcap` | Loopback demo session: JOIN, LIST, MSG (ALL/PM), PING/PONG, FILE_OFFER/ACCEPT, file data on port 6001, BYE |
| `T4_loss5_headers.pcap` | 10 MB transfer under 5 % loss. Headers only: `editcap -s 96`; the payload is random data. Wireshark: 66 retransmissions (61 fast), 282 duplicate ACKs, 1145 data segments. |

The real-LAN capture (Wi-Fi, Windows server) is **not** in the repository because it contains MAC addresses and a user's profile photo. Its analysis is in the report.
