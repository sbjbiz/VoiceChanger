package com.sbjbiz.voicechanger.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sbjbiz.voicechanger.R

/** Black, one grey ramp, white for what is on or chosen. */
object Ink {
    val Page = Color(0xFF000000)
    val Card = Color(0xFF111111)
    val Tile = Color(0xFF0D0D0D)
    val Raised = Color(0xFF1A1A1A)
    val Text = Color(0xFFF2F2F2)
    val Second = Color(0xFFA3A3A3)
    val Muted = Color(0xFF8A8A8A)
    val Dim = Color(0xFF5C5C5C)
    val Off = Color(0xFF3A3A3A)
    val Line = Color(0x14FFFFFF)
    val Edge = Color(0x1AFFFFFF)
    val Edge2 = Color(0x2EFFFFFF)
}

private fun inter(weight: FontWeight) = Font(
    R.font.inter,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val Inter = FontFamily(inter(FontWeight.Normal), inter(FontWeight.Medium), inter(FontWeight.SemiBold))

@Composable
fun VoiceTheme(content: @Composable () -> Unit) {
    val base = TextStyle(fontFamily = Inter, color = Ink.Text)
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Ink.Page,
            surface = Ink.Page,
            onBackground = Ink.Text,
            onSurface = Ink.Text,
            primary = Ink.Text,
            onPrimary = Ink.Page,
        ),
        typography = Typography(
            bodyLarge = base.copy(fontSize = 15.sp, lineHeight = 21.sp),
            bodyMedium = base.copy(fontSize = 14.sp, lineHeight = 20.sp),
            bodySmall = base.copy(fontSize = 13.sp, lineHeight = 18.sp),
            labelLarge = base.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
            titleLarge = base.copy(fontSize = 24.sp, fontWeight = FontWeight.Medium),
        ),
        content = content,
    )
}
