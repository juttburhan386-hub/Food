package com.example.timer

import android.content.Context
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import com.example.model.CookingTimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

class CookingTimerManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _timers = MutableStateFlow(
        listOf(
            CookingTimerState(
                id = "timer_default",
                label = "15 min Timer",
                totalSeconds = 15 * 60,
                remainingSeconds = 15 * 60,
                running = false,
                finished = false
            )
        )
    )
    val timers: StateFlow<List<CookingTimerState>> = _timers.asStateFlow()

    private var tickerJob: Job? = null

    fun selectPreset(minutes: Int) {
        val totalSec = (minutes * 60).coerceAtLeast(1)
        val activeFirst = _timers.value.firstOrNull()
        if (activeFirst != null && !activeFirst.running) {
            _timers.update { list ->
                list.mapIndexed { idx, timer ->
                    if (idx == 0) {
                        timer.copy(
                            label = "$minutes min Timer",
                            totalSeconds = totalSec,
                            remainingSeconds = totalSec,
                            running = false,
                            finished = false
                        )
                    } else {
                        timer
                    }
                }
            }
        } else {
            addTimer(label = "$minutes min Timer", minutes = minutes, autoStart = false)
        }
    }

    fun addTimer(label: String, minutes: Int, seconds: Int = 0, autoStart: Boolean = true) {
        val totalSec = ((minutes * 60) + seconds).coerceIn(5, 180 * 60)
        val cleanLabel = label.trim().ifBlank { "${minutes}m Timer" }
        val newTimer = CookingTimerState(
            id = "timer_${System.currentTimeMillis()}_${(10..99).random()}",
            label = cleanLabel,
            totalSeconds = totalSec,
            remainingSeconds = totalSec,
            running = autoStart,
            finished = false
        )
        _timers.update { it + newTimer }
        if (autoStart) ensureTickerRunning()
    }

    fun toggleStartPause(timerId: String) {
        var shouldTick = false
        _timers.update { list ->
            list.map { timer ->
                if (timer.id == timerId) {
                    val resetIfDone = if (timer.remainingSeconds <= 0) timer.totalSeconds else timer.remainingSeconds
                    val nextRunning = !timer.running
                    if (nextRunning) shouldTick = true
                    timer.copy(
                        remainingSeconds = resetIfDone,
                        running = nextRunning,
                        finished = false
                    )
                } else {
                    if (timer.running) shouldTick = true
                    timer
                }
            }
        }
        if (shouldTick) ensureTickerRunning()
    }

    fun resetTimer(timerId: String) {
        _timers.update { list ->
            list.map { timer ->
                if (timer.id == timerId) {
                    timer.copy(
                        remainingSeconds = timer.totalSeconds,
                        running = false,
                        finished = false
                    )
                } else {
                    timer
                }
            }
        }
    }

    fun removeTimer(timerId: String) {
        _timers.update { list ->
            val remaining = list.filterNot { it.id == timerId }
            remaining.ifEmpty {
                listOf(
                    CookingTimerState(
                        id = "timer_default",
                        label = "15 min Timer",
                        totalSeconds = 15 * 60,
                        remainingSeconds = 15 * 60,
                        running = false,
                        finished = false
                    )
                )
            }
        }
    }

    fun dismissAlert(timerId: String) {
        _timers.update { list ->
            list.map { timer ->
                if (timer.id == timerId) timer.copy(finished = false) else timer
            }
        }
    }

    private fun ensureTickerRunning() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (true) {
                delay(1000L)
                var anyRunning = false
                var justCompleted = false
                _timers.update { list ->
                    list.map { timer ->
                        if (timer.running) {
                            val nextRemaining = (timer.remainingSeconds - 1).coerceAtLeast(0)
                            if (nextRemaining == 0) {
                                justCompleted = true
                                timer.copy(remainingSeconds = 0, running = false, finished = true)
                            } else {
                                anyRunning = true
                                timer.copy(remainingSeconds = nextRemaining)
                            }
                        } else {
                            timer
                        }
                    }
                }
                if (justCompleted) {
                    playCompletionChime()
                }
                if (!anyRunning) break
            }
        }
    }

    private fun playCompletionChime() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val ringtone = RingtoneManager.getRingtone(context, uri)
            ringtone?.play()
        }.onFailure {
            runCatching {
                val tone = ToneGenerator(AudioManager.STREAM_ALARM, 85)
                tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 700)
            }
        }
    }

    fun formatDuration(totalSeconds: Int): String {
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun stopAll() {
        tickerJob?.cancel()
        tickerJob = null
    }
}
