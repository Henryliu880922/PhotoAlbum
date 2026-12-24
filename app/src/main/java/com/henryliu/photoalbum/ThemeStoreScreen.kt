package com.henryliu.photoalbum

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.henryliu.photoalbum.ui.theme.ALL_ALBUM_THEMES
import com.henryliu.photoalbum.ui.theme.AlbumThemeSpec

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeStoreScreen(
    currentThemeMode: Int,
    onApplyTheme: (Int) -> Unit,
    festivalAutoEnabled: Boolean,
    activeFestivalThemeId: Int?,
    onFestivalAutoChange: (Boolean) -> Unit,
    festivalEffectEnabled: Boolean,
    onFestivalEffectChange: (Boolean) -> Unit,
    season: Season,
    seasonEffectEnabled: Boolean,
    onSeasonEffectChange: (Boolean) -> Unit,
    effectIntensity: EffectIntensity,
    onEffectIntensityChange: (EffectIntensity) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    var previewingThemeId by remember(currentThemeMode) { mutableIntStateOf(currentThemeMode) }
    val selectedSpec = remember(previewingThemeId) {
        ALL_ALBUM_THEMES.firstOrNull { it.id == previewingThemeId } ?: ALL_ALBUM_THEMES.first()
    }
    val isCurrentlyApplied = previewingThemeId == currentThemeMode
    val pagerState = rememberPagerState(pageCount = { 2 })

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    ),
                    title = {
                        Text(
                            text = stringResource(R.string.theme_store_title),
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null
                            )
                        }
                    }
                )
            },
            bottomBar = {
                Surface(
                    tonalElevation = 3.dp,
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = { onApplyTheme(previewingThemeId) },
                            enabled = !isCurrentlyApplied,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            if (isCurrentlyApplied) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.theme_applied),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.theme_apply),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. LINE 主題詳情頁風格：雙畫面實機預覽輪播（主畫面 + 輪播相框）
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = 44.dp),
                    pageSpacing = 16.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                ) { page ->
                    if (page == 0) {
                        ThemeGridMockupCard(spec = selectedSpec)
                    } else {
                        ThemeSlideshowMockupCard(spec = selectedSpec)
                    }
                }

                // 輪播頁面指示點與畫面名稱
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val pageLabel = if (pagerState.currentPage == 0) {
                        stringResource(R.string.theme_preview_grid)
                    } else {
                        stringResource(R.string.theme_preview_slideshow)
                    }
                    repeat(2) { idx ->
                        val active = pagerState.currentPage == idx
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(if (active) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = pageLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 2. 主題名稱與風格說明卡片
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(selectedSpec.previewHeader)
                            )
                            Text(
                                text = stringResource(selectedSpec.nameRes),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = stringResource(selectedSpec.descRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 3. 所有主題橫向選擇列（像 LINE 我的主題列表）
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.section_theme),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(ALL_ALBUM_THEMES, key = { it.id }) { item ->
                            val isSelected = item.id == previewingThemeId
                            val isActive = item.id == currentThemeMode
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .width(84.dp)
                                    .clickable { previewingThemeId = item.id }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(item.previewBg)
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                ) {
                                    // 頂欄主色
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(22.dp)
                                            .background(item.previewHeader)
                                    )
                                    // 迷你相框格
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(item.previewAccent.copy(alpha = 0.8f))
                                                .border(1.dp, item.previewCardBorder, RoundedCornerShape(4.dp))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(item.previewAccent.copy(alpha = 0.45f))
                                                .border(1.dp, item.previewCardBorder, RoundedCornerShape(4.dp))
                                        )
                                    }
                                    if (isActive) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = stringResource(item.nameRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 4. 節慶主題自動切換
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.festival_auto_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(R.string.festival_auto_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val activeSpec = ALL_ALBUM_THEMES.firstOrNull { it.id == activeFestivalThemeId }
                            if (festivalAutoEnabled && activeSpec != null) {
                                Text(
                                    text = stringResource(
                                        R.string.festival_auto_active,
                                        stringResource(activeSpec.nameRes)
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Switch(
                            checked = festivalAutoEnabled,
                            onCheckedChange = onFestivalAutoChange
                        )
                    }
                }

                // 5. 節慶動態效果（輪播時疊加飄雪、煙火等動畫）
                val effectiveThemeMode =
                    activeFestivalThemeId.takeIf { festivalAutoEnabled } ?: currentThemeMode
                val hasFestivalEffect =
                    FestivalEffect.forTheme(festivalEffectEnabled, effectiveThemeMode) != null
                EffectSwitchCard(
                    title = stringResource(R.string.festival_effect_title),
                    description = stringResource(R.string.festival_effect_desc),
                    // 開了卻沒套用節慶主題時說明原因，避免以為壞掉
                    status = if (festivalEffectEnabled && !hasFestivalEffect) {
                        stringResource(R.string.festival_effect_inactive)
                    } else null,
                    checked = festivalEffectEnabled,
                    onCheckedChange = onFestivalEffectChange
                )

                // 6. 四季動態效果（不需要節慶主題）
                EffectSwitchCard(
                    title = stringResource(R.string.season_effect_title),
                    description = stringResource(R.string.season_effect_desc),
                    status = when {
                        !seasonEffectEnabled -> null
                        hasFestivalEffect -> stringResource(R.string.season_effect_overridden)
                        else -> stringResource(
                            R.string.season_effect_active,
                            stringResource(
                                when (season) {
                                    Season.SPRING -> R.string.season_spring
                                    Season.SUMMER -> R.string.season_summer
                                    Season.AUTUMN -> R.string.season_autumn
                                    Season.WINTER -> R.string.season_winter
                                }
                            )
                        )
                    },
                    checked = seasonEffectEnabled,
                    onCheckedChange = onSeasonEffectChange
                )

                // 7. 動態效果強度（節慶與四季共用）
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.effect_intensity_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.effect_intensity_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EffectIntensity.entries.forEach { intensity ->
                                FilterChip(
                                    selected = intensity == effectIntensity,
                                    onClick = { onEffectIntensityChange(intensity) },
                                    enabled = festivalEffectEnabled || seasonEffectEnabled,
                                    label = {
                                        Text(
                                            stringResource(
                                                when (intensity) {
                                                    EffectIntensity.LOW -> R.string.effect_intensity_low
                                                    EffectIntensity.MEDIUM -> R.string.effect_intensity_medium
                                                    EffectIntensity.HIGH -> R.string.effect_intensity_high
                                                }
                                            )
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EffectSwitchCard(
    title: String,
    description: String,
    status: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (status != null) {
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun ThemeGridMockupCard(spec: AlbumThemeSpec) {
    val headerTextColor = if (spec.id in listOf(0, 1)) Color(0xFF1C1B1F) else Color.White
    Surface(
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxSize()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(spec.previewBg)
        ) {
            // 模擬 TopAppBar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(spec.previewHeader)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.labelLarge,
                    color = headerTextColor,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = headerTextColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        tint = headerTextColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            // 模擬 3x3 相簿網格與相框邊框
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(3) { rowIdx ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        repeat(3) { colIdx ->
                            val shade = 0.35f + ((rowIdx * 3 + colIdx) % 4) * 0.14f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(spec.previewAccent.copy(alpha = shade))
                                    .border(2.dp, spec.previewCardBorder, RoundedCornerShape(6.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSlideshowMockupCard(spec: AlbumThemeSpec) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxSize()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .border(4.dp, spec.previewHeader.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
                .padding(14.dp)
        ) {
            // 模擬中央風景照片畫布
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                spec.previewHeader,
                                spec.previewAccent,
                                spec.previewBg
                            )
                        )
                    )
                    .border(2.dp, spec.previewCardBorder, RoundedCornerShape(10.dp))
            )
            // 模擬左上時鐘徽章
            Surface(
                color = spec.previewHeader.copy(alpha = 0.85f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                Text(
                    text = "2026/11/29 15:55",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            // 模擬右上電量徽章
            Surface(
                color = spec.previewHeader.copy(alpha = 0.85f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Text(
                    text = "⚡ 98%",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            // 模擬底部播放狀態膠囊
            Surface(
                color = spec.previewHeader.copy(alpha = 0.85f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Text(
                    text = "▶ 1 / 24",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}
