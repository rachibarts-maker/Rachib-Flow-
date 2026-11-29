package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CameraMotion
import com.example.model.FlowAspectRatio
import com.example.model.FlowProject
import com.example.model.FlowScene
import com.example.model.SceneStatus
import com.example.model.VisualStyle
import com.example.model.VoiceLanguage
import com.example.model.VoiceTone
import com.example.ui.theme.FlowCyan
import com.example.ui.theme.FlowPillBlack
import com.example.ui.theme.FlowPillWhite
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.viewmodel.StudioUiControls
import java.io.File

@Composable
fun StoryboardPreviewPlayer(
    project: FlowProject,
    scenes: List<FlowScene>,
    isPlaying: Boolean,
    activeSceneIndex: Int,
    onTogglePlay: () -> Unit,
    onOpenInspector: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeScene = scenes.getOrNull(activeSceneIndex.coerceIn(0, (scenes.size - 1).coerceAtLeast(0)))
    val aspect = project.resolvedAspectRatio()
    val ratioFloat = when (aspect) {
        FlowAspectRatio.RATIO_16_9 -> 16f / 9f
        FlowAspectRatio.RATIO_9_16 -> 0.85f
        FlowAspectRatio.RATIO_1_1 -> 1.15f
    }

    var motionTarget by remember(safeScene?.id, isPlaying) { mutableFloatStateOf(0f) }
    LaunchedEffect(safeScene?.id, isPlaying) {
        motionTarget = if (isPlaying) 1f else 0f
    }
    val animProgress by animateFloatAsState(
        targetValue = motionTarget,
        animationSpec = tween(
            durationMillis = ((safeScene?.durationSec ?: 5L) * 1000L).toInt(),
            easing = LinearEasing
        ),
        label = "ken_burns_progress"
    )

    val scale = when (safeScene?.resolvedMotion()) {
        CameraMotion.ZOOM_IN -> 1.0f + 0.12f * animProgress
        CameraMotion.ZOOM_OUT -> 1.12f - 0.12f * animProgress
        CameraMotion.PAN_LEFT, CameraMotion.PAN_RIGHT -> 1.08f
        else -> 1.0f
    }
    val transX = when (safeScene?.resolvedMotion()) {
        CameraMotion.PAN_LEFT -> -24f * animProgress
        CameraMotion.PAN_RIGHT -> 24f * animProgress
        else -> 0f
    }

    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, StudioOutline, RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${scenes.size} scenes • ${project.totalDurationSec}s • ${project.resolvedStyle().label} • ${aspect.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onOpenInspector,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("open_inspector_button")
                ) {
                    Text("Export", style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratioFloat)
                    .clip(RoundedCornerShape(16.dp))
                    .background(StudioBackground),
                contentAlignment = Alignment.Center
            ) {
                val imageFile = safeScene?.localImagePath?.let { File(it) }?.takeIf { it.exists() }
                if (imageFile != null) {
                    AsyncImage(
                        model = imageFile,
                        contentDescription = safeScene.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = transX
                            }
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero),
                        contentDescription = "Storyboard scene placeholder",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (safeScene?.resolvedStatus() == SceneStatus.GENERATING_IMAGE) {
                        CircularProgressIndicator(color = FlowCyan)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.22f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.72f)
                                )
                            )
                        )
                )

                // Top Scene Badge
                if (safeScene != null) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.62f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "SCENE ${activeSceneIndex + 1}/${scenes.size} • ${safeScene.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = FlowCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Live Subtitle Overlay
                if (project.subtitlesEnabled && safeScene != null && safeScene.subtitleText.isNotBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = safeScene.subtitleText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onTogglePlay,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPlaying) StudioAmber else FlowPillWhite,
                        contentColor = FlowPillBlack
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("play_storyboard_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Stop playback" else "Play story",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isPlaying) "Stop Preview" else "Play Full Flow",
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "${project.resolvedVoiceTone().label} • ${project.resolvedVoiceLanguage().label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SceneTimelineCard(
    scene: FlowScene,
    index: Int,
    startSecond: Long,
    isSpeaking: Boolean,
    isActiveInPreview: Boolean,
    onSpeakClick: () -> Unit,
    onEditClick: () -> Unit,
    onRegenerateVisual: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val endSecond = startSecond + scene.durationSec
    val borderColor = if (isActiveInPreview) FlowCyan else StudioOutline

    Surface(
        color = StudioSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(if (isActiveInPreview) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        color = FlowCyan.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "00:%02d – 00:%02d".format(startSecond, endSecond),
                            style = MaterialTheme.typography.labelSmall,
                            color = FlowCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Scene ${index + 1}: ${scene.title}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val status = scene.resolvedStatus()
                Surface(
                    color = when (status) {
                        SceneStatus.IMAGE_READY -> StudioSuccess.copy(alpha = 0.15f)
                        SceneStatus.ERROR -> MaterialTheme.colorScheme.errorContainer
                        else -> StudioAmber.copy(alpha = 0.15f)
                    },
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (status) {
                            SceneStatus.IMAGE_READY -> StudioSuccess
                            SceneStatus.ERROR -> MaterialTheme.colorScheme.error
                            else -> StudioAmber
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Visual Thumbnail Block
                Box(
                    modifier = Modifier
                        .size(width = 122.dp, height = 88.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioBackground)
                        .border(1.dp, StudioOutline, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val file = scene.localImagePath?.let { File(it) }?.takeIf { it.exists() }
                    if (file != null) {
                        AsyncImage(
                            model = file,
                            contentDescription = scene.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (scene.resolvedStatus() == SceneStatus.GENERATING_IMAGE) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = FlowCyan
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Rendering", style = MaterialTheme.typography.labelSmall, color = FlowCyan)
                        }
                    } else {
                        Text(
                            text = "No Visual",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Voiceover & Motion Block
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = scene.narration,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Motion: ${scene.resolvedMotion().label} • ${scene.durationSec}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        onClick = onSpeakClick,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("speak_scene_${index}")
                    ) {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Default.Pause else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Play voiceover",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isSpeaking) "Stop" else "Voice", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onRegenerateVisual,
                        enabled = scene.resolvedStatus() != SceneStatus.GENERATING_IMAGE,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("regen_scene_${index}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Regenerate visual",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("3 cr", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Row {
                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("edit_scene_${index}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit scene",
                            tint = FlowCyan
                        )
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_scene_${index}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete scene",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowPromptComposer(
    controls: StudioUiControls,
    onPromptChange: (String) -> Unit,
    onSelectStyle: (VisualStyle) -> Unit,
    onSelectAspectRatio: (FlowAspectRatio) -> Unit,
    onSelectVoiceTone: (VoiceTone) -> Unit,
    onSelectLanguage: (VoiceLanguage) -> Unit,
    onSelectSceneCount: (Int) -> Unit,
    onPickReferencePhoto: () -> Unit,
    onClearReferencePhoto: () -> Unit,
    onGenerateFlow: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, StudioOutline, RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (controls.referenceBitmap != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        bitmap = controls.referenceBitmap.asImageBitmap(),
                        contentDescription = "Reference image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Reference photo attached",
                        style = MaterialTheme.typography.bodySmall,
                        color = FlowCyan,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClearReferencePhoto) {
                        Icon(Icons.Default.Close, contentDescription = "Remove reference photo")
                    }
                }
            }

            OutlinedTextField(
                value = controls.promptText,
                onValueChange = onPromptChange,
                placeholder = {
                    Text("Describe your story or video idea (e.g., A rainy cyberpunk night in Dhaka with street food lights)...")
                },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FlowCyan,
                    unfocusedBorderColor = StudioOutline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prompt_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Style & Aspect Ratio row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VisualStyle.entries.forEach { style ->
                    FilterChip(
                        selected = controls.selectedStyle == style,
                        onClick = { onSelectStyle(style) },
                        label = { Text(style.label, style = MaterialTheme.typography.bodySmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FlowCyan.copy(alpha = 0.20f),
                            selectedLabelColor = FlowCyan
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowAspectRatio.entries.forEach { ratio ->
                    FilterChip(
                        selected = controls.selectedAspectRatio == ratio,
                        onClick = { onSelectAspectRatio(ratio) },
                        label = { Text(ratio.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioAmber.copy(alpha = 0.22f),
                            selectedLabelColor = StudioAmber
                        )
                    )
                }
                VoiceTone.entries.forEach { tone ->
                    FilterChip(
                        selected = controls.selectedVoiceTone == tone,
                        onClick = { onSelectVoiceTone(tone) },
                        label = { Text(tone.label, style = MaterialTheme.typography.bodySmall) }
                    )
                }
                VoiceLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = controls.selectedVoiceLanguage == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang.label, style = MaterialTheme.typography.bodySmall) }
                    )
                }
                listOf(3, 4, 5, 6).forEach { count ->
                    FilterChip(
                        selected = controls.sceneCountTarget == count,
                        onClick = { onSelectSceneCount(count) },
                        label = { Text("$count Scenes", style = MaterialTheme.typography.bodySmall) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onPickReferencePhoto,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("attach_reference_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = "Attach reference image",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ref")
                }

                Button(
                    onClick = onGenerateFlow,
                    enabled = !controls.isCreatingStoryboard,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FlowPillWhite,
                        contentColor = FlowPillBlack
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("generate_flow_button")
                ) {
                    if (controls.isCreatingStoryboard) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = FlowPillBlack
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scripting...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Create Flow", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditSceneDialog(
    scene: FlowScene,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        narration: String,
        visualPrompt: String,
        subtitle: String,
        motion: CameraMotion,
        durationSec: Long
    ) -> Unit
) {
    var title by remember(scene.id) { mutableStateOf(scene.title) }
    var narration by remember(scene.id) { mutableStateOf(scene.narration) }
    var visualPrompt by remember(scene.id) { mutableStateOf(scene.visualPrompt) }
    var subtitle by remember(scene.id) { mutableStateOf(scene.subtitleText) }
    var motion by remember(scene.id) { mutableStateOf(scene.resolvedMotion()) }
    var duration by remember(scene.id) { mutableStateOf(scene.durationSec) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Scene") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Scene Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = narration,
                    onValueChange = { narration = it },
                    label = { Text("Voiceover Narration") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subtitle,
                    onValueChange = { subtitle = it },
                    label = { Text("Subtitle Text") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = visualPrompt,
                    onValueChange = { visualPrompt = it },
                    label = { Text("Visual Generation Prompt") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Camera Motion", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CameraMotion.entries.forEach { m ->
                        FilterChip(
                            selected = motion == m,
                            onClick = { motion = m },
                            label = { Text(m.label, style = MaterialTheme.typography.bodySmall) }
                        )
                    }
                }
                Text("Duration (seconds)", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(4L, 6L, 8L, 10L, 12L).forEach { sec ->
                        FilterChip(
                            selected = duration == sec,
                            onClick = { duration = sec },
                            label = { Text("${sec}s") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, narration, visualPrompt, subtitle, motion, duration) },
                modifier = Modifier.testTag("save_scene_edit_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
