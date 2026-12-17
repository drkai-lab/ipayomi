# ipayomi

A small read-aloud tool for Japanese text that also understands IPA.
You write normal Japanese, or IPA where you want the pronunciation pinned
down, and ipayomi speaks it in an AquesTalk voice — the "yukkuri" voice.

ipayomi itself contains no speech engine. It talks over HTTP to
[aquestalk-server](https://github.com/Lqm1/aquestalk-server), which you
install and run separately on Windows. That split is deliberate: the
AquesTalk DLL stays under its own license, in its own package, and this
repository stays plain MIT-licensed Python with no dependencies.

## Setup

First, get aquestalk-server running. Download `aquestalk-server.exe` from
its [releases page](https://github.com/Lqm1/aquestalk-server/releases) and
start it on a Windows machine; it listens on port 8080. It only runs on
Windows — the old AquesTalk license it relies on says so — but ipayomi can
run anywhere that can reach it over the network.

Then install ipayomi:

```sh
pip install .
ipayomi --check                 # same machine
ipayomi --server http://192.168.1.10:8080 --check   # another machine
```

## Reading things aloud

```sh
ipayomi "今日はいい天気ですね。"
ipayomi -f book.txt             # read a whole file, sentence by sentence
ipayomi -f book.txt -o book.wav # ...or save it as one WAV file
ipayomi --voice f2 --speed 1.2 "ゆっくりしていってね。"
echo "標準入力からも読めます。" | ipayomi
ipayomi-gui                     # a minimal window, if you prefer clicking
```

Voices are the ones aquestalk-server offers: `f1`, `f2`, `m1`, `m2`, `dvd`,
`imd1`, `jgr`, `r1`. Set `IPAYOMI_SERVER` to avoid typing `--server` every
time.

## IPA input

Whole input as IPA:

```sh
ipayomi --ipa "/kʲoː wa iː teŋki da ne/"
ipayomi --ipa --dry-run "/toːkʲoː/"   # just show the kana conversion
```

Or inline, only where the reading matters — names, loanwords, minimal pairs:

```sh
ipayomi "今日は{ipa:/iː teŋki/}ですね。{ipa:/joːko/}さんも来ます。"
```

The converter is mora-based, because that is what AquesTalk reads. Japanese
phonemes map exactly (`ɕ`→し, `tɕ`→ちゃ行, `ɸ`→ふぁ行, `ɴ`→ん, `ː`→ー,
geminates→っ, and so on). Sounds Japanese doesn't have are approximated with
the closest mora — `f`→ふぁ行, `v`→ヴァ行, `θ`→さ行 — unless you pass
`--strict`, which rejects them instead.

A few marks carry prosody: a space is an accent-phrase boundary, `,` a short
pause, `.`/`?` end a sentence, and `ꜜ` (U+A71C) marks the pitch downstep.
Pauses are real silence inserted between synthesized phrases, so they
survive the trip to the server. The downstep is shown in `--dry-run` output
as the AquesTalk accent mark (`は'し`), but be aware of one honest
limitation: aquestalk-server's API takes text and re-derives accent from
kana internally, so the exact accent position you specify in IPA is not
forced through. Segmental pronunciation — which sounds, how long — is.

## What is IPA, briefly?

IPA is the International Phonetic Alphabet: a standard set of symbols for
writing down speech sounds, one symbol per sound, regardless of spelling.
Dictionaries use it to show pronunciation, and linguists use it to transcribe
any language. Where ordinary spelling is ambiguous — Japanese 「は」 read as
*wa*, 「今日」 read *kyō*, a name that could be read two ways — IPA says
exactly which sounds you mean.

Two notations matter here. Slashes, `/kʲoː/`, are a broad (phonemic)
transcription: the sounds that distinguish words. Square brackets,
`[kʲoː]`, are a narrow (phonetic) one: closer to what actually comes out of
the mouth, devoiced vowels and all. ipayomi accepts both and treats them the
same.

Japanese in IPA looks like this:

| IPA | kana | note |
|---|---|---|
| `/a i ɯ e o/` | あいうえお | the five vowels; `ɯ` is the unrounded *u* |
| `/kʲoː/` | きょー | `ʲ` palatalises, `ː` lengthens |
| `/ɕi/` `/tɕa/` `/tsɯ/` | し・ちゃ・つ | the sounds romaji writes *shi, cha, tsu* |
| `/ɸɯ/` | ふ | *fu* starts with both lips, not teeth |
| `/ɡakkoː/` | がっこー | a doubled consonant is the small っ |
| `/ɕiɴboː/` | しんぼー | `ɴ` is the moraic nasal ん |
| `/haꜜɕi/` vs `/haɕiꜜ/` | は'し vs はし' | `ꜜ` marks where the pitch drops |

That last row is the classic minimal pair: chopsticks and bridge are both
*hashi*, told apart only by pitch. As noted above, ipayomi shows the
downstep in its conversion but cannot force it through aquestalk-server —
yet.

Typing IPA: on Android, [IPA Keyboard Kai](https://github.com/drkai-lab/ipa-keyboard-kai) is a Japanese-first IPA layout built for exactly this, and Gboard also has an IPA layout (Settings →
Languages → add "International Phonetic Alphabet"; switch with the globe
key), and there is a dedicated
[IPA Keyboard](https://play.google.com/store/apps/details?id=com.edwardgreve.ipakeyboard)
app. On desktop, most IPA characters are in Unicode input methods, or copy
them from a chart and keep a small snippet file of the ones you use.

## How it fits together

```
your text / IPA ──► ipayomi ──HTTP──► aquestalk-server (Windows)
                    IPA→kana            kanji→kana, then AquesTalk DLL
                    phrase pauses       WAV back
```

Long texts are split into sentences and synthesized piece by piece, then
joined into one WAV for playback or saving. Playback uses `winsound` on
Windows, `afplay` on macOS, and `paplay`/`aplay`/`ffplay` on Linux.

## License

MIT, copyright AppWizz Kai. AquesTalk is a trademark of AQUEST Corporation;
this project is not affiliated with or endorsed by AQUEST. The voices come
from your own aquestalk-server installation, under its license — check its
terms before commercial use.

---

## 日本語

ipayomi は、IPA（国際音声記号）での発音指定に対応した日本語の音読ツールです。
普通の日本語文も、発音を固定したい部分だけ IPA で書くこともできます。
声は AquesTalk（いわゆる「ゆっくりボイス」）です。

音声エンジン自体は同梱していません。Windows 上で
[aquestalk-server](https://github.com/Lqm1/aquestalk-server) を別途
インストールして起動し、ipayomi は HTTP 経由でそれを使います。
AquesTalk の DLL は向こうのライセンスのまま向こうに置き、こちらは
依存なしの MIT ライセンスの Python だけ、という分け方です。

```sh
# Windows側で aquestalk-server.exe を起動しておく（ポート8080）
pip install .
ipayomi --check
ipayomi "今日はいい天気ですね。"
ipayomi --ipa "/kʲoː wa iː teŋki da ne/"
ipayomi "今日は{ipa:/iː teŋki/}ですね。"
ipayomi -f book.txt -o book.wav
```

IPA はモーラ単位でかなに変換します。日本語の音素はそのまま対応し、
日本語にない音（f, v, θ など）は近いモーラで近似します
（`--strict` でエラーにできます）。空白はアクセント句の区切り、
`,` は短いポーズ、`.`/`?` は文末、`ꜜ` はピッチの下がり目です。
ポーズは実際に無音を挟むのでそのまま効きます。ただしアクセント位置は、
aquestalk-server の API がテキストを受けて内部でかなからアクセントを
推定し直す作りのため、IPA で指定した位置を強制はできません。
どの音をどれだけ長く読むか、という分節音の指定は効きます。

### IPAとは

IPA（International Phonetic Alphabet、国際音声記号）は、話しことばの音を
表記するための国際標準の記号体系です。綴りとは無関係に「1つの音に1つの記号」
で書くので、辞書の発音表示や言語学の音声転写に使われます。「は」を *wa* と
読む、「今日」を *kyō* と読む、読み方が二通りある名前——そういう綴りだけでは
決まらない部分を、IPA は音そのもので指定できます。

表記は2種類あります。`/kʲoː/` のようなスラッシュは音素表記（語を区別する
音の単位）、`[kʲoː]` のような角括弧は音声表記（無声化など実際の発音に近い
書き方）です。ipayomi はどちらも同じように受け付けます。

日本語を IPA で書くと、たとえばこうなります。

| IPA | かな | 備考 |
|---|---|---|
| `/a i ɯ e o/` | あいうえお | 母音5つ。`ɯ` は唇を丸めない「う」 |
| `/kʲoː/` | きょー | `ʲ` は口蓋化、`ː` は長音 |
| `/ɕi/` `/tɕa/` `/tsɯ/` | し・ちゃ・つ | ローマ字の shi, cha, tsu に当たる音 |
| `/ɸɯ/` | ふ | 「ふ」は歯ではなく両唇で出す |
| `/ɡakkoː/` | がっこー | 子音を重ねると促音「っ」 |
| `/ɕiɴboː/` | しんぼー | `ɴ` は撥音「ん」 |
| `/haꜜɕi/` と `/haɕiꜜ/` | は'し と はし' | `ꜜ` はピッチの下がり目 |

最後の行は有名な最小対立で、「箸」と「橋」はどちらも *hashi* ですが
ピッチの下がる位置で区別されます。前述のとおり、ipayomi は変換結果に
下がり目を表示しますが、aquestalk-server 経由ではまだ強制できません。

IPA の入力について: Android では日本語優先配列の [IPA Keyboard Kai](https://github.com/drkai-lab/ipa-keyboard-kai) があり、Gboard にも IPA 配列が標準で入っています
（設定→言語→「International Phonetic Alphabet」を追加し、地球儀キーで
切り替え）。専用の
[IPA Keyboard](https://play.google.com/store/apps/details?id=com.edwardgreve.ipakeyboard)
というアプリもあります。PC では Unicode 入力か、よく使う記号を小さな
テキストファイルに控えておくのが手軽です。

ライセンスは MIT（AppWizz Kai）。AquesTalk は株式会社アクエストの
商標であり、本プロジェクトは同社と無関係です。商用利用の前に
aquestalk-server 側のライセンス条件を確認してください。
