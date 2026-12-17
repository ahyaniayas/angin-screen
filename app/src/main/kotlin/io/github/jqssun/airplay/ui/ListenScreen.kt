package io.github.jqssun.airplay.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.listen.ListenSession
import io.github.jqssun.airplay.listen.ListenState
import io.github.jqssun.airplay.viewmodel.MainViewModel
import io.github.jqssun.airplay.viewmodel.LocalNetworkAccess

@Composable
internal fun ListenScreen(viewModel: MainViewModel, onLocalNetwork: () -> Unit) {
    val state by viewModel.listenReceiver.state.collectAsState()
    val localNetwork by viewModel.localNetwork.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.tab_listen), style = MaterialTheme.typography.headlineMedium)
        val ready = state as? ListenState.Ready
        val connecting = state == ListenState.Connecting
        if (ready != null) PairingDetails(ready.session)
        val message = when (state) {
            ListenState.Idle -> R.string.listen_idle
            ListenState.Connecting -> R.string.listen_connecting
            ListenState.NoNetwork -> R.string.listen_no_network
            ListenState.Unavailable -> R.string.listen_unavailable
            ListenState.Ended -> R.string.listen_ended
            is ListenState.Ready -> if (ready?.receiving == true) R.string.listen_receiving else R.string.listen_ready
        }
        Text(stringResource(message), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        val running = ready != null || connecting
        val buttonLabel = when {
            running -> R.string.listen_stop
            localNetwork == LocalNetworkAccess.GRANTED -> R.string.listen_start
            else -> R.string.listen_allow_network
        }
        Button(
            onClick = {
                when {
                    running -> viewModel.listenReceiver.stop()
                    localNetwork == LocalNetworkAccess.GRANTED -> viewModel.listenReceiver.start()
                    else -> onLocalNetwork()
                }
            },
            modifier = Modifier.dpadFocus(),
        ) {
            Text(stringResource(buttonLabel))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PairingDetails(session: ListenSession) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            modifier = Modifier.widthIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.listen_pairing))
            QrCode(session.pairingUrl, stringResource(R.string.listen_qr))
            Text(session.address, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.listen_pin))
            Text(session.pin, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.headlineMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.listen_setup))
            QrCode(session.setupAddress, stringResource(R.string.listen_setup))
            Text(session.setupAddress, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun QrCode(url: String, label: String) {
    val qr = remember(url) {
        val matrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 256, 256)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) android.graphics.Color.BLACK
            else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Image(bitmap = qr, contentDescription = label, modifier = Modifier.size(128.dp))
}
