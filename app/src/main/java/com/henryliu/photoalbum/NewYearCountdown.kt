package com.henryliu.photoalbum

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.henryliu.photoalbum.ui.theme.LocalAlbumVisuals
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import java.util.Locale

/** 跨年夜的倒數與零點祝賀；year 一律是「新的那一年」。 */
sealed interface NewYearMoment {
    data class Countdown(val year: Int, val secondsLeft: Long) : NewYearMoment {
        /** 最後 10 秒改用畫面中央的大數字。 */
        val isFinalSeconds: Boolean get() = secondsLeft <= 10

        val clockText: String
            get() = String.format(
                Locale.ROOT, "%02d:%02d:%02d",
                secondsLeft / 3600, secondsLeft / 60 % 60, secondsLeft % 60
            )
    }

    data class Celebrate(val year: Int) : NewYearMoment
}

private const val COUNTDOWN_START_HOUR = 18
private const val CELEBRATE_MINUTES = 30

/** 12/31 18:00 起倒數，1/1 00:00～00:30 顯示新年快樂，其他時間為 null。 */
fun newYearMomentAt(now: LocalDateTime): NewYearMoment? = when {
    now.monthValue == 12 && now.dayOfMonth == 31 && now.hour >= COUNTDOWN_START_HOUR -> {
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay()
        // 不足一秒進位，倒數才會剛好在零點結束，不會先出現 0
        NewYearMoment.Countdown(midnight.year, (Duration.between(now, midnight).toMillis() + 999) / 1000)
    }
    now.monthValue == 1 && now.dayOfMonth == 1 && now.hour == 0 && now.minute < CELEBRATE_MINUTES ->
        NewYearMoment.Celebrate(now.year)
    else -> null
}

@Composable
fun rememberNewYearMoment(): State<NewYearMoment?> =
    produceState(initialValue = newYearMomentAt(LocalDateTime.now())) {
        while (true) {
            val now = LocalDateTime.now()
            value = newYearMomentAt(now)
            // 倒數期間對齊整秒更新，平常 30 秒檢查一次就好
            delay(if (value == null) 30_000L else 1_000L - now.nano / 1_000_000L)
        }
    }

/** 疊在煙火上的倒數與祝賀文字；只負責顯示，不攔截觸控。 */
@Composable
fun NewYearOverlay(moment: NewYearMoment, modifier: Modifier = Modifier) {
    val visuals = LocalAlbumVisuals.current
    Box(modifier.fillMaxSize()) {
        when (moment) {
            is NewYearMoment.Countdown -> if (moment.isFinalSeconds) {
                CelebrationText(moment.secondsLeft.toString(), maxFontSizeSp = 140, Modifier.align(Alignment.Center))
            } else {
                Surface(
                    color = visuals.overlayBadgeBg,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        // 避開上方的時鐘與電量徽章
                        .padding(top = 64.dp, start = 16.dp, end = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.new_year_countdown, moment.year, moment.clockText),
                        color = visuals.overlayBadgeText,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            is NewYearMoment.Celebrate -> CelebrationText(
                stringResource(R.string.new_year_greeting, moment.year),
                maxFontSizeSp = 72,
                Modifier.align(Alignment.Center).padding(horizontal = 24.dp)
            )
        }
    }
}

@Composable
private fun CelebrationText(text: String, maxFontSizeSp: Int, modifier: Modifier) {
    Text(
        text = text,
        color = Color(0xFFFFE3A3),
        textAlign = TextAlign.Center,
        // 依畫面寬度自動縮放，手機直放時祝賀文字也能維持一行
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = maxFontSizeSp.sp),
        // 陰影讓文字在偏亮的照片上也看得清楚
        style = MaterialTheme.typography.displayLarge.copy(
            lineHeight = 1.2.em,
            fontWeight = FontWeight.Bold,
            shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 4f), blurRadius = 24f)
        ),
        modifier = modifier
    )
}
