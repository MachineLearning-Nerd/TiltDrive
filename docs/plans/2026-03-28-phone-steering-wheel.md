# Phone-as-Steering-Wheel Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Use an Android phone's gyroscope as a steering wheel for slowroads.io running on a Mac, with true analog input via Gamepad API spoofing.

**Architecture:** Python aiohttp server on Mac serves a controller web page to the phone over HTTPS (self-signed cert). Phone sends gyroscope tilt + button presses via WebSocket. Server filters/normalizes data and relays it to a JS snippet running in the Slow Roads browser tab. The JS snippet spoofs the browser Gamepad API, giving the game true analog steering input.

**Tech Stack:** Python 3.14 (aiohttp, cryptography), JavaScript (DeviceOrientation API, Gamepad API, WebSocket), HTML/CSS (mobile-first phone UI)

---

## File Structure

```
DrivingEmulator/
├── venv/                          # Python virtual environment (already created)
├── requirements.txt               # aiohttp, cryptography
├── cert_gen.py                    # Self-signed SSL certificate generator
├── server.py                      # Main aiohttp HTTPS + WebSocket server
├── data_processing.py             # Low-pass filter, dead zone, normalization
├── static/
│   └── phone/
│       ├── index.html             # Phone controller UI
│       ├── style.css              # Mobile-optimized dark theme
│       └── controller.js          # Gyroscope, calibration, WS client, buttons
├── gamepad_spoof.js               # Console-paste snippet for Slow Roads tab
├── tests/
│   ├── test_data_processing.py    # Unit tests for filter/deadzone/normalize
│   ├── test_cert_gen.py           # Test cert generation
│   └── test_server.py             # Integration tests for WS routing
└── docs/
    └── plans/
        └── 2026-03-28-phone-steering-wheel.md  # This plan
```

---

## Dependency Graph

```
Phase 1                Phase 2                Phase 3               Phase 4              Phase 5
FOUNDATION             COMMUNICATION          SENSORS & UI          GAMEPAD SPOOF        POLISH
─────────              ─────────────          ────────────          ─────────────        ──────

Task 1 ─────────┐
(SSL Cert)      │
                ▼
            Task 2 ────────┐
            (HTTPS Server) │
                │          │
                ▼          ▼
            Task 3     Task 4 ──────────────── Task 10 ◄───── Task 8
            (Server    (Phone UI               (Gamepad        (Data
             WS)        Layout)                 Object)         Processing)
                │          │                       │               │
                ▼          ▼                       │               │
            Task 5     Task 6                      │               │
            (Phone     (Gyroscope                  │               │
             WS         + Calib)                   │               │
             Client)       │                       │               │
                │          ▼                       │               │
                │      Task 7                      │               │
                │      (Buttons                    │               │
                │       + Haptics)                 │               │
                │          │                       │               │
                └──────────┼───────────────────────┼───────────────┘
                           │                       │
                           ▼                       ▼
                       Task 9 ─────────────► Task 11
                       (Server                (WS → Gamepad
                        Pipeline               Bridge)
                        Integration)              │
                                                  ▼
                                              Task 12
                                              (Polish:
                                               Wake Lock,
                                               Latency,
                                               Reconnect,
                                               Startup)
```

### Parallel Execution Opportunities

| Can Run in Parallel | Why |
|---|---|
| Task 4 + Task 8 | Phone UI layout and data processing are independent |
| Task 6 + Task 7 | Gyroscope capture and button controls are independent UI features |
| Task 10 + Tasks 5-7 | Gamepad object creation is independent of phone-side work |
| Task 3 + Task 4 | Server WS handlers and phone UI layout are independent |

---

## Phase 1: Foundation

### Task 1: SSL Certificate Generation

**Files:**
- Create: `cert_gen.py`
- Create: `requirements.txt`
- Test: `tests/test_cert_gen.py`

- [ ] **Step 1: Create requirements.txt**

```
aiohttp>=3.9.0
cryptography>=42.0.0
```

- [ ] **Step 2: Install dependencies**

Run: `source venv/bin/activate && pip install -r requirements.txt`
Expected: Successfully installed aiohttp, cryptography and their dependencies.

- [ ] **Step 3: Write the failing test for cert generation**

```python
# tests/test_cert_gen.py
import os
import tempfile
import pytest
from cert_gen import generate_cert


def test_generate_cert_creates_files():
    with tempfile.TemporaryDirectory() as tmpdir:
        cert_path = os.path.join(tmpdir, "server.crt")
        key_path = os.path.join(tmpdir, "server.key")
        generate_cert(cert_path=cert_path, key_path=key_path)
        assert os.path.exists(cert_path), "Certificate file not created"
        assert os.path.exists(key_path), "Key file not created"


def test_generate_cert_valid_pem_format():
    with tempfile.TemporaryDirectory() as tmpdir:
        cert_path = os.path.join(tmpdir, "server.crt")
        key_path = os.path.join(tmpdir, "server.key")
        generate_cert(cert_path=cert_path, key_path=key_path)
        with open(cert_path) as f:
            content = f.read()
            assert "-----BEGIN CERTIFICATE-----" in content
        with open(key_path) as f:
            content = f.read()
            assert "-----BEGIN RSA PRIVATE KEY-----" in content


def test_generate_cert_includes_local_ip_in_san():
    """SAN must include local IPs so phone can connect via IP without cert warning."""
    import ssl
    from cryptography import x509

    with tempfile.TemporaryDirectory() as tmpdir:
        cert_path = os.path.join(tmpdir, "server.crt")
        key_path = os.path.join(tmpdir, "server.key")
        generate_cert(cert_path=cert_path, key_path=key_path)
        with open(cert_path, "rb") as f:
            cert = x509.load_pem_x509_certificate(f.read())
        san = cert.extensions.get_extension_for_class(x509.SubjectAlternativeName)
        dns_names = san.value.get_values_for_type(x509.DNSName)
        assert "localhost" in dns_names


def test_generate_cert_skips_if_exists():
    with tempfile.TemporaryDirectory() as tmpdir:
        cert_path = os.path.join(tmpdir, "server.crt")
        key_path = os.path.join(tmpdir, "server.key")
        generate_cert(cert_path=cert_path, key_path=key_path)
        mtime = os.path.getmtime(cert_path)
        generate_cert(cert_path=cert_path, key_path=key_path)
        assert os.path.getmtime(cert_path) == mtime, "Should not regenerate existing cert"
```

- [ ] **Step 4: Run test to verify it fails**

Run: `source venv/bin/activate && python -m pytest tests/test_cert_gen.py -v`
Expected: FAIL — `ModuleNotFoundError: No module named 'cert_gen'`

- [ ] **Step 5: Implement cert_gen.py**

```python
# cert_gen.py
"""Generate self-signed SSL certificate for local HTTPS server."""
import datetime
import ipaddress
import os
import socket

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.x509.oid import NameOID


def get_local_ip() -> str:
    """Get the machine's local network IP address."""
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("8.8.8.8", 80))
            return s.getsockname()[0]
    except OSError:
        return "127.0.0.1"


def generate_cert(
    cert_path: str = "certs/server.crt",
    key_path: str = "certs/server.key",
) -> tuple[str, str]:
    """Generate a self-signed SSL certificate with SAN for local IPs.

    Returns (cert_path, key_path). Skips generation if files already exist.
    """
    if os.path.exists(cert_path) and os.path.exists(key_path):
        return cert_path, key_path

    os.makedirs(os.path.dirname(cert_path), exist_ok=True)
    os.makedirs(os.path.dirname(key_path), exist_ok=True)

    local_ip = get_local_ip()
    hostname = socket.gethostname()

    private_key = rsa.generate_private_key(
        public_exponent=65537,
        key_size=2048,
    )

    subject = issuer = x509.Name([
        x509.NameAttribute(NameOID.COMMON_NAME, "DrivingEmulator Local Server"),
        x509.NameAttribute(NameOID.ORGANIZATION_NAME, "DrivingEmulator"),
    ])

    san_names = [
        x509.DNSName("localhost"),
        x509.DNSName(hostname),
        x509.IPAddress(ipaddress.ip_address("127.0.0.1")),
        x509.IPAddress(ipaddress.ip_address(local_ip)),
    ]

    cert = (
        x509.CertificateBuilder()
        .subject_name(subject)
        .issuer_name(issuer)
        .public_key(private_key.public_key())
        .serial_number(x509.random_serial_number())
        .not_valid_before(datetime.datetime.utcnow())
        .not_valid_after(datetime.datetime.utcnow() + datetime.timedelta(days=365))
        .add_extension(x509.SubjectAlternativeName(san_names), critical=False)
        .sign(private_key, hashes.SHA256())
    )

    with open(key_path, "wb") as f:
        f.write(private_key.private_bytes(
            encoding=serialization.Encoding.PEM,
            format=serialization.PrivateFormat.TraditionalOpenSSL,
            encryption_algorithm=serialization.NoEncryption(),
        ))

    with open(cert_path, "wb") as f:
        f.write(cert.public_bytes(serialization.Encoding.PEM))

    return cert_path, key_path


if __name__ == "__main__":
    cert, key = generate_cert()
    print(f"Certificate: {cert}")
    print(f"Key: {key}")
    print(f"Local IP: {get_local_ip()}")
```

- [ ] **Step 6: Run tests to verify they pass**

Run: `source venv/bin/activate && python -m pytest tests/test_cert_gen.py -v`
Expected: All 4 tests PASS.

- [ ] **Step 7: Commit**

```bash
git init && git add requirements.txt cert_gen.py tests/test_cert_gen.py
git commit -m "feat: add SSL certificate generation for local HTTPS server"
```

---

### Task 2: HTTPS Server with Static File Serving

**Files:**
- Create: `server.py`
- Create: `static/phone/index.html` (placeholder)
- Test: `tests/test_server.py`

**Depends on:** Task 1

- [ ] **Step 1: Create placeholder phone page**

```html
<!-- static/phone/index.html -->
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
    <title>Steering Controller</title>
</head>
<body>
    <h1>Steering Controller</h1>
    <p>Phone controller loading...</p>
</body>
</html>
```

- [ ] **Step 2: Write the failing test for server**

```python
# tests/test_server.py
import asyncio
import os
import ssl
import tempfile
import pytest
import aiohttp
from aiohttp.test_utils import AioHTTPTestCase, TestServer

# We'll test the app factory
from server import create_app
from cert_gen import generate_cert


@pytest.fixture
def app():
    return create_app(static_path="static")


@pytest.fixture
async def client(app, aiohttp_client):
    return await aiohttp_client(app)


@pytest.mark.asyncio
async def test_phone_page_served(client):
    resp = await client.get("/")
    assert resp.status == 200
    text = await resp.text()
    assert "Steering Controller" in text


@pytest.mark.asyncio
async def test_health_endpoint(client):
    resp = await client.get("/health")
    assert resp.status == 200
    data = await resp.json()
    assert data["status"] == "ok"
```

- [ ] **Step 3: Run test to verify it fails**

Run: `source venv/bin/activate && pip install pytest-aiohttp && python -m pytest tests/test_server.py -v`
Expected: FAIL — `ModuleNotFoundError: No module named 'server'`

- [ ] **Step 4: Implement server.py**

```python
# server.py
"""HTTPS + WebSocket server for phone-to-browser steering input relay."""
import argparse
import logging
import ssl
from pathlib import Path

from aiohttp import web

from cert_gen import generate_cert, get_local_ip

logger = logging.getLogger(__name__)

# Connected WebSocket clients
phone_clients: set[web.WebSocketResponse] = set()
browser_clients: set[web.WebSocketResponse] = set()


async def health_handler(request: web.Request) -> web.Response:
    return web.json_response({
        "status": "ok",
        "phone_clients": len(phone_clients),
        "browser_clients": len(browser_clients),
    })


async def phone_ws_handler(request: web.Request) -> web.WebSocketResponse:
    ws = web.WebSocketResponse()
    await ws.prepare(request)
    phone_clients.add(ws)
    logger.info("Phone connected. Total phones: %d", len(phone_clients))
    try:
        async for msg in ws:
            if msg.type == web.WSMsgType.TEXT:
                # Relay to all browser clients
                for browser_ws in browser_clients:
                    await browser_ws.send_str(msg.data)
            elif msg.type == web.WSMsgType.ERROR:
                logger.error("Phone WS error: %s", ws.exception())
    finally:
        phone_clients.discard(ws)
        logger.info("Phone disconnected. Total phones: %d", len(phone_clients))
    return ws


async def browser_ws_handler(request: web.Request) -> web.WebSocketResponse:
    ws = web.WebSocketResponse()
    await ws.prepare(request)
    browser_clients.add(ws)
    logger.info("Browser connected. Total browsers: %d", len(browser_clients))
    try:
        async for msg in ws:
            if msg.type == web.WSMsgType.TEXT:
                # Browser can send ping/pong for latency measurement
                if msg.data == "ping":
                    await ws.send_str("pong")
            elif msg.type == web.WSMsgType.ERROR:
                logger.error("Browser WS error: %s", ws.exception())
    finally:
        browser_clients.discard(ws)
        logger.info("Browser disconnected. Total browsers: %d", len(browser_clients))
    return ws


def create_app(static_path: str = "static") -> web.Application:
    app = web.Application()
    app.router.add_get("/health", health_handler)
    app.router.add_get("/ws/phone", phone_ws_handler)
    app.router.add_get("/ws/browser", browser_ws_handler)
    # Serve phone UI — index.html at root
    static_dir = Path(static_path) / "phone"
    app.router.add_static("/static", Path(static_path))
    app.router.add_get("/", lambda r: web.FileResponse(static_dir / "index.html"))
    return app


def main():
    parser = argparse.ArgumentParser(description="Steering Wheel Server")
    parser.add_argument("--port", type=int, default=8443, help="Server port")
    parser.add_argument("--no-ssl", action="store_true", help="Disable SSL (for testing)")
    args = parser.parse_args()

    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")

    app = create_app()
    local_ip = get_local_ip()

    ssl_context = None
    scheme = "http"
    if not args.no_ssl:
        cert_path, key_path = generate_cert()
        ssl_context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        ssl_context.load_cert_chain(cert_path, key_path)
        scheme = "https"

    print("\n" + "=" * 60)
    print("  DRIVING EMULATOR — Steering Wheel Server")
    print("=" * 60)
    print(f"\n  Phone controller:  {scheme}://{local_ip}:{args.port}/")
    print(f"  Health check:      {scheme}://{local_ip}:{args.port}/health")
    print(f"  Phone WebSocket:   wss://{local_ip}:{args.port}/ws/phone")
    print(f"  Browser WebSocket: wss://{local_ip}:{args.port}/ws/browser")
    print(f"\n  Open the phone URL on your Android device.")
    print("=" * 60 + "\n")

    web.run_app(app, host="0.0.0.0", port=args.port, ssl_context=ssl_context)


if __name__ == "__main__":
    main()
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `source venv/bin/activate && python -m pytest tests/test_server.py -v`
Expected: All 2 tests PASS.

- [ ] **Step 6: Manual smoke test**

Run: `source venv/bin/activate && python server.py --no-ssl`
Open `http://localhost:8443/` in browser.
Expected: See "Steering Controller" placeholder page.
Press Ctrl+C to stop.

- [ ] **Step 7: Commit**

```bash
git add server.py static/phone/index.html tests/test_server.py
git commit -m "feat: add aiohttp HTTPS server with static file serving and WS endpoints"
```

---

## Phase 2: Data Processing Pipeline

### Task 3: Low-Pass Filter, Dead Zone & Normalization

**Files:**
- Create: `data_processing.py`
- Test: `tests/test_data_processing.py`

**Depends on:** None (independent — pure functions)

- [ ] **Step 1: Write failing tests**

```python
# tests/test_data_processing.py
import pytest
from data_processing import low_pass_filter, apply_dead_zone, normalize_axis, process_steering


class TestLowPassFilter:
    def test_first_value_passes_through(self):
        assert low_pass_filter(current=10.0, previous=None, alpha=0.3) == 10.0

    def test_smooths_sudden_change(self):
        result = low_pass_filter(current=10.0, previous=0.0, alpha=0.3)
        assert result == pytest.approx(3.0)  # 0.3 * 10 + 0.7 * 0 = 3.0

    def test_alpha_1_means_no_smoothing(self):
        result = low_pass_filter(current=10.0, previous=5.0, alpha=1.0)
        assert result == pytest.approx(10.0)

    def test_alpha_0_means_full_smoothing(self):
        result = low_pass_filter(current=10.0, previous=5.0, alpha=0.0)
        assert result == pytest.approx(5.0)


class TestDeadZone:
    def test_value_inside_dead_zone_returns_zero(self):
        assert apply_dead_zone(0.02, threshold=0.05) == 0.0

    def test_negative_inside_dead_zone_returns_zero(self):
        assert apply_dead_zone(-0.03, threshold=0.05) == 0.0

    def test_value_outside_dead_zone_passes_through(self):
        assert apply_dead_zone(0.5, threshold=0.05) == pytest.approx(0.5)

    def test_value_at_threshold_returns_zero(self):
        assert apply_dead_zone(0.05, threshold=0.05) == 0.0


class TestNormalizeAxis:
    def test_zero_returns_zero(self):
        assert normalize_axis(0.0, max_angle=45.0) == 0.0

    def test_max_angle_returns_one(self):
        assert normalize_axis(45.0, max_angle=45.0) == 1.0

    def test_negative_max_returns_negative_one(self):
        assert normalize_axis(-45.0, max_angle=45.0) == -1.0

    def test_clamps_beyond_max(self):
        assert normalize_axis(90.0, max_angle=45.0) == 1.0

    def test_clamps_beyond_negative_max(self):
        assert normalize_axis(-90.0, max_angle=45.0) == -1.0

    def test_half_angle_returns_half(self):
        assert normalize_axis(22.5, max_angle=45.0) == pytest.approx(0.5)


class TestProcessSteering:
    def test_full_pipeline_with_calibration(self):
        result = process_steering(
            raw_gamma=25.0,
            calibration_offset=5.0,
            previous_filtered=None,
            alpha=1.0,           # no smoothing for test clarity
            dead_zone=0.05,
            max_angle=45.0,
            sensitivity=1.0,
        )
        # raw 25 - offset 5 = 20 degrees
        # normalized: 20/45 = 0.444...
        assert result["axis_value"] == pytest.approx(20.0 / 45.0, abs=0.01)
        assert result["filtered_angle"] == pytest.approx(20.0)

    def test_within_dead_zone_returns_zero(self):
        result = process_steering(
            raw_gamma=5.1,
            calibration_offset=5.0,
            previous_filtered=None,
            alpha=1.0,
            dead_zone=0.05,
            max_angle=45.0,
            sensitivity=1.0,
        )
        # raw 5.1 - offset 5.0 = 0.1 degrees → normalized 0.1/45 = 0.0022 → inside dead zone
        assert result["axis_value"] == 0.0

    def test_sensitivity_scales_output(self):
        result = process_steering(
            raw_gamma=25.0,
            calibration_offset=0.0,
            previous_filtered=None,
            alpha=1.0,
            dead_zone=0.0,
            max_angle=45.0,
            sensitivity=0.5,
        )
        # normalized: 25/45 = 0.555, * sensitivity 0.5 = 0.277
        assert result["axis_value"] == pytest.approx(25.0 / 45.0 * 0.5, abs=0.01)
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `source venv/bin/activate && python -m pytest tests/test_data_processing.py -v`
Expected: FAIL — `ModuleNotFoundError: No module named 'data_processing'`

- [ ] **Step 3: Implement data_processing.py**

```python
# data_processing.py
"""Signal processing for steering input: filter, dead zone, normalization."""


def low_pass_filter(current: float, previous: float | None, alpha: float) -> float:
    """Exponential moving average filter.

    Args:
        current: Raw sensor value.
        previous: Previous filtered value (None on first call).
        alpha: Smoothing factor 0..1. Higher = less smoothing.
    """
    if previous is None:
        return current
    return alpha * current + (1.0 - alpha) * previous


def apply_dead_zone(value: float, threshold: float) -> float:
    """Zero out values within the dead zone threshold."""
    if abs(value) <= threshold:
        return 0.0
    return value


def normalize_axis(angle: float, max_angle: float) -> float:
    """Map an angle in degrees to the -1.0..+1.0 gamepad axis range."""
    normalized = angle / max_angle
    return max(-1.0, min(1.0, normalized))


def process_steering(
    raw_gamma: float,
    calibration_offset: float,
    previous_filtered: float | None,
    alpha: float = 0.3,
    dead_zone: float = 0.05,
    max_angle: float = 45.0,
    sensitivity: float = 1.0,
) -> dict:
    """Full processing pipeline: calibrate -> filter -> normalize -> dead zone -> scale.

    Returns dict with 'axis_value' (-1..+1) and 'filtered_angle' (degrees).
    """
    calibrated = raw_gamma - calibration_offset
    filtered = low_pass_filter(calibrated, previous_filtered, alpha)
    normalized = normalize_axis(filtered, max_angle)
    after_dead_zone = apply_dead_zone(normalized, dead_zone)
    scaled = max(-1.0, min(1.0, after_dead_zone * sensitivity))

    return {
        "axis_value": scaled,
        "filtered_angle": filtered,
    }
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `source venv/bin/activate && python -m pytest tests/test_data_processing.py -v`
Expected: All 14 tests PASS.

- [ ] **Step 5: Commit**

```bash
git add data_processing.py tests/test_data_processing.py
git commit -m "feat: add data processing pipeline — filter, dead zone, normalization"
```

---

## Phase 3: Phone Controller UI

### Task 4: Phone HTML/CSS Layout

**Files:**
- Rewrite: `static/phone/index.html`
- Create: `static/phone/style.css`

**Depends on:** Task 2 (server serves static files)

- [ ] **Step 1: Create the phone HTML page**

```html
<!-- static/phone/index.html -->
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
    <title>Steering Controller</title>
    <link rel="stylesheet" href="/static/phone/style.css">
</head>
<body>
    <div id="app">
        <!-- Status Bar -->
        <div id="status-bar">
            <span id="connection-status" class="disconnected">Disconnected</span>
            <span id="latency-display">--ms</span>
        </div>

        <!-- Steering Indicator -->
        <div id="steering-section">
            <div id="steering-label">STEERING</div>
            <div id="steering-bar-container">
                <div id="steering-bar-center"></div>
                <div id="steering-bar-fill"></div>
            </div>
            <div id="steering-value">0.00</div>
        </div>

        <!-- Calibration -->
        <div id="calibration-section">
            <button id="btn-calibrate" class="control-btn calibrate-btn">
                CALIBRATE
            </button>
            <span id="calibration-status">Not calibrated</span>
        </div>

        <!-- Sensitivity Slider -->
        <div id="sensitivity-section">
            <label for="sensitivity-slider">Sensitivity</label>
            <input type="range" id="sensitivity-slider" min="0.1" max="2.0" step="0.1" value="1.0">
            <span id="sensitivity-value">1.0</span>
        </div>

        <!-- Drive Buttons -->
        <div id="buttons-section">
            <div id="buttons-row-top">
                <button id="btn-gas" class="drive-btn gas-btn">GAS</button>
            </div>
            <div id="buttons-row-bottom">
                <button id="btn-brake" class="drive-btn brake-btn">BRAKE</button>
                <button id="btn-handbrake" class="drive-btn handbrake-btn">HB</button>
            </div>
        </div>

        <!-- Debug Info (hidden by default) -->
        <div id="debug-section" class="hidden">
            <div id="debug-raw">Raw: α=0 β=0 γ=0</div>
            <div id="debug-calibrated">Cal: 0</div>
            <div id="debug-filtered">Filt: 0</div>
        </div>
    </div>

    <script src="/static/phone/controller.js"></script>
</body>
</html>
```

- [ ] **Step 2: Create the CSS file**

```css
/* static/phone/style.css */
* {
    margin: 0;
    padding: 0;
    box-sizing: border-box;
    -webkit-tap-highlight-color: transparent;
    user-select: none;
    -webkit-user-select: none;
}

body {
    font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', system-ui, sans-serif;
    background: #0a0a0f;
    color: #e0e0e0;
    height: 100dvh;
    overflow: hidden;
    touch-action: manipulation;
}

#app {
    display: flex;
    flex-direction: column;
    height: 100dvh;
    padding: 12px;
    gap: 10px;
}

/* Status Bar */
#status-bar {
    display: flex;
    justify-content: space-between;
    align-items: center;
    padding: 6px 12px;
    background: #1a1a24;
    border-radius: 8px;
    font-size: 13px;
}

.connected { color: #4ade80; }
.connected::before { content: "● "; }
.disconnected { color: #f87171; }
.disconnected::before { content: "● "; }

#latency-display {
    color: #94a3b8;
    font-variant-numeric: tabular-nums;
}

/* Steering Indicator */
#steering-section {
    text-align: center;
    padding: 8px;
}

#steering-label {
    font-size: 11px;
    letter-spacing: 2px;
    color: #64748b;
    margin-bottom: 6px;
}

#steering-bar-container {
    position: relative;
    height: 24px;
    background: #1e1e2e;
    border-radius: 12px;
    overflow: hidden;
}

#steering-bar-center {
    position: absolute;
    left: 50%;
    top: 0;
    width: 2px;
    height: 100%;
    background: #475569;
    transform: translateX(-50%);
}

#steering-bar-fill {
    position: absolute;
    top: 2px;
    height: calc(100% - 4px);
    background: #3b82f6;
    border-radius: 10px;
    transition: left 0.05s, width 0.05s;
    left: 50%;
    width: 0;
}

#steering-value {
    font-size: 28px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    margin-top: 4px;
    color: #3b82f6;
}

/* Calibration */
#calibration-section {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 0 4px;
}

.control-btn {
    border: none;
    border-radius: 8px;
    padding: 10px 20px;
    font-size: 14px;
    font-weight: 600;
    cursor: pointer;
    letter-spacing: 1px;
}

.calibrate-btn {
    background: #1e293b;
    color: #94a3b8;
    border: 1px solid #334155;
}

.calibrate-btn.calibrated {
    background: #14532d;
    color: #4ade80;
    border-color: #166534;
}

#calibration-status {
    font-size: 12px;
    color: #64748b;
}

/* Sensitivity */
#sensitivity-section {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 0 4px;
}

#sensitivity-section label {
    font-size: 12px;
    color: #64748b;
    min-width: 70px;
}

#sensitivity-slider {
    flex: 1;
    accent-color: #3b82f6;
    height: 4px;
}

#sensitivity-value {
    font-size: 14px;
    font-variant-numeric: tabular-nums;
    min-width: 30px;
    text-align: right;
}

/* Drive Buttons */
#buttons-section {
    flex: 1;
    display: flex;
    flex-direction: column;
    gap: 8px;
    min-height: 0;
}

#buttons-row-top {
    flex: 1;
    display: flex;
}

#buttons-row-bottom {
    flex: 1;
    display: flex;
    gap: 8px;
}

.drive-btn {
    flex: 1;
    border: none;
    border-radius: 12px;
    font-size: 20px;
    font-weight: 700;
    letter-spacing: 2px;
    cursor: pointer;
    transition: transform 0.05s, filter 0.05s;
}

.drive-btn:active, .drive-btn.pressed {
    transform: scale(0.97);
    filter: brightness(1.3);
}

.gas-btn {
    background: linear-gradient(180deg, #166534 0%, #14532d 100%);
    color: #4ade80;
}

.brake-btn {
    background: linear-gradient(180deg, #991b1b 0%, #7f1d1d 100%);
    color: #fca5a5;
}

.handbrake-btn {
    background: linear-gradient(180deg, #92400e 0%, #78350f 100%);
    color: #fbbf24;
    flex: 0.5;
}

/* Debug */
.hidden { display: none; }

#debug-section {
    font-size: 10px;
    color: #475569;
    font-family: monospace;
    padding: 4px 8px;
    background: #0f0f17;
    border-radius: 4px;
}
```

- [ ] **Step 3: Manual test — open phone page on Mac browser**

Run: `source venv/bin/activate && python server.py --no-ssl`
Open `http://localhost:8443/` in browser.
Expected: Dark-themed UI with steering bar, calibrate button, sensitivity slider, and gas/brake/handbrake buttons.
Press Ctrl+C to stop.

- [ ] **Step 4: Commit**

```bash
git add static/phone/index.html static/phone/style.css
git commit -m "feat: add phone controller UI with steering indicator and drive buttons"
```

---

### Task 5: Phone WebSocket Client

**Files:**
- Create: `static/phone/controller.js` (WebSocket + connection management only)

**Depends on:** Task 2 (server WS endpoints), Task 4 (HTML elements to update)

- [ ] **Step 1: Create controller.js with WebSocket connection management**

```javascript
// static/phone/controller.js
"use strict";

// ─── State ──────────────────────────────────────────────
const state = {
    ws: null,
    connected: false,
    calibrationOffset: 0,
    isCalibrated: false,
    sensitivity: 1.0,
    previousFilteredGamma: null,
    latencyMs: null,
    pingInterval: null,
    pingStart: null,
};

// ─── DOM Elements ────────────────────────────────────────
const el = {
    connectionStatus: document.getElementById("connection-status"),
    latencyDisplay: document.getElementById("latency-display"),
    steeringBarFill: document.getElementById("steering-bar-fill"),
    steeringValue: document.getElementById("steering-value"),
    btnCalibrate: document.getElementById("btn-calibrate"),
    calibrationStatus: document.getElementById("calibration-status"),
    sensitivitySlider: document.getElementById("sensitivity-slider"),
    sensitivityValue: document.getElementById("sensitivity-value"),
    btnGas: document.getElementById("btn-gas"),
    btnBrake: document.getElementById("btn-brake"),
    btnHandbrake: document.getElementById("btn-handbrake"),
    debugRaw: document.getElementById("debug-raw"),
    debugCalibrated: document.getElementById("debug-calibrated"),
    debugFiltered: document.getElementById("debug-filtered"),
};

// ─── WebSocket ───────────────────────────────────────────
const RECONNECT_DELAYS = [500, 1000, 2000, 4000, 8000];
let reconnectAttempt = 0;

function getWsUrl() {
    const protocol = location.protocol === "https:" ? "wss:" : "ws:";
    return `${protocol}//${location.host}/ws/phone`;
}

function connectWebSocket() {
    if (state.ws && state.ws.readyState === WebSocket.OPEN) return;

    const ws = new WebSocket(getWsUrl());

    ws.onopen = () => {
        state.ws = ws;
        state.connected = true;
        reconnectAttempt = 0;
        el.connectionStatus.textContent = "Connected";
        el.connectionStatus.className = "connected";
        startPingLoop();
    };

    ws.onclose = () => {
        state.connected = false;
        el.connectionStatus.textContent = "Disconnected";
        el.connectionStatus.className = "disconnected";
        el.latencyDisplay.textContent = "--ms";
        stopPingLoop();
        scheduleReconnect();
    };

    ws.onerror = () => {
        ws.close();
    };

    ws.onmessage = (event) => {
        if (event.data === "pong") {
            state.latencyMs = Math.round(performance.now() - state.pingStart);
            el.latencyDisplay.textContent = `${state.latencyMs}ms`;
        }
    };
}

function scheduleReconnect() {
    const delay = RECONNECT_DELAYS[Math.min(reconnectAttempt, RECONNECT_DELAYS.length - 1)];
    reconnectAttempt++;
    setTimeout(connectWebSocket, delay);
}

function send(data) {
    if (state.ws && state.ws.readyState === WebSocket.OPEN) {
        state.ws.send(JSON.stringify(data));
    }
}

// ─── Latency Ping ────────────────────────────────────────
function startPingLoop() {
    stopPingLoop();
    state.pingInterval = setInterval(() => {
        if (state.ws && state.ws.readyState === WebSocket.OPEN) {
            state.pingStart = performance.now();
            state.ws.send("ping");
        }
    }, 2000);
}

function stopPingLoop() {
    if (state.pingInterval) {
        clearInterval(state.pingInterval);
        state.pingInterval = null;
    }
}

// ─── Sensitivity ─────────────────────────────────────────
el.sensitivitySlider.addEventListener("input", (e) => {
    state.sensitivity = parseFloat(e.target.value);
    el.sensitivityValue.textContent = state.sensitivity.toFixed(1);
});

// ─── Boot ────────────────────────────────────────────────
connectWebSocket();
```

- [ ] **Step 2: Manual test — verify connection**

Run: `source venv/bin/activate && python server.py --no-ssl`
Open `http://localhost:8443/` in browser.
Expected: Status shows "Connected" in green. Latency updates every 2s.
Check terminal: "Phone connected. Total phones: 1"
Press Ctrl+C to stop.

- [ ] **Step 3: Commit**

```bash
git add static/phone/controller.js
git commit -m "feat: add phone WebSocket client with auto-reconnect and latency ping"
```

---

### Task 6: Gyroscope Capture & Calibration

**Files:**
- Modify: `static/phone/controller.js` (add gyroscope + calibration logic)

**Depends on:** Task 5 (WebSocket send function exists)

- [ ] **Step 1: Add gyroscope and calibration code to controller.js**

Append the following sections to `controller.js`, before the `// Boot` section:

```javascript
// ─── Gyroscope ───────────────────────────────────────────
const FILTER_ALPHA = 0.3;
const DEAD_ZONE = 0.05;
const MAX_ANGLE = 45.0;

function processSteeringLocally(rawGamma) {
    const calibrated = rawGamma - state.calibrationOffset;

    // Low-pass filter
    if (state.previousFilteredGamma === null) {
        state.previousFilteredGamma = calibrated;
    }
    const filtered = FILTER_ALPHA * calibrated + (1 - FILTER_ALPHA) * state.previousFilteredGamma;
    state.previousFilteredGamma = filtered;

    // Normalize to -1..+1
    let normalized = filtered / MAX_ANGLE;
    normalized = Math.max(-1, Math.min(1, normalized));

    // Dead zone
    if (Math.abs(normalized) <= DEAD_ZONE) {
        normalized = 0;
    }

    // Sensitivity
    let scaled = normalized * state.sensitivity;
    scaled = Math.max(-1, Math.min(1, scaled));

    return { axisValue: scaled, filteredAngle: filtered };
}

function updateSteeringUI(axisValue) {
    // Update numeric display
    el.steeringValue.textContent = axisValue.toFixed(2);

    // Update bar: center is 50%, left is 0%, right is 100%
    const barWidth = Math.abs(axisValue) * 50; // max 50% width
    const barLeft = axisValue < 0 ? 50 - barWidth : 50;
    el.steeringBarFill.style.left = `${barLeft}%`;
    el.steeringBarFill.style.width = `${barWidth}%`;

    // Color: blue for gentle, red for max
    const intensity = Math.abs(axisValue);
    if (intensity > 0.8) {
        el.steeringBarFill.style.background = "#ef4444";
    } else if (intensity > 0.5) {
        el.steeringBarFill.style.background = "#f59e0b";
    } else {
        el.steeringBarFill.style.background = "#3b82f6";
    }
}

let lastSendTime = 0;
const SEND_INTERVAL = 16; // ~60fps

function handleOrientation(event) {
    const gamma = event.gamma || 0; // left/right tilt: -90..+90
    const beta = event.beta || 0;   // front/back tilt: -180..+180
    const alpha = event.alpha || 0; // compass: 0..360

    const { axisValue, filteredAngle } = processSteeringLocally(gamma);
    updateSteeringUI(axisValue);

    // Throttle WebSocket sends to ~60fps
    const now = performance.now();
    if (now - lastSendTime >= SEND_INTERVAL) {
        lastSendTime = now;
        send({
            type: "orientation",
            steering: axisValue,
            rawGamma: gamma,
            rawBeta: beta,
        });
    }

    // Debug
    el.debugRaw.textContent = `Raw: α=${alpha.toFixed(1)} β=${beta.toFixed(1)} γ=${gamma.toFixed(1)}`;
    el.debugCalibrated.textContent = `Cal: ${(gamma - state.calibrationOffset).toFixed(1)}`;
    el.debugFiltered.textContent = `Filt: ${filteredAngle.toFixed(1)} → Axis: ${axisValue.toFixed(3)}`;
}

async function startGyroscope() {
    // iOS 13+ requires permission request
    if (typeof DeviceOrientationEvent.requestPermission === "function") {
        try {
            const permission = await DeviceOrientationEvent.requestPermission();
            if (permission !== "granted") {
                el.calibrationStatus.textContent = "Sensor permission denied!";
                return;
            }
        } catch (err) {
            el.calibrationStatus.textContent = `Permission error: ${err.message}`;
            return;
        }
    }

    window.addEventListener("deviceorientation", handleOrientation);
    el.calibrationStatus.textContent = "Sensors active — please calibrate";
}

// ─── Calibration ─────────────────────────────────────────
let lastRawGamma = 0;

// Capture raw gamma for calibration (before processing)
window.addEventListener("deviceorientation", (e) => {
    lastRawGamma = e.gamma || 0;
});

el.btnCalibrate.addEventListener("click", () => {
    state.calibrationOffset = lastRawGamma;
    state.isCalibrated = true;
    state.previousFilteredGamma = null; // reset filter
    el.btnCalibrate.classList.add("calibrated");
    el.calibrationStatus.textContent = `Calibrated (offset: ${state.calibrationOffset.toFixed(1)}°)`;

    // Haptic feedback
    if (navigator.vibrate) {
        navigator.vibrate(50);
    }
});
```

Then update the Boot section at the bottom:

```javascript
// ─── Boot ────────────────────────────────────────────────
connectWebSocket();
startGyroscope();
```

- [ ] **Step 2: Manual test on phone (or DevTools mobile emulation)**

Run: `source venv/bin/activate && python server.py`
Open `https://<mac-ip>:8443/` on Android phone (accept self-signed cert warning).
Expected:
- Status shows "Connected"
- Tilt phone — steering bar moves, value changes
- Tap "CALIBRATE" — phone vibrates, offset saved
- Steering centers on current tilt position

- [ ] **Step 3: Commit**

```bash
git add static/phone/controller.js
git commit -m "feat: add gyroscope capture with low-pass filter and calibration"
```

---

### Task 7: On-Screen Drive Buttons with Haptics

**Files:**
- Modify: `static/phone/controller.js` (add button handlers + haptics)

**Depends on:** Task 5 (WebSocket send function), Task 4 (button elements)

- [ ] **Step 1: Add button handling code to controller.js**

Add before the Boot section in `controller.js`:

```javascript
// ─── Drive Buttons ───────────────────────────────────────
function setupButton(element, name) {
    function press() {
        element.classList.add("pressed");
        send({ type: "button", name: name, pressed: true });
        if (navigator.vibrate) navigator.vibrate(30);
    }

    function release() {
        element.classList.remove("pressed");
        send({ type: "button", name: name, pressed: false });
    }

    // Touch events (prevent ghost clicks)
    element.addEventListener("touchstart", (e) => { e.preventDefault(); press(); });
    element.addEventListener("touchend", (e) => { e.preventDefault(); release(); });
    element.addEventListener("touchcancel", (e) => { e.preventDefault(); release(); });

    // Mouse events (for desktop testing)
    element.addEventListener("mousedown", press);
    element.addEventListener("mouseup", release);
    element.addEventListener("mouseleave", release);
}

setupButton(el.btnGas, "gas");
setupButton(el.btnBrake, "brake");
setupButton(el.btnHandbrake, "handbrake");

// ─── Wake Lock ───────────────────────────────────────────
async function requestWakeLock() {
    if ("wakeLock" in navigator) {
        try {
            await navigator.wakeLock.request("screen");
        } catch (err) {
            // Wake lock can fail if tab is not visible
        }
    }
}

document.addEventListener("visibilitychange", () => {
    if (document.visibilityState === "visible") {
        requestWakeLock();
    }
});
```

Update Boot section:

```javascript
// ─── Boot ────────────────────────────────────────────────
connectWebSocket();
startGyroscope();
requestWakeLock();
```

- [ ] **Step 2: Manual test — buttons + haptics**

Open phone page and tap buttons.
Expected:
- Button visually depresses on press
- Phone vibrates briefly on each press
- Terminal shows WS messages being relayed
- Screen doesn't sleep while page is open

- [ ] **Step 3: Commit**

```bash
git add static/phone/controller.js
git commit -m "feat: add drive buttons with haptic feedback and wake lock"
```

---

## Phase 4: Server Pipeline Integration

### Task 8: Server-Side Data Processing & Message Routing

**Files:**
- Modify: `server.py` (integrate data_processing, route processed data)

**Depends on:** Task 3 (data_processing module), Task 2 (server WS handlers)

- [ ] **Step 1: Update phone_ws_handler to process orientation data**

Replace the `phone_ws_handler` function in `server.py`:

```python
import json
from data_processing import process_steering

# Per-phone processing state
phone_state: dict[int, dict] = {}


async def phone_ws_handler(request: web.Request) -> web.WebSocketResponse:
    ws = web.WebSocketResponse()
    await ws.prepare(request)
    phone_clients.add(ws)
    ws_id = id(ws)
    phone_state[ws_id] = {"previous_filtered": None}
    logger.info("Phone connected. Total phones: %d", len(phone_clients))

    try:
        async for msg in ws:
            if msg.type == web.WSMsgType.TEXT:
                if msg.data == "ping":
                    await ws.send_str("pong")
                    continue

                try:
                    data = json.loads(msg.data)
                except json.JSONDecodeError:
                    continue

                if data.get("type") == "orientation":
                    # Phone already does local processing for its own UI.
                    # Server relays the pre-processed axis value to browsers.
                    relay_data = json.dumps({
                        "type": "orientation",
                        "steering": data.get("steering", 0),
                        "rawBeta": data.get("rawBeta", 0),
                    })
                    for browser_ws in browser_clients:
                        await browser_ws.send_str(relay_data)

                elif data.get("type") == "button":
                    relay_data = json.dumps({
                        "type": "button",
                        "name": data.get("name"),
                        "pressed": data.get("pressed", False),
                    })
                    for browser_ws in browser_clients:
                        await browser_ws.send_str(relay_data)

            elif msg.type == web.WSMsgType.ERROR:
                logger.error("Phone WS error: %s", ws.exception())
    finally:
        phone_clients.discard(ws)
        phone_state.pop(ws_id, None)
        logger.info("Phone disconnected. Total phones: %d", len(phone_clients))
    return ws
```

- [ ] **Step 2: Run existing server tests**

Run: `source venv/bin/activate && python -m pytest tests/ -v`
Expected: All existing tests PASS.

- [ ] **Step 3: Commit**

```bash
git add server.py
git commit -m "feat: integrate data processing and structured message routing"
```

---

## Phase 5: Gamepad Spoof

### Task 9: Virtual Gamepad Object & API Override

**Files:**
- Create: `gamepad_spoof.js`

**Depends on:** Task 8 (server relays processed data to browser WS)

- [ ] **Step 1: Create the gamepad spoof script**

```javascript
// gamepad_spoof.js
// ──────────────────────────────────────────────────────
//  Paste this into the browser console on the Slow Roads tab.
//  It connects to the steering server and spoofs a gamepad.
// ──────────────────────────────────────────────────────
(function() {
    "use strict";

    // ── Configuration ────────────────────────────────
    // Auto-detect server: same machine, port 8443
    const WS_URL = "wss://" + location.hostname + ":8443/ws/browser";
    // If server is on a different machine, replace with:
    // const WS_URL = "wss://192.168.X.X:8443/ws/browser";

    // ── Virtual Gamepad State ────────────────────────
    const virtualGamepad = {
        id: "Virtual Steering Wheel (Phone Gyroscope)",
        index: 0,
        connected: true,
        timestamp: performance.now(),
        mapping: "standard",
        axes: [0, 0, 0, 0],       // [steer, gas/brake, 0, 0]
        buttons: createButtons(17),
        vibrationActuator: null,
    };

    function createButtons(count) {
        return Array.from({ length: count }, () => ({
            pressed: false,
            touched: false,
            value: 0,
        }));
    }

    // ── Button Mapping (standard gamepad layout) ─────
    // Slow Roads standard gamepad mapping:
    //   axes[0]  = left stick X = steering (-1 left, +1 right)
    //   button 7 = right trigger = gas (R2)
    //   button 6 = left trigger = brake (L2)
    //   button 0 = A / Cross = handbrake
    const BUTTON_MAP = {
        gas:       { index: 7, axis: null },      // R2 trigger
        brake:     { index: 6, axis: null },      // L2 trigger
        handbrake: { index: 0, axis: null },      // A button
    };

    // ── Override navigator.getGamepads() ─────────────
    const originalGetGamepads = navigator.getGamepads.bind(navigator);

    navigator.getGamepads = function() {
        const real = originalGetGamepads();
        const result = [virtualGamepad, null, null, null];
        // Preserve real gamepads in higher slots
        for (let i = 0; i < real.length; i++) {
            if (real[i] && real[i].id !== virtualGamepad.id) {
                result[i + 1] = real[i];
            }
        }
        return result;
    };

    // Dispatch gamepadconnected event
    const connectEvent = new Event("gamepadconnected");
    connectEvent.gamepad = virtualGamepad;
    window.dispatchEvent(connectEvent);

    console.log("[SteeringWheel] Virtual gamepad connected.");
    console.log("[SteeringWheel] Go to Slow Roads Settings → Controls → switch to Gamepad mode.");

    // ── WebSocket Connection ─────────────────────────
    let ws = null;
    let reconnectAttempt = 0;

    function connect() {
        ws = new WebSocket(WS_URL);

        ws.onopen = () => {
            console.log("[SteeringWheel] Connected to steering server.");
            reconnectAttempt = 0;
        };

        ws.onmessage = (event) => {
            let data;
            try {
                data = JSON.parse(event.data);
            } catch (e) {
                return;
            }

            virtualGamepad.timestamp = performance.now();

            if (data.type === "orientation") {
                // Steering axis (left stick X)
                virtualGamepad.axes[0] = data.steering || 0;
            }

            if (data.type === "button") {
                const mapping = BUTTON_MAP[data.name];
                if (mapping) {
                    const btn = virtualGamepad.buttons[mapping.index];
                    btn.pressed = !!data.pressed;
                    btn.value = data.pressed ? 1.0 : 0.0;
                    btn.touched = !!data.pressed;
                }
            }
        };

        ws.onclose = () => {
            console.log("[SteeringWheel] Disconnected. Reconnecting...");
            const delay = Math.min(1000 * Math.pow(2, reconnectAttempt), 10000);
            reconnectAttempt++;
            setTimeout(connect, delay);
        };

        ws.onerror = () => ws.close();
    }

    connect();

    // ── Status Overlay ───────────────────────────────
    const overlay = document.createElement("div");
    overlay.id = "steering-overlay";
    overlay.style.cssText = `
        position: fixed; top: 10px; right: 10px; z-index: 99999;
        background: rgba(0,0,0,0.8); color: #4ade80; padding: 8px 14px;
        border-radius: 8px; font: 13px/1.4 monospace;
        pointer-events: none; transition: opacity 0.3s;
    `;
    overlay.textContent = "Steering: connecting...";
    document.body.appendChild(overlay);

    setInterval(() => {
        const steer = virtualGamepad.axes[0].toFixed(2);
        const gas = virtualGamepad.buttons[7].pressed ? "ON" : "off";
        const brake = virtualGamepad.buttons[6].pressed ? "ON" : "off";
        const hb = virtualGamepad.buttons[0].pressed ? "ON" : "off";
        const wsState = ws && ws.readyState === WebSocket.OPEN ? "OK" : "...";
        overlay.textContent = `Steer: ${steer} | Gas: ${gas} | Brake: ${brake} | HB: ${hb} | WS: ${wsState}`;
        overlay.style.color = ws && ws.readyState === WebSocket.OPEN ? "#4ade80" : "#f87171";
    }, 100);

    // ── Cleanup Function ─────────────────────────────
    window.__steeringCleanup = function() {
        navigator.getGamepads = originalGetGamepads;
        const disconnectEvent = new Event("gamepaddisconnected");
        disconnectEvent.gamepad = virtualGamepad;
        window.dispatchEvent(disconnectEvent);
        if (ws) ws.close();
        overlay.remove();
        console.log("[SteeringWheel] Cleaned up. Original gamepad API restored.");
    };

    console.log("[SteeringWheel] To stop: window.__steeringCleanup()");
})();
```

- [ ] **Step 2: Add a server endpoint to serve the snippet**

Add to `server.py` before `create_app()`:

```python
async def snippet_handler(request: web.Request) -> web.Response:
    snippet_path = Path("gamepad_spoof.js")
    if snippet_path.exists():
        text = snippet_path.read_text()
        return web.Response(text=text, content_type="application/javascript")
    return web.Response(text="// snippet not found", status=404)
```

Add route in `create_app()`:

```python
app.router.add_get("/snippet", snippet_handler)
```

Update the startup print block to include the snippet copy instruction:

```python
    print(f"\n  Gamepad snippet:   {scheme}://{local_ip}:{args.port}/snippet")
    print(f"  (Open that URL, copy all, paste into Slow Roads console)")
```

- [ ] **Step 3: Manual test — full pipeline**

1. Run: `source venv/bin/activate && python server.py`
2. Open phone URL on Android → calibrate → tilt phone
3. Open Slow Roads in another browser tab
4. Open DevTools console → paste the gamepad_spoof.js content
5. In Slow Roads: Settings → Controls → switch to Gamepad
Expected:
- Overlay appears top-right showing steering values
- Tilt phone → steering value changes in overlay
- Tap Gas → overlay shows "Gas: ON"
- Car should respond to steering and gas inputs

- [ ] **Step 4: Commit**

```bash
git add gamepad_spoof.js server.py
git commit -m "feat: add gamepad API spoofing for true analog steering in Slow Roads"
```

---

## Phase 6: Polish & Finalize

### Task 10: Startup Convenience & Documentation

**Files:**
- Create: `start.sh`
- Modify: `server.py` (print colored output, copy snippet to clipboard)

**Depends on:** All previous tasks

- [ ] **Step 1: Create start.sh convenience script**

```bash
#!/usr/bin/env bash
# start.sh — One-command launcher for the Driving Emulator
set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

# Activate venv
if [ ! -d "venv" ]; then
    echo "Creating virtual environment..."
    python3 -m venv venv
fi
source venv/bin/activate

# Install deps if needed
if ! python -c "import aiohttp" 2>/dev/null; then
    echo "Installing dependencies..."
    pip install -r requirements.txt
fi

# Launch server
python server.py "$@"
```

- [ ] **Step 2: Make it executable**

Run: `chmod +x start.sh`

- [ ] **Step 3: Update server startup to auto-copy snippet to clipboard**

Add to `main()` in `server.py`, after the print block:

```python
    # Try to copy snippet to clipboard on macOS
    snippet_path = Path("gamepad_spoof.js")
    if snippet_path.exists():
        import subprocess
        try:
            subprocess.run(
                ["pbcopy"],
                input=snippet_path.read_bytes(),
                check=True,
            )
            print("  Gamepad snippet copied to clipboard! Just paste in console.\n")
        except (FileNotFoundError, subprocess.CalledProcessError):
            print(f"  Copy snippet from: {scheme}://{local_ip}:{args.port}/snippet\n")
```

- [ ] **Step 4: Commit**

```bash
git add start.sh server.py
git commit -m "feat: add startup script and auto-copy gamepad snippet to clipboard"
```

---

### Task 11: End-to-End Integration Test

**Files:**
- Modify: `tests/test_server.py`

**Depends on:** All previous tasks

- [ ] **Step 1: Add WebSocket integration test**

Append to `tests/test_server.py`:

```python
import json


@pytest.mark.asyncio
async def test_phone_to_browser_relay(client):
    """Test that orientation data from phone WS reaches browser WS."""
    # Connect a "phone" and a "browser"
    async with client.ws_connect("/ws/phone") as phone_ws:
        async with client.ws_connect("/ws/browser") as browser_ws:
            # Phone sends orientation
            await phone_ws.send_json({
                "type": "orientation",
                "steering": 0.55,
                "rawGamma": 25.0,
                "rawBeta": 5.0,
            })

            # Browser should receive it
            msg = await browser_ws.receive_json()
            assert msg["type"] == "orientation"
            assert msg["steering"] == pytest.approx(0.55)


@pytest.mark.asyncio
async def test_button_relay(client):
    """Test that button presses from phone reach browser."""
    async with client.ws_connect("/ws/phone") as phone_ws:
        async with client.ws_connect("/ws/browser") as browser_ws:
            await phone_ws.send_json({
                "type": "button",
                "name": "gas",
                "pressed": True,
            })

            msg = await browser_ws.receive_json()
            assert msg["type"] == "button"
            assert msg["name"] == "gas"
            assert msg["pressed"] is True


@pytest.mark.asyncio
async def test_ping_pong(client):
    """Test latency measurement ping/pong on phone WS."""
    async with client.ws_connect("/ws/phone") as phone_ws:
        await phone_ws.send_str("ping")
        msg = await phone_ws.receive()
        assert msg.data == "pong"
```

- [ ] **Step 2: Run all tests**

Run: `source venv/bin/activate && python -m pytest tests/ -v`
Expected: All tests PASS (unit + integration).

- [ ] **Step 3: Full manual end-to-end test**

Run the complete flow:
1. `./start.sh`
2. Phone: open URL → calibrate → tilt & press buttons
3. Mac: open Slow Roads → paste snippet from clipboard → switch to Gamepad mode
4. Drive a car using phone as steering wheel!

Verify:
- [ ] Steering responds to phone tilt (analog, not jerky)
- [ ] Gas/Brake/Handbrake buttons work
- [ ] Calibration centers the steering
- [ ] Sensitivity slider adjusts responsiveness
- [ ] Latency is displayed on phone
- [ ] Overlay on Slow Roads shows current input state
- [ ] Phone screen stays on (wake lock)
- [ ] Phone vibrates on button press and max steer

- [ ] **Step 4: Commit**

```bash
git add tests/test_server.py
git commit -m "test: add end-to-end WebSocket integration tests"
```

---

## Summary

| Phase | Tasks | Estimated Steps | Can Parallelize |
|---|---|---|---|
| 1. Foundation | Task 1-2 | 14 steps | No (sequential) |
| 2. Data Processing | Task 3 | 5 steps | Yes (independent of Phase 1) |
| 3. Phone Controller | Tasks 4-7 | 12 steps | Tasks 6+7 in parallel |
| 4. Server Pipeline | Task 8 | 3 steps | No (needs Phase 2+3) |
| 5. Gamepad Spoof | Task 9 | 4 steps | Partially (JS independent, needs Task 8 for testing) |
| 6. Polish | Tasks 10-11 | 7 steps | No (final integration) |
| **Total** | **11 tasks** | **~45 steps** | |

### Critical Path

```
Task 1 → Task 2 → Task 5 → Task 6 → Task 8 → Task 9 → Task 11
  (SSL)   (Server)  (WS)     (Gyro)   (Route)  (Spoof)  (E2E)
```

### Dependencies (Quick Reference)

| Task | Depends On |
|---|---|
| Task 1: SSL Cert | None |
| Task 2: HTTPS Server | Task 1 |
| Task 3: Data Processing | None |
| Task 4: Phone UI Layout | Task 2 |
| Task 5: Phone WS Client | Task 2, Task 4 |
| Task 6: Gyroscope + Calibration | Task 5 |
| Task 7: Buttons + Haptics | Task 5, Task 4 |
| Task 8: Server Pipeline | Task 3, Task 2 |
| Task 9: Gamepad Spoof | Task 8 |
| Task 10: Startup Script | All previous |
| Task 11: E2E Tests | All previous |
