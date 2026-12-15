package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.GlowMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.GenerationStatus
import com.example.ui.viewmodel.StudioViewModel

private val COLOR_GRADES = listOf("Purple Noir", "Cinematic Gold", "Neon Cyber", "High Contrast", "Natural")
private val SPEED_OPTIONS = listOf(0.75, 1.0, 1.25, 1.5, 2.0)
private val MUSIC_MOODS = listOf("Epic Ambient", "Phonk Pulse", "Lo-Fi Chill", "Bollywood Acoustic", "Cyber Synth")
private val RESOLUTIONS = listOf("720p", "1080p", "4K")
private val FPS_OPTIONS = listOf(24, 30, 60)
private val AUDIO_BITRATES = listOf(128, 192, 320)

@Composable
fun ProfessionalEditorScreen(
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    onGoToWorkflow: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val workflow by viewModel.workflow.collectAsStateWithLifecycle()
    val caps = viewModel.exportCapabilities
    val videoFile = workflow.outputVideoFile
    var newCaptionText by remember { mutableStateOf("") }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.importCustomFont(uri)
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        viewModel.importCustomAudio(uri)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column {
                        Text(
                            text = "Pro Timeline Editor",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                        Text(
                            text = workflow.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonViolet
                        )
                    }
                }

                OutlinedButton(
                    onClick = { viewModel.saveCurrentProjectToCloud() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("editor_save_cloud_button")
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Cloud Save")
                }
            }
        }

        // Video Preview Viewport
        item {
            val previewRatio = when (workflow.aspectRatio) {
                "16:9" -> 16f / 9f
                "1:1" -> 1f
                else -> 9f / 16f
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ObsidianElevated)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                if (videoFile != null && videoFile.exists()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (workflow.aspectRatio == "9:16") 0.62f else 1f)
                            .aspectRatio(previewRatio)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setVideoURI(Uri.fromFile(videoFile))
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = true
                                        start()
                                    }
                                }
                            },
                            update = { view ->
                                val targetUri = Uri.fromFile(videoFile)
                                if (view.tag != targetUri.toString()) {
                                    view.tag = targetUri.toString()
                                    view.setVideoURI(targetUri)
                                    view.start()
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = NeonViolet,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "No rendered MP4 loaded yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Configure your export settings below and tap Render MP4, or launch AI Video Workflow.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Button(
                            onClick = onGoToWorkflow,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                        ) {
                            Text("Open AI Video Workflow")
                        }
                    }
                }
            }
        }

        // Visual Multi-Track Timeline Strip
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianElevated)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Timeline Tracks", style = MaterialTheme.typography.titleMedium, color = Color.White)
                TimelineTrackRow(
                    label = "VIDEO",
                    accent = ElectricPurple,
                    detail = if (workflow.scenes.isNotEmpty()) {
                        workflow.scenes.filter { it.selected }.joinToString(" | ") { "${it.title} (${it.durationSeconds}s)" }
                    } else {
                        "${workflow.title} · ${workflow.aspectRatio} · ${workflow.resolution} ${workflow.fps}fps"
                    }
                )
                TimelineTrackRow(
                    label = "SUBS",
                    accent = CyberCyan,
                    detail = if (workflow.showSubtitles) {
                        "${workflow.captions.size} cue(s) · ${workflow.subtitleLanguage}" +
                            (workflow.importedFontName.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
                    } else "Subtitles Hidden"
                )
                TimelineTrackRow(
                    label = "AUDIO",
                    accent = GlowMagenta,
                    detail = workflow.importedAudioName.ifBlank {
                        "${workflow.voiceProfile} + ${workflow.musicMood} (${workflow.audioBitrateKbps}kbps)"
                    }
                )
                TimelineTrackRow(
                    label = "GRADE",
                    accent = EmeraldReady,
                    detail = "${workflow.colorGrade} · ${workflow.playbackSpeed}x"
                )
            }
        }

        // Pro Export Settings & Codec Capabilities
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ObsidianElevated)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.HighQuality, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Professional MP4 Export Settings", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }

                Text(
                    text = "Encoder: ${caps.encoderName} · Max ${caps.maxSupportedWidth}x${caps.maxSupportedHeight}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )

                Text("Resolution (Device Probed)", style = MaterialTheme.typography.labelLarge, color = NeonViolet)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RESOLUTIONS.forEach { res ->
                        val supported = res in caps.supportedResolutions
                        FilterChip(
                            selected = workflow.resolution == res,
                            enabled = supported,
                            onClick = { viewModel.updateWorkflowFields(resolution = res) },
                            label = {
                                Text(if (supported) res else "$res (Unsupported)")
                            },
                            modifier = Modifier.testTag("export_res_$res")
                        )
                    }
                }
                if ("4K" !in caps.supportedResolutions) {
                    Text(
                        text = "Note: 4K H.264 encoding is marked Unsupported by this device's MediaCodec hardware capabilities.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberNotice
                    )
                }

                Text("Frame Rate (FPS)", style = MaterialTheme.typography.labelLarge, color = NeonViolet)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FPS_OPTIONS.forEach { fps ->
                        val supported = fps in caps.supportedFps
                        FilterChip(
                            selected = workflow.fps == fps,
                            enabled = supported,
                            onClick = { viewModel.updateWorkflowFields(fps = fps) },
                            label = { Text(if (supported) "${fps}fps" else "${fps}fps (N/A)") },
                            modifier = Modifier.testTag("export_fps_$fps")
                        )
                    }
                }

                Text("Audio Quality", style = MaterialTheme.typography.labelLarge, color = NeonViolet)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AUDIO_BITRATES.forEach { kbps ->
                        FilterChip(
                            selected = workflow.audioBitrateKbps == kbps,
                            onClick = { viewModel.updateWorkflowFields(audioBitrateKbps = kbps) },
                            label = { Text("${kbps} kbps") },
                            modifier = Modifier.testTag("export_audio_$kbps")
                        )
                    }
                }

                // Import Custom Font & Audio Track
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { fontPicker.launch(arrayOf("font/*", "application/x-font-ttf", "application/octet-stream")) },
                        modifier = Modifier.weight(1f).testTag("import_font_button")
                    ) {
                        Icon(Icons.Rounded.FontDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(workflow.importedFontName.ifBlank { "Import Font" }, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { audioPicker.launch("audio/*") },
                        modifier = Modifier.weight(1f).testTag("import_audio_button")
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(workflow.importedAudioName.ifBlank { "Import Audio" }, maxLines = 1)
                    }
                }
            }
        }

        // Subtitle & Caption Editor
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ObsidianElevated)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Subtitles & Captions (${workflow.captions.size})", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Switch(
                        checked = workflow.showSubtitles,
                        onCheckedChange = { viewModel.updateWorkflowFields(showSubtitles = it) }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Hindi", "English", "Hinglish").forEach { lang ->
                        FilterChip(
                            selected = workflow.subtitleLanguage == lang,
                            onClick = { viewModel.updateWorkflowFields(subtitleLanguage = lang, showSubtitles = true) },
                            label = { Text(lang) }
                        )
                    }
                }

                if (workflow.captions.isNotEmpty()) {
                    workflow.captions.take(12).forEach { seg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ObsidianCard)
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${seg.startMs / 1000f}s - ${seg.endMs / 1000f}s · ${seg.originalText.take(40)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberCyan
                                )
                                OutlinedTextField(
                                    value = seg.translatedText,
                                    onValueChange = { viewModel.updateCaptionText(seg.id, it) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            IconButton(onClick = { viewModel.deleteCaption(seg.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete cue", tint = TextSecondary)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newCaptionText,
                        onValueChange = { newCaptionText = it },
                        placeholder = { Text("Add manual subtitle cue...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            viewModel.addManualCaption(newCaptionText)
                            newCaptionText = ""
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ElectricPurple)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add caption cue", tint = Color.White)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.speakDubbedCaptions() },
                        enabled = workflow.captions.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Speak Dub")
                    }
                    OutlinedButton(
                        onClick = { viewModel.shareSrtSubtitles(context) },
                        enabled = workflow.captions.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Export .SRT")
                    }
                }
            }
        }

        // Visual Grading, Speed, Music & Re-Render
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ObsidianElevated)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = workflow.title,
                    onValueChange = { viewModel.updateWorkflowFields(title = it) },
                    label = { Text("Export Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricPurple,
                        unfocusedBorderColor = ObsidianBorder
                    )
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = NeonViolet, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Color Grading", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    COLOR_GRADES.forEach { grade ->
                        FilterChip(
                            selected = workflow.colorGrade == grade,
                            onClick = { viewModel.updateWorkflowFields(colorGrade = grade) },
                            label = { Text(grade) }
                        )
                    }
                }

                Text("Playback Speed", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SPEED_OPTIONS.forEach { spd ->
                        FilterChip(
                            selected = workflow.playbackSpeed == spd,
                            onClick = { viewModel.updateWorkflowFields(playbackSpeed = spd) },
                            label = { Text("${spd}x") }
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = GlowMagenta, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Music Mood", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MUSIC_MOODS.forEach { mood ->
                        FilterChip(
                            selected = workflow.musicMood == mood,
                            onClick = { viewModel.updateWorkflowFields(musicMood = mood) },
                            label = { Text(mood) }
                        )
                    }
                }

                Button(
                    onClick = {
                        viewModel.updateWorkflowFields(useExternalProvider = false)
                        viewModel.startVideoGeneration(onReadyForEditor = {})
                    },
                    enabled = workflow.generationStatus !is GenerationStatus.Working,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("editor_rerender_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Render ${workflow.resolution} ${workflow.fps}fps MP4")
                }

                if (workflow.generationStatus is GenerationStatus.Working) {
                    val working = workflow.generationStatus as GenerationStatus.Working
                    LinearProgressIndicator(
                        progress = { working.progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = ElectricPurple
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${working.progress}% · ${working.stage}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { viewModel.cancelVideoExport() },
                            modifier = Modifier.testTag("cancel_export_button")
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        // Save & Export Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { viewModel.exportCurrentVideoToGallery(context) },
                    enabled = videoFile != null && videoFile.exists(),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("editor_export_gallery_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady, contentColor = ObsidianBlack)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save MP4")
                }

                OutlinedButton(
                    onClick = { viewModel.shareCurrentVideo(context) },
                    enabled = videoFile != null && videoFile.exists(),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("editor_share_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun TimelineTrackRow(
    label: String,
    accent: Color,
    detail: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianCard)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = accent.copy(alpha = 0.25f),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 1
        )
    }
}
