package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.CapabilityPillBadge
import com.example.ui.components.ExternalApiNoticeCard
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.GenerationStatus
import com.example.ui.viewmodel.StudioViewModel

private val VOICE_PROFILES = listOf(
    "NVN Hindi Male",
    "NVN Hindi Female",
    "NVN Studio English",
    "Energetic Shorts Voice",
    "Cinematic Narrator"
)

private val MOTION_PRESETS = listOf(
    "Ken Burns Zoom",
    "Pan Left",
    "Dolly In",
    "Cinematic Push",
    "Glitch Beat"
)

@Composable
fun VideoWorkflowScreen(
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    onOpenEditor: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val workflow by viewModel.workflow.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        viewModel.addUploadedPhotos(uris)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceListening(onNavigateToTool = {}, onNavigateToWorkflow = {})
        }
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column {
                        Text(
                            text = workflow.selectedTool.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                        Text(
                            text = "8-Step AI Video Workflow",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonViolet
                        )
                    }
                }
                CapabilityPillBadge(badge = workflow.selectedTool.badge)
            }
        }

        // Step 1: Text, Voice, or Uploaded Photos
        item {
            WorkflowStepCard(stepNumber = "1", title = "Input Prompt, Voice or Photos") {
                OutlinedTextField(
                    value = workflow.title,
                    onValueChange = { viewModel.updateWorkflowFields(title = it) },
                    label = { Text("Project Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricPurple,
                        unfocusedBorderColor = ObsidianBorder
                    )
                )

                OutlinedTextField(
                    value = workflow.prompt,
                    onValueChange = { viewModel.updateWorkflowFields(prompt = it) },
                    label = { Text("Describe your video (Hindi, Hinglish, or English)") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workflow_prompt_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricPurple,
                        unfocusedBorderColor = ObsidianBorder
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_photos_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Photos (${workflow.uploadedBitmaps.size})")
                    }

                    OutlinedButton(
                        onClick = {
                            if (isListening) {
                                viewModel.stopVoiceListening()
                            } else {
                                val ok = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (ok) {
                                    viewModel.startVoiceListening(onNavigateToTool = {}, onNavigateToWorkflow = {})
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = if (isListening) AmberNotice else NeonViolet,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isListening) "Listening..." else "Speak Prompt")
                    }
                }

                if (workflow.uploadedBitmaps.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${workflow.uploadedBitmaps.size} photo(s) attached",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberCyan
                        )
                        IconButton(onClick = { viewModel.requestClearUploadedPhotos() }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear photos", tint = TextSecondary)
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(workflow.uploadedBitmaps) { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Uploaded photo",
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }

                // Aspect Ratio, Language, Duration
                Text("Aspect Ratio & Language", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("9:16", "16:9", "1:1").forEach { ratio ->
                        FilterChip(
                            selected = workflow.aspectRatio == ratio,
                            onClick = { viewModel.updateWorkflowFields(aspectRatio = ratio) },
                            label = { Text(ratio) }
                        )
                    }
                    listOf("Hindi", "English").forEach { lang ->
                        FilterChip(
                            selected = workflow.language == lang,
                            onClick = {
                                viewModel.updateWorkflowFields(language = lang, subtitleLanguage = lang)
                            },
                            label = { Text(lang) }
                        )
                    }
                }

                Text(
                    text = "Target Duration: ${workflow.durationSeconds}s",
                    style = MaterialTheme.typography.labelLarge,
                    color = NeonViolet
                )
                Slider(
                    value = workflow.durationSeconds.toFloat(),
                    onValueChange = { viewModel.updateWorkflowFields(durationSeconds = it.toInt()) },
                    valueRange = 10f..90f
                )
            }
        }

        // Step 2 & 3: AI Script & Storyboard
        item {
            WorkflowStepCard(stepNumber = "2-3", title = "Understand Request, Script & Storyboard") {
                Button(
                    onClick = { viewModel.generateScriptAndStoryboard() },
                    enabled = !workflow.isGeneratingScript,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("generate_script_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                ) {
                    if (workflow.isGeneratingScript) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("NVN AI writing script & scenes...")
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Generate Script & Storyboard (Gemini)")
                    }
                }

                if (workflow.scriptError != null) {
                    Text(
                        text = workflow.scriptError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                workflow.scriptResult?.let { script ->
                    Surface(
                        color = ObsidianBlack.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Hook: ${script.hook}", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                            Text(script.fullScript, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                        }
                    }
                }

                if (workflow.scenes.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { viewModel.generateStoryboardKeyframes() },
                        enabled = !workflow.isGeneratingKeyframes,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (workflow.isGeneratingKeyframes) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Synthesizing scene visuals...")
                        } else {
                            Text("Generate AI Scene Keyframes (Nano Banana 2.1)")
                        }
                    }
                }
            }
        }

        // Step 4: Scene & Voice Selection
        item {
            WorkflowStepCard(stepNumber = "4", title = "Scene & Voice Selection") {
                if (workflow.scenes.isEmpty()) {
                    Text(
                        text = "Generate a storyboard above to customize individual scenes, or proceed directly with your prompt & photos.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    workflow.scenes.forEach { scene ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ObsidianBlack.copy(alpha = 0.6f))
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Checkbox(
                                        checked = scene.selected,
                                        onCheckedChange = { viewModel.toggleSceneSelected(scene.id) }
                                    )
                                    Column {
                                        Text(
                                            text = "Scene ${scene.index}: ${scene.title}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "${scene.durationSeconds}s · ${scene.cameraMotion}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NeonViolet
                                        )
                                    }
                                }
                                scene.generatedBitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = scene.title,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = scene.narration,
                                onValueChange = { viewModel.updateSceneNarration(scene.id, it) },
                                label = { Text("Narration / Subtitle") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            )

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MOTION_PRESETS.forEach { preset ->
                                    FilterChip(
                                        selected = scene.cameraMotion == preset,
                                        onClick = { viewModel.updateSceneMotion(scene.id, preset) },
                                        label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }

                Text("Voiceover Profile", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VOICE_PROFILES.forEach { voice ->
                        FilterChip(
                            selected = workflow.voiceProfile == voice,
                            onClick = { viewModel.updateWorkflowFields(voiceProfile = voice) },
                            label = { Text(voice) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { viewModel.previewVoiceProfile() },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Preview Spoken Voice (${workflow.voiceProfile})")
                }
            }
        }

        // Step 5 & 6: Video Generation Provider & Progress
        item {
            WorkflowStepCard(stepNumber = "5-8", title = "Generate Video & Open in Pro Editor") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Use External Cloud Video Provider",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = if (workflow.useExternalProvider) {
                                "Submits job to external diffusion API"
                            } else {
                                "Uses real on-device MediaCodec H.264 MP4 engine"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = workflow.useExternalProvider,
                        onCheckedChange = { viewModel.updateWorkflowFields(useExternalProvider = it) }
                    )
                }

                if (workflow.useExternalProvider) {
                    ExternalApiNoticeCard(
                        title = "External Video Provider",
                        isConfigured = viewModel.isExternalVideoApiConfigured,
                        endpointHost = viewModel.externalVideoHost,
                        unconfiguredNote = "Configure an HTTPS Backend Function URL under Projects -> Backend for cloud text-to-video diffusion. Private API keys are never stored in the APK."
                    )
                }

                Button(
                    onClick = { viewModel.startVideoGeneration(onReadyForEditor = onOpenEditor) },
                    enabled = workflow.generationStatus !is GenerationStatus.Working,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("render_video_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                ) {
                    Icon(Icons.Rounded.MovieCreation, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (workflow.useExternalProvider) "Generate via Secure Backend"
                        else "Render Real MP4 Video & Open Editor"
                    )
                }

                when (val status = workflow.generationStatus) {
                    is GenerationStatus.Idle -> Unit
                    is GenerationStatus.Working -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { status.progress / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = ElectricPurple,
                                trackColor = ObsidianBorder
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${status.progress}% · ${status.stage}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyberCyan,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(onClick = { viewModel.cancelVideoExport() }) {
                                    Text("Cancel")
                                }
                            }
                        }
                    }
                    is GenerationStatus.Completed -> {
                        Surface(
                            color = EmeraldReady.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, EmeraldReady.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldReady)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Ready via ${status.providerLabel}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = EmeraldReady
                                    )
                                }
                                Button(
                                    onClick = onOpenEditor,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldReady)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Editor")
                                }
                            }
                        }
                    }
                    is GenerationStatus.ProviderUnavailable -> {
                        Surface(
                            color = AmberNotice.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, AmberNotice.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        ) {
                            Text(
                                text = status.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AmberNotice,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    is GenerationStatus.Failed -> {
                        Text(
                            text = "Generation failed: ${status.message}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun WorkflowStepCard(
    stepNumber: String,
    title: String,
    content: @Composable () -> Unit
) {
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
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = ElectricPurple.copy(alpha = 0.25f)
            ) {
                Text(
                    text = "STEP $stepNumber",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonViolet,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
        }
        content()
    }
}
