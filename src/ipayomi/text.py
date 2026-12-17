"""Split reading material into synthesizable segments.

Plain Japanese text is sent to aquestalk-server as-is (it converts kanji to
kana itself).  IPA can be embedded anywhere with ``{ipa:...}``:

    今日は{ipa:/iː teŋki/}ですね。

Whole-input IPA is handled by the CLI's ``--ipa`` flag.
"""

from __future__ import annotations

import re
from dataclasses import dataclass

from .ipa import ipa_to_phrases

IPA_INLINE = re.compile(r"\{ipa:([^}]*)\}", re.IGNORECASE)
SENTENCE_END = "。！？!?\n"
MAX_CHUNK = 300  # aquestalk-server rejects inputs over 4096 bytes


@dataclass
class Segment:
    text: str          # what to send to the server (Japanese text or kana)
    pause_ms: int = 0  # silence after this segment
    source: str = ""   # original IPA, when this segment came from IPA
    koe: str = ""      # AquesTalk-style notation, for display


def split_plain(text: str) -> list[Segment]:
    """Split plain text into sentence-sized chunks."""
    chunks, buf = [], ""
    for ch in text:
        buf += ch
        if ch in SENTENCE_END or len(buf) >= MAX_CHUNK:
            if buf.strip():
                chunks.append(buf.strip())
            buf = ""
    if buf.strip():
        chunks.append(buf.strip())
    segments = []
    for chunk in chunks:
        pause = 450 if chunk[-1] in "。！？!?" else 200
        segments.append(Segment(text=chunk, pause_ms=pause))
    return segments


def parse_mixed(text: str, *, strict: bool = False) -> list[Segment]:
    """Parse text with optional inline ``{ipa:...}`` spans."""
    segments: list[Segment] = []
    pos = 0
    for m in IPA_INLINE.finditer(text):
        if m.start() > pos:
            segments.extend(split_plain(text[pos:m.start()]))
        for phrase in ipa_to_phrases(m.group(1), strict=strict):
            segments.append(Segment(text=phrase.kana,
                                    pause_ms=phrase.pause_ms,
                                    source=m.group(1), koe=phrase.koe))
        pos = m.end()
    if pos < len(text):
        segments.extend(split_plain(text[pos:]))
    # The last segment needs no trailing pause.
    if segments:
        segments[-1].pause_ms = 0
    return [s for s in segments if s.text.strip()]


def parse_ipa(text: str, *, strict: bool = False) -> list[Segment]:
    segments = [Segment(text=p.kana, pause_ms=p.pause_ms,
                        source=text, koe=p.koe)
                for p in ipa_to_phrases(text, strict=strict)]
    if segments:
        segments[-1].pause_ms = 0
    return segments
