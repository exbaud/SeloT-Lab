package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.AcquisitionSourceType
import com.example.domain.model.ChannelFilterType
import com.example.domain.model.NetworkProtocol
import com.example.domain.model.TelemetryChannel
import com.example.domain.model.UserProfileMode
import com.example.ui.components.DiscoveryHintCard
import com.example.ui.components.LabPanelCard
import com.example.ui.components.MonoMetricChip
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LabMonoStyles
import com.example.ui.theme.LocalLabColors
import com.example.ui.viewmodel.LabUiState
import com.example.ui.viewmodel.SEIoTLabViewModel
import kotlin.math.hypot

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AcquisitionScreen(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val isDiscovery = state.profileMode == UserProfileMode.DECOUVERTE
    var quickCmd by remember { mutableStateOf("PING") }
    var editingChannel by remember { mutableStateOf<TelemetryChannel?>(null) }
    var showNewChannelDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DiscoveryHintCard(
                visible = isDiscovery,
                title = "Boucle Sense → Think → Act",
                explanation = "1) Captez des grandeurs physiques (Capteurs Android, USB, BLE ou Simulateur). 2) Surveillez le pas d'échantillonnage dt et le jitter. 3) Pilotez vos actionneurs via la console ou le joystick avec E-STOP permanent."
            )
        }

        // 1. Source d'acquisition & Contrôle Flux
        item {
            LabPanelCard(
                title = "Sources d'Acquisition Multi-Flux",
                subtitle = state.transportStatus,
                accentColor = lab.cyan,
                trailing = {
                    Button(
                        onClick = viewModel::toggleAcquisition,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.isAcquiring) lab.amber else lab.green,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier.testTag("toggle_acquisition_button")
                    ) {
                        Icon(
                            if (state.isAcquiring) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (state.isAcquiring) "Pause" else "Reprendre")
                    }
                }
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AcquisitionSourceType.entries.forEach { src ->
                        FilterChip(
                            selected = state.sourceType == src,
                            onClick = { viewModel.selectSource(src) },
                            label = { Text(src.label, style = MaterialTheme.typography.bodySmall) },
                            modifier = Modifier.testTag("source_${src.name.lowercase()}")
                        )
                    }
                }

                if (state.sourceType == AcquisitionSourceType.USB_OTG) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Débit Série USB (Bauds)", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(9600, 115200, 921600, 2000000).forEach { baud ->
                            FilterChip(
                                selected = state.usbBaudRate == baud,
                                onClick = { viewModel.updateUsbBaudRate(baud) },
                                label = { Text("$baud", fontFamily = JetBrainsMonoFontFamily) }
                            )
                        }
                    }
                }

                if (state.sourceType in listOf(
                        AcquisitionSourceType.USB_OTG,
                        AcquisitionSourceType.BLUETOOTH_SPP,
                        AcquisitionSourceType.BLE_GATT
                    )
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = viewModel::scanActiveSourceDevices) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scanner matériel")
                        }
                        OutlinedButton(onClick = viewModel::disconnectTransports) {
                            Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Déconnecter")
                        }
                    }
                    if (state.discoveredDevices.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        state.discoveredDevices.forEach { dev ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = lab.surfaceElevated,
                                border = BorderStroke(1.dp, lab.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clickable { viewModel.connectHardwareDevice(dev) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dev.name, style = MaterialTheme.typography.titleSmall)
                                        Text(dev.detail, style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                                    }
                                    Icon(Icons.Default.Link, contentDescription = "Connecter", tint = lab.cyan)
                                }
                            }
                        }
                    }
                }

                if (state.sourceType == AcquisitionSourceType.NETWORK) {
                    Spacer(modifier = Modifier.height(10.dp))
                    var urlInput by remember(state.networkUrl) { mutableStateOf(state.networkUrl) }
                    var portInput by remember(state.networkPort) { mutableStateOf(state.networkPort.toString()) }
                    var topicInput by remember(state.networkTopic) { mutableStateOf(state.networkTopic) }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NetworkProtocol.entries.forEach { proto ->
                            FilterChip(
                                selected = state.networkProtocol == proto,
                                onClick = {
                                    urlInput = proto.defaultUrl
                                    portInput = proto.defaultPort.toString()
                                    viewModel.updateNetworkConfig(proto, proto.defaultUrl, proto.defaultPort, topicInput)
                                },
                                label = { Text(proto.label, style = MaterialTheme.typography.bodySmall) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("IP / URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it },
                            label = { Text("Port") },
                            singleLine = true,
                            modifier = Modifier.weight(0.4f)
                        )
                        OutlinedTextField(
                            value = topicInput,
                            onValueChange = { topicInput = it },
                            label = { Text("Topic / Canal") },
                            singleLine = true,
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            viewModel.updateNetworkConfig(
                                state.networkProtocol,
                                urlInput,
                                portInput.toIntOrNull() ?: state.networkProtocol.defaultPort,
                                topicInput
                            )
                            viewModel.connectNetworkTransport()
                        }) {
                            Text("Connecter")
                        }
                        OutlinedButton(onClick = viewModel::disconnectTransports) {
                            Text("Couper")
                        }
                    }
                }
            }
        }

        // 2. Métriques Cadence dt / Fréquence / Jitter
        item {
            LabPanelCard(
                title = "Métrologie Temporelle du Flux",
                subtitle = "Mesure réelle du pas dt et stabilité de l'acquisition"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MonoMetricChip("FRÉQ", "${"%.1f".format(state.timingMetrics.realHz)} Hz", lab.green, Modifier.weight(1f))
                    MonoMetricChip("dt MOY", "${"%.1f".format(state.timingMetrics.dtAvgMs)} ms", lab.cyan, Modifier.weight(1f))
                    MonoMetricChip("JITTER", "${"%.2f".format(state.timingMetrics.jitterMs)} ms", lab.amber, Modifier.weight(1f))
                    MonoMetricChip("TRAMES", "${state.timingMetrics.totalFrames}", lab.cyan, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "dt min: ${"%.1f".format(state.timingMetrics.dtMinMs)} ms  |  dt max: ${"%.1f".format(state.timingMetrics.dtMaxMs)} ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = lab.textMuted
                )
            }
        }

        // 3. Moniteur des Canaux & Calibration
        item {
            LabPanelCard(
                title = "Canaux de Télémétrie (${state.channels.size})",
                subtitle = "Touchez un canal pour calibration y = a·x + b ou filtrage",
                trailing = {
                    OutlinedButton(
                        onClick = { showNewChannelDialog = true },
                        modifier = Modifier.testTag("add_channel_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Canal")
                    }
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.channels.forEach { ch ->
                        val chColor = lab.tracePalette[ch.colorIndex % lab.tracePalette.size]
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = lab.surfaceElevated,
                            border = BorderStroke(1.dp, lab.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (!ch.isVirtual) editingChannel = ch }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(modifier = Modifier.size(10.dp).background(chColor, CircleShape))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(ch.name, style = MaterialTheme.typography.titleSmall)
                                            if (ch.isVirtual) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("[VIRT]", style = MaterialTheme.typography.labelSmall, color = lab.amber)
                                            }
                                        }
                                        Text(
                                            "Filtre: ${ch.filterType.label} | Moy=${"%.2f".format(ch.avgVal)} RMS=${"%.2f".format(ch.rmsVal)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = lab.textMuted
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${"%.2f".format(ch.latestFiltered)} ${ch.unit}",
                                        style = LabMonoStyles.readoutMedium,
                                        color = chColor
                                    )
                                    if (!ch.isVirtual) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(Icons.Default.Tune, contentDescription = "Calibrer", tint = lab.textMuted, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Canal de Retour (Téléopération, 3 Curseurs, Joystick & E-STOP)
        item {
            LabPanelCard(
                title = "Téléopération & Retour Actionneurs",
                subtitle = "Envoi direct MCU/Robot : console, gains PID, joystick (v, ω)",
                accentColor = lab.green
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = quickCmd,
                        onValueChange = { quickCmd = it },
                        label = { Text("Commande TX") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("tx_command_input")
                    )
                    Button(
                        onClick = { viewModel.sendQuickCommand(quickCmd) },
                        modifier = Modifier.testTag("tx_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Envoyer")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("3 Curseurs Temps Réel (${state.slider1Label}, ${state.slider2Label}, ${state.slider3Label})", style = MaterialTheme.typography.titleSmall)
                SliderWithMonoValue(state.slider1Label, state.slider1Value, 0f..5f) {
                    viewModel.updateTxSliders(it, state.slider2Value, state.slider3Value)
                }
                SliderWithMonoValue(state.slider2Label, state.slider2Value, 0f..4f) {
                    viewModel.updateTxSliders(state.slider1Value, it, state.slider3Value)
                }
                SliderWithMonoValue(state.slider3Label, state.slider3Value, 0f..1f) {
                    viewModel.updateTxSliders(state.slider1Value, state.slider2Value, it)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    VirtualJoystickPad(
                        v = state.joystickV,
                        omega = state.joystickOmega,
                        enabled = !state.eStopTriggered,
                        onMove = { v, w -> viewModel.updateJoystick(v, w) }
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MonoMetricChip("v (linéaire)", "${"%.2f".format(state.joystickV)} m/s", lab.cyan, Modifier.fillMaxWidth())
                        MonoMetricChip("ω (angulaire)", "${"%.2f".format(state.joystickOmega)} rad/s", lab.green, Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = state.eStopTemplate,
                            onValueChange = viewModel::updateEStopTemplate,
                            label = { Text("Trame E-STOP") },
                            singleLine = true
                        )
                        Button(
                            onClick = { if (state.eStopTriggered) viewModel.resetEStop() else viewModel.triggerEStop() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.eStopTriggered) lab.amber else lab.red,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (state.eStopTriggered) "Réarmer Téléop" else "ENVOYER E-STOP")
                        }
                    }
                }

                if (state.txLogs.isNotEmpty() || state.rxLogs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lab.bg,
                        border = BorderStroke(1.dp, lab.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text("Journal RX/TX", style = MaterialTheme.typography.labelSmall, color = lab.cyan)
                            (state.rxLogs.takeLast(3) + state.txLogs.takeLast(3)).forEach { line ->
                                Text(line, style = LabMonoStyles.codeBlock, color = lab.green, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    editingChannel?.let { ch ->
        ChannelEditDialog(
            channel = ch,
            onDismiss = { editingChannel = null },
            onSave = { a, b, filter, alpha ->
                viewModel.updateChannelCalibrationAndFilter(ch.id, a, b, filter, alpha)
                editingChannel = null
            }
        )
    }

    if (showNewChannelDialog) {
        NewChannelDialog(
            onDismiss = { showNewChannelDialog = false },
            onCreate = { name, unit, a, b ->
                viewModel.addCustomChannel(name, unit, a, b)
                showNewChannelDialog = false
            }
        )
    }
}

@Composable
private fun SliderWithMonoValue(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = LabMonoStyles.readoutMedium, modifier = Modifier.width(44.dp))
        Slider(value = value, onValueChange = onValueChange, valueRange = range, modifier = Modifier.weight(1f))
        Text("${"%.2f".format(value)}", style = LabMonoStyles.readoutMedium, modifier = Modifier.width(52.dp))
    }
}

@Composable
private fun VirtualJoystickPad(
    v: Float,
    omega: Float,
    enabled: Boolean,
    onMove: (Float, Float) -> Unit
) {
    val lab = LocalLabColors.current
    var knobOffset by remember(v, omega) { mutableStateOf(Offset(-omega * 42f, -v * 42f)) }

    Box(
        modifier = Modifier
            .size(144.dp)
            .background(lab.surfaceElevated, CircleShape)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val maxR = size.width / 2f - 24f
                        val next = knobOffset + dragAmount
                        val dist = hypot(next.x, next.y)
                        knobOffset = if (dist > maxR && dist > 0f) {
                            Offset(next.x / dist * maxR, next.y / dist * maxR)
                        } else next
                        val outV = (-knobOffset.y / maxR).coerceIn(-1f, 1f)
                        val outW = (-knobOffset.x / maxR * 2.5f).coerceIn(-2.5f, 2.5f)
                        onMove(outV, outW)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f - 6f
            drawCircle(lab.border, radius = r, center = c, style = Stroke(2f))
            drawCircle(lab.gridMinor, radius = r * 0.55f, center = c, style = Stroke(1.5f))
            drawLine(lab.gridMajor, Offset(c.x, 8f), Offset(c.x, size.height - 8f), 1.5f)
            drawLine(lab.gridMajor, Offset(8f, c.y), Offset(size.width - 8f, c.y), 1.5f)
            val knobCenter = c + knobOffset
            drawCircle(if (enabled) lab.cyan.copy(alpha = 0.28f) else lab.red.copy(alpha = 0.25f), radius = 22.dp.toPx(), center = knobCenter)
            drawCircle(if (enabled) lab.cyan else lab.red, radius = 14.dp.toPx(), center = knobCenter)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChannelEditDialog(
    channel: TelemetryChannel,
    onDismiss: () -> Unit,
    onSave: (Float, Float, ChannelFilterType, Float) -> Unit
) {
    var aText by remember { mutableStateOf(channel.scaleA.toString()) }
    var bText by remember { mutableStateOf(channel.offsetB.toString()) }
    var filter by remember { mutableStateOf(channel.filterType) }
    var alpha by remember { mutableFloatStateOf(channel.filterAlpha) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Calibration & Filtre : ${channel.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Calibration linéaire : y = a·x + b", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(aText, { aText = it }, label = { Text("Gain a") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(bText, { bText = it }, label = { Text("Offset b") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Text("Filtre numérique temps réel :", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChannelFilterType.entries.forEach { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                if (filter == ChannelFilterType.LOW_PASS_IIR || filter == ChannelFilterType.HIGH_PASS_IIR) {
                    Text("Coefficient α = ${"%.2f".format(alpha)}", style = LabMonoStyles.readoutMedium)
                    Slider(value = alpha, onValueChange = { alpha = it }, valueRange = 0.05f..0.95f)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(aText.toFloatOrNull() ?: 1f, bText.toFloatOrNull() ?: 0f, filter, alpha)
            }) { Text("Appliquer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun NewChannelDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, Float, Float) -> Unit
) {
    var name by remember { mutableStateOf("PRESS_BAR") }
    var unit by remember { mutableStateOf("bar") }
    var aText by remember { mutableStateOf("1.0") }
    var bText by remember { mutableStateOf("0.0") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouveau Canal de Télémétrie") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nom (ex: I_BAT)") }, singleLine = true)
                OutlinedTextField(unit, { unit = it }, label = { Text("Unité (ex: A, V, °C)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(aText, { aText = it }, label = { Text("Gain a") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(bText, { bText = it }, label = { Text("Offset b") }, modifier = Modifier.weight(1f), singleLine = true)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name, unit, aText.toFloatOrNull() ?: 1f, bText.toFloatOrNull() ?: 0f) }) {
                Text("Créer")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}
