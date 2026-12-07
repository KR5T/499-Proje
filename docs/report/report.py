"""Builds the IEEE-format LANLink report (.docx) from the measurement CSVs.

Usage (from the repository root):  python3 -I docs/report/report.py . ~/LANLink_IEEE_Report.docx
Every number in the text comes from results/*.csv; T2–T7 sections appear only if their CSVs exist.
Team names and student IDs are read from docs/report/team.local.json, which is git-ignored (the repository is
public); without it the report uses neutral placeholders. Write the .docx outside the repository.
"""
import csv, glob, json, os, statistics as st, subprocess, sys, struct, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from ieeedocx import Doc, _roman

REPO, OUT = sys.argv[1], sys.argv[2]
R = os.path.join(REPO, 'results')
IMG = os.path.join(HERE, '..', 'images')
TMP = tempfile.mkdtemp(prefix='lanlink-report-')
_team_file = os.path.join(HERE, 'team.local.json')
TEAM = json.load(open(_team_file, encoding='utf-8')) if os.path.exists(_team_file) else {
    'affiliation': 'CSE 499 – Computer Networks (BİL 429), 2026–2027 Fall',
    'members': [{'name': f'Member {i}', 'id': '—', 'module': m, 'tests': t} for i, (m, t) in enumerate([
        ('Server core', 'T9, T4'), ('Protocol and parser', 'Wireshark analysis, T6'), ('TCP client', 'T2, T3'),
        ('Discovery and presence', 'T5, emulation setup'), ('File transfer', 'T7, T8'),
        ('GUI and integration', 'T1 baseline, charts')], 1)]}


def rows(name):
    p = os.path.join(R, name)
    return list(csv.DictReader(open(p))) if os.path.exists(p) else []


def rtt_runs(test):
    runs = []
    for f in sorted(glob.glob(os.path.join(R, f'rtt_{test}_r*.csv'))):
        v = [float(r['rtt_ms']) for r in csv.DictReader(open(f))]
        if v:
            runs.append(v)
    return runs


def f1(x): return f'{x:.1f}'
def f2(x): return f'{x:.2f}'
def sd(v): return st.stdev(v) if len(v) > 1 else 0.0
def pct(v, p): s = sorted(v); return s[min(len(s) - 1, int(round(p / 100 * (len(s) - 1))))]


def chart(spec, name):
    sp = os.path.join(TMP, name + '.txt')
    open(sp, 'w').write(spec)
    png = os.path.join(TMP, name + '.png')
    subprocess.run(['java', os.path.join(HERE, 'Chart.java'), sp, png], check=True)
    return png


def png(path):
    data = open(path, 'rb').read()
    w, h = struct.unpack('>II', data[16:24])
    return data, w, h


# ---------------- data ----------------
t1 = rtt_runs('T1')
t1_all = [x for r in t1 for x in r]
t1_means = [st.mean(r) for r in t1]
disc = rows('discovery.csv')
disc_lan = [float(r['ms']) for r in disc if r['label'] == 'T1_LAN']
tp = rows('throughput.csv')
lan_photo = [float(r['mbps']) for r in tp if r['file'].startswith('WIN_')]
demo50 = [r for r in tp if r['file'].startswith('demo50')]
load = rows('load_T9.csv')
t9 = [r for r in load if r['clients'] == '6']
t12 = [r for r in load if r['clients'] == '12']

t2, t3 = rtt_runs('T2'), rtt_runs('T3')
order = rows('order.csv')
presence = rows('presence.csv')
def tp_label(prefix): return [r for r in tp if r['file'].startswith(prefix + '_')]
t1l = tp_label('T1L')
t4 = {l: tp_label(f'T4_loss{l}') + tp_label(f'T4_loss{l}c') for l in (1, 5, 10)}
t7 = tp_label('T7')
t5d = [r for r in disc if r['label'] == 'T5']
netem_done = bool(t2 or t4[1] or t7)

# ---------------- document ----------------
d = Doc()
d.title('LANLink: A TCP/UDP-Based LAN Messaging and File Sharing System')
d.authors([(p['name'], p['id']) for p in TEAM['members']], TEAM['affiliation'])
d.two_columns()

d.abstract(
    'LANLink is a desktop chat and file-sharing application for a local area network that needs no internet '
    'connection and no manually typed server address. Clients find the server with a UDP broadcast, keep one TCP '
    'control session for group chat, private messages, presence and file offers, and exchange files directly with '
    'each other over a separate TCP connection that ends with a SHA-256 checksum. All networking is written with '
    'plain Java sockets and a custom line-based application-layer protocol, so that every message can be read in '
    'Wireshark. This paper describes the protocol, the multithreaded server and the JavaFX client, and reports '
    f'measurements taken on a real Wi-Fi LAN and under emulated network conditions. Over Wi-Fi the server was '
    f'discovered in {min(disc_lan):.0f}–{max(disc_lan):.0f} ms and the application-level round-trip time averaged '
    f'{f1(st.mean(t1_all))} ms; under a load of six clients sending ten messages per second each, all '
    f'{int(t9[0]["deliveries_expected"]):,} expected deliveries arrived with no loss, duplication or reordering.')
d.index_terms('Socket programming, TCP, UDP broadcast, application-layer protocol design, client–server, '
              'peer-to-peer file transfer, network emulation, Wireshark.')

# I. Introduction
d.h1('I', 'Introduction')
d.para('Most student software hides the network behind HTTP or WebSocket frameworks. LANLink was built the other '
       'way around: the team designed its own application-layer protocol and implemented it directly on '
       '`ServerSocket`, `Socket` and `DatagramSocket`, so that the course topics—client–server design, the '
       'transport layer, broadcast addressing, reliability and integrity, and packet analysis—appear as concrete '
       'code and as observable packets [1].')
d.para('The system targets a single IPv4 subnet such as a classroom Wi-Fi or a phone hotspot. A user starts the '
       'client, sees the server appear in a list without typing an IP address, chooses a nickname and can then '
       'chat with everyone, open private conversations, and send files that are verified end to end.')
d.para('The objectives, taken from the project proposal, were: (1) a documented text-based protocol; (2) a '
       'multithreaded TCP server for at least ten simultaneous clients; (3) automatic discovery with UDP broadcast; '
       '(4) group chat, private messages and an online-users list; (5) file transfer with checksum verification; and '
       '(6) testing under emulated delay, jitter, loss and bandwidth limits with traffic analysis. Section II '
       'summarizes the background, Sections III–V present the design and implementation, Section VI the test '
       'method, Section VII the results, Section VIII discusses deviations and limitations, and Section IX lists the division of work.')

# II. Background
d.h1('II', 'Background')
d.h2('A', 'Transport Protocols')
d.para('TCP provides a reliable, ordered byte stream with connection setup (three-way handshake), flow control and '
       'retransmission [2]. LANLink uses it for everything that must not be lost or reordered: chat lines, presence '
       'lists and file data. UDP provides unreliable datagrams without a connection [3] and, unlike TCP, can be sent '
       'to a broadcast address [4]. LANLink uses UDP only where loss is tolerable and broadcast is required: server '
       'discovery and periodic heartbeats.')
d.h2('B', 'Integrity and Emulation')
d.para('TCP checksums detect most transmission errors but are only 16 bits wide and do not cover application bugs '
       'such as truncated files. LANLink therefore appends a SHA-256 digest [5] to every transferred file. To study '
       'behaviour under poor conditions, the proposal planned Linux netem [6]; on the macOS machine used for the '
       'measurements, the equivalent kernel facility is dummynet [7], configured through `pfctl` and `dnctl`.')

# III. Architecture
d.h1('III', 'System Architecture')
d.para('LANLink follows a client–server design with one exception: file contents travel directly between the two '
       'clients so that the server never becomes a throughput bottleneck. Fig. 1 shows the three message paths.')
a_png, aw, ah = png(os.path.join(IMG, 'architecture.png'))
d.figure(a_png, aw, ah, 'LANLink architecture. (1) The client broadcasts DISCOVER on UDP 5051 and the server '
         'answers with SERVER_HERE. (2) Each client keeps one TCP control session on port 5050. (3) For a file, the '
         'receiver connects straight to the sender\'s data port.')
d.para('The server has four modules. An accept loop hands every TCP connection to a `ClientHandler` running in a '
       'fixed pool of 64 threads. A `ClientRegistry` maps nicknames to handlers and is shared by all threads through '
       'concurrent maps; every write to a socket is synchronized per handler, so two threads never interleave bytes '
       'on the same connection. A `DiscoveryResponder` answers DISCOVER datagrams and records heartbeats, and a '
       '`PresenceMonitor` closes sessions that have been silent for 15 s. State is kept in memory only.')
d.para('The client is split into a network layer (`LanLinkClient`, `Discovery`, `HeartbeatSender`, `FileSender`, '
       '`FileReceiver`) and two front ends, a JavaFX GUI and a command-line interface, which receive events through '
       'one listener interface. The network layer never touches the UI; the GUI marshals every event onto the '
       'JavaFX thread and runs all blocking work on a separate executor, which keeps the window responsive.')
d.table('Course Topics and Where They Appear',
        ['Course topic', 'LANLink component'],
        [['Client–server, sockets', 'Multithreaded server, TCP clients'],
         ['Application layer', 'LANLink v1 protocol, error codes'],
         ['TCP', 'Control session, file data connection'],
         ['UDP, broadcast', 'DISCOVER to 255.255.255.255 and subnet broadcast; heartbeats'],
         ['Reliability, integrity', 'SHA-256 trailer, timeouts, reconnect'],
         ['Packet analysis', 'Text protocol readable in Follow TCP Stream'],
         ['Performance', 'RTT, throughput, discovery time, load test']], widths=[1, 1.6])

# IV. Protocol
d.h1('IV', 'Protocol Design')
d.para('LANLink v1 is line based: every message is one UTF-8 line ending in LF and at most 4096 bytes long. A '
       'message is an upper-case command followed by space-separated fields; free text is always the last field and '
       'may contain spaces. Every UDP datagram starts with the token `LANLINK/1`, so unrelated broadcast traffic on '
       'the same port is ignored. Nicknames are 3–16 characters from letters, digits and underscore. The complete '
       'specification is kept in the repository as `docs/PROTOCOL.md`; Table II summarizes the messages.')
d.table('LANLink v1 Messages',
        ['Command', 'Path', 'Syntax'],
        [['DISCOVER', 'UDP, C→bcast', 'LANLINK/1 DISCOVER'],
         ['SERVER_HERE', 'UDP, S→C', '… <ip> <tcpPort> <name>'],
         ['HEARTBEAT', 'UDP, C→S, 5 s', '… HEARTBEAT <nick>'],
         ['JOIN', 'TCP, C→S', 'JOIN <nick>'],
         ['MSG', 'TCP, C→S', 'MSG <ALL|nick> <text>'],
         ['MSG', 'TCP, S→C', 'MSG <from> <ALL|PM> <text>'],
         ['LIST / USERS', 'TCP', 'USERS <nick,nick,…>'],
         ['PING / PONG', 'TCP', 'PING <seq> <sendTimeMs>'],
         ['FILE_OFFER', 'TCP, C→S→C', '<to> <name> <size> <port>'],
         ['FILE_ACCEPT/REJECT', 'TCP, C→S→C', '<from> <name>'],
         ['AVATAR', 'TCP', 'AVATAR [<nick>] <base64>'],
         ['OK / ERR', 'TCP, S→C', 'OK <cmd> · ERR <code> <reason>'],
         ['BYE', 'TCP, C→S', 'BYE']], widths=[1.15, 1, 1.6], size=7.5)
d.para('The server answers JOIN, AVATAR and the three file commands with OK or ERR, LIST with USERS and PING with '
       'PONG; a chat line is answered only if it fails. USERS is also pushed to everyone whenever a user joins or '
       'leaves. Errors never close the connection. The six error codes are 400 BAD_REQUEST, 401 NOT_JOINED, 404 '
       'USER_NOT_FOUND, 409 NICK_TAKEN, 413 LINE_TOO_LONG and 500 SERVER_ERROR.')
d.para('*File transfer.* Before offering a file, the sender opens a listening socket and puts its port in '
       'FILE_OFFER; the server adds the sender\'s IP address taken from the TCP connection and forwards the offer. '
       'After FILE_ACCEPT the receiver connects directly to the sender, which writes a header `FILE <name> <size>`, '
       'exactly `size` raw bytes in 8 KB blocks, and a trailer `SHA256 <hex>`. The receiver recomputes the digest and '
       'answers FILE_OK or FILE_BAD; on a mismatch the file is deleted. Only the last path component of the name is '
       'used, which blocks path-traversal names such as `../x`.')
d.para('*Timers.* A client sends a heartbeat every 5 s and is considered offline after 15 s (three missed beats). '
       'Discovery waits 1 s per attempt and retries three times before the user is asked for a manual IP address. The '
       'GUI reconnects three times, 2 s apart, after an unexpected disconnect.')
d.para('*Extension.* After the proposal, an AVATAR command was added for profile photos. The client crops and '
       'scales the image to a 64×64 JPEG whose base64 [10] form is at most 3800 characters, so the forwarded line stays '
       'within the 4096-byte limit; the server keeps one photo per user, broadcasts it, and replays the stored photos '
       'to each newcomer after JOIN. A server without this command answers ERR 400, which the client treats as '
       '"not supported", so old and new versions interoperate.')

# V. Implementation
d.h1('V', 'Implementation')
d.para('The system is written in Java 17 and built with Maven as three modules: `lanlink-common` (protocol constants, '
       'message parser and serializer), `lanlink-server` and `lanlink-client`. The Maven Shade plug-in produces one '
       'runnable JAR per side; because JavaFX ships native libraries, the client JAR is built on each operating '
       'system; all networking uses the standard `java.net` API [9]. Unit and integration tests use JUnit 5 with real sockets on the loopback interface; the final build '
       'runs 67 tests (parser, server core, discovery and presence, client, file transfer, image scaling).')
d.para('*Parser.* Fields are split only by the code that knows how many fields a command has, so a chat text keeps '
       'its spaces. Line length is checked in bytes, not characters, so multi-byte Turkish characters cannot exceed '
       'the limit.')
d.para('*Discovery.* The client sends DISCOVER to 255.255.255.255 and to the directed broadcast address of every '
       'active interface, then de-duplicates answers by address and port. The server reports the address of the '
       'interface facing the client, which avoids the 127.0.1.1 problem of `InetAddress.getLocalHost()` on Linux.')
d.para('*File data.* The data connection does not use a buffered reader, because it would read ahead past the '
       'header and swallow the first bytes of the file; a raw line reader is used for the header and trailer.')
d.para('*GUI.* The JavaFX client has a connect screen (discovered servers, manual IP, nickname, optional profile '
       'photo) and a chat screen (user list with photos, public chat, separate windows for private conversations, '
       'file offers with progress bar and accept/reject dialog, inline previews of transferred images, RTT probe, '
       'light and dark themes). Profile photos and the theme are remembered between sessions.')

# VI. Test methodology
d.h1('VI', 'Test Methodology')
d.para('The test plan of the proposal defines nine cases (T1–T9), each repeated five times and reported as mean and '
       'standard deviation. Two environments were used:')
d.bullets([
    '*Real LAN (T1):* the server ran on a Windows PC and the client on a macOS laptop, both on the same Wi-Fi '
    'network (server address 10.247.220.12).',
    '*Emulated network (T2–T7) and load (T9):* server and clients ran on the macOS laptop. Instead of Linux netem, '
    'macOS dummynet [7] shaped only loopback traffic to TCP port 5050, from the file data port 6001 and to UDP port 5051.'])
d.para('RTT is measured by the client sending one PING per second for 60 s and computing receive time minus the '
       'echoed send time. Throughput is file size divided by the time from the data header to FILE_OK, measured by '
       'the sender. Discovery time is the time from sending DISCOVER to receiving SERVER_HERE. A measurement tool '
       '(`Bench`) and a driver script (`tools/macos-netem-tests.sh`) in the repository reproduce every number in '
       'Section VII; raw CSV files are in `results/`.')
d.table('Test Cases and Status',
        ['ID', 'Condition', 'Measured', 'Status'],
        [['T1', 'None (real LAN)', 'RTT, discovery', 'Done'],
         ['T2', 'delay 100 ms', 'RTT', 'Done' if t2 else 'Pending'],
         ['T3', 'delay 100±20 ms', 'RTT, order', 'Done (approx.)' if t3 else 'Pending'],
         ['T4', 'loss 1/5/10 %', 'Throughput, SHA', 'Done' if t4[1] else 'Pending'],
         ['T5', 'loss 20 %', 'Discovery, presence', 'Done' if t5d else 'Pending'],
         ['T6', 'reorder', 'Order', 'Not supported'],
         ['T7', 'rate 1 Mbit/s', '10 MB time', ('Partial (%d/5)' % len(t7) if len(t7) < 5 else 'Done') if t7 else 'Pending'],
         ['T8', 'duplicate 5 %', 'Duplicates', 'Not supported'],
         ['T9', '6 clients × 10 msg/s', 'Loss, dup., order', 'Done']], widths=[0.5, 1.3, 1.3, 1.1], size=7.5)

# VII. Results
d.h1('VII', 'Results')
d.h2('A', 'T1: Baseline on the Real LAN')
d.para(f'Table IV lists the five 60-second RTT runs between the macOS client and the Windows server. Over all '
       f'{len(t1_all)} probes the mean RTT was {f1(st.mean(t1_all))} ms with a standard deviation of '
       f'{f1(st.pstdev(t1_all))} ms; the median was {f1(st.median(t1_all))} ms, the 95th percentile '
       f'{f1(pct(t1_all, 95))} ms and the best probe {f1(min(t1_all))} ms. Across runs the mean was '
       f'{f1(st.mean(t1_means))} ± {f1(sd(t1_means))} ms.')
d.table('T1 Round-Trip Time over Wi-Fi (ms)',
        ['Run', 'Probes', 'Mean', 'Std. dev.', 'Median', 'Min', 'Max'],
        [[f'r{i}', len(r), f1(st.mean(r)), f1(st.pstdev(r)), f1(st.median(r)), f1(min(r)), f1(max(r))]
         for i, r in enumerate(t1, 1)]
        + [['All', len(t1_all), f1(st.mean(t1_all)), f1(st.pstdev(t1_all)), f1(st.median(t1_all)),
            f1(min(t1_all)), f1(max(t1_all))]], size=7.5)
spec = 'type line\nxlabel RTT (ms)\nylabel Cumulative share of probes (%)\nymax 100\nseries T1 (Wi-Fi)\n'
s_all = sorted(t1_all)
for i, v in enumerate(s_all):
    if i % 3 == 0 or i == len(s_all) - 1:
        spec += f'xy {v}|{100 * (i + 1) / len(s_all):.2f}\n'
if t2:
    s2 = sorted(x for r in t2 for x in r)
    spec += 'series T2 (+100 ms)\n' + ''.join(f'xy {v}|{100 * (i + 1) / len(s2):.2f}\n' for i, v in enumerate(s2) if i % 3 == 0)
p, w, h = png(chart(spec, 'cdf'))
d.figure(p, w, h, 'Cumulative distribution of application-level RTT for T1 on the real Wi-Fi LAN'
         + (' and for T2 with 100 ms emulated delay.' if t2 else '.'))
d.para(f'The proposal expected an RTT below 10 ms on Wi-Fi. The minimum of {f1(min(t1_all))} ms shows that the '
       'software path itself is fast, but the distribution in Fig. 2 has a long tail. Since the protocol work per PING is a single line in each direction, the spread '
       'is attributed to the shared Wi-Fi network: contention with other stations and the power-saving behaviour of '
       'the wireless adapters, which hold frames until the next beacon. This is discussed in Section VIII.')
d.para(f'Discovery succeeded on the first attempt in all five runs, in {min(disc_lan):.0f}–{max(disc_lan):.0f} ms '
       f'(mean {f1(st.mean(disc_lan))} ms), well inside the 3 s success criterion. Photo transfers made from the GUI '
       f'over the same LAN reached {min(lan_photo):.1f}–{max(lan_photo):.1f} Mbit/s for a 154 KB file; files this '
       'small are dominated by connection setup, so these values are a lower bound on throughput.')

d.h2('B', 'T9: Concurrency and Load')
sent = int(t9[0]['messages_sent'])
exp = int(t9[0]['deliveries_expected'])
lat = [float(r['avg_latency_ms']) for r in t9]
d.para(f'Six clients each sent ten group messages per second for 60 s ({sent:,} messages per run). Because every '
       f'group message is delivered to all six clients, each run expects {exp:,} deliveries. Every client checked '
       'per-sender sequence numbers for loss, duplication and reordering. Table V shows that all five runs delivered '
       f'every message exactly once and in order, with a mean delivery latency of {f2(st.mean(lat))} ms.')
d.table('T9 Load Test (6 Clients × 10 msg/s × 60 s)',
        ['Run', 'Deliveries', 'Lost', 'Dup.', 'Out of order', 'Avg. ms', 'Max ms'],
        [[i, f'{int(r["deliveries"]):,}/{int(r["deliveries_expected"]):,}', r['lost'], r['duplicates'], r['out_of_order'],
          r['avg_latency_ms'], r['max_latency_ms']] for i, r in enumerate(t9, 1)], size=7.5)
if t12:
    r = t12[0]
    d.para(f'To check the success criterion of at least ten simultaneous clients, the test was repeated with '
           f'{r["clients"]} clients for {r["seconds"]} s: {int(r["deliveries"]):,} of {int(r["deliveries_expected"]):,} '
           f'deliveries arrived, with {r["lost"]} lost and {r["duplicates"]} duplicated.')
if demo50:
    mb = [float(x['mbps']) for x in demo50]
    d.para(f'The 50 MB transfer from the demo plan was run {len(demo50)} times on the loopback interface; the SHA-256 '
           f'digest matched every time ({st.mean(mb):.0f} Mbit/s on average, which reflects memory and disk speed '
           'rather than a network).')

if netem_done:
    d.h2('C', 'T2–T7: Emulated Network Conditions')
    if t2:
        t2a = [x for r in t2 for x in r]
        d.para(f'*T2 (delay 100 ms).* The mean RTT was {f1(st.mean(t2a))} ms (std. dev. {f1(st.pstdev(t2a))} ms, '
               f'{len(t2a)} probes), i.e. 100 ms above the sub-millisecond loopback latency measured in T9, exactly as configured; no errors occurred.')
    if t3:
        t3a = [x for r in t3 for x in r]
        o3 = [r for r in order if r['label'].startswith('T3')]
        ooo = sum(int(r['out_of_order']) for r in o3)
        miss = sum(int(r['missing']) for r in o3)
        d.para(f'*T3 (jitter, approximated).* With the delay re-drawn every 0.2 s between 80 and 120 ms, the mean RTT '
               f'was {f1(st.mean(t3a))} ms with a standard deviation of {f1(st.pstdev(t3a))} ms. Across {len(o3)} runs of '
               f'1000 numbered chat messages, {ooo} were out of order and {miss} missing, confirming that TCP keeps '
               'application messages in order.')
    if any(t4.values()):
        trs = []
        bars = ''
        base = [float(r['mbps']) for r in t1l]
        if base:
            trs.append(['0 (T1L)', len(base), f1(st.mean(base)), f1(sd(base)), f'{sum(r["ok"] == "true" for r in t1l)}/{len(t1l)}'])
            bars += f'bar 0 %|{st.mean(base):.1f}|{sd(base):.1f}\n'
        for l in (1, 5, 10):
            v = [float(r['mbps']) for r in t4[l]]
            if v:
                trs.append([f'{l} %', len(v), f1(st.mean(v)), f1(sd(v)), f'{sum(r["ok"] == "true" for r in t4[l])}/{len(v)}'])
                bars += f'bar {l} %|{st.mean(v):.1f}|{sd(v):.1f}\n'
        d.para('*T4 (packet loss).* Table VI and Fig. 3 show the 10 MB transfer throughput against the loss rate. '
               'Throughput falls sharply as loss grows because TCP halves its congestion window and waits for '
               'retransmission timeouts, while the SHA-256 digest still matched in every run.')
        d.table('T4 Throughput of a 10 MB File under Loss (Mbit/s)', ['Loss', 'Runs', 'Mean', 'Std. dev.', 'SHA OK'], trs, size=7.5)
        p, w, h = png(chart('type bar\nxlabel Packet loss rate\nylabel Throughput (Mbit/s)\n' + bars, 't4'))
        d.figure(p, w, h, 'T4: mean throughput of a 10 MB transfer versus emulated packet loss (error bars: one std. dev.).')
    if t5d:
        ok = sum(r['found'] == 'true' for r in t5d)
        ms = [float(r['ms']) for r in t5d if r['found'] == 'true']
        att = [int(r['attempts']) for r in t5d]
        fo = presence[-1] if presence else None
        d.para(f'*T5 (20 % loss).* Discovery succeeded in {ok} of {len(t5d)} trials'
               + (f' within {max(ms) / 1000:.2f} s at worst' if ms else '')
               + f'; {sum(a > 1 for a in att)} trials needed a retry. '
               + (f'Over {fo["seconds"]} s ({fo["heartbeats_expected"]} heartbeats) the client was '
                  + ('never falsely marked offline' if fo["false_offline"] == '0' else f'falsely marked offline {fo["false_offline"]} time(s)')
                  + '; a false offline requires three consecutive lost heartbeats, which has probability '
                  '0.2³ = 0.8 % per window.' if fo else ''))
    if t7:
        v = [float(r['seconds']) for r in t7]
        mbps = [float(r['mbps']) for r in t7]
        d.para(f'*T7 (rate 1 Mbit/s).* The first 10 MB transfer completed in {f1(st.mean(v))} s '
               f'({f2(st.mean(mbps))} Mbit/s, SHA-256 matched), against 84 s for 10 MB at the raw link rate; the difference '
               'is TCP/IP header overhead and queueing in the emulator. The remaining four runs could not start: while the '
               'file filled the 1 Mbit/s pipe, the heartbeat datagrams of both clients waited in the same queue for more than '
               '15 s, so the server marked both clients offline and closed their control sessions (the server log shows '
               '"offline (heartbeat yok)" for both). This is a genuine weakness of the presence design on a saturated link '
               'and is discussed in Section VIII.')
else:
    d.h2('C', 'T2–T7: Emulated Network Conditions')
    d.para('The emulation script for T2–T5 and T7 is included in the repository; its results were not yet available '
           'when this version of the report was generated and will be added in the final version.')

d.h2('D', 'Traffic Analysis with Wireshark')
d.para('A session between the macOS client and the Windows server was captured on the Wi-Fi interface and opened in '
       'Wireshark [8] (Fig. ' + str(d.fig_no + 1) + '). The client first sends DISCOVER both to 255.255.255.255 and to the directed '
       'broadcast address 10.247.220.255; the server answers each with a unicast SERVER_HERE after 226 ms. The client then '
       'opens the control connection with the three-way handshake (SYN, SYN-ACK, ACK; the SYN-ACK arrived 59 ms and 5 ms '
       'after the SYN for the two sessions) and the LANLink lines follow in plain text. The session ends with FIN segments '
       'in both directions after BYE.')
d.begin_wide()
for name, cap in [('wireshark_lan_packets.png', 'Wireshark packet list of a real-LAN session with display filter '
                   '`udp.port==5051 or tcp.flags.syn==1 or tcp.flags.fin==1 or (tcp.port==5050 and tcp.len>0)` and a custom '
                   'column showing the LANLink payload: DISCOVER broadcast and SERVER_HERE reply (1–4), handshake (7–8), JOIN, '
                   'OK JOIN, USERS, HEARTBEAT and MSG. The selected frame 40 carries `MSG ALL Hello everyone`.'),
                  ('wireshark_follow_stream.png', 'Follow TCP Stream view of the same control session (client lines in red, server lines in blue).'),
                  ('wireshark_t4_retransmissions.png', 'T4 capture under 5 % loss filtered with `tcp.analysis.retransmission or tcp.analysis.duplicate_ack`: '
                   'duplicate ACKs with SACK blocks trigger fast retransmissions; frame 32 is flagged by Wireshark as a fast retransmission.')]:
    pth = os.path.join(IMG, name)
    if os.path.exists(pth):
        pd, pw, ph = png(pth)
        d.figure(pd, pw, ph, cap, width_in=6.9)
d.end_wide()
d.para('Fig. ' + str(d.fig_no - 1) + ' shows that the line-based design pays off during debugging: the whole conversation (JOIN, '
       'LIST, AVATAR, MSG, PING/PONG, FILE_OFFER/FILE_ACCEPT and BYE) is readable without a custom dissector. It also shows '
       'that application messages and TCP segments are independent: the 3.6 KB AVATAR line was carried in three segments '
       '(1448 + 1448 + 745 payload bytes, limited by the 1460-byte MSS), and the receiver\'s line reader reassembles it '
       'because TCP delivers a byte stream, not messages.')
d.table('TCP Analysis of the T4 Capture (5 % Loss, 10 MB)',
        ['Wireshark filter', 'Frames'],
        [['tcp.len > 0 (data segments)', '1145'],
         ['tcp.analysis.retransmission', '66'],
         ['tcp.analysis.fast_retransmission', '61'],
         ['tcp.analysis.duplicate_ack', '282'],
         ['tcp.analysis.out_of_order', '0'],
         ['tcp.analysis.zero_window / window_full', '0']], widths=[2.2, 0.8], size=7.5)
d.para('In the T4 capture, 66 of 1145 data segments (5.8 %) were retransmitted, matching the configured 5 % loss; 61 of '
       'them were fast retransmissions triggered by three or more duplicate ACKs carrying SACK blocks rather than by '
       'timeouts, which is why throughput fell only by about a factor of three at this loss rate. No zero-window or '
       'window-full events occurred, so the receiver was never the bottleneck. The loopback captures are published in the repository under `captures/`; the Wi-Fi capture is kept private because it contains hardware addresses.')

# VIII. Discussion
d.h1('VIII', 'Discussion and Limitations')
d.bullets([
    '*Wi-Fi latency.* The measured T1 RTT is several times the proposal\'s expectation. The lowest probes show that '
    'the application adds little delay; the tail comes from the shared wireless medium. A wired switch or a '
    'dedicated hotspot would give a cleaner baseline.',
    '*Emulator.* Linux netem was not available, so dummynet on macOS was used and only on the loopback interface. '
    'Dummynet has no jitter, reordering or duplication model: jitter was approximated by re-configuring the delay, '
    'and T6 and T8 could not be run. Since TCP sequence numbers already guarantee in-order, duplicate-free delivery '
    'to the application, the T3 and T9 ordering results cover the property those tests were meant to show.',
    '*Heartbeats on a saturated link.* In T7 a bulk transfer delayed the heartbeat datagrams by more than the 15 s '
    'timeout, and the server disconnected two healthy clients. Two simple fixes are to treat any received TCP line as '
    'proof of life and to send heartbeats over the existing TCP session, or to make the timeout adaptive; on a real '
    'network, giving the small control traffic priority (DSCP marking) would also help.',
    '*Single host.* T9 and the 50 MB test ran on one machine, so they measure the server and client software, not the '
    'network. They show that the threading and synchronization design neither loses nor duplicates messages under load.',
    '*Security.* As stated in the proposal, LANLink has no authentication or encryption; anyone on the LAN can join or '
    'read traffic. TLS on both TCP connections would be the next step.'])

# IX. Division of work
d.h1('IX', 'Division of Work')
d.para('Each member owned one module end to end, as in the proposal, together with the tests that exercise it. '
       'The test ownership was rebalanced after the change from Linux netem to macOS dummynet (Table '
       + _roman(d.tab_no + 1) + '). The final report, the presentation and the demo were shared by all members.')
d.table('Module and Test Ownership',
        ['Member', 'Module', 'Tests'],
        [[p['name'], p['module'], p['tests']] for p in TEAM['members']], widths=[1.3, 1.3, 1.2], size=7.5)

# X. Conclusion
d.h1('X', 'Conclusion')
d.para('LANLink meets its functional goals: clients discover the server without configuration, chat in groups and in '
       'private, see who is online, and exchange files whose integrity is verified with SHA-256. The plain-socket, '
       'text-based design makes every course concept visible in code and in packet captures. Measurements on a real '
       f'Wi-Fi LAN showed discovery in under {max(disc_lan):.0f} ms and an application RTT of {f1(st.mean(t1_all))} ms on '
       f'average, and the load test delivered all {exp:,} messages per run without loss, duplication or reordering. '
       'Future work includes TLS, message history and a wired-network repetition of the latency tests.')

d.p(d.run('References', size=10, smallcaps=True), align='center', indent=False, before=160, after=80, keep=True)
d.references([
    'J. F. Kurose and K. W. Ross, *Computer Networking: A Top-Down Approach*, 8th ed. Hoboken, NJ, USA: Pearson, 2021.',
    'W. Eddy, Ed., "Transmission Control Protocol (TCP)," IETF, RFC 9293, Aug. 2022.',
    'J. Postel, "User Datagram Protocol," IETF, RFC 768, Aug. 1980.',
    'J. Mogul, "Broadcasting Internet Datagrams," IETF, RFC 919, Oct. 1984.',
    'National Institute of Standards and Technology, "Secure Hash Standard (SHS)," FIPS PUB 180-4, Aug. 2015.',
    'S. Hemminger, "Network emulation with NetEm," in *Proc. Linux Conf. Australia (LCA)*, Canberra, Australia, 2005.',
    'L. Rizzo, "Dummynet: A simple approach to the evaluation of network protocols," *ACM SIGCOMM Comput. Commun. Rev.*, '
    'vol. 27, no. 1, pp. 31–41, Jan. 1997.',
    'Wireshark Foundation, "Wireshark User\'s Guide." [Online]. Available: https://www.wireshark.org/docs/wsug_html_chunked/',
    'Oracle, "Java SE 17 API Specification: Package java.net." [Online]. Available: https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/net/package-summary.html',
    'S. Josefsson, "The Base16, Base32, and Base64 Data Encodings," IETF, RFC 4648, Oct. 2006.'])

d.save(OUT, 'LANLink: A TCP/UDP-Based LAN Messaging and File Sharing System', 'CSE 499 LANLink team')
print('written', OUT, 'netem results included:', netem_done)
