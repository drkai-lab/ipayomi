"""IPA -> Japanese kana (AquesTalk-style reading symbols) conversion.

The converter is deliberately mora based: AquesTalk reads kana morae, so an
IPA string is first parsed into (consonant, vowel) morae and then written out
as kana.  Japanese phonemes map exactly; sounds Japanese does not have are
approximated with the closest mora (or rejected in strict mode).

Prosody marks understood in the input:
    space        accent-phrase boundary   -> ``/`` in koe output
    ,            short pause              -> ``、``
    . !          sentence end             -> ``。``
    ?            question end             -> ``？``
    ꜜ (U+A71C)   pitch downstep           -> ``'`` after the previous mora
    ˈ ˌ          stress marks             -> phrase boundary
    ː            long vowel / geminate    -> ``ー`` / ``っ``
"""

from __future__ import annotations

import unicodedata
from dataclasses import dataclass, field

__all__ = ["IPAError", "Phrase", "ipa_to_kana", "ipa_to_phrases"]


class IPAError(ValueError):
    """Raised when an IPA string cannot be converted."""


# Vowel symbols -> canonical vowel key (a/i/u/e/o).
VOWELS = {
    "a": "a", "ɑ": "a", "ɐ": "a", "ʌ": "a", "ə": "a", "ɜ": "a", "æ": "a",
    "i": "i", "ɪ": "i", "y": "i", "ʏ": "i",
    "ɯ": "u", "u": "u", "ʊ": "u", "ɨ": "u", "ʉ": "u",
    "e": "e", "ɛ": "e", "ø": "e", "œ": "e",
    "o": "o", "ɔ": "o", "ɵ": "o",
}

# Vowels that are not part of the Japanese inventory (approximations).
FOREIGN_VOWELS = set(VOWELS) - {"a", "i", "ɯ", "u", "e", "o"}

VOWEL_KANA = {"a": "あ", "i": "い", "u": "う", "e": "え", "o": "お"}

# Consonant key -> kana for a/i/u/e/o.
ROWS = {
    "": "あいうえお",
    "k": "かきくけこ", "g": "がぎぐげご",
    "s": "さしすせそ", "z": "ざじずぜぞ",
    "t": "たちつてと", "d": "だぢづでど",
    "n": "なにぬねの",
    "h": "はひふへほ", "b": "ばびぶべぼ", "p": "ぱぴぷぺぽ",
    "m": "まみむめも",
    "r": "らりるれろ",
    }
# Rows written with a small kana after the i-row kana (palatalised, etc.).
SMALL_ROWS = {
    "ky": "きゃききゅきぇきょ", "gy": "ぎゃぎぎゅぎぇぎょ",
    "sh": "しゃししゅしぇしょ", "zh": "じゃじじゅじぇじょ",
    "ch": "ちゃちちゅちぇちょ",
    "ny": "にゃににゅにぇにょ", "hy": "ひゃひひゅひぇひょ",
    "by": "びゃびびゅびぇびょ", "py": "ぴゃぴぴゅぴぇぴょ",
    "my": "みゃみみゅみぇみょ", "ry": "りゃりりゅりぇりょ",
    "ts": "つぁつぃつつぇつぉ", "dz": "づぁづぃづづぇづぉ",
    "f": "ふぁふぃふふぇふぉ", "v": "ヴァヴィヴヴェヴォ",
    "kw": "くぁくぃくくぇくぉ", "gw": "ぐぁぐぃぐぐぇぐぉ",
    "y": "やいゆいぇよ",
    "dy": "ぢゃぢぢゅじぇぢょ", "ty": "てゃてぃてゅてぇてょ",
    "sy": "すゃすぃすゅすぇすょ", "zy": "ずゃずぃずゅずぇずょ",
    "hw": "ふぁふぃふふぇふぉ",
    "w": "わうぃううぇを",
}
# Split SMALL_ROWS strings into five morae each.  Each mora is 1 or 2 kana.
def _split_row(s: str) -> list[str]:
    out, i = [], 0
    small = set("ぁぃぅぇぉゃゅょゎァィゥェォャュョヮ")
    while i < len(s):
        if i + 1 < len(s) and s[i + 1] in small:
            out.append(s[i:i + 2]); i += 2
        else:
            out.append(s[i]); i += 1
    if len(out) != 5:
        raise AssertionError(f"bad row {s!r}: {out}")
    return out

ROWS = {k: _split_row(v) for k, v in ROWS.items()}
SMALL_ROWS = {k: _split_row(v) for k, v in SMALL_ROWS.items()}
ALL_ROWS = {**ROWS, **SMALL_ROWS}
VOWEL_INDEX = {"a": 0, "i": 1, "u": 2, "e": 3, "o": 4}

# IPA consonant symbol -> consonant key.  Multi-char keys are matched first.
CONSONANTS = {
    "tɕ": "ch", "dʑ": "zh", "ts": "ts", "dz": "dz",
    "ɕ": "sh", "ʑ": "zh", "ʃ": "sh", "ʒ": "zh",
    "tʃ": "ch", "dʒ": "zh",
    "k": "k", "g": "g", "ɡ": "g", "s": "s", "z": "z", "t": "t", "d": "d",
    "n": "n", "h": "h", "b": "b", "p": "p", "m": "m",
    "ɸ": "f", "f": "f", "v": "v", "β": "b",
    "ç": "hy", "ʝ": "y", "j": "y",
    "ɾ": "r", "r": "r", "l": "r", "ɹ": "r", "ɺ": "r",
    "w": "w", "ɰ": "w",
    "θ": "s", "ð": "z", "x": "h", "ɣ": "g", "χ": "h", "ʁ": "r",
    "ɦ": "h", "ʔ": "Q",
}
FOREIGN_CONSONANTS = {"ʃ", "ʒ", "tʃ", "dʒ", "f", "v", "β", "θ", "ð", "x",
                      "ɣ", "χ", "ʁ", "l", "ɹ", "ɺ"}

NASALS = {"ɴ", "N"}          # always moraic ん
AMBIG_NASALS = {"m", "n", "ŋ"}  # ん before a consonant/end, else onset


@dataclass
class Phrase:
    """One accent phrase: kana text plus the pause that follows it (ms)."""
    kana: str
    pause_ms: int = 120
    koe: str = ""  # kana with accent/boundary marks, for display

    def __post_init__(self):
        if not self.koe:
            self.koe = self.kana


@dataclass
class _Mora:
    kana: str
    vowel: str = ""


def _clean(text: str) -> str:
    text = text.strip()
    if len(text) >= 2 and text[0] in "/[" and text[-1] in "/]":
        text = text[1:-1]
    text = unicodedata.normalize("NFC", text)
    # Tie bars and syllable dots carry no mora information for us.
    for ch in ("͡", "͜", ".", "·"):
        # "." is a sentence end in our syntax, keep it; only drop "."
        # between two IPA letters is handled by the caller convention:
        # use "。" or a trailing "." for sentence end.
        if ch != ".":
            text = text.replace(ch, "")
    return text


def ipa_to_phrases(text: str, *, strict: bool = False) -> list[Phrase]:
    """Convert an IPA string into a list of kana phrases with pauses."""
    s = _clean(text)
    phrases: list[Phrase] = []
    moras: list[_Mora] = []
    koe_parts: list[str] = []
    i, n = 0, len(s)

    def flush(pause_ms: int, mark: str):
        nonlocal moras, koe_parts
        kana = "".join(m.kana for m in moras)
        # A phrase must not end with っ (AquesTalk restriction); drop it.
        if kana.endswith("っ"):
            kana = kana[:-1]
        if kana:
            koe = "".join(koe_parts)
            if koe.endswith("っ"):
                koe = koe[:-1]
            phrases.append(Phrase(kana=kana, pause_ms=pause_ms,
                                  koe=koe + mark))
        moras, koe_parts = [], []

    def add_mora(kana: str, vowel: str = ""):
        moras.append(_Mora(kana, vowel))
        koe_parts.append(kana)

    while i < n:
        ch = s[i]

        # --- prosody / punctuation -------------------------------------
        if ch in " \t\n":
            flush(120, "/"); i += 1; continue
        if ch in ",、":
            flush(280, "、"); i += 1; continue
        if ch == "." and i + 1 < n and s[i + 1] not in " \t\n":
            i += 1; continue  # syllable dot inside a word
        if ch in ".。!！":
            flush(450, "。"); i += 1; continue
        if ch in "?？":
            flush(450, "？"); i += 1; continue
        if ch in "|‖":
            flush(200, "/"); i += 1; continue
        if ch in "ˈˌ":
            flush(60, "/"); i += 1; continue
        if ch == "ꜜ":  # pitch downstep: accent mark after previous mora
            if koe_parts and not koe_parts[-1].endswith("'"):
                koe_parts[-1] += "'"
            i += 1; continue
        if ch in "/[]()":
            i += 1; continue

        # --- moraic nasal ------------------------------------------------
        if ch in NASALS or (ch in AMBIG_NASALS and _nasal_is_moraic(s, i)):
            # Palatalised nasal coda (e.g. Russian день [dʲenʲ]): に/み.
            if i + 1 < n and s[i + 1] == "ʲ" and ch in "nm":
                add_mora("に" if ch == "n" else "み", "i")
                i = _skip_diacritics(s, i + 2)
                continue
            add_mora("ん"); i += 1
            i = _skip_diacritics(s, i)
            continue

        # --- consonant (possibly geminate / palatalised) -----------------
        cons, consumed = _match_consonant(s, i)
        if cons is not None:
            if strict and s[i:i + consumed] in FOREIGN_CONSONANTS:
                raise IPAError(f"non-Japanese consonant {s[i:i+consumed]!r} "
                               f"at position {i}")
            j = _skip_diacritics(s, i + consumed)
            geminate = False
            # kː or kk -> っか
            if j < n and s[j] in "ːˑ":
                geminate = True; j += 1
            elif s[j:j + consumed] == s[i:i + consumed] and cons != "Q":
                geminate = True; j += consumed
            # palatalisation / labialisation
            if j < n and s[j] == "ʲ":
                cons = cons + "y" if cons + "y" in ALL_ROWS else cons
                j += 1
            elif j < n and s[j] == "ʷ":
                cons = cons + "w" if cons + "w" in ALL_ROWS else cons
                j += 1
            j = _skip_diacritics(s, j)

            if cons == "Q":  # glottal stop -> っ (or plain onset before vowel)
                if j < n and s[j] in VOWELS:
                    i = j  # fall through to vowel handling next round
                else:
                    add_mora("っ"); i = j
                continue

            if j < n and s[j] in VOWELS:
                vowel_ch = s[j]
                if strict and vowel_ch in FOREIGN_VOWELS:
                    raise IPAError(f"non-Japanese vowel {vowel_ch!r} "
                                   f"at position {j}")
                vowel = VOWELS[vowel_ch]
                if geminate:
                    add_mora("っ")
                add_mora(_kana_for(cons, vowel), vowel)
                j += 1
                j = _skip_diacritics(s, j)
                if j < n and s[j] in "ːˑ":
                    add_mora("ー", vowel); j += 1
                i = j
                continue
            # Consonant with no vowel: give it a whispered う/い release,
            # the usual Japanese repair (e.g. final [k] -> く).
            if geminate:
                add_mora("っ")
            release = "i" if cons in ("sh", "zh", "ch", "y") else "u"
            add_mora(_kana_for(cons, release), release)
            i = j
            continue

        # --- bare vowel ---------------------------------------------------
        if ch in VOWELS:
            if strict and ch in FOREIGN_VOWELS:
                raise IPAError(f"non-Japanese vowel {ch!r} at position {i}")
            vowel = VOWELS[ch]
            j = _skip_diacritics(s, i + 1)
            long = j < n and s[j] in "ːˑ"
            if long:
                j += 1
            # Same vowel twice (aa, oo...) is a long vowel in Japanese.
            if moras and moras[-1].vowel == vowel and not long:
                add_mora("ー", vowel)
            else:
                add_mora(VOWEL_KANA[vowel], vowel)
                if long:
                    add_mora("ー", vowel)
            i = j
            continue

        if ch in "ʲʷ":
            # Stray palatalisation/labialisation mark: glide release.
            add_mora("い" if ch == "ʲ" else "う", "i" if ch == "ʲ" else "u")
            i += 1
            continue
        if unicodedata.category(ch).startswith("M"):
            i += 1; continue  # stray combining mark
        raise IPAError(f"unsupported IPA symbol {ch!r} at position {i} "
                       f"in {text!r}")

    flush(0, "。")
    if not phrases:
        raise IPAError(f"no readable IPA content in {text!r}")
    return phrases


def _match_consonant(s: str, i: int):
    for length in (2, 1):
        cand = s[i:i + length]
        if cand in CONSONANTS:
            return CONSONANTS[cand], length
        if cand == "ŋ":
            return "g", 1
    return None, 0


def _nasal_is_moraic(s: str, i: int) -> bool:
    """m/n/ŋ is ん unless a vowel (or ʲ+vowel) follows."""
    j = _skip_diacritics(s, i + 1)
    if j < len(s) and s[j] == "ʲ":
        j += 1
    return not (j < len(s) and s[j] in VOWELS)


def _skip_diacritics(s: str, i: int) -> int:
    while i < len(s) and unicodedata.category(s[i]).startswith("M"):
        i += 1
    return i


def _kana_for(cons: str, vowel: str) -> str:
    row = ALL_ROWS.get(cons)
    if row is None:  # e.g. "sy" handled, unknown combo -> base row
        row = ALL_ROWS[cons[0]]
    return row[VOWEL_INDEX[vowel]]


def ipa_to_kana(text: str, *, strict: bool = False) -> str:
    """Convert IPA to a single kana string (phrases joined with 、)."""
    return "、".join(p.kana for p in ipa_to_phrases(text, strict=strict))


def ipa_to_koe(text: str, *, strict: bool = False) -> str:
    """Convert IPA to an AquesTalk-style koe string (with ' / 、 。 marks)."""
    return "".join(p.koe for p in ipa_to_phrases(text, strict=strict))
