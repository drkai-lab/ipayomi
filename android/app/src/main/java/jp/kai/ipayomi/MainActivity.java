// Copyright 2026 AppWizz Kai
// Licensed under the MIT License.
package jp.kai.ipayomi;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * ipayomi for Android: IPA-aware Japanese read-aloud.
 * Synthesis is done by a separately installed aquestalk-server
 * (the AquesTalk engine itself is not bundled), same as desktop ipayomi.
 */
public class MainActivity extends Activity {
    private static final String[] VOICES =
            {"f1", "f2", "m1", "m2", "dvd", "imd1", "jgr", "r1"};
    private EditText textInput;
    private EditText serverInput;
    private CheckBox ipaMode;
    private CheckBox fallbackTts;
    private android.speech.tts.TextToSpeech tts;
    private Spinner voiceSpinner;
    private SeekBar speedBar;
    private TextView status;
    private volatile boolean playing;

    private LinearLayout linesBox;
    private final java.util.List<EditText> lineInputs = new java.util.ArrayList<>();
    private final java.util.List<Button> voiceChips = new java.util.ArrayList<>();
    private int selectedVoice = 0;
    private static final int[] VOICE_COLORS = {
            0xFFC40000, 0xFFE91E63, 0xFF3F51B5, 0xFF009688,
            0xFFFF9800, 0xFF9C27B0, 0xFF4CAF50, 0xFF795548};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences prefs = getSharedPreferences("ipayomi", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 32, 32, 32);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(32, insets.getSystemWindowInsetTop() + 24, 32, 32);
            return insets;
        });
        root.setBackgroundColor(Color.rgb(30, 32, 38));

        // Header like VOICEVOX: app name + play all
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        TextView title = label("ipayomi", 24);
        title.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        header.addView(title);
        Button playAll = new Button(this);
        playAll.setText("▶ すべて再生");
        playAll.setAllCaps(false);
        playAll.setOnClickListener(v -> readAll(prefs));
        header.addView(playAll);
        Button stop = new Button(this);
        stop.setText("■");
        stop.setOnClickListener(v -> { playing = false; });
        header.addView(stop);
        root.addView(header);

        // Voice character chips (VOICEVOX character selector style)
        android.widget.HorizontalScrollView chipScroll =
                new android.widget.HorizontalScrollView(this);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < VOICES.length; i++) {
            Button chip = new Button(this);
            chip.setText(VOICES[i]);
            chip.setAllCaps(false);
            final int index = i;
            chip.setOnClickListener(v -> selectVoice(index));
            voiceChips.add(chip);
            chips.addView(chip);
        }
        chipScroll.addView(chips);
        root.addView(chipScroll);
        selectVoice(0);

        // Text lines, one utterance per row like the VOICEVOX editor
        linesBox = new LinearLayout(this);
        linesBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(linesBox);
        addLine("ゆっくりしていってね。");
        Button add = new Button(this);
        add.setText("＋ 行を追加");
        add.setOnClickListener(v -> addLine(""));
        root.addView(add);

        ipaMode = new CheckBox(this);
        ipaMode.setText("全文をIPAとして読む");
        ipaMode.setTextColor(Color.WHITE);
        root.addView(ipaMode);

        // Parameter sliders (VOICEVOX right-panel style)
        root.addView(label("話速", 13));
        speedBar = new SeekBar(this);
        speedBar.setMax(25);
        speedBar.setProgress(5);
        root.addView(speedBar);

        root.addView(label("aquestalk-server URL", 13));
        serverInput = new EditText(this);
        serverInput.setHint("http://192.168.1.10:8080");
        serverInput.setText(prefs.getString("server", "http://100.79.16.39:8080"));
        serverInput.setTextColor(Color.WHITE);
        serverInput.setHintTextColor(Color.GRAY);
        serverInput.setSingleLine(true);
        root.addView(serverInput);

        Button discover = new Button(this);
        discover.setText("サーバーを自動で探す");
        discover.setAllCaps(false);
        discover.setOnClickListener(v -> discoverServer(prefs));
        root.addView(discover);

        fallbackTts = new CheckBox(this);
        fallbackTts.setText("サーバーが無いとき端末の音声で読む（ゆっくり声ではない）");
        fallbackTts.setTextColor(Color.WHITE);
        fallbackTts.setChecked(true);
        root.addView(fallbackTts);

        status = label("", 14);
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        handleIntent(getIntent());
    }

    private void selectVoice(int index) {
        selectedVoice = index;
        for (int i = 0; i < voiceChips.size(); i++) {
            Button chip = voiceChips.get(i);
            chip.setBackgroundColor(i == index
                    ? VOICE_COLORS[i] : Color.rgb(55, 58, 66));
            chip.setTextColor(Color.WHITE);
        }
    }

    private void addLine(String initial) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 8, 0, 8);
        // Character avatar block, coloured per selected voice
        TextView avatar = label(VOICES[selectedVoice], 14);
        avatar.setGravity(android.view.Gravity.CENTER);
        avatar.setBackgroundColor(VOICE_COLORS[selectedVoice]);
        avatar.setLayoutParams(new LinearLayout.LayoutParams(110, 110));
        row.addView(avatar);
        EditText input = new EditText(this);
        input.setText(initial);
        input.setHint("テキスト / {ipa:/kʲoː/}");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        input.setBackgroundColor(Color.rgb(42, 45, 53));
        input.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(input);
        lineInputs.add(input);
        Button play = new Button(this);
        play.setText("▶");
        play.setOnClickListener(v -> {
            SharedPreferences prefs = getSharedPreferences("ipayomi", MODE_PRIVATE);
            readText(prefs, input.getText().toString());
        });
        row.addView(play);
        Button delete = new Button(this);
        delete.setText("✕");
        delete.setOnClickListener(v -> {
            linesBox.removeView(row);
            lineInputs.remove(input);
        });
        row.addView(delete);
        linesBox.addView(row);
        textInput = input;
    }

    private void readAll(SharedPreferences prefs) {
        StringBuilder all = new StringBuilder();
        for (EditText input : lineInputs) {
            String t = input.getText().toString().trim();
            if (!t.isEmpty()) all.append(t).append("\n");
        }
        readText(prefs, all.toString());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (shared != null) textInput.setText(shared);
        }
    }

    private TextView label(String text, int sp) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(sp);
        tv.setTextColor(Color.WHITE);
        return tv;
    }

    private void setStatus(String msg) {
        runOnUiThread(() -> status.setText(msg));
    }

    private void readText(SharedPreferences prefs, String text) {
        String server = serverInput.getText().toString().trim()
                .replaceAll("/+$", "");
        prefs.edit().putString("server", server).apply();
        String voice = VOICES[selectedVoice];
        double speed = 0.5 + speedBar.getProgress() * 0.1;
        boolean wholeIpa = ipaMode.isChecked();
        playing = true;
        new Thread(() -> {
            try {
                List<Ipa.Phrase> phrases = Ipa.textToPhrases(text, wholeIpa);
                StringBuilder koe = new StringBuilder();
                for (Ipa.Phrase p : phrases) koe.append(p.koe);
                setStatus("読み: " + koe);
                for (Ipa.Phrase phrase : phrases) {
                    if (!playing) break;
                    byte[] wav = synthesize(server, phrase.kana, voice, speed);
                    playWav(wav);
                    if (phrase.pauseMs > 0 && playing)
                        Thread.sleep(phrase.pauseMs);
                }
                setStatus("読み終わりました: " + koe);
            } catch (Exception e) {
                if (fallbackTts.isChecked()) {
                    try {
                        List<Ipa.Phrase> phrases = Ipa.textToPhrases(text, wholeIpa);
                        setStatus("サーバーに繋がらないため端末の音声で読みます");
                        speakOnDevice(phrases);
                        setStatus("読み終わりました（端末の音声）");
                    } catch (Exception e2) {
                        setStatus("エラー: " + e2.getMessage());
                    }
                } else {
                    setStatus("エラー: " + e.getMessage()
                            + "（サーバー自動探索を試してください）");
                }
            }
        }).start();
    }

    private boolean probe(String base) {
        try {
            HttpURLConnection conn = (HttpURLConnection)
                    new URL(base + "/v1/audio/speech").openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setConnectTimeout(1200);
            conn.setReadTimeout(3000);
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write("{\"model\":\"tts-1\",\"input\":\"あ\",\"voice\":\"f1\",\"response_format\":\"wav\"}"
                        .getBytes(StandardCharsets.UTF_8));
            }
            return conn.getResponseCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    /** Find aquestalk-server: saved URL, thx tailnet, then LAN scan. */
    private void discoverServer(SharedPreferences prefs) {
        setStatus("サーバーを探しています…");
        new Thread(() -> {
            java.util.List<String> candidates = new java.util.ArrayList<>();
            candidates.add(serverInput.getText().toString().trim().replaceAll("/+$", ""));
            candidates.add("http://100.79.16.39:8080"); // thx tailnet
            try {
                java.net.InetAddress local = java.net.InetAddress.getLocalHost();
                for (java.net.NetworkInterface ni :
                        java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                    for (java.net.InetAddress addr :
                            java.util.Collections.list(ni.getInetAddresses())) {
                        String host = addr.getHostAddress();
                        if (host != null && host.startsWith("192.168.")) {
                            String prefix = host.substring(0, host.lastIndexOf('.') + 1);
                            for (int i = 1; i < 255; i++)
                                candidates.add("http://" + prefix + i + ":8080");
                        }
                    }
                }
            } catch (Exception ignored) {}
            // Probe in parallel batches; LAN scan must stay quick.
            java.util.concurrent.ExecutorService pool =
                    java.util.concurrent.Executors.newFixedThreadPool(32);
            java.util.List<java.util.concurrent.Future<String>> futures =
                    new java.util.ArrayList<>();
            for (String base : candidates) {
                futures.add(pool.submit(() -> probe(base) ? base : null));
            }
            String found = null;
            for (java.util.concurrent.Future<String> f : futures) {
                try {
                    String r = f.get(6, java.util.concurrent.TimeUnit.SECONDS);
                    if (r != null) { found = r; break; }
                } catch (Exception ignored) {}
            }
            pool.shutdownNow();
            if (found != null) {
                String result = found;
                runOnUiThread(() -> serverInput.setText(result));
                prefs.edit().putString("server", result).apply();
                setStatus("サーバーが見つかりました: " + result);
            } else {
                setStatus("サーバーが見つかりません。PCでaquestalk-serverを起動するか、"
                        + "端末の音声フォールバックを使ってください。");
            }
        }).start();
    }

    private void speakOnDevice(List<Ipa.Phrase> phrases) throws Exception {
        if (tts == null) {
            java.util.concurrent.CountDownLatch latch =
                    new java.util.concurrent.CountDownLatch(1);
            runOnUiThread(() -> tts = new android.speech.tts.TextToSpeech(this, st -> {
                if (st == android.speech.tts.TextToSpeech.SUCCESS)
                    tts.setLanguage(java.util.Locale.JAPANESE);
                latch.countDown();
            }));
            latch.await(5, java.util.concurrent.TimeUnit.SECONDS);
        }
        for (Ipa.Phrase phrase : phrases) {
            if (!playing) break;
            String id = "p" + System.nanoTime();
            tts.speak(phrase.kana, android.speech.tts.TextToSpeech.QUEUE_ADD, null, id);
            while (playing && tts.isSpeaking()) Thread.sleep(80);
            if (phrase.pauseMs > 0 && playing) Thread.sleep(phrase.pauseMs);
        }
    }

    private byte[] synthesize(String server, String input, String voice,
                              double speed) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", "tts-1");
        body.put("input", input);
        body.put("voice", voice);
        body.put("response_format", "wav");
        body.put("speed", speed);
        HttpURLConnection conn = (HttpURLConnection)
                new URL(server + "/v1/audio/speech").openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(30000);
        conn.setDoOutput(true);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        if (code != 200) throw new IllegalStateException("server HTTP " + code);
        try (InputStream is = conn.getInputStream();
             ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[8192];
            int read;
            while ((read = is.read(chunk)) >= 0) buf.write(chunk, 0, read);
            return buf.toByteArray();
        }
    }

    /** Play a PCM WAV (aquestalk-server returns 8kHz mono 16-bit). */
    private void playWav(byte[] wav) throws Exception {
        int sampleRate = 8000, channels = 1, bits = 16, dataOffset = 44;
        // Walk RIFF chunks to find fmt/data instead of assuming offsets.
        for (int i = 12; i + 8 <= wav.length;) {
            String id = new String(wav, i, 4, StandardCharsets.US_ASCII);
            int size = leInt(wav, i + 4);
            if (id.equals("fmt ")) {
                channels = leShort(wav, i + 10);
                sampleRate = leInt(wav, i + 12);
                bits = leShort(wav, i + 22);
            } else if (id.equals("data")) {
                dataOffset = i + 8;
                break;
            }
            i += 8 + size + (size % 2);
        }
        int channelMask = channels == 2
                ? AudioFormat.CHANNEL_OUT_STEREO : AudioFormat.CHANNEL_OUT_MONO;
        int encoding = bits == 8
                ? AudioFormat.ENCODING_PCM_8BIT : AudioFormat.ENCODING_PCM_16BIT;
        int minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask, encoding);
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelMask)
                        .setEncoding(encoding)
                        .build())
                .setBufferSizeInBytes(Math.max(minBuf, wav.length - dataOffset))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build();
        track.write(wav, dataOffset, wav.length - dataOffset);
        track.play();
        long durationMs = (long) (wav.length - dataOffset) * 1000L
                / (sampleRate * channels * (bits / 8));
        long end = System.currentTimeMillis() + durationMs + 100;
        while (playing && System.currentTimeMillis() < end) Thread.sleep(50);
        track.stop();
        track.release();
    }

    private static int leInt(byte[] b, int off) {
        return (b[off] & 0xff) | ((b[off + 1] & 0xff) << 8)
                | ((b[off + 2] & 0xff) << 16) | ((b[off + 3] & 0xff) << 24);
    }

    private static int leShort(byte[] b, int off) {
        return (b[off] & 0xff) | ((b[off + 1] & 0xff) << 8);
    }
}
