# SteerWheel Android TV + Phone APK — Design Spec

## Goal

Build a standalone system where an Android phone acts as a gyroscope-based steering wheel for browser driving games running on an Android TV — no laptop required. Two native Kotlin APKs communicate over WiFi via WebSocket.

## Architecture

```
Phone APK (Kotlin)                    TV APK (Kotlin)
├── SensorManager (gyro + accel)      ├── Ktor WebSocket server (:8443)
├── Signal processing pipeline        ├── WebView (loads game URL)
├── OkHttp WebSocket client           ├── Auto-injects gamepad_spoof.js
├── mDNS discovery (find TV)          ├── mDNS advertiser (_steerwheel._tcp)
├── Jetpack Compose UI (landscape)    ├── Compose for TV home screen
├── URL input → sends to TV           ├── Self-signed SSL cert
├── Haptics + screen wake lock        └── Status overlay on game
└── Calibration + sensitivity
```

### Data Flow

```
Phone gyro (60Hz)
  → low-pass filter (alpha=0.08)
  → calibration offset
  → normalize to -1..+1 (max angle 80°)
  → dead zone (6%)
  → progressive curve (exponent from sensitivity)
  → JSON: {"type":"orientation","steering":0.35}
  → WSS over WiFi
  → TV Ktor server
  → webView.evaluateJavascript("__updateSteerWheel({steering:0.35})")
  → Injected JS updates virtual gamepad axes[0]
  → Game reads navigator.getGamepads() → analog steering
```

### Connection Flow

```
1. TV APK starts → starts Ktor server → advertises "_steerwheel._tcp" via mDNS
2. Phone APK starts → discovers "_steerwheel._tcp" via NSD → gets TV IP + port
3. Phone connects WSS to TV
4. TV shows "Phone connected" on home screen
5. User types game URL on phone → sends {"type":"url","url":"https://slowroads.io"}
6. TV loads URL in WebView → injects gamepad spoof JS on page load
7. User taps CALIBRATE on phone → starts driving
```

---

## Phone APK

### Module: `sensor` — Gyroscope + Accelerometer

- Register `SensorManager` listeners for `TYPE_GYROSCOPE` and `TYPE_ACCELEROMETER`
- Sampling rate: `SENSOR_DELAY_GAME` (~60Hz)
- Calculate tilt angles from accelerometer:
  - `gamma = atan2(ax, sqrt(ay^2 + az^2)) * (180/PI)` (left/right tilt — steering)
  - `beta = atan2(ay, sqrt(ax^2 + az^2)) * (180/PI)` (forward/back tilt)
- In landscape: accelerometer X-axis is the steering axis
- Unregister listeners in `onPause()`, re-register in `onResume()`

### Module: `processing` — Signal Processing Pipeline

Port from existing JavaScript implementation:

- `lowPassFilter(current, previous, alpha=0.08)` — exponential moving average
- `applyDeadZone(value, threshold=0.06)` — zero out small values
- `normalizeAxis(angle, maxAngle=80.0)` — map degrees to -1..+1
- `applyProgressiveCurve(value, exponent)` — `sign(v) * |v|^exp`
- `processSteering(rawAngle, calibrationOffset, sensitivity, previousFiltered)` — full pipeline

Sensitivity controls curve exponent:
- `effectiveExponent = 4.0 - ((sensitivity - 0.05) / 1.95) * 3.0` (maps 0.05..2.0 to 4.0..1.0)
- Full tilt always reaches full lock regardless of sensitivity

### Module: `network` — WebSocket Client + mDNS Discovery

**mDNS Discovery (NSD):**
- Service type: `_steerwheel._tcp.`
- Use `NsdManager.discoverServices()` to find TV on local network
- On resolve: get TV IP address and port
- Auto-connect when found
- Re-discover if connection lost

**WebSocket Client (OkHttp):**
- Connect to `wss://<tv-ip>:8443/ws/phone`
- Trust self-signed cert: custom `TrustManager` that accepts all certs (local network only)
- Send messages:
  - `{"type":"orientation","steering":<float>,"rawBeta":<float>}` at 60Hz
  - `{"type":"button","name":"gas"|"brake"|"handbrake","pressed":<bool>}`
  - `{"type":"url","url":"<game-url>"}` when user enters a URL
  - `"ping"` every 2s for latency measurement
- Receive: `"pong"` for latency calculation
- Auto-reconnect with exponential backoff: 500ms, 1s, 2s, 4s, 8s

### Module: `ui` — Jetpack Compose (Landscape)

**Activity configuration:**
- `screenOrientation="landscape"` in AndroidManifest
- `FLAG_KEEP_SCREEN_ON` to prevent sleep

**Layout (same as current web UI):**
```
┌─────────┬──────────────────────┬──────────┐
│         │   ┌────────────┐     │          │
│  [GAS]  │   │  Steering  │     │          │
│         │   │   Wheel    │     │  [HB]    │
│         │   │   Visual   │     │          │
│ [BRAKE] │   └────────────┘     │          │
│         │  0.00  ═══════════   │          │
│         │  [CALIBRATE]         │          │
│         │  Sens [━━━━━━━━━━]   │          │
│         │  URL: [____________] │          │
├─────────┴──────────────────────┴──────────┤
│  Status: Connected | 3ms | Sensors OK     │
└───────────────────────────────────────────┘
```

**Components:**
- `SteeringWheel` — rotating wheel visual (Canvas or `graphicsLayer { rotationZ }`)
- `DriveButton` — gas/brake/handbrake with touch feedback
- `CalibrationButton` — sets current tilt as neutral
- `SensitivitySlider` — range 0.05 to 2.0
- `UrlInputField` — text field to enter game URL, send button
- `StatusBar` — connection state, latency, sensor status
- `SteeringBar` — horizontal bar showing steering position

**Haptics:**
- `VibrationEffect.createOneShot(30)` on button press
- `VibrationEffect.createOneShot(50)` on calibration

---

## TV APK

### Module: `server` — Ktor Embedded WebSocket Server

**HTTP server (Ktor):**
- Listen on `0.0.0.0:8443` with self-signed SSL
- WebSocket endpoint: `/ws/phone`
  - Receive orientation + button JSON from phone
  - Receive URL commands from phone
  - Handle `"ping"` → respond `"pong"`
- Generate self-signed cert on first launch using `java.security.KeyPairGenerator`
- Store cert in app's internal storage

**Message handling:**
- `orientation` → call `webView.evaluateJavascript("__updateSteerWheel(${json})")`
- `button` → call `webView.evaluateJavascript("__updateSteerWheelButton(${json})")`
- `url` → load URL in WebView on main thread

### Module: `discovery` — mDNS Service Advertiser

- Register NSD service:
  - Name: `SteerWheel`
  - Type: `_steerwheel._tcp.`
  - Port: `8443`
- Start advertising when server is ready
- Stop advertising on app destroy

### Module: `webview` — Game Display + JS Injection

**WebView configuration:**
- `settings.javaScriptEnabled = true`
- `settings.domStorageEnabled = true` (games need localStorage)
- `settings.mediaPlaybackRequiresUserGesture = false`
- `settings.useWideViewPort = true`
- `settings.loadWithOverviewMode = true`
- Hardware acceleration enabled
- Mixed content allowed (some games load HTTP resources)

**Gamepad spoof injection:**
- On `onPageFinished()` callback, inject `gamepad_spoof.js` content via `evaluateJavascript()`
- The injected JS exposes two global functions:
  - `__updateSteerWheel({steering})` — updates virtual gamepad axes[0]
  - `__updateSteerWheelButton({name, pressed})` — updates virtual gamepad buttons
- No WebSocket in the injected JS (data comes via `evaluateJavascript` bridge)

**Simplified gamepad_spoof_tv.js** (injected into WebView):
```javascript
(function() {
    const gp = {
        id: "SteerWheel Virtual Controller",
        index: 0, connected: true, timestamp: performance.now(),
        mapping: "standard", axes: [0,0,0,0],
        buttons: Array.from({length:17}, () => ({pressed:false,touched:false,value:0})),
        vibrationActuator: null
    };
    const BMAP = {gas:7, brake:6, handbrake:0};
    const orig = navigator.getGamepads.bind(navigator);
    navigator.getGamepads = () => [gp, null, null, null];
    window.dispatchEvent(Object.assign(new Event("gamepadconnected"), {gamepad: gp}));

    window.__updateSteerWheel = (d) => { gp.axes[0] = d.steering || 0; gp.timestamp = performance.now(); };
    window.__updateSteerWheelButton = (d) => {
        const i = BMAP[d.name]; if (i === undefined) return;
        gp.buttons[i].pressed = !!d.pressed;
        gp.buttons[i].value = d.pressed ? 1 : 0;
        gp.timestamp = performance.now();
    };
})();
```

### Module: `ui` — Compose for TV

**Home Screen:**
- Large text: "SteerWheel"
- Connection status: "Waiting for phone..." → "Phone connected!"
- Instructions: "Open SteerWheel app on your phone"
- Navigate with TV remote D-pad

**Game Screen:**
- WebView fills entire screen
- Small semi-transparent overlay (top-right): steering value, connection status
- Back button (TV remote) → return to home screen

---

## Project Structure

```
android/
├── phone-app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/steerwheel/phone/
│       │   ├── MainActivity.kt
│       │   ├── sensor/
│       │   │   └── SensorController.kt
│       │   ├── processing/
│       │   │   └── SteeringProcessor.kt
│       │   ├── network/
│       │   │   ├── WebSocketClient.kt
│       │   │   └── ServiceDiscovery.kt
│       │   └── ui/
│       │       ├── ControllerScreen.kt
│       │       ├── components/
│       │       │   ├── SteeringWheel.kt
│       │       │   ├── DriveButton.kt
│       │       │   ├── SensitivitySlider.kt
│       │       │   └── StatusBar.kt
│       │       └── theme/
│       │           └── Theme.kt
│       └── res/
│           └── values/strings.xml
│
├── tv-app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── assets/
│       │   └── gamepad_spoof_tv.js
│       ├── java/com/steerwheel/tv/
│       │   ├── MainActivity.kt
│       │   ├── server/
│       │   │   ├── WebSocketServer.kt
│       │   │   └── CertificateManager.kt
│       │   ├── discovery/
│       │   │   └── ServiceAdvertiser.kt
│       │   ├── webview/
│       │   │   └── GameWebView.kt
│       │   └── ui/
│       │       ├── HomeScreen.kt
│       │       ├── GameScreen.kt
│       │       └── theme/
│       │           └── Theme.kt
│       └── res/
│           └── values/strings.xml
│
├── shared/
│   ├── build.gradle.kts
│   └── src/main/java/com/steerwheel/shared/
│       ├── SteeringProcessor.kt
│       ├── MessageProtocol.kt
│       └── Constants.kt
│
├── build.gradle.kts (root)
├── settings.gradle.kts
└── gradle.properties
```

**Shared module** contains code used by both apps:
- `SteeringProcessor.kt` — signal processing (filter, curve, dead zone)
- `MessageProtocol.kt` — JSON message types and serialization
- `Constants.kt` — service name, port, protocol version

---

## Key Technical Decisions

| Decision | Choice | Reason |
|---|---|---|
| Language | Kotlin | Modern Android standard, coroutines for async |
| UI framework | Jetpack Compose | Modern, less boilerplate, good for custom UI (steering wheel) |
| WebSocket | OkHttp (phone), Ktor (TV) | OkHttp is lightweight client. Ktor is lightweight server that runs embedded |
| Discovery | Android NSD (mDNS) | Built-in, no extra dependency. Works on local WiFi |
| TV game display | WebView | Only way to run browser games on Android TV |
| JS injection | evaluateJavascript() | More reliable than WebSocket bridge, lower latency |
| SSL | Self-signed (java.security) | Local network only, no need for real cert |
| Build | Gradle multi-module | Shared code between phone + TV, single project |
| Min SDK | 21 (Lollipop) | Covers 99%+ of Android devices |
| Serialization | kotlinx.serialization | Type-safe JSON, works with shared module |

---

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| WebGL performance on Smart TV | Game may lag or not render | Test early. Provide FPS counter. User can lower game quality settings |
| WebView version on TV | Old WebView may not support Gamepad API | Check WebView version at startup. Prompt user to update Android System WebView |
| Some games block gamepad spoofing | Specific games may detect the override | Test with multiple games. Provide keyboard fallback mode |
| WiFi latency on some routers | Steering feels delayed | Show latency indicator. Recommend 5GHz WiFi |
| TV remote navigation is clunky | Hard to navigate app | Minimize screens. Auto-flow: connect → load → play |

---

## MVP Scope

### In MVP
- Phone: native sensor steering, buttons, calibration, sensitivity
- Phone: mDNS auto-discovery of TV
- Phone: send game URL to TV
- TV: embedded WS server with SSL
- TV: WebView loads game, auto-injects gamepad JS
- TV: mDNS service advertising
- TV: home screen with connection status
- TV: status overlay during gameplay

### Not in MVP
- Recent/favorite games list
- TV settings screen
- Multiple phone support (multiplayer)
- Custom per-game button mapping
- Play Store distribution
- Keyboard fallback mode
- Voice URL input
