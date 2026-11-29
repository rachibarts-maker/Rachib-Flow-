package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FlowAspectRatio
import com.example.model.FlowProject
import com.example.model.FlowScene
import com.example.model.VisualStyle
import com.example.model.VoiceLanguage
import com.example.model.VoiceTone
import com.example.ui.components.FlowPromptComposer
import com.example.ui.components.SceneTimelineCard
import com.example.ui.components.StoryboardPreviewPlayer
import com.example.ui.theme.FlowCyan
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioErrorContainer
import com.example.ui.theme.StudioOutline
import com.example.viewmodel.StudioUiControls
import com.example.viewmodel.UiState

@Composable
fun FlowCanvasWorkspace(
    activeProject: FlowProject?,
    scenesState: UiState<List<FlowScene>>,
    controls: StudioUiControls,
    speakingId: String?,
    onPromptChange: (String) -> Unit,
    onSelectStyle: (VisualStyle) -> Unit,
    onSelectAspectRatio: (FlowAspectRatio) -> Unit,
    onSelectVoiceTone: (VoiceTone) -> Unit,
    onSelectLanguage: (VoiceLanguage) -> Unit,
    onSelectSceneCount: (Int) -> Unit,
    onPickReferencePhoto: () -> Unit,
    onClearReferencePhoto: () -> Unit,
    onGenerateFlow: () -> Unit,
    onDismissError: () -> Unit,
    onTogglePlay: () -> Unit,
    onOpenInspector: () -> Unit,
    onSpeakScene: (FlowScene) -> Unit,
    onEditScene: (FlowScene) -> Unit,
    onRegenerateVisual: (FlowScene) -> Unit,
    onDeleteScene: (FlowScene) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                activeProject == null && controls.isCreatingStoryboard -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            CircularProgressIndicator(color = FlowCyan)
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Crafting Your Storyboard...",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = controls.creationStatusText
                                    ?: "Breaking your prompt into scenes, narration, and camera motion.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                activeProject == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_storyboard),
                                contentDescription = "Start your first Rachib Flow",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 230.dp, height = 168.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .border(1.dp, StudioOutline, RoundedCornerShape(22.dp))
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Create Your First Flow Story",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Write a prompt below. Rachib Flow breaks it into scenes, renders visuals in queue, adds voiceover, and exports a full MP4 video.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                scenesState is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FlowCyan)
                    }
                }
                scenesState is UiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(scenesState.message, color = MaterialTheme.colorScheme.error)
                    }
                }
                scenesState is UiState.Success -> {
                    val scenes = scenesState.data
                    val cumulativeStarts = remember(scenes) {
                        var acc = 0L
                        scenes.map { sc ->
                            val start = acc
                            acc += sc.durationSec
                            start
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "preview_player") {
                            StoryboardPreviewPlayer(
                                project = activeProject,
                                scenes = scenes,
                                isPlaying = controls.isPlayingPreview,
                                activeSceneIndex = controls.previewSceneIndex,
                                onTogglePlay = onTogglePlay,
                                onOpenInspector = onOpenInspector
                            )
                        }

                        itemsIndexed(scenes, key = { _, sc -> sc.id }) { idx, scene ->
                            SceneTimelineCard(
                                scene = scene,
                                index = idx,
                                startSecond = cumulativeStarts.getOrElse(idx) { 0L },
                                isSpeaking = speakingId == scene.id,
                                isActiveInPreview = controls.isPlayingPreview && controls.previewSceneIndex == idx,
                                onSpeakClick = { onSpeakScene(scene) },
                                onEditClick = { onEditScene(scene) },
                                onRegenerateVisual = { onRegenerateVisual(scene) },
                                onDeleteClick = { onDeleteScene(scene) }
                            )
                        }
                    }
                }
            }
        }

        if (!controls.errorMessage.isNullOrBlank()) {
            Surface(
                color = StudioErrorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioError.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = StudioError,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = controls.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (!controls.isCreatingStoryboard && controls.promptText.trim().length >= 4) {
                        TextButton(onClick = onGenerateFlow) {
                            Text("Retry", color = FlowCyan)
                        }
                    }
                    TextButton(onClick = onDismissError) {
                        Text("Close", color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }

        FlowPromptComposer(
            controls = controls,
            onPromptChange = onPromptChange,
            onSelectStyle = onSelectStyle,
            onSelectAspectRatio = onSelectAspectRatio,
            onSelectVoiceTone = onSelectVoiceTone,
            onSelectLanguage = onSelectLanguage,
            onSelectSceneCount = onSelectSceneCount,
            onPickReferencePhoto = onPickReferencePhoto,
            onClearReferencePhoto = onClearReferencePhoto,
            onGenerateFlow = onGenerateFlow
        )
    }
}
