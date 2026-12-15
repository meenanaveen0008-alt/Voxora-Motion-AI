package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ExportRecord
import com.example.model.VideoProject
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.CloudUiState
import com.example.ui.viewmodel.StudioViewModel
import java.io.File

@Composable
fun ProjectsHubScreen(
    viewModel: StudioViewModel,
    onOpenWorkflow: () -> Unit,
    onOpenEditor: () -> Unit
) {
    val context = LocalContext.current
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val exportsState by viewModel.exportsState.collectAsStateWithLifecycle()
    val savedProxyUrl by viewModel.backendProxyUrl.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = My Projects, 1 = Export History, 2 = Backend Config
    var projectToRename by remember { mutableStateOf<VideoProject?>(null) }
    var renameText by remember { mutableStateOf("") }
    var proxyInput by remember(savedProxyUrl) { mutableStateOf(savedProxyUrl) }

    projectToRename?.let { proj ->
        AlertDialog(
            onDismissRequest = { projectToRename = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Project Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameCloudProject(proj.id, renameText)
                        projectToRename = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                ) {
                    Text("Save Name")
                }
            },
            dismissButton = {
                TextButton(onClick = { projectToRename = null }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("NVN CREATOR VAULT", style = MaterialTheme.typography.labelMedium, color = NeonViolet)
                Text("My Projects & Exports", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(
                    "Cloud-synced projects, rename/duplicate/delete, and MP4 download history.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("My Projects") },
                    modifier = Modifier.testTag("hub_tab_projects")
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("Export History") },
                    modifier = Modifier.testTag("hub_tab_exports")
                )
                FilterChip(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    label = { Text("Backend") },
                    modifier = Modifier.testTag("hub_tab_backend")
                )
            }
        }

        when (selectedTab) {
            0 -> {
                item {
                    Button(
                        onClick = { viewModel.saveCurrentProjectToCloud() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                    ) {
                        Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Backup Active Studio Project Now")
                    }
                }
                when (val state = projectsState) {
                    is CloudUiState.Loading -> item { CircularProgressIndicator() }
                    is CloudUiState.Error -> item { Text(state.message, color = MaterialTheme.colorScheme.error) }
                    is CloudUiState.Success -> {
                        if (state.data.isEmpty()) {
                            item {
                                Surface(
                                    color = ObsidianElevated,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "No saved projects yet. Create a project in AI Video Studio or tap Backup above.",
                                        color = TextSecondary,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        } else {
                            items(state.data, key = { it.id }) { proj ->
                                ProjectHubCard(
                                    project = proj,
                                    onReopen = {
                                        viewModel.loadProjectFromCloud(proj)
                                        if (proj.localOutputPath.isNotBlank()) onOpenEditor() else onOpenWorkflow()
                                    },
                                    onRename = {
                                        renameText = proj.title
                                        projectToRename = proj
                                    },
                                    onDuplicate = { viewModel.duplicateCloudProject(proj) },
                                    onDelete = { viewModel.requestDeleteProject(proj) }
                                )
                            }
                        }
                    }
                }
            }

            1 -> {
                when (val state = exportsState) {
                    is CloudUiState.Loading -> item { CircularProgressIndicator() }
                    is CloudUiState.Error -> item { Text(state.message, color = MaterialTheme.colorScheme.error) }
                    is CloudUiState.Success -> {
                        if (state.data.isEmpty()) {
                            item {
                                Surface(
                                    color = ObsidianElevated,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "No MP4 exports recorded yet. Render and save/share an MP4 from Pro Editor.",
                                        color = TextSecondary,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        } else {
                            items(state.data, key = { it.id }) { rec ->
                                ExportHistoryCard(
                                    record = rec,
                                    onShare = {
                                        val file = File(rec.localPath)
                                        if (file.exists()) {
                                            val intent = viewModel.videoEngine.createShareIntent(
                                                file,
                                                "video/mp4",
                                                rec.projectTitle
                                            )
                                            context.startActivity(
                                                android.content.Intent.createChooser(intent, "Share Export")
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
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
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = EmeraldReady)
                            Spacer(Modifier.width(8.dp))
                            Text("Zero-Secrets Backend Connector", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        }
                        Text(
                            "No private API keys are compiled into this APK. To run external cloud diffusion models (Sora/Runway/HeyGen/Suno), deploy a Firebase Cloud Function that holds your keys server-side and paste its HTTPS URL below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = proxyInput,
                            onValueChange = { proxyInput = it },
                            label = { Text("HTTPS Backend Function URL") },
                            placeholder = { Text("https://us-central1-your-project.cloudfunctions.net/renderVideo") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { viewModel.saveBackendProxyUrl(proxyInput) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                        ) {
                            Text("Save Secure Backend URL")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ProjectHubCard(
    project: VideoProject,
    onReopen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ObsidianElevated)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(project.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    "${project.toolType} · ${project.aspectRatio} · ${project.resolution} ${project.fps}fps · ${project.status}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            Surface(
                color = if (project.status == "EXPORTED") EmeraldReady.copy(alpha = 0.2f) else ElectricPurple.copy(alpha = 0.2f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    project.status,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (project.status == "EXPORTED") EmeraldReady else NeonViolet,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onReopen,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reopen")
            }
            IconButton(onClick = onRename) {
                Icon(Icons.Rounded.Edit, contentDescription = "Rename project", tint = CyberCyan)
            }
            IconButton(onClick = onDuplicate) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate project", tint = NeonViolet)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete project", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ExportHistoryCard(
    record: ExportRecord,
    onShare: () -> Unit
) {
    val exists = File(record.localPath).exists()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCard)
            .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = CyberCyan)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(record.projectTitle, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    "${record.resolution} · ${record.fps}fps · ${record.audioBitrateKbps}kbps · ${record.aspectRatio}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Text(
                    "${record.status} · ${record.fileName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldReady
                )
            }
        }
        OutlinedButton(onClick = onShare, enabled = exists) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (exists) "Share" else "Saved")
        }
    }
}
