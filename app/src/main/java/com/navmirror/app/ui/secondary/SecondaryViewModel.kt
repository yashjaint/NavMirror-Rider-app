package com.navmirror.app.ui.secondary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.navmirror.app.data.mirror.NsdDisplayDiscovery
import com.navmirror.app.data.mirror.WebSocketMirrorTransport
import com.navmirror.domain.model.ClusterDisplayState
import com.navmirror.domain.repository.MirrorTransport
import com.navmirror.domain.usecase.ClusterStateReducer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Manages WebSocket/NSD hosting and reduces mirrored telemetry into [ClusterDisplayState]. */
@HiltViewModel
class SecondaryViewModel @Inject constructor(
    private val mirrorTransport: MirrorTransport,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ClusterDisplayState())
    val uiState: StateFlow<ClusterDisplayState> = _uiState.asStateFlow()

    private var hostingStarted = false

    init {
        observeTransport()
    }

    private fun observeTransport() {
        viewModelScope.launch {
            mirrorTransport.hostingEndpoint.collect { endpoint ->
                _uiState.update { it.copy(hostingEndpoint = endpoint) }
            }
        }
        viewModelScope.launch {
            mirrorTransport.connectionState.collect { connState ->
                _uiState.update { current ->
                    ClusterStateReducer.onConnectionStateChanged(current, connState)
                }
            }
        }
        viewModelScope.launch {
            mirrorTransport.incomingMessages.collect { envelope ->
                _uiState.update { current ->
                    ClusterStateReducer.onMessageReceived(current, envelope.payload)
                }
            }
        }
    }

    fun startDisplayHosting(widthPx: Int, heightPx: Int) {
        if (hostingStarted) return
        hostingStarted = true
        val displayName = "${NsdDisplayDiscovery.defaultDeviceName()} Cluster"
        viewModelScope.launch {
            mirrorTransport.startHosting(
                displayName = displayName,
                port = WebSocketMirrorTransport.DEFAULT_PORT,
                widthPx = widthPx,
                heightPx = heightPx,
            )
        }
    }

    fun stopDisplayHosting() {
        if (!hostingStarted) return
        hostingStarted = false
        mirrorTransport.stopHosting()
    }

    fun terminateConnection() {
        viewModelScope.launch {
            mirrorTransport.disconnect("Terminated from secondary display")
        }
    }

    override fun onCleared() {
        stopDisplayHosting()
        super.onCleared()
    }
}
