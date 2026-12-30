package com.amed.clinic.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.amed.clinic.R
import com.amed.clinic.ui.theme.AMedCardShape
import com.amed.clinic.ui.theme.AMedColors
import com.amed.clinic.ui.theme.AMedControlShape
import com.amed.clinic.ui.theme.AMedSpacing
import com.amed.clinic.ui.theme.AMedTextStyles

@Composable
fun BentoCard(
    modifier: Modifier = Modifier,
    containerColor: Color = AMedColors.SurfaceCard,
    borderColor: Color = AMedColors.Border,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(AMedSpacing.CardPadding),
    content: @Composable ColumnScope.() -> Unit
) {
    val baseModifier = modifier
        .clip(AMedCardShape)
        .background(containerColor)
        .border(AMedSpacing.CardBorderWidth, borderColor, AMedCardShape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(contentPadding)

    Column(modifier = baseModifier, content = content)
}

@Composable
fun PrimaryFlatButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes iconRes: Int? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = AMedControlShape,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = AMedColors.PrimaryTeal,
            contentColor = Color.White,
            disabledContainerColor = AMedColors.DividerStrong,
            disabledContentColor = AMedColors.TextMuted
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier
            .heightIn(min = AMedSpacing.PrimaryButtonHeight)
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = AMedTextStyles.CardTitle.copy(
                fontWeight = FontWeight.SemiBold,
                color = Color.Unspecified
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun OutlinedFlatButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = AMedColors.Border,
    contentColor: Color = AMedColors.TextPrimary,
    @DrawableRes iconRes: Int? = null
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = AMedControlShape,
        border = BorderStroke(AMedSpacing.CardBorderWidth, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = AMedColors.SurfaceCard,
            contentColor = contentColor,
            disabledContentColor = AMedColors.TextMuted
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = modifier.heightIn(min = AMedSpacing.MinTouchTarget)
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = AMedTextStyles.Label.copy(
                fontWeight = FontWeight.SemiBold,
                color = Color.Unspecified
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AmountText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AMedColors.TextPrimary,
    style: TextStyle = AMedTextStyles.NumericAmount
) {
    Text(
        text = text,
        color = color,
        style = style.copy(fontFeatureSettings = "tnum"),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.End,
        modifier = modifier
    )
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    onTrailingClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = AMedTextStyles.SectionTitle,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (trailingText != null && onTrailingClick != null) {
            Text(
                text = trailingText,
                style = AMedTextStyles.Label.copy(
                    color = AMedColors.PrimaryTealDark,
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier
                    .clip(AMedControlShape)
                    .clickable(onClick = onTrailingClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

enum class BannerTone { INFO, SUCCESS, WARNING, ERROR }

@Composable
fun StatusBanner(
    message: String,
    tone: BannerTone,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    onDismissClick: (() -> Unit)? = null
) {
    val bg: Color
    val border: Color
    val fg: Color
    val iconRes: Int
    when (tone) {
        BannerTone.INFO -> {
            bg = AMedColors.PrimaryTealSoft
            border = AMedColors.PrimaryTeal.copy(alpha = 0.25f)
            fg = AMedColors.PrimaryTealDark
            iconRes = R.drawable.ic_lucide_info
        }
        BannerTone.SUCCESS -> {
            bg = AMedColors.PaidGreenSoft
            border = AMedColors.PaidGreen.copy(alpha = 0.25f)
            fg = AMedColors.PaidGreen
            iconRes = R.drawable.ic_lucide_check_circle_2
        }
        BannerTone.WARNING -> {
            bg = AMedColors.WarningAmberSoft
            border = AMedColors.WarningAmber.copy(alpha = 0.30f)
            fg = AMedColors.WarningAmber
            iconRes = R.drawable.ic_lucide_alert_triangle
        }
        BannerTone.ERROR -> {
            bg = AMedColors.AlertRedSoft
            border = AMedColors.AlertRed.copy(alpha = 0.30f)
            fg = AMedColors.AlertRed
            iconRes = R.drawable.ic_lucide_alert_circle
        }
    }

    Surface(
        shape = AMedCardShape,
        color = bg,
        border = BorderStroke(1.dp, border),
        shadowElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = AMedTextStyles.Label.copy(color = AMedColors.TextPrimary),
                modifier = Modifier.weight(1f)
            )
            if (actionLabel != null && onActionClick != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = actionLabel,
                    style = AMedTextStyles.Label.copy(
                        color = fg,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier
                        .clip(AMedControlShape)
                        .clickable(onClick = onActionClick)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            if (onDismissClick != null) {
                Spacer(modifier = Modifier.width(2.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onDismissClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_x),
                        contentDescription = "Dismiss",
                        tint = AMedColors.TextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

/**
 * Custom flat info popup dialog replacing default Android tooltips.
 */
@Composable
fun InfoPopupButton(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    tint: Color = AMedColors.TextMuted
) {
    var showDialog by remember { mutableStateOf(false) }

    IconButton(
        onClick = { showDialog = true },
        modifier = modifier.size(AMedSpacing.MinTouchTarget)
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_lucide_info),
            contentDescription = stringResource(R.string.action_info),
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            containerColor = AMedColors.SurfaceCard,
            shape = AMedCardShape,
            title = {
                Text(
                    text = title,
                    style = AMedTextStyles.SectionTitle
                )
            },
            text = {
                Text(
                    text = message,
                    style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted)
                )
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_ok),
                        style = AMedTextStyles.Label.copy(
                            color = AMedColors.PrimaryTealDark,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        )
    }
}

@Composable
fun EmptyStateCard(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    BentoCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(AMedCardShape)
                    .background(AMedColors.PrimaryTealSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    tint = AMedColors.PrimaryTeal,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = AMedTextStyles.CardTitle.copy(fontWeight = FontWeight.SemiBold),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted),
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Sleek flat pill-shaped search bar (46dp height) used across Patients & Medicines directories.
 */
@Composable
fun FlatSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    showMicIcon: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)
    val borderColor = if (isFocused) AMedColors.PrimaryTeal else AMedColors.Border

    Surface(
        shape = shape,
        color = AMedColors.SurfaceCard,
        border = BorderStroke(if (isFocused) 1.5.dp else 1.dp, borderColor),
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_lucide_search),
                contentDescription = null,
                tint = if (isFocused) AMedColors.PrimaryTeal else AMedColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = AMedTextStyles.Body.copy(color = AMedColors.TextPrimary),
                    cursorBrush = SolidColor(AMedColors.PrimaryTeal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused }
                )
            }
            if (value.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_lucide_x),
                        contentDescription = "Clear",
                        tint = AMedColors.TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else if (showMicIcon) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    painter = painterResource(id = R.drawable.ic_lucide_mic),
                    contentDescription = null,
                    tint = AMedColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Unified modern flat form dialog (matching Update & License popups):
 * circular icon badge, clear title, optional subtitle pill, top-right close X,
 * breathable scrollable body, and optional sticky bottom action footer.
 */
@Composable
fun AMedFormDialog(
    title: String,
    @DrawableRes iconRes: Int,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    iconBgColor: Color = AMedColors.PrimaryTealSoft,
    iconTint: Color = AMedColors.PrimaryTealDark,
    footer: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = AMedCardShape,
            color = AMedColors.SurfaceCard,
            border = BorderStroke(1.dp, AMedColors.Border),
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(iconBgColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = AMedTextStyles.ScreenTitle.copy(fontSize = 18.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = AMedTextStyles.Caption.copy(color = AMedColors.TextMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_lucide_x),
                            contentDescription = "Close",
                            tint = AMedColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )

                if (footer != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    footer()
                }
            }
        }
    }
}

/**
 * Clean flat confirmation dialog for destructive or important actions (Delete, Clear, Reset).
 */
@Composable
fun AMedConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    cancelLabel: String = "Cancel",
    @DrawableRes iconRes: Int = R.drawable.ic_lucide_trash_2,
    isDestructive: Boolean = true
) {
    val accentBg = if (isDestructive) AMedColors.AlertRedSoft else AMedColors.PrimaryTealSoft
    val accentFg = if (isDestructive) AMedColors.AlertRed else AMedColors.PrimaryTealDark
    val buttonBg = if (isDestructive) AMedColors.AlertRed else AMedColors.PrimaryTeal

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = AMedCardShape,
            color = AMedColors.SurfaceCard,
            border = BorderStroke(1.dp, AMedColors.Border),
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accentBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = null,
                        tint = accentFg,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = title,
                    style = AMedTextStyles.SectionTitle,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message,
                    style = AMedTextStyles.Body.copy(color = AMedColors.TextMuted),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedFlatButton(
                        text = cancelLabel,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onConfirm,
                        shape = AMedControlShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = buttonBg,
                            contentColor = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = AMedSpacing.MinTouchTarget)
                    ) {
                        Text(
                            text = confirmLabel,
                            style = AMedTextStyles.Label.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
