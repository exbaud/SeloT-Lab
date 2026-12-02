package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.engine.ProtocolAndCyberEngine
import com.example.domain.model.BenchWaveformType
import com.example.domain.model.McuBoardType
import com.example.domain.model.UserProfileMode
import com.example.ui.components.DiscoveryHintCard
import com.example.ui.components.LabPanelCard
import com.example.ui.components.MonoMetricChip
import com.example.ui.theme.LabMonoStyles
import com.example.ui.theme.LocalLabColors
import com.example.ui.viewmodel.LabUiState
import com.example.ui.viewmodel.SEIoTLabViewModel

@Composable
fun BenchPhoneScreen(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("PWM/Pas", "Signaux/Pannes", "MCU/Calculs", "Phone & Automate")
    val isDiscovery = state.profileMode == UserProfileMode.DECOUVERTE

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    text = { Text(title, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("bench_tab_$idx")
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
                        0 -> "Un servo RC standard attend une impulsion de 1000 à 2000 µs toutes les 20 ms (50 Hz). Un ESC brushless se calibre d'abord au max puis au min."
                        1 -> "Testez vos algorithmes face à des pannes réelles : rebonds mécaniques d'un bouton, dérive thermique ou chute de tension LiPo (brownout)."
                        2 -> "Vérifiez toujours la compatibilité 3.3V/5V et les conflits ADC2/Wi-Fi sur ESP32 avant de câbler votre prototype."
                        else -> "Auditez les capteurs physiques réels de ce smartphone et déclenchez des flows Automate (LlamaLab) dès qu'un seuil critique est dépassé."
                    }
                )
            }

            when (tab) {
                0 -> item { ActuatorsPwmSection(state, viewModel) }
                1 -> item { SignalAndFaultSection(state, viewModel) }
                2 -> item { McuPinoutAndCalculatorsSection(state, viewModel) }
                else -> item { PhoneAuditAndAutomateSection(state, viewModel) }
            }
        }
    }
}

@Composable
private fun ActuatorsPwmSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val periodUs = 1_000_000f / state.pwmFreqHz.coerceAtLeast(1f)
    val dutyPct = (state.pwmPulseUs / periodUs * 100f).coerceIn(0f, 100f)
    val stepFreqHz = (state.stepMotorStepsPerRev * state.microStepping * state.stepTargetRpm) / 60f

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabPanelCard(
            title = "Testeur PWM & Calibrateur Servo / ESC",
            subtitle = "Signal carré ${state.pwmFreqHz.toInt()} Hz • Largeur ${state.pwmPulseUs.toInt()} µs",
            accentColor = if (state.pwmArmed) lab.amber else lab.cyan,
            trailing = {
                Switch(
                    checked = state.pwmArmed,
                    onCheckedChange = { viewModel.updatePwm(state.pwmFreqHz, state.pwmPulseUs, it) }
                )
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .background(lab.bg, RoundedCornerShape(10.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    val w = size.width
                    val h = size.height
                    val highFrac = (dutyPct / 100f).coerceIn(0.03f, 0.95f)
                    val cycles = 3
                    val cw = w / cycles
                    val path = Path()
                    val yLow = h * 0.85f
                    val yHigh = h * 0.15f
                    for (c in 0 until cycles) {
                        val x0 = c * cw
                        val xFall = x0 + cw * highFrac
                        val xEnd = (c + 1) * cw
                        if (c == 0) path.moveTo(x0, yLow)
                        path.lineTo(x0, yHigh)
                        path.lineTo(xFall, yHigh)
                        path.lineTo(xFall, yLow)
                        path.lineTo(xEnd, yLow)
                    }
                    drawPath(path, if (state.pwmArmed) lab.green else lab.cyan, style = Stroke(3.dp.toPx()))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonoMetricChip("LARGEUR", "${state.pwmPulseUs.toInt()} µs", lab.cyan, Modifier.weight(1f))
                MonoMetricChip("RAPPORT", "${"%.1f".format(dutyPct)} %", lab.green, Modifier.weight(1f))
                MonoMetricChip("ÉTAT", if (state.pwmArmed) "ARMÉ" else "SÛR", if (state.pwmArmed) lab.amber else lab.textMuted, Modifier.weight(1f))
            }

            Text("Impulsion PWM : ${state.pwmPulseUs.toInt()} µs (500–2500 µs)", style = LabMonoStyles.readoutMedium)
            Slider(
                value = state.pwmPulseUs,
                onValueChange = { viewModel.updatePwm(state.pwmFreqHz, it, state.pwmArmed) },
                valueRange = 500f..2500f
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1000f to "Min 1000µs", 1500f to "Neutre 1500µs", 2000f to "Max 2000µs").forEach { (us, lbl) ->
                    OutlinedButton(onClick = { viewModel.updatePwm(state.pwmFreqHz, us, state.pwmArmed) }, modifier = Modifier.weight(1f)) {
                        Text(lbl, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }

        LabPanelCard(
            title = "Calculateur Pas-à-Pas & Guide Calibration ESC",
            subtitle = "Dimensionnement micro-stepping (A4988 / TMC2209)"
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 4, 8, 16, 32).forEach { ms ->
                    FilterChip(
                        selected = state.microStepping == ms,
                        onClick = { viewModel.updateStepper(state.stepMotorStepsPerRev, ms, state.stepTargetRpm) },
                        label = { Text("1/$ms") }
                    )
                }
            }
            Text("Vitesse cible : ${state.stepTargetRpm.toInt()} tr/min", style = LabMonoStyles.readoutMedium)
            Slider(
                value = state.stepTargetRpm,
                onValueChange = { viewModel.updateStepper(state.stepMotorStepsPerRev, state.microStepping, it) },
                valueRange = 10f..600f
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonoMetricChip("FRÉQ. STEP", "${"%.0f".format(stepFreqHz)} Hz", lab.cyan, Modifier.weight(1f))
                MonoMetricChip("PAS / TOUR", "${state.stepMotorStepsPerRev * state.microStepping}", lab.green, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Procédure Calibration ESC : 1) Régler PWM à 2000 µs (hélice démontée !). 2) Alimenter l'ESC (2 bips). 3) Descendre immédiatement à 1000 µs (bips de confirmation 0%).",
                style = MaterialTheme.typography.bodySmall,
                color = lab.textMuted
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignalAndFaultSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    LabPanelCard(
        title = "Générateur de Signaux & Scénarios de Pannes",
        subtitle = "Injection synthétique : rebonds, dérive thermique, brownout LiPo",
        accentColor = lab.amber
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BenchWaveformType.entries.forEach { wf ->
                FilterChip(
                    selected = state.benchWaveform == wf,
                    onClick = { viewModel.updateBenchGenerator(wf, state.benchFreqHz, state.benchAmp, state.benchFaultIntensity) },
                    label = { Text(wf.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .background(lab.bg, RoundedCornerShape(10.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                val pts = state.benchPreviewSamples
                val valid = pts.filter { !it.isNaN() }
                if (valid.size >= 2) {
                    val minV = valid.minOrNull() ?: -1f
                    val maxV = valid.maxOrNull() ?: 1f
                    val span = (maxV - minV).coerceAtLeast(0.5f)
                    val path = Path()
                    var started = false
                    pts.forEachIndexed { idx, v ->
                        val x = size.width * idx / (pts.size - 1).toFloat()
                        if (v.isNaN()) {
                            started = false
                            drawCircle(lab.red, 4f, Offset(x, size.height / 2f))
                        } else {
                            val y = size.height - ((v - minV) / span) * size.height
                            if (!started) {
                                path.moveTo(x, y); started = true
                            } else path.lineTo(x, y)
                        }
                    }
                    drawPath(path, lab.amber, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("Fréquence : ${"%.1f".format(state.benchFreqHz)} Hz | Amplitude : ${"%.1f".format(state.benchAmp)}", style = LabMonoStyles.readoutMedium)
        Slider(value = state.benchFreqHz, onValueChange = { viewModel.updateBenchGenerator(state.benchWaveform, it, state.benchAmp, state.benchFaultIntensity) }, valueRange = 0.5f..15f)
        Slider(value = state.benchAmp, onValueChange = { viewModel.updateBenchGenerator(state.benchWaveform, state.benchFreqHz, it, state.benchFaultIntensity) }, valueRange = 1f..12f)
        Text("Sévérité défaut / brownout : ${(state.benchFaultIntensity * 100).toInt()} %", style = LabMonoStyles.readoutMedium)
        Slider(value = state.benchFaultIntensity, onValueChange = { viewModel.updateBenchGenerator(state.benchWaveform, state.benchFreqHz, state.benchAmp, it) }, valueRange = 0f..1f)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun McuPinoutAndCalculatorsSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val pins = remember(state.selectedBoard) { ProtocolAndCyberEngine.getMcuPinConstraints(state.selectedBoard) }
    val vOut = state.dividerVin * (state.dividerR2K / (state.dividerR1K + state.dividerR2K).coerceAtLeast(0.1f))
    val i2cPullupK = ((1000f / state.i2cSpeedKhz.coerceAtLeast(100f)) * (120f / state.i2cBusCapPf.coerceAtLeast(20f)) * 2.2f).coerceIn(1.2f, 10f)
    val autonomyHours = (state.batteryMah / state.loadCurrentMa.coerceAtLeast(10f)) * 0.85f

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabPanelCard(
            title = "Vérificateur Brochage & Contraintes MCU",
            subtitle = "${state.selectedBoard.label} • Logique ${state.selectedBoard.logicVoltage}",
            accentColor = lab.cyan
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                McuBoardType.entries.forEach { b ->
                    FilterChip(
                        selected = state.selectedBoard == b,
                        onClick = { viewModel.selectMcuBoard(b) },
                        label = { Text(b.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(state.selectedBoard.notes, style = MaterialTheme.typography.bodySmall, color = lab.amber)
            Spacer(modifier = Modifier.height(8.dp))
            pins.forEach { p ->
                val col = when (p.status) {
                    "CRIT" -> lab.red
                    "WARN" -> lab.amber
                    else -> lab.green
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = lab.surfaceElevated,
                    border = BorderStroke(1.dp, col.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${p.pinName} [${p.functions.joinToString("/")}]", style = LabMonoStyles.readoutMedium, color = col)
                            Text(p.level, style = MaterialTheme.typography.labelSmall, color = lab.cyan)
                        }
                        p.warning?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface) }
                    }
                }
            }
        }

        LabPanelCard(
            title = "Calculateurs Électroniques",
            subtitle = "Pont diviseur, Pull-up I2C & Bilan d'autonomie batterie"
        ) {
            Text("Pont Diviseur (Vin=${"%.1f".format(state.dividerVin)}V, R1=${"%.1f".format(state.dividerR1K)}kΩ, R2=${"%.1f".format(state.dividerR2K)}kΩ)", style = MaterialTheme.typography.titleSmall)
            Slider(value = state.dividerVin, onValueChange = { viewModel.updateCalculators(it, state.dividerR1K, state.dividerR2K, state.i2cSpeedKhz, state.i2cBusCapPf, state.batteryMah, state.loadCurrentMa) }, valueRange = 3.3f..24f)
            Slider(value = state.dividerR2K, onValueChange = { viewModel.updateCalculators(state.dividerVin, state.dividerR1K, it, state.i2cSpeedKhz, state.i2cBusCapPf, state.batteryMah, state.loadCurrentMa) }, valueRange = 1f..20f)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonoMetricChip("V_OUT ADC", "${"%.2f".format(vOut)} V", if (vOut > 3.3f) lab.red else lab.green, Modifier.weight(1f))
                MonoMetricChip("R_PULLUP I2C", "${"%.1f".format(i2cPullupK)} kΩ", lab.cyan, Modifier.weight(1f))
                MonoMetricChip("AUTONOMIE", "${"%.1f".format(autonomyHours)} h", lab.amber, Modifier.weight(1f))
            }
            if (vOut > 3.3f) {
                Text("DANGER : V_OUT dépasse 3.3V ! Risque de destruction ADC sur ESP32/STM32.", style = MaterialTheme.typography.bodySmall, color = lab.red)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text("Courant moyen consommé : ${state.loadCurrentMa.toInt()} mA (Batterie ${state.batteryMah.toInt()} mAh)", style = MaterialTheme.typography.bodySmall)
            Slider(value = state.loadCurrentMa, onValueChange = { viewModel.updateCalculators(state.dividerVin, state.dividerR1K, state.dividerR2K, state.i2cSpeedKhz, state.i2cBusCapPf, state.batteryMah, it) }, valueRange = 50f..2500f)
        }
    }
}

@Composable
private fun PhoneAuditAndAutomateSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val context = LocalContext.current
    val audit = state.phoneAudit

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabPanelCard(
            title = "Diagnostic Matériel Smartphone ({ Ex Baud })",
            subtitle = "Audit réel du téléphone utilisé comme banc de test robotique",
            accentColor = lab.green,
            trailing = {
                OutlinedButton(onClick = viewModel::refreshPhoneAudit) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Auditer")
                }
            }
        ) {
            if (audit != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MonoMetricChip("SCORE LABO", "${audit.roboticsScore}/100", if (audit.roboticsScore >= 75) lab.green else lab.amber, Modifier.weight(1f))
                    MonoMetricChip("BATTERIE", "${audit.batteryVoltageMv} mV (${audit.batteryLevelPct}%)", lab.cyan, Modifier.weight(1f))
                    MonoMetricChip("TEMP. BAT", "${"%.1f".format(audit.batteryTempC)} °C", if (audit.batteryTempC > 42f) lab.red else lab.green, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("${audit.modelName} • ${audit.androidVersion} (${audit.abi})", style = MaterialTheme.typography.titleSmall)
                Text("Batterie : ${audit.batteryTech} • ${audit.batteryStatus}", style = MaterialTheme.typography.bodySmall, color = lab.textMuted)
                Text("USB OTG Host : ${if (audit.usbOtgSupported) "Supporté" else "Absent"} • BLE : ${if (audit.bleSupported) "Oui" else "Non"}", style = MaterialTheme.typography.bodySmall)
                Text("Statut système : ${audit.rootOrUnlockIndicators}", style = MaterialTheme.typography.bodySmall, color = lab.cyan)
                Spacer(modifier = Modifier.height(6.dp))
                Text(audit.recommendation, style = MaterialTheme.typography.bodySmall, color = lab.green)

                Spacer(modifier = Modifier.height(8.dp))
                audit.sensors.forEach { s ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (s.present) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (s.present) lab.green else lab.amber,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.name, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(if (s.present) s.maxFreqHz else "Simulé", style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                    }
                }
            }
        }

        LabPanelCard(
            title = "Passerelle No-Code Automate & Webhooks",
            subtitle = "Déclenchement d'Intents Android / HTTP sur seuils critiques",
            accentColor = lab.cyan,
            trailing = {
                OutlinedButton(onClick = {
                    val spec = "Action: com.llamalab.automate.intent.action.SEIOT_ALERT | Extras: seiot_channel, seiot_value, seiot_threshold, seiot_rule_name"
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Automate Intent", spec))
                    Toast.makeText(context, "Spec Intent Automate copiée", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clés")
                }
            }
        ) {
            Text(state.lastAutomateLog, style = LabMonoStyles.codeBlock, color = lab.amber)
            Spacer(modifier = Modifier.height(8.dp))
            state.automateRules.forEach { rule ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = lab.surfaceElevated,
                    border = BorderStroke(1.dp, lab.border),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.name, style = MaterialTheme.typography.titleSmall)
                                Text("Si ${rule.channelName} ${rule.condition} ${rule.threshold} → ${rule.actionType}", style = MaterialTheme.typography.labelSmall, color = lab.cyan)
                            }
                            Switch(checked = rule.enabled, onCheckedChange = { viewModel.toggleAutomateRule(rule.id) })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Déclenchée ${rule.triggerCount}× (dernier: ${rule.lastTriggeredAt})", style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                            Button(onClick = { viewModel.testFireAutomateRule(rule) }) {
                                Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tester")
                            }
                        }
                    }
                }
            }
        }
    }
}
