(function() {
    "use strict";
    var gp = {
        id: "SteerWheel Virtual Controller",
        index: 0, connected: true, timestamp: performance.now(),
        mapping: "standard", axes: [0,0,0,0],
        buttons: Array.from({length:17}, function() { return {pressed:false,touched:false,value:0}; }),
        vibrationActuator: null
    };
    var BMAP = {gas:7, brake:6, handbrake:0};
    var orig = navigator.getGamepads.bind(navigator);
    navigator.getGamepads = function() { return [gp, null, null, null]; };
    window.dispatchEvent(Object.assign(new Event("gamepadconnected"), {gamepad: gp}));

    window.__updateSteerWheel = function(d) {
        gp.axes[0] = d.steering || 0;
        gp.timestamp = performance.now();
    };
    window.__updateSteerWheelButton = function(d) {
        var i = BMAP[d.name];
        if (i === undefined) return;
        gp.buttons[i].pressed = !!d.pressed;
        gp.buttons[i].value = d.pressed ? 1 : 0;
        gp.timestamp = performance.now();
    };

    console.log("[SteerWheel] Virtual gamepad injected.");
})();
