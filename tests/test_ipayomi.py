import io
import json
import threading
import unittest
import wave
from http.server import BaseHTTPRequestHandler, HTTPServer

from ipayomi.audio import join_wavs
from ipayomi.cli import main
from ipayomi.client import AquesTalkClient, ServerError
from ipayomi.ipa import IPAError, ipa_to_kana, ipa_to_koe, ipa_to_phrases
from ipayomi.text import parse_ipa, parse_mixed


class TestIPA(unittest.TestCase):
    def test_basic(self):
        self.assertEqual(ipa_to_kana("/toːkʲoː/"), "とーきょー")
        self.assertEqual(ipa_to_kana("[tsɯkɯɾɯ]"), "つくる")
        self.assertEqual(ipa_to_kana("/ɡakkoː/"), "がっこー")
        self.assertEqual(ipa_to_kana("/ɕiɴboː/"), "しんぼー")
        self.assertEqual(ipa_to_kana("/dʑikaɴ/"), "じかん")
        self.assertEqual(ipa_to_kana("/ɸɯdʑisaɴ/"), "ふじさん")
        self.assertEqual(ipa_to_kana("/seɴseː/"), "せんせー")
        self.assertEqual(ipa_to_kana("/tɕaːhaɴ/"), "ちゃーはん")

    def test_phrases_and_pauses(self):
        phrases = ipa_to_phrases("/kʲoː wa, iː teŋki da ne./")
        self.assertEqual([p.kana for p in phrases],
                         ["きょー", "わ", "いー", "てんき", "だ", "ね"])
        self.assertEqual(phrases[1].pause_ms, 280)   # comma
        self.assertEqual(phrases[0].pause_ms, 120)   # space

    def test_downstep_koe(self):
        self.assertEqual(ipa_to_koe("/haꜜɕi/"), "は'し。")
        self.assertEqual(ipa_to_koe("/haɕiꜜ/"), "はし'。")

    def test_geminate_and_long(self):
        self.assertEqual(ipa_to_kana("/kːa/"), "っか")
        self.assertEqual(ipa_to_kana("/kaa/"), "かー")
        self.assertEqual(ipa_to_kana("/kiʔte/"), "きって")

    def test_foreign_approx_and_strict(self):
        self.assertEqual(ipa_to_kana("/faːsɯto/"), "ふぁーすと")
        with self.assertRaises(IPAError):
            ipa_to_kana("/faːsɯto/", strict=True)

    def test_unknown_symbol(self):
        with self.assertRaises(IPAError):
            ipa_to_kana("/kʲoː €/")


class TestText(unittest.TestCase):
    def test_inline_ipa(self):
        segs = parse_mixed("今日は{ipa:/iː teŋki/}ですね。")
        self.assertEqual([s.text for s in segs],
                         ["今日は", "いー", "てんき", "ですね。"])
        self.assertEqual(segs[-1].pause_ms, 0)

    def test_plain_sentences(self):
        segs = parse_mixed("一つ目。二つ目！三つ目")
        self.assertEqual([s.text for s in segs],
                         ["一つ目。", "二つ目！", "三つ目"])

    def test_parse_ipa(self):
        segs = parse_ipa("/sɯɕi/")
        self.assertEqual(segs[0].text, "すし")


def make_wav(seconds=0.1, rate=16000):
    buf = io.BytesIO()
    with wave.open(buf, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(b"\x01\x00" * int(rate * seconds))
    return buf.getvalue()


class TestAudio(unittest.TestCase):
    def test_join_with_pause(self):
        joined = join_wavs([(make_wav(0.1), 100), (make_wav(0.1), 0)])
        with wave.open(io.BytesIO(joined)) as w:
            self.assertAlmostEqual(w.getnframes() / w.getframerate(), 0.3,
                                   places=2)


class MockHandler(BaseHTTPRequestHandler):
    requests = []

    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        MockHandler.requests.append((self.path, body))
        data = make_wav(0.05)
        self.send_response(200)
        self.send_header("Content-Type", "audio/wav")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *args):
        pass


class TestClientAndCLI(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = HTTPServer(("127.0.0.1", 0), MockHandler)
        cls.url = f"http://127.0.0.1:{cls.server.server_address[1]}"
        threading.Thread(target=cls.server.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()

    def test_synthesize(self):
        MockHandler.requests.clear()
        client = AquesTalkClient(server=self.url, voice="f2", speed=1.2)
        wav = client.synthesize("こんにちは。")
        self.assertTrue(wav.startswith(b"RIFF"))
        path, body = MockHandler.requests[0]
        self.assertEqual(path, "/v1/audio/speech")
        self.assertEqual(body["voice"], "f2")
        self.assertEqual(body["input"], "こんにちは。")

    def test_cli_ipa_to_file(self):
        import os
        import tempfile
        MockHandler.requests.clear()
        with tempfile.TemporaryDirectory() as d:
            out = os.path.join(d, "out.wav")
            rc = main(["--server", self.url, "--ipa", "-o", out,
                       "/kʲoː wa iː teŋki/"])
            self.assertEqual(rc, 0)
            self.assertTrue(os.path.getsize(out) > 44)
        inputs = [b["input"] for _, b in MockHandler.requests]
        self.assertEqual(inputs, ["きょー", "わ", "いー", "てんき"])

    def test_connection_error_hint(self):
        client = AquesTalkClient(server="http://127.0.0.1:9")
        with self.assertRaises(ServerError) as cm:
            client.synthesize("あ。")
        self.assertIn("aquestalk-server", str(cm.exception))


if __name__ == "__main__":
    unittest.main()
