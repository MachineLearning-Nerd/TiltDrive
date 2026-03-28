(function() {
    "use strict";

    const WS_URL = "wss://{{SERVER_HOST}}:{{SERVER_PORT}}/ws/browser";

    const virtualGamepad = {
        id: "Virtual Steering Wheel (Phone Gyroscope)",
        index: 0,
        connected: true,
        timestamp: performance.now(),
        mapping: "standard",
        axes: [0, 0, 0, 0],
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

    const BUTTON_MAP = {
        gas:       { index: 7 },
        brake:     { index: 6 },
        handbrake: { index: 0 },
    };

    const originalGetGamepads = navigator.getGamepads.bind(navigator);

    navigator.getGamepads = function() {
        const real = originalGetGamepads();
        const result = [virtualGamepad, null, null, null];
        for (let i = 0; i < real.length; i++) {
            if (real[i] && real[i].id !== virtualGamepad.id) {
                result[i + 1] = real[i];
            }
        }
        return result;
    };

    const connectEvent = new Event("gamepadconnected");
    connectEvent.gamepad = virtualGamepad;
    window.dispatchEvent(connectEvent);

    console.log("[SteeringWheel] Virtual gamepad connected.");
    console.log("[SteeringWheel] Go to Slow Roads Settings > Controls > switch to Gamepad mode.");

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
