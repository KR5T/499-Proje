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

The T2–T8 results (`rtt_T2_*`, `rtt_T3_*`, `order.csv`, `throughput.csv` rows `T1L`/`T4_*`/`T7`, `discovery.csv` rows `T5`, `presence.csv`) are added by `tools/macos-netem-tests.sh`. That script uses macOS dummynet on the loopback interface instead of Linux netem.
