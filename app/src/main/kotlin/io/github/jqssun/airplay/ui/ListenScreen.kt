package io.github.jqssun.airplay.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.listen.ListenSession
import io.github.jqssun.airplay.listen.ListenState
import io.github.jqssun.airplay.viewmodel.MainViewModel

@Composable
internal fun ListenScreen(viewModel: MainViewModel) {
    val state by viewModel.listenReceiver.state.collectAsState()
    var address by rememberSaveable { mutableStateOf(viewModel.listenAddress) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.tab_listen), style = MaterialTheme.typography.headlineMedium)
        val ready = state as? ListenState.Ready
        val connecting = state == ListenState.Connecting
        if (ready != null) {
            PairingDetails(ready.session)
        } else if (!connecting) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it.take(240) },
                label = { Text(stringResource(R.string.listen_address)) },
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().dpadFocus(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        }
        val message = when (state) {
            ListenState.Idle -> R.string.listen_idle
            ListenState.Connecting -> R.string.listen_connecting
            ListenState.InvalidAddress -> R.string.listen_invalid_address
            ListenState.Unavailable -> R.string.listen_unavailable
            ListenState.Ended -> R.string.listen_ended
            is ListenState.Ready -> if (ready?.receiving == true) R.string.listen_receiving else R.string.listen_ready
        }
        Text(stringResource(message), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (ready != null || connecting) {
            Button(onClick = viewModel.listenReceiver::stop, modifier = Modifier.dpadFocus()) {
                Text(stringResource(R.string.listen_stop))
            }
        } else {
            Button(
                onClick = { viewModel.startListen(address) },
                enabled = address.isNotBlank(),
                modifier = Modifier.dpadFocus(),
            ) {
                Text(stringResource(R.string.listen_start))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PairingDetails(session: ListenSession) {
    val qr = remember(session.pairingUrl) {
        val matrix = QRCodeWriter().encode(session.pairingUrl, BarcodeFormat.QR_CODE, 256, 256)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) android.graphics.Color.BLACK
            else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(
            bitmap = qr,
            contentDescription = stringResource(R.string.listen_qr),
            modifier = Modifier.size(152.dp).align(Alignment.CenterVertically),
        )
        Column(
            modifier = Modifier.widthIn(max = 460.dp).align(Alignment.CenterVertically),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.listen_pairing))
            Text(session.address, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.listen_pin))
            Text(session.pin, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.headlineLarge)
        }
    }
}
