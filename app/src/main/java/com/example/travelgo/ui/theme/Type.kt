package com.example.travelgo.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.travelgo.R

val BeVietnamProFontFamily = FontFamily(
    Font(R.font.be_vietnam_pro_regular, FontWeight.Normal),
    Font(R.font.be_vietnam_pro_medium, FontWeight.Medium),
    Font(R.font.be_vietnam_pro_semibold, FontWeight.SemiBold),
    Font(R.font.be_vietnam_pro_bold, FontWeight.Bold)
)

private val BaseTypography = Typography()

// Toàn bộ các slot Material 3 dùng Be Vietnam Pro, với 5 cấp chuẩn Stitch trong DESIGN.md
val Typography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = BeVietnamProFontFamily),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = BeVietnamProFontFamily),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = BeVietnamProFontFamily),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = BeVietnamProFontFamily),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = BeVietnamProFontFamily),
    headlineSmall = TextStyle(
        fontFamily = BeVietnamProFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = BeVietnamProFontFamily, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(
        fontFamily = BeVietnamProFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = BeVietnamProFontFamily, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(
        fontFamily = BeVietnamProFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.25.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = BeVietnamProFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp
    ),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = BeVietnamProFontFamily),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = BeVietnamProFontFamily, fontWeight = FontWeight.SemiBold),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = BeVietnamProFontFamily, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(
        fontFamily = BeVietnamProFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp
    )
)
