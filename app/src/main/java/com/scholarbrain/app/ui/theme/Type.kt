package com.scholarbrain.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Modern Editorial Mobile Typography: tight-tracked crisp display headers & airy readable body.
 */
private val ScholarFont = FontFamily.SansSerif

object ScholarType {
    val Display = TextStyle(
        fontFamily = ScholarFont,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp
    )
    val NavTitle = TextStyle(
        fontFamily = ScholarFont,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.35).sp
    )
    val Heading2 = TextStyle(
        fontFamily = ScholarFont,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.25).sp
    )
    val CardTitle = TextStyle(
        fontFamily = ScholarFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.15).sp
    )
    val Body = TextStyle(
        fontFamily = ScholarFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp
    )
    val CaptionBold = TextStyle(
        fontFamily = ScholarFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp
    )
    val Caption = TextStyle(
        fontFamily = ScholarFont,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )
    val FinePrint = TextStyle(
        fontFamily = ScholarFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp
    )
    val NavLabel = TextStyle(
        fontFamily = ScholarFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.5.sp,
        lineHeight = 13.sp
    )
    val Code = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    )
}

val ScholarTypography = Typography(
    displaySmall = ScholarType.Display,
    headlineSmall = ScholarType.Heading2,
    titleLarge = ScholarType.NavTitle,
    titleMedium = ScholarType.CardTitle,
    titleSmall = ScholarType.CaptionBold,
    bodyLarge = ScholarType.Body,
    bodyMedium = ScholarType.Body,
    bodySmall = ScholarType.Caption,
    labelLarge = ScholarType.CaptionBold,
    labelMedium = ScholarType.Caption,
    labelSmall = ScholarType.FinePrint
)
