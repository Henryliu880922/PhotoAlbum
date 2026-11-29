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
