package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CapabilityBadge
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.GlowMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextSecondary

@Composable
fun CapabilityPillBadge(
    badge: CapabilityBadge,
    modifier: Modifier = Modifier
) {
    val (bgColor, fgColor) = when (badge) {
        CapabilityBadge.ON_DEVICE_AND_GEMINI -> ElectricPurple.copy(alpha = 0.22f) to NeonViolet
        CapabilityBadge.GEMINI_IMAGE_AI -> GlowMagenta.copy(alpha = 0.20f) to GlowMagenta
        CapabilityBadge.ON_DEVICE_DSP -> EmeraldReady.copy(alpha = 0.18f) to EmeraldReady
        CapabilityBadge.CLOUD_FIRESTORE -> CyberCyan.copy(alpha = 0.18f) to CyberCyan
        CapabilityBadge.EXTERNAL_VIDEO_API,
        CapabilityBadge.EXTERNAL_AUDIO_API -> AmberNotice.copy(alpha = 0.18f) to AmberNotice
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = bgColor,
        modifier = modifier.border(1.dp, fgColor.copy(alpha = 0.35f), RoundedCornerShape(50))
    ) {
        Text(
            text = badge.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fgColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1
        )
    }
}

@Composable
fun NvnOrbAvatar(
    isListening: Boolean,
    isThinking: Boolean,
    voiceLevel: Float,
    sizeDp: Int = 56,
    modifier: Modifier = Modifier
) {
    val targetScale = when {
        isListening -> 1.04f + (voiceLevel * 0.18f)
        isThinking -> 1.08f
        else -> 1f
    }
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.55f),
        label = "orb_scale"
    )

    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .scale(animatedScale)
            .clip(CircleShape)
            .border(
                width = if (isListening || isThinking) 2.5.dp else 1.5.dp,
                brush = Brush.linearGradient(
                    if (isListening) listOf(GlowMagenta, CyberCyan) else listOf(ElectricPurple, NeonViolet)
                ),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_nvn_orb_1797343026678),
            contentDescription = "NVN AI Assistant Orb",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun LiveMicIndicatorBanner(
    isListening: Boolean,
    handsFreeActive: Boolean,
    onStopMic: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isListening && !handsFreeActive) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(GlowMagenta.copy(alpha = 0.22f))
            .border(1.dp, GlowMagenta.copy(alpha = 0.6f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = "Microphone active",
                tint = GlowMagenta,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (handsFreeActive) {
                    "MIC LIVE · Hands-Free Active (Foreground Only)"
                } else {
                    "MIC LIVE · Listening..."
                },
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
        }
        IconButton(onClick = onStopMic, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Rounded.Stop, contentDescription = "Stop microphone", tint = Color.White)
        }
    }
}

@Composable
fun ExternalApiNoticeCard(
    title: String,
    isConfigured: Boolean,
    endpointHost: String,
    unconfiguredNote: String,
    modifier: Modifier = Modifier
) {
    val accent = if (isConfigured) EmeraldReady else AmberNotice
    val icon = if (isConfigured) Icons.Rounded.CloudDone else Icons.Rounded.WarningAmber

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianCard.copy(alpha = 0.9f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isConfigured) "$title Connected ($endpointHost)" else "$title · Backend Proxy Required",
                style = MaterialTheme.typography.titleMedium,
                color = accent
            )
        }
        Text(
            text = if (isConfigured) {
                "Authenticated via Firebase ID Token to your HTTPS backend ($endpointHost). No private keys stored in APK."
            } else {
                unconfiguredNote
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}

@Composable
fun StudioSectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(ElectricPurple)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        if (actionLabel != null && onAction != null) {
            Surface(
                onClick = onAction,
                shape = RoundedCornerShape(50),
                color = ObsidianElevated,
                modifier = Modifier.border(1.dp, ObsidianBorder, RoundedCornerShape(50))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = NeonViolet,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = NeonViolet
                    )
                }
            }
        }
    }
}
