package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.SfxPreset
import com.example.media.VoiceEffectPreset
import com.example.model.StudioTool
import com.example.ui.components.CapabilityPillBadge
import com.example.ui.components.ExternalApiNoticeCard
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
import com.example.ui.viewmodel.CloudUiState
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun AdvancedToolStudioScreen(
    tool: StudioTool,
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    onOpenWorkflow: () -> Unit,
    onOpenEditor: () -> Unit
) {
    BackHandler { onBack() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column {
                        Text(tool.title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Text(tool.subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
                CapabilityPillBadge(badge = tool.badge)
            }
        }

        when (tool) {
            StudioTool.AI_THUMBNAIL_GENERATOR,
            StudioTool.AI_BACKGROUND_REMOVAL,
            StudioTool.AI_OBJECT_REMOVAL,
            StudioTool.AI_UPSCALING -> {
                item {
                    GeminiImageStudioSection(
                        tool = tool,
                        viewModel = viewModel,
                        onOpenWorkflow = onOpenWorkflow
                    )
                }
            }

            StudioTool.LONG_VIDEO_TO_SHORTS -> {
                item {
                    LongToShortsSection(
                        viewModel = viewModel,
                        onOpenEditor = onOpenEditor
                    )
                }
            }

            StudioTool.VOICE_CHANGER -> {
                item { VoiceChangerSection(viewModel = viewModel) }
            }

            StudioTool.AUTO_BEAT_SYNC -> {
                item { AutoBeatSyncSection(viewModel = viewModel) }
            }

            StudioTool.AI_MUSIC_SFX -> {
                item { MusicAndSfxSection(viewModel = viewModel) }
            }

            StudioTool.TALKING_AVATAR,
            StudioTool.AI_FACE_ANIMATION -> {
                item {
                    AvatarAndFaceSection(
                        tool = tool,
                        viewModel = viewModel,
                        onOpenEditor = onOpenEditor
                    )
                }
            }

            StudioTool.AI_MOTION_EFFECTS -> {
                item {
                    MotionEffectsSection(
                        viewModel = viewModel,
                        onOpenEditor = onOpenEditor
                    )
                }
            }

            StudioTool.AI_SCRIPT_WRITER -> {
                item {
                    ScriptWriterSection(
                        viewModel = viewModel,
                        onOpenWorkflow = onOpenWorkflow
                    )
                }
            }

            StudioTool.VIDEO_TRANSLATE_DUB -> {
                item {
                    ChineseTranslateDubSection(
                        viewModel = viewModel,
                        onOpenEditor = onOpenEditor
                    )
                }
            }

            StudioTool.CLOUD_PROJECT_BACKUP -> {
                item {
                    CloudBackupSection(
                        viewModel = viewModel,
                        onOpenWorkflow = onOpenWorkflow,
                        onOpenEditor = onOpenEditor
                    )
                }
            }

            else -> {
                item {
                    Button(
                        onClick = onOpenWorkflow,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                    ) {
                        Text("Launch in AI Video Workflow")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun GeminiImageStudioSection(
    tool: StudioTool,
    viewModel: StudioViewModel,
    onOpenWorkflow: () -> Unit
) {
    val state by viewModel.imageTool.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        viewModel.setImageToolInput(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (tool == StudioTool.AI_UPSCALING) {
            ExternalApiNoticeCard(
                title = "4K Temporal Video Upscaling",
                isConfigured = viewModel.isExternalVideoApiConfigured,
                endpointHost = viewModel.externalVideoHost,
                unconfiguredNote = "Photo 2K enhancement runs now with Gemini Nano Banana 2.1. Temporal 4K video super-resolution requires an external GPU video API."
            )
        }
        if (tool == StudioTool.AI_OBJECT_REMOVAL) {
            ExternalApiNoticeCard(
                title = "Video Frame Object Tracking",
                isConfigured = viewModel.isExternalVideoApiConfigured,
                endpointHost = viewModel.externalVideoHost,
                unconfiguredNote = "Photo object removal runs now via Gemini Image Editing. Frame-by-frame video inpainting requires an external video API."
            )
        }

        OutlinedButton(
            onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                if (tool == StudioTool.AI_THUMBNAIL_GENERATOR) "Optional Reference Photo"
                else "Pick Photo from Device"
            )
        }

        state.inputBitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Selected photo",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop
            )
        }

        if (tool == StudioTool.AI_THUMBNAIL_GENERATOR || tool == StudioTool.AI_OBJECT_REMOVAL) {
            OutlinedTextField(
                value = state.prompt,
                onValueChange = { viewModel.updateImageToolPrompt(it) },
                label = {
                    Text(
                        if (tool == StudioTool.AI_THUMBNAIL_GENERATOR) "Thumbnail Title & Scene Prompt"
                        else "Describe object to remove"
                    )
                },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricPurple,
                    unfocusedBorderColor = ObsidianBorder
                )
            )
        }

        if (tool == StudioTool.AI_THUMBNAIL_GENERATOR) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("16:9", "9:16", "1:1").forEach { ratio ->
                    FilterChip(
                        selected = state.aspectRatio == ratio,
                        onClick = { viewModel.updateImageToolAspect(ratio) },
                        label = { Text(ratio) }
                    )
                }
            }
        }

        Button(
            onClick = { viewModel.runGeminiImageTool(tool) },
            enabled = !state.isProcessing,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("run_image_tool_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
        ) {
            if (state.isProcessing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Processing with Gemini Nano Banana 2.1 (30-60s)...")
            } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Run ${tool.title}")
            }
        }

        state.errorMessage?.let { err ->
            Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        state.outputBitmap?.let { outBmp ->
            Text("Result", style = MaterialTheme.typography.titleMedium, color = EmeraldReady)
            Image(
                bitmap = outBmp.asImageBitmap(),
                contentDescription = "Generated Result",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, EmeraldReady.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Fit
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { viewModel.saveImageToolResultToGallery() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady, contentColor = ObsidianBlack)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save PNG")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.sendImageOutputToVideoWorkflow()
                        onOpenWorkflow()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Use in Video")
                }
            }
        }

        state.savedMessage?.let { msg ->
            Text(msg, color = EmeraldReady, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun LongToShortsSection(
    viewModel: StudioViewModel,
    onOpenEditor: () -> Unit
) {
    val state by viewModel.longToShorts.collectAsStateWithLifecycle()
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        viewModel.setLongVideoSource(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = {
                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
        ) {
            Icon(Icons.Rounded.VideoLibrary, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Pick Long Video from Device")
        }

        if (state.previewFrames.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(state.previewFrames) { frame ->
                    Image(
                        bitmap = frame.asImageBitmap(),
                        contentDescription = "Video frame",
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }

        if (state.totalDurationMs > 0L) {
            val totalSec = (state.totalDurationMs / 1000f).coerceAtLeast(1f)
            val startSec = state.startMs / 1000f
            val endSec = (state.endMs / 1000f).coerceAtMost(totalSec)

            Text(
                text = "Selected Clip: ${startSec.toInt()}s to ${endSec.toInt()}s (of ${totalSec.toInt()}s)",
                style = MaterialTheme.typography.titleMedium,
                color = CyberCyan
            )

            RangeSlider(
                value = startSec..endSec,
                onValueChange = { range ->
                    viewModel.updateTrimRange(
                        (range.start * 1000L).toLong(),
                        (range.endInclusive * 1000L).toLong().coerceAtLeast((range.start * 1000L).toLong() + 1000L)
                    )
                },
                valueRange = 0f..totalSec
            )

            Button(
                onClick = { viewModel.trimShortClip(onOpenEditor) },
                enabled = !state.isTrimming,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady, contentColor = ObsidianBlack)
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (state.isTrimming) "Trimming (${state.progress}%)..." else "Cut Short Clip & Open Editor")
            }

            if (state.isTrimming) {
                LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth())
            }
        }

        state.errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun VoiceChangerSection(viewModel: StudioViewModel) {
    val context = LocalContext.current
    val state by viewModel.audioStudio.collectAsStateWithLifecycle()
    val isRecording by viewModel.audioEngine.isRecording.collectAsStateWithLifecycle()

    val micPerm = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startVoiceChangerRecording()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = {
                if (isRecording) {
                    viewModel.stopVoiceChangerRecording()
                } else {
                    val ok = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (ok) viewModel.startVoiceChangerRecording()
                    else micPerm.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isRecording) GlowMagenta else ElectricPurple
            )
        ) {
            Icon(if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (isRecording) "Stop Recording" else "Record Voice (Mic PCM)")
        }

        Text("Voice DSP Preset", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VoiceEffectPreset.entries.forEach { preset ->
                FilterChip(
                    selected = state.selectedVoiceEffect == preset,
                    onClick = { viewModel.selectVoiceEffect(preset) },
                    label = { Text(preset.label) }
                )
            }
        }
        Text(
            text = state.selectedVoiceEffect.description,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { viewModel.playProcessedVoice() },
                enabled = state.processedSamples != null,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady, contentColor = ObsidianBlack)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Play FX")
            }
            OutlinedButton(
                onClick = { viewModel.exportProcessedVoiceWav(context) },
                enabled = state.processedSamples != null,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export WAV")
            }
        }

        state.statusMessage?.let { Text(it, color = CyberCyan, style = MaterialTheme.typography.labelLarge) }
        state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun AutoBeatSyncSection(viewModel: StudioViewModel) {
    val state by viewModel.audioStudio.collectAsStateWithLifecycle()
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) viewModel.analyzeBeats(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { audioPicker.launch("audio/*") },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pick Audio")
            }
            OutlinedButton(
                onClick = { viewModel.analyzeBeats(null) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Analyze Pulse")
            }
        }

        if (state.isProcessing) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
        }

        state.beatResult?.let { res ->
            Text(
                text = "${res.sourceLabel} · ${res.estimatedBpm} BPM",
                style = MaterialTheme.typography.titleMedium,
                color = CyberCyan
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianBlack)
                    .padding(8.dp)
            ) {
                val bins = res.energyBins.ifEmpty { listOf(0.2f) }
                val barW = size.width / bins.size.toFloat()
                bins.forEachIndexed { idx, v ->
                    val h = (size.height * v).coerceAtLeast(6f)
                    drawRect(
                        color = if (v > 0.65f) GlowMagenta else ElectricPurple,
                        topLeft = Offset(idx * barW + 1f, size.height - h),
                        size = Size((barW - 2f).coerceAtLeast(2f), h)
                    )
                }
            }
            Text(
                text = "Beat Cut Timestamps: ${res.beatTimesSec.joinToString(", ") { String.format(java.util.Locale.US, "%.2fs", it) }}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun MusicAndSfxSection(viewModel: StudioViewModel) {
    val state by viewModel.audioStudio.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ExternalApiNoticeCard(
            title = "AI Song & Vocals Generator",
            isConfigured = false,
            endpointHost = "Unconfigured",
            unconfiguredNote = "Full neural AI music track synthesis requires an external audio API (e.g., ElevenLabs / Suno / Beatoven). Below you can synthesize real studio SFX & risers directly on-device via PCM AudioTrack."
        )

        Text("Real On-Device SFX Synthesizer", style = MaterialTheme.typography.titleMedium, color = Color.White)
        SfxPreset.entries.forEach { preset ->
            Button(
                onClick = { viewModel.generateAndPlaySfx(preset) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ObsidianCard)
            ) {
                Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = NeonViolet)
                Spacer(Modifier.width(8.dp))
                Text("Play ${preset.label} (${preset.durationSec}s)", color = Color.White)
            }
        }
    }
}

@Composable
private fun AvatarAndFaceSection(
    tool: StudioTool,
    viewModel: StudioViewModel,
    onOpenEditor: () -> Unit
) {
    val workflow by viewModel.workflow.collectAsStateWithLifecycle()
    val state by viewModel.imageTool.collectAsStateWithLifecycle()
    var dialogue by remember { mutableStateOf("Namaste dosto! Aaj hum Voxora Motion AI se next-level video banayenge.") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        viewModel.setImageToolInput(uri)
        if (uri != null) viewModel.addUploadedPhotos(listOf(uri))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ExternalApiNoticeCard(
            title = tool.title,
            isConfigured = viewModel.isExternalVideoApiConfigured,
            endpointHost = viewModel.externalVideoHost,
            unconfiguredNote = "Real neural lip-sync & facial landmark video animation requires your HTTPS Backend Function URL (configured under Projects -> Backend; no API keys in APK). Portrait upload, Gemini script, and spoken voiceover work right now."
        )

        OutlinedButton(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Pick Portrait Photo")
        }

        state.inputBitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Portrait avatar",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop
            )
        }

        OutlinedTextField(
            value = dialogue,
            onValueChange = { dialogue = it },
            label = { Text("Avatar Dialogue (Hindi or English)") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = {
                    viewModel.voiceEngine.speak(dialogue, "hi-IN", workflow.voiceProfile)
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Speak Voiceover")
            }

            Button(
                onClick = {
                    viewModel.updateWorkflowFields(
                        prompt = dialogue,
                        useExternalProvider = true
                    )
                    viewModel.startVideoGeneration(onReadyForEditor = onOpenEditor)
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
            ) {
                Text("Submit to Provider")
            }
        }

        val genStatus = workflow.generationStatus
        if (genStatus is com.example.ui.viewmodel.GenerationStatus.ProviderUnavailable) {
            Text(genStatus.message, color = com.example.ui.theme.AmberNotice, style = MaterialTheme.typography.bodyMedium)
        } else if (genStatus is com.example.ui.viewmodel.GenerationStatus.Failed) {
            Text(genStatus.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun MotionEffectsSection(
    viewModel: StudioViewModel,
    onOpenEditor: () -> Unit
) {
    val workflow by viewModel.workflow.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris ->
        viewModel.addUploadedPhotos(uris)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Select Photos (${workflow.uploadedBitmaps.size})")
        }

        Text("Motion Preset", style = MaterialTheme.typography.titleMedium, color = Color.White)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Ken Burns Zoom", "Pan Left", "Dolly In", "Cinematic Push", "Glitch Beat").forEach { m ->
                FilterChip(
                    selected = workflow.selectedMotionStyle == m,
                    onClick = { viewModel.updateWorkflowFields(motionStyle = m) },
                    label = { Text(m) }
                )
            }
        }

        Button(
            onClick = {
                viewModel.updateWorkflowFields(useExternalProvider = false)
                viewModel.startVideoGeneration(onReadyForEditor = onOpenEditor)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
        ) {
            Icon(Icons.Rounded.MovieCreation, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Render Motion MP4 & Open Editor")
        }
    }
}

@Composable
private fun ScriptWriterSection(
    viewModel: StudioViewModel,
    onOpenWorkflow: () -> Unit
) {
    val workflow by viewModel.workflow.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = workflow.prompt,
            onValueChange = { viewModel.updateWorkflowFields(prompt = it) },
            label = { Text("Topic or Reel Idea (Hindi / English / Hinglish)") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Hindi", "English", "Hinglish").forEach { lang ->
                FilterChip(
                    selected = workflow.language == lang,
                    onClick = { viewModel.updateWorkflowFields(language = lang, subtitleLanguage = lang) },
                    label = { Text(lang) }
                )
            }
        }

        Button(
            onClick = { viewModel.generateScriptAndStoryboard() },
            enabled = !workflow.isGeneratingScript,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
        ) {
            if (workflow.isGeneratingScript) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Writing viral script...")
            } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Generate AI Script (Gemini)")
            }
        }

        workflow.scriptError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        workflow.scriptResult?.let { res ->
            Surface(
                color = ObsidianBlack,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(res.title, style = MaterialTheme.typography.titleLarge, color = NeonViolet)
                    Text("Hook: ${res.hook}", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                    Text(res.fullScript, style = MaterialTheme.typography.bodyLarge, color = Color.White)
                    if (res.hashtags.isNotEmpty()) {
                        Text(res.hashtags.joinToString(" "), style = MaterialTheme.typography.labelMedium, color = NeonViolet)
                    }
                    Button(
                        onClick = onOpenWorkflow,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady, contentColor = ObsidianBlack)
                    ) {
                        Text("Turn Script into Video")
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudBackupSection(
    viewModel: StudioViewModel,
    onOpenWorkflow: () -> Unit,
    onOpenEditor: () -> Unit
) {
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val logsState by viewModel.voiceLogsState.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = { viewModel.saveCurrentProjectToCloud() },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
        ) {
            Text("Backup Current Studio Project to Cloud")
        }

        when (val state = projectsState) {
            is CloudUiState.Loading -> CircularProgressIndicator()
            is CloudUiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is CloudUiState.Success -> {
                if (state.data.isEmpty()) {
                    Text("No backed-up projects yet.", color = TextSecondary)
                } else {
                    state.data.forEach { proj ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(ObsidianElevated)
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proj.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                Text(
                                    "${proj.toolType} · ${proj.aspectRatio} · ${proj.status}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                            Row {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.loadProjectFromCloud(proj)
                                        if (proj.localOutputPath.isNotBlank()) onOpenEditor() else onOpenWorkflow()
                                    }
                                ) {
                                    Text("Open")
                                }
                                IconButton(onClick = { viewModel.requestDeleteProject(proj) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (logsState is CloudUiState.Success && (logsState as CloudUiState.Success).data.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Recent NVN AI Voice Commands", style = MaterialTheme.typography.titleMedium, color = NeonViolet)
            (logsState as CloudUiState.Success).data.take(6).forEach { log ->
                Surface(
                    color = ObsidianElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("\"${log.transcript}\"", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                        Text(log.assistantReply, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChineseTranslateDubSection(
    viewModel: StudioViewModel,
    onOpenEditor: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.translation.collectAsStateWithLifecycle()
    val workflow by viewModel.workflow.collectAsStateWithLifecycle()

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        viewModel.selectChineseSourceVideo(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Chinese to Hindi / English Dubbing & Subtitles",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White
        )
        Text(
            text = "Splits long Chinese videos into 20s MP4 audio chunks with persistent checkpointing so you can pause and resume at any chunk.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        Button(
            onClick = {
                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_chinese_video_button"),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
        ) {
            Icon(Icons.Rounded.VideoLibrary, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(state.sourceName.ifBlank { "Pick Chinese Video from Device" })
        }

        OutlinedTextField(
            value = state.rawChineseInput,
            onValueChange = { viewModel.updateTranslationInputs(rawChineseText = it) },
            label = { Text("Or Paste Chinese Speech / Transcript") },
            minLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chinese_text_input"),
            shape = RoundedCornerShape(12.dp)
        )

        Text("Target Output Language", style = MaterialTheme.typography.labelLarge, color = NeonViolet)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Hindi", "English").forEach { lang ->
                FilterChip(
                    selected = state.targetLanguage == lang,
                    onClick = { viewModel.updateTranslationInputs(targetLanguage = lang) },
                    label = { Text("Chinese -> $lang") },
                    modifier = Modifier.testTag("target_lang_$lang")
                )
            }
        }

        state.savedCheckpoint?.let { cp ->
            Surface(
                color = CyberCyan.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CyberCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Resume Checkpoint: ${cp.completedChunks}/${cp.totalChunks} chunks (${cp.captions.size} cues saved)",
                        style = MaterialTheme.typography.titleMedium,
                        color = CyberCyan
                    )
                    Button(
                        onClick = { viewModel.startOrResumeChineseTranslation(resumeFromCheckpoint = true) },
                        enabled = !state.isTranslating,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady, contentColor = ObsidianBlack)
                    ) {
                        Text("Resume From Chunk ${cp.completedChunks + 1}/${cp.totalChunks}")
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { viewModel.startOrResumeChineseTranslation(resumeFromCheckpoint = false) },
                enabled = !state.isTranslating,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("start_translate_button"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (state.isTranslating) "Translating..." else "Translate & Caption")
            }

            if (state.isTranslating) {
                OutlinedButton(
                    onClick = { viewModel.pauseChineseTranslation() },
                    modifier = Modifier.height(50.dp)
                ) {
                    Text("Pause")
                }
            }
        }

        if (state.isTranslating && state.totalChunks > 0) {
            LinearProgressIndicator(
                progress = { state.currentChunk.toFloat() / state.totalChunks.coerceAtLeast(1) },
                modifier = Modifier.fillMaxWidth(),
                color = ElectricPurple
            )
        }

        if (state.stageMessage.isNotBlank()) {
            Text(state.stageMessage, style = MaterialTheme.typography.labelLarge, color = CyberCyan)
        }
        state.errorMessage?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }

        if (workflow.captions.isNotEmpty()) {
            Text(
                text = "Translated Subtitles (${workflow.captions.size} cues)",
                style = MaterialTheme.typography.titleMedium,
                color = EmeraldReady
            )
            workflow.captions.take(8).forEach { seg ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianBlack)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${seg.startMs / 1000f}s - ${seg.endMs / 1000f}s · ${seg.originalText}",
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
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.speakDubbedCaptions() },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady, contentColor = ObsidianBlack)
                ) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Speak Dub")
                }
                OutlinedButton(
                    onClick = { viewModel.shareSrtSubtitles(context) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Export .SRT")
                }
            }
            Button(
                onClick = onOpenEditor,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = ObsidianCard, contentColor = NeonViolet)
            ) {
                Text("Open in Pro Editor (Burn Subtitles & Export MP4)")
            }
        }
    }
}

