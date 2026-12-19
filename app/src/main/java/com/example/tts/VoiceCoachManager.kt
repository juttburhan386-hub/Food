package com.example.tts

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.model.SupportedLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import kotlin.math.roundToInt

data class VoiceOption(
    val id: String,
    val label: String,
    val locale: Locale
)

data class VoicePlayerUiState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val currentStepIndex: Int = 0,
    val speechRate: Float = 1.0f,
    val volume: Float = 1.0f,
    val availableVoices: List<VoiceOption> = emptyList(),
    val selectedVoiceId: String? = null,
    val languageSupported: Boolean = true,
    val autoAdvance: Boolean = true
)

class VoiceCoachManager(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _uiState = MutableStateFlow(VoicePlayerUiState())
    val uiState: StateFlow<VoicePlayerUiState> = _uiState.asStateFlow()

    private var currentSteps: List<String> = emptyList()
    private var currentLanguage: SupportedLanguage = SupportedLanguage.EN
    private var pendingAutoPlayAfterInit = false

    init {
        val initialVol = readSystemVolumeFraction()
        _uiState.update { it.copy(volume = initialVol) }
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _uiState.update { it.copy(isPlaying = true, isPaused = false) }
                }

                override fun onDone(utteranceId: String?) {
                    val state = _uiState.value
                    if (state.autoAdvance && state.currentStepIndex + 1 < currentSteps.size && !state.isPaused) {
                        val nextIndex = state.currentStepIndex + 1
                        _uiState.update { it.copy(currentStepIndex = nextIndex) }
                        speakStepInternal(nextIndex)
                    } else {
                        _uiState.update { it.copy(isPlaying = false, isPaused = false) }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _uiState.update { it.copy(isPlaying = false, isPaused = false) }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _uiState.update { it.copy(isPlaying = false, isPaused = false) }
                }
            })
            _uiState.update { it.copy(isReady = true) }
            applyLanguageAndVoices(currentLanguage)
            if (pendingAutoPlayAfterInit && currentSteps.isNotEmpty()) {
                pendingAutoPlayAfterInit = false
                speakStepInternal(_uiState.value.currentStepIndex)
            }
        } else {
            _uiState.update { it.copy(isReady = false, languageSupported = false) }
        }
    }

    fun configureSession(
        steps: List<String>,
        language: SupportedLanguage,
        startAtStep: Int = 0,
        autoStart: Boolean = false
    ) {
        val sameRecipeAndLang = currentSteps == steps && currentLanguage == language
        currentSteps = steps
        currentLanguage = language
        val clampedStep = startAtStep.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
        if (!sameRecipeAndLang) {
            _uiState.update { it.copy(currentStepIndex = clampedStep) }
        }
        if (_uiState.value.isReady) {
            applyLanguageAndVoices(language)
            if (autoStart && steps.isNotEmpty()) {
                speakStepInternal(clampedStep)
            }
        } else if (autoStart) {
            pendingAutoPlayAfterInit = true
        }
    }

    fun setLanguage(language: SupportedLanguage) {
        currentLanguage = language
        if (_uiState.value.isReady) {
            applyLanguageAndVoices(language)
        }
    }

    private fun applyLanguageAndVoices(language: SupportedLanguage) {
        val engine = tts ?: return
        val candidateLocales = buildList {
            add(language.ttsLocale)
            add(Locale.forLanguageTag(language.code))
            when (language.code) {
                "ur" -> {
                    add(Locale.forLanguageTag("ur-PK"))
                    add(Locale.forLanguageTag("ur-IN"))
                }
                "hi" -> add(Locale.forLanguageTag("hi-IN"))
                "pa" -> {
                    add(Locale.forLanguageTag("pa-IN"))
                    add(Locale.forLanguageTag("pa-PK"))
                }
                "ar" -> {
                    add(Locale.forLanguageTag("ar-SA"))
                    add(Locale.forLanguageTag("ar-EG"))
                }
                "bn" -> {
                    add(Locale.forLanguageTag("bn-BD"))
                    add(Locale.forLanguageTag("bn-IN"))
                }
            }
        }.distinct()

        val chosenLocale = candidateLocales.firstOrNull { locale ->
            engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE
        }
        val supported = chosenLocale != null
        if (chosenLocale != null) {
            engine.language = chosenLocale
        }

        val matchingVoices = runCatching {
            engine.voices
                ?.filter { voice ->
                    voice.locale.language.equals(language.code, ignoreCase = true)
                }
                ?.sortedBy { it.isNetworkConnectionRequired }
                ?.take(8)
                ?.mapIndexed { idx, voice ->
                    val modeTag = if (voice.isNetworkConnectionRequired) "Network" else "Offline"
                    val region = voice.locale.displayCountry.ifBlank { voice.locale.displayLanguage }
                    VoiceOption(
                        id = voice.name,
                        label = "${language.englishName} (${region} #${idx + 1} · $modeTag)",
                        locale = voice.locale
                    )
                } ?: emptyList()
        }.getOrDefault(emptyList())

        val currentVoiceId = _uiState.value.selectedVoiceId
        val validCurrentVoice = matchingVoices.firstOrNull { it.id == currentVoiceId }?.id
            ?: matchingVoices.firstOrNull()?.id

        if (validCurrentVoice != null) {
            selectVoiceById(validCurrentVoice)
        }

        _uiState.update {
            it.copy(
                languageSupported = supported,
                availableVoices = matchingVoices,
                selectedVoiceId = validCurrentVoice
            )
        }
    }

    fun play(stepIndex: Int = _uiState.value.currentStepIndex) {
        if (currentSteps.isEmpty()) return
        val clamped = stepIndex.coerceIn(0, currentSteps.size - 1)
        _uiState.update { it.copy(currentStepIndex = clamped, isPaused = false) }
        if (_uiState.value.isReady) {
            speakStepInternal(clamped)
        } else {
            pendingAutoPlayAfterInit = true
        }
    }

    fun pause() {
        tts?.stop()
        _uiState.update { it.copy(isPlaying = false, isPaused = true) }
    }

    fun resume() {
        val state = _uiState.value
        if (currentSteps.isEmpty()) return
        _uiState.update { it.copy(isPaused = false) }
        speakStepInternal(state.currentStepIndex)
    }

    fun stop() {
        tts?.stop()
        _uiState.update { it.copy(isPlaying = false, isPaused = false) }
    }

    fun nextStep(speakIfActive: Boolean = true) {
        if (currentSteps.isEmpty()) return
        val next = (_uiState.value.currentStepIndex + 1).coerceAtMost(currentSteps.size - 1)
        val shouldSpeak = speakIfActive || _uiState.value.isPlaying
        _uiState.update { it.copy(currentStepIndex = next, isPaused = false) }
        if (shouldSpeak) {
            speakStepInternal(next)
        } else {
            tts?.stop()
        }
    }

    fun previousStep(speakIfActive: Boolean = true) {
        if (currentSteps.isEmpty()) return
        val prev = (_uiState.value.currentStepIndex - 1).coerceAtLeast(0)
        val shouldSpeak = speakIfActive || _uiState.value.isPlaying
        _uiState.update { it.copy(currentStepIndex = prev, isPaused = false) }
        if (shouldSpeak) {
            speakStepInternal(prev)
        } else {
            tts?.stop()
        }
    }

    fun repeatCurrentStep() {
        if (currentSteps.isEmpty()) return
        _uiState.update { it.copy(isPaused = false) }
        speakStepInternal(_uiState.value.currentStepIndex)
    }

    fun setStepIndex(index: Int, autoSpeak: Boolean = false) {
        if (currentSteps.isEmpty()) return
        val clamped = index.coerceIn(0, currentSteps.size - 1)
        _uiState.update { it.copy(currentStepIndex = clamped, isPaused = false) }
        if (autoSpeak) {
            speakStepInternal(clamped)
        }
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 1.8f)
        tts?.setSpeechRate(clamped)
        _uiState.update { it.copy(speechRate = clamped) }
        if (_uiState.value.isPlaying) {
            speakStepInternal(_uiState.value.currentStepIndex)
        }
    }

    fun setVolume(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        _uiState.update { it.copy(volume = clamped) }
        audioManager?.let { am ->
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = (max * clamped).roundToInt().coerceIn(0, max)
            runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
        }
    }

    fun selectVoice(voiceId: String) {
        selectVoiceById(voiceId)
        _uiState.update { it.copy(selectedVoiceId = voiceId) }
        if (_uiState.value.isPlaying) {
            speakStepInternal(_uiState.value.currentStepIndex)
        }
    }

    fun setAutoAdvance(enabled: Boolean) {
        _uiState.update { it.copy(autoAdvance = enabled) }
    }

    private fun selectVoiceById(voiceId: String) {
        val engine = tts ?: return
        val match: Voice? = runCatching {
            engine.voices?.firstOrNull { it.name == voiceId }
        }.getOrNull()
        if (match != null) {
            runCatching { engine.voice = match }
        }
    }

    private fun speakStepInternal(stepIndex: Int) {
        val engine = tts ?: return
        if (stepIndex !in currentSteps.indices) return
        val text = currentSteps[stepIndex]
        engine.setSpeechRate(_uiState.value.speechRate)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, _uiState.value.volume)
        }
        val utteranceId = "recipe_step_$stepIndex"
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    private fun readSystemVolumeFraction(): Float {
        val am = audioManager ?: return 1f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (current.toFloat() / max.toFloat()).coerceIn(0.1f, 1f)
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
