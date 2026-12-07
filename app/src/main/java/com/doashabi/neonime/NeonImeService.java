package com.doashabi.neonime;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.inputmethodservice.InputMethodService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Toast;
import java.util.ArrayList;

public class NeonImeService extends InputMethodService implements NeonKeyboardView.KeyListener {
    static NeonImeService runningInstance;
    private NeonKeyboardView keyboard;
    private boolean persian = true;
    private boolean shifted = false;
    private boolean voiceRequested = false;
    private SpeechRecognizer speechRecognizer;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable restartListening = this::startRecognitionSession;

    @Override public void onCreate() {
        super.onCreate();
        runningInstance=this;
    }

    @Override public View onCreateInputView() {
        keyboard = new NeonKeyboardView(this);
        keyboard.setListener(this);
        keyboard.setLanguage(persian);
        return keyboard;
    }

    @Override public void onStartInput(EditorInfo attribute, boolean restarting) {
        super.onStartInput(attribute, restarting);
        shifted = false;
        if (keyboard != null) keyboard.setShifted(false);
    }

    @Override public void onFinishInput() {
        stopVoiceInput(false);
        super.onFinishInput();
    }

    @Override public void onDestroy() {
        stopVoiceInput(false);
        if (runningInstance == this) runningInstance=null;
        super.onDestroy();
    }

    @Override public void onKey(String value, int type) {
        if (type == NeonKeyboardView.VOICE) {
            toggleVoiceInput();
            return;
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        switch (type) {
            case NeonKeyboardView.LANG:
                persian = !persian;
                if (keyboard != null) keyboard.setLanguage(persian);
                break;
            case NeonKeyboardView.SHIFT:
                shifted = !shifted;
                if (keyboard != null) keyboard.setShifted(shifted);
                break;
            case NeonKeyboardView.DELETE:
                if (!ic.deleteSurroundingText(1, 0)) {
                    ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL));
                    ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL));
                }
                break;
            case NeonKeyboardView.SPACE:
                ic.commitText(" ", 1);
                clearShift();
                break;
            case NeonKeyboardView.ENTER:
                EditorInfo info = getCurrentInputEditorInfo();
                int action = info == null ? EditorInfo.IME_ACTION_NONE : info.imeOptions & EditorInfo.IME_MASK_ACTION;
                if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED)
                    ic.performEditorAction(action);
                else ic.commitText("\n", 1);
                break;
            case NeonKeyboardView.COPY:
                ic.performContextMenuAction(android.R.id.copy);
                break;
            case NeonKeyboardView.PASTE:
                ic.performContextMenuAction(android.R.id.paste);
                break;
            case NeonKeyboardView.CUT:
                ic.performContextMenuAction(android.R.id.cut);
                break;
            case NeonKeyboardView.SELECT_ALL:
                ic.performContextMenuAction(android.R.id.selectAll);
                break;
            case NeonKeyboardView.EMOJI:
                ic.commitText(value, 1);
                break;
            case NeonKeyboardView.NUMBERS:
                if (keyboard != null) keyboard.toggleNumeric();
                break;
            case NeonKeyboardView.TEXT:
                ic.commitText(value, 1);
                clearShift();
                break;
        }
    }

    private void toggleVoiceInput() {
        if (voiceRequested) {
            stopVoiceInput(true);
            return;
        }
        boolean disclosed=getSharedPreferences("voice_input", MODE_PRIVATE).getBoolean("disclosure_accepted", false);
        boolean permitted=checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        if (!disclosed || !permitted) {
            Intent intent=new Intent(this, VoiceConsentActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            return;
        }
        beginVoiceInput();
    }

    /** Called by the consent Activity after the user accepts the disclosure and Android permission prompt. */
    void onVoiceAuthorizationResult(boolean granted) {
        if (granted) beginVoiceInput();
        else {
            if (keyboard != null) keyboard.setVoiceActive(false);
            Toast.makeText(this, "مجوز میکروفون داده نشد؛ تایپ صوتی فعال نشد.", Toast.LENGTH_LONG).show();
        }
    }

    private void beginVoiceInput() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "سرویس تشخیص گفتار روی این دستگاه در دسترس نیست.", Toast.LENGTH_LONG).show();
            return;
        }
        stopRecognizerOnly();
        try {
            speechRecognizer=SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(recognitionListener);
            voiceRequested=true;
            if (keyboard != null) keyboard.setVoiceActive(true);
            Toast.makeText(this, persian ? "تایپ صوتی فارسی فعال است؛ برای توقف دوباره لمس کنید." : "English voice typing is active; tap again to stop.", Toast.LENGTH_SHORT).show();
            startRecognitionSession();
        } catch (RuntimeException error) {
            stopVoiceInput(false);
            Toast.makeText(this, "شروع تشخیص گفتار ناموفق بود.", Toast.LENGTH_LONG).show();
        }
    }

    private void startRecognitionSession() {
        if (!voiceRequested || speechRecognizer == null) return;
        Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, persian ? "fa-IR" : "en-US");
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        try { speechRecognizer.startListening(intent); }
        catch (RuntimeException error) { scheduleRestart(900); }
    }

    private final RecognitionListener recognitionListener = new RecognitionListener() {
        @Override public void onReadyForSpeech(Bundle params) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float rmsdB) { }
        @Override public void onBufferReceived(byte[] buffer) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onEvent(int eventType, Bundle params) { }
        @Override public void onPartialResults(Bundle results) {
            String text=firstResult(results);
            InputConnection ic=getCurrentInputConnection();
            if (voiceRequested && ic != null && text != null && !text.trim().isEmpty()) ic.setComposingText(text, 1);
        }
        @Override public void onResults(Bundle results) {
            String text=firstResult(results);
            InputConnection ic=getCurrentInputConnection();
            if (voiceRequested && ic != null && text != null && !text.trim().isEmpty()) ic.commitText(text, 1);
            if (voiceRequested) scheduleRestart(500);
        }
        @Override public void onError(int error) {
            if (!voiceRequested) return;
            if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                scheduleRestart(error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ? 900 : 350);
            } else {
                Toast.makeText(NeonImeService.this, "تشخیص گفتار متوقف شد (خطای " + error + ").", Toast.LENGTH_LONG).show();
                stopVoiceInput(false);
            }
        }
    };

    private String firstResult(Bundle results) {
        if (results == null) return null;
        ArrayList<String> list=results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return list == null || list.isEmpty() ? null : list.get(0);
    }
    private void scheduleRestart(long delayMs) {
        mainHandler.removeCallbacks(restartListening);
        mainHandler.postDelayed(restartListening, delayMs);
    }
    private void stopRecognizerOnly() {
        mainHandler.removeCallbacks(restartListening);
        if (speechRecognizer != null) {
            try { speechRecognizer.cancel(); } catch (RuntimeException ignored) { }
            try { speechRecognizer.destroy(); } catch (RuntimeException ignored) { }
            speechRecognizer=null;
        }
    }
    private void stopVoiceInput(boolean showToast) {
        boolean wasActive=voiceRequested;
        voiceRequested=false;
        stopRecognizerOnly();
        InputConnection ic=getCurrentInputConnection();
        if (ic != null) ic.finishComposingText();
        if (keyboard != null) keyboard.setVoiceActive(false);
        if (showToast && wasActive) Toast.makeText(this, "تایپ صوتی متوقف شد.", Toast.LENGTH_SHORT).show();
    }
    private void clearShift() {
        if (shifted) {
            shifted = false;
            if (keyboard != null) keyboard.setShifted(false);
        }
    }
}
