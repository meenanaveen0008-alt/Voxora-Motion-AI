package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.StudioTool
import com.example.model.ToolCategory
import com.example.model.VideoProject
import com.example.ui.components.CapabilityPillBadge
import com.example.ui.components.NvnOrbAvatar
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.GlowMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.CloudUiState
import com.example.ui.viewmodel.StudioViewModel

private val QUICK_VOICE_EXAMPLES = listOf(
    "NVN, meri Chinese video ko Hindi mein dub karo.",
    "NVN, meri photo se 30 second ki cinematic video banao.",
    "NVN, is video mein Hindi captions laga do.",
    "30 second ki motivational video banao.",
    "YouTube Shorts bana do.",
    "Is photo ko talking avatar banao.",
    "Background music add karo."
)

@Composable
fun DashboardScreen(
    viewModel: StudioViewModel,
    userName: String,
    onOpenWorkflow: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenTool: (StudioTool) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val assistant by viewModel.assistant.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val pendingAutosave by viewModel.pendingAutosaveRestore.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val handsFreeActive by viewModel.voiceEngine.handsFreeActive.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceEngine.partialTranscript.collectAsStateWithLifecycle()
    val voiceLevel by viewModel.voiceEngine.voiceLevel.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf(ToolCategory.ALL) }
    var typedCommand by remember { mutableStateOf("") }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceListening(
                onNavigateToTool = onOpenTool,
                onNavigateToWorkflow = onOpenWorkflow
            )
        }
    }

    val filteredTools = remember(selectedCategory) {
        if (selectedCategory == ToolCategory.ALL) StudioTool.entries
        else StudioTool.entries.filter { it.category == selectedCategory }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. NVN Creator Top Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NVN CREATOR STUDIO",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonViolet
                    )
                    Text(
                        text = "Voxora Motion AI",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Welcome, $userName",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onOpenProjects,
                        shape = RoundedCornerShape(50),
                        color = ObsidianElevated,
                        modifier = Modifier
                            .border(1.dp, EmeraldReady.copy(alpha = 0.4f), RoundedCornerShape(50))
                            .testTag("cloud_backup_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = "Cloud Backup",
                                tint = EmeraldReady,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Synced",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldReady
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.openPrivacySheet() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(ObsidianElevated)
                            .testTag("voice_privacy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PrivacyTip,
                            contentDescription = "Voice Privacy Controls",
                            tint = CyberCyan
                        )
                    }

                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(ObsidianElevated)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Sign out",
                            tint = TextSecondary
                        )
                    }
                }
            }
        }

        // Autosave Restore Prompt
        pendingAutosave?.let { draft ->
            item {
                Surface(
                    color = ElectricPurple.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, NeonViolet.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Autosave Draft Found", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(draft.title, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1)
                        }
                        Row {
                            TextButton(onClick = { viewModel.dismissAutosaveDraft() }) {
                                Text("Dismiss")
                            }
                            Button(
                                onClick = {
                                    viewModel.restoreAutosaveDraft()
                                    onOpenWorkflow()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                            ) {
                                Text("Restore")
                            }
                        }
                    }
                }
            }
        }

        // 2. NVN AI Voice-Controlled Creative Assistant Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(listOf(ElectricPurple, ObsidianBorder, GlowMagenta)),
                        shape = RoundedCornerShape(24.dp)
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero_1797343028371),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                    alpha = 0.35f
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    ObsidianElevated.copy(alpha = 0.78f),
                                    ObsidianSurface.copy(alpha = 0.94f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            NvnOrbAvatar(
                                isListening = isListening,
                                isThinking = assistant.isThinking,
                                voiceLevel = voiceLevel,
                                sizeDp = 54
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "NVN AI Assistant",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Text(
                                    text = "Push-to-Talk & Consented Hands-Free",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NeonViolet
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { viewModel.toggleAutoSpeak() },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = if (assistant.autoSpeakReply) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                    contentDescription = "Toggle spoken responses",
                                    tint = if (assistant.autoSpeakReply) CyberCyan else TextMuted
                                )
                            }

                            Surface(
                                onClick = {
                                    if (isListening) {
                                        viewModel.stopVoiceListening()
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            viewModel.startVoiceListening(onOpenTool, onOpenWorkflow)
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                shape = CircleShape,
                                color = if (isListening) GlowMagenta else ElectricPurple,
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("nvn_mic_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (assistant.isThinking) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                            contentDescription = "Speak to NVN AI",
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Language Switcher + Hands-Free Consent Toggle
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("hi-IN" to "Hindi / Hinglish", "en-IN" to "English").forEach { (tag, label) ->
                            val selected = assistant.selectedLanguageTag == tag
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setAssistantLanguage(tag) },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricPurple.copy(alpha = 0.35f),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }

                        FilterChip(
                            selected = handsFreeActive,
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                viewModel.requestToggleHandsFree(
                                    hasMicPermission = granted,
                                    onRequestPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    onNavigateToTool = onOpenTool,
                                    onNavigateToWorkflow = onOpenWorkflow
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Hearing, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                Text(
                                    if (handsFreeActive) "Hands-Free ON" else "Hands-Free",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("hands_free_chip")
                        )
                    }

                    // Live Speech / Assistant Reply Box
                    Surface(
                        color = ObsidianBlack.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val displayTranscript = when {
                                isListening && partialTranscript.isNotBlank() -> "Listening: \"$partialTranscript\""
                                assistant.lastTranscript.isNotBlank() -> "You: \"${assistant.lastTranscript}\""
                                else -> null
                            }
                            if (displayTranscript != null) {
                                Text(
                                    text = displayTranscript,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyberCyan
                                )
                            }
                            Text(
                                text = assistant.errorMessage ?: assistant.statusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (assistant.errorMessage != null) MaterialTheme.colorScheme.error else Color.White
                            )
                        }
                    }

                    // Type / Hinglish input fallback
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = typedCommand,
                            onValueChange = { typedCommand = it },
                            placeholder = {
                                Text(
                                    "Ask NVN AI in Hindi or English...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextMuted
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("nvn_command_input"),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricPurple,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedContainerColor = ObsidianBlack.copy(alpha = 0.7f),
                                unfocusedContainerColor = ObsidianBlack.copy(alpha = 0.5f)
                            )
                        )
                        IconButton(
                            onClick = {
                                if (typedCommand.isNotBlank()) {
                                    val cmd = typedCommand
                                    typedCommand = ""
                                    viewModel.processVoiceCommand(cmd, onOpenTool, onOpenWorkflow, onOpenProjects)
                                }
                            },
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ElectricPurple)
                                .testTag("nvn_send_command_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send command",
                                tint = Color.White
                            )
                        }
                    }

                    // Example Voice Command Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QUICK_VOICE_EXAMPLES.forEach { example ->
                            Surface(
                                onClick = {
                                    viewModel.processVoiceCommand(example, onOpenTool, onOpenWorkflow, onOpenProjects)
                                },
                                shape = RoundedCornerShape(50),
                                color = ObsidianCard,
                                modifier = Modifier.border(1.dp, ObsidianBorder, RoundedCornerShape(50))
                            ) {
                                Text(
                                    text = example,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Quick AI Video Workflow + Pro Editor Action Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenWorkflow,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("open_workflow_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("AI Video Studio", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = onOpenEditor,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("open_editor_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ObsidianCard,
                        contentColor = NeonViolet
                    )
                ) {
                    Icon(Icons.Rounded.MovieFilter, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pro Editor", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // 4. Cloud Project Backup Shelf
        item {
            StudioSectionHeader(
                title = "Cloud Projects",
                actionLabel = "My Projects",
                onAction = onOpenProjects
            )
            Spacer(Modifier.height(10.dp))

            when (val state = projectsState) {
                is CloudUiState.Loading -> {
                    Surface(
                        color = ObsidianElevated,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Syncing NVN Creator cloud projects...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is CloudUiState.Error -> {
                    Text(
                        text = state.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                is CloudUiState.Success -> {
                    if (state.data.isEmpty()) {
                        Surface(
                            color = ObsidianElevated,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                        ) {
                            Text(
                                text = "No cloud projects yet. Speak a command to NVN AI or launch AI Video Studio to save your first project.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(state.data, key = { it.id }) { proj ->
                                CloudProjectMiniCard(
                                    project = proj,
                                    onClick = {
                                        viewModel.loadProjectFromCloud(proj)
                                        if (proj.localOutputPath.isNotBlank()) onOpenEditor() else onOpenWorkflow()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. All 19 Advanced Features Dashboard
        item {
            StudioSectionHeader(title = "${StudioTool.entries.size} Advanced AI Tools")
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToolCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label, style = MaterialTheme.typography.labelLarge) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricPurple,
                            selectedLabelColor = Color.White,
                            containerColor = ObsidianElevated,
                            labelColor = TextSecondary
                        )
                    )
                }
            }
        }

        val rows = filteredTools.chunked(2)
        items(rows) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { tool ->
                    ToolDashboardCard(
                        tool = tool,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            viewModel.selectTool(tool)
                            when (tool) {
                                StudioTool.PHOTO_TO_VIDEO_PRO,
                                StudioTool.TEXT_TO_VIDEO,
                                StudioTool.VOICE_TO_VIDEO,
                                StudioTool.STORY_TO_MOVIE,
                                StudioTool.AI_REELS_SHORTS -> onOpenWorkflow()
                                StudioTool.CLOUD_PROJECT_BACKUP -> onOpenProjects()
                                else -> onOpenTool(tool)
                            }
                        }
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun CloudProjectMiniCard(
    project: VideoProject,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(210.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = project.aspectRatio,
                style = MaterialTheme.typography.labelSmall,
                color = CyberCyan
            )
            Text(
                text = project.status,
                style = MaterialTheme.typography.labelSmall,
                color = if (project.status == "EXPORTED") EmeraldReady else NeonViolet
            )
        }
        Text(
            text = project.title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${project.durationSeconds}s · ${project.resolution} ${project.fps}fps",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun ToolDashboardCard(
    tool: StudioTool,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(ObsidianCard.copy(alpha = 0.92f), ObsidianElevated)
                )
            )
            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("tool_card_${tool.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ElectricPurple.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = toolIcon(tool),
                contentDescription = tool.title,
                tint = NeonViolet,
                modifier = Modifier.size(22.dp)
            )
        }

        Text(
            text = tool.title,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = tool.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        CapabilityPillBadge(badge = tool.badge)
    }
}

fun toolIcon(tool: StudioTool): ImageVector = when (tool) {
    StudioTool.PHOTO_TO_VIDEO_PRO -> Icons.Rounded.PhotoCamera
    StudioTool.TEXT_TO_VIDEO -> Icons.Rounded.AutoAwesome
    StudioTool.VOICE_TO_VIDEO -> Icons.Rounded.Mic
    StudioTool.VIDEO_TRANSLATE_DUB -> Icons.Rounded.Translate
    StudioTool.STORY_TO_MOVIE -> Icons.Rounded.VideoLibrary
    StudioTool.TALKING_AVATAR -> Icons.Rounded.RecordVoiceOver
    StudioTool.AI_FACE_ANIMATION -> Icons.Rounded.FaceRetouchingNatural
    StudioTool.AI_MOTION_EFFECTS -> Icons.Rounded.SlowMotionVideo
    StudioTool.AI_BACKGROUND_REMOVAL -> Icons.Rounded.LayersClear
    StudioTool.AI_OBJECT_REMOVAL -> Icons.Rounded.AutoFixHigh
    StudioTool.AI_UPSCALING -> Icons.Rounded.Hd
    StudioTool.AI_REELS_SHORTS -> Icons.Rounded.VideoSettings
    StudioTool.LONG_VIDEO_TO_SHORTS -> Icons.Rounded.ContentCut
    StudioTool.AUTO_BEAT_SYNC -> Icons.Rounded.GraphicEq
    StudioTool.AI_MUSIC_SFX -> Icons.Rounded.MusicNote
    StudioTool.VOICE_CHANGER -> Icons.Rounded.Mic
    StudioTool.AI_SCRIPT_WRITER -> Icons.Rounded.Description
    StudioTool.AI_THUMBNAIL_GENERATOR -> Icons.Rounded.Image
    StudioTool.CLOUD_PROJECT_BACKUP -> Icons.Rounded.CloudDone
}
