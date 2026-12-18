package io.github.ahyaniayas.anginscreen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.ahyaniayas.anginscreen.R

@Composable
internal fun AirPlayPinDialog(pin: String, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    val tv = isTv()
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val spokenPin = stringResource(R.string.dialog_pin_accessibility, pin.toList().joinToString(" "))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        LaunchedEffect(tv) {
            if (tv) focus.requestFocusUntilLanded()
        }
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 432.dp).fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = colors.surface,
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.size(48.dp).background(colors.primaryContainer, shape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = colors.primary)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.dialog_pin_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.dialog_pin_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(20.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth()
                                .clearAndSetSemantics { contentDescription = spokenPin },
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (digit in pin) {
                                Box(
                                    modifier = Modifier.weight(1f).height(if (tv) 72.dp else 64.dp)
                                        .background(colors.primaryContainer, shape)
                                        .border(1.dp, colors.outlineVariant, shape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = digit.toString(),
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    FilledTonalButton(
                        onClick = onDismiss,
                        modifier = Modifier.dpadFocus(shape).focusRequester(focus),
                        shape = shape
                    ) {
                        Text(stringResource(R.string.dialog_pin_close))
                    }
                }
            }
        }
    }
}
