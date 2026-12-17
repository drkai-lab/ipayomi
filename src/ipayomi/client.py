"""Client for a separately installed aquestalk-server.

ipayomi does not bundle AquesTalk or aquestalk-server.  Install and run
aquestalk-server yourself (Windows), then point ipayomi at it:

    aquestalk-server.exe            # listens on :8080 by default
    ipayomi --server http://localhost:8080 "こんにちは"

API used (OpenAI-compatible):
    POST /v1/audio/speech
    {"model": "tts-1", "input": "...", "voice": "f1",
     "response_format": "wav", "speed": 1.0}
"""

from __future__ import annotations

import json
import urllib.error
import urllib.request

VOICES = ("f1", "f2", "m1", "m2", "dvd", "imd1", "jgr", "r1")
DEFAULT_SERVER = "http://localhost:8080"

SETUP_HINT = (
    "aquestalk-server に接続できませんでした。\n"
    "  1. aquestalk-server (Windows用) を別途インストールして起動してください\n"
    "     https://github.com/Lqm1/aquestalk-server/releases\n"
    "  2. 起動したら --server でURLを指定してください "
    "(既定: http://localhost:8080)\n"
    "     例: ipayomi --server http://192.168.1.10:8080 \"こんにちは\""
)


class ServerError(RuntimeError):
    pass


class AquesTalkClient:
    def __init__(self, server: str = DEFAULT_SERVER, voice: str = "f1",
                 speed: float = 1.0, timeout: float = 30.0):
        if voice not in VOICES:
            raise ServerError(f"unknown voice {voice!r}; choose from {VOICES}")
        if not 0.5 <= speed <= 3.0:
            raise ServerError("speed must be between 0.5 and 3.0")
        self.server = server.rstrip("/")
        self.voice = voice
        self.speed = speed
        self.timeout = timeout

    def synthesize(self, text: str) -> bytes:
        """Synthesize one chunk of Japanese text/kana, return WAV bytes."""
        if not text.strip():
            raise ServerError("empty input")
        payload = json.dumps({
            "model": "tts-1",
            "input": text,
            "voice": self.voice,
            "response_format": "wav",
            "speed": self.speed,
        }).encode("utf-8")
        req = urllib.request.Request(
            self.server + "/v1/audio/speech",
            data=payload,
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=self.timeout) as resp:
                data = resp.read()
        except urllib.error.HTTPError as e:
            body = e.read().decode("utf-8", "replace")[:500]
            raise ServerError(
                f"aquestalk-server returned HTTP {e.code}: {body}") from e
        except (urllib.error.URLError, TimeoutError, OSError) as e:
            raise ServerError(f"{SETUP_HINT}\n  ({e})") from e
        if not data.startswith(b"RIFF"):
            raise ServerError("server did not return WAV audio: "
                              + data[:200].decode("utf-8", "replace"))
        return data

    def check(self) -> str:
        """Synthesize a one-mora test sound; return a status line."""
        wav = self.synthesize("あ。")
        return (f"OK: {self.server} voice={self.voice} "
                f"test wav {len(wav)} bytes")
