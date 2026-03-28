import json

import pytest
import pytest_asyncio
from server import create_app


@pytest.fixture
def app():
    return create_app(static_path="static")


@pytest_asyncio.fixture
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


@pytest.mark.asyncio
async def test_phone_to_browser_relay(client):
    """Test that orientation data from phone WS reaches browser WS."""
    async with client.ws_connect("/ws/phone") as phone_ws:
        async with client.ws_connect("/ws/browser") as browser_ws:
            await phone_ws.send_json({
                "type": "orientation",
                "steering": 0.55,
                "rawGamma": 25.0,
                "rawBeta": 5.0,
            })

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
