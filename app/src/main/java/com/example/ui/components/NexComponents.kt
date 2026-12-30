package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.DiffLine
import com.example.engine.DiffLineType
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NexAmber
import com.example.ui.theme.NexAmberDim
import com.example.ui.theme.NexBorder
import com.example.ui.theme.NexCobalt
import com.example.ui.theme.NexCobaltBright
import com.example.ui.theme.NexCobaltDim
import com.example.ui.theme.NexEmerald
import com.example.ui.theme.NexEmeraldDim
import com.example.ui.theme.NexObsidian
import com.example.ui.theme.NexRose
import com.example.ui.theme.NexRoseDim
import com.example.ui.theme.NexSurfaceCard
import com.example.ui.theme.NexSurfaceElevated
import com.example.ui.theme.NexTextMuted
import com.example.ui.theme.NexTextPrimary
import com.example.ui.theme.NexTextSecondary
import com.example.ui.theme.NexViolet

@Composable
fun NexCard(
    modifier: Modifier = Modifier,
    containerColor: Color = NexSurfaceCard,
    borderColor: Color = NexBorder,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val baseMod = modifier
        .clip(shape)
        .border(1.dp, borderColor, shape)
        .background(containerColor)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
    Column(modifier = baseMod.padding(contentPadding), content = content)
}

@Composable
fun NexGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    testTag: String = "gradient_button"
) {
    val brush = if (enabled) {
        Brush.horizontalGradient(listOf(NexCobalt, NexViolet))
    } else {
        Brush.horizontalGradient(listOf(NexSurfaceElevated, NexSurfaceElevated))
    }
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(brush)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) NexObsidian else NexTextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) NexObsidian else NexTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun NexStatusPill(
    text: String,
    tone: StatusTone,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (tone) {
        StatusTone.SUCCESS -> NexEmeraldDim to NexEmerald
        StatusTone.INFO -> NexCobaltDim to NexCobaltBright
        StatusTone.WARNING -> NexAmberDim to NexAmber
        StatusTone.ERROR -> NexRoseDim to NexRose
        StatusTone.NEUTRAL -> NexSurfaceElevated to NexTextSecondary
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = fg,
                maxLines = 1
            )
        }
    }
}

enum class StatusTone { SUCCESS, INFO, WARNING, ERROR, NEUTRAL }

fun statusToneFor(status: String): StatusTone = when (status.uppercase()) {
    "SUCCESS", "VERIFIED", "PREFLIGHT_OK", "HIGH" -> StatusTone.SUCCESS
    "TOOLCHAIN_MISSING", "INSTALLED", "MEDIUM", "WARN" -> StatusTone.WARNING
    "FAILED", "ERROR", "INCOMPATIBLE", "CORRUPTED", "LOW" -> StatusTone.ERROR
    "BUILDING", "RUNNING" -> StatusTone.INFO
    else -> StatusTone.NEUTRAL
}

@Composable
fun NexTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("topbar_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Navigate back",
                    tint = NexTextPrimary
                )
            }
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = NexTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = NexTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        actions()
    }
}

@Composable
fun NexSectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = NexTextPrimary
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = NexCobaltBright,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
fun NexEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    primaryLabel: String? = null,
    onPrimary: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        listOf(NexCobaltDim, NexCobaltDim.copy(alpha = 0.4f))
                    )
                )
                .border(1.dp, NexCobalt.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = NexCobaltBright, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = NexTextPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = NexTextSecondary
        )
        if (primaryLabel != null && onPrimary != null) {
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onPrimary,
                colors = ButtonDefaults.buttonColors(containerColor = NexCobalt, contentColor = NexObsidian),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(primaryLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun DiffViewerBlock(lines: List<DiffLine>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NexObsidian)
            .border(1.dp, NexBorder, RoundedCornerShape(12.dp))
            .padding(vertical = 6.dp)
    ) {
        lines.take(180).forEach { line ->
            val (bg, prefix, fg) = when (line.type) {
                DiffLineType.ADDED -> Triple(NexEmeraldDim.copy(alpha = 0.7f), "+", NexEmerald)
                DiffLineType.REMOVED -> Triple(NexRoseDim.copy(alpha = 0.7f), "-", NexRose)
                DiffLineType.CONTEXT -> Triple(Color.Transparent, " ", NexTextSecondary)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bg)
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = prefix,
                    fontFamily = JetBrainsMonoFamily,
                    color = fg,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.width(14.dp)
                )
                Text(
                    text = line.text,
                    fontFamily = JetBrainsMonoFamily,
                    color = fg,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
