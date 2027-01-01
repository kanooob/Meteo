package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.ResolvedScenePalette
import com.example.ui.theme.GlassWhiteBorder
import com.example.ui.theme.GlassWhiteSurface

/** Palette optionnelle appliquée aux cartes translucides de l'app (fournie par le tableau de bord). */
val LocalMeteoCardPalette = compositionLocalOf<ResolvedScenePalette?> { null }

/**
 * Carte arrondie translucide inspirée du style Samsung Weather.
 * Utilise une transparence maîtrisée + bordure fine pour préserver 60 fps et la lisibilité.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    containerColor: Color = GlassWhiteSurface,
    contentPadding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardPalette = LocalMeteoCardPalette.current
    val resolvedSurface = if (cardPalette != null && containerColor == GlassWhiteSurface) {
        Color(cardPalette.cardSurfaceArgb(baseAlpha = 0.50f))
    } else {
        containerColor
    }
    val resolvedBorder = if (cardPalette != null) {
        Color(cardPalette.cardBorderArgb(baseAlpha = 0.28f))
    } else {
        GlassWhiteBorder
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(cornerRadius),
            color = resolvedSurface,
            border = BorderStroke(1.dp, resolvedBorder),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(cornerRadius),
            color = resolvedSurface,
            border = BorderStroke(1.dp, resolvedBorder),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content
            )
        }
    }
}
