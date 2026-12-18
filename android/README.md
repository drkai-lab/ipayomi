# ipayomi for Android

IPA-aware Japanese read-aloud (yukkuri voice) on Android.
Synthesis is done by a separately installed
[aquestalk-server](https://github.com/Lqm1/aquestalk-server) over HTTP —
the AquesTalk engine is not bundled, same as desktop ipayomi.

- Plain Japanese, whole-input IPA mode, and inline `{ipa:/kʲoː/}` spans
- Voices f1 f2 m1 m2 dvd imd1 jgr r1, speed 0.5–3.0
- Receives shared text from other apps
- Server URL is configurable (LAN address of the machine running
  aquestalk-server). Note the server has no authentication: keep it on
  your LAN/tailnet only.

IPA発音指定つき音読のAndroid版です。合成は別途インストールした
aquestalk-server が行います（エンジン自体は同梱していません）。
