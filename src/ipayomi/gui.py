"""Minimal tkinter GUI for ipayomi (optional; CLI is the main interface)."""

from __future__ import annotations

import os
import threading

from .audio import join_wavs, play_wav
from .client import DEFAULT_SERVER, VOICES, AquesTalkClient
from .text import parse_ipa, parse_mixed


def main() -> int:
    import tkinter as tk
    from tkinter import filedialog, messagebox, ttk

    root = tk.Tk()
    root.title("ipayomi — IPA音読")
    root.geometry("640x420")

    server_var = tk.StringVar(
        value=os.environ.get("IPAYOMI_SERVER", DEFAULT_SERVER))
    voice_var = tk.StringVar(value="f1")
    ipa_var = tk.BooleanVar(value=False)
    status_var = tk.StringVar(value="")

    top = ttk.Frame(root, padding=8)
    top.pack(fill="x")
    ttk.Label(top, text="server").pack(side="left")
    ttk.Entry(top, textvariable=server_var, width=32).pack(
        side="left", padx=4)
    ttk.Label(top, text="voice").pack(side="left")
    ttk.Combobox(top, textvariable=voice_var, values=VOICES,
                 width=6, state="readonly").pack(side="left", padx=4)
    ttk.Checkbutton(top, text="IPA入力", variable=ipa_var).pack(side="left")

    text = tk.Text(root, wrap="word", font=("", 12))
    text.pack(fill="both", expand=True, padx=8)
    text.insert("1.0", "今日は{ipa:/iː teŋki/}ですね。")

    def synthesize() -> bytes:
        client = AquesTalkClient(server=server_var.get(),
                                 voice=voice_var.get())
        body = text.get("1.0", "end").strip()
        segments = parse_ipa(body) if ipa_var.get() else parse_mixed(body)
        return join_wavs([(client.synthesize(s.text), s.pause_ms)
                          for s in segments])

    def run(action):
        def worker():
            try:
                status_var.set("合成中…")
                action(synthesize())
                status_var.set("完了")
            except Exception as e:  # show server/IPA errors to the user
                status_var.set("")
                root.after(0, lambda: messagebox.showerror("ipayomi", str(e)))
        threading.Thread(target=worker, daemon=True).start()

    def speak():
        run(play_wav)

    def save():
        path = filedialog.asksaveasfilename(
            defaultextension=".wav", filetypes=[("WAV", "*.wav")])
        if path:
            def write(wav):
                with open(path, "wb") as f:
                    f.write(wav)
            run(write)

    bottom = ttk.Frame(root, padding=8)
    bottom.pack(fill="x")
    ttk.Button(bottom, text="読み上げ", command=speak).pack(side="left")
    ttk.Button(bottom, text="WAV保存", command=save).pack(
        side="left", padx=4)
    ttk.Label(bottom, textvariable=status_var).pack(side="left", padx=8)

    root.mainloop()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
