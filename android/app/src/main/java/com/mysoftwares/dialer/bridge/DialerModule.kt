package com.mysoftwares.dialer.bridge

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.core.content.FileProvider
import com.facebook.react.bridge.BaseActivityEventListener
import com.facebook.react.bridge.LifecycleEventListener
import com.facebook.react.bridge.UiThreadUtil
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.mysoftwares.dialer.BuildConfig
import com.mysoftwares.dialer.call.CallManager
import com.mysoftwares.dialer.call.Dialing
import com.mysoftwares.dialer.call.InCallActivity
import com.mysoftwares.dialer.call.ReminderWorker
import com.mysoftwares.dialer.data.BlockedNumbers
import com.mysoftwares.dialer.data.classify
import com.mysoftwares.dialer.data.ContactStore
import com.mysoftwares.dialer.data.Repository
import com.mysoftwares.dialer.data.NumberTools
import com.mysoftwares.dialer.data.Sims
import com.mysoftwares.dialer.data.has
import com.mysoftwares.dialer.diag.CrashLog
import com.mysoftwares.dialer.recording.CallRecorder
import com.mysoftwares.dialer.recording.RecordingRetention
import com.mysoftwares.dialer.recording.RecordingService
import com.mysoftwares.dialer.update.UpdateInfo
import com.mysoftwares.dialer.update.UpdateManager
import com.mysoftwares.dialer.update.UpdateScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The single native module ("Dialer"). JavaScript owns the screens; everything that needs Android
 * (Telecom, contacts, call log, installs, files) lives behind these methods. Collections are returned
 * as JSON strings and live call state is pushed through [BridgeEvents].
 */
class DialerModule(private val rc: ReactApplicationContext) : ReactContextBaseJavaModule(rc) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var rolePromise: Promise? = null
    private var photoPromise: Promise? = null
    private var ringtonePromise: Promise? = null
    private var backupPromise: Promise? = null
    private var backupText: String? = null
    private var tone: ToneGenerator? = null

    private val activityListener = object : BaseActivityEventListener() {
        override fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?) {
            when (requestCode) {
                REQ_ROLE -> {
                    rolePromise?.resolve(isDefault())
                    rolePromise = null
                }
                REQ_PHOTO -> {
                    val p = photoPromise
                    photoPromise = null
                    val uri = data?.data
                    if (resultCode != Activity.RESULT_OK || uri == null) p?.resolve(null)
                    else scope.launch {
                        p?.resolve(withContext(Dispatchers.IO) { runCatching { ContactStore.preparePhoto(rc, uri) }.getOrNull() })
                    }
                }
                REQ_BACKUP_SAVE -> {
                    val p = backupPromise
                    val text = backupText
                    backupPromise = null
                    backupText = null
                    val uri = data?.data
                    if (resultCode != Activity.RESULT_OK || uri == null || text == null) p?.resolve(false)
                    else scope.launch {
                        p?.resolve(withContext(Dispatchers.IO) {
                            runCatching { rc.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } != null }.getOrDefault(false)
                        })
                    }
                }
                REQ_BACKUP_OPEN -> {
                    val p = backupPromise
                    backupPromise = null
                    val uri = data?.data
                    if (resultCode != Activity.RESULT_OK || uri == null) p?.resolve(null)
                    else scope.launch {
                        // A backup is a few KB; refuse anything big so a wrong file can't fill memory.
                        p?.resolve(withContext(Dispatchers.IO) {
                            runCatching { rc.contentResolver.openInputStream(uri)?.use { String(it.readBytes().take(1_000_000).toByteArray()) } }.getOrNull()
                        })
                    }
                }
                REQ_RINGTONE -> {
                    val p = ringtonePromise
                    ringtonePromise = null
                    if (resultCode != Activity.RESULT_OK) p?.resolve(null)
                    else {
                        @Suppress("DEPRECATION")
                        val picked: Uri? = data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                        // Like the system Contacts app: the default ringtone is stored as "no custom ringtone".
                        val custom = picked?.takeIf { !RingtoneManager.isDefault(it) }?.toString()
                        scope.launch {
                            val title = withContext(Dispatchers.IO) { runCatching { ContactStore.ringtoneTitle(rc, custom) }.getOrNull() }
                            p?.resolve(JSONObject().put("uri", custom ?: JSONObject.NULL).put("title", title ?: JSONObject.NULL).toString())
                        }
                    }
                }
            }
        }
    }

    /**
     * A result is delivered before the activity resumes. If we resume and a picker's promise is still
     * waiting, its result was lost (e.g. the activity was recreated): answer it now so JS never hangs.
     */
    private val lifecycle = object : LifecycleEventListener {
        override fun onHostResume() {
            rolePromise?.let { rolePromise = null; it.resolve(isDefault()) }
            photoPromise?.let { photoPromise = null; it.resolve(null) }
            ringtonePromise?.let { ringtonePromise = null; it.resolve(null) }
            backupPromise?.let { backupPromise = null; backupText = null; it.resolve(null) }
        }
        override fun onHostPause() {}
        override fun onHostDestroy() {}
    }

    init {
        rc.addActivityEventListener(activityListener)
        rc.addLifecycleEventListener(lifecycle)
        BridgeEvents.attach(rc)
    }

    override fun invalidate() {
        rc.removeActivityEventListener(activityListener)
        rc.removeLifecycleEventListener(lifecycle)
        listOf(rolePromise, photoPromise, ringtonePromise, backupPromise).forEach { it?.resolve(null) }
        rolePromise = null; photoPromise = null; ringtonePromise = null; backupPromise = null; backupText = null
        scope.cancel()
        watching = false
        tone?.release()
        tone = null
        super.invalidate()
    }

    override fun getName() = "Dialer"

    private fun isDefault() =
        runCatching { rc.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER) }.getOrDefault(false)

    private fun launch(promise: Promise, block: suspend () -> Any?) {
        scope.launch {
            try { promise.resolve(block()) } catch (e: Exception) { promise.reject("E_DIALER", e.message ?: e.javaClass.simpleName, e) }
        }
    }

    /** Disk, database and content-provider work: never on the bridge thread, which every other call waits behind. */
    private fun io(promise: Promise, block: () -> Any?) = launch(promise) { withContext(Dispatchers.IO) { block() } }

    /** Telecom's Call objects belong to the main thread (CallManager mutates its list there). */
    private fun main(promise: Promise, block: () -> Any?) = launch(promise) { block() }

    private fun sync(promise: Promise, block: () -> Any?) {
        try { promise.resolve(block()) } catch (e: Exception) { promise.reject("E_DIALER", e.message ?: e.javaClass.simpleName, e) }
    }

    private fun start(intent: Intent) {
        try { rc.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) { }
    }

    /**
     * Opens another app's screen from the visible activity, the way a Contacts app does. Some phones (MIUI,
     * HyperOS) quietly drop screens started from the application context, so that is only the fallback.
     * Runs on the main thread; false when nothing could take the intent.
     */
    private fun open(intent: Intent): Boolean {
        val act = currentActivity?.takeIf { !it.isFinishing && !it.isDestroyed }
        return try {
            if (act != null) act.startActivity(intent) else rc.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun fileUri(f: File): Uri = FileProvider.getUriForFile(rc, "${rc.packageName}.files", f)

    private fun share(uri: Uri, mime: String) = start(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null,
        )
    )

    // ---------------------------------------------------------------- data

    @ReactMethod fun getRecents(promise: Promise) = launch(promise) {
        val a = JSONArray()
        Repository.recents(rc).forEach {
            a.put(
                JSONObject().put("id", it.id.toDouble()).put("number", it.number).put("name", it.name ?: JSONObject.NULL)
                    .put("type", it.type).put("date", it.date.toDouble()).put("durationSec", it.durationSec.toDouble())
            )
        }
        a.toString()
    }

    @ReactMethod fun getContacts(promise: Promise) = launch(promise) {
        val a = JSONArray()
        Repository.contacts(rc).forEach {
            a.put(
                JSONObject().put("id", it.id.toDouble()).put("name", it.name).put("number", it.number).put("starred", it.starred)
                    .put("contactId", it.contactId.toDouble()).put("photoUri", it.photoUri ?: JSONObject.NULL)
            )
        }
        a.toString()
    }

    // Contacts are read and written here, never handed off to another Contacts app.
    @ReactMethod fun getContactFull(contactId: Double, promise: Promise) = launch(promise) {
        withContext(Dispatchers.IO) { ContactStore.load(rc, contactId.toLong())?.toString() }
    }

    @ReactMethod fun getContactApps(contactId: Double, promise: Promise) = launch(promise) {
        withContext(Dispatchers.IO) { ContactStore.apps(rc, contactId.toLong()).toString() }
    }

    @ReactMethod fun openContactAction(dataId: Double, mime: String, promise: Promise) = launch(promise) {
        // The app's own screen for that action first; for a chat, its web link as a second way in.
        val intents = withContext(Dispatchers.IO) { ContactStore.actionIntents(rc, dataId.toLong(), mime) }
        val ok = intents.any { open(it) }
        com.mysoftwares.dialer.diag.AppLog.log("action", "open $mime: " + if (ok) "opened" else "no app took it (${intents.size} tried)")
        ok
    }

    @ReactMethod fun getContactAccounts(promise: Promise) = launch(promise) {
        withContext(Dispatchers.IO) { ContactStore.accounts(rc).toString() }
    }

    @ReactMethod fun saveContact(formJson: String, promise: Promise) = launch(promise) {
        withContext(Dispatchers.IO) { ContactStore.save(rc, JSONObject(formJson)).toString() }
    }

    /** Links the given contacts into one person (reversible in the system Contacts app). */
    @ReactMethod fun linkContacts(idsJson: String, promise: Promise) = launch(promise) {
        val arr = org.json.JSONArray(idsJson)
        val ids = List(arr.length()) { arr.getDouble(it).toLong() }
        withContext(Dispatchers.IO) { ContactStore.link(rc, ids) }
    }

    @ReactMethod fun deleteContact(contactId: Double, promise: Promise) = launch(promise) {
        withContext(Dispatchers.IO) { ContactStore.delete(rc, contactId.toLong()) }
    }

    @ReactMethod fun pickPhoto(promise: Promise) {
        val act = currentActivity ?: return promise.reject("E_DIALER", "No activity")
        photoPromise?.resolve(null)
        photoPromise = promise
        val intent = if (Build.VERSION.SDK_INT >= 33) Intent(MediaStore.ACTION_PICK_IMAGES)
        else Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        try {
            act.startActivityForResult(intent, REQ_PHOTO)
        } catch (_: ActivityNotFoundException) {
            photoPromise = null
            promise.resolve(null)
        }
    }

    /** Asks where to save the backup (the system "Save as" screen) and writes it there. Resolves true when saved. */
    @ReactMethod fun saveBackupFile(name: String, text: String, promise: Promise) {
        val act = currentActivity ?: return promise.reject("E_DIALER", "No activity")
        backupPromise?.resolve(null)
        backupPromise = promise
        backupText = text
        try {
            act.startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, name), REQ_BACKUP_SAVE)
        } catch (_: ActivityNotFoundException) {
            backupPromise = null; backupText = null
            promise.resolve(false)
        }
    }

    /** Lets the user pick a backup file and returns its text, or null when cancelled. */
    @ReactMethod fun openBackupFile(promise: Promise) {
        val act = currentActivity ?: return promise.reject("E_DIALER", "No activity")
        backupPromise?.resolve(null)
        backupPromise = promise
        backupText = null
        try {
            act.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_BACKUP_OPEN)
        } catch (_: ActivityNotFoundException) {
            backupPromise = null
            promise.resolve(null)
        }
    }

    @ReactMethod fun pickRingtone(current: String?, promise: Promise) {
        val act = currentActivity ?: return promise.reject("E_DIALER", "No activity")
        ringtonePromise?.resolve(null)
        ringtonePromise = promise
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current?.let { Uri.parse(it) } ?: Settings.System.DEFAULT_RINGTONE_URI)
        try {
            act.startActivityForResult(intent, REQ_RINGTONE)
        } catch (_: ActivityNotFoundException) {
            ringtonePromise = null
            promise.resolve(null)
        }
    }

    /** Starts watching the call log and contacts; JS gets a "dataChanged" event on every change. */
    @ReactMethod fun startWatchingData(promise: Promise) {
        if (!watching) {
            watching = true
            scope.launch { Repository.changes(rc).collect { BridgeEvents.emit("dataChanged", null) } }
        }
        promise.resolve(true)
    }

    // ---------------------------------------------------------------- calls

    @ReactMethod fun getSims(promise: Promise) = io(promise) {
        JSONArray().apply {
            Sims.list(rc).forEach { put(JSONObject().put("id", it.id).put("label", it.label).put("number", it.number ?: JSONObject.NULL)) }
        }.toString()
    }

    @ReactMethod fun placeCall(number: String, simId: String?, promise: Promise) = sync(promise) {
        val handle = simId?.let { id -> Sims.list(rc).firstOrNull { it.id == id }?.handle }
        Dialing.place(rc, number, handle)
        true
    }

    @ReactMethod fun placeVoicemail(promise: Promise) = sync(promise) { Dialing.voicemail(rc); true }
    @ReactMethod fun isEmergencyNumber(number: String, promise: Promise) = sync(promise) { Dialing.isEmergency(number) }

    @ReactMethod fun getCallState(promise: Promise) = sync(promise) { BridgeEvents.callJson(CallManager.ui.value) }
    @ReactMethod fun getCallAudio(promise: Promise) = sync(promise) { BridgeEvents.audioJson(CallManager.audio.value) }
    @ReactMethod fun getEnded(promise: Promise) = sync(promise) { BridgeEvents.endedJson(CallManager.ended.value) }

    @ReactMethod fun answer(promise: Promise) = main(promise) { CallManager.answer(); true }
    @ReactMethod fun hangUp(promise: Promise) = main(promise) { buzz(160); CallManager.hangUp(); true }
    @ReactMethod fun rejectWithMessage(text: String, promise: Promise) = main(promise) { CallManager.rejectWithMessage(rc, text); true }
    @ReactMethod fun toggleHold(promise: Promise) = main(promise) { CallManager.toggleHold(); true }
    @ReactMethod fun merge(promise: Promise) = main(promise) { CallManager.merge(); true }
    @ReactMethod fun swap(promise: Promise) = main(promise) { CallManager.swap(); true }
    @ReactMethod fun setMuted(muted: Boolean, promise: Promise) = main(promise) { CallManager.setMuted(muted); true }
    @ReactMethod fun setRoute(route: Int, promise: Promise) = main(promise) { CallManager.setRoute(route); true }
    @ReactMethod fun sendDtmf(digit: String, promise: Promise) = main(promise) { digit.firstOrNull()?.let { CallManager.sendDtmf(it) }; true }
    @ReactMethod fun splitParticipant(key: Int, promise: Promise) = main(promise) { CallManager.splitParticipant(key); true }
    @ReactMethod fun dropParticipant(key: Int, promise: Promise) = main(promise) { CallManager.dropParticipant(key); true }
    private var asking = false

    /** Shows the phone's fingerprint / face / screen-lock prompt. Resolves "ok", "failed" or "unavailable" (no lock set up). */
    @ReactMethod fun authenticate(title: String, promise: Promise) {
        val act = currentActivity as? androidx.fragment.app.FragmentActivity ?: return promise.resolve("unavailable")
        UiThreadUtil.runOnUiThread {
            val allowed = androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK or androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
            if (androidx.biometric.BiometricManager.from(act).canAuthenticate(allowed) != androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS) {
                return@runOnUiThread promise.resolve("unavailable")
            }
            if (asking) return@runOnUiThread promise.resolve("failed")
            asking = true
            val prompt = androidx.biometric.BiometricPrompt(
                act, androidx.core.content.ContextCompat.getMainExecutor(act),
                object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) {
                        asking = false; promise.resolve("ok")
                    }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        asking = false; promise.resolve("failed")
                    }
                },
            )
            val info = androidx.biometric.BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(allowed).build()
            runCatching { prompt.authenticate(info) }.onFailure { asking = false; promise.resolve("failed") }
        }
    }

    @ReactMethod fun clearEnded(promise: Promise) = main(promise) { CallManager.clearEnded(); true }

    @ReactMethod fun startRecording(label: String, promise: Promise) = main(promise) { CallRecorder.start(rc, label); true }
    @ReactMethod fun stopRecording(promise: Promise) = main(promise) { CallRecorder.stop(); true }
    @ReactMethod fun isRecording(promise: Promise) = sync(promise) { CallRecorder.isRecording.value }

    @ReactMethod fun openInCall(promise: Promise) = sync(promise) {
        start(Intent(rc, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)); true
    }

    @ReactMethod fun openKeypad(promise: Promise) = sync(promise) {
        start(
            Intent(rc, com.mysoftwares.dialer.MainActivity::class.java)
                .putExtra(com.mysoftwares.dialer.MainActivity.EXTRA_TAB, com.mysoftwares.dialer.MainActivity.TAB_KEYPAD)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        ); true
    }

    @ReactMethod fun closeInCall(promise: Promise) = sync(promise) { InCallActivity.finishIfOpen(); true }

    // ---------------------------------------------------------------- system helpers

    @ReactMethod fun isDefaultDialer(promise: Promise) = sync(promise) { isDefault() }

    @ReactMethod fun requestDefaultDialer(promise: Promise) {
        val rm = rc.getSystemService(RoleManager::class.java)
        val act = currentActivity
        when {
            !rm.isRoleAvailable(RoleManager.ROLE_DIALER) -> promise.resolve(false)
            rm.isRoleHeld(RoleManager.ROLE_DIALER) -> promise.resolve(true)
            act == null -> promise.reject("E_DIALER", "No activity")
            else -> {
                rolePromise?.resolve(false)
                rolePromise = promise
                act.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER), REQ_ROLE)
            }
        }
    }

    @ReactMethod fun sendSms(number: String, promise: Promise) = sync(promise) { NumberTools.sendMessage(rc, number); true }

    @ReactMethod fun setStarred(contactId: Double, on: Boolean, promise: Promise) = io(promise) {
        runCatching {
            rc.contentResolver.update(
                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId.toLong()),
                ContentValues().apply { put(ContactsContract.Contacts.STARRED, if (on) 1 else 0) }, null, null,
            ) > 0
        }.getOrDefault(false)
    }

    @ReactMethod fun deleteCallLog(idsJson: String, promise: Promise) = io(promise) {
        val a = JSONArray(idsJson)
        runCatching { NumberTools.deleteFromHistory(rc, (0 until a.length()).map { a.getLong(it) }) }.getOrDefault(false)
    }

    @ReactMethod fun shareText(text: String, promise: Promise) = sync(promise) {
        start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)); true
    }

    @ReactMethod fun shareCsv(csv: String, promise: Promise) = io(promise) {
        val f = File(File(rc.cacheDir, "exports").apply { mkdirs() }, "call-history.csv").apply { writeText(csv) }
        share(fileUri(f), "text/csv"); true
    }

    /** Whether Dialer may draw the call pill and pop-up over other apps. */
    @ReactMethod fun overlayAllowed(promise: Promise) = sync(promise) { Settings.canDrawOverlays(rc) }
    /** Opens the "Display over other apps" screen for Dialer. */
    @ReactMethod fun requestOverlay(promise: Promise) = sync(promise) {
        start(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${rc.packageName}")))
        true
    }
    @ReactMethod fun openSoundSettings(promise: Promise) = sync(promise) { start(Intent(Settings.ACTION_SOUND_SETTINGS)); true }
    /** Opens one of a fixed set of system screens that affect call quality. */
    @ReactMethod fun openSystemScreen(kind: String, promise: Promise) = sync(promise) {
        val action = when (kind) {
            "mobile" -> Settings.ACTION_NETWORK_OPERATOR_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "wireless" -> Settings.ACTION_WIRELESS_SETTINGS
            else -> return@sync false
        }
        start(Intent(action))
        true
    }

    @ReactMethod fun openAppSettings(promise: Promise) = sync(promise) {
        start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${rc.packageName}"))); true
    }
    @ReactMethod fun openUrl(url: String, promise: Promise) = main(promise) { open(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    @ReactMethod fun playTone(digit: String, promise: Promise) = sync(promise) {
        val t = tone ?: runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 100) }.getOrNull().also { tone = it }
        val code = when (digit) {
            "*" -> ToneGenerator.TONE_DTMF_S
            "#" -> ToneGenerator.TONE_DTMF_P
            else -> ToneGenerator.TONE_DTMF_0 + (digit.toIntOrNull() ?: 0)
        }
        t?.startTone(code, 120)
        true
    }

    @ReactMethod fun copyText(text: String, promise: Promise) = sync(promise) {
        rc.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Phone number", text)); true
    }

    /** Text currently on the clipboard (used to restore a settings backup). */
    @ReactMethod fun readClipboard(promise: Promise) = sync(promise) {
        rc.getSystemService(ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(rc)?.toString()
    }

    @ReactMethod fun isLocked(promise: Promise) = sync(promise) {
        rc.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked ?: false
    }

    @ReactMethod fun remindLater(number: String, name: String?, minutes: Double, promise: Promise) = io(promise) {
        ReminderWorker.schedule(rc, number, name, minutes.toLong()); true
    }

    @ReactMethod fun haptic(promise: Promise) = sync(promise) {
        // A short tick straight from the vibrator, so it is felt even when the phone's own "touch feedback" is off.
        val v = rc.getSystemService(android.os.Vibrator::class.java)
        if (v != null && v.hasVibrator()) {
            v.vibrate(android.os.VibrationEffect.createOneShot(22, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            val view = currentActivity?.window?.decorView
            if (view != null) UiThreadUtil.runOnUiThread { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
        }
        true
    }

    /** A strong double buzz (used when ending a call). Unlike keyboard haptics, it does not depend on the touch-feedback setting. */
    @ReactMethod fun vibrate(ms: Int, promise: Promise) = sync(promise) { buzz(ms); true }

    /**
     * Two strong pulses at full strength (where the motor allows it) so they are felt through a case or a pocket.
     * Sent with an alarm usage: plain vibrations are dropped on some phones while a call is active.
     */
    @Suppress("DEPRECATION")
    private fun buzz(ms: Int) {
        val v = rc.getSystemService(android.os.Vibrator::class.java)
        if (v == null || !v.hasVibrator()) return
        val on = ms.toLong().coerceIn(10, 400)
        val effect = if (v.hasAmplitudeControl()) {
            android.os.VibrationEffect.createWaveform(longArrayOf(0, on, 70, on), intArrayOf(0, 255, 0, 255), -1)
        } else {
            android.os.VibrationEffect.createWaveform(longArrayOf(0, on, 70, on), -1)
        }
        val attrs = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_ALARM)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        runCatching { v.vibrate(effect, attrs) }.onFailure { runCatching { v.vibrate(effect) } }
    }

    // ---------------------------------------------------------------- blocked numbers

    @ReactMethod fun canBlockNumbers(promise: Promise) = io(promise) { BlockedNumbers.available(rc) }

    @ReactMethod fun getBlocked(promise: Promise) = io(promise) {
        JSONArray().apply { BlockedNumbers.list(rc).forEach { put(JSONObject().put("id", it.id.toDouble()).put("number", it.number)) } }.toString()
    }

    @ReactMethod fun blockNumber(number: String, promise: Promise) = io(promise) { BlockedNumbers.block(rc, number) }
    @ReactMethod fun unblockNumber(number: String, promise: Promise) = io(promise) { BlockedNumbers.unblock(rc, number) }

    // ---------------------------------------------------------------- preferences (same file the native side reads)

    private fun prefs() = rc.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Which of these numbers the spam rules or the community list flag (as a JSON array of the flagged ones). */
    @ReactMethod fun spamNumbers(numbersJson: String, promise: Promise) = io(promise) {
        val arr = org.json.JSONArray(numbersJson)
        JSONArray().apply {
            for (i in 0 until arr.length()) {
                val n = arr.getString(i)
                if (com.mysoftwares.dialer.data.SpamFilter.classify(rc, n) != com.mysoftwares.dialer.data.SpamFilter.Kind.NONE) put(n)
            }
        }.toString()
    }

    @ReactMethod fun getPrefs(promise: Promise) = io(promise) {
        com.mysoftwares.dialer.data.SpamList.refreshIfStale(rc)
        JSONObject().apply { prefs().all.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }.toString()
    }

    @ReactMethod fun setBoolPref(key: String, value: Boolean, promise: Promise) = sync(promise) { prefs().edit().putBoolean(key, value).apply(); true }
    @ReactMethod fun setIntPref(key: String, value: Int, promise: Promise) = sync(promise) { prefs().edit().putInt(key, value).apply(); true }
    @ReactMethod fun setStringPref(key: String, value: String?, promise: Promise) = sync(promise) {
        if (value == null) prefs().edit().remove(key).apply() else prefs().edit().putString(key, value).apply(); true
    }
    @ReactMethod fun rescheduleUpdates(promise: Promise) = sync(promise) { UpdateScheduler.schedule(rc); true }

    // ---------------------------------------------------------------- recordings

    @ReactMethod fun getRecordings(promise: Promise) = io(promise) {
        val files = RecordingService.dir(rc).listFiles { f -> f.extension == "m4a" }?.sortedByDescending { it.lastModified() }.orEmpty()
        JSONArray().apply {
            files.forEach { put(JSONObject().put("name", it.name).put("size", it.length().toDouble()).put("modified", it.lastModified().toDouble())) }
        }.toString()
    }

    private fun recording(name: String): File? =
        File(RecordingService.dir(rc), File(name).name).takeIf { it.isFile }

    @ReactMethod fun deleteRecording(name: String, promise: Promise) = io(promise) { recording(name)?.delete() ?: false }

    @ReactMethod fun openRecording(name: String, shareIt: Boolean, promise: Promise) = sync(promise) {
        val f = recording(name) ?: return@sync false
        val uri = fileUri(f)
        if (shareIt) share(uri, "audio/mp4")
        else start(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        true
    }

    @ReactMethod fun purgeRecordings(promise: Promise) = io(promise) { RecordingRetention.purge(rc).toDouble() }

    // ---------------------------------------------------------------- updates

    @ReactMethod fun checkForUpdate(promise: Promise) = launch(promise) {
        UpdateManager(rc).check()?.let {
            JSONObject().put("version", it.version).put("notes", it.notes).put("apkUrl", it.apkUrl).put("apkName", it.apkName)
                .put("sizeBytes", it.sizeBytes.toDouble()).put("sha256Url", it.sha256Url ?: JSONObject.NULL).toString()
        }
    }

    @ReactMethod fun downloadAndInstall(infoJson: String, promise: Promise) = launch(promise) {
        val o = JSONObject(infoJson)
        val info = UpdateInfo(
            version = o.getString("version"), notes = o.optString("notes"), apkUrl = o.getString("apkUrl"),
            apkName = o.getString("apkName"), sizeBytes = o.optLong("sizeBytes"),
            sha256Url = if (o.isNull("sha256Url")) null else o.getString("sha256Url"),
        )
        var lastPercent = -1
        UpdateManager(rc).downloadAndInstall(info) { p ->
            val percent = (p * 100).toInt()
            if (percent != lastPercent) { // at most 101 events per download, not one per 64 KB chunk
                lastPercent = percent
                BridgeEvents.emit("updateProgress", (percent / 100.0).toString())
            }
        }
        true
    }

    @ReactMethod fun canRequestInstalls(promise: Promise) = sync(promise) { rc.packageManager.canRequestPackageInstalls() }
    @ReactMethod fun openInstallSettings(promise: Promise) = sync(promise) {
        start(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${rc.packageName}"))); true
    }

    // ---------------------------------------------------------------- diagnostics

    @ReactMethod fun getVersionInfo(promise: Promise) = sync(promise) {
        JSONObject().put("name", BuildConfig.VERSION_NAME).put("code", BuildConfig.VERSION_CODE)
            .put("repo", BuildConfig.UPDATE_REPO).put("sdk", Build.VERSION.SDK_INT).toString()
    }

    @ReactMethod fun appLog(tag: String, msg: String, promise: Promise) = sync(promise) { com.mysoftwares.dialer.diag.AppLog.log(tag, msg); true }
    @ReactMethod fun getAppLog(promise: Promise) = io(promise) { com.mysoftwares.dialer.diag.AppLog.tail(rc) }
    @ReactMethod fun clearAppLog(promise: Promise) = io(promise) { com.mysoftwares.dialer.diag.AppLog.clear(rc); true }
    @ReactMethod fun shareAppLog(promise: Promise) = sync(promise) {
        val f = com.mysoftwares.dialer.diag.AppLog.file(rc)
        if (f.isFile) { share(fileUri(f), "text/plain"); true } else false
    }
    @ReactMethod fun getLastCrash(promise: Promise) = io(promise) { CrashLog.last(rc) }
    @ReactMethod fun clearCrash(promise: Promise) = io(promise) { CrashLog.clear(rc); true }
    @ReactMethod fun shareCrash(promise: Promise) = sync(promise) {
        val f = CrashLog.file(rc)
        if (f.isFile) { share(fileUri(f), "text/plain"); true } else false
    }

    @ReactMethod fun hasPermission(permission: String, promise: Promise) = sync(promise) { rc.has(permission) }

    companion object {
        private const val REQ_ROLE = 4711
        private const val REQ_PHOTO = 4712
        private const val REQ_RINGTONE = 4713
        private const val REQ_BACKUP_SAVE = 4714
        private const val REQ_BACKUP_OPEN = 4715
        private var watching = false
    }
}
