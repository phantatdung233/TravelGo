package com.travelgo.app.core.designsystem.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Bảng màu thương hiệu xanh lá–hổ phách của TravelGo.
 * Đây là tệp duy nhất trong giao diện được phép khai báo mã màu hex tĩnh;
 * mọi màn hình và component khác phải dùng `MaterialTheme.colorScheme.*`.
 */
val RouteOutboundBlue = Color(0xFF1E88E5)
val RouteReturnYellow = Color(0xFFF59E0B)
val FavoriteYellow = Color(0xFFF5C000)
val UserLocationBlue = Color(0xFF1976D2)
val MapBusBadgeBorder = Color(0xFFFFFFFF)
val MapBusOutboundGlyph = Color(0xFFFFFFFF)
val MapBusReturnGlyph = Color(0xFF1F1600)
val MapBadgeShadow = Color(0x3D161D17)

val TravelGoLightColorScheme = lightColorScheme(
    primary = Color(0xFF0CA656),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF34D37B),
    onPrimaryContainer = Color(0xFF003317),
    secondary = Color(0xFF3A6846),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFBBEFC4),
    onSecondaryContainer = Color(0xFF1A4627),
    tertiary = Color(0xFF944A00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDD771A),
    onTertiaryContainer = Color(0xFF472000),
    background = Color(0xFFF4FCF1),
    onBackground = Color(0xFF161D17),
    surface = Color(0xFFF4FCF1),
    onSurface = Color(0xFF161D17),
    surfaceVariant = Color(0xFFE8F0E6),
    onSurfaceVariant = Color(0xFF3D4A3F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEEF6EB),
    surfaceContainer = Color(0xFFE8F0E6),
    surfaceContainerHigh = Color(0xFFE3EAE0),
    surfaceContainerHighest = Color(0xFFDDE5DB),
    outline = Color(0xFF6D7B6E),
    outlineVariant = Color(0xFFBCCABC),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A)
)

val TravelGoDarkColorScheme = darkColorScheme(
    primary = Color(0xFF59DF89),
    onPrimary = Color(0xFF00391A),
    primaryContainer = Color(0xFF0CA656),
    onPrimaryContainer = Color(0xFFBBEFC4),
    secondary = Color(0xFFA0D3A9),
    onSecondary = Color(0xFF06381B),
    secondaryContainer = Color(0xFF215030),
    onSecondaryContainer = Color(0xFFBBEFC4),
    tertiary = Color(0xFFFFB783),
    onTertiary = Color(0xFF4F2500),
    tertiaryContainer = Color(0xFF944A00),
    onTertiaryContainer = Color(0xFFFFDCC2),
    background = Color(0xFF0E150F),
    onBackground = Color(0xFFDDE5DB),
    surface = Color(0xFF0E150F),
    onSurface = Color(0xFFDDE5DB),
    surfaceVariant = Color(0xFF1A211B),
    onSurfaceVariant = Color(0xFFBCCABC),
    surfaceContainerLowest = Color(0xFF141C15),
    surfaceContainerLow = Color(0xFF182019),
    surfaceContainer = Color(0xFF1C251D),
    surfaceContainerHigh = Color(0xFF252E26),
    surfaceContainerHighest = Color(0xFF2F3830),
    outline = Color(0xFF869487),
    outlineVariant = Color(0xFF3D4A3F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)
