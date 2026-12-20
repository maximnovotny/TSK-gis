package cz.diktafon;

import android.annotation.TargetApi;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.RecognitionSupport;
import android.speech.RecognitionSupportCallback;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Přepis WAV souboru systémovým rozpoznáváním řeči (Android 13+, EXTRA_AUDIO_SOURCE).
 * Postup: rozpoznávání v zařízení (je-li zvoleno), pak výchozí služba; vždy nejdřív
 * „segmentovaná“ relace přes celý soubor, a když ji služba neumí, krátké relace po částech
 * se zvukem posílaným v reálném čase. Vše běží na hlavním vlákně kromě zapisovače do roury.
 */
final class Transcriber {

    interface Callback {
        void onProgress(float p);

        /** @param warn null, nebo upozornění, že přepis nemusí být úplný */
        void onDone(String text, String engine, String warn);

        /** @param code kód chyby SpeechRecognizer.ERROR_*, nebo 0 */
        void onError(String msg, String engine, int code);
    }

    private static final int STALL = -100, TIMEOUT = -101;
    private static final long SEC = Pcm.RATE * 2L; // bajtů za sekundu

    private final Context ctx;
    private final File wav;
    private final String lang;
    private final Callback cb;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final StringBuilder text = new StringBuilder();
    /**
     * Kroky: {0 = v zařízení / 1 = výchozí služba / 2+ = další služba z others,
     *         1 = segmentovaně / 0 = po částech, 1 = výchozí služba v režimu offline}.
     */
    private final List<int[]> plan = new ArrayList<>();
    /** Další nainstalované služby rozpoznávání (záloha, když výchozí selže). */
    private final List<ComponentName> others;
    /** Poslední chyba každé vyzkoušené služby (pro hlášení). */
    private final Map<String, Integer> tried = new LinkedHashMap<>();
    private final Locale locale;
    private final boolean preferOffline;

    private int step = -1, session, lastErr, stuck;
    private long total, pos, speechEndAt = -1, segWritten = -1, lastEvent;
    private boolean finished, segText;
    private String engine = "";
    private SpeechRecognizer rec;
    private ParcelFileDescriptor readFd;
    private Writer writer;

    Transcriber(Context c, File wav, String lang, boolean preferOffline, Callback cb) {
        this.ctx = c.getApplicationContext();
        this.wav = wav;
        this.lang = lang;
        this.cb = cb;
        this.locale = Locale.forLanguageTag(lang);
        this.preferOffline = preferOffline;
        if (Build.VERSION.SDK_INT >= 33) {
            if (preferOffline && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) {
                plan.add(new int[]{0, 1, 0});
                plan.add(new int[]{0, 0, 0});
            }
            if (SpeechRecognizer.isRecognitionAvailable(ctx)) {
                plan.add(new int[]{1, 1, 0});
                plan.add(new int[]{1, 0, 0});
            }
        }
        others = Build.VERSION.SDK_INT >= 33 ? otherServices(ctx) : new ArrayList<>();
        for (int k = 0; k < others.size(); k++) {
            plan.add(new int[]{2 + k, 1, 0});
            plan.add(new int[]{2 + k, 0, 0});
        }
    }

    void start() {
        if (Build.VERSION.SDK_INT < 33) {
            fail("Přepis nahrávek potřebuje Android 13 nebo novější.");
            return;
        }
        if (plan.isEmpty()) {
            fail("V telefonu chybí služba rozpoznávání řeči. Nainstaluj nebo zapni aplikaci Google (Rozpoznávání a syntéza řeči).");
            return;
        }
        total = Math.max(0, wav.length() - Pcm.HEADER);
        if (total < SEC / 4) {
            fail("Nahrávka je prázdná.");
            return;
        }
        // Tichá nahrávka (ztlumený mikrofon během hovoru) by se jinak zbytečně přepisovala dlouhé minuty.
        new Thread(() -> {
            int peak = peakOf(wav);
            main.post(() -> {
                if (finished) return;
                if (peak >= 0 && peak < 120) fail("Nahrávka je tichá – telefon mikrofon během hovoru nejspíš ztlumil. Zkus hlasitý odposlech nebo nahrávání hovorů přímo v telefonu.");
                else probeDefault();
            });
        }, "kontrola-ticha").start();
    }

    /**
     * Zjistí, jestli má výchozí služba jazyk stažený pro přepis bez internetu (např. Rozpoznávání řeči
     * od Googlu). Pokud ano, přidá kroky v režimu offline: některé služby přepis souboru umí jen tak.
     */
    @TargetApi(33)
    private void probeDefault() {
        int at = -1;
        for (int k = 0; k < plan.size(); k++) if (plan.get(k)[0] == 1) { at = k; break; }
        if (at < 0) {
            nextStep(false);
            return;
        }
        final int insertAt = at;
        final boolean[] done = {false};
        final SpeechRecognizer[] r = {null};
        Runnable go = () -> {
            if (done[0]) return;
            done[0] = true;
            if (r[0] != null) r[0].destroy();
            if (!finished) nextStep(false);
        };
        try {
            r[0] = SpeechRecognizer.createSpeechRecognizer(ctx);
            r[0].checkRecognitionSupport(intent(lang), ctx.getMainExecutor(), new RecognitionSupportCallback() {
                @Override
                public void onSupportResult(RecognitionSupport sup) {
                    if (!done[0] && has(sup.getInstalledOnDeviceLanguages(), lang)) {
                        // offline kroky před online, nebo za ně, když uživatel offline přepis vypnul
                        int pos = Math.min(preferOffline ? insertAt : insertAt + 2, plan.size());
                        plan.add(pos, new int[]{1, 0, 1});
                        plan.add(pos, new int[]{1, 1, 1});
                    }
                    go.run();
                }

                @Override
                public void onError(int error) {
                    go.run();
                }
            });
        } catch (RuntimeException e) {
            go.run();
            return;
        }
        main.postDelayed(go, 4000);
    }

    /** Zruší přepis; volající dostane onError. */
    void cancel() {
        if (finished) return;
        closeSession();
        fail("Přepis zrušen.");
    }

    // ------------------------------------------------------------------ řízení kroků

    private void nextStep(boolean skipEngine) {
        closeSession();
        int prevEngine = step >= 0 ? key(plan.get(step)) : -1;
        step++;
        while (skipEngine && step < plan.size() && key(plan.get(step)) == prevEngine) step++;
        if (step >= plan.size()) {
            String why = errorText(lastErr);
            if (text.length() > 0) finish("Přepis nemusí být úplný: " + why);
            else fail(why + report(), lastErr);
            return;
        }
        startSession();
    }

    private boolean segmented() {
        return plan.get(step)[1] == 1;
    }

    private boolean onDevice() {
        return plan.get(step)[0] == 0;
    }

    /** Služba a režim kroku (segmentace stranou). */
    private static int key(int[] e) {
        return e[0] * 2 + e[2];
    }

    private String engineName(int[] e) {
        if (e[0] == 0) return "v zařízení";
        if (e[0] == 1) return "výchozí služba " + servicePackage(ctx) + (e[2] == 1 ? " offline" : "");
        return "služba (" + others.get(e[0] - 2).getPackageName() + ")";
    }

    private void err(int code) {
        lastErr = code;
        if (step >= 0 && step < plan.size()) tried.put(engineName(plan.get(step)), code);
    }

    /** Doplněk chybové hlášky: co všechno se zkoušelo a jak to dopadlo. */
    private String report() {
        StringBuilder b = new StringBuilder();
        if (tried.size() > 1) {
            b.append("\nZkoušeno: ");
            boolean first = true;
            for (Map.Entry<String, Integer> e : tried.entrySet()) {
                if (!first) b.append(" · ");
                first = false;
                b.append(e.getKey()).append(" – ").append(shortError(e.getValue()));
            }
            b.append('.');
        }
        Integer dev = tried.get("v zařízení");
        boolean triedOffline = false;
        for (String k : tried.keySet()) if (k.endsWith(" offline")) triedOffline = true;
        boolean devLang = dev != null && (dev == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE || dev == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED);
        if (!triedOffline && (devLang || tried.containsValue(SpeechRecognizer.ERROR_SERVER_DISCONNECTED))) {
            b.append("\nPomoct může stažení jazyka: Nastavení → Přepisovat v telefonu → Stáhnout, pak Zkusit znovu.");
        }
        return b.toString();
    }

    /** Pokračuje po částech stejnou službou od pozice pos. */
    private void continueChunked() {
        closeSession();
        if (pos >= total - SEC / 2) {
            finish(null);
            return;
        }
        if (segmented()) {
            int[] cur = plan.get(step);
            plan.set(step, new int[]{cur[0], 0, cur[2]});
            // odstraní případný následující stejný krok po částech
            if (step + 1 < plan.size() && key(plan.get(step + 1)) == key(cur) && plan.get(step + 1)[1] == 0) plan.remove(step + 1);
        }
        startSession();
    }

    @TargetApi(33) // volá se jen z nextStep(), kam se bez Androidu 13 nedojde (viz start())
    private void startSession() {
        boolean seg = segmented(), dev = onDevice();
        int eng = plan.get(step)[0];
        boolean offline = dev || plan.get(step)[2] == 1;
        engine = engineName(plan.get(step)) + (seg ? "" : ", po částech");
        ParcelFileDescriptor[] p;
        try {
            p = ParcelFileDescriptor.createPipe();
        } catch (IOException e) {
            err(SpeechRecognizer.ERROR_CLIENT);
            nextStep(true);
            return;
        }
        readFd = p[0];
        try {
            rec = dev ? SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
                    : eng == 1 ? SpeechRecognizer.createSpeechRecognizer(ctx)
                    : SpeechRecognizer.createSpeechRecognizer(ctx, others.get(eng - 2));
        } catch (RuntimeException e) {
            try {
                p[1].close();
            } catch (IOException ignored) {
            }
            err(SpeechRecognizer.ERROR_CLIENT);
            nextStep(true);
            return;
        }
        final int my = ++session;
        rec.setRecognitionListener(new Listener(my));
        Intent i = intent(lang);
        i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, p[0]);
        i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1);
        i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT);
        i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, Pcm.RATE);
        if (offline) i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        if (seg) i.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE);
        speechEndAt = -1;
        segWritten = -1;
        segText = false;
        lastEvent = SystemClock.elapsedRealtime();
        writer = new Writer(p[1], pos, !seg);
        writer.start();
        try {
            rec.startListening(i);
        } catch (RuntimeException e) {
            err(SpeechRecognizer.ERROR_CLIENT);
            nextStep(true);
            return;
        }
        main.removeCallbacks(tick);
        main.postDelayed(tick, 1000);
    }

    private void closeSession() {
        session++;
        main.removeCallbacks(tick);
        if (rec != null) {
            try {
                rec.cancel();
            } catch (RuntimeException ignored) {
            }
            try {
                rec.destroy();
            } catch (RuntimeException ignored) {
            }
            rec = null;
        }
        final Writer w = writer;
        final ParcelFileDescriptor r = readFd;
        writer = null;
        readFd = null;
        if (w != null) w.stop = true;
        if (r != null) {
            // Dočte rouru, aby se zapisovač odblokoval a skončil; pak ji zavře.
            Thread t = new Thread(() -> {
                byte[] buf = new byte[8192];
                try (InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(r)) {
                    //noinspection StatementWithEmptyBody
                    while (in.read(buf) > 0) {
                    }
                } catch (IOException ignored) {
                }
            }, "roura-uklid");
            t.setDaemon(true);
            t.start();
        }
    }

    private void finish(String warn) {
        if (finished) return;
        finished = true;
        closeSession();
        String out = text.toString().trim();
        if (out.isEmpty()) cb.onError("V nahrávce nebyla rozpoznána žádná řeč.", engine, SpeechRecognizer.ERROR_NO_MATCH);
        else cb.onDone(out, engine, warn);
    }

    private void fail(String msg) {
        fail(msg, 0);
    }

    private void fail(String msg, int code) {
        if (finished) return;
        finished = true;
        closeSession();
        final String e = engine;
        main.post(() -> cb.onError(msg, e, code));
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            Writer w = writer;
            if (finished || w == null) return;
            long now = SystemClock.elapsedRealtime();
            cb.onProgress(Math.min(1f, (float) w.written / total));
            if (!w.done) {
                if (now - Math.max(w.lastProgress, lastEvent) > (w.paced ? 15000 : 25000)) {
                    sessionError(STALL);
                    return;
                }
            } else if (now - Math.max(w.doneAt, lastEvent) > 60000) {
                sessionError(TIMEOUT);
                return;
            }
            main.postDelayed(this, 1000);
        }
    };

    // ------------------------------------------------------------------ události rozpoznávání

    private void addSegment(Bundle b) {
        if (b == null) return;
        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (r == null || r.isEmpty() || r.get(0) == null) return;
        String s = r.get(0).trim();
        if (s.isEmpty()) return;
        s = s.substring(0, 1).toUpperCase(locale) + s.substring(1);
        char last = s.charAt(s.length() - 1);
        if (Character.isLetterOrDigit(last)) s += ".";
        if (text.length() > 0) text.append(' ');
        text.append(s);
    }

    private void onSegment(Bundle b) {
        lastEvent = SystemClock.elapsedRealtime();
        int before = text.length();
        addSegment(b);
        if (text.length() > before) segText = true;
        if (writer != null) segWritten = writer.written;
    }

    private void onEndOfSegmented() {
        Writer w = writer;
        if (w != null && w.eof) {
            finish(null);
            return;
        }
        // Služba skončila dřív, než dostala celý soubor: zbytek po částech.
        pos = Math.max(pos, (segWritten >= 0 ? segWritten : pos) - 3 * SEC);
        continueChunked();
    }

    private void onResults(Bundle b) {
        lastEvent = SystemClock.elapsedRealtime();
        Writer w = writer;
        if (segmented()) {
            if (segText) {
                // Část už přišla po segmentech, zbytek služba neumí: dál po částech.
                addSegment(b);
                pos = Math.max(pos, (segWritten >= 0 ? segWritten : pos) - 3 * SEC);
            }
            // Jinak služba segmenty neumí; pozice v rychle plněné rouře je nespolehlivá,
            // proto začne znovu od stejného místa po částech v reálném čase.
            continueChunked();
            return;
        }
        addSegment(b);
        stuck = 0;
        long end = speechEndAt >= 0 ? speechEndAt - SEC * 3 / 10 : (w != null ? w.written : pos) - SEC;
        pos = Math.max(pos + SEC, end);
        if (w != null && w.eof && pos >= w.written - SEC) {
            finish(null);
            return;
        }
        continueChunked();
    }

    private void sessionError(int code) {
        lastEvent = SystemClock.elapsedRealtime();
        err(code);
        Writer w = writer;
        boolean noSpeech = code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
        if (segmented()) {
            if (segText) {
                if (noSpeech && w != null && w.eof) {
                    finish(null);
                    return;
                }
                pos = Math.max(pos, (segWritten >= 0 ? segWritten : pos) - 3 * SEC);
                continueChunked();
                return;
            }
            if (noSpeech) {
                // Bez segmentů: buď služba segmenty neumí, nebo opravdu ticho. Ověří po částech.
                continueChunked();
                return;
            }
            boolean lang = code == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || code == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                    || code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS;
            nextStep(lang);
            return;
        }
        if (noSpeech) {
            long written = w != null ? w.written : pos;
            // Služba skončila, aniž by z roury něco přečetla (poslouchá asi mikrofon místo souboru).
            if (w != null && written - w.from < 70_000 && ++stuck >= 3) {
                nextStep(true);
                return;
            }
            long end = speechEndAt >= 0 ? speechEndAt - SEC * 3 / 10 : written - SEC;
            pos = Math.max(pos + SEC, end);
            if (w != null && w.eof && pos >= written - SEC) {
                finish(null);
                return;
            }
            continueChunked();
            return;
        }
        if (code == TIMEOUT && text.length() > 0 && w != null && w.eof) {
            finish(null);
            return;
        }
        nextStep(true);
    }

    private final class Listener implements RecognitionListener {
        private final int my;

        Listener(int my) {
            this.my = my;
        }

        private boolean live() {
            return my == session && !finished;
        }

        @Override
        public void onReadyForSpeech(Bundle params) {
            if (live()) lastEvent = SystemClock.elapsedRealtime();
        }

        @Override
        public void onBeginningOfSpeech() {
            if (live()) lastEvent = SystemClock.elapsedRealtime();
        }

        @Override
        public void onRmsChanged(float rmsdB) {
        }

        @Override
        public void onBufferReceived(byte[] buffer) {
        }

        @Override
        public void onEndOfSpeech() {
            if (!live()) return;
            lastEvent = SystemClock.elapsedRealtime();
            if (writer != null) speechEndAt = writer.written;
        }

        @Override
        public void onError(int error) {
            if (live()) sessionError(error);
        }

        @Override
        public void onResults(Bundle results) {
            if (live()) Transcriber.this.onResults(results);
        }

        @Override
        public void onPartialResults(Bundle partialResults) {
            if (live()) lastEvent = SystemClock.elapsedRealtime();
        }

        @Override
        public void onEvent(int eventType, Bundle params) {
        }

        @Override
        public void onSegmentResults(Bundle segmentResults) {
            if (live()) onSegment(segmentResults);
        }

        @Override
        public void onEndOfSegmentedSession() {
            if (live()) onEndOfSegmented();
        }
    }

    /** Posílá zvuk z WAV do roury; po částech tempem reálného času. */
    private final class Writer extends Thread {
        final ParcelFileDescriptor fd;
        final long from;
        final boolean paced;
        volatile long written, lastProgress = SystemClock.elapsedRealtime(), doneAt;
        volatile boolean done, eof, stop;

        Writer(ParcelFileDescriptor fd, long from, boolean paced) {
            super("roura-zapis");
            setDaemon(true);
            this.fd = fd;
            this.from = Math.max(0, from & ~1L);
            this.paced = paced;
            this.written = this.from;
        }

        @Override
        public void run() {
            try (RandomAccessFile in = new RandomAccessFile(wav, "r");
                 OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(fd)) {
                in.seek(Pcm.HEADER + from);
                byte[] buf = new byte[3200];
                long t0 = SystemClock.elapsedRealtime(), sent = 0;
                int n;
                while (!stop && (n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    sent += n;
                    written = from + sent;
                    lastProgress = SystemClock.elapsedRealtime();
                    if (paced) {
                        long wait = t0 + sent / Pcm.BYTES_PER_MS - SystemClock.elapsedRealtime();
                        if (wait > 0) Thread.sleep(wait);
                    }
                }
                if (!stop) eof = true;
            } catch (IOException | InterruptedException ignored) {
                // roura zavřená druhou stranou
            }
            doneAt = SystemClock.elapsedRealtime();
            done = true;
        }
    }

    // ------------------------------------------------------------------ pomocné

    static Intent intent(String lang) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, "cz.diktafon");
        return i;
    }

    /**
     * Ostatní služby rozpoznávání kromě výchozí, aplikace Google jako první.
     * Výchozí služba (často Rozpoznávání řeči od Googlu) na některých telefonech přepis souboru neumí.
     */
    @SuppressWarnings("deprecation")
    static List<ComponentName> otherServices(Context c) {
        List<ComponentName> out = new ArrayList<>();
        ComponentName def = null;
        try {
            String s = Settings.Secure.getString(c.getContentResolver(), "voice_recognition_service");
            if (s != null && !s.isEmpty()) def = ComponentName.unflattenFromString(s);
        } catch (RuntimeException ignored) {
        }
        List<ResolveInfo> list;
        try {
            list = c.getPackageManager().queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), 0);
        } catch (RuntimeException e) {
            return out;
        }
        for (ResolveInfo ri : list) {
            if (ri.serviceInfo == null || !ri.serviceInfo.exported && !c.getPackageName().equals(ri.serviceInfo.packageName)) continue;
            ComponentName cn = new ComponentName(ri.serviceInfo.packageName, ri.serviceInfo.name);
            if (cn.equals(def) || c.getPackageName().equals(cn.getPackageName())) continue;
            if (GOOGLE_APP.equals(cn.getPackageName())) out.add(0, cn);
            else out.add(cn);
        }
        while (out.size() > 3) out.remove(out.size() - 1);
        return out;
    }

    private static final String GOOGLE_APP = "com.google.android.googlequicksearchbox";

    /** Krátký popis chyby do přehledu vyzkoušených služeb. */
    private static String shortError(int code) {
        switch (code) {
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
            case SpeechRecognizer.ERROR_NETWORK:
                return "bez sítě (" + code + ")";
            case SpeechRecognizer.ERROR_SERVER_DISCONNECTED:
                return "spadla (11)";
            case SpeechRecognizer.ERROR_CLIENT:
                return "odmítla soubor (5)";
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
                return "neumí češtinu (12)";
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                return "jazyk nestažen (13)";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "nic nerozpoznala";
            case STALL:
                return "nečte soubor";
            case TIMEOUT:
                return "neodpověděla";
            default:
                return "kód " + code;
        }
    }

    /** Balíček výchozí služby rozpoznávání (pro diagnostiku). */
    static String servicePackage(Context c) {
        try {
            String s = Settings.Secure.getString(c.getContentResolver(), "voice_recognition_service");
            if (s == null || s.isEmpty()) return "";
            int slash = s.indexOf('/');
            return "(" + (slash > 0 ? s.substring(0, slash) : s) + ")";
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static int peakOf(File f) {
        byte[] buf = new byte[64 * 1024];
        int peak = 0;
        try (InputStream in = new FileInputStream(f)) {
            long skip = Pcm.HEADER;
            while (skip > 0) skip -= in.skip(skip);
            int n;
            while ((n = in.read(buf)) > 0) {
                peak = Math.max(peak, Pcm.peak(buf, n & ~1));
                if (peak >= 120) break;
            }
        } catch (IOException e) {
            return -1;
        }
        return peak;
    }

    static String errorText(int code) {
        switch (code) {
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
            case SpeechRecognizer.ERROR_NETWORK:
                return "Chyba sítě – přepis online potřebuje internet (kód " + code + ").";
            case SpeechRecognizer.ERROR_SERVER_DISCONNECTED:
                return "Služba rozpoznávání řeči se při přepisu souboru odpojila (kód 11).";
            case SpeechRecognizer.ERROR_AUDIO:
                return "Služba rozpoznávání nepřečetla zvuk (kód 3).";
            case SpeechRecognizer.ERROR_SERVER:
                return "Chyba serveru rozpoznávání (kód 4).";
            case SpeechRecognizer.ERROR_CLIENT:
                return "Služba rozpoznávání odmítla přepis souboru (kód 5).";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "V nahrávce nebyla rozpoznána řeč.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "Rozpoznávání řeči je zaneprázdněné, zkus to za chvíli (kód 8).";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Služba rozpoznávání nemá potřebná oprávnění (kód 9). Zkus přepis spustit znovu s otevřenou aplikací.";
            case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS:
                return "Příliš mnoho požadavků na rozpoznávání, zkus to později (kód 10).";
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
                return "Zvolený jazyk služba nepodporuje (kód 12).";
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                return "Jazyk pro přepis v zařízení není stažený (kód 13).";
            case STALL:
                return "Služba rozpoznávání nečte zvuk ze souboru – tento telefon přepis nahrávek nejspíš nepodporuje.";
            case TIMEOUT:
                return "Služba rozpoznávání neodpověděla.";
            default:
                return "Přepis se nezdařil (kód " + code + ").";
        }
    }

    // ------------------------------------------------------------------ jazykový model v zařízení

    private static boolean has(List<String> l, String lang) {
        if (l == null) return false;
        String want = Locale.forLanguageTag(lang).getLanguage();
        for (String s : l) {
            if (s != null && Locale.forLanguageTag(s.replace('_', '-')).getLanguage().equals(want)) return true;
        }
        return false;
    }

    /** Stáhnout jazyk do výchozí služby (true), nebo do služby pro přepis v zařízení (false). Nastaví checkModel. */
    private static volatile boolean modelViaDefault;

    /**
     * Stav offline modelu pro jazyk: installed | pending | available | unsupported | unavailable | error.
     * Nejdřív se ptá služby pro přepis v zařízení; když jazyk neumí, zeptá se výchozí služby
     * (na Pixelu umí češtinu offline jen Rozpoznávání řeči od Googlu).
     */
    static void checkModel(Context c, String lang, Consumer<String> out) {
        if (Build.VERSION.SDK_INT < 33) {
            JSONObject o = new JSONObject();
            Store.put(o, "state", "unavailable");
            out.accept(o.toString());
            return;
        }
        boolean dev = SpeechRecognizer.isOnDeviceRecognitionAvailable(c);
        check(c, lang, dev, first -> {
            String st = first.optString("state");
            if (dev && ("installed".equals(st) || "pending".equals(st) || "available".equals(st))) {
                modelViaDefault = false;
                out.accept(first.toString());
                return;
            }
            check(c, lang, false, second -> {
                String st2 = second.optString("state");
                boolean useSecond = "installed".equals(st2) || "pending".equals(st2) || "available".equals(st2);
                modelViaDefault = useSecond;
                out.accept((useSecond || !dev ? second : first).toString());
            });
        });
    }

    @TargetApi(33)
    private static void check(Context c, String lang, boolean onDevice, Consumer<JSONObject> out) {
        JSONObject o = new JSONObject();
        Store.put(o, "service", servicePackage(c));
        Store.put(o, "sdk", Build.VERSION.SDK_INT);
        Store.put(o, "via", onDevice ? "device" : "default");
        if (!onDevice && !SpeechRecognizer.isRecognitionAvailable(c)) {
            Store.put(o, "state", "unavailable");
            out.accept(o);
            return;
        }
        final SpeechRecognizer r;
        try {
            r = onDevice ? SpeechRecognizer.createOnDeviceSpeechRecognizer(c) : SpeechRecognizer.createSpeechRecognizer(c);
        } catch (RuntimeException e) {
            Store.put(o, "state", "unavailable");
            out.accept(o);
            return;
        }
        final boolean[] done = {false};
        Handler h = new Handler(Looper.getMainLooper());
        Runnable timeout = () -> {
            if (done[0]) return;
            done[0] = true;
            Store.put(o, "state", "error");
            r.destroy();
            out.accept(o);
        };
        try {
            r.checkRecognitionSupport(intent(lang), c.getMainExecutor(), new RecognitionSupportCallback() {
                @Override
                public void onSupportResult(RecognitionSupport s) {
                    if (done[0]) return;
                    done[0] = true;
                    h.removeCallbacks(timeout);
                    String st = has(s.getInstalledOnDeviceLanguages(), lang) ? "installed"
                            : has(s.getPendingOnDeviceLanguages(), lang) ? "pending"
                            : has(s.getSupportedOnDeviceLanguages(), lang) ? "available" : "unsupported";
                    Store.put(o, "state", st);
                    Store.put(o, "online", has(s.getOnlineLanguages(), lang));
                    r.destroy();
                    out.accept(o);
                }

                @Override
                public void onError(int error) {
                    if (done[0]) return;
                    done[0] = true;
                    h.removeCallbacks(timeout);
                    Store.put(o, "state", "error");
                    Store.put(o, "code", error);
                    r.destroy();
                    out.accept(o);
                }
            });
        } catch (RuntimeException e) {
            timeout.run();
            return;
        }
        h.postDelayed(timeout, 5000);
    }

    /** Požádá systém o stažení offline modelu jazyka (stahuje se na pozadí). */
    static boolean downloadModel(Context c, String lang) {
        if (Build.VERSION.SDK_INT < 33) return false;
        boolean viaDefault = modelViaDefault || !SpeechRecognizer.isOnDeviceRecognitionAvailable(c);
        try {
            SpeechRecognizer r = viaDefault ? SpeechRecognizer.createSpeechRecognizer(c) : SpeechRecognizer.createOnDeviceSpeechRecognizer(c);
            r.triggerModelDownload(intent(lang));
            new Handler(Looper.getMainLooper()).postDelayed(r::destroy, 10000);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
