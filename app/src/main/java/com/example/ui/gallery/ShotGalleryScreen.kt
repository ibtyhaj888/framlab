package com.example.ui.gallery

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.ShotRecord
import com.example.ui.CameraStudioViewModel
import com.example.ui.camera.AnalyzingScrim
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldContainer
import com.example.ui.theme.CoralWarn
import com.example.ui.theme.EmeraldLock
import com.example.ui.theme.GlassPill
import com.example.ui.theme.GraphiteCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.Obsidian
import com.example.ui.theme.OpticalIvory

private enum class ShotFilter(val label: String) {
    ALL("All"),
    GREAT("80+"),
    CAPTURED("Captured"),
    IMPORTED("Imported")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShotGalleryScreen(
    viewModel: CameraStudioViewModel,
    onBack: () -> Unit,
    onOpenShot: (Long) -> Unit
) {
    val shots by viewModel.shots.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var activeFilter by remember { mutableStateOf(ShotFilter.ALL) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importAndAnalyzePhoto(uri, navigateToDetail = true)
        }
    }

    val filteredShots = remember(shots, activeFilter) {
        when (activeFilter) {
            ShotFilter.ALL -> shots
            ShotFilter.GREAT -> shots.filter { it.totalScore >= 80 }
            ShotFilter.CAPTURED -> shots.filter { it.sourceType == "CAPTURED" }
            ShotFilter.IMPORTED -> shots.filter { it.sourceType == "IMPORTED" }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Obsidian)) {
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
                        IconButton(onClick = onBack, modifier = Modifier.testTag("gallery_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.gallery_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${shots.size} analyzed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedSilver
                            )
                        }
                    }
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        pickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    containerColor = AmberGold,
                    contentColor = Obsidian,
                    modifier = Modifier.testTag("gallery_import_fab")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = stringResource(R.string.cd_pick_photo)
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (shots.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShotFilter.entries.forEach { filter ->
                            val selected = activeFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { activeFilter = filter },
                                label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AmberGoldContainer,
                                    selectedLabelColor = AmberGold
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = HairlineBorder,
                                    selectedBorderColor = AmberGold
                                ),
                                modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filteredShots.isEmpty()) {
                    EmptyGalleryState(
                        isFilterEmpty = shots.isNotEmpty(),
                        onPickPhoto = {
                            pickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredShots, key = { it.id }) { shot ->
                            ShotCard(shot = shot, onClick = { onOpenShot(shot.id) })
                        }
                    }
                }
            }
        }

        if (uiState.isAnalyzingImport) {
            AnalyzingScrim()
        }
    }
}

@Composable
private fun ShotCard(shot: ShotRecord, onClick: () -> Unit) {
    val scoreColor = when {
        shot.totalScore >= 82 -> EmeraldLock
        shot.totalScore >= 65 -> AmberGold
        else -> CoralWarn
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = GraphiteCard,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shot_card_${shot.id}")
    ) {
        Box(modifier = Modifier.aspectRatio(0.82f)) {
            AsyncImage(
                model = shot.uriString,
                contentDescription = "${shot.focalLabel} shot scored ${shot.totalScore}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Obsidian.copy(alpha = 0.92f)))
                    )
            )

            // Score badge top-right
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = GlassPill,
                border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Text(
                    text = "${shot.totalScore}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scoreColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Bottom meta
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(10.dp)
            ) {
                Text(
                    text = shot.focalLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = OpticalIvory,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = shot.lightingStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberGold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun EmptyGalleryState(
    isFilterEmpty: Boolean,
    onPickPhoto: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_gallery_empty_1798032953775),
            contentDescription = "Empty gallery frames illustration",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(20.dp))
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = if (isFilterEmpty) "No matching shots" else stringResource(R.string.gallery_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            color = OpticalIvory
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (isFilterEmpty) "Try switching filters or analyze a new photo."
            else stringResource(R.string.gallery_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MutedSilver,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onPickPhoto,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = Obsidian),
            modifier = Modifier.height(50.dp).testTag("empty_import_photo_button")
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.gallery_import_button), style = MaterialTheme.typography.titleSmall)
        }
    }
}
