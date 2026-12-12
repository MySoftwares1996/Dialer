package com.mysoftwares.dialer.call

import android.content.Context
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import com.mysoftwares.dialer.data.Repository
import com.mysoftwares.dialer.recording.CallRecorder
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
    val canMerge: Boolean,
    val isConference: Boolean,
    val canHold: Boolean,
    /** Label of another call that is on hold (second line), if any. */
    val heldLabel: String?,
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
        override fun onParentChanged(call: Call, parent: Call?) = refresh()
        override fun onChildrenChanged(call: Call, children: MutableList<Call>) = refresh()
        override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: MutableList<Call>) = refresh()
    }

    fun onCallAdded(ctx: Context, call: Call) {
        calls += call
        call.registerCallback(callback)
        val number = numberOf(call)
        scope.launch {
            Repository.lookupName(ctx.applicationContext, number)?.let { if (call in calls) { names[call] = it; refresh() } }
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

    /** Conference participants are children of a conference call; the UI only shows the parent. */
    private fun topLevel() = calls.filter { it.parent == null }

    private fun isLive(c: Call) = c.state != Call.STATE_DISCONNECTED && c.state != Call.STATE_DISCONNECTING

    /** Ringing first, then the call in the foreground (active/dialing), then anything on hold. */
    private fun primary(): Call? {
        val top = topLevel()
        return top.firstOrNull { it.state == Call.STATE_RINGING }
            ?: top.firstOrNull { it.state == Call.STATE_ACTIVE || it.state == Call.STATE_DIALING || it.state == Call.STATE_CONNECTING }
            ?: top.firstOrNull { isLive(it) }
            ?: top.firstOrNull()
    }

    private fun labelOf(c: Call) =
        if (c.children.isNotEmpty()) "Conference call" else names[c] ?: numberOf(c).ifBlank { "Unknown" }

    private fun refresh() {
        val p = primary()
        _ui.value = p?.let {
            val others = topLevel().filter { o -> o !== it && o.state == Call.STATE_HOLDING }
            CallUi(
                state = it.state,
                number = numberOf(it),
                name = if (it.children.isNotEmpty()) "Conference call" else names[it],
                connectTimeMs = it.details?.connectTimeMillis ?: 0L,
                callCount = topLevel().size,
                canMerge = it.conferenceableCalls.isNotEmpty() ||
                    it.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true,
                isConference = it.children.isNotEmpty(),
                canHold = it.state == Call.STATE_HOLDING || it.details?.can(Call.Details.CAPABILITY_HOLD) == true,
                heldLabel = others.firstOrNull()?.let(::labelOf),
            )
        }
        if (topLevel().none(::isLive)) CallRecorder.stop()
        service?.let { CallNotifier.update(it) }
    }

    fun answer() { primary()?.answer(VideoProfile.STATE_AUDIO_ONLY) }

    fun hangUp() {
        val c = primary() ?: return
        if (c.state == Call.STATE_RINGING) c.reject(false, null) else c.disconnect()
    }

    /** Declines the ringing call and texts the caller (needs a real number). */
    fun rejectWithMessage(text: String) {
        val c = primary() ?: return
        if (c.state != Call.STATE_RINGING) return
        c.reject(true, text)
    }

    fun toggleHold() {
        val c = primary() ?: return
        if (c.state == Call.STATE_HOLDING) c.unhold() else c.hold()
    }

    /** Merge the foreground call with a held/conferenceable one into a conference. */
    fun merge() {
        val c = primary() ?: return
        val other = c.conferenceableCalls.firstOrNull()
        if (other != null) c.conference(other)
        else if (c.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true) c.mergeConference()
    }

    /** Bring the held call to the foreground; Telecom puts the current one on hold. */
    fun swap() {
        val p = primary()
        topLevel().firstOrNull { it !== p && it.state == Call.STATE_HOLDING }?.unhold()
    }

    fun setMuted(muted: Boolean) { service?.setMuted(muted) }

    fun setRoute(route: Int) { service?.setAudioRoute(route) }

    fun sendDtmf(digit: Char) {
        val c = primary() ?: return
        c.playDtmfTone(digit)
        scope.launch { delay(150); c.stopDtmfTone() }
    }
}
