"""ipayomi command line: read Japanese text / IPA aloud via aquestalk-server."""

from __future__ import annotations

import argparse
import os
import sys

from . import __version__
from .audio import AudioError, join_wavs, play_wav
from .client import DEFAULT_SERVER, VOICES, AquesTalkClient, ServerError
from .ipa import IPAError
from .text import parse_ipa, parse_mixed


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(
        prog="ipayomi",
        description="Read Japanese text aloud with AquesTalk voices, "
                    "including IPA pronunciation input. Requires a "
                    "separately installed aquestalk-server (Windows).")
    p.add_argument("text", nargs="*", help="text to read aloud")
    p.add_argument("-f", "--file", help="read text from a file (UTF-8)")
    p.add_argument("--ipa", action="store_true",
                   help="treat the whole input as IPA, e.g. /kʲoː wa/")
    p.add_argument("--strict", action="store_true",
                   help="reject non-Japanese IPA sounds instead of "
                        "approximating them")
    p.add_argument("--server", default=os.environ.get(
        "IPAYOMI_SERVER", DEFAULT_SERVER),
        help=f"aquestalk-server URL (default {DEFAULT_SERVER}, "
             "env IPAYOMI_SERVER)")
    p.add_argument("--voice", default="f1", choices=VOICES,
                   help="voice (default f1)")
    p.add_argument("--speed", type=float, default=1.0,
                   help="speed 0.5-3.0 (default 1.0)")
    p.add_argument("-o", "--output", help="save WAV to this file")
    p.add_argument("--play", action="store_true",
                   help="also play when -o is given")
    p.add_argument("--dry-run", action="store_true",
                   help="show segments and kana conversion, do not synthesize")
    p.add_argument("--check", action="store_true",
                   help="check the connection to aquestalk-server and exit")
    p.add_argument("--version", action="version",
                   version=f"ipayomi {__version__}")
    return p


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    client = AquesTalkClient(server=args.server, voice=args.voice,
                             speed=args.speed)
    try:
        if args.check:
            print(client.check())
            return 0

        if args.file:
            with open(args.file, encoding="utf-8") as f:
                text = f.read()
        elif args.text:
            text = " ".join(args.text)
        elif not sys.stdin.isatty():
            text = sys.stdin.read()
        else:
            build_parser().print_help()
            return 2

        segments = (parse_ipa(text, strict=args.strict) if args.ipa
                    else parse_mixed(text, strict=args.strict))
        if not segments:
            print("nothing to read", file=sys.stderr)
            return 2

        if args.dry_run:
            for seg in segments:
                line = seg.text
                if seg.koe and seg.koe != seg.text:
                    line += f"   (koe: {seg.koe})"
                if seg.source:
                    line += f"   <- IPA {seg.source}"
                print(line)
            return 0

        parts = []
        for seg in segments:
            parts.append((client.synthesize(seg.text), seg.pause_ms))
        wav = join_wavs(parts)

        if args.output:
            with open(args.output, "wb") as f:
                f.write(wav)
            print(f"wrote {args.output} ({len(wav)} bytes)",
                  file=sys.stderr)
        if not args.output or args.play:
            play_wav(wav)
        return 0
    except (IPAError, ServerError, AudioError, OSError) as e:
        print(f"error: {e}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
