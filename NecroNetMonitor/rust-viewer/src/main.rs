use std::collections::{HashMap, HashSet, VecDeque};
use std::env;
use std::io::{self, BufRead, BufReader, Write};
use std::net::{TcpListener, UdpSocket};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::{Duration, Instant};

const SPARK_CHARS: [char; 8] = ['▁', '▂', '▃', '▄', '▅', '▆', '▇', '█'];
const HISTORY_LEN: usize = 48;
const FEED_LEN: usize = 8;

const SPAM_PACKETS: &[&str] = &[
    "keep_alive",
    "ping",
    "pong",
    "level_chunk_with_light",
    "forget_level_chunk",
    "chunk_batch_start",
    "chunk_batch_finished",
    "chunk_batch_received",
    "light_update",
    "move_entity_pos",
    "move_entity_pos_rot",
    "move_entity_rot",
    "rotate_head",
    "set_entity_motion",
    "set_entity_data",
    "entity_position_sync",
    "teleport_entity",
    "move_player_pos",
    "move_player_pos_rot",
    "move_player_rot",
    "move_player_status_only",
    "client_tick_end",
    "set_time",
    "bundle",
    "bundle_delimiter",
];

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
enum Proto {
    Udp,
    Tcp,
}

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
enum DirFilter {
    All,
    S2C,
    C2S,
}

#[derive(Clone, Debug)]
struct CliConfig {
    proto: Proto,
    port: u16,
    dir: DirFilter,
    no_spam: bool,
    min_rate: f64,
    top_n: usize,
    plain: bool,
}

impl Default for CliConfig {
    fn default() -> Self {
        Self {
            proto: Proto::Udp,
            port: 25599,
            dir: DirFilter::All,
            no_spam: false,
            min_rate: 0.0,
            top_n: 14,
            plain: false,
        }
    }
}

#[derive(Clone, Debug, PartialEq)]
enum Event {
    Packet {
        ts: u64,
        dir: String,
        name: String,
        bytes: u64,
    },
    Metrics {
        ts: u64,
        tps: f64,
        mspt: f64,
        jitter: f64,
        ping: i64,
        in_bps: f64,
        out_bps: f64,
        s2c_pps: f64,
        c2s_pps: f64,
        bungee_state: Option<String>,
        proto_phase: Option<String>,
        server_brand: Option<String>,
        switches: Option<u64>,
        last_switch_ms: Option<u64>,
    },
    Bungee {
        ts: u64,
        state: String,
        proto: String,
        brand: String,
        channel: String,
        switches: u64,
        switch_ms: u64,
    },
}

#[derive(Default, Clone, Debug)]
struct PacketAgg {
    dir: String,
    name: String,
    total_count: u64,
    total_bytes: u64,
    win_count: u64,
    win_bytes: u64,
    rate_pps: f64,
    bytes_per_sec: f64,
    last_bytes: u64,
}

#[derive(Clone, Debug)]
struct FeedItem {
    dir: String,
    name: String,
    bytes: u64,
}

struct TelemetryState {
    packets: HashMap<(String, String), PacketAgg>,
    recent_feed: VecDeque<FeedItem>,
    spam_set: HashSet<&'static str>,

    tps: f64,
    mspt: f64,
    jitter: f64,
    ping: i64,
    in_bps: f64,
    out_bps: f64,
    s2c_pps: f64,
    c2s_pps: f64,

    bungee_state: String,
    proto_phase: String,
    server_brand: String,
    last_channel: String,
    switches: u64,
    last_switch_ms: u64,

    total_events: u64,
    last_rx: Option<Instant>,
    last_rollup: Instant,

    in_hist: VecDeque<f64>,
    out_hist: VecDeque<f64>,
    pps_hist: VecDeque<f64>,
    tps_hist: VecDeque<f64>,
}

impl TelemetryState {
    fn new() -> Self {
        Self {
            packets: HashMap::new(),
            recent_feed: VecDeque::with_capacity(FEED_LEN + 2),
            spam_set: SPAM_PACKETS.iter().copied().collect(),
            tps: 20.0,
            mspt: 50.0,
            jitter: 0.0,
            ping: 0,
            in_bps: 0.0,
            out_bps: 0.0,
            s2c_pps: 0.0,
            c2s_pps: 0.0,
            bungee_state: "OFFLINE".to_string(),
            proto_phase: "OFFLINE".to_string(),
            server_brand: "-".to_string(),
            last_channel: "-".to_string(),
            switches: 0,
            last_switch_ms: 0,
            total_events: 0,
            last_rx: None,
            last_rollup: Instant::now(),
            in_hist: VecDeque::with_capacity(HISTORY_LEN + 1),
            out_hist: VecDeque::with_capacity(HISTORY_LEN + 1),
            pps_hist: VecDeque::with_capacity(HISTORY_LEN + 1),
            tps_hist: VecDeque::with_capacity(HISTORY_LEN + 1),
        }
    }

    fn ingest(&mut self, ev: Event, cfg: &CliConfig) {
        self.total_events += 1;
        self.last_rx = Some(Instant::now());

        match ev {
            Event::Packet { dir, name, bytes, .. } => {
                let entry = self
                    .packets
                    .entry((dir.clone(), name.clone()))
                    .or_insert_with(|| PacketAgg {
                        dir: dir.clone(),
                        name: name.clone(),
                        ..Default::default()
                    });
                entry.total_count += 1;
                entry.total_bytes += bytes;
                entry.win_count += 1;
                entry.win_bytes += bytes;
                entry.last_bytes = bytes;

                if self.matches_filter(&dir, &name, cfg) {
                    if self.recent_feed.len() >= FEED_LEN {
                        self.recent_feed.pop_front();
                    }
                    self.recent_feed.push_back(FeedItem { dir, name, bytes });
                }
            }
            Event::Metrics {
                tps,
                mspt,
                jitter,
                ping,
                in_bps,
                out_bps,
                s2c_pps,
                c2s_pps,
                bungee_state,
                proto_phase,
                server_brand,
                switches,
                last_switch_ms,
                ..
            } => {
                self.tps = tps;
                self.mspt = mspt;
                self.jitter = jitter;
                self.ping = ping;
                self.in_bps = in_bps;
                self.out_bps = out_bps;
                self.s2c_pps = s2c_pps;
                self.c2s_pps = c2s_pps;
                if let Some(s) = bungee_state {
                    self.bungee_state = s;
                }
                if let Some(p) = proto_phase {
                    self.proto_phase = p;
                }
                if let Some(b) = server_brand {
                    self.server_brand = b;
                }
                if let Some(sw) = switches {
                    self.switches = sw;
                }
                if let Some(ms) = last_switch_ms {
                    self.last_switch_ms = ms;
                }
            }
            Event::Bungee {
                state,
                proto,
                brand,
                channel,
                switches,
                switch_ms,
                ..
            } => {
                self.bungee_state = state;
                self.proto_phase = proto;
                self.server_brand = brand;
                self.last_channel = channel;
                self.switches = switches;
                self.last_switch_ms = switch_ms;
            }
        }
    }

    fn rollup(&mut self) {
        let now = Instant::now();
        let dt = now.duration_since(self.last_rollup).as_secs_f64();
        if dt < 0.25 {
            return;
        }
        self.last_rollup = now;

        for agg in self.packets.values_mut() {
            let inst_pps = agg.win_count as f64 / dt;
            let inst_bps = agg.win_bytes as f64 / dt;
            agg.rate_pps = if agg.win_count == 0 && agg.rate_pps < 0.2 {
                0.0
            } else {
                agg.rate_pps * 0.35 + inst_pps * 0.65
            };
            agg.bytes_per_sec = if agg.win_bytes == 0 && agg.bytes_per_sec < 1.0 {
                0.0
            } else {
                agg.bytes_per_sec * 0.35 + inst_bps * 0.65
            };
            agg.win_count = 0;
            agg.win_bytes = 0;
        }

        push_hist(&mut self.in_hist, self.in_bps / 1024.0);
        push_hist(&mut self.out_hist, self.out_bps / 1024.0);
        push_hist(&mut self.pps_hist, self.s2c_pps + self.c2s_pps);
        push_hist(&mut self.tps_hist, self.tps);
    }

    fn matches_filter(&self, dir: &str, name: &str, cfg: &CliConfig) -> bool {
        match cfg.dir {
            DirFilter::All => {}
            DirFilter::S2C if dir != "S2C" => return false,
            DirFilter::C2S if dir != "C2S" => return false,
            _ => {}
        }
        if cfg.no_spam && self.spam_set.contains(name) {
            return false;
        }
        true
    }

    fn top_packets(&self, cfg: &CliConfig) -> Vec<PacketAgg> {
        let mut rows: Vec<PacketAgg> = self
            .packets
            .values()
            .filter(|a| self.matches_filter(&a.dir, &a.name, cfg) && a.rate_pps >= cfg.min_rate)
            .cloned()
            .collect();

        rows.sort_by(|a, b| {
            b.rate_pps
                .partial_cmp(&a.rate_pps)
                .unwrap_or(std::cmp::Ordering::Equal)
                .then_with(|| b.total_count.cmp(&a.total_count))
        });
        rows.truncate(cfg.top_n);
        rows
    }
}

fn push_hist(buf: &mut VecDeque<f64>, v: f64) {
    if buf.len() >= HISTORY_LEN {
        buf.pop_front();
    }
    buf.push_back(v);
}

fn render_sparkline(data: &VecDeque<f64>, fixed_max: Option<f64>) -> String {
    if data.is_empty() {
        return "·".repeat(HISTORY_LEN);
    }
    let max_val = fixed_max.unwrap_or_else(|| {
        data.iter()
            .copied()
            .fold(0.0_f64, f64::max)
            .max(0.1)
    });

    let mut out = String::with_capacity(HISTORY_LEN * 3);
    let pad = HISTORY_LEN.saturating_sub(data.len());
    for _ in 0..pad {
        out.push('·');
    }
    for &v in data {
        let norm = (v / max_val).clamp(0.0, 1.0);
        let idx = ((norm * (SPARK_CHARS.len() - 1) as f64).round() as usize)
            .min(SPARK_CHARS.len() - 1);
        out.push(SPARK_CHARS[idx]);
    }
    out
}

/// Lightweight zero-dependency NDJSON parser for NecroNetMonitor telemetry lines.
fn parse_ndjson_line(line: &str) -> Option<Event> {
    let trimmed = line.trim();
    if !trimmed.starts_with('{') || !trimmed.ends_with('}') {
        return None;
    }

    let ty = extract_json_str(trimmed, "type")?;
    let ts = extract_json_u64(trimmed, "ts").unwrap_or(0);

    match ty.as_str() {
        "pkt" => {
            let dir = extract_json_str(trimmed, "dir")?;
            let name = extract_json_str(trimmed, "name")?;
            let bytes = extract_json_u64(trimmed, "bytes").unwrap_or(0);
            Some(Event::Packet { ts, dir, name, bytes })
        }
        "metrics" => Some(Event::Metrics {
            ts,
            tps: extract_json_f64(trimmed, "tps").unwrap_or(20.0),
            mspt: extract_json_f64(trimmed, "mspt").unwrap_or(50.0),
            jitter: extract_json_f64(trimmed, "jitter").unwrap_or(0.0),
            ping: extract_json_i64(trimmed, "ping").unwrap_or(0),
            in_bps: extract_json_f64(trimmed, "in_bps").unwrap_or(0.0),
            out_bps: extract_json_f64(trimmed, "out_bps").unwrap_or(0.0),
            s2c_pps: extract_json_f64(trimmed, "s2c_pps").unwrap_or(0.0),
            c2s_pps: extract_json_f64(trimmed, "c2s_pps").unwrap_or(0.0),
            bungee_state: extract_json_str(trimmed, "bungee_state"),
            proto_phase: extract_json_str(trimmed, "proto_phase"),
            server_brand: extract_json_str(trimmed, "server_brand"),
            switches: extract_json_u64(trimmed, "switches"),
            last_switch_ms: extract_json_u64(trimmed, "last_switch_ms"),
        }),
        "bungee" => Some(Event::Bungee {
            ts,
            state: extract_json_str(trimmed, "state").unwrap_or_else(|| "UNKNOWN".to_string()),
            proto: extract_json_str(trimmed, "proto").unwrap_or_else(|| "UNKNOWN".to_string()),
            brand: extract_json_str(trimmed, "brand").unwrap_or_else(|| "-".to_string()),
            channel: extract_json_str(trimmed, "channel").unwrap_or_else(|| "-".to_string()),
            switches: extract_json_u64(trimmed, "switches").unwrap_or(0),
            switch_ms: extract_json_u64(trimmed, "switch_ms").unwrap_or(0),
        }),
        _ => None,
    }
}

fn find_json_value_start<'a>(json: &'a str, key: &str) -> Option<&'a str> {
    let needle = format!("\"{}\":", key);
    let idx = json.find(&needle)?;
    Some(json[idx + needle.len()..].trim_start())
}

fn extract_json_str(json: &str, key: &str) -> Option<String> {
    let rest = find_json_value_start(json, key)?;
    if !rest.starts_with('"') {
        return None;
    }
    let mut out = String::new();
    let mut chars = rest[1..].chars();
    while let Some(c) = chars.next() {
        match c {
            '\\' => {
                if let Some(esc) = chars.next() {
                    out.push(esc);
                }
            }
            '"' => return Some(out),
            _ => out.push(c),
        }
    }
    None
}

fn extract_json_num_token<'a>(json: &'a str, key: &str) -> Option<&'a str> {
    let rest = find_json_value_start(json, key)?;
    let end = rest
        .find(|c: char| c == ',' || c == '}' || c.is_whitespace())
        .unwrap_or(rest.len());
    let tok = &rest[..end];
    if tok.is_empty() { None } else { Some(tok) }
}

fn extract_json_u64(json: &str, key: &str) -> Option<u64> {
    extract_json_num_token(json, key)?.parse::<u64>().ok()
}

fn extract_json_i64(json: &str, key: &str) -> Option<i64> {
    extract_json_num_token(json, key)?.parse::<i64>().ok()
}

fn extract_json_f64(json: &str, key: &str) -> Option<f64> {
    extract_json_num_token(json, key)?.parse::<f64>().ok()
}

fn format_bytes(b: u64) -> String {
    if b < 1024 {
        format!("{}B", b)
    } else if b < 1024 * 1024 {
        format!("{:.1}KB", b as f64 / 1024.0)
    } else {
        format!("{:.2}MB", b as f64 / (1024.0 * 1024.0))
    }
}

fn parse_args() -> Result<CliConfig, String> {
    let mut cfg = CliConfig::default();
    let mut args = env::args().skip(1);
    while let Some(arg) = args.next() {
        match arg.as_str() {
            "-h" | "--help" => {
                print_help();
                std::process::exit(0);
            }
            "--proto" => {
                let v = args.next().ok_or("missing value for --proto")?;
                cfg.proto = match v.to_lowercase().as_str() {
                    "udp" => Proto::Udp,
                    "tcp" => Proto::Tcp,
                    _ => return Err(format!("invalid --proto '{}', expected udp or tcp", v)),
                };
            }
            "--port" => {
                let v = args.next().ok_or("missing value for --port")?;
                cfg.port = v.parse::<u16>().map_err(|_| format!("invalid --port '{}'", v))?;
            }
            "--dir" => {
                let v = args.next().ok_or("missing value for --dir")?;
                cfg.dir = match v.to_lowercase().as_str() {
                    "all" => DirFilter::All,
                    "s2c" => DirFilter::S2C,
                    "c2s" => DirFilter::C2S,
                    _ => return Err(format!("invalid --dir '{}', expected all|s2c|c2s", v)),
                };
            }
            "--no-spam" => cfg.no_spam = true,
            "--min-rate" => {
                let v = args.next().ok_or("missing value for --min-rate")?;
                cfg.min_rate = v.parse::<f64>().map_err(|_| format!("invalid --min-rate '{}'", v))?;
            }
            "--top" => {
                let v = args.next().ok_or("missing value for --top")?;
                cfg.top_n = v.parse::<usize>().map_err(|_| format!("invalid --top '{}'", v))?;
            }
            "--plain" => cfg.plain = true,
            other => return Err(format!("unknown argument '{}'", other)),
        }
    }
    Ok(cfg)
}

fn print_help() {
    println!(
        "NecroNetMonitor Rust Telemetry Viewer (necronet-tui)
Read-only localhost UDP/TCP inspector for Fabric 26.2 NecroNetMonitor.

USAGE:
  necronet-tui [OPTIONS]

OPTIONS:
  --proto <udp|tcp>     Localhost transport protocol (default: udp)
  --port <port>         Localhost bind port (default: 25599)
  --dir <all|s2c|c2s>   Packet direction filter (default: all)
  --no-spam             Hide high-frequency spam packets (keepalive, chunks, entity move)
  --min-rate <pps>      Minimum packet rate threshold in packets/sec (default: 0)
  --top <n>             Number of top packet rows to display (default: 14)
  --plain               Line-oriented plain CLI output instead of full-screen ANSI TUI
  -h, --help            Print help"
    );
}

fn spawn_listener(cfg: CliConfig, state: Arc<Mutex<TelemetryState>>, running: Arc<AtomicBool>) -> io::Result<()> {
    let addr = format!("127.0.0.1:{}", cfg.port);
    match cfg.proto {
        Proto::Udp => {
            let sock = UdpSocket::bind(&addr)?;
            sock.set_read_timeout(Some(Duration::from_millis(250)))?;
            thread::spawn(move || {
                let mut buf = [0u8; 8192];
                while running.load(Ordering::Relaxed) {
                    if let Ok((n, _)) = sock.recv_from(&mut buf) {
                        if let Ok(text) = std::str::from_utf8(&buf[..n]) {
                            for line in text.lines() {
                                if let Some(ev) = parse_ndjson_line(line) {
                                    if cfg.plain {
                                        print_plain_event(&ev, &cfg);
                                    }
                                    if let Ok(mut st) = state.lock() {
                                        st.ingest(ev, &cfg);
                                    }
                                }
                            }
                        }
                    }
                }
            });
        }
        Proto::Tcp => {
            let listener = TcpListener::bind(&addr)?;
            listener.set_nonblocking(true)?;
            thread::spawn(move || {
                while running.load(Ordering::Relaxed) {
                    match listener.accept() {
                        Ok((stream, _)) => {
                            let _ = stream.set_nonblocking(false);
                            let _ = stream.set_read_timeout(Some(Duration::from_millis(500)));
                            let state_c = Arc::clone(&state);
                            let running_c = Arc::clone(&running);
                            let cfg_c = cfg.clone();
                            thread::spawn(move || {
                                let mut reader = BufReader::new(stream);
                                let mut line = String::new();
                                while running_c.load(Ordering::Relaxed) {
                                    line.clear();
                                    match reader.read_line(&mut line) {
                                        Ok(0) => break,
                                        Ok(_) => {
                                            if let Some(ev) = parse_ndjson_line(&line) {
                                                if cfg_c.plain {
                                                    print_plain_event(&ev, &cfg_c);
                                                }
                                                if let Ok(mut st) = state_c.lock() {
                                                    st.ingest(ev, &cfg_c);
                                                }
                                            }
                                        }
                                        Err(e) if e.kind() == io::ErrorKind::WouldBlock || e.kind() == io::ErrorKind::TimedOut => continue,
                                        Err(_) => break,
                                    }
                                }
                            });
                        }
                        Err(e) if e.kind() == io::ErrorKind::WouldBlock => {
                            thread::sleep(Duration::from_millis(100));
                        }
                        Err(_) => break,
                    }
                }
            });
        }
    }
    Ok(())
}

fn print_plain_event(ev: &Event, cfg: &CliConfig) {
    match ev {
        Event::Packet { dir, name, bytes, .. } => {
            if cfg.dir == DirFilter::S2C && dir != "S2C" {
                return;
            }
            if cfg.dir == DirFilter::C2S && dir != "C2S" {
                return;
            }
            if cfg.no_spam && SPAM_PACKETS.contains(&name.as_str()) {
                return;
            }
            println!("[{}] {:<32} {}", dir, name, format_bytes(*bytes));
        }
        Event::Metrics {
            tps,
            mspt,
            jitter,
            ping,
            in_bps,
            out_bps,
            s2c_pps,
            c2s_pps,
            bungee_state,
            ..
        } => {
            println!(
                "METRICS | TPS={:.1} MSPT={:.1}±{:.1}ms PING={}ms | IN={:.1}KB/s({:.0}/s) OUT={:.1}KB/s({:.0}/s) | BUNGEE={}",
                tps, mspt, jitter, ping, in_bps / 1024.0, s2c_pps, out_bps / 1024.0, c2s_pps,
                bungee_state.as_deref().unwrap_or("-")
            );
        }
        Event::Bungee {
            state,
            proto,
            brand,
            switches,
            switch_ms,
            ..
        } => {
            println!(
                "BUNGEE  | STATE={} PROTO={} BRAND={} SWITCHES={} LAST={}ms",
                state, proto, brand, switches, switch_ms
            );
        }
    }
}

fn render_tui_frame(st: &TelemetryState, cfg: &CliConfig) -> String {
    let mut out = String::with_capacity(4096);
    // Home cursor + clear screen
    out.push_str("\x1b[H\x1b[2J");

    let proto_str = match cfg.proto {
        Proto::Udp => "UDP",
        Proto::Tcp => "TCP",
    };
    let status = match st.last_rx {
        Some(t) if t.elapsed() < Duration::from_secs(3) => "\x1b[92m● LIVE\x1b[0m",
        Some(_) => "\x1b[93m● IDLE\x1b[0m",
        None => "\x1b[90m○ WAITING (enable RustStream in NecroClient ClickGUI or /netmon stream)\x1b[0m",
    };

    out.push_str(&format!(
        "\x1b[1;92m╔══════════════════════════════════════════════════════════════════════════════╗\x1b[0m\n"
    ));
    out.push_str(&format!(
        "\x1b[1;92m║\x1b[0m \x1b[1;92mNECRONETMONITOR\x1b[0m  127.0.0.1:{} [{}]  {}  (events: {}) \n",
        cfg.port, proto_str, status, st.total_events
    ));
    out.push_str(&format!(
        "\x1b[1;92m╠══════════════════════════════════════════════════════════════════════════════╣\x1b[0m\n"
    ));

    let tps_col = if st.tps >= 18.5 {
        "\x1b[92m"
    } else if st.tps >= 15.0 {
        "\x1b[93m"
    } else {
        "\x1b[91m"
    };
    let ping_col = if st.ping <= 80 {
        "\x1b[92m"
    } else if st.ping <= 160 {
        "\x1b[93m"
    } else {
        "\x1b[91m"
    };

    out.push_str(&format!(
        "  TPS: {}{:5.2}\x1b[0m  |  MSPT: \x1b[97m{:5.1} ± {:4.1} ms\x1b[0m  |  PING: {}{} ms\x1b[0m\n",
        tps_col, st.tps, st.mspt, st.jitter, ping_col, st.ping
    ));
    out.push_str(&format!(
        "  \x1b[96mIN :\x1b[0m {:7.2} KB/s ({:6.1} pps)   |   \x1b[92mOUT:\x1b[0m {:7.2} KB/s ({:6.1} pps)\n",
        st.in_bps / 1024.0,
        st.s2c_pps,
        st.out_bps / 1024.0,
        st.c2s_pps
    ));

    let bungee_col = match st.bungee_state.as_str() {
        "PROXY READY" | "DIRECT PLAY" => "\x1b[92m",
        "BUNGEE SWITCH" => "\x1b[93m",
        "CONFIG" => "\x1b[96m",
        "OFFLINE" => "\x1b[90m",
        _ => "\x1b[97m",
    };
    out.push_str(&format!(
        "  BUNGEE: {}{}\x1b[0m [\x1b[96m{}\x1b[0m]  |  BRAND: \x1b[97m{}\x1b[0m  |  SWITCHES: \x1b[93m{}\x1b[0m ({}ms)\n",
        bungee_col,
        st.bungee_state,
        st.proto_phase,
        truncate_str(&st.server_brand, 24),
        st.switches,
        st.last_switch_ms
    ));

    out.push_str(&format!(
        "  \x1b[96mBW IN \x1b[0m [{}]   \x1b[92mBW OUT\x1b[0m [{}]\n",
        render_sparkline(&st.in_hist, None),
        render_sparkline(&st.out_hist, None)
    ));
    out.push_str(&format!(
        "  \x1b[93mPKT/S \x1b[0m [{}]   \x1b[92mTPS   \x1b[0m [{}]\n",
        render_sparkline(&st.pps_hist, None),
        render_sparkline(&st.tps_hist, Some(20.0))
    ));

    out.push_str("\x1b[90m────────────────────────────────────────────────────────────────────────────────\x1b[0m\n");
    out.push_str(&format!(
        "  \x1b[1m{:<4} {:<30} {:>9} {:>10} {:>9} {:>10}\x1b[0m\n",
        "DIR", "PACKET", "RATE/S", "COUNT", "LAST", "TOTAL"
    ));

    let rows = st.top_packets(cfg);
    if rows.is_empty() {
        out.push_str("  \x1b[90m(no matching packets yet)\x1b[0m\n");
    } else {
        for r in &rows {
            let dir_col = if r.dir == "S2C" { "\x1b[96m" } else { "\x1b[92m" };
            out.push_str(&format!(
                "  {}{:<4}\x1b[0m {:<30} {:>8.1}/s {:>10} {:>9} {:>10}\n",
                dir_col,
                r.dir,
                truncate_str(&r.name, 30),
                r.rate_pps,
                r.total_count,
                format_bytes(r.last_bytes),
                format_bytes(r.total_bytes)
            ));
        }
    }

    out.push_str("\x1b[90m────────────────────────────────────────────────────────────────────────────────\x1b[0m\n");
    out.push_str("  \x1b[1mRECENT LIVE PACKETS\x1b[0m (Ctrl+C to exit)\n");
    for item in st.recent_feed.iter().rev() {
        let dir_col = if item.dir == "S2C" { "\x1b[96m" } else { "\x1b[92m" };
        out.push_str(&format!(
            "  {}{:<3}\x1b[0m {:<34} {:>8}\n",
            dir_col,
            item.dir,
            truncate_str(&item.name, 34),
            format_bytes(item.bytes)
        ));
    }

    out
}

fn truncate_str(s: &str, max: usize) -> String {
    if s.len() <= max {
        s.to_string()
    } else {
        format!("{}…", &s[..max.saturating_sub(1)])
    }
}

fn main() {
    let cfg = match parse_args() {
        Ok(c) => c,
        Err(e) => {
            eprintln!("error: {}\nRun with --help for usage.", e);
            std::process::exit(2);
        }
    };

    let state = Arc::new(Mutex::new(TelemetryState::new()));
    let running = Arc::new(AtomicBool::new(true));

    if let Err(e) = spawn_listener(cfg.clone(), Arc::clone(&state), Arc::clone(&running)) {
        eprintln!("failed to bind 127.0.0.1:{}: {}", cfg.port, e);
        std::process::exit(1);
    }

    if cfg.plain {
        println!(
            "NecroNetMonitor plain viewer listening on 127.0.0.1:{} ({:?})...",
            cfg.port, cfg.proto
        );
        while running.load(Ordering::Relaxed) {
            thread::sleep(Duration::from_millis(250));
            if let Ok(mut st) = state.lock() {
                st.rollup();
            }
        }
        return;
    }

    // Enter alternate screen & hide cursor
    let mut stdout = io::stdout();
    let _ = write!(stdout, "\x1b[?1049h\x1b[?25l");
    let _ = stdout.flush();

    while running.load(Ordering::Relaxed) {
        thread::sleep(Duration::from_millis(250));
        let frame = if let Ok(mut st) = state.lock() {
            st.rollup();
            render_tui_frame(&st, &cfg)
        } else {
            continue;
        };
        if write!(stdout, "{}", frame).is_err() || stdout.flush().is_err() {
            break;
        }
    }

    let _ = write!(stdout, "\x1b[?25h\x1b[?1049l");
    let _ = stdout.flush();
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::net::TcpStream;

    #[test]
    fn test_parse_pkt_and_metrics() {
        let p = parse_ndjson_line(
            r#"{"type":"pkt","ts":1700000,"dir":"S2C","name":"container_set_slot","bytes":128}"#,
        )
        .expect("should parse pkt");
        assert_eq!(
            p,
            Event::Packet {
                ts: 1700000,
                dir: "S2C".to_string(),
                name: "container_set_slot".to_string(),
                bytes: 128,
            }
        );

        let m = parse_ndjson_line(
            r#"{"type":"metrics","ts":1700001,"tps":19.85,"mspt":50.4,"jitter":1.25,"ping":42,"in_bps":12288.0,"out_bps":1024.0,"s2c_pps":95.5,"c2s_pps":20.0}"#,
        )
        .expect("should parse metrics");
        match m {
            Event::Metrics { tps, ping, in_bps, .. } => {
                assert!((tps - 19.85).abs() < 0.01);
                assert_eq!(ping, 42);
                assert!((in_bps - 12288.0).abs() < 0.1);
            }
            _ => panic!("expected metrics"),
        }
    }

    #[test]
    fn test_spam_filter_and_aggregation() {
        let mut st = TelemetryState::new();
        let cfg = CliConfig {
            no_spam: true,
            ..Default::default()
        };
        st.ingest(
            Event::Packet {
                ts: 1,
                dir: "S2C".into(),
                name: "keep_alive".into(),
                bytes: 8,
            },
            &cfg,
        );
        st.ingest(
            Event::Packet {
                ts: 2,
                dir: "C2S".into(),
                name: "use_item".into(),
                bytes: 16,
            },
            &cfg,
        );
        let top = st.top_packets(&cfg);
        assert_eq!(top.len(), 1);
        assert_eq!(top[0].name, "use_item");
        assert_eq!(top[0].total_bytes, 16);
    }

    #[test]
    fn test_udp_loopback_ingest() {
        let sock = UdpSocket::bind("127.0.0.1:0").unwrap();
        let port = sock.local_addr().unwrap().port();
        drop(sock);

        let cfg = CliConfig {
            proto: Proto::Udp,
            port,
            ..Default::default()
        };
        let state = Arc::new(Mutex::new(TelemetryState::new()));
        let running = Arc::new(AtomicBool::new(true));
        spawn_listener(cfg.clone(), Arc::clone(&state), Arc::clone(&running)).unwrap();

        let sender = UdpSocket::bind("127.0.0.1:0").unwrap();
        let msg = b"{\"type\":\"pkt\",\"ts\":10,\"dir\":\"S2C\",\"name\":\"open_screen\",\"bytes\":64}\n";
        sender.send_to(msg, format!("127.0.0.1:{}", port)).unwrap();

        thread::sleep(Duration::from_millis(120));
        running.store(false, Ordering::Relaxed);

        let st = state.lock().unwrap();
        assert_eq!(st.total_events, 1);
        assert!(st.packets.contains_key(&("S2C".to_string(), "open_screen".to_string())));
    }

    #[test]
    fn test_tcp_loopback_ingest() {
        let listener = TcpListener::bind("127.0.0.1:0").unwrap();
        let port = listener.local_addr().unwrap().port();
        drop(listener);

        let cfg = CliConfig {
            proto: Proto::Tcp,
            port,
            ..Default::default()
        };
        let state = Arc::new(Mutex::new(TelemetryState::new()));
        let running = Arc::new(AtomicBool::new(true));
        spawn_listener(cfg.clone(), Arc::clone(&state), Arc::clone(&running)).unwrap();

        thread::sleep(Duration::from_millis(80));
        let mut client = TcpStream::connect(format!("127.0.0.1:{}", port)).unwrap();
        client
            .write_all(b"{\"type\":\"metrics\",\"ts\":99,\"tps\":19.5,\"mspt\":51.2,\"jitter\":0.9,\"ping\":28,\"in_bps\":4096.0,\"out_bps\":512.0,\"s2c_pps\":40.0,\"c2s_pps\":12.0}\n")
            .unwrap();
        client.flush().unwrap();

        thread::sleep(Duration::from_millis(120));
        running.store(false, Ordering::Relaxed);

        let st = state.lock().unwrap();
        assert_eq!(st.total_events, 1);
        assert_eq!(st.ping, 28);
    }

    #[test]
    fn test_bungee_state_parsing_and_ingest() {
        let ev = parse_ndjson_line(
            r#"{"type":"bungee","ts":123,"state":"BUNGEE SWITCH","proto":"CONFIGURATION","brand":"Hypixel BungeeCord","channel":"bungeecord:main","switches":3,"switch_ms":145}"#,
        )
        .expect("should parse bungee event");
        let mut st = TelemetryState::new();
        st.ingest(ev, &CliConfig::default());
        assert_eq!(st.bungee_state, "BUNGEE SWITCH");
        assert_eq!(st.proto_phase, "CONFIGURATION");
        assert_eq!(st.server_brand, "Hypixel BungeeCord");
        assert_eq!(st.switches, 3);
        assert_eq!(st.last_switch_ms, 145);
    }
}
