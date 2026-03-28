"use strict";

// --- State ---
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

// --- DOM Elements ---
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
    el.sensitivityValue.textContent = state.sensitivity.toFixed(1);
});

// --- Gyroscope ---
const FILTER_ALPHA = 0.3;
const DEAD_ZONE = 0.05;
const MAX_ANGLE = 45.0;

function processSteeringLocally(rawGamma) {
    const calibrated = rawGamma - state.calibrationOffset;

    if (state.previousFilteredGamma === null) {
        state.previousFilteredGamma = calibrated;
    }
    const filtered = FILTER_ALPHA * calibrated + (1 - FILTER_ALPHA) * state.previousFilteredGamma;
    state.previousFilteredGamma = filtered;

    let normalized = filtered / MAX_ANGLE;
    normalized = Math.max(-1, Math.min(1, normalized));

    if (Math.abs(normalized) <= DEAD_ZONE) {
        normalized = 0;
    }

    let scaled = normalized * state.sensitivity;
    scaled = Math.max(-1, Math.min(1, scaled));

    return { axisValue: scaled, filteredAngle: filtered };
}

function updateSteeringUI(axisValue) {
    el.steeringValue.textContent = axisValue.toFixed(2);

    const barWidth = Math.abs(axisValue) * 50;
    const barLeft = axisValue < 0 ? 50 - barWidth : 50;
    el.steeringBarFill.style.left = `${barLeft}%`;
    el.steeringBarFill.style.width = `${barWidth}%`;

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
const SEND_INTERVAL = 16;

function handleOrientation(event) {
    const gamma = event.gamma || 0;
    const beta = event.beta || 0;
    const alpha = event.alpha || 0;

    const { axisValue, filteredAngle } = processSteeringLocally(gamma);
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

    el.debugRaw.textContent = `Raw: a=${alpha.toFixed(1)} b=${beta.toFixed(1)} g=${gamma.toFixed(1)}`;
    el.debugCalibrated.textContent = `Cal: ${(gamma - state.calibrationOffset).toFixed(1)}`;
    el.debugFiltered.textContent = `Filt: ${filteredAngle.toFixed(1)} -> Axis: ${axisValue.toFixed(3)}`;
}

async function startGyroscope() {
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

// --- Calibration ---
let lastRawGamma = 0;

window.addEventListener("deviceorientation", (e) => {
    lastRawGamma = e.gamma || 0;
});

el.btnCalibrate.addEventListener("click", () => {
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
startGyroscope();
requestWakeLock();
