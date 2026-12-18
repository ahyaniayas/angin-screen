package io.github.ahyaniayas.anginscreen.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import io.github.ahyaniayas.anginscreen.Prefs
import io.github.ahyaniayas.anginscreen.R
import io.github.ahyaniayas.anginscreen.listen.ListenSession
import io.github.ahyaniayas.anginscreen.listen.ListenState
import io.github.ahyaniayas.anginscreen.viewmodel.LocalNetworkAccess
import io.github.ahyaniayas.anginscreen.viewmodel.MainViewModel

@Composable
internal fun ListenScreen(viewModel: MainViewModel, onLocalNetwork: () -> Unit) {
    val state by viewModel.listenState.collectAsState()
    val localNetwork by viewModel.localNetwork.collectAsState()
    val runInBackground by viewModel.pref(Prefs.RUN_IN_BACKGROUND).collectAsState()
    var showGuide by rememberSaveable { mutableStateOf(false) }

    val tv = isTv()
    val wide = tv || LocalConfiguration.current.screenWidthDp >= 600
    val colors = MaterialTheme.colorScheme
    val ready = state as? ListenState.Ready
    val connecting = state == ListenState.Connecting
    val running = ready != null || connecting
    val needsNetworkGrant = !running && localNetwork != LocalNetworkAccess.GRANTED

    val startFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (tv) startFocus.requestFocus()
    }

    if (showGuide) {
        ListenGuideDialog(
            setupAddress = ready?.session?.setupAddress,
            onDismiss = { showGuide = false },
        )
    }

    val stageBackground = if (tv) {
        Brush.linearGradient(
            listOf(colors.tertiaryContainer.copy(alpha = 0.72f), colors.primaryContainer.copy(alpha = 0.72f))
        )
    } else {
        SolidColor(colors.surfaceContainerLow)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Main stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(stageBackground)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (ready != null) {
                ActiveListenStage(
                    session = ready.session,
                    receiving = ready.receiving,
                    wide = wide,
                    tv = tv,
                    qrBlurred = showGuide,
                )
            } else {
                IdleListenStage(
                    state = state,
                    needsNetworkGrant = needsNetworkGrant,
                    large = wide,
                )
            }
        }

        // Bottom control bar matching OverviewContent
        val controlShape = RoundedCornerShape(16.dp)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = if (wide) 16.dp else 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.tab_listen),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(2.dp))
                        val statusText = when {
                            needsNetworkGrant -> stringResource(R.string.local_network_label)
                            state == ListenState.Connecting -> stringResource(R.string.listen_status_connecting)
                            state == ListenState.NoNetwork -> stringResource(R.string.listen_no_network_title)
                            state == ListenState.Unavailable -> stringResource(R.string.listen_unavailable_title)
                            state == ListenState.Ended -> stringResource(R.string.listen_ended_title)
                            ready?.receiving == true -> stringResource(R.string.listen_receiving)
                            ready != null -> stringResource(R.string.listen_ready)
                            else -> stringResource(R.string.listen_status_idle)
                        }
                        val statusColor by animateColorAsState(
                            targetValue = when {
                                needsNetworkGrant || state == ListenState.NoNetwork || state == ListenState.Unavailable ->
                                    colors.error
                                ready?.receiving == true -> colors.primary
                                ready != null || connecting -> colors.primary
                                else -> colors.onSurfaceVariant
                            },
                            label = "listenStatusColor",
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }

                    if (wide) {
                        BackgroundRunShortcut(
                            checked = runInBackground,
                            onCheckedChange = { viewModel.set(Prefs.RUN_IN_BACKGROUND, it) },
                            inline = true,
                            minHeight = 56.dp,
                        )
                    }

                    OutlinedButton(
                        onClick = { showGuide = true },
                        modifier = Modifier
                            .sizeIn(minHeight = if (wide) 56.dp else 48.dp)
                            .dpadFocus(controlShape),
                        shape = controlShape,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            modifier = Modifier.size(if (wide) 20.dp else 18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.listen_guide_btn),
                            style = if (wide) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
                        )
                    }

                    val openSettings = localNetwork == LocalNetworkAccess.SETTINGS
                    val (actionIcon, actionLabel, onAction) = when {
                        running -> Triple(Icons.Default.Stop, R.string.listen_stop, viewModel::stopListen)
                        needsNetworkGrant -> Triple(
                            if (openSettings) Icons.Default.Settings else Icons.Default.LockOpen,
                            if (openSettings) R.string.btn_open_settings else R.string.listen_allow_network,
                            onLocalNetwork,
                        )
                        else -> Triple(Icons.Default.PlayArrow, R.string.listen_start, viewModel::startListen)
                    }

                    FilledTonalButton(
                        onClick = onAction,
                        modifier = Modifier
                            .sizeIn(
                                minWidth = if (wide) 152.dp else 108.dp,
                                minHeight = if (wide) 56.dp else 48.dp,
                            )
                            .dpadFocus(controlShape)
                            .focusRequester(startFocus),
                        shape = controlShape,
                    ) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = null,
                            modifier = Modifier.size(if (wide) 24.dp else 20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(actionLabel),
                            style = if (wide) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                if (!wide) {
                    BackgroundRunShortcut(
                        checked = runInBackground,
                        onCheckedChange = { viewModel.set(Prefs.RUN_IN_BACKGROUND, it) },
                        inline = false,
                    )
                }
            }
        }
    }
}

@Composable
internal fun BackgroundRunShortcut(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    inline: Boolean,
    minHeight: Dp = 56.dp,
) {
    ControlToggleShortcut(
        inlineLabelRes = R.string.shortcut_run_in_background,
        rowLabelRes = R.string.setting_run_in_background,
        checked = checked,
        onCheckedChange = onCheckedChange,
        inline = inline,
        minHeight = minHeight,
    )
}

@Composable
internal fun ControlToggleShortcut(
    inlineLabelRes: Int,
    rowLabelRes: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    inline: Boolean,
    minHeight: Dp = 56.dp,
    showDivider: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    if (inline) {
        val shape = RoundedCornerShape(16.dp)
        val containerColor = if (checked) colors.secondaryContainer else colors.surfaceContainerLow
        val borderColor = if (checked) colors.primary.copy(alpha = 0.35f) else colors.outlineVariant
        Row(
            modifier = Modifier
                .sizeIn(minHeight = minHeight)
                .clip(shape)
                .background(containerColor, shape)
                .border(1.dp, borderColor, shape)
                .dpadFocus(shape)
                .toggleable(
                    value = checked,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(inlineLabelRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = if (checked) colors.onSecondaryContainer else colors.onSurfaceVariant,
            )
            Switch(
                checked = checked,
                onCheckedChange = null,
                modifier = Modifier.scale(0.8f),
            )
        }
    } else {
        if (showDivider) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.6f))
            Spacer(Modifier.height(8.dp))
        } else {
            Spacer(Modifier.height(6.dp))
        }
        val rowShape = RoundedCornerShape(12.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(rowShape)
                .dpadFocus(rowShape)
                .toggleable(
                    value = checked,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(rowLabelRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = checked,
                onCheckedChange = null,
                modifier = Modifier.scale(0.85f),
            )
        }
    }
}

@Composable
private fun IdleListenStage(
    state: ListenState,
    needsNetworkGrant: Boolean,
    large: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val isError = needsNetworkGrant || state == ListenState.NoNetwork || state == ListenState.Unavailable
    val icon: ImageVector = if (state == ListenState.NoNetwork) Icons.Default.WifiOff else Icons.Default.Mic

    val headline = when {
        needsNetworkGrant -> stringResource(R.string.local_network_label)
        state == ListenState.Connecting -> stringResource(R.string.listen_connecting)
        state == ListenState.NoNetwork -> stringResource(R.string.listen_no_network_title)
        state == ListenState.Unavailable -> stringResource(R.string.listen_unavailable_title)
        state == ListenState.Ended -> stringResource(R.string.listen_ended_title)
        else -> stringResource(R.string.listen_headline_idle)
    }
    val description = when {
        needsNetworkGrant -> stringResource(R.string.local_network_desc)
        state == ListenState.Connecting -> stringResource(R.string.listen_status_connecting)
        state == ListenState.NoNetwork -> stringResource(R.string.listen_no_network)
        state == ListenState.Unavailable -> stringResource(R.string.listen_unavailable)
        state == ListenState.Ended -> stringResource(R.string.listen_ended)
        else -> stringResource(R.string.listen_idle)
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Double-bezel microphone emblem
        val outerSize = if (large) 80.dp else 68.dp
        val innerSize = if (large) 62.dp else 52.dp
        Box(
            modifier = Modifier
                .size(outerSize)
                .background(colors.surfaceContainerLowest.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(innerSize)
                    .background(
                        if (isError) colors.errorContainer else colors.primaryContainer,
                        RoundedCornerShape(18.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isError) colors.onErrorContainer else colors.primary,
                    modifier = Modifier.size(if (large) 30.dp else 26.dp),
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = headline,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = description,
            style = if (large) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 540.dp),
        )
        if (!isError && state != ListenState.Connecting) {
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .background(colors.surfaceContainerLowest.copy(alpha = 0.78f), CircleShape)
                    .border(1.dp, colors.outlineVariant, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.listen_step_summary),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ActiveListenStage(
    session: ListenSession,
    receiving: Boolean,
    wide: Boolean,
    tv: Boolean,
    qrBlurred: Boolean,
) {
    if (wide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (tv) 36.dp else 24.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HttpsQrCard(
                pairingUrl = session.pairingUrl,
                qrSize = if (tv) 164.dp else 152.dp,
                blurred = qrBlurred,
            )
            SessionDetailsPanel(
                session = session,
                receiving = receiving,
                tv = tv,
                centered = false,
                modifier = Modifier.widthIn(max = 520.dp).weight(1f, fill = false),
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            HttpsQrCard(
                pairingUrl = session.pairingUrl,
                qrSize = 156.dp,
                blurred = qrBlurred,
            )
            SessionDetailsPanel(
                session = session,
                receiving = receiving,
                tv = false,
                centered = true,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun HttpsQrCard(pairingUrl: String, qrSize: Dp, blurred: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    // Double-bezel physical QR frame; blurs and lowers contrast while Guide dialog is open
    Box(
        modifier = Modifier
            .thenIf(blurred) { blur(18.dp) }
            .graphicsLayer { alpha = if (blurred) 0.28f else 1f }
            .background(colors.surfaceContainerLowest.copy(alpha = 0.6f), RoundedCornerShape(26.dp))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(26.dp))
            .padding(6.dp),
    ) {
        Column(
            modifier = Modifier
                .background(Color.White, RoundedCornerShape(20.dp))
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                .padding(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            QrCode(
                url = pairingUrl,
                label = stringResource(R.string.listen_qr),
                size = qrSize,
                blurred = blurred,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.listen_scan_caption),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF425D7B),
            )
        }
    }
}

@Composable
private fun SessionDetailsPanel(
    session: ListenSession,
    receiving: Boolean,
    tv: Boolean,
    centered: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val alignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    val textAlign = if (centered) TextAlign.Center else TextAlign.Start
    val spokenPin = stringResource(R.string.listen_pin_accessibility, session.pin.toList().joinToString(" "))

    Column(
        modifier = modifier,
        horizontalAlignment = alignment,
    ) {
        LiveMicBadge(receiving = receiving)
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.listen_pairing),
            style = if (tv) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            textAlign = textAlign,
        )
        Spacer(Modifier.height(12.dp))

        // HTTPS browser address pill
        Column(horizontalAlignment = alignment) {
            Text(
                text = stringResource(R.string.listen_address_label),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .background(colors.surfaceContainerLowest.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = session.address,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    style = if (tv) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                    color = colors.primary,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Tactile 6-digit PIN tiles (3 + 3 grouping)
        Text(
            text = stringResource(R.string.listen_pin),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier.clearAndSetSemantics { contentDescription = spokenPin },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                session.pin.forEachIndexed { index, digit ->
                    if (index == 3) Spacer(Modifier.width(6.dp))
                    val tileShape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .size(width = if (tv) 44.dp else 40.dp, height = if (tv) 52.dp else 48.dp)
                            .background(colors.surfaceContainerLowest, tileShape)
                            .border(1.dp, colors.outlineVariant, tileShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = digit.toString(),
                            style = if (tv) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveMicBadge(receiving: Boolean) {
    val colors = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "micPulse")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (receiving) 1.35f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "micPulseScale",
    )
    val badgeBg = if (receiving) colors.primary else colors.surfaceContainerLowest.copy(alpha = 0.85f)
    val badgeFg = if (receiving) colors.onPrimary else colors.onSurfaceVariant

    Row(
        modifier = Modifier
            .background(badgeBg, CircleShape)
            .thenIf(!receiving) { border(1.dp, colors.outlineVariant, CircleShape) }
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(12.dp)) {
            if (receiving) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .graphicsLayer {
                            scaleX = pulse
                            scaleY = pulse
                            alpha = 0.35f
                        }
                        .background(colors.onPrimary, CircleShape),
                )
            }
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(if (receiving) colors.onPrimary else colors.primary, CircleShape),
            )
        }
        Text(
            text = stringResource(if (receiving) R.string.listen_badge_live else R.string.listen_badge_waiting),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = badgeFg,
        )
    }
}

@Composable
private fun ListenGuideDialog(setupAddress: String?, onDismiss: () -> Unit) {
    val closeFocus = remember { FocusRequester() }
    val tv = isTv()
    val wide = tv || LocalConfiguration.current.screenWidthDp >= 600
    val colors = MaterialTheme.colorScheme
    val buttonShape = RoundedCornerShape(14.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        LaunchedEffect(tv) {
            if (tv) closeFocus.requestFocusUntilLanded()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = if (setupAddress != null && wide) 720.dp else 540.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = colors.surface,
                shadowElevation = 10.dp,
            ) {
                val step1 = if (setupAddress != null) {
                    stringResource(R.string.listen_guide_step_1_active, setupAddress)
                } else {
                    stringResource(R.string.listen_guide_step_1_idle)
                }

                if (setupAddress != null && wide) {
                    Row(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CertificateQrCard(setupAddress = setupAddress, qrSize = 140.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.listen_guide_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.listen_guide_intro),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                            GuideStepRow(number = "1", text = step1)
                            GuideStepRow(number = "2", text = stringResource(R.string.listen_guide_step_2))
                            GuideStepRow(number = "3", text = stringResource(R.string.listen_guide_step_3))
                            Text(
                                text = stringResource(R.string.listen_guide_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                FilledTonalButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .dpadFocus(buttonShape)
                                        .focusRequester(closeFocus),
                                    shape = buttonShape,
                                ) {
                                    Text(stringResource(R.string.dialog_pin_close))
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.listen_guide_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.listen_guide_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        if (setupAddress != null) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                CertificateQrCard(setupAddress = setupAddress, qrSize = 144.dp)
                            }
                        }
                        GuideStepRow(number = "1", text = step1)
                        GuideStepRow(number = "2", text = stringResource(R.string.listen_guide_step_2))
                        GuideStepRow(number = "3", text = stringResource(R.string.listen_guide_step_3))
                        Text(
                            text = stringResource(R.string.listen_guide_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            FilledTonalButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .dpadFocus(buttonShape)
                                    .focusRequester(closeFocus),
                                shape = buttonShape,
                            ) {
                                Text(stringResource(R.string.dialog_pin_close))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CertificateQrCard(setupAddress: String, qrSize: Dp) {
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .background(colors.surfaceContainerLow, RoundedCornerShape(22.dp))
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(22.dp))
                .padding(5.dp),
        ) {
            Column(
                modifier = Modifier
                    .background(Color.White, RoundedCornerShape(17.dp))
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(17.dp))
                    .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                QrCode(
                    url = setupAddress,
                    label = stringResource(R.string.listen_cert_qr),
                    size = qrSize,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.listen_cert_qr_caption),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF425D7B),
                )
            }
        }
        Box(
            modifier = Modifier
                .background(colors.surfaceContainerLow, RoundedCornerShape(8.dp))
                .border(1.dp, colors.outlineVariant, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = setupAddress,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelSmall,
                color = colors.primary,
            )
        }
    }
}

@Composable
private fun GuideStepRow(number: String, text: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .background(colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun QrCode(url: String, label: String, size: Dp, blurred: Boolean = false) {
    val (sharp, softBlurred) = remember(url) {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 512, 512, hints)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) 0xFF102549.toInt()
            else android.graphics.Color.WHITE
        }
        val crisp = Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        // Downsample + upsample with bilinear filtering so blur works on Android 6-11 too and prevents camera scan collision
        val tiny = Bitmap.createScaledBitmap(crisp, 14, 14, true)
        val blurredBitmap = Bitmap.createScaledBitmap(tiny, 256, 256, true)
        if (tiny !== crisp && tiny !== blurredBitmap) tiny.recycle()
        crisp.asImageBitmap() to blurredBitmap.asImageBitmap()
    }
    Image(
        bitmap = if (blurred) softBlurred else sharp,
        contentDescription = if (blurred) null else label,
        modifier = Modifier.size(size),
    )
}
