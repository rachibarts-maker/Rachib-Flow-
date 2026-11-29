package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.media.VideoExporter
import com.example.model.FlowAspectRatio
import com.example.model.FlowPhoto
import com.example.model.PhotoStatus
import com.example.model.VisualStyle
import com.example.ui.theme.FlowCyan
import com.example.ui.theme.FlowPillBlack
import com.example.ui.theme.FlowPillWhite
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.viewmodel.StudioUiControls
import com.example.viewmodel.UiState
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PhotoLabScreen(
    controls: StudioUiControls,
    photosState: UiState<List<FlowPhoto>>,
    onPromptChange: (String) -> Unit,
    onSelectStyle: (VisualStyle) -> Unit,
    onSelectAspectRatio: (FlowAspectRatio) -> Unit,
    onPickReferencePhoto: () -> Unit,
    onClearReferencePhoto: () -> Unit,
    onGeneratePhoto: () -> Unit,
    onAddPhotoToVideoFlow: (FlowPhoto) -> Unit,
    onDeletePhoto: (FlowPhoto) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inspectingPhoto by remember { mutableStateOf<FlowPhoto?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!controls.errorMessage.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = controls.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Text-to-Photo Composer
        Surface(
            color = StudioSurface,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, StudioOutline, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Text-to-Photo Studio",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))

                if (controls.referenceBitmap != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Image(
                            bitmap = controls.referenceBitmap.asImageBitmap(),
                            contentDescription = "Reference photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Style/Subject reference attached",
                            style = MaterialTheme.typography.bodySmall,
                            color = FlowCyan,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearReferencePhoto) {
                            Icon(Icons.Default.Close, contentDescription = "Remove reference")
                        }
                    }
                }

                OutlinedTextField(
                    value = controls.photoPromptText,
                    onValueChange = onPromptChange,
                    placeholder = { Text("Describe a high-res photo or scene frame (3 credits)...") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photo_prompt_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VisualStyle.entries.forEach { style ->
                        FilterChip(
                            selected = controls.selectedStyle == style,
                            onClick = { onSelectStyle(style) },
                            label = { Text(style.label, style = MaterialTheme.typography.bodySmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FlowCyan.copy(alpha = 0.2f),
                                selectedLabelColor = FlowCyan
                            )
                        )
                    }
                    FlowAspectRatio.entries.forEach { ratio ->
                        FilterChip(
                            selected = controls.selectedAspectRatio == ratio,
                            onClick = { onSelectAspectRatio(ratio) },
                            label = { Text(ratio.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioAmber.copy(alpha = 0.2f),
                                selectedLabelColor = StudioAmber
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onPickReferencePhoto,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ref")
                    }

                    Button(
                        onClick = onGeneratePhoto,
                        enabled = !controls.isGeneratingPhoto,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FlowPillWhite,
                            contentColor = FlowPillBlack
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("generate_photo_button")
                    ) {
                        if (controls.isGeneratingPhoto) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = FlowPillBlack
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generating...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generate Photo (3 cr)", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Photo Gallery
        when (photosState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FlowCyan)
                }
            }
            is UiState.Error -> {
                Text(
                    text = photosState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            is UiState.Success -> {
                val photos = photosState.data
                if (photos.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_storyboard),
                                contentDescription = "No generated photos yet",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 210.dp, height = 150.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Your AI Photo Lab is ready",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Generate photos and drop any of them into a Rachib Flow video scene.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 156.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(photos, key = { it.id }) { photo ->
                            Surface(
                                color = StudioSurfaceElevated,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, StudioOutline, RoundedCornerShape(16.dp))
                                    .clickable { inspectingPhoto = photo }
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .background(StudioBackground),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val file = photo.localImagePath?.let { File(it) }?.takeIf { it.exists() }
                                        if (file != null) {
                                            AsyncImage(
                                                model = file,
                                                contentDescription = photo.prompt,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else if (photo.resolvedStatus() == PhotoStatus.QUEUED) {
                                            CircularProgressIndicator(color = FlowCyan, modifier = Modifier.size(26.dp))
                                        } else {
                                            Text("No image", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = photo.prompt,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "${photo.resolvedStyle().label} • ${photo.resolvedAspectRatio().label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FlowCyan
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectingPhoto?.let { photo ->
        AlertDialog(
            onDismissRequest = { inspectingPhoto = null },
            title = { Text("Photo Actions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val file = photo.localImagePath?.let { File(it) }?.takeIf { it.exists() }
                    if (file != null) {
                        AsyncImage(
                            model = file,
                            contentDescription = photo.prompt,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    Text(photo.prompt, style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = {
                            onAddPhotoToVideoFlow(photo)
                            inspectingPhoto = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Use as Video Scene")
                    }
                    if (file != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val (_, saved) = VideoExporter.savePhotoToGalleryAndGetShareUri(
                                            context,
                                            file.absolutePath
                                        )
                                        onShowMessage(
                                            if (saved) "Saved to Pictures/RachibFlow!" else "Image ready"
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save")
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val (shareUri, _) = VideoExporter.savePhotoToGalleryAndGetShareUri(
                                            context,
                                            file.absolutePath
                                        )
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/jpeg"
                                            putExtra(Intent.EXTRA_STREAM, shareUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Share AI Photo"))
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingPhoto = null }) {
                    Text("Close")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onDeletePhoto(photo)
                        inspectingPhoto = null
                    }
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}
