package cz.frezovani.sklony;

import android.content.Context;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

/** Hlasové hlášení česky (syntéza řeči v telefonu, bez internetu, pokud je čeština stažená). */
final class Voice implements TextToSpeech.OnInitListener {
    private final Context ctx;
    private final TextToSpeech tts;
    private boolean ready;

    Voice(Context c) {
        ctx = c.getApplicationContext();
        tts = new TextToSpeech(ctx, this);
    }

    @Override
    public void onInit(int status) {
        if (status != TextToSpeech.SUCCESS) return;
        int r = tts.setLanguage(new Locale("cs", "CZ"));
        ready = r >= TextToSpeech.LANG_AVAILABLE;
        if (!ready) {
            Ui.longToast(ctx, "Hlasové hlášení: v telefonu chybí čeština pro převod textu na řeč "
                    + "(Nastavení → Jazyk → Převod textu na řeč).");
        }
    }

    void say(String text) {
        if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sklony");
    }

    void shutdown() {
        ready = false;
        tts.shutdown();
    }
}
