package com.example.ui.gallery

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.CameraStudioViewModel
import com.example.ui.camera.LuminanceHistogram
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CoralWarn
import com.example.ui.theme.EmeraldLock
import com.example.ui.theme.GraphiteCard
import com.example.ui.theme.GridLineIvory
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.Obsidian
import com.example.ui.theme.OpticalIvory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShotDetailScreen(
    shotId: Long,
    viewModel: CameraStudioViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val shotFlow = remember(shotId) { viewModel.observeShot(shotId) }
    val shot by shotFlow.collectAsStateWithLifecycle(initialValue = null)

    var showOverlay by remember { mutableStateOf(true) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Obsidian,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Obsidian,
                    titleContentColor = OpticalIvory,
                    navigationIconContentColor = OpticalIvory
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = {
                    Text(stringResource(R.string.detail_title), style = MaterialTheme.typography.titleLarge)
                },
                actions = {
                    IconButton(
                        onClick = { showOverlay = !showOverlay },
                        modifier = Modifier.testTag("detail_toggle_overlay_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridOn,
                            contentDescription = stringResource(R.string.cd_toggle_overlay),
                            tint = if (showOverlay) AmberGold else MutedSilver
                        )
                    }
                    shot?.let { current ->
                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "FrameLab Shot Score: ${current.totalScore}/100 · " +
                                            "Lighting: ${current.lightingStatus} · " +
                                            "${current.framingSummary}"
                                    )
                                }
                                context.startActivity(Intent.createChooser(intent, "Share FrameLab critique"))
                            },
                            modifier = Modifier.testTag("detail_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.cd_share),
                                tint = OpticalIvory
                            )
                        }
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.testTag("detail_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete),
                                tint = CoralWarn
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val current = shot
        if (current == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Shot not found", color = MutedSilver)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Photo with toggleable Rule of Thirds & detected focal point overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(GraphiteCard)
            ) {
                AsyncImage(
                    model = Uri.parse(current.uriString),
                    contentDescription = current.focalLabel,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (showOverlay) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        listOf(w / 3f, w * 2f / 3f).forEach { x ->
                            drawLine(GridLineIvory, Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
                        }
                        listOf(h / 3f, h * 2f / 3f).forEach { y ->
                            drawLine(GridLineIvory, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                        }
                        // Power point markers
                        listOf(1f / 3f, 2f / 3f).forEach { px ->
                            listOf(1f / 3f, 2f / 3f).forEach { py ->
                                drawCircle(
                                    color = OpticalIvory.copy(alpha = 0.6f),
                                    radius = 3.dp.toPx(),
                                    center = Offset(px * w, py * h)
                                )
                            }
                        }
                        // Focal box & anchor dot
                        val accent = if (current.compositionScore >= 80) EmeraldLock else AmberGold
                        val boxLeft = current.focalBoxLeft * w
                        val boxTop = current.focalBoxTop * h
                        val boxW = ((current.focalBoxRight - current.focalBoxLeft) * w).coerceAtLeast(16.dp.toPx())
                        val boxH = ((current.focalBoxBottom - current.focalBoxTop) * h).coerceAtLeast(16.dp.toPx())
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(boxLeft, boxTop),
                            size = androidx.compose.ui.geometry.Size(boxW, boxH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawCircle(
                            color = accent,
                            radius = 5.dp.toPx(),
                            center = Offset(current.focalAnchorX * w, current.focalAnchorY * h)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Headline score summary card
            val dateStr = remember(current.timestampMs) {
                SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()).format(Date(current.timestampMs))
            }
            val scoreColor = when {
                current.totalScore >= 82 -> EmeraldLock
                current.totalScore >= 65 -> AmberGold
                else -> CoralWarn
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CharcoalSurface,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${current.sourceType} · ${current.analysisMode.uppercase()} · $dateStr",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSilver
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = current.lightingStatus,
                            style = MaterialTheme.typography.headlineSmall,
                            color = OpticalIvory
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Focal point: ${current.focalLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberGold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scoreColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${current.totalScore}",
                                style = MaterialTheme.typography.displaySmall,
                                color = scoreColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text("SCORE", style = MaterialTheme.typography.labelSmall, color = scoreColor)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Category score bars
            ScoreBarRow("Composition (Rule of Thirds)", current.compositionScore)
            Spacer(Modifier.height(10.dp))
            ScoreBarRow("Lighting & Exposure", current.lightingScore)
            Spacer(Modifier.height(10.dp))
            ScoreBarRow("Horizon Level", current.horizonScore)

            Spacer(Modifier.height(16.dp))

            // Luminance Histogram Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CharcoalSurface,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "LUMINANCE HISTOGRAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberGold
                    )
                    Spacer(Modifier.height(8.dp))
                    LuminanceHistogram(
                        bins = current.histogramBins,
                        shadowCrushPct = current.shadowCrushPct,
                        highlightClipPct = current.highlightClipPct,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val bal = if (abs(current.leftRightImbalance) < 0.16f) "Even"
                        else if (current.leftRightImbalance > 0f) "Right dark" else "Left dark"
                        Text("Exposure ${(current.meanLuminance / 255f * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                        Text("Shadows ${current.shadowCrushPct.toInt()}%", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                        Text("Clip ${current.highlightClipPct.toInt()}%", style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                        Text(bal, style = MaterialTheme.typography.labelSmall, color = MutedSilver)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.detail_recommendations).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = AmberGold
            )
            Spacer(Modifier.height(8.dp))

            InsightCard(
                icon = Icons.Rounded.AutoAwesome,
                title = "Framing & Rule of Thirds",
                body = current.framingSummary
            )
            Spacer(Modifier.height(8.dp))
            InsightCard(
                icon = Icons.Rounded.LightMode,
                title = "Lighting Diagnosis",
                body = current.primaryRecommendation
            )
            if (current.secondaryRecommendation.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                InsightCard(
                    icon = Icons.Rounded.LightMode,
                    title = "Additional Tip",
                    body = current.secondaryRecommendation
                )
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (showDeleteDialog && shot != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = CharcoalSurface,
            title = { Text(stringResource(R.string.detail_delete_confirm_title), color = OpticalIvory) },
            text = { Text(stringResource(R.string.detail_delete_confirm_body), color = MutedSilver) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteShot(shot!!)
                        showDeleteDialog = false
                        onBack()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = CoralWarn)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = OpticalIvory)
                }
            }
        )
    }
}

@Composable
private fun ScoreBarRow(label: String, score: Int) {
    val color = when {
        score >= 82 -> EmeraldLock
        score >= 65 -> AmberGold
        else -> CoralWarn
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = OpticalIvory)
            Text("$score / 100", style = MaterialTheme.typography.labelLarge, color = color)
        }
        Spacer(Modifier.height(5.dp))
        LinearProgressIndicator(
            progress = { (score / 100f).coerceIn(0f, 1f) },
            color = color,
            trackColor = GraphiteCard,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun InsightCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = GraphiteCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, contentDescription = null, tint = AmberGold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = OpticalIvory)
                Spacer(Modifier.height(3.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
            }
        }
    }
}
