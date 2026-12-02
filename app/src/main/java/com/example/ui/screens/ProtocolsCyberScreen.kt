package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.engine.ProtocolAndCyberEngine
import com.example.domain.model.FirmwareLanguage
import com.example.domain.model.ProtocolFormat
import com.example.domain.model.UserProfileMode
import com.example.ui.components.DiscoveryHintCard
import com.example.ui.components.LabPanelCard
import com.example.ui.theme.LabMonoStyles
import com.example.ui.theme.LocalLabColors
import com.example.ui.viewmodel.LabUiState
import com.example.ui.viewmodel.SEIoTLabViewModel

@Composable
fun ProtocolsCyberScreen(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Décodeur", "Cybersécurité", "Dépannage Bus", "Firmware Gen")
    val isDiscovery = state.profileMode == UserProfileMode.DECOUVERTE

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    text = { Text(title, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("proto_tab_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DiscoveryHintCard(
                    visible = isDiscovery,
                    title = tabs[tab],
                    explanation = when (tab) {
                        0 -> "Collez n'importe quelle trame brute (CSV, JSON, NMEA GPS, Hexadécimal, CAN ou Modbus) pour vérifier son checksum/CRC instantanément."
                        1 -> "En cybersécurité embarquée, évitez ws:// ou mqtt:// sans TLS sur réseau ouvert et signez vos trames critiques par HMAC-SHA256."
                        2 -> "Les pannes I2C, SPI, UART et CAN viennent à 80% d'une masse oubliée, d'une pull-up absente ou d'une terminaison 120 Ω manquante."
                        else -> "Générez un squelette C++ ou MicroPython prêt à flasher avec vos gains PID et vos canaux déjà configurés."
                    }
                )
            }

            when (tab) {
                0 -> item { FrameDecoderSection(state, viewModel) }
                1 -> item { CyberAuditSection(state, viewModel) }
                2 -> item { BusTroubleshootingSection() }
                else -> item { FirmwareGeneratorSection(state, viewModel) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FrameDecoderSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val dec = state.decodedFrame
    val examples = mapOf(
        ProtocolFormat.CSV to "11.84,2.15,43.2,98.5",
        ProtocolFormat.JSON to "{\"TEMP_C\":42.5,\"V_BAT\":11.82,\"I_MOT\":2.15,\"PID_OUT\":98.4}",
        ProtocolFormat.KEY_VALUE to "V_BAT=11.8,I_MOT=2.3,TEMP=44.1,PWM=1520",
        ProtocolFormat.NMEA_GPS to "\$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*47",
        ProtocolFormat.HEX_BINARY to "AA 55 04 10 2F 8C",
        ProtocolFormat.CAN_BUS to "0x181#03 E8 10 20 00 00 4F A1",
        ProtocolFormat.MODBUS_DYNAMIXEL to "01 03 00 00 00 02 C4 0B"
    )

    LabPanelCard(
        title = "Inspecteur & Décodeur de Trames Multi-Protocoles",
        subtitle = "CSV, JSON, KV, NMEA XOR, Hex CRC-8/16, CAN 8B, Modbus/Dynamixel",
        accentColor = if (dec.valid) lab.green else lab.amber
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ProtocolFormat.entries.forEach { fmt ->
                FilterChip(
                    selected = state.protocolFormat == fmt,
                    onClick = { viewModel.decodeFrameInput(fmt, examples[fmt] ?: state.frameInput) },
                    label = { Text(fmt.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = state.frameInput,
            onValueChange = { viewModel.decodeFrameInput(state.protocolFormat, it) },
            label = { Text("Trame brute à analyser") },
            modifier = Modifier.fillMaxWidth().testTag("frame_decoder_input"),
            minLines = 2
        )

        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = lab.surfaceElevated,
            border = BorderStroke(1.dp, if (dec.valid) lab.green else lab.red),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(dec.summary, style = MaterialTheme.typography.titleSmall, color = if (dec.valid) lab.green else lab.red)
                Text(dec.checksumInfo, style = LabMonoStyles.codeBlock, color = lab.cyan)
                dec.securityAlert?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = lab.red)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        dec.fields.forEach { f ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(f.key, style = MaterialTheme.typography.bodySmall, color = lab.textMuted)
                Text("${f.value} [${f.status}]", style = LabMonoStyles.readoutMedium, color = lab.cyan)
            }
        }
    }
}

@Composable
private fun CyberAuditSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val hmacTag = remember(state.frameInput, state.hmacKey) {
        ProtocolAndCyberEngine.hmacSha256Hex(state.frameInput, state.hmacKey.ifBlank { "KEY" })
    }
    val crc16 = remember(state.frameInput) {
        ProtocolAndCyberEngine.crc16Modbus(state.frameInput.toByteArray(Charsets.UTF_8))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabPanelCard(
            title = "Audit Cybersécurité SEIoT (IFRI Cyber)",
            subtitle = "Contrôle chiffrement transport & détection d'anomalies de trames",
            accentColor = lab.cyan
        ) {
            state.securityFindings.forEach { finding ->
                val col = when (finding.severity) {
                    "CRIT" -> lab.red
                    "WARN" -> lab.amber
                    else -> lab.green
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = lab.surfaceElevated,
                    border = BorderStroke(1.dp, col.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            if (finding.severity == "OK") Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = col,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("[${finding.severity}] ${finding.title}", style = MaterialTheme.typography.titleSmall, color = col)
                            Text(finding.detail, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        LabPanelCard(
            title = "Laboratoire Intégrité & Authenticité (HMAC-SHA256 vs CRC-16)",
            subtitle = "Le CRC détecte les erreurs radio ; le HMAC protège contre la falsification",
            accentColor = lab.green
        ) {
            OutlinedTextField(
                value = state.hmacKey,
                onValueChange = viewModel::updateHmacKey,
                label = { Text("Clé secrète partagée (PSK)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text("CRC-16 Modbus (détection bruit) : 0x%04X".format(crc16), style = LabMonoStyles.readoutMedium, color = lab.amber)
            Spacer(modifier = Modifier.height(4.dp))
            Text("HMAC-SHA256 (anti-spoofing) :", style = MaterialTheme.typography.labelSmall, color = lab.cyan)
            Text(hmacTag, style = LabMonoStyles.codeBlock, color = lab.green)
        }
    }
}

@Composable
private fun BusTroubleshootingSection() {
    val lab = LocalLabColors.current
    val guides = remember { ProtocolAndCyberEngine.getBusTroubleshootingGuides() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        guides.forEach { g ->
            LabPanelCard(
                title = g.busName,
                subtitle = g.symptoms,
                accentColor = lab.amber
            ) {
                g.checklist.forEachIndexed { idx, step ->
                    Row(modifier = Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                        Text("${idx + 1}. ", style = LabMonoStyles.readoutMedium, color = lab.cyan)
                        Text(step, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FirmwareGeneratorSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val context = LocalContext.current

    LabPanelCard(
        title = "Générateur Firmware Embarqué",
        subtitle = "Code commenté prêt à flasher pour ${state.selectedBoard.label} ({ Ex Baud })",
        accentColor = lab.green,
        trailing = {
            Button(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("SEIoT Firmware", state.generatedFirmware))
                    Toast.makeText(context, "Code firmware copié !", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.testTag("copy_firmware_button")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copier")
            }
        }
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FirmwareLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = state.firmwareLang == lang,
                    onClick = { viewModel.updateFirmwareLanguage(lang) },
                    label = { Text(lang.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = lab.bg,
            border = BorderStroke(1.dp, lab.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = state.generatedFirmware,
                style = LabMonoStyles.codeBlock,
                color = lab.green,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}
