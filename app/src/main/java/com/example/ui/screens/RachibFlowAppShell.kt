package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.FlowScene
import com.example.model.UserProfile
import com.example.ui.components.EditSceneDialog
import com.example.ui.components.PropertiesPanelContent
import com.example.ui.theme.FlowCyan
import com.example.ui.theme.FlowPillWhite
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceBright
import com.example.viewmodel.ExportUiState
import com.example.viewmodel.StudioViewModel
import com.example.viewmodel.UiState
import kotlinx.coroutines.launch

enum class AppRoute {
    HOME,
    EDITOR,
    PHOTO_LAB,
    NOTIFICATIONS,
    ACCOUNT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RachibFlowAppShell(
    viewModel: StudioViewModel,
    userProfile: UserProfile,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val controls by viewModel.controls.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val scenesState by viewModel.activeScenesState.collectAsStateWithLifecycle()
    val photosState by viewModel.photosState.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val speakingId by viewModel.speakingId.collectAsStateWithLifecycle()

    var currentRoute by remember { mutableStateOf(AppRoute.HOME) }
    var notificationsReturnRoute by remember { mutableStateOf(AppRoute.HOME) }
    var showInspectorSheet by remember { mutableStateOf(false) }
    var editingScene by remember { mutableStateOf<FlowScene?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        viewModel.attachReferencePhotoUri(uri)
    }

    LaunchedEffect(controls.statusBanner) {
        val msg = controls.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    if (currentRoute != AppRoute.HOME) {
        BackHandler {
            if (currentRoute == AppRoute.EDITOR) {
                viewModel.stopPreview()
            }
            currentRoute = if (currentRoute == AppRoute.NOTIFICATIONS) {
                notificationsReturnRoute
            } else {
                AppRoute.HOME
            }
        }
    }

    val shareExportedVideo: () -> Unit = {
        val success = exportState as? ExportUiState.Success
        if (success != null) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, success.result.shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Rachib Flow Video"))
        }
    }

    val hasNotifications = (notificationsState as? UiState.Success)?.data?.isNotEmpty() == true

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBackground)
    ) {
        val isWideLayout = maxWidth >= 760.dp

        Scaffold(
            containerColor = StudioBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (currentRoute == AppRoute.EDITOR || currentRoute == AppRoute.PHOTO_LAB) {
                    Surface(
                        color = StudioBackground,
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (currentRoute == AppRoute.EDITOR) viewModel.stopPreview()
                                            currentRoute = AppRoute.HOME
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("studio_back_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back to Home",
                                            tint = FlowPillWhite
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Column {
                                        Text(
                                            text = if (currentRoute == AppRoute.PHOTO_LAB) {
                                                "Photo Lab"
                                            } else {
                                                activeProject?.title?.ifBlank { "Flow Studio" } ?: "New Flow"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = FlowPillWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (controls.queueTasks.any { it.status == "Rendering" || it.status == "Generating" }) {
                                            Text(
                                                text = "Queue Active",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FlowCyan
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        color = StudioSurfaceBright,
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { currentRoute = AppRoute.ACCOUNT }
                                            .testTag("credits_chip")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = "Credits",
                                                tint = FlowPillWhite,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = "${userProfile.credits}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = FlowPillWhite,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    if (currentRoute == AppRoute.EDITOR && !isWideLayout) {
                                        IconButton(
                                            onClick = { showInspectorSheet = true },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("properties_panel_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Tune,
                                                contentDescription = "Open Studio Inspector",
                                                tint = FlowPillWhite
                                            )
                                        }
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(StudioOutlineSubtle)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentRoute) {
                    AppRoute.HOME -> {
                        HomeHubScreen(
                            userProfile = userProfile,
                            projectsState = projectsState,
                            hasNotifications = hasNotifications,
                            onOpenNotifications = {
                                notificationsReturnRoute = AppRoute.HOME
                                currentRoute = AppRoute.NOTIFICATIONS
                            },
                            onOpenAccount = { currentRoute = AppRoute.ACCOUNT },
                            onCreateVideoFlow = {
                                viewModel.startNewProject()
                                currentRoute = AppRoute.EDITOR
                            },
                            onOpenPhotoLab = { currentRoute = AppRoute.PHOTO_LAB },
                            onAnimatePhoto = {
                                viewModel.startNewProject()
                                currentRoute = AppRoute.EDITOR
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onOpenProject = { project ->
                                viewModel.selectProject(project.id)
                                currentRoute = AppRoute.EDITOR
                            },
                            onDeleteProject = viewModel::deleteProject
                        )
                    }
                    AppRoute.NOTIFICATIONS -> {
                        NotificationsScreen(
                            credits = userProfile.credits,
                            notificationsState = notificationsState,
                            onBack = { currentRoute = notificationsReturnRoute },
                            onOpenAccount = { currentRoute = AppRoute.ACCOUNT },
                            onOpenProject = { projectId ->
                                viewModel.selectProject(projectId)
                                currentRoute = AppRoute.EDITOR
                            }
                        )
                    }
                    AppRoute.ACCOUNT -> {
                        AccountScreen(
                            userProfile = userProfile,
                            userEmail = viewModel.userEmail,
                            onBack = { currentRoute = AppRoute.HOME },
                            onSeeActivity = {
                                notificationsReturnRoute = AppRoute.ACCOUNT
                                currentRoute = AppRoute.NOTIFICATIONS
                            },
                            onClaimCredits = viewModel::claimFreeStarterCredits,
                            onSelectDefaultLanguage = viewModel::updateVoiceLanguage,
                            onToggleAutoSubtitles = viewModel::toggleAutoSubtitles,
                            onToggleVisibleWatermark = viewModel::toggleVisibleWatermark,
                            onDeleteAllProjects = viewModel::deleteAllProjects,
                            onSignOut = onSignOut
                        )
                    }
                    AppRoute.EDITOR -> {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                FlowCanvasWorkspace(
                                    activeProject = activeProject,
                                    scenesState = scenesState,
                                    controls = controls,
                                    speakingId = speakingId,
                                    onPromptChange = viewModel::updatePrompt,
                                    onSelectStyle = viewModel::updateStyle,
                                    onSelectAspectRatio = viewModel::updateAspectRatio,
                                    onSelectVoiceTone = viewModel::updateVoiceTone,
                                    onSelectLanguage = viewModel::updateVoiceLanguage,
                                    onSelectSceneCount = viewModel::updateSceneCountTarget,
                                    onPickReferencePhoto = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onClearReferencePhoto = viewModel::clearReferencePhoto,
                                    onGenerateFlow = viewModel::generateStoryboardAndScenes,
                                    onDismissError = viewModel::clearErrorMessage,
                                    onTogglePlay = viewModel::toggleStoryboardPlayback,
                                    onOpenInspector = { showInspectorSheet = true },
                                    onSpeakScene = viewModel::speakScene,
                                    onEditScene = { editingScene = it },
                                    onRegenerateVisual = viewModel::regenerateSceneVisual,
                                    onDeleteScene = viewModel::deleteScene
                                )
                            }

                            if (isWideLayout) {
                                VerticalDivider(color = StudioOutlineSubtle)
                                PropertiesPanelContent(
                                    project = activeProject,
                                    queueTasks = controls.queueTasks,
                                    exportState = exportState,
                                    onUpdateTone = { viewModel.updateActiveProjectProperties(voiceTone = it) },
                                    onUpdateLanguage = { viewModel.updateActiveProjectProperties(voiceLanguage = it) },
                                    onUpdateSpeed = { viewModel.updateActiveProjectProperties(voiceSpeed = it) },
                                    onToggleSubtitles = { viewModel.updateActiveProjectProperties(subtitlesEnabled = it) },
                                    onUpdateMusic = { viewModel.updateActiveProjectProperties(ambientMusic = it) },
                                    onExportVideo = viewModel::exportProjectVideo,
                                    onShareExportedVideo = shareExportedVideo,
                                    modifier = Modifier
                                        .width(330.dp)
                                        .fillMaxHeight()
                                        .background(StudioSurface)
                                )
                            }
                        }
                    }
                    AppRoute.PHOTO_LAB -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            PhotoLabScreen(
                                controls = controls,
                                photosState = photosState,
                                onPromptChange = viewModel::updatePhotoPrompt,
                                onSelectStyle = viewModel::updateStyle,
                                onSelectAspectRatio = viewModel::updateAspectRatio,
                                onPickReferencePhoto = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onClearReferencePhoto = viewModel::clearReferencePhoto,
                                onGeneratePhoto = viewModel::generateStandalonePhoto,
                                onAddPhotoToVideoFlow = { photo ->
                                    viewModel.addPhotoAsNewScene(photo)
                                    currentRoute = AppRoute.EDITOR
                                },
                                onDeletePhoto = viewModel::deletePhoto,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showInspectorSheet && currentRoute == AppRoute.EDITOR) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showInspectorSheet = false },
                sheetState = sheetState,
                containerColor = StudioSurface
            ) {
                PropertiesPanelContent(
                    project = activeProject,
                    queueTasks = controls.queueTasks,
                    exportState = exportState,
                    onUpdateTone = { viewModel.updateActiveProjectProperties(voiceTone = it) },
                    onUpdateLanguage = { viewModel.updateActiveProjectProperties(voiceLanguage = it) },
                    onUpdateSpeed = { viewModel.updateActiveProjectProperties(voiceSpeed = it) },
                    onToggleSubtitles = { viewModel.updateActiveProjectProperties(subtitlesEnabled = it) },
                    onUpdateMusic = { viewModel.updateActiveProjectProperties(ambientMusic = it) },
                    onExportVideo = viewModel::exportProjectVideo,
                    onShareExportedVideo = shareExportedVideo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                )
            }
        }

        editingScene?.let { sceneToEdit ->
            EditSceneDialog(
                scene = sceneToEdit,
                onDismiss = { editingScene = null },
                onSave = { title, narration, visualPrompt, subtitle, motion, duration ->
                    viewModel.updateSceneDetails(
                        scene = sceneToEdit,
                        newTitle = title,
                        newNarration = narration,
                        newVisualPrompt = visualPrompt,
                        newSubtitle = subtitle,
                        newMotion = motion,
                        newDurationSec = duration
                    )
                    editingScene = null
                }
            )
        }
    }
}
