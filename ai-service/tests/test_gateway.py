import gzip

import httpx
import pytest
from fastapi.testclient import TestClient

from app.main import app, _request_times


@pytest.fixture
def gateway(monkeypatch):
    _request_times.clear()
    monkeypatch.setenv("NVIDIA_API_KEY", "test-provider")
    monkeypatch.setenv("YKS_CLIENT_TOKEN", "test-client")
    monkeypatch.setenv("NVIDIA_BASE_URL", "https://example.invalid/v1")
    with TestClient(app, headers={"Authorization": "Bearer test-client"}) as client:
        yield client
    _request_times.clear()


PATH = "/v1/chat/completions"
REQUEST = {"messages": [{"role": "user", "content": "merhaba"}]}


def test_no_validation_echo(gateway):
    response = gateway.post(PATH, json={"messages": [{"role": "private-text", "content": "private-text"}]})
    assert response.status_code == 422
    assert "private-text" not in response.text


def test_refuse_insecure_provider(gateway, monkeypatch):
    monkeypatch.setenv("NVIDIA_BASE_URL", "http://example.invalid")
    assert gateway.post(PATH, json=REQUEST).status_code == 503


@pytest.mark.parametrize("stream", [False, True])
def test_compressed_upstream_decoded_once(gateway, monkeypatch, stream):
    content = b"data: hello\n\ndata: [DONE]\n\n" if stream else b'{"ok":true}'

    async def send(self, request, **kwargs):
        assert request.headers["authorization"] == "Bearer test-provider"
        return httpx.Response(200, headers={"content-encoding": "gzip"}, content=gzip.compress(content))

    monkeypatch.setattr(httpx.AsyncClient, "send", send)
    response = gateway.post(PATH, json={**REQUEST, "stream": stream})
    assert response.status_code == 200
    assert response.content == content


@pytest.mark.parametrize("status,expected", [(429, 429), (500, 502)])
def test_provider_errors_are_redacted(gateway, monkeypatch, status, expected):
    async def send(self, request, **kwargs):
        return httpx.Response(status, text="private-text")

    monkeypatch.setattr(httpx.AsyncClient, "send", send)
    response = gateway.post(PATH, json=REQUEST)
    assert response.status_code == expected
    assert "private-text" not in response.text
