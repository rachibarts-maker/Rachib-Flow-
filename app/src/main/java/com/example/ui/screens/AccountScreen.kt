package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.UserProfile
import com.example.model.VoiceLanguage
import com.example.ui.theme.FlowPillBlack
import com.example.ui.theme.FlowPillWhite
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceBright

@Composable
fun AccountScreen(
    userProfile: UserProfile,
    userEmail: String,
    onBack: () -> Unit,
    onSeeActivity: () -> Unit,
    onClaimCredits: () -> Unit,
    onSelectDefaultLanguage: (VoiceLanguage) -> Unit,
    onToggleAutoSubtitles: (Boolean) -> Unit,
    onToggleVisibleWatermark: (Boolean) -> Unit,
    onDeleteAllProjects: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(onBack = onBack)

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    val currentLanguage = VoiceLanguage.fromCode(userProfile.preferredLanguage)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp)
        ) {
            // Top Bar matching Screenshot 3
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("account_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = FlowPillWhite
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Account",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = FlowPillWhite
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // User Identity Pill Card
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioOutlineSubtle, RoundedCornerShape(20.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(StudioSurfaceBright)
                                .border(1.dp, StudioOutline, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = userProfile.displayName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = FlowPillWhite,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userEmail.ifBlank { userProfile.displayName },
                                style = MaterialTheme.typography.bodyLarge,
                                color = FlowPillWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "18+ Verified Studio Creator",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                    }
                }

                // Credits Card matching Screenshot 3
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioOutlineSubtle, RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = Icons.Default.MovieCreation,
                                contentDescription = null,
                                tint = FlowPillWhite,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = "${userProfile.credits} Rachib Flow credits",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = FlowPillWhite
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Credits refresh daily",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = onSeeActivity,
                                shape = RoundedCornerShape(999.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, StudioOutline),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("account_see_activity_button")
                            ) {
                                Text(
                                    text = "See activity",
                                    color = FlowPillWhite,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Button(
                                onClick = onClaimCredits,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FlowPillWhite,
                                    contentColor = FlowPillBlack
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("account_claim_credits_button")
                            ) {
                                Text(
                                    text = "Claim +50",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Studio Preferences Card
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioOutlineSubtle, RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showLanguageDialog = true }
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                                .testTag("account_language_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Language,
                                contentDescription = null,
                                tint = InkSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Default voice language",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = FlowPillWhite
                                )
                                Text(
                                    text = currentLanguage.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Subtitles,
                                contentDescription = null,
                                tint = InkSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "Auto-subtitles",
                                style = MaterialTheme.typography.bodyLarge,
                                color = FlowPillWhite,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = userProfile.autoSubtitles,
                                onCheckedChange = onToggleAutoSubtitles,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = FlowPillBlack,
                                    checkedTrackColor = FlowPillWhite,
                                    uncheckedThumbColor = InkSecondary,
                                    uncheckedTrackColor = StudioSurfaceBright
                                ),
                                modifier = Modifier.testTag("account_subtitles_switch")
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CenterFocusWeak,
                                contentDescription = null,
                                tint = InkSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "Visible watermarking",
                                style = MaterialTheme.typography.bodyLarge,
                                color = FlowPillWhite,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = userProfile.visibleWatermark,
                                onCheckedChange = onToggleVisibleWatermark,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = FlowPillBlack,
                                    checkedTrackColor = FlowPillWhite,
                                    uncheckedThumbColor = InkSecondary,
                                    uncheckedTrackColor = StudioSurfaceBright
                                ),
                                modifier = Modifier.testTag("account_watermark_switch")
                            )
                        }
                    }
                }

                // Destructive Action Card matching Screenshot 3
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioOutlineSubtle, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { showDeleteConfirm = true }
                        .testTag("delete_all_projects_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = StudioError,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "Delete all projects",
                            style = MaterialTheme.typography.bodyLarge,
                            color = StudioError,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Bottom Outlined Sign Out Pill matching Screenshot 3
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(999.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("account_sign_out_button")
                ) {
                    Text(
                        text = "Sign out",
                        style = MaterialTheme.typography.bodyLarge,
                        color = FlowPillWhite,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = StudioSurface,
            title = { Text("Delete all projects?") },
            text = {
                Text(
                    "This permanently deletes all saved storyboards and scenes in your Rachib Flow cloud account.",
                    color = InkSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAllProjects()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioError,
                        contentColor = FlowPillWhite
                    )
                ) {
                    Text("Delete all")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = FlowPillWhite)
                }
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            containerColor = StudioSurface,
            title = { Text("Default voice language") },
            text = {
                Column {
                    VoiceLanguage.entries.forEach { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectDefaultLanguage(lang)
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = lang == currentLanguage,
                                onClick = {
                                    onSelectDefaultLanguage(lang)
                                    showLanguageDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(lang.label, color = FlowPillWhite)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text("Close", color = FlowPillWhite)
                }
            }
        )
    }
}
