# server.py
"""HTTPS + WebSocket server for phone-to-browser steering input relay."""
import argparse
import json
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
                if msg.data == "ping":
                    await ws.send_str("pong")
                    continue

                try:
                    data = json.loads(msg.data)
                except json.JSONDecodeError:
                    continue

                if data.get("type") == "orientation":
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
                if msg.data == "ping":
                    await ws.send_str("pong")
            elif msg.type == web.WSMsgType.ERROR:
                logger.error("Browser WS error: %s", ws.exception())
    finally:
        browser_clients.discard(ws)
        logger.info("Browser disconnected. Total browsers: %d", len(browser_clients))
    return ws


async def snippet_handler(request: web.Request) -> web.Response:
    snippet_path = Path("gamepad_spoof.js")
    if snippet_path.exists():
        local_ip = get_local_ip()
        port = request.app["server_port"]
        text = snippet_path.read_text()
        text = text.replace("{{SERVER_HOST}}", local_ip)
        text = text.replace("{{SERVER_PORT}}", str(port))
        return web.Response(text=text, content_type="application/javascript")
    return web.Response(text="// snippet not found", status=404)


@web.middleware
async def sensor_permissions_middleware(request: web.Request, handler):
    """Add Permissions-Policy header to allow gyroscope/accelerometer on the page."""
    response = await handler(request)
    response.headers["Permissions-Policy"] = (
        "accelerometer=(self), gyroscope=(self), magnetometer=(self)"
    )
    return response


def create_app(static_path: str = "static") -> web.Application:
    app = web.Application(middlewares=[sensor_permissions_middleware])
    app.router.add_get("/health", health_handler)
    app.router.add_get("/ws/phone", phone_ws_handler)
    app.router.add_get("/ws/browser", browser_ws_handler)
    app.router.add_get("/snippet", snippet_handler)
    static_dir = Path(static_path) / "phone"
    app.router.add_static("/static", Path(static_path))
    async def index_handler(_request: web.Request) -> web.FileResponse:
        return web.FileResponse(static_dir / "index.html")

    app.router.add_get("/", index_handler)
    return app


def main():
    parser = argparse.ArgumentParser(description="Steering Wheel Server")
    parser.add_argument("--port", type=int, default=8443, help="Server port")
    parser.add_argument("--no-ssl", action="store_true", help="Disable SSL (for testing)")
    args = parser.parse_args()

    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")

    app = create_app()
    app["server_port"] = args.port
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
    print(f"\n  Gamepad snippet:   {scheme}://{local_ip}:{args.port}/snippet")
    print(f"  (Open that URL, copy all, paste into Slow Roads console)")
    print(f"\n  Open the phone URL on your Android device.")
    print("=" * 60 + "\n")

    # Try to copy snippet (with resolved IP) to clipboard on macOS
    snippet_path = Path("gamepad_spoof.js")
    if snippet_path.exists():
        import subprocess
        snippet_text = snippet_path.read_text()
        snippet_text = snippet_text.replace("{{SERVER_HOST}}", local_ip)
        snippet_text = snippet_text.replace("{{SERVER_PORT}}", str(args.port))
        try:
            subprocess.run(
                ["pbcopy"],
                input=snippet_text.encode(),
                check=True,
            )
            print("  Gamepad snippet copied to clipboard! Just paste in console.\n")
        except (FileNotFoundError, subprocess.CalledProcessError):
            print(f"  Copy snippet from: {scheme}://{local_ip}:{args.port}/snippet\n")

    web.run_app(app, host="0.0.0.0", port=args.port, ssl_context=ssl_context)


if __name__ == "__main__":
    main()
