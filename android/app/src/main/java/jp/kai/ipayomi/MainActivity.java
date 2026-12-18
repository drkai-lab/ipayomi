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
    private Spinner voiceSpinner;
    private SeekBar speedBar;
    private TextView status;
    private volatile boolean playing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences prefs = getSharedPreferences("ipayomi", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(40, 40, 40, 40);
        root.setBackgroundColor(Color.rgb(24, 24, 28));

        TextView title = label("ipayomi", 28);
        root.addView(title);
        root.addView(label("IPA発音指定つき音読（aquestalk-server連携）", 14));

        textInput = new EditText(this);
        textInput.setHint("読むテキスト。{ipa:/kʲoː/} のようにIPA指定も可");
        textInput.setTextColor(Color.WHITE);
        textInput.setHintTextColor(Color.GRAY);
        textInput.setMinLines(4);
        textInput.setGravity(android.view.Gravity.TOP);
        root.addView(textInput);

        ipaMode = new CheckBox(this);
        ipaMode.setText("全文をIPAとして読む");
        ipaMode.setTextColor(Color.WHITE);
        root.addView(ipaMode);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        voiceSpinner = new Spinner(this);
        voiceSpinner.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, VOICES));
        row.addView(voiceSpinner);
        speedBar = new SeekBar(this);
        speedBar.setMax(25); // 0.5 .. 3.0 in 0.1 steps
        speedBar.setProgress(5); // 1.0
        speedBar.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(speedBar);
        root.addView(row);
        root.addView(label("声種 / 速度", 12));

        serverInput = new EditText(this);
        serverInput.setHint("aquestalk-server URL (例 http://192.168.1.10:8080)");
        serverInput.setText(prefs.getString("server", "http://localhost:8080"));
        serverInput.setTextColor(Color.WHITE);
        serverInput.setHintTextColor(Color.GRAY);
        serverInput.setSingleLine(true);
        root.addView(serverInput);

        Button read = new Button(this);
        read.setText("読む");
        read.setOnClickListener(v -> readAloud(prefs));
        root.addView(read);

        Button stop = new Button(this);
        stop.setText("止める");
        stop.setOnClickListener(v -> { playing = false; });
        root.addView(stop);

        status = label("", 14);
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);

        handleIntent(getIntent());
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

    private void readAloud(SharedPreferences prefs) {
        String text = textInput.getText().toString();
        String server = serverInput.getText().toString().trim()
                .replaceAll("/+$", "");
        prefs.edit().putString("server", server).apply();
        String voice = VOICES[voiceSpinner.getSelectedItemPosition()];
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
                setStatus("エラー: " + e.getMessage());
            }
        }).start();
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
