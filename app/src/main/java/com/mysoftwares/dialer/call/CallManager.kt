package com.mysoftwares.dialer.call

import android.content.Context
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import com.mysoftwares.dialer.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Immutable snapshot of the call the UI should show. */
data class CallUi(
    val state: Int,
    val number: String,
    val name: String?,
    val connectTimeMs: Long,
    val callCount: Int,
)

/** Bridges Telecom's [Call] objects (main thread only) to Compose via StateFlow. */
@Suppress("DEPRECATION")
object CallManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val calls = mutableListOf<Call>()
    private val names = mutableMapOf<Call, String>()

    private val _ui = MutableStateFlow<CallUi?>(null)
    val ui: StateFlow<CallUi?> = _ui.asStateFlow()

    private val _audio = MutableStateFlow<CallAudioState?>(null)
    val audio: StateFlow<CallAudioState?> = _audio.asStateFlow()

    var service: CallService? = null

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = refresh()
        override fun onDetailsChanged(call: Call, details: Call.Details) = refresh()
    }

    fun onCallAdded(ctx: Context, call: Call) {
        calls += call
        call.registerCallback(callback)
        val number = numberOf(call)
        scope.launch {
            Repository.lookupName(ctx.applicationContext, number)?.let { names[call] = it; refresh() }
        }
        refresh()
    }

    fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        calls -= call
        names -= call
        refresh()
    }

    fun updateAudio(state: CallAudioState?) { _audio.value = state }

    private fun numberOf(call: Call) = call.details?.handle?.schemeSpecificPart.orEmpty()

    /** Ringing call wins; otherwise the first live call. */
    private fun primary(): Call? =
        calls.firstOrNull { it.state == Call.STATE_RINGING }
            ?: calls.firstOrNull { it.state != Call.STATE_DISCONNECTED }
            ?: calls.firstOrNull()

    private fun refresh() {
        val c = primary()
        _ui.value = c?.let {
            CallUi(it.state, numberOf(it), names[it], it.details?.connectTimeMillis ?: 0L, calls.size)
        }
        service?.let { CallNotifier.update(it) }
    }

    fun answer() { primary()?.answer(VideoProfile.STATE_AUDIO_ONLY) }

    fun hangUp() {
        val c = primary() ?: return
        if (c.state == Call.STATE_RINGING) c.reject(false, null) else c.disconnect()
    }

    fun toggleHold() {
        val c = primary() ?: return
        if (c.state == Call.STATE_HOLDING) c.unhold() else c.hold()
    }

    fun setMuted(muted: Boolean) { service?.setMuted(muted) }

    fun setSpeaker(on: Boolean) {
        service?.setAudioRoute(if (on) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE)
    }

    fun sendDtmf(digit: Char) {
        val c = primary() ?: return
        c.playDtmfTone(digit)
        scope.launch { delay(150); c.stopDtmfTone() }
    }
}
