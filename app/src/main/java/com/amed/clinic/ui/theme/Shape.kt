package com.amed.clinic.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object AMedSpacing {
    val ScreenHorizontal = 16.dp
    val CardGap = 12.dp
    val CardPadding = 14.dp
    val SectionGap = 16.dp
    val MinTouchTarget = 48.dp
    val PrimaryButtonHeight = 52.dp
    val CardBorderWidth = 1.dp
}

val AMedCardShape = RoundedCornerShape(12.dp)
val AMedControlShape = RoundedCornerShape(10.dp)
val AMedChipShape = RoundedCornerShape(20.dp)

val AMedShapes = Shapes(
    small = AMedControlShape,
    medium = AMedCardShape,
    large = AMedCardShape
)
