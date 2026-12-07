package com.doashabi.neonime;

import android.inputmethodservice.InputMethodService;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

public class NeonImeService extends InputMethodService implements NeonKeyboardView.KeyListener {
    private NeonKeyboardView keyboard;
    private boolean persian = true;
    private boolean shifted = false;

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
    @Override public void onKey(String value, int type) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        switch (type) {
            case NeonKeyboardView.LANG:
                persian = !persian;
                keyboard.setLanguage(persian);
                break;
            case NeonKeyboardView.SHIFT:
                shifted = !shifted;
                keyboard.setShifted(shifted);
                break;
            case NeonKeyboardView.DELETE:
                if (!ic.deleteSurroundingText(1, 0)) ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL));
                break;
            case NeonKeyboardView.SPACE:
                ic.commitText(" ", 1); if (shifted) { shifted=false; keyboard.setShifted(false); }
                break;
            case NeonKeyboardView.ENTER:
                int action = getCurrentInputEditorInfo() == null ? EditorInfo.IME_ACTION_NONE : getCurrentInputEditorInfo().imeOptions & EditorInfo.IME_MASK_ACTION;
                if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) ic.performEditorAction(action);
                else ic.commitText("\n", 1);
                break;
            case NeonKeyboardView.TAB:
                ic.commitText("\t", 1); break;
            case NeonKeyboardView.LEFT:
                ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT));
                ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT));
                break;
            case NeonKeyboardView.RIGHT:
                ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT));
                ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_RIGHT));
                break;
            case NeonKeyboardView.TEXT:
                ic.commitText(value, 1);
                if (shifted) { shifted=false; keyboard.setShifted(false); }
                break;
        }
    }
}
