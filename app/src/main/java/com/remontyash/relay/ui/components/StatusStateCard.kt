package com.remontyash.relay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remontyash.relay.core.ErrorKind
import com.remontyash.relay.ui.haptics.LocalAstatHaptics
import com.remontyash.relay.ui.theme.GolosFamily
import com.remontyash.relay.ui.theme.LocalRelayColors
import com.remontyash.relay.ui.theme.MonoFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusStateCard(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    kind: ErrorKind = ErrorKind.EMPTY,
    icon: ImageVector? = null,
    detail: String? = null,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    val colors = LocalRelayColors.current
    val haptics = LocalAstatHaptics.current

    val resolvedIcon = icon ?: when (kind) {
        ErrorKind.NETWORK -> Icons.Default.WifiOff
        ErrorKind.SERVER -> Icons.Default.CloudOff
        ErrorKind.SUBSCRIPTION -> Icons.Default.CloudOff
        ErrorKind.PERMISSION -> Icons.Default.Security
        ErrorKind.EMPTY -> Icons.Default.Dns
        ErrorKind.GENERIC -> Icons.Default.ErrorOutline
    }

    val toneColor: Color = when (kind) {
        ErrorKind.NETWORK, ErrorKind.SERVER, ErrorKind.GENERIC -> colors.danger
        ErrorKind.SUBSCRIPTION, ErrorKind.PERMISSION -> colors.warn
        ErrorKind.EMPTY -> colors.accent
    }

    if (compact) {
        FrostedNested(
            modifier = modifier.fillMaxWidth(),
            radius = 16.dp,
            contentPadding = PaddingValues(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(toneColor.copy(alpha = 0.14f))
                        .border(0.75.dp, toneColor.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = resolvedIcon,
                        contentDescription = null,
                        tint = toneColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontFamily = GolosFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = colors.text1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = message,
                        fontFamily = GolosFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = colors.text2,
                    )
                    if (!detail.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = detail,
                            fontFamily = MonoFamily,
                            fontSize = 10.sp,
                            color = colors.textMuted,
                        )
                    }
                    if ((primaryActionLabel != null && onPrimaryAction != null) ||
                        (secondaryActionLabel != null && onSecondaryAction != null)
                    ) {
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (primaryActionLabel != null && onPrimaryAction != null) {
                                Button(
                                    onClick = {
                                        haptics.tap()
                                        onPrimaryAction()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accent,
                                        contentColor = colors.onAccent,
                                    ),
                                ) {
                                    Text(
                                        text = primaryActionLabel,
                                        fontFamily = GolosFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                            if (secondaryActionLabel != null && onSecondaryAction != null) {
                                OutlinedButton(
                                    onClick = {
                                        haptics.tap()
                                        onSecondaryAction()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = secondaryActionLabel,
                                        fontFamily = GolosFamily,
                                        fontSize = 12.sp,
                                        color = colors.text1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        FrostedCard(
            modifier = modifier.fillMaxWidth(),
            radius = 24.dp,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(toneColor.copy(alpha = 0.13f))
                        .border(0.75.dp, toneColor.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = resolvedIcon,
                        contentDescription = null,
                        tint = toneColor,
                        modifier = Modifier.size(23.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = title,
                    fontFamily = GolosFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.5.sp,
                    color = colors.text1,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = message,
                    fontFamily = GolosFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = colors.text2,
                    textAlign = TextAlign.Center,
                )
                if (!detail.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    FrostedChip(text = detail)
                }
                if ((primaryActionLabel != null && onPrimaryAction != null) ||
                    (secondaryActionLabel != null && onSecondaryAction != null)
                ) {
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (primaryActionLabel != null && onPrimaryAction != null) {
                            Button(
                                onClick = {
                                    haptics.tap()
                                    onPrimaryAction()
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent,
                                ),
                            ) {
                                Text(
                                    text = primaryActionLabel,
                                    fontFamily = GolosFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                )
                            }
                        }
                        if (secondaryActionLabel != null && onSecondaryAction != null) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    onSecondaryAction()
                                },
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text(
                                    text = secondaryActionLabel,
                                    fontFamily = GolosFamily,
                                    fontSize = 12.5.sp,
                                    color = colors.text1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
