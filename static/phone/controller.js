"use strict";

// --- State ---
const state = {
    ws: null,
    connected: false,
    calibrationOffset: 0,
    isCalibrated: false,
    sensitivity: 0.55,
    previousFilteredGamma: null,
    latencyMs: null,
    pingInterval: null,
    pingStart: null,
};

// --- DOM Elements ---
const el = {
    connectionStatus: document.getElementById("connection-status"),
    latencyDisplay: document.getElementById("latency-display"),
    steeringBarFill: document.getElementById("steering-bar-fill"),
    steeringValue: document.getElementById("steering-value"),
    steeringWheel: document.getElementById("steering-wheel"),
    wheelIndicator: document.getElementById("wheel-indicator"),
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

// --- Landscape Lock ---
async function enterLandscapeMode() {
    try {
        await document.documentElement.requestFullscreen();
    } catch (e) { /* fullscreen optional */ }
    try {
        await screen.orientation.lock("landscape");
    } catch (e) { /* orientation lock optional */ }
}

function isLandscape() {
    return window.innerWidth > window.innerHeight;
}

// --- WebSocket ---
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

// --- Latency Ping ---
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

// --- Sensitivity ---
el.sensitivitySlider.addEventListener("input", (e) => {
    state.sensitivity = parseFloat(e.target.value);
    el.sensitivityValue.textContent = state.sensitivity.toFixed(2);
});

// --- Gyroscope ---
// Road car feel (Swift Dzire style): smooth power steering, forgiving, comfort-oriented
const FILTER_ALPHA = 0.08;        // Heavy smoothing — mimics hydraulic power steering damping
const DEAD_ZONE = 0.06;           // Wider dead zone — road cars have play/slack near center
const MAX_ANGLE = 80.0;           // Need more tilt for full lock — like a real road car's wide steering ratio
const STEERING_EXPONENT = 1.6;    // Mild curve — road cars are fairly linear, not as aggressive as sports cars

function applyProgressiveCurve(value, exponent) {
    // Preserve sign, apply power curve to magnitude
    // input 0.1 → output 0.01 (very gentle near center)
    // input 0.5 → output 0.25 (moderate)
    // input 1.0 → output 1.0 (full lock)
    return Math.sign(value) * Math.pow(Math.abs(value), exponent);
}

function processSteeringLocally(rawAngle) {
    const calibrated = rawAngle - state.calibrationOffset;

    if (state.previousFilteredGamma === null) {
        state.previousFilteredGamma = calibrated;
    }
    const filtered = FILTER_ALPHA * calibrated + (1 - FILTER_ALPHA) * state.previousFilteredGamma;
    state.previousFilteredGamma = filtered;

    // Normalize to -1..+1 range
    let normalized = filtered / MAX_ANGLE;
    normalized = Math.max(-1, Math.min(1, normalized));

    // Dead zone
    if (Math.abs(normalized) <= DEAD_ZONE) {
        normalized = 0;
    }

    // Sensitivity controls the curve exponent, NOT the output cap
    // Low sensitivity (0.05) → high exponent (4.0) = very gentle near center
    // High sensitivity (2.0) → low exponent (1.0) = linear, very responsive
    // Full tilt ALWAYS reaches full lock regardless of sensitivity
    const t = (state.sensitivity - 0.05) / (2.0 - 0.05);
    const effectiveExponent = 4.0 - t * 3.0; // maps to 4.0 → 1.0

    let curved = applyProgressiveCurve(normalized, effectiveExponent);
    curved = Math.max(-1, Math.min(1, curved));

    return { axisValue: curved, filteredAngle: filtered };
}

function updateSteeringUI(axisValue) {
    el.steeringValue.textContent = axisValue.toFixed(2);

    // Steering bar
    const barWidth = Math.abs(axisValue) * 50;
    const barLeft = axisValue < 0 ? 50 - barWidth : 50;
    el.steeringBarFill.style.left = `${barLeft}%`;
    el.steeringBarFill.style.width = `${barWidth}%`;

    // Wheel indicator rotation (max ±90 degrees visual)
    const rotDeg = axisValue * 90;
    el.wheelIndicator.style.transform = `rotate(${rotDeg}deg)`;

    // Color coding: bar + wheel border
    const intensity = Math.abs(axisValue);
    let color, cls;
    if (intensity > 0.8) {
        color = "#ef4444"; cls = "hard";
    } else if (intensity > 0.5) {
        color = "#f59e0b"; cls = "medium";
    } else {
        color = "#3b82f6"; cls = "gentle";
    }
    el.steeringBarFill.style.background = color;
    el.steeringWheel.className = cls;
}

let lastSendTime = 0;
const SEND_INTERVAL = 16;
let orientationEventCount = 0;
let sensorMethod = "none";

function handleOrientationData(gamma, beta, alpha) {
    try {
        orientationEventCount++;

        // CRITICAL: In landscape, beta is the steering axis (left/right tilt)
        // In portrait, gamma is the steering axis
        const steerAngle = isLandscape() ? beta : gamma;

        const { axisValue, filteredAngle } = processSteeringLocally(steerAngle);
        updateSteeringUI(axisValue);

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

        lastRawGamma = steerAngle;
        const mode = isLandscape() ? "LAND" : "PORT";
        el.debugRaw.textContent = `#${orientationEventCount} [${sensorMethod}/${mode}] steer=${steerAngle.toFixed(1)} g=${gamma.toFixed(1)} b=${beta.toFixed(1)}`;
        el.debugCalibrated.textContent = `Cal: ${(steerAngle - state.calibrationOffset).toFixed(1)}`;
        el.debugFiltered.textContent = `Filt: ${filteredAngle.toFixed(1)} -> Axis: ${axisValue.toFixed(3)}`;
    } catch (err) {
        el.debugRaw.textContent = `ERROR: ${err.message}`;
    }
}

// --- Sensor Strategy: try multiple approaches ---

// Strategy 1: DeviceOrientationEvent (classic API)
function tryDeviceOrientation() {
    return new Promise((resolve) => {
        let received = 0;
        function testHandler(event) {
            received++;
            if (received >= 3) {
                // Continuous events confirmed — use this API
                window.removeEventListener("deviceorientation", testHandler);
                sensorMethod = "DeviceOrientation";
                window.addEventListener("deviceorientation", (e) => {
                    handleOrientationData(e.gamma || 0, e.beta || 0, e.alpha || 0);
                });
                resolve(true);
            }
        }
        window.addEventListener("deviceorientation", testHandler);

        // If we don't get 3 events in 2 seconds, this API isn't working
        setTimeout(() => {
            window.removeEventListener("deviceorientation", testHandler);
            if (received < 3) resolve(false);
        }, 2000);
    });
}

// Strategy 2: Generic Sensor API (Gyroscope + Accelerometer)
function tryGenericSensor() {
    return new Promise(async (resolve) => {
        if (!("Gyroscope" in window)) {
            el.debugCalibrated.textContent = "Gyroscope API: not available";
            resolve(false);
            return;
        }

        try {
            // Check permissions
            const perms = await Promise.all([
                navigator.permissions.query({ name: "gyroscope" }),
                navigator.permissions.query({ name: "accelerometer" }),
            ]);
            el.debugCalibrated.textContent = `Perms: gyro=${perms[0].state} accel=${perms[1].state}`;

            if (perms.some(p => p.state === "denied")) {
                resolve(false);
                return;
            }

            const gyro = new Gyroscope({ frequency: 60 });
            const accel = new Accelerometer({ frequency: 60 });

            let gx = 0, gy = 0, gz = 0;
            let ax = 0, ay = 0, az = 0;

            accel.addEventListener("reading", () => {
                ax = accel.x; ay = accel.y; az = accel.z;
            });

            gyro.addEventListener("reading", () => {
                gx = gyro.x; gy = gyro.y; gz = gyro.z;

                // Convert accelerometer readings to tilt angles (degrees)
                // gamma = left/right tilt = atan2(ax, az) * 180/PI
                // beta = front/back tilt = atan2(ay, az) * 180/PI
                const gamma = Math.atan2(ax, Math.sqrt(ay * ay + az * az)) * (180 / Math.PI);
                const beta = Math.atan2(ay, Math.sqrt(ax * ax + az * az)) * (180 / Math.PI);

                handleOrientationData(gamma, beta, 0);
            });

            gyro.addEventListener("error", (e) => {
                el.debugRaw.textContent = `Gyro error: ${e.error.message}`;
                resolve(false);
            });

            accel.start();
            gyro.start();
            sensorMethod = "GenericSensor";

            // Verify we get data
            setTimeout(() => {
                if (orientationEventCount > 0) {
                    resolve(true);
                } else {
                    gyro.stop();
                    accel.stop();
                    resolve(false);
                }
            }, 1500);
        } catch (err) {
            el.debugCalibrated.textContent = `Sensor error: ${err.message}`;
            resolve(false);
        }
    });
}

// Strategy 3: DeviceMotionEvent fallback
function tryDeviceMotion() {
    return new Promise((resolve) => {
        if (!("DeviceMotionEvent" in window)) {
            resolve(false);
            return;
        }

        let received = 0;
        function testHandler(event) {
            received++;
            if (received >= 3) {
                window.removeEventListener("devicemotion", testHandler);
                sensorMethod = "DeviceMotion";
                window.addEventListener("devicemotion", (e) => {
                    const ag = e.accelerationIncludingGravity;
                    if (!ag) return;
                    const gamma = Math.atan2(ag.x, Math.sqrt(ag.y * ag.y + ag.z * ag.z)) * (180 / Math.PI);
                    const beta = Math.atan2(ag.y, Math.sqrt(ag.x * ag.x + ag.z * ag.z)) * (180 / Math.PI);
                    handleOrientationData(gamma, beta, 0);
                });
                resolve(true);
            }
        }
        window.addEventListener("devicemotion", testHandler);
        setTimeout(() => {
            window.removeEventListener("devicemotion", testHandler);
            if (received < 3) resolve(false);
        }, 2000);
    });
}

// --- Sensor Initialization (called on user gesture) ---
let sensorsStarted = false;

async function startSensors() {
    if (sensorsStarted) return;
    sensorsStarted = true;

    // Try to lock to landscape + fullscreen
    await enterLandscapeMode();

    el.calibrationStatus.textContent = "Starting sensors...";
    el.debugRaw.textContent = `Secure: ${window.isSecureContext} | DevOrientation: ${"DeviceOrientationEvent" in window} | Gyroscope: ${"Gyroscope" in window}`;

    // iOS permission request (must be in user gesture handler)
    if (typeof DeviceOrientationEvent?.requestPermission === "function") {
        try {
            const perm = await DeviceOrientationEvent.requestPermission();
            if (perm !== "granted") {
                el.calibrationStatus.textContent = "Sensor permission denied!";
                return;
            }
        } catch (err) {
            el.calibrationStatus.textContent = `Permission error: ${err.message}`;
        }
    }

    // Try strategies in order
    el.calibrationStatus.textContent = "Trying DeviceOrientation...";
    if (await tryDeviceOrientation()) {
        el.calibrationStatus.textContent = `Sensors OK [DeviceOrientation] — tilt to steer!`;
        return;
    }

    orientationEventCount = 0;
    el.calibrationStatus.textContent = "Trying Generic Sensor API...";
    if (await tryGenericSensor()) {
        el.calibrationStatus.textContent = `Sensors OK [GenericSensor] — tilt to steer!`;
        return;
    }

    orientationEventCount = 0;
    el.calibrationStatus.textContent = "Trying DeviceMotion...";
    if (await tryDeviceMotion()) {
        el.calibrationStatus.textContent = `Sensors OK [DeviceMotion] — tilt to steer!`;
        return;
    }

    // All failed
    el.calibrationStatus.textContent = "All sensor methods failed! Check Chrome > Settings > Site Settings > Motion sensors";
    el.debugFiltered.textContent = "Also try: chrome://flags/#enable-generic-sensor-extra-classes";
}

// --- Calibration (also triggers sensor start on first tap) ---
let lastRawGamma = 0;

el.btnCalibrate.addEventListener("click", () => {
    // First tap: start sensors (user gesture required by Chrome)
    if (!sensorsStarted) {
        startSensors();
        el.btnCalibrate.textContent = "CALIBRATE";
        el.calibrationStatus.textContent = "Sensors starting... tap CALIBRATE again once values move";
        return;
    }

    // Subsequent taps: calibrate
    state.calibrationOffset = lastRawGamma;
    state.isCalibrated = true;
    state.previousFilteredGamma = null;
    el.btnCalibrate.classList.add("calibrated");
    el.calibrationStatus.textContent = `Calibrated (offset: ${state.calibrationOffset.toFixed(1)})`;

    if (navigator.vibrate) {
        navigator.vibrate(50);
    }
});

// --- Drive Buttons ---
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

    element.addEventListener("touchstart", (e) => { e.preventDefault(); press(); });
    element.addEventListener("touchend", (e) => { e.preventDefault(); release(); });
    element.addEventListener("touchcancel", (e) => { e.preventDefault(); release(); });

    element.addEventListener("mousedown", press);
    element.addEventListener("mouseup", release);
    element.addEventListener("mouseleave", release);
}

setupButton(el.btnGas, "gas");
setupButton(el.btnBrake, "brake");
setupButton(el.btnHandbrake, "handbrake");

// --- Wake Lock ---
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

// --- Boot ---
connectWebSocket();
requestWakeLock();
el.calibrationStatus.textContent = "Tap CALIBRATE to start sensors";
el.btnCalibrate.textContent = "START SENSORS";
