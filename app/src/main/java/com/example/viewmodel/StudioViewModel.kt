package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.ai.RachibAiService
import com.example.data.StudioRepository
import com.example.media.ExportedVideoResult
import com.example.media.VideoExporter
import com.example.media.VoiceoverEngine
import com.example.model.AgeStatus
import com.example.model.AmbientMusic
import com.example.model.CameraMotion
import com.example.model.FlowAspectRatio
import com.example.model.FlowNotification
import com.example.model.FlowPhoto
import com.example.model.FlowProject
import com.example.model.FlowScene
import com.example.model.NotificationStatus
import com.example.model.PhotoStatus
import com.example.model.QueueStatus
import com.example.model.SceneStatus
import com.example.model.UserProfile
import com.example.model.VisualStyle
import com.example.model.VoiceLanguage
import com.example.model.VoiceTone
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "StudioViewModel"

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progress: Float) : ExportUiState
    data class Success(val result: ExportedVideoResult) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

data class QueueTaskUi(
    val id: String,
    val label: String,
    val status: String
)

data class StudioUiControls(
    val promptText: String = "",
    val photoPromptText: String = "",
    val selectedStyle: VisualStyle = VisualStyle.CINEMATIC,
    val selectedAspectRatio: FlowAspectRatio = FlowAspectRatio.RATIO_16_9,
    val selectedVoiceTone: VoiceTone = VoiceTone.STORYTELLING,
    val selectedVoiceLanguage: VoiceLanguage = VoiceLanguage.EN_US,
    val sceneCountTarget: Int = 4,
    val referenceBitmap: Bitmap? = null,
    val referenceImageLabel: String? = null,
    val isCreatingStoryboard: Boolean = false,
    val creationStatusText: String? = null,
    val isGeneratingPhoto: Boolean = false,
    val queueTasks: List<QueueTaskUi> = emptyList(),
    val isVerifyingAge: Boolean = false,
    val isPlayingPreview: Boolean = false,
    val previewSceneIndex: Int = 0,
    val statusBanner: String? = null,
    val errorMessage: String? = null
)

class StudioViewModel(
    private val repository: StudioRepository,
    private val aiService: RachibAiService,
    private val voiceoverEngine: VoiceoverEngine,
    private val exportContext: Context,
    private val currentUserId: String,
    private val currentUserDisplayName: String,
    val userEmail: String = ""
) : ViewModel() {

    val userProfileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val projectsState: StateFlow<UiState<List<FlowProject>>> = repository.observeProjects(currentUserId)
        .map<List<FlowProject>, UiState<List<FlowProject>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to observe projects"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val photosState: StateFlow<UiState<List<FlowPhoto>>> = repository.observePhotos(currentUserId)
        .map<List<FlowPhoto>, UiState<List<FlowPhoto>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to observe photos"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val notificationsState: StateFlow<UiState<List<FlowNotification>>> = repository.observeNotifications(currentUserId)
        .map<List<FlowNotification>, UiState<List<FlowNotification>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error((fsError ?: error).message ?: "Failed to load notifications"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _selectedProjectId = MutableStateFlow<String?>(null)

    val activeProject: StateFlow<FlowProject?> = combine(
        projectsState,
        _selectedProjectId
    ) { projUi, selectedId ->
        if (selectedId == null) {
            null
        } else {
            val list = (projUi as? UiState.Success)?.data.orEmpty()
            list.firstOrNull { it.id == selectedId }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeScenesState: StateFlow<UiState<List<FlowScene>>> = activeProject
        .flatMapLatest { project ->
            if (project == null || project.id.isBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeScenes(currentUserId, project.id)
                    .map<List<FlowScene>, UiState<List<FlowScene>>> { UiState.Success(it) }
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsError == null && error is CancellationException) throw error
                        emit(UiState.Error((fsError ?: error).message ?: "Failed to load scenes"))
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _controls = MutableStateFlow(StudioUiControls())
    val controls: StateFlow<StudioUiControls> = _controls.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    val speakingId: StateFlow<String?> = voiceoverEngine.speakingId

    private val _profileInitError = MutableStateFlow<String?>(null)
    val profileInitError: StateFlow<String?> = _profileInitError.asStateFlow()

    private var previewJob: Job? = null

    init {
        retryProfileInitialization()
    }

    fun retryProfileInitialization() {
        _profileInitError.value = null
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, currentUserDisplayName)
                .onFailure { err ->
                    _profileInitError.value = err.message ?: "Unable to initialize your profile."
                }
        }
    }

    fun selectProject(projectId: String) {
        stopPreview()
        _selectedProjectId.value = projectId
        _exportState.value = ExportUiState.Idle
    }

    fun startNewProject() {
        stopPreview()
        _selectedProjectId.value = null
        _exportState.value = ExportUiState.Idle
    }

    fun updatePrompt(value: String) {
        _controls.update { it.copy(promptText = value.take(2000), errorMessage = null) }
    }

    fun updatePhotoPrompt(value: String) {
        _controls.update { it.copy(photoPromptText = value.take(1500), errorMessage = null) }
    }

    fun updateStyle(style: VisualStyle) {
        _controls.update { it.copy(selectedStyle = style) }
    }

    fun updateAspectRatio(ratio: FlowAspectRatio) {
        _controls.update { it.copy(selectedAspectRatio = ratio) }
    }

    fun updateVoiceTone(tone: VoiceTone) {
        _controls.update { it.copy(selectedVoiceTone = tone) }
    }

    fun updateVoiceLanguage(language: VoiceLanguage) {
        _controls.update { it.copy(selectedVoiceLanguage = language) }
        viewModelScope.launch {
            repository.updatePreferredLanguage(currentUserId, language.code)
        }
    }

    fun updateSceneCountTarget(count: Int) {
        _controls.update { it.copy(sceneCountTarget = count.coerceIn(3, 6)) }
    }

    fun attachReferencePhotoUri(uri: Uri?) {
        if (uri == null) {
            _controls.update { it.copy(referenceBitmap = null, referenceImageLabel = null) }
            return
        }
        viewModelScope.launch {
            val bmp = aiService.decodeScaledBitmapFromUri(uri)
            if (bmp != null) {
                _controls.update {
                    it.copy(
                        referenceBitmap = bmp,
                        referenceImageLabel = uri.lastPathSegment ?: "Reference image"
                    )
                }
            } else {
                _controls.update { it.copy(errorMessage = "Could not load selected reference photo.") }
            }
        }
    }

    fun clearReferencePhoto() {
        _controls.update { it.copy(referenceBitmap = null, referenceImageLabel = null) }
    }

    fun clearMessages() {
        _controls.update { it.copy(errorMessage = null, statusBanner = null) }
    }

    fun clearStatusBanner() {
        _controls.update { it.copy(statusBanner = null) }
    }

    fun clearErrorMessage() {
        _controls.update { it.copy(errorMessage = null) }
    }

    fun submitBirthDate(year: Int, month: Int, day: Int) {
        viewModelScope.launch {
            _controls.update { it.copy(isVerifyingAge = true, errorMessage = null) }
            val result = repository.verifyBirthDate(currentUserId, year, month, day)
            _controls.update { it.copy(isVerifyingAge = false) }
            result.onFailure { err ->
                _controls.update { it.copy(errorMessage = err.localizedMessage ?: "Verification failed.") }
            }
        }
    }

    fun claimFreeStarterCredits() {
        val currentCredits = (userProfileState.value as? UiState.Success)?.data?.credits ?: 0L
        viewModelScope.launch {
            val res = repository.updateCredits(currentUserId, currentCredits + 50L)
            res.onSuccess {
                _controls.update { it.copy(statusBanner = "+50 free studio credits added!") }
            }.onFailure { err ->
                _controls.update { it.copy(errorMessage = err.localizedMessage ?: "Unable to add credits.") }
            }
        }
    }

    fun toggleVisibleWatermark(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateUserSettings(currentUserId, visibleWatermark = enabled)
        }
    }

    fun toggleAutoSubtitles(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateUserSettings(currentUserId, autoSubtitles = enabled)
        }
    }

    fun deleteAllProjects() {
        stopPreview()
        _selectedProjectId.value = null
        _exportState.value = ExportUiState.Idle
        viewModelScope.launch {
            val res = repository.deleteAllProjects(currentUserId)
            res.onSuccess {
                _controls.update { it.copy(statusBanner = "All projects deleted.") }
            }.onFailure { err ->
                _controls.update { it.copy(errorMessage = err.localizedMessage ?: "Failed to delete projects.") }
            }
        }
    }

    private fun logNotification(
        title: String,
        message: String,
        status: NotificationStatus,
        projectId: String? = null
    ) {
        viewModelScope.launch {
            repository.addNotification(
                userId = currentUserId,
                notification = FlowNotification(
                    userId = currentUserId,
                    title = title,
                    message = message,
                    status = status.name,
                    projectId = projectId
                )
            )
        }
    }

    fun generateStoryboardAndScenes() {
        val state = _controls.value
        val prompt = state.promptText.trim()
        if (prompt.length < 4) {
            _controls.update { it.copy(errorMessage = "Enter a detailed scene or story prompt first.") }
            return
        }
        val profile = (userProfileState.value as? UiState.Success)?.data
        if (profile?.resolvedAgeStatus() != AgeStatus.VERIFIED_18_PLUS) {
            _controls.update { it.copy(errorMessage = "18+ verification is required to generate content.") }
            return
        }
        val scriptCost = 5L
        if (profile.credits < scriptCost) {
            _controls.update { it.copy(errorMessage = "Not enough credits (need 5). Claim free credits in the top bar.") }
            return
        }

        viewModelScope.launch {
            _controls.update {
                it.copy(
                    isCreatingStoryboard = true,
                    creationStatusText = "Directing scenes...",
                    errorMessage = null,
                    statusBanner = null,
                    queueTasks = listOf(QueueTaskUi("script", "Scripting scenes", "Generating"))
                )
            }

            try {
                val storyboard = aiService.generateStoryboard(
                    prompt = prompt,
                    style = state.selectedStyle,
                    aspectRatio = state.selectedAspectRatio,
                    voiceTone = state.selectedVoiceTone,
                    voiceLanguage = state.selectedVoiceLanguage,
                    sceneCountTarget = state.sceneCountTarget,
                    referenceBitmap = state.referenceBitmap,
                    onStatusUpdate = { statusMsg ->
                        _controls.update { it.copy(creationStatusText = statusMsg) }
                    }
                )

                var remainingCredits = (profile.credits - scriptCost).coerceAtLeast(0L)
                repository.updateCredits(currentUserId, remainingCredits)

                val project = FlowProject(
                    userId = currentUserId,
                    title = storyboard.projectTitle,
                    prompt = prompt,
                    style = state.selectedStyle.name,
                    aspectRatio = state.selectedAspectRatio.name,
                    voiceTone = state.selectedVoiceTone.name,
                    voiceLanguage = state.selectedVoiceLanguage.code,
                    voiceSpeed = 1.0,
                    subtitlesEnabled = profile.autoSubtitles,
                    ambientMusic = AmbientMusic.CINEMATIC_DRONE.name,
                    queueStatus = QueueStatus.GENERATING.name
                )
                val scenes = storyboard.scenes.mapIndexed { idx, draft ->
                    FlowScene(
                        userId = currentUserId,
                        orderIndex = idx.toLong(),
                        title = draft.title,
                        narration = draft.narration,
                        visualPrompt = draft.visualPrompt,
                        subtitleText = draft.subtitleText,
                        cameraMotion = draft.cameraMotion.name,
                        durationSec = draft.durationSec,
                        sceneStatus = SceneStatus.SCRIPTED.name
                    )
                }

                val createRes = repository.createProjectWithScenes(currentUserId, project, scenes)
                val (projectId, sceneIds) = createRes.getOrThrow()
                _selectedProjectId.value = projectId

                val initialQueue = sceneIds.mapIndexed { idx, sId ->
                    QueueTaskUi(sId, "Scene ${idx + 1}: ${scenes[idx].title}", "Queued")
                }
                _controls.update {
                    it.copy(
                        isCreatingStoryboard = false,
                        creationStatusText = null,
                        promptText = "",
                        statusBanner = "Storyboard ready! Rendering ${sceneIds.size} scenes in queue...",
                        queueTasks = initialQueue
                    )
                }

                // Process scene-by-scene image queue sequentially
                for (idx in sceneIds.indices) {
                    val sceneId = sceneIds[idx]
                    val sceneDraft = scenes[idx]
                    val visualCost = 3L
                    if (remainingCredits < visualCost) {
                        _controls.update { ctrl ->
                            ctrl.copy(
                                queueTasks = ctrl.queueTasks.map { q ->
                                    if (q.id == sceneId) q.copy(status = "Paused (low credits)") else q
                                },
                                statusBanner = "Scene ${idx + 1} paused — claim free credits to finish rendering."
                            )
                        }
                        break
                    }

                    _controls.update { ctrl ->
                        ctrl.copy(
                            queueTasks = ctrl.queueTasks.map { q ->
                                if (q.id == sceneId) q.copy(status = "Rendering") else q
                            }
                        )
                    }
                    repository.updateSceneVisualResult(
                        currentUserId,
                        projectId,
                        sceneId,
                        null,
                        SceneStatus.GENERATING_IMAGE
                    )

                    try {
                        val (localPath, _) = aiService.generateVisualAndSave(
                            visualPrompt = sceneDraft.visualPrompt,
                            style = state.selectedStyle,
                            aspectRatio = state.selectedAspectRatio,
                            referenceBitmap = state.referenceBitmap
                        )
                        remainingCredits = (remainingCredits - visualCost).coerceAtLeast(0L)
                        repository.updateCredits(currentUserId, remainingCredits)
                        repository.updateSceneVisualResult(
                            currentUserId,
                            projectId,
                            sceneId,
                            localPath,
                            SceneStatus.IMAGE_READY
                        )
                        _controls.update { ctrl ->
                            ctrl.copy(
                                queueTasks = ctrl.queueTasks.map { q ->
                                    if (q.id == sceneId) q.copy(status = "Ready") else q
                                }
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Scene $sceneId image failed", e)
                        repository.updateSceneVisualResult(
                            currentUserId,
                            projectId,
                            sceneId,
                            null,
                            SceneStatus.ERROR
                        )
                        _controls.update { ctrl ->
                            ctrl.copy(
                                queueTasks = ctrl.queueTasks.map { q ->
                                    if (q.id == sceneId) q.copy(status = "Error") else q
                                },
                                errorMessage = "Scene ${idx + 1} render error: ${e.localizedMessage ?: "Failed"}"
                            )
                        }
                    }
                }

                repository.updateProjectQueueStatus(currentUserId, projectId, QueueStatus.READY)
                _controls.update {
                    it.copy(statusBanner = "All queued scenes processed for \"${storyboard.projectTitle}\"")
                }
                logNotification(
                    title = "Success!",
                    message = "Your flow '${storyboard.projectTitle}' (${scenes.size} scenes) finished generating. Tap to view.",
                    status = NotificationStatus.SUCCESS,
                    projectId = projectId
                )
            } catch (e: TimeoutCancellationException) {
                _controls.update {
                    it.copy(
                        isCreatingStoryboard = false,
                        creationStatusText = null,
                        queueTasks = emptyList(),
                        errorMessage = "Gemini request timed out. Please retry."
                    )
                }
                logNotification(
                    title = "Generation failed.",
                    message = "We were unable to generate your video (${e.localizedMessage ?: "Timed out"}). You have not been charged for failed scenes.",
                    status = NotificationStatus.FAILED
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Storyboard pipeline failed", e)
                _controls.update {
                    it.copy(
                        isCreatingStoryboard = false,
                        creationStatusText = null,
                        queueTasks = emptyList(),
                        errorMessage = e.localizedMessage ?: "Failed to generate storyboard."
                    )
                }
                logNotification(
                    title = "Generation failed.",
                    message = "We were unable to generate your video (${e.localizedMessage ?: "Please try again"}). You have not been charged for failed renders.",
                    status = NotificationStatus.FAILED
                )
            }
        }
    }

    fun regenerateSceneVisual(scene: FlowScene) {
        val project = activeProject.value ?: return
        val profile = (userProfileState.value as? UiState.Success)?.data ?: return
        val cost = 3L
        if (profile.credits < cost) {
            _controls.update { it.copy(errorMessage = "Need 3 credits to regenerate a scene visual.") }
            return
        }

        viewModelScope.launch {
            repository.updateSceneVisualResult(
                currentUserId,
                project.id,
                scene.id,
                null,
                SceneStatus.GENERATING_IMAGE
            )
            try {
                val (localPath, _) = aiService.generateVisualAndSave(
                    visualPrompt = scene.visualPrompt,
                    style = project.resolvedStyle(),
                    aspectRatio = project.resolvedAspectRatio(),
                    referenceBitmap = _controls.value.referenceBitmap
                )
                repository.updateCredits(currentUserId, (profile.credits - cost).coerceAtLeast(0L))
                repository.updateSceneVisualResult(
                    currentUserId,
                    project.id,
                    scene.id,
                    localPath,
                    SceneStatus.IMAGE_READY
                )
                _controls.update { it.copy(statusBanner = "Regenerated \"${scene.title}\"") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                repository.updateSceneVisualResult(
                    currentUserId,
                    project.id,
                    scene.id,
                    null,
                    SceneStatus.ERROR
                )
                _controls.update {
                    it.copy(errorMessage = e.localizedMessage ?: "Scene visual regeneration failed.")
                }
            }
        }
    }

    fun updateSceneDetails(
        scene: FlowScene,
        newTitle: String,
        newNarration: String,
        newVisualPrompt: String,
        newSubtitle: String,
        newMotion: CameraMotion,
        newDurationSec: Long
    ) {
        val project = activeProject.value ?: return
        viewModelScope.launch {
            val res = repository.updateScene(
                userId = currentUserId,
                projectId = project.id,
                sceneId = scene.id,
                updates = mapOf(
                    "title" to newTitle.trim().take(120).ifBlank { scene.title },
                    "narration" to newNarration.trim().take(1500).ifBlank { scene.narration },
                    "visualPrompt" to newVisualPrompt.trim().take(1500).ifBlank { scene.visualPrompt },
                    "subtitleText" to newSubtitle.trim().take(400),
                    "cameraMotion" to newMotion.name,
                    "durationSec" to newDurationSec.coerceIn(2L, 30L)
                )
            )
            res.onSuccess {
                val scenes = (activeScenesState.value as? UiState.Success)?.data.orEmpty()
                val newTotal = scenes.sumOf {
                    if (it.id == scene.id) newDurationSec.coerceIn(2L, 30L) else it.durationSec
                }
                repository.updateProjectProperties(
                    currentUserId,
                    project.id,
                    mapOf("totalDurationSec" to newTotal.coerceIn(0L, 600L))
                )
                _controls.update { it.copy(statusBanner = "Scene updated") }
            }.onFailure { err ->
                _controls.update { it.copy(errorMessage = err.localizedMessage ?: "Update failed") }
            }
        }
    }

    fun deleteScene(scene: FlowScene) {
        val project = activeProject.value ?: return
        val scenes = (activeScenesState.value as? UiState.Success)?.data.orEmpty()
        val remaining = scenes.filterNot { it.id == scene.id }
        viewModelScope.launch {
            repository.deleteScene(
                userId = currentUserId,
                projectId = project.id,
                sceneId = scene.id,
                newSceneCount = remaining.size.toLong(),
                newTotalDuration = remaining.sumOf { it.durationSec }
            )
        }
    }

    fun deleteProject(project: FlowProject) {
        if (activeProject.value?.id == project.id) {
            stopPreview()
            _selectedProjectId.value = null
        }
        viewModelScope.launch {
            repository.deleteProject(currentUserId, project.id)
        }
    }

    fun updateActiveProjectProperties(
        voiceTone: VoiceTone? = null,
        voiceLanguage: VoiceLanguage? = null,
        voiceSpeed: Double? = null,
        subtitlesEnabled: Boolean? = null,
        ambientMusic: AmbientMusic? = null
    ) {
        val project = activeProject.value ?: return
        val updates = buildMap<String, Any> {
            voiceTone?.let { put("voiceTone", it.name) }
            voiceLanguage?.let { put("voiceLanguage", it.code) }
            voiceSpeed?.let { put("voiceSpeed", it.coerceIn(0.5, 2.0)) }
            subtitlesEnabled?.let { put("subtitlesEnabled", it) }
            ambientMusic?.let { put("ambientMusic", it.name) }
        }
        if (updates.isEmpty()) return
        viewModelScope.launch {
            repository.updateProjectProperties(currentUserId, project.id, updates)
        }
    }

    fun generateStandalonePhoto() {
        val state = _controls.value
        val prompt = state.photoPromptText.trim()
        if (prompt.length < 3) {
            _controls.update { it.copy(errorMessage = "Describe the photo you want to generate.") }
            return
        }
        val profile = (userProfileState.value as? UiState.Success)?.data ?: return
        val cost = 3L
        if (profile.credits < cost) {
            _controls.update { it.copy(errorMessage = "Need 3 credits to generate an AI photo.") }
            return
        }

        viewModelScope.launch {
            _controls.update { it.copy(isGeneratingPhoto = true, errorMessage = null) }
            val photoDoc = FlowPhoto(
                userId = currentUserId,
                prompt = prompt,
                style = state.selectedStyle.name,
                aspectRatio = state.selectedAspectRatio.name,
                photoStatus = PhotoStatus.QUEUED.name
            )
            val createdId = repository.createPhoto(currentUserId, photoDoc).getOrNull()
            try {
                val (localPath, _) = aiService.generateVisualAndSave(
                    visualPrompt = prompt,
                    style = state.selectedStyle,
                    aspectRatio = state.selectedAspectRatio,
                    referenceBitmap = state.referenceBitmap
                )
                repository.updateCredits(currentUserId, (profile.credits - cost).coerceAtLeast(0L))
                if (createdId != null) {
                    repository.updatePhotoResult(currentUserId, createdId, localPath, PhotoStatus.READY)
                }
                _controls.update {
                    it.copy(
                        isGeneratingPhoto = false,
                        photoPromptText = "",
                        statusBanner = "Photo generated and saved to Photo Lab!"
                    )
                }
                logNotification(
                    title = "Success!",
                    message = "Your AI photo '${prompt.take(120)}' finished generating.",
                    status = NotificationStatus.SUCCESS
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (createdId != null) {
                    repository.updatePhotoResult(currentUserId, createdId, null, PhotoStatus.ERROR)
                }
                _controls.update {
                    it.copy(
                        isGeneratingPhoto = false,
                        errorMessage = e.localizedMessage ?: "Photo generation failed."
                    )
                }
                logNotification(
                    title = "Generation failed.",
                    message = "We were unable to generate your photo (${e.localizedMessage ?: "Please try again"}). You have not been charged.",
                    status = NotificationStatus.FAILED
                )
            }
        }
    }

    fun deletePhoto(photo: FlowPhoto) {
        viewModelScope.launch {
            repository.deletePhoto(currentUserId, photo.id)
        }
    }

    fun addPhotoAsNewScene(photo: FlowPhoto) {
        val project = activeProject.value
        val scenes = (activeScenesState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            if (project == null) {
                val newProj = FlowProject(
                    userId = currentUserId,
                    title = photo.prompt.take(40).ifBlank { "Photo Story" },
                    prompt = photo.prompt,
                    style = photo.style,
                    aspectRatio = photo.aspectRatio,
                    queueStatus = QueueStatus.READY.name
                )
                val scene = FlowScene(
                    userId = currentUserId,
                    orderIndex = 0L,
                    title = "Scene 1",
                    narration = photo.prompt,
                    visualPrompt = photo.prompt,
                    subtitleText = photo.prompt.take(120),
                    cameraMotion = CameraMotion.ZOOM_IN.name,
                    durationSec = 6L,
                    localImagePath = photo.localImagePath,
                    sceneStatus = SceneStatus.IMAGE_READY.name
                )
                val res = repository.createProjectWithScenes(currentUserId, newProj, listOf(scene))
                res.onSuccess { (projId, _) ->
                    _selectedProjectId.value = projId
                    _controls.update { it.copy(statusBanner = "Created new video flow from photo!") }
                }
            } else {
                val scene = FlowScene(
                    userId = currentUserId,
                    projectId = project.id,
                    orderIndex = scenes.size.toLong(),
                    title = "Scene ${scenes.size + 1}",
                    narration = photo.prompt,
                    visualPrompt = photo.prompt,
                    subtitleText = photo.prompt.take(120),
                    cameraMotion = CameraMotion.ZOOM_IN.name,
                    durationSec = 6L,
                    localImagePath = photo.localImagePath,
                    sceneStatus = SceneStatus.IMAGE_READY.name
                )
                repository.addSceneToProject(
                    userId = currentUserId,
                    projectId = project.id,
                    scene = scene,
                    newSceneCount = (scenes.size + 1).toLong(),
                    newTotalDuration = scenes.sumOf { it.durationSec } + 6L
                ).onSuccess {
                    _controls.update { it.copy(statusBanner = "Added photo as Scene ${scenes.size + 1}!") }
                }
            }
        }
    }

    fun speakScene(scene: FlowScene) {
        val project = activeProject.value
        val lang = project?.resolvedVoiceLanguage() ?: _controls.value.selectedVoiceLanguage
        val tone = project?.resolvedVoiceTone() ?: _controls.value.selectedVoiceTone
        val speed = (project?.voiceSpeed ?: 1.0).toFloat()

        if (speakingId.value == scene.id) {
            voiceoverEngine.stopSpeaking()
        } else {
            voiceoverEngine.speak(
                text = scene.narration,
                language = lang,
                tone = tone,
                speed = speed,
                itemId = scene.id
            )
        }
    }

    fun toggleStoryboardPlayback() {
        if (_controls.value.isPlayingPreview) {
            stopPreview()
            return
        }
        val project = activeProject.value ?: return
        val scenes = (activeScenesState.value as? UiState.Success)?.data.orEmpty()
        if (scenes.isEmpty()) return

        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            _controls.update { it.copy(isPlayingPreview = true, previewSceneIndex = 0) }
            voiceoverEngine.startAmbientPad(project.resolvedAmbientMusic(), this)
            try {
                for (idx in scenes.indices) {
                    val scene = scenes[idx]
                    _controls.update { it.copy(previewSceneIndex = idx) }
                    voiceoverEngine.speak(
                        text = scene.narration,
                        language = project.resolvedVoiceLanguage(),
                        tone = project.resolvedVoiceTone(),
                        speed = project.voiceSpeed.toFloat(),
                        itemId = scene.id
                    )
                    delay(scene.durationSec.coerceIn(3L, 20L) * 1000L)
                }
            } finally {
                voiceoverEngine.stopSpeaking()
                voiceoverEngine.stopAmbientPad()
                _controls.update { it.copy(isPlayingPreview = false, previewSceneIndex = 0) }
            }
        }
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        voiceoverEngine.stopSpeaking()
        voiceoverEngine.stopAmbientPad()
        _controls.update { it.copy(isPlayingPreview = false, previewSceneIndex = 0) }
    }

    fun exportProjectVideo() {
        val project = activeProject.value ?: return
        val scenes = (activeScenesState.value as? UiState.Success)?.data.orEmpty()
        val profile = (userProfileState.value as? UiState.Success)?.data
        if (scenes.isEmpty()) {
            _exportState.value = ExportUiState.Error("Generate at least one scene before exporting.")
            return
        }
        viewModelScope.launch {
            _exportState.value = ExportUiState.Exporting(0.05f)
            try {
                val res = VideoExporter.exportStoryboardMp4(
                    context = exportContext,
                    project = project,
                    scenes = scenes,
                    visibleWatermark = profile?.visibleWatermark ?: true,
                    onProgress = { progress ->
                        _exportState.value = ExportUiState.Exporting(progress)
                    }
                )
                repository.updateProjectQueueStatus(currentUserId, project.id, QueueStatus.EXPORTED)
                _exportState.value = ExportUiState.Success(res)
                logNotification(
                    title = "Success!",
                    message = "Your MP4 video '${project.title}' finished exporting. Tap to view.",
                    status = NotificationStatus.SUCCESS,
                    projectId = project.id
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MP4 export failed", e)
                _exportState.value = ExportUiState.Error(e.localizedMessage ?: "Video export failed.")
                logNotification(
                    title = "Generation failed.",
                    message = "Unable to export video '${project.title}': ${e.localizedMessage ?: "Export error"}",
                    status = NotificationStatus.FAILED,
                    projectId = project.id
                )
            }
        }
    }

    fun resetExportState() {
        _exportState.value = ExportUiState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        stopPreview()
    }

    companion object {
        fun provideFactory(
            appContext: Context,
            currentUserId: String,
            currentUserDisplayName: String,
            currentUserEmail: String = "",
            voiceoverEngine: VoiceoverEngine
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val databaseId = appContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                StudioViewModel(
                    repository = StudioRepository(db),
                    aiService = RachibAiService(appContext),
                    voiceoverEngine = voiceoverEngine,
                    exportContext = appContext,
                    currentUserId = currentUserId,
                    currentUserDisplayName = currentUserDisplayName,
                    userEmail = currentUserEmail
                )
            }
        }
    }
}
