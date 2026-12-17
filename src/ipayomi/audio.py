"""WAV joining and playback (standard library only)."""

from __future__ import annotations

import io
import os
import shutil
import subprocess
import sys
import tempfile
import wave


class AudioError(RuntimeError):
    pass


def _read_wav(data: bytes):
    with wave.open(io.BytesIO(data), "rb") as w:
        params = w.getparams()
        frames = w.readframes(w.getnframes())
    return params, frames


def join_wavs(parts: list[tuple[bytes, int]]) -> bytes:
    """Join WAV byte strings, inserting ``pause_ms`` of silence after each.

    All parts must share sample rate / channels / sample width (they do when
    they come from the same aquestalk-server voice).
    """
    if not parts:
        raise AudioError("nothing to join")
    out = io.BytesIO()
    base_params = None
    with wave.open(out, "wb") as writer:
        for data, pause_ms in parts:
            params, frames = _read_wav(data)
            if base_params is None:
                base_params = params
                writer.setparams(params)
            elif (params.framerate, params.nchannels, params.sampwidth) != (
                    base_params.framerate, base_params.nchannels,
                    base_params.sampwidth):
                raise AudioError(
                    "WAV formats differ between chunks "
                    f"({params.framerate}Hz/{params.nchannels}ch vs "
                    f"{base_params.framerate}Hz/{base_params.nchannels}ch)")
            writer.writeframes(frames)
            if pause_ms > 0:
                silence_frames = int(base_params.framerate * pause_ms / 1000)
                writer.writeframes(
                    b"\x00" * silence_frames * base_params.nchannels
                    * base_params.sampwidth)
    return out.getvalue()


def play_wav(data: bytes) -> str:
    """Play WAV bytes with whatever the OS provides. Returns player name."""
    if sys.platform == "win32":
        import winsound
        winsound.PlaySound(data, winsound.SND_MEMORY)
        return "winsound"
    players = []
    if sys.platform == "darwin":
        players = ["afplay"]
    else:
        players = ["paplay", "aplay", "ffplay"]
    for player in players:
        exe = shutil.which(player)
        if not exe:
            continue
        with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
            f.write(data)
            path = f.name
        try:
            cmd = [exe, path]
            if player == "ffplay":
                cmd = [exe, "-nodisp", "-autoexit", "-loglevel", "quiet", path]
            subprocess.run(cmd, check=True)
            return player
        finally:
            os.unlink(path)
    raise AudioError(
        "no audio player found (tried afplay/paplay/aplay/ffplay); "
        "use -o to save a WAV file instead")
