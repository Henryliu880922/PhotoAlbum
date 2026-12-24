package com.henryliu.photoalbum.ui.theme

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.henryliu.photoalbum.R

data class AlbumThemeSpec(
    val id: Int,
    @StringRes val nameRes: Int,
    @StringRes val descRes: Int,
    val previewHeader: Color,
    val previewBg: Color,
    val previewAccent: Color,
    val previewCardBorder: Color
)

val ALL_ALBUM_THEMES = listOf(
    AlbumThemeSpec(
        id = 0,
        nameRes = R.string.theme_system,
        descRes = R.string.theme_desc_system,
        previewHeader = Color(0xFF5E6AD2),
        previewBg = Color(0xFFEEF1F8),
        previewAccent = Color(0xFF5E6AD2),
        previewCardBorder = Color(0xFFD0D7EA)
    ),
    AlbumThemeSpec(
        id = 1,
        nameRes = R.string.theme_light,
        descRes = R.string.theme_desc_light,
        previewHeader = Color(0xFF6650A4),
        previewBg = Color(0xFFFFFBFE),
        previewAccent = Color(0xFF6650A4),
        previewCardBorder = Color(0xFFE6E0E9)
    ),
    AlbumThemeSpec(
        id = 2,
        nameRes = R.string.theme_dark,
        descRes = R.string.theme_desc_dark,
        previewHeader = Color(0xFF2B2930),
        previewBg = Color(0xFF141218),
        previewAccent = Color(0xFFD0BCFF),
        previewCardBorder = Color(0xFF49454F)
    ),
    AlbumThemeSpec(
        id = 3,
        nameRes = R.string.theme_warm_wood,
        descRes = R.string.theme_desc_warm_wood,
        previewHeader = Color(0xFF7A4922),
        previewBg = Color(0xFFF7EFE4),
        previewAccent = Color(0xFF9C6234),
        previewCardBorder = Color(0xFFFFFBF5)
    ),
    AlbumThemeSpec(
        id = 4,
        nameRes = R.string.theme_nordic_blue,
        descRes = R.string.theme_desc_nordic_blue,
        previewHeader = Color(0xFF3E5C6E),
        previewBg = Color(0xFFEFF4F7),
        previewAccent = Color(0xFF52798F),
        previewCardBorder = Color(0xFFC5D5DF)
    ),
    AlbumThemeSpec(
        id = 5,
        nameRes = R.string.theme_vintage_film,
        descRes = R.string.theme_desc_vintage_film,
        previewHeader = Color(0xFF5C341B),
        previewBg = Color(0xFFF3E8D2),
        previewAccent = Color(0xFF8C4A27),
        previewCardBorder = Color(0xFFFFFCF5)
    ),
    AlbumThemeSpec(
        id = 6,
        nameRes = R.string.theme_oled_black,
        descRes = R.string.theme_desc_oled_black,
        previewHeader = Color(0xFF121212),
        previewBg = Color(0xFF000000),
        previewAccent = Color(0xFF82B1FF),
        previewCardBorder = Color(0xFF262626)
    ),
    // 以下為節慶主題（可手動套用；開啟「節慶主題自動切換」時會在節慶期間自動換上）
    AlbumThemeSpec(
        id = 7,
        nameRes = R.string.theme_christmas,
        descRes = R.string.theme_desc_christmas,
        previewHeader = Color(0xFF1E5631),
        previewBg = Color(0xFFFBF7EF),
        previewAccent = Color(0xFFB3261E),
        previewCardBorder = Color(0xFFE8C872)
    ),
    AlbumThemeSpec(
        id = 8,
        nameRes = R.string.theme_lunar_new_year,
        descRes = R.string.theme_desc_lunar_new_year,
        previewHeader = Color(0xFFB71C1C),
        previewBg = Color(0xFFFFF8EC),
        previewAccent = Color(0xFFD4A017),
        previewCardBorder = Color(0xFFF2C94C)
    ),
    AlbumThemeSpec(
        id = 9,
        nameRes = R.string.theme_mid_autumn,
        descRes = R.string.theme_desc_mid_autumn,
        previewHeader = Color(0xFF1A2440),
        previewBg = Color(0xFF0E1424),
        previewAccent = Color(0xFFF5C451),
        previewCardBorder = Color(0xFF3A4A70)
    ),
    AlbumThemeSpec(
        id = 10,
        nameRes = R.string.theme_halloween,
        descRes = R.string.theme_desc_halloween,
        previewHeader = Color(0xFF2A1338),
        previewBg = Color(0xFF120A18),
        previewAccent = Color(0xFFFF8A1F),
        previewCardBorder = Color(0xFF4A2A5C)
    ),
    AlbumThemeSpec(
        id = 11,
        nameRes = R.string.theme_new_year,
        descRes = R.string.theme_desc_new_year,
        previewHeader = Color(0xFF241B4D),
        previewBg = Color(0xFF0B0918),
        previewAccent = Color(0xFFFF6FA5),
        previewCardBorder = Color(0xFFE6BE6A)
    )
)

data class AlbumThemeVisuals(
    val topBarContainer: Color,
    val topBarContent: Color,
    val topBarBtnBg: Color = Color.Transparent,
    val topBarBtnBorder: Color = Color.Transparent,
    val topBarBtnAccent: Color = Color.Unspecified,
    val topBarBtnCornerRadius: Dp = 20.dp,
    val topBarBtnStyleId: Int = 0, // 0:預設無框, 1:暖木雙層圓角木牌, 2:莫蘭迪霧藍膠囊, 3:復古底片齒孔框, 4:純黑劇院霓虹外框
    val screenGradientTop: Color,
    val screenGradientBottom: Color,
    val photoCornerRadius: Dp = 0.dp,
    val photoBorderWidth: Dp = 0.dp,
    val photoBorderColor: Color = Color.Transparent,
    val gridSpacing: Dp = 2.dp,
    val overlayBadgeBg: Color = Color.Black.copy(alpha = 0.5f),
    val overlayBadgeBorder: Color = Color.Transparent,
    val overlayBadgeText: Color = Color.White.copy(alpha = 0.92f),
    val slideshowFrameBorderColor: Color = Color.Transparent,
    val slideshowFrameBorderWidth: Dp = 0.dp
)

val LocalAlbumVisuals = staticCompositionLocalOf {
    AlbumThemeVisuals(
        topBarContainer = Color.Unspecified,
        topBarContent = Color.Unspecified,
        screenGradientTop = Color.Unspecified,
        screenGradientBottom = Color.Unspecified
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = Purple80,
    secondary = PurpleGrey80,
    tertiary = Pink80
)

private val LightColorScheme = lightColorScheme(
    primary = Purple40,
    secondary = PurpleGrey40,
    tertiary = Pink40
)

private val WarmWoodColorScheme = lightColorScheme(
    primary = Color(0xFF7A4922),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEED3B6),
    onPrimaryContainer = Color(0xFF2E1604),
    secondary = Color(0xFF6E5742),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6DEC8),
    onSecondaryContainer = Color(0xFF26180B),
    tertiary = Color(0xFF5A633A),
    background = Color(0xFFF7EFE4),
    onBackground = Color(0xFF231911),
    surface = Color(0xFFF7EFE4),
    onSurface = Color(0xFF231911),
    surfaceVariant = Color(0xFFEADBC8),
    onSurfaceVariant = Color(0xFF4E4235),
    surfaceContainer = Color(0xFFF0E4D4),
    surfaceContainerLow = Color(0xFFF5ECE0),
    surfaceContainerHigh = Color(0xFFE7D8C5)
)

private val NordicBlueColorScheme = lightColorScheme(
    primary = Color(0xFF3E5C6E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE2EE),
    onPrimaryContainer = Color(0xFF071D2A),
    secondary = Color(0xFF51616B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5E5EF),
    onSecondaryContainer = Color(0xFF0F1D26),
    tertiary = Color(0xFF665877),
    background = Color(0xFFEFF4F7),
    onBackground = Color(0xFF161C20),
    surface = Color(0xFFEFF4F7),
    onSurface = Color(0xFF161C20),
    surfaceVariant = Color(0xFFD9E2E8),
    onSurfaceVariant = Color(0xFF40484D),
    surfaceContainer = Color(0xFFE4ECF1),
    surfaceContainerLow = Color(0xFFEBF1F5),
    surfaceContainerHigh = Color(0xFFDCE5EB)
)

private val VintageFilmColorScheme = lightColorScheme(
    primary = Color(0xFF6D4023),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF9D7BE),
    onPrimaryContainer = Color(0xFF291102),
    secondary = Color(0xFF695849),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF2DBC7),
    onSecondaryContainer = Color(0xFF23170B),
    tertiary = Color(0xFF883929),
    background = Color(0xFFF3E8D2),
    onBackground = Color(0xFF221B12),
    surface = Color(0xFFF3E8D2),
    onSurface = Color(0xFF221B12),
    surfaceVariant = Color(0xFFE4D6BC),
    onSurfaceVariant = Color(0xFF4A4235),
    surfaceContainer = Color(0xFFEBDEC5),
    surfaceContainerLow = Color(0xFFF0E4CE),
    surfaceContainerHigh = Color(0xFFE3D4B9)
)

private val OledBlackColorScheme = darkColorScheme(
    primary = Color(0xFF82B1FF),
    onPrimary = Color(0xFF002F6C),
    primaryContainer = Color(0xFF004494),
    onPrimaryContainer = Color(0xFFD8E2FF),
    secondary = Color(0xFFB0BEC5),
    onSecondary = Color(0xFF1C313A),
    secondaryContainer = Color(0xFF263238),
    onSecondaryContainer = Color(0xFFCFD8DC),
    tertiary = Color(0xFFFFD180),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F5),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF141414),
    onSurfaceVariant = Color(0xFFB0B0B0),
    surfaceContainer = Color(0xFF0A0A0A),
    surfaceContainerLow = Color(0xFF050505),
    surfaceContainerHigh = Color(0xFF141414)
)

private val ChristmasColorScheme = lightColorScheme(
    primary = Color(0xFF1E5631),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC8E6C9),
    onPrimaryContainer = Color(0xFF002110),
    secondary = Color(0xFFB3261E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDAD5),
    onSecondaryContainer = Color(0xFF410002),
    tertiary = Color(0xFF8A6A00),
    background = Color(0xFFFBF7EF),
    onBackground = Color(0xFF1C1B17),
    surface = Color(0xFFFBF7EF),
    onSurface = Color(0xFF1C1B17),
    surfaceVariant = Color(0xFFE9E3D5),
    onSurfaceVariant = Color(0xFF4A463C),
    surfaceContainer = Color(0xFFF3EEE2),
    surfaceContainerLow = Color(0xFFF8F3E9),
    surfaceContainerHigh = Color(0xFFEDE7DA)
)

private val LunarNewYearColorScheme = lightColorScheme(
    primary = Color(0xFFB71C1C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDAD4),
    onPrimaryContainer = Color(0xFF410001),
    secondary = Color(0xFF8D6E00),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFE08A),
    onSecondaryContainer = Color(0xFF2B2000),
    tertiary = Color(0xFF7D5260),
    background = Color(0xFFFFF8EC),
    onBackground = Color(0xFF221A14),
    surface = Color(0xFFFFF8EC),
    onSurface = Color(0xFF221A14),
    surfaceVariant = Color(0xFFF2E1CC),
    onSurfaceVariant = Color(0xFF52443A),
    surfaceContainer = Color(0xFFF9EBD8),
    surfaceContainerLow = Color(0xFFFCF2E3),
    surfaceContainerHigh = Color(0xFFF3E3CF)
)

private val MidAutumnColorScheme = darkColorScheme(
    primary = Color(0xFFF5C451),
    onPrimary = Color(0xFF3F2E00),
    primaryContainer = Color(0xFF5B4300),
    onPrimaryContainer = Color(0xFFFFDF9E),
    secondary = Color(0xFFB7C4E8),
    onSecondary = Color(0xFF21304F),
    secondaryContainer = Color(0xFF2A3A5C),
    onSecondaryContainer = Color(0xFFD9E2FF),
    tertiary = Color(0xFFFFB59A),
    background = Color(0xFF0E1424),
    onBackground = Color(0xFFE4E6F0),
    surface = Color(0xFF0E1424),
    onSurface = Color(0xFFE4E6F0),
    surfaceVariant = Color(0xFF242E48),
    onSurfaceVariant = Color(0xFFC3C8D8),
    surfaceContainer = Color(0xFF161E33),
    surfaceContainerLow = Color(0xFF121A2C),
    surfaceContainerHigh = Color(0xFF1E2740)
)

private val HalloweenColorScheme = darkColorScheme(
    primary = Color(0xFFFF9E42),
    onPrimary = Color(0xFF4A2300),
    primaryContainer = Color(0xFF6B3500),
    onPrimaryContainer = Color(0xFFFFDCC2),
    secondary = Color(0xFFD6B4F0),
    onSecondary = Color(0xFF3A1D50),
    secondaryContainer = Color(0xFF4A2A5C),
    onSecondaryContainer = Color(0xFFF0DBFF),
    tertiary = Color(0xFFA5D66B),
    background = Color(0xFF120A18),
    onBackground = Color(0xFFEDE0F0),
    surface = Color(0xFF120A18),
    onSurface = Color(0xFFEDE0F0),
    surfaceVariant = Color(0xFF2B1F33),
    onSurfaceVariant = Color(0xFFCFC0D6),
    surfaceContainer = Color(0xFF1B1122),
    surfaceContainerLow = Color(0xFF160E1C),
    surfaceContainerHigh = Color(0xFF24192C)
)

private val NewYearColorScheme = darkColorScheme(
    primary = Color(0xFFFFD98A),
    onPrimary = Color(0xFF402D00),
    primaryContainer = Color(0xFF5C4300),
    onPrimaryContainer = Color(0xFFFFE9BD),
    secondary = Color(0xFFFF9CC0),
    onSecondary = Color(0xFF5A1133),
    secondaryContainer = Color(0xFF3A2C73),
    onSecondaryContainer = Color(0xFFE6DEFF),
    tertiary = Color(0xFF7FD6FF),
    background = Color(0xFF0B0918),
    onBackground = Color(0xFFE9E5F5),
    surface = Color(0xFF0B0918),
    onSurface = Color(0xFFE9E5F5),
    surfaceVariant = Color(0xFF29234A),
    onSurfaceVariant = Color(0xFFCAC3E0),
    surfaceContainer = Color(0xFF17132B),
    surfaceContainerLow = Color(0xFF120F23),
    surfaceContainerHigh = Color(0xFF201A3B)
)

@Composable
fun PhotoAlbumTheme(
    themeMode: Int = 0,
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when (themeMode) {
        1 -> if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicLightColorScheme(context)
        } else LightColorScheme
        2 -> if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicDarkColorScheme(context)
        } else DarkColorScheme
        3 -> WarmWoodColorScheme
        4 -> NordicBlueColorScheme
        5 -> VintageFilmColorScheme
        6 -> OledBlackColorScheme
        7 -> ChristmasColorScheme
        8 -> LunarNewYearColorScheme
        9 -> MidAutumnColorScheme
        10 -> HalloweenColorScheme
        11 -> NewYearColorScheme
        else -> if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else if (darkTheme) DarkColorScheme else LightColorScheme
    }

    val visuals = when (themeMode) {
        3 -> AlbumThemeVisuals(
            topBarContainer = Color(0xFF7A4922),
            topBarContent = Color(0xFFFFF8EE),
            topBarBtnBg = Color(0xFF5C3314),
            topBarBtnBorder = Color(0xFFE5C49F),
            topBarBtnAccent = Color(0xFFFFD180),
            topBarBtnCornerRadius = 11.dp,
            topBarBtnStyleId = 1,
            screenGradientTop = Color(0xFFF7EFE4),
            screenGradientBottom = Color(0xFFECDEC9),
            photoCornerRadius = 8.dp,
            photoBorderWidth = 3.dp,
            photoBorderColor = Color(0xFFFFFBF5),
            gridSpacing = 6.dp,
            overlayBadgeBg = Color(0xFF4A2A10).copy(alpha = 0.78f),
            overlayBadgeBorder = Color(0xFFE5C49F),
            overlayBadgeText = Color(0xFFFFF7EC),
            slideshowFrameBorderColor = Color(0xFF7A4922).copy(alpha = 0.55f),
            slideshowFrameBorderWidth = 6.dp
        )
        4 -> AlbumThemeVisuals(
            topBarContainer = Color(0xFF3E5C6E),
            topBarContent = Color(0xFFF2F8FC),
            topBarBtnBg = Color(0xFF2B4352),
            topBarBtnBorder = Color(0xFF9AC0D4),
            topBarBtnAccent = Color(0xFFB3E5FC),
            topBarBtnCornerRadius = 18.dp,
            topBarBtnStyleId = 2,
            screenGradientTop = Color(0xFFEFF4F7),
            screenGradientBottom = Color(0xFFDFE9EF),
            photoCornerRadius = 8.dp,
            photoBorderWidth = 1.5.dp,
            photoBorderColor = Color(0xFFC5D5DF),
            gridSpacing = 5.dp,
            overlayBadgeBg = Color(0xFF233845).copy(alpha = 0.78f),
            overlayBadgeBorder = Color(0xFFA7C4D4),
            overlayBadgeText = Color(0xFFF2F8FC),
            slideshowFrameBorderColor = Color(0xFF3E5C6E).copy(alpha = 0.45f),
            slideshowFrameBorderWidth = 4.dp
        )
        5 -> AlbumThemeVisuals(
            topBarContainer = Color(0xFF5C341B),
            topBarContent = Color(0xFFFFF3E2),
            topBarBtnBg = Color(0xFF3B1F0E),
            topBarBtnBorder = Color(0xFFE8B97E),
            topBarBtnAccent = Color(0xFFFFCC80),
            topBarBtnCornerRadius = 6.dp,
            topBarBtnStyleId = 3,
            screenGradientTop = Color(0xFFF3E8D2),
            screenGradientBottom = Color(0xFFE4D3B3),
            photoCornerRadius = 4.dp,
            photoBorderWidth = 3.5.dp,
            photoBorderColor = Color(0xFFFFFCF5),
            gridSpacing = 6.dp,
            overlayBadgeBg = Color(0xFF3A200E).copy(alpha = 0.82f),
            overlayBadgeBorder = Color(0xFFE2B887),
            overlayBadgeText = Color(0xFFFFE7C7),
            slideshowFrameBorderColor = Color(0xFFD9C39E).copy(alpha = 0.45f),
            slideshowFrameBorderWidth = 6.dp
        )
        6 -> AlbumThemeVisuals(
            topBarContainer = Color(0xFF000000),
            topBarContent = Color(0xFFE3F2FD),
            topBarBtnBg = Color(0xFF10151C),
            topBarBtnBorder = Color(0xFF448AFF),
            topBarBtnAccent = Color(0xFF82B1FF),
            topBarBtnCornerRadius = 14.dp,
            topBarBtnStyleId = 4,
            screenGradientTop = Color(0xFF000000),
            screenGradientBottom = Color(0xFF000000),
            photoCornerRadius = 0.dp,
            photoBorderWidth = 0.dp,
            photoBorderColor = Color.Transparent,
            gridSpacing = 2.dp,
            overlayBadgeBg = Color(0xFF101216).copy(alpha = 0.72f),
            overlayBadgeBorder = Color(0xFF2B313A),
            overlayBadgeText = Color(0xFFE3F2FD),
            slideshowFrameBorderColor = Color.Transparent,
            slideshowFrameBorderWidth = 0.dp
        )
        // 聖誕節慶：松綠頂欄、金色木牌按鈕、聖誕紅相框
        7 -> AlbumThemeVisuals(
            topBarContainer = Color(0xFF1E5631),
            topBarContent = Color(0xFFFFF8E7),
            topBarBtnBg = Color(0xFF143F23),
            topBarBtnBorder = Color(0xFFE8C872),
            topBarBtnAccent = Color(0xFFFFD54F),
            topBarBtnCornerRadius = 11.dp,
            topBarBtnStyleId = 1,
            screenGradientTop = Color(0xFFFBF7EF),
            screenGradientBottom = Color(0xFFF1E6D3),
            photoCornerRadius = 8.dp,
            photoBorderWidth = 3.dp,
            photoBorderColor = Color(0xFFFFFBF2),
            gridSpacing = 6.dp,
            overlayBadgeBg = Color(0xFF143F23).copy(alpha = 0.8f),
            overlayBadgeBorder = Color(0xFFE8C872),
            overlayBadgeText = Color(0xFFFFF8E7),
            slideshowFrameBorderColor = Color(0xFFB3261E).copy(alpha = 0.55f),
            slideshowFrameBorderWidth = 6.dp
        )
        // 新春紅金：朱紅頂欄、金邊木牌按鈕、金色相框邊
        8 -> AlbumThemeVisuals(
            topBarContainer = Color(0xFFB71C1C),
            topBarContent = Color(0xFFFFF3D6),
            topBarBtnBg = Color(0xFF8E1010),
            topBarBtnBorder = Color(0xFFF2C94C),
            topBarBtnAccent = Color(0xFFFFD54F),
            topBarBtnCornerRadius = 10.dp,
            topBarBtnStyleId = 1,
            screenGradientTop = Color(0xFFFFF8EC),
            screenGradientBottom = Color(0xFFF8E6C8),
            photoCornerRadius = 6.dp,
            photoBorderWidth = 3.dp,
            photoBorderColor = Color(0xFFF2C94C),
            gridSpacing = 6.dp,
            overlayBadgeBg = Color(0xFF7F0E0E).copy(alpha = 0.82f),
            overlayBadgeBorder = Color(0xFFF2C94C),
            overlayBadgeText = Color(0xFFFFF3D6),
            slideshowFrameBorderColor = Color(0xFFD4A017).copy(alpha = 0.6f),
            slideshowFrameBorderWidth = 6.dp
        )
        // 中秋月夜：夜空藍底、月光金膠囊按鈕
        9 -> AlbumThemeVisuals(
            topBarContainer = Color(0xFF1A2440),
            topBarContent = Color(0xFFFFF3D0),
            topBarBtnBg = Color(0xFF111A30),
            topBarBtnBorder = Color(0xFFF5C451),
            topBarBtnAccent = Color(0xFFFFE082),
            topBarBtnCornerRadius = 18.dp,
            topBarBtnStyleId = 2,
            screenGradientTop = Color(0xFF0E1424),
            screenGradientBottom = Color(0xFF1A2440),
            photoCornerRadius = 10.dp,
            photoBorderWidth = 1.5.dp,
            photoBorderColor = Color(0xFF3A4A70),
            gridSpacing = 5.dp,
            overlayBadgeBg = Color(0xFF0B1120).copy(alpha = 0.8f),
            overlayBadgeBorder = Color(0xFF8C7A3E),
            overlayBadgeText = Color(0xFFFFF3D0),
            slideshowFrameBorderColor = Color(0xFFF5C451).copy(alpha = 0.35f),
            slideshowFrameBorderWidth = 4.dp
        )
        // 萬聖夜：深紫頂欄、南瓜橘霓虹外框按鈕
        10 -> AlbumThemeVisuals(
            topBarContainer = Color(0xFF2A1338),
            topBarContent = Color(0xFFFFE8D1),
            topBarBtnBg = Color(0xFF1A0B24),
            topBarBtnBorder = Color(0xFFFF8A1F),
            topBarBtnAccent = Color(0xFFFFB74D),
            topBarBtnCornerRadius = 14.dp,
            topBarBtnStyleId = 4,
            screenGradientTop = Color(0xFF120A18),
            screenGradientBottom = Color(0xFF221030),
            photoCornerRadius = 6.dp,
            photoBorderWidth = 1.5.dp,
            photoBorderColor = Color(0xFF4A2A5C),
            gridSpacing = 2.dp,
            overlayBadgeBg = Color(0xFF1A0B24).copy(alpha = 0.8f),
            overlayBadgeBorder = Color(0xFFFF8A1F),
            overlayBadgeText = Color(0xFFFFE8D1),
            slideshowFrameBorderColor = Color(0xFFFF8A1F).copy(alpha = 0.4f),
            slideshowFrameBorderWidth = 4.dp
        )
        // 跨年煙火：靛紫夜空、香檳金外框按鈕、煙火粉相框邊
        11 -> AlbumThemeVisuals(
            topBarContainer = Color(0xFF241B4D),
            topBarContent = Color(0xFFFFF1D6),
            topBarBtnBg = Color(0xFF151030),
            topBarBtnBorder = Color(0xFFE6BE6A),
            topBarBtnAccent = Color(0xFFFFD98A),
            topBarBtnCornerRadius = 14.dp,
            topBarBtnStyleId = 4,
            screenGradientTop = Color(0xFF0B0918),
            screenGradientBottom = Color(0xFF241B4D),
            photoCornerRadius = 8.dp,
            photoBorderWidth = 1.5.dp,
            photoBorderColor = Color(0xFFE6BE6A),
            gridSpacing = 4.dp,
            overlayBadgeBg = Color(0xFF120D2B).copy(alpha = 0.8f),
            overlayBadgeBorder = Color(0xFFE6BE6A),
            overlayBadgeText = Color(0xFFFFF1D6),
            slideshowFrameBorderColor = Color(0xFFFF6FA5).copy(alpha = 0.4f),
            slideshowFrameBorderWidth = 4.dp
        )
        else -> AlbumThemeVisuals(
            topBarContainer = colorScheme.surface,
            topBarContent = colorScheme.onSurface,
            topBarBtnBg = Color.Transparent,
            topBarBtnBorder = Color.Transparent,
            topBarBtnAccent = colorScheme.primary,
            topBarBtnCornerRadius = 20.dp,
            topBarBtnStyleId = 0,
            screenGradientTop = colorScheme.background,
            screenGradientBottom = colorScheme.background
        )
    }

    CompositionLocalProvider(LocalAlbumVisuals provides visuals) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
