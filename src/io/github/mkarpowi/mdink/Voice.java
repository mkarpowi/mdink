package io.github.mkarpowi.mdink;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.textclassifier.TextClassificationManager;
import android.view.textclassifier.TextLanguage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The device's own ears and mouth. It listens to one phrase, and only when the page has asked for it. All on the main thread. */
final class Voice {
    static final int ASK = 9;
    private final Activity a; private final Core.Out out;
    private SpeechRecognizer ears;
    private TextToSpeech mouth;
    private int hearing, saying;  // the number of the turn; 0: none
    private String tongue = "";
    private Runnable first;  // waits until the mouth is ready
    private boolean begun, able;  // the mouth has answered; and it can speak

    Voice(Activity a, Core.Out out) { this.a = a; this.out = out; }

    boolean can() { return SpeechRecognizer.isRecognitionAvailable(a); }

    // ---- listening

    void listen(String lang, int n) {
        hearing = n; tongue = lang;
        if (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, ASK); return; }
        if (ears == null) { ears = SpeechRecognizer.createSpeechRecognizer(a); ears.setRecognitionListener(new Ears()); }
        ears.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true));
    }

    void asked(boolean yes) { if (hearing != 0) { if (yes) listen(tongue, hearing); else heard(null, "mdink may not use the microphone. You can allow it in Android's settings"); } }

    void deaf() { hearing = 0; if (ears != null) ears.cancel(); }

    private void heard(String got, String why) {
        int n = hearing;
        hearing = 0;
        if (n != 0) out.event("ear", Json.of("n", n, "got", got, "end", true, "why", why));
    }

    private final class Ears implements RecognitionListener {
        private String best(Bundle b) { List<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); return l == null || l.isEmpty() ? "" : l.get(0); }

        @Override public void onPartialResults(Bundle b) { if (hearing != 0 && !best(b).isEmpty()) out.event("ear", Json.of("n", hearing, "got", best(b))); }
        @Override public void onResults(Bundle b) { heard(best(b), null); }
        @Override public void onError(int e) {
            if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) { heard(null, null); return; }  // nobody spoke
            if (ears != null) { ears.destroy(); ears = null; }
            heard(null, e == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || e == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ? "This device does not understand speech in this language yet"
                    : e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || e == SpeechRecognizer.ERROR_SERVER ? "The device's speech service cannot be reached"
                    : e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ? "mdink may not use the microphone. You can allow it in Android's settings" : "The microphone is not available (" + e + ")");
        }
        @Override public void onReadyForSpeech(Bundle b) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float f) { }
        @Override public void onBufferReceived(byte[] b) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onEvent(int t, Bundle b) { }
    }

    // ---- speaking

    void speak(final String text, final String lang, final int n) {
        saying = n;
        if (mouth == null) mouth = new TextToSpeech(a, new TextToSpeech.OnInitListener() { @Override public void onInit(int s) {
            begun = true;  // without any speech engine this comes before the line above has ended
            able = s == TextToSpeech.SUCCESS;
            Runnable r = first;
            first = null;
            if (r != null) a.runOnUiThread(r);
        } });
        if (begun && !able) { spoken(n); return; }
        final Runnable go = new Runnable() { @Override public void run() { new Thread("tongue") { @Override public void run() {
            final Locale l = guess(text, Locale.forLanguageTag(lang));
            a.runOnUiThread(new Runnable() { @Override public void run() { say(text, l, n); } });
        } }.start(); } };
        if (able) go.run(); else first = go;
    }

    /** A text is read in its own language, whichever one is being spoken. */
    private Locale guess(String text, Locale l) {
        try {
            TextLanguage t = a.getSystemService(TextClassificationManager.class).getTextClassifier().detectLanguage(new TextLanguage.Request.Builder(text.length() > 1000 ? text.substring(0, 1000) : text).build());
            if (t.getLocaleHypothesisCount() > 0 && t.getConfidenceScore(t.getLocale(0)) > .6f && !t.getLocale(0).getLanguage().equals(l.getLanguage()) && !t.getLocale(0).getLanguage().equals("und")) return t.getLocale(0).toLocale();
        } catch (RuntimeException e) { /* then as it was asked for */ }
        return l;
    }

    private void say(String text, Locale l, final int n) {
        if (saying != n || mouth == null) return;
        if (!able) { spoken(n); return; }
        if (mouth.isLanguageAvailable(l) >= TextToSpeech.LANG_AVAILABLE) mouth.setLanguage(l);
        mouth.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            private void end(final String id) { if (id != null && id.endsWith("!")) a.runOnUiThread(new Runnable() { @Override public void run() { spoken(Integer.parseInt(id.substring(0, id.length() - 1))); } }); }
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { end(id); }
            @Override public void onError(String id) { end(id); }
        });
        List<String> l1 = cut(text, 1500);
        mouth.stop();
        for (int i = 0; i < l1.size(); i++) if (mouth.speak(l1.get(i), TextToSpeech.QUEUE_ADD, null, n + (i == l1.size() - 1 ? "!" : "")) != TextToSpeech.SUCCESS) { spoken(n); return; }
    }

    /** Long texts in parts that end where a sentence does. */
    private static List<String> cut(String s, int most) {
        List<String> l = new ArrayList<>();
        while (s.length() > most) {
            int i = Math.max(Math.max(s.lastIndexOf(". ", most), s.lastIndexOf("? ", most)), s.lastIndexOf("! ", most)) + 1;
            if (i < most / 3) i = Math.max(s.lastIndexOf(' ', most), most / 3);
            l.add(s.substring(0, i));
            s = s.substring(i);
        }
        l.add(s);
        return l;
    }

    private void spoken(int n) { if (saying == n && n != 0) { saying = 0; out.event("spoke", Json.of("n", n)); } }

    void quiet() { saying = 0; first = null; if (mouth != null && able) mouth.stop(); }

    void close() {
        hearing = saying = 0;
        if (ears != null) { ears.destroy(); ears = null; }
        if (mouth != null) { mouth.shutdown(); mouth = null; begun = able = false; }
    }
}
