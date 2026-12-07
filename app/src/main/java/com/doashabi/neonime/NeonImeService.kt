package com.doashabi.neonime

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Toast
import java.util.ArrayList
import kotlin.math.min

/** Native IME and best-effort continuous SpeechRecognizer controller. */
class NeonImeService : InputMethodService(), NeonKeyboardView.KeyListener {
    private var keyboard: NeonKeyboardView? = null
    private var persian = true
    private var shifted = false
    private var voiceRequested = false
    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var retryDelayMs = INITIAL_RETRY_MS
    private var sessionGeneration = 0
    private var finalResultWatchdog: Runnable? = null

    private val restartListening = Runnable {
        if (voiceRequested) createRecognizerAndListen()
    }

    override fun onCreate() {
        super.onCreate()
        runningInstance = this
    }

    override fun onCreateInputView(): View {
        return NeonKeyboardView(this).also {
            keyboard = it
            it.setListener(this)
            it.setLanguage(persian)
            it.setVoiceState(if (voiceRequested) NeonKeyboardView.VOICE_CONNECTING else NeonKeyboardView.VOICE_IDLE)
        }
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        shifted = false
        keyboard?.setShifted(false)
    }

    override fun onFinishInput() {
        // Do not keep the microphone open after the host field/focus goes away.
        stopVoiceInput(showToast = false)
        super.onFinishInput()
    }

    override fun onDestroy() {
        stopVoiceInput(showToast = false)
        if (runningInstance === this) runningInstance = null
        super.onDestroy()
    }

    override fun onKey(value: String?, type: Int) {
        if (type == NeonKeyboardView.VOICE) {
            toggleVoiceInput()
            return
        }
        val ic = currentInputConnection ?: return
        when (type) {
            NeonKeyboardView.LANG -> {
                persian = !persian
                keyboard?.setLanguage(persian)
                if (voiceRequested) {
                    destroyRecognizer()
                    scheduleRetry(null, 0)
                }
            }
            NeonKeyboardView.SHIFT -> {
                shifted = !shifted
                keyboard?.setShifted(shifted)
            }
            NeonKeyboardView.DELETE -> {
                if (!ic.deleteSurroundingText(1, 0)) {
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
                }
            }
            NeonKeyboardView.SPACE -> {
                ic.commitText(" ", 1)
                clearShift()
            }
            NeonKeyboardView.ENTER -> {
                val info = currentInputEditorInfo
                val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
                if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED)
                    ic.performEditorAction(action)
                else ic.commitText("\n", 1)
            }
            NeonKeyboardView.COPY -> ic.performContextMenuAction(android.R.id.copy)
            NeonKeyboardView.PASTE -> ic.performContextMenuAction(android.R.id.paste)
            NeonKeyboardView.CUT -> ic.performContextMenuAction(android.R.id.cut)
            NeonKeyboardView.SELECT_ALL -> ic.performContextMenuAction(android.R.id.selectAll)
            NeonKeyboardView.EMOJI -> ic.commitText(value ?: "", 1)
            NeonKeyboardView.NUMBERS -> keyboard?.toggleNumeric()
            NeonKeyboardView.TEXT -> {
                ic.commitText(value ?: "", 1)
                clearShift()
            }
        }
    }

    private fun toggleVoiceInput() {
        if (voiceRequested) {
            stopVoiceInput(showToast = true)
            return
        }
        val disclosed = getSharedPreferences("voice_input", MODE_PRIVATE)
            .getBoolean("disclosure_accepted", false)
        val permitted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!disclosed || !permitted) {
            startActivity(Intent(this, VoiceConsentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        beginVoiceInput()
    }

    /** Called by the disclosure Activity after its disclosure and Android runtime permission flow. */
    fun onVoiceAuthorizationResult(granted: Boolean) {
        if (granted) beginVoiceInput() else {
            keyboard?.setVoiceState(NeonKeyboardView.VOICE_IDLE)
            Toast.makeText(this, "مجوز میکروفون داده نشد؛ تایپ صوتی فعال نشد.", Toast.LENGTH_LONG).show()
        }
    }

    private fun beginVoiceInput() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            showVoiceError("مجوز میکروفون در دسترس نیست.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            showVoiceError("سرویس تشخیص گفتار روی این دستگاه در دسترس نیست.")
            return
        }
        cancelPendingRestart()
        destroyRecognizer()
        voiceRequested = true
        retryDelayMs = INITIAL_RETRY_MS
        sessionGeneration++
        keyboard?.setVoiceState(NeonKeyboardView.VOICE_CONNECTING)
        Toast.makeText(this, if (persian) "تایپ صوتی فارسی فعال است؛ برای توقف دوباره لمس کنید." else "English voice typing is active; tap again to stop.", Toast.LENGTH_SHORT).show()
        createRecognizerAndListen()
    }

    private fun createRecognizerAndListen() {
        if (!voiceRequested) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            enterWaitingState("مجوز میکروفون لغو شده است؛ برای توقف لمس کنید.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            enterWaitingState("سرویس گفتار موقتاً در دسترس نیست؛ تلاش دوباره ادامه دارد.")
            return
        }
        try {
            // Invalidate any late callbacks from the recognizer instance just destroyed.
            sessionGeneration++
            val generation = sessionGeneration
            val recognizer = speechRecognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also {
                speechRecognizer = it
            }
            recognizer.setRecognitionListener(listenerFor(generation))
            keyboard?.setVoiceState(NeonKeyboardView.VOICE_CONNECTING)
            val intent = recognitionIntent()
            recognizer.startListening(intent)
        } catch (error: RuntimeException) {
            destroyRecognizer()
            scheduleRetry("اتصال گفتار ناموفق بود؛ تلاش دوباره ادامه دارد.")
        }
    }

    private fun recognitionIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (persian) "fa-IR" else "en-US")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        // Provider-dependent hint only; it cannot guarantee a longer session or whisper accuracy.
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 12_000L)
    }

    private fun listenerFor(generation: Int) = object : RecognitionListener {
        private var latestPartial: String? = null
        private var terminalCallbackHandled = false
        private var hasComposingPreview = false
        private fun isCurrent() = voiceRequested && generation == sessionGeneration

        override fun onReadyForSpeech(params: Bundle?) {
            if (isCurrent()) keyboard?.setVoiceState(NeonKeyboardView.VOICE_LISTENING)
        }
        override fun onBeginningOfSpeech() {
            if (isCurrent()) {
                retryDelayMs = INITIAL_RETRY_MS
                keyboard?.setVoiceState(NeonKeyboardView.VOICE_LISTENING)
            }
        }
        override fun onRmsChanged(rmsdB: Float) { }
        override fun onBufferReceived(buffer: ByteArray?) { }
        override fun onEndOfSpeech() {
            // Providers generally deliver final results after this callback. Wait for onResults/onError
            // before restarting so the final words are not discarded by a premature startListening().
            if (isCurrent()) {
                keyboard?.setVoiceState(NeonKeyboardView.VOICE_CONNECTING)
                armFinalResultWatchdog(generation)
            }
        }
        override fun onEvent(eventType: Int, params: Bundle?) { }
        override fun onPartialResults(results: Bundle?) {
            if (!isCurrent() || terminalCallbackHandled) return
            val text = firstResult(results) ?: return
            if (text.isNotBlank()) {
                latestPartial = text
                val preview = previewWithoutCommandTail(text)
                val ic = currentInputConnection
                if (preview.isNotEmpty() && ic != null) {
                    ic.setComposingText(preview, 1)
                    hasComposingPreview = true
                } else if (hasComposingPreview && ic != null) {
                    ic.setComposingText("", 1)
                    hasComposingPreview = false
                }
            }
        }
        override fun onResults(results: Bundle?) {
            if (!isCurrent() || terminalCallbackHandled) return
            terminalCallbackHandled = true
            clearFinalResultWatchdog()
            val finalText = firstResult(results)?.takeIf { it.isNotBlank() }
            val text = finalText ?: latestPartial
            val ic = currentInputConnection
            if (text != null && ic != null) {
                val parsed = if (finalText != null) parseVoiceCommand(finalText) else null
                val output = parsed?.text ?: if (finalText != null) finalText else previewWithoutCommandTail(text)
                if (output.isNotEmpty()) {
                    ic.commitText(output, 1)
                    hasComposingPreview = false
                    ic.finishComposingText()
                } else if (hasComposingPreview) {
                    ic.setComposingText("", 1)
                    hasComposingPreview = false
                    ic.finishComposingText()
                }
                if (parsed != null) executeVoiceCommand(parsed.command, ic)
            }
            scheduleRetry(null, RESULT_RESTART_MS)
        }
        override fun onError(error: Int) {
            if (!isCurrent() || terminalCallbackHandled) return
            terminalCallbackHandled = true
            clearFinalResultWatchdog()
            val message = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "موتور گفتار مشغول است؛ تلاش دوباره ادامه دارد."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "مجوز میکروفون موجود نیست؛ وضعیت گفتار در انتظار توقف دستی است."
                else -> "تشخیص گفتار خطا داد ($error)؛ تلاش دوباره ادامه دارد."
            }
            latestPartial?.let { partial ->
                currentInputConnection?.apply {
                    val preview = previewWithoutCommandTail(partial)
                    if (preview.isNotEmpty()) {
                        commitText(preview, 1)
                        hasComposingPreview = false
                        finishComposingText()
                    } else if (hasComposingPreview) {
                        setComposingText("", 1)
                        hasComposingPreview = false
                        finishComposingText()
                    }
                }
            }
            if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                destroyRecognizer()
            }
            scheduleRetry(message)
        }
    }

    private fun firstResult(results: Bundle?): String? =
        results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private enum class VoiceCommand { SEND, DELETE_LAST_WORD, DELETE_ALL }
    private data class ParsedVoiceCommand(val text: String, val command: VoiceCommand)
    private data class CommandSuffix(val words: List<String>, val command: VoiceCommand)

    private val commandSuffixes = listOf(
        CommandSuffix(listOf("همه", "رو", "پاک", "کن"), VoiceCommand.DELETE_ALL),
        CommandSuffix(listOf("همه", "را", "پاک", "کن"), VoiceCommand.DELETE_ALL),
        CommandSuffix(listOf("همهرو", "پاک", "کن"), VoiceCommand.DELETE_ALL),
        CommandSuffix(listOf("همهرا", "پاک", "کن"), VoiceCommand.DELETE_ALL),
        CommandSuffix(listOf("پاک", "کن"), VoiceCommand.DELETE_LAST_WORD),
        CommandSuffix(listOf("ارسال"), VoiceCommand.SEND),
        CommandSuffix(listOf("بفرست"), VoiceCommand.SEND)
    )

    private val incompleteCommandTails = listOf(
        listOf("همه", "رو", "پاک"), listOf("همه", "را", "پاک"),
        listOf("همه", "رو"), listOf("همه", "را"), listOf("همهرو"), listOf("همهرا"),
        listOf("پاک")
    )

    /** Match commands only at the utterance's end; normalize common Persian/Arabic variants. */
    private fun parseVoiceCommand(raw: String): ParsedVoiceCommand? = matchCommandSuffix(raw, commandSuffixes)

    /** Keep likely command words out of transient composing text, but don't execute partial guesses. */
    private fun previewWithoutCommandTail(raw: String): String {
        matchCommandSuffix(raw, commandSuffixes)?.let { return it.text }
        val partialRules = incompleteCommandTails.map { CommandSuffix(it, VoiceCommand.DELETE_ALL) }
        return matchCommandSuffix(raw, partialRules)?.text ?: raw
    }

    private fun matchCommandSuffix(raw: String, rules: List<CommandSuffix>): ParsedVoiceCommand? {
        val tokens = Regex("\\S+").findAll(raw).toList()
        if (tokens.isEmpty()) return null
        val normalized = tokens.map { normalizeVoiceToken(it.value) }
        val rule = rules.firstOrNull { candidate ->
            candidate.words.size <= normalized.size &&
                normalized.takeLast(candidate.words.size) == candidate.words
        } ?: return null
        val firstToken = tokens[tokens.size - rule.words.size]
        return ParsedVoiceCommand(raw.substring(0, firstToken.range.first).trimEnd(), rule.command)
    }

    private fun normalizeVoiceToken(token: String): String = token.lowercase()
        .replace('ي', 'ی')
        .replace('ك', 'ک')
        .replace("\u200c", "")
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .trim { !it.isLetterOrDigit() }

    private fun executeVoiceCommand(command: VoiceCommand, ic: InputConnection) {
        when (command) {
            VoiceCommand.SEND -> {
                val handled = ic.performEditorAction(EditorInfo.IME_ACTION_SEND)
                if (!handled) {
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                }
            }
            VoiceCommand.DELETE_LAST_WORD -> deleteLastWord(ic)
            VoiceCommand.DELETE_ALL -> ic.deleteSurroundingText(1000, 1000)
        }
    }

    private fun deleteLastWord(ic: InputConnection) {
        val before = ic.getTextBeforeCursor(1000, 0)?.toString() ?: return
        val withoutTrailingSpace = before.dropLastWhile { it.isWhitespace() }
        val wordLength = withoutTrailingSpace.takeLastWhile { !it.isWhitespace() }.length
        val deleteLength = before.length - withoutTrailingSpace.length + wordLength
        if (deleteLength > 0) ic.deleteSurroundingText(deleteLength, 0)
    }

    private fun scheduleRetry(message: String?, delayOverride: Long? = null) {
        if (!voiceRequested) return
        if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        val delay = delayOverride ?: retryDelayMs
        if (delayOverride == null) retryDelayMs = min(retryDelayMs * 2, MAX_RETRY_MS)
        keyboard?.setVoiceState(NeonKeyboardView.VOICE_RETRYING)
        cancelPendingRestart()
        mainHandler.postDelayed(restartListening, delay)
    }

    private fun cancelPendingRestart() {
        mainHandler.removeCallbacks(restartListening)
    }

    private fun armFinalResultWatchdog(generation: Int) {
        clearFinalResultWatchdog()
        val watchdog = Runnable {
            if (voiceRequested && generation == sessionGeneration) {
                currentInputConnection?.finishComposingText()
                destroyRecognizer()
                scheduleRetry("پاسخ نهایی سرویس دیر کرد؛ تلاش دوباره ادامه دارد.")
            }
        }
        finalResultWatchdog = watchdog
        mainHandler.postDelayed(watchdog, FINAL_RESULT_WATCHDOG_MS)
    }

    private fun clearFinalResultWatchdog() {
        finalResultWatchdog?.let(mainHandler::removeCallbacks)
        finalResultWatchdog = null
    }

    private fun destroyRecognizer() {
        val old = speechRecognizer
        speechRecognizer = null
        if (old != null) {
            try { old.cancel() } catch (_: RuntimeException) { }
            try { old.destroy() } catch (_: RuntimeException) { }
        }
    }

    private fun enterWaitingState(message: String) {
        // Keep user-requested mode latched but show that Android is not currently listening.
        keyboard?.setVoiceState(NeonKeyboardView.VOICE_ERROR)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        scheduleRetry(null)
    }

    private fun showVoiceError(message: String) {
        keyboard?.setVoiceState(NeonKeyboardView.VOICE_ERROR)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun stopVoiceInput(showToast: Boolean) {
        val wasActive = voiceRequested
        voiceRequested = false
        sessionGeneration++
        clearFinalResultWatchdog()
        cancelPendingRestart()
        destroyRecognizer()
        currentInputConnection?.finishComposingText()
        keyboard?.setVoiceState(NeonKeyboardView.VOICE_IDLE)
        if (showToast && wasActive) Toast.makeText(this, "تایپ صوتی متوقف شد.", Toast.LENGTH_SHORT).show()
    }

    private fun clearShift() {
        if (shifted) {
            shifted = false
            keyboard?.setShifted(false)
        }
    }

    companion object {
        @JvmField var runningInstance: NeonImeService? = null
        private const val INITIAL_RETRY_MS = 400L
        private const val MAX_RETRY_MS = 5_000L
        private const val RESULT_RESTART_MS = 250L
        private const val FINAL_RESULT_WATCHDOG_MS = 15_000L
    }
}
