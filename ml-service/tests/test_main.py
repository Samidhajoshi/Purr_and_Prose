from fastapi.testclient import TestClient

from app.config import Settings, get_settings
from app.main import app


def client_with_key(key: str) -> TestClient:
    app.dependency_overrides[get_settings] = lambda: Settings(ml_service_api_key=key)
    return TestClient(app)


def teardown_function():
    app.dependency_overrides.clear()


def test_health_is_public():
    res = client_with_key("secret").get("/health")
    assert res.status_code == 200
    assert res.json()["status"] == "UP"


def test_internal_routes_require_the_service_key():
    client = client_with_key("secret")
    assert client.get("/internal/ping").status_code == 401
    assert client.get("/internal/ping", headers={"X-Service-Key": "wrong"}).status_code == 401
    assert client.get("/internal/ping", headers={"X-Service-Key": "secret"}).status_code == 200
