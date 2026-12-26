package io.github.mkarpowi.mdink;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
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
import java.util.Set;

/** The device's own ears and mouth. It listens to one phrase, and only when the page has asked for it. All on the main thread. */
final class Voice {
    static final int ASK = 9;
    private final Activity a; private final Core.Out out; private final Core core;
    private SpeechRecognizer ears;
    private TextToSpeech mouth;
    private int hearing, saying;  // the number of the turn; 0: none
    private String tongue = "";
    private Runnable first, asked;  // these wait until the mouth is ready: what to say, and which voices there are
    private int mouths, goes;  // the number of the mouth, and of the attempt to speak: later news of an older one does not count
    private String away;  // the language whose voices are being looked after in Android's settings
    private boolean begun, able;  // the mouth has answered; and it can speak

    Voice(Activity a, Core.Out out, Core core) { this.a = a; this.out = out; this.core = core; }

    boolean can() { return SpeechRecognizer.isRecognitionAvailable(a); }

    // ---- listening

    void listen(String lang, int n) {
        hearing = n; tongue = lang;
        if (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, ASK); return; }
        if (ears == null) { ears = SpeechRecognizer.createSpeechRecognizer(a); ears.setRecognitionListener(new Ears()); }
        ears.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true));
    }

    void asked(boolean yes) {
        int n = hearing;
        if (n == 0) return;
        if (yes) { listen(tongue, n); return; }
        hearing = 0;
        out.event("ear", Json.of("n", n, "end", true, "no", true, "why", "Inkwell may not use the microphone. You can allow it in Android's settings"));  // no: it is not to be tried again by itself
    }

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
                    : e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ? "Inkwell may not use the microphone. You can allow it in Android's settings" : "The microphone is not available (" + e + ")");
        }
        @Override public void onReadyForSpeech(Bundle b) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float f) { }
        @Override public void onBufferReceived(byte[] b) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onEvent(int t, Bundle b) { }
    }

    // ---- speaking

    private void wake() {
        if (mouth != null) return;
        final int mine = ++mouths;
        mouth = new TextToSpeech(a, new TextToSpeech.OnInitListener() { @Override public void onInit(int s) {
            if (mine != mouths) return;
            begun = true;  // without any speech engine this comes before the line above has ended
            able = s == TextToSpeech.SUCCESS;
            for (Runnable r : new Runnable[]{first, asked}) if (r != null) a.runOnUiThread(r);
            first = asked = null;
        } });
    }

    void speak(final String text, final String lang, final int n) {
        saying = n;
        wake();
        if (begun && !able) { spoken(n); return; }
        final Runnable go = new Runnable() { @Override public void run() { new Thread("tongue") { @Override public void run() {
            final Locale l = guess(text, Locale.forLanguageTag(lang));
            final android.speech.tts.Voice v = chosen(l);
            a.runOnUiThread(new Runnable() { @Override public void run() { say(text, l, v, n); } });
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

    /** Which voices can read this language? The answer comes as an event. */
    void voices(final String lang) {
        wake();
        final Runnable go = new Runnable() { @Override public void run() { new Thread("voices") { @Override public void run() {
            List<Voices.One> l = new ArrayList<>();
            for (android.speech.tts.Voice v : all()) l.add(new Voices.One(v.getName(), v.getLocale(), v.getQuality(), v.isNetworkConnectionRequired()));
            out.event("voices", Json.of("lang", lang, "all", Json.raw(Voices.list(l, Locale.forLanguageTag(lang)))));
        } }.start(); } };
        if (begun) go.run(); else asked = go;
    }

    /** Those that are on the device, or need nothing but the internet. */
    private List<android.speech.tts.Voice> all() {
        List<android.speech.tts.Voice> l = new ArrayList<>();
        TextToSpeech m = mouth;
        try {
            Set<android.speech.tts.Voice> s = m == null || !able ? null : m.getVoices();
            if (s != null) for (android.speech.tts.Voice v : s) if (v != null && (v.getFeatures() == null || !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))) l.add(v);
        } catch (RuntimeException e) { /* an engine that cannot say: then there is only its usual voice */ }
        return l;
    }

    /** The voice that was chosen for this language, if it is still there. */
    private android.speech.tts.Voice chosen(Locale l) {
        String code = core.get("talk.read." + l.getLanguage());
        if (!code.isEmpty()) for (android.speech.tts.Voice v : all()) if (v.getName().equals(code)) return v;
        return null;
    }

    /** Android's own page for voices: other engines, and more voices to download. */
    void more(String lang) {
        try { away = lang; a.startActivity(new Intent("com.android.settings.TTS_SETTINGS")); }
        catch (ActivityNotFoundException | SecurityException e) { away = null; out.event("problem", Json.quote("Open Android's settings and search for text-to-speech")); }
    }

    /** Inkwell is in front again. If the voices were being looked after, the engine may be another one now. */
    void back() {
        if (away == null) return;
        String l = away;
        away = null;
        hold();
        voices(l);
    }

    private void hold() { if (mouth != null) mouth.shutdown(); mouth = null; first = asked = null; begun = able = false; mouths++; }

    private void say(final String text, final Locale l, final android.speech.tts.Voice v, final int n) {
        if (saying != n || mouth == null) return;
        if (!able) { spoken(n); return; }
        if ((v == null || mouth.setVoice(v) != TextToSpeech.SUCCESS) && mouth.isLanguageAvailable(l) >= TextToSpeech.LANG_AVAILABLE) mouth.setLanguage(l);
        final List<String> parts = cut(text, 1500);
        final String own = ++goes + ":";
        mouth.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            private void end(String id, final boolean bad) {
                if (id == null || !id.startsWith(own)) return;
                final int i = Integer.parseInt(id.substring(own.length()));
                if (bad && v != null || i == parts.size() - 1) a.runOnUiThread(new Runnable() { @Override public void run() {
                    if (!own.equals(goes + ":")) return;
                    if (bad && v != null) say(join(parts, i), l, null, n);  // such as one that needs the internet, without it: the usual voice reads on
                    else spoken(n);
                } });
            }
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { end(id, false); }
            @Override public void onError(String id) { end(id, true); }
        });
        mouth.stop();
        for (int i = 0; i < parts.size(); i++) if (mouth.speak(parts.get(i), TextToSpeech.QUEUE_ADD, null, own + i) != TextToSpeech.SUCCESS) { if (v != null) say(join(parts, i), l, null, n); else spoken(n); return; }
    }

    private static String join(List<String> l, int from) { StringBuilder b = new StringBuilder(); for (String s : l.subList(from, l.size())) b.append(s); return b.toString(); }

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
        hold();
    }
}
