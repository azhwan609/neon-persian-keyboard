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

    private void clearShift() {
        if (shifted) {
            shifted = false;
            if (keyboard != null) keyboard.setShifted(false);
        }
    }
}
