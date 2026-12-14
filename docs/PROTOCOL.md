# LANLink v1 Protocol Specification

LANLink v1 is a line-based, human-readable application-layer protocol for chat and peer-to-peer file transfer on a single IPv4 LAN. It was designed so that every message can be read directly in Wireshark's *Follow TCP Stream* view.

| Channel | Transport | Port | Purpose |
|---|---|---|---|
| Discovery and presence | UDP | 5051 | `DISCOVER`, `SERVER_HERE`, `HEARTBEAT` |
| Control session | TCP | 5050 | Login, chat, user list, latency probes, file offers, profile photos |
| File data | TCP | One port per transfer, chosen by the sender | Raw file bytes plus a SHA-256 trailer |

The constants are defined once in `lanlink-common/.../Constants.java`.

## 1. General rules

- **Encoding:** UTF-8. Every message is exactly one line ending in LF (`\n`). A trailing CR is stripped, so `telnet` clients also work.
- **Maximum line length:** 4096 bytes, including the command word. Longer lines get `ERR 413 LINE_TOO_LONG`.
- **Message structure:** an upper-case command word followed by space-separated fields. Free text, such as a chat message, is always the last field and may contain spaces.
- **UDP prefix:** every UDP datagram starts with `LANLINK/1 `. Datagrams without this prefix are ignored, so unrelated broadcast traffic on port 5051 is harmless.
- **Nicknames:** 3–16 characters from `[A-Za-z0-9_]`.
- **Replies:**
  - `JOIN`, `AVATAR`, `STATUS`, `FILE_OFFER`, `FILE_ACCEPT` and `FILE_REJECT` are answered with `OK <command>` or `ERR`.
  - `LIST` is answered with `USERS`.
  - `PING` is answered with `PONG`.
  - `MSG` gets a reply only if it fails (`ERR`).
- **Errors:** an error never closes the connection.

```
tcp-message = command *(SP field) [SP text] LF
udp-message = "LANLINK/1" SP command *(SP field)
command     = 1*(UPPER / "_")
field       = 1*(VCHAR without SP)
text        = *(VCHAR / SP)
```

## 2. Messages

### 2.1 UDP 5051

| Command | Direction | Syntax | Example |
|---|---|---|---|
| `DISCOVER` | client → broadcast | `LANLINK/1 DISCOVER` | `LANLINK/1 DISCOVER` |
| `SERVER_HERE` | server → client (unicast) | `LANLINK/1 SERVER_HERE <ip> <tcpPort> <name>` | `LANLINK/1 SERVER_HERE 192.168.1.20 5050 lab` |
| `HEARTBEAT` | client → server, every 5 s | `LANLINK/1 HEARTBEAT <nick>` | `LANLINK/1 HEARTBEAT ali` |

**How `DISCOVER` is sent:**
- The client sends it to `255.255.255.255` and to the directed broadcast address of every active interface, for example `192.168.1.255`.
- It waits 1 s for answers and retries up to 3 times. If no server answers, it asks the user for a manual IP.
- Answers are de-duplicated by `ip:port`.
- The `<ip>` in `SERVER_HERE` is the address of the server interface that faces the client. The client uses the datagram's real source address.

### 2.2 TCP 5050: control session

| Command | Direction | Syntax | Example |
|---|---|---|---|
| `JOIN` | C → S | `JOIN <nick>` | `JOIN ali` |
| `MSG` (send) | C → S | `MSG <ALL or nick> <text>` | `MSG ALL Hello everyone` |
| `MSG` (deliver) | S → C | `MSG <from> <ALL or PM> <text>` | `MSG ali PM Are you ready?` |
| `LIST` | C → S | `LIST` | `LIST` |
| `USERS` | S → C | `USERS <nick,nick,...>`, sorted alphabetically | `USERS ali,ayse,mert` |
| `PING` | C → S | `PING <seq> <sendTimeMs>` | `PING 7 1729411200123` |
| `PONG` | S → C | `PONG <seq> <sendTimeMs>`, echoed unchanged | `PONG 7 1729411200123` |
| `FILE_OFFER` (send) | C → S | `FILE_OFFER <to> <fileName> <sizeBytes> <dataPort> [ALL]` | `FILE_OFFER ayse report.pdf 10485760 6001` |
| `FILE_OFFER` (deliver) | S → C | `FILE_OFFER <from> <fileName> <sizeBytes> <ip> <dataPort> [ALL]` | `FILE_OFFER ali report.pdf 10485760 192.168.1.31 6001` |
| `FILE_ACCEPT` / `FILE_REJECT` | C → S → C | `FILE_ACCEPT <from> <fileName>` | `FILE_ACCEPT ali report.pdf` |
| `AVATAR` (send) | C → S | `AVATAR <base64-jpeg>` | `AVATAR /9j/4AAQSkZJRg...` |
| `AVATAR` (deliver) | S → C | `AVATAR <nick> <base64-jpeg>` | `AVATAR ali /9j/4AAQSkZJRg...` |
| `STATUS` (send) | C → S | `STATUS <ONLINE or DND or AFK or INVISIBLE>` | `STATUS DND` |
| `STATUS` (deliver) | S → C | `STATUS <nick> <state>` | `STATUS ali DND` |
| `OK` / `ERR` | S → C | `OK <command>` · `ERR <code> <reason>` | `ERR 409 NICK_TAKEN` |
| `BYE` | C → S | `BYE` | `BYE` |

**When the server sends `USERS`:**
- after `LIST`, to the client that asked;
- to every client whenever someone joins or leaves (`JOIN`, `BYE`, a dropped connection, or a missed-heartbeat timeout), and when someone becomes invisible or stops being invisible.
- Each client gets its own view: users whose status is `INVISIBLE` are left out of everyone's list except their own.

**`PING`/`PONG`:** `PING` is allowed before `JOIN`. The client computes RTT = time the `PONG` arrives − `sendTimeMs`.

**`FILE_OFFER`:** the server inserts the sender's IP address, taken from the TCP connection, before forwarding the offer to the receiver.

**`AVATAR`:** this command was added after the proposal.
- The client crops the image to a square, scales it to 64×64, encodes it as JPEG, then base64. The base64 string is at most 3800 characters, so the delivered line stays under 4096 bytes.
- The server keeps one photo per nick and replies `OK AVATAR`. It then broadcasts `AVATAR <nick> <base64>` to everyone, including the sender.
- Right after a successful `JOIN`, the server sends the newcomer the stored photos of all other users.
- A photo is forgotten when its owner leaves.
- A server that predates `AVATAR` answers `ERR 400`. The client treats that as "photos not supported" and continues normally.

**`FILE_OFFER ... ALL`:** added after the proposal. The optional last field `ALL` marks a file sent from the public chat. The data still goes peer-to-peer, so the sender opens one data port and sends one `FILE_OFFER` per recipient. The server forwards the `ALL` marker unchanged. The receiver shows the transfer in the public chat instead of the private one. Any other fifth field gets `ERR 400`.

**`STATUS`:** added after the proposal.
- States: `ONLINE` (default, green), `DND` "do not disturb" (red), `AFK` "away" (yellow), `INVISIBLE` (no colour).
- The server stores one state per nick, replies `OK STATUS`, then broadcasts `STATUS <nick> <state>` to everyone, including the sender.
- `INVISIBLE` is sent only back to its owner. Everyone else gets a new `USERS` list without that nick and does not receive that user's `AVATAR`. An invisible user can still send messages and files.
- When a user leaves `INVISIBLE`, the server sends the new `USERS` list, then the `STATUS`, then the stored `AVATAR` again to the others.
- Right after a successful `JOIN`, the server sends the newcomer every state other than `ONLINE` and `INVISIBLE`.
- An unknown state gets `ERR 400`. A server that predates `STATUS` also answers `ERR 400`. The client treats that as "statuses not supported".
- The GUI client applies two local rules. In `DND` it rejects incoming file offers automatically, without asking. After 5 minutes without mouse or keyboard input, it switches from `ONLINE` to `AFK`, and switches back on the next input.
- Muting a user is a client-side feature and is not part of the protocol. The client hides that user's messages and rejects their file offers without showing them.

### 2.3 File data connection

1. The sender opens a listening TCP socket on a free port (the `<dataPort>`) before it sends `FILE_OFFER`.
2. After `FILE_ACCEPT`, the receiver connects directly to `<ip>:<dataPort>`. The server is not involved in the data transfer.
3. The sender writes:
   ```
   FILE <fileName> <sizeBytes>\n
   <exactly sizeBytes raw bytes, in 8 KB blocks>
   SHA256 <64 hex chars>\n
   ```
4. The receiver computes SHA-256 over the bytes it received and replies `FILE_OK\n` if it matches or `FILE_BAD\n` if not. Both sides then close the connection.
5. On `FILE_BAD`, the receiver deletes the file.
6. The receiver keeps only the last path component of `<fileName>`, so a name like `../x` cannot write outside the download folder.
7. Spaces in file names are replaced with `_` so that the name stays a single field.

The sender's listening socket waits at most 60 s for the receiver to connect.

## 3. Error codes

| Code | Reason | When |
|---|---|---|
| 400 | `BAD_REQUEST` | Unknown command, wrong number of fields, invalid nickname, or invalid base64 in `AVATAR` |
| 401 | `NOT_JOINED` | Any command other than `JOIN` or `PING` before a successful `JOIN` |
| 404 | `USER_NOT_FOUND` | Private message or file offer to a user who is not online |
| 409 | `NICK_TAKEN` | Nickname already in use, or a second `JOIN` on the same connection |
| 413 | `LINE_TOO_LONG` | Line longer than 4096 bytes |
| 500 | `SERVER_ERROR` | Unexpected failure; the client also uses it for local send errors |

## 4. Timers

| Timer | Value |
|---|---|
| Heartbeat interval | 5 s |
| Offline after | 15 s without a heartbeat (3 missed). The server closes the TCP connection and broadcasts `USERS`. |
| Presence check period | 1 s |
| Discovery | 1 s per attempt, 3 attempts |
| TCP connect timeout (client) | 3 s |
| Reconnect (GUI) | 3 attempts, 2 s apart, same address and nick |
| File data accept timeout | 60 s |

## 5. Example session

```
C → broadcast  LANLINK/1 DISCOVER
S → C          LANLINK/1 SERVER_HERE 192.168.1.20 5050 lab
C → S          JOIN ali
S → C          OK JOIN
S → all        USERS ali,ayse
C → S          AVATAR /9j/4AAQ...
S → C          OK AVATAR
S → all        AVATAR ali /9j/4AAQ...
C → S          MSG ALL Hello everyone
S → all        MSG ali ALL Hello everyone
C → S          MSG ayse Are you ready?
S → ayse       MSG ali PM Are you ready?
C → S          PING 1 1729411200123
S → C          PONG 1 1729411200123
C → S          FILE_OFFER ayse report.pdf 10485760 6001
S → C          OK FILE_OFFER
S → ayse       FILE_OFFER ali report.pdf 10485760 192.168.1.31 6001
ayse → S       FILE_ACCEPT ali report.pdf
S → ayse       OK FILE_ACCEPT
S → ali        FILE_ACCEPT ayse report.pdf
ayse → ali:6001  (data connection) FILE report.pdf 10485760 … SHA256 9f86d0… / FILE_OK
C → S (UDP)    LANLINK/1 HEARTBEAT ali        (every 5 s)
C → S          BYE
S → all        USERS ayse
```
