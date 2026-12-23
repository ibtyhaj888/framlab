package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.SettingsRepository
import com.example.data.ShotRepository
import com.example.domain.AnalysisMode
import com.example.domain.CoachSettings
import com.example.domain.FlashOption
import com.example.domain.GridMode
import com.example.domain.HorizonReading
import com.example.domain.LiveAnalysisState
import com.example.domain.ShotRecord
import com.example.ml.CompositionEngine
import com.example.ml.HorizonSensorMonitor
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class CameraUiState(
    val analysisMode: AnalysisMode = AnalysisMode.AUTO,
    val gridMode: GridMode = GridMode.THIRDS,
    val flashOption: FlashOption = FlashOption.OFF,
    val isFrontCamera: Boolean = false,
    val isLightingPanelOpen: Boolean = false,
    val isSettingsSheetOpen: Boolean = false,
    val isAnalyzingImport: Boolean = false,
    val evIndex: Int = 0,
    val evMinIndex: Int = -6,
    val evMaxIndex: Int = 6,
    val evStep: Float = 0.33f,
    val autoCaptureProgress: Float = 0f,
    val shutterPulseCount: Int = 0,
    val cameraUnavailable: Boolean = false,
    val toastMessage: String? = null
) {
    val currentEvValue: Float get() = evIndex * evStep
    val supportsExposureCompensation: Boolean get() = evMaxIndex > evMinIndex
}

sealed interface StudioEvent {
    data object TriggerCapture : StudioEvent
    data class OpenShotDetail(val shotId: Long) : StudioEvent
    data object HapticLockPulse : StudioEvent
}

class CameraStudioViewModel(
    private val shotRepository: ShotRepository,
    private val settingsRepository: SettingsRepository,
    private val horizonMonitor: HorizonSensorMonitor
) : ViewModel() {

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val _analysisState = MutableStateFlow(LiveAnalysisState())
    val analysisState: StateFlow<LiveAnalysisState> = _analysisState.asStateFlow()

    private val _events = MutableSharedFlow<StudioEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<StudioEvent> = _events.asSharedFlow()

    val settings: StateFlow<CoachSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CoachSettings())

    val shots: StateFlow<List<ShotRecord>> = shotRepository.observeShots()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var latestHorizon = HorizonReading()
    private var wasLocked = false
    private var lockStartMs = 0L
    private var lastAutoCaptureMs = 0L
    private var lastLockHapticMs = 0L

    init {
        viewModelScope.launch {
            horizonMonitor.observeHorizon().collect { reading ->
                latestHorizon = reading
                _analysisState.update { current ->
                    val horizonScore = CompositionEngine.scoreHorizon(reading)
                    val total = CompositionEngine.computeTotalScore(
                        compositionScore = current.compositionScore,
                        lightingScore = current.lightingScore,
                        horizonScore = horizonScore,
                        hasHorizon = reading.isAvailable
                    )
                    current.copy(
                        horizon = reading,
                        horizonScore = horizonScore,
                        totalScore = total
                    )
                }
            }
        }
    }

    fun onLiveAnalysisUpdate(raw: LiveAnalysisState) {
        val horizonScore = CompositionEngine.scoreHorizon(latestHorizon)
        val total = CompositionEngine.computeTotalScore(
            compositionScore = raw.compositionScore,
            lightingScore = raw.lightingScore,
            horizonScore = horizonScore,
            hasHorizon = latestHorizon.isAvailable
        )
        val currentSettings = settings.value
        val locked = total >= 82 || (raw.framingSuggestion?.isLocked == true && raw.lightingScore >= 76)

        val now = System.currentTimeMillis()
        if (locked && !wasLocked && currentSettings.enableHaptics && now - lastLockHapticMs > 1800L) {
            lastLockHapticMs = now
            _events.tryEmit(StudioEvent.HapticLockPulse)
        }
        wasLocked = locked

        // Smart Auto-Capture countdown when enabled and score holds above threshold
        val eligibleForAutoSnap = currentSettings.autoCaptureEnabled &&
            total >= currentSettings.autoCaptureThreshold &&
            (now - lastAutoCaptureMs) > 3200L

        if (eligibleForAutoSnap) {
            if (lockStartMs == 0L) lockStartMs = now
            val elapsed = now - lockStartMs
            val progress = (elapsed / 1200f).coerceIn(0f, 1f)
            _uiState.update { it.copy(autoCaptureProgress = progress) }
            if (progress >= 1f) {
                lockStartMs = 0L
                lastAutoCaptureMs = now
                _uiState.update { it.copy(autoCaptureProgress = 0f) }
                _events.tryEmit(StudioEvent.TriggerCapture)
            }
        } else {
            lockStartMs = 0L
            if (_uiState.value.autoCaptureProgress != 0f) {
                _uiState.update { it.copy(autoCaptureProgress = 0f) }
            }
        }

        _analysisState.value = raw.copy(
            horizon = latestHorizon,
            horizonScore = horizonScore,
            totalScore = total,
            isShotLocked = locked
        )
    }

    fun setAnalysisMode(mode: AnalysisMode) {
        _uiState.update { it.copy(analysisMode = mode) }
    }

    fun cycleGridMode() {
        _uiState.update { state ->
            val values = GridMode.entries
            val next = values[(values.indexOf(state.gridMode) + 1) % values.size]
            state.copy(gridMode = next)
        }
    }

    fun setGridMode(mode: GridMode) {
        _uiState.update { it.copy(gridMode = mode) }
    }

    fun cycleFlashOption() {
        _uiState.update { state ->
            val values = FlashOption.entries
            val next = values[(values.indexOf(state.flashOption) + 1) % values.size]
            state.copy(flashOption = next)
        }
    }

    fun flipCamera() {
        _uiState.update { it.copy(isFrontCamera = !it.isFrontCamera, evIndex = 0) }
    }

    fun toggleLightingPanel() {
        _uiState.update { it.copy(isLightingPanelOpen = !it.isLightingPanelOpen) }
    }

    fun setLightingPanelOpen(open: Boolean) {
        _uiState.update { it.copy(isLightingPanelOpen = open) }
    }

    fun setSettingsSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isSettingsSheetOpen = open) }
    }

    fun setCameraUnavailable(unavailable: Boolean) {
        _uiState.update { it.copy(cameraUnavailable = unavailable) }
    }

    fun updateExposureRange(minIdx: Int, maxIdx: Int, step: Float, currentIdx: Int) {
        _uiState.update {
            it.copy(
                evMinIndex = minIdx,
                evMaxIndex = maxIdx,
                evStep = if (step > 0f) step else 0.33f,
                evIndex = currentIdx.coerceIn(minIdx, maxIdx)
            )
        }
    }

    fun setEvIndex(index: Int) {
        _uiState.update {
            it.copy(evIndex = index.coerceIn(it.evMinIndex, it.evMaxIndex))
        }
    }

    fun applySuggestedEvDelta(deltaEv: Float) {
        _uiState.update { state ->
            if (!state.supportsExposureCompensation) return@update state
            val step = state.evStep.coerceAtLeast(0.1f)
            val deltaSteps = (deltaEv / step).roundToInt()
            val target = (state.evIndex + deltaSteps).coerceIn(state.evMinIndex, state.evMaxIndex)
            state.copy(evIndex = target)
        }
    }

    fun resetEv() {
        _uiState.update { it.copy(evIndex = 0.coerceIn(it.evMinIndex, it.evMaxIndex)) }
    }

    fun toggleMlOverlay() {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(mlOverlayEnabled = !it.mlOverlayEnabled) }
        }
    }

    fun updateSettings(transform: (CoachSettings) -> CoachSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(transform)
        }
    }

    fun onPhotoCaptured(uri: Uri) {
        val snapshot = _analysisState.value
        val state = _uiState.value
        _uiState.update { it.copy(shutterPulseCount = it.shutterPulseCount + 1) }
        viewModelScope.launch {
            shotRepository.saveCapturedShot(
                uri = uri,
                analysis = snapshot,
                mode = state.analysisMode,
                evUsed = state.currentEvValue
            )
            _uiState.update { it.copy(toastMessage = "Saved to Pictures/FrameLab (Score ${snapshot.totalScore})") }
        }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun importAndAnalyzePhoto(uri: Uri, navigateToDetail: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingImport = true) }
            val result = runCatching {
                shotRepository.importAndAnalyzePhoto(
                    sourceUri = uri,
                    mode = _uiState.value.analysisMode,
                    gridMode = _uiState.value.gridMode.takeIf { it != GridMode.OFF } ?: GridMode.THIRDS
                )
            }.getOrNull()
            _uiState.update { it.copy(isAnalyzingImport = false) }
            if (result != null) {
                if (navigateToDetail) {
                    _events.tryEmit(StudioEvent.OpenShotDetail(result.id))
                } else {
                    _uiState.update { it.copy(toastMessage = "Analyzed photo (Score ${result.totalScore})") }
                }
            } else {
                _uiState.update { it.copy(toastMessage = "Could not analyze that photo.") }
            }
        }
    }

    fun deleteShot(shot: ShotRecord) {
        viewModelScope.launch {
            shotRepository.deleteShot(shot)
        }
    }

    fun observeShot(id: Long) = shotRepository.observeShotById(id)

    class Factory(
        private val shotRepository: ShotRepository,
        private val settingsRepository: SettingsRepository,
        private val horizonMonitor: HorizonSensorMonitor
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CameraStudioViewModel(shotRepository, settingsRepository, horizonMonitor) as T
        }
    }
}
