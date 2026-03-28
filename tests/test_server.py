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
