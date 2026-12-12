package com.mysoftwares.dialer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mysoftwares.dialer.data.AppPrefs
import com.mysoftwares.dialer.update.UpdateInfo
import com.mysoftwares.dialer.update.UpdateManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val progress: Float) : UpdateState
    data object Installing : UpdateState
    data class Error(val message: String) : UpdateState
}

class UpdateViewModel(app: Application) : AndroidViewModel(app) {
    private val manager = UpdateManager(app)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var lastInfo: UpdateInfo? = null

    /** Re-run whatever failed last: the download/install if we had one, otherwise the check. */
    fun retry() { lastInfo?.let { install(it) } ?: check() }

    fun skip(info: UpdateInfo) {
        AppPrefs.setSkippedVersion(getApplication(), info.version)
        _state.value = UpdateState.Idle
    }

    fun check() {
        _state.value = UpdateState.Checking
        viewModelScope.launch {
            _state.value = try {
                manager.check()?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
            } catch (e: Exception) {
                UpdateState.Error("Couldn't check for updates: ${e.message}")
            }
        }
    }

    fun install(info: UpdateInfo) {
        lastInfo = info
        AppPrefs.setLastUpdateError(getApplication(), null)
        _state.value = UpdateState.Downloading(0f)
        viewModelScope.launch {
            _state.value = try {
                manager.downloadAndInstall(info) { _state.value = UpdateState.Downloading(it) }
                UpdateState.Installing
            } catch (e: Exception) {
                UpdateState.Error("Update failed: ${e.message}")
            }
        }
    }
}
