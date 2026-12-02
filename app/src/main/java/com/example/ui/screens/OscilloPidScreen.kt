package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.engine.SignalProcessingEngine
import com.example.domain.model.ChannelFilterType
import com.example.domain.model.FftWindowType
import com.example.domain.model.PidPlantType
import com.example.domain.model.SetpointProfile
import com.example.domain.model.TriggerMode
import com.example.domain.model.TriggerSlope
import com.example.domain.model.UserProfileMode
import com.example.ui.components.DiscoveryHintCard
import com.example.ui.components.LabPanelCard
import com.example.ui.components.MonoMetricChip
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LabMonoStyles
import com.example.ui.theme.LocalLabColors
import com.example.ui.viewmodel.LabUiState
import com.example.ui.viewmodel.SEIoTLabViewModel
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OscilloPidScreen(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Oscillo", "FFT", "Tuner PID", "Filtres & Virtuels")
    val isDiscovery = state.profileMode == UserProfileMode.DECOUVERTE

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, maxLines = 1, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("oscillo_tab_$idx")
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
                    title = when (selectedTab) {
                        0 -> "Oscilloscope & Trigger"
                        1 -> "Transformée de Fourier (FFT)"
                        2 -> "Asservissement PID (P, I, D)"
                        else -> "Filtres & Canaux Virtuels"
                    },
                    explanation = when (selectedTab) {
                        0 -> "Visualisez l'évolution temporelle de vos capteurs à 60 FPS. Le Trigger stabilise un motif répétitif dès qu'il franchit le seuil choisi."
                        1 -> "La FFT décompose une vibration complexe en fréquences pures (Hz) pour identifier un roulement usé ou une résonance châssis."
                        2 -> "Kp corrige l'erreur présente (trop fort = oscillations), Ki annule l'erreur statique finale, Kd amortit les dépassements."
                        else -> "Un filtre Passe-Bas atténue le bruit haute fréquence ; les canaux virtuels calculent P = V×I ou l'énergie en direct."
                    }
                )
            }

            when (selectedTab) {
                0 -> item { OscilloscopeSection(state, viewModel) }
                1 -> item { FftSection(state, viewModel) }
                2 -> item { PidTunerSection(state, viewModel) }
                else -> item { FiltersAndVirtualSection(state, viewModel) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OscilloscopeSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    var zoomX by remember { mutableFloatStateOf(1f) }
    var zoomY by remember { mutableFloatStateOf(1f) }
    var cursorAFrac by remember { mutableFloatStateOf(0.25f) }
    var cursorBFrac by remember { mutableFloatStateOf(0.75f) }

    val activeChannels = state.channels.filter { state.selectedOscilloChannels.contains(it.id) }
    val primaryCh = activeChannels.firstOrNull() ?: state.channels.first()

    val windowCount = (180 / zoomX).toInt().coerceIn(40, 400)
    val trigSrc = state.channels.firstOrNull { it.id == state.triggerConfig.channelId } ?: primaryCh
    val (startIdx, hit) = SignalProcessingEngine.findTriggerIndex(trigSrc.samples, state.triggerConfig, windowCount)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabPanelCard(
            title = "Oscilloscope Multi-Canaux (60 FPS)",
            subtitle = "Pincer pour zoomer • Trigger ${state.triggerConfig.mode.label} (${if (hit) "VERROUILLÉ" else "ATTENTE"})",
            accentColor = lab.cyan
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .background(lab.bg, RoundedCornerShape(10.dp))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            zoomX = (zoomX * zoom).coerceIn(0.6f, 4.0f)
                            zoomY = (zoomY * zoom).coerceIn(0.6f, 3.0f)
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                    val w = size.width
                    val h = size.height
                    // Grille technique 10x8
                    for (i in 0..10) {
                        val x = w * i / 10f
                        drawLine(if (i == 5) lab.gridMajor else lab.gridMinor, Offset(x, 0f), Offset(x, h), 1.2f)
                    }
                    for (j in 0..8) {
                        val y = h * j / 8f
                        drawLine(if (j == 4) lab.gridMajor else lab.gridMinor, Offset(0f, y), Offset(w, y), 1.2f)
                    }

                    // Échelle globale sur canaux sélectionnés
                    val allVals = activeChannels.flatMap { ch ->
                        if (ch.samples.isEmpty()) listOf(0f)
                        else ch.samples.drop(startIdx.coerceAtMost((ch.samples.size - 1).coerceAtLeast(0))).take(windowCount)
                    }
                    val rawMin = allVals.minOrNull() ?: -10f
                    val rawMax = allVals.maxOrNull() ?: 10f
                    val mid = (rawMin + rawMax) / 2f
                    val halfSpan = (((rawMax - rawMin) / 2f).coerceAtLeast(1f)) / zoomY

                    // Ligne de seuil Trigger
                    val trigNorm = ((state.triggerConfig.level - (mid - halfSpan)) / (2f * halfSpan)).coerceIn(0f, 1f)
                    val trigY = h - trigNorm * h
                    drawLine(
                        color = lab.amber.copy(alpha = 0.65f),
                        start = Offset(0f, trigY),
                        end = Offset(w, trigY),
                        strokeWidth = 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )

                    // Traces
                    activeChannels.forEach { ch ->
                        val slice = ch.samples.drop(startIdx.coerceAtMost((ch.samples.size - 1).coerceAtLeast(0))).take(windowCount)
                        if (slice.size >= 2) {
                            val path = Path()
                            slice.forEachIndexed { idx, v ->
                                val x = w * idx / (slice.size - 1).toFloat()
                                val norm = ((v - (mid - halfSpan)) / (2f * halfSpan)).coerceIn(-0.1f, 1.1f)
                                val y = h - norm * h
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = lab.tracePalette[ch.colorIndex % lab.tracePalette.size],
                                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Curseurs A et B
                    val ax = w * cursorAFrac
                    val bx = w * cursorBFrac
                    drawLine(lab.cyan.copy(alpha = 0.7f), Offset(ax, 0f), Offset(ax, h), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    drawLine(lab.green.copy(alpha = 0.7f), Offset(bx, 0f), Offset(bx, h), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            val dtSecPerSample = (state.timingMetrics.dtAvgMs / 1000f).coerceAtLeast(0.005f)
            val sliceP = primaryCh.samples.drop(startIdx.coerceAtMost((primaryCh.samples.size - 1).coerceAtLeast(0))).take(windowCount)
            val idxA = ((sliceP.size - 1) * cursorAFrac).toInt().coerceIn(0, (sliceP.size - 1).coerceAtLeast(0))
            val idxB = ((sliceP.size - 1) * cursorBFrac).toInt().coerceIn(0, (sliceP.size - 1).coerceAtLeast(0))
            val valA = sliceP.getOrElse(idxA) { 0f }
            val valB = sliceP.getOrElse(idxB) { 0f }
            val deltaT = abs(idxB - idxA) * dtSecPerSample
            val deltaY = valB - valA
            val freqCursor = if (deltaT > 0.001f) 1f / deltaT else 0f

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonoMetricChip("Δt", "${"%.3f".format(deltaT)} s", lab.cyan, Modifier.weight(1f))
                MonoMetricChip("Δy (${primaryCh.name})", "${"%.2f".format(deltaY)}", lab.green, Modifier.weight(1f))
                MonoMetricChip("1/Δt", "${"%.1f".format(freqCursor)} Hz", lab.amber, Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Curseur A", style = MaterialTheme.typography.labelSmall, color = lab.cyan)
                    Slider(value = cursorAFrac, onValueChange = { cursorAFrac = it }, valueRange = 0f..1f)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Curseur B", style = MaterialTheme.typography.labelSmall, color = lab.green)
                    Slider(value = cursorBFrac, onValueChange = { cursorBFrac = it }, valueRange = 0f..1f)
                }
            }

            Text("Canaux affichés :", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.channels.forEach { ch ->
                    FilterChip(
                        selected = state.selectedOscilloChannels.contains(ch.id),
                        onClick = { viewModel.toggleOscilloChannel(ch.id) },
                        label = { Text(ch.name, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        LabPanelCard(
            title = "Trigger & Statistiques (${primaryCh.name})",
            subtitle = "Min / Max / Moyenne / RMS calculés en continu"
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonoMetricChip("MIN", "${"%.2f".format(primaryCh.minVal)}", lab.cyan, Modifier.weight(1f))
                MonoMetricChip("MAX", "${"%.2f".format(primaryCh.maxVal)}", lab.green, Modifier.weight(1f))
                MonoMetricChip("MOY", "${"%.2f".format(primaryCh.avgVal)}", lab.amber, Modifier.weight(1f))
                MonoMetricChip("RMS", "${"%.2f".format(primaryCh.rmsVal)}", lab.cyan, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TriggerMode.entries.forEach { m ->
                    FilterChip(
                        selected = state.triggerConfig.mode == m,
                        onClick = { viewModel.updateTrigger(m, state.triggerConfig.slope, state.triggerConfig.level, state.triggerConfig.channelId) },
                        label = { Text(m.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TriggerSlope.entries.forEach { sl ->
                    FilterChip(
                        selected = state.triggerConfig.slope == sl,
                        onClick = { viewModel.updateTrigger(state.triggerConfig.mode, sl, state.triggerConfig.level, state.triggerConfig.channelId) },
                        label = { Text(sl.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            val trigRangeMin = (primaryCh.minVal - 5f).coerceAtMost(-10f)
            val trigRangeMax = (primaryCh.maxVal + 5f).coerceAtLeast(10f)
            Text("Seuil Trigger : ${"%.1f".format(state.triggerConfig.level)} ${primaryCh.unit}", style = LabMonoStyles.readoutMedium)
            Slider(
                value = state.triggerConfig.level.coerceIn(trigRangeMin, trigRangeMax),
                onValueChange = { viewModel.updateTrigger(state.triggerConfig.mode, state.triggerConfig.slope, it, primaryCh.id) },
                valueRange = trigRangeMin..trigRangeMax
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FftSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val fft = state.fftResult

    LabPanelCard(
        title = "Analyse Spectrale FFT Radix-2",
        subtitle = "Fs = ${"%.1f".format(fft.sampleRateHz)} Hz • ${state.fftSize} points • Fenêtre ${state.fftWindow.label}",
        accentColor = lab.green
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .background(lab.bg, RoundedCornerShape(10.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                val w = size.width
                val h = size.height
                for (i in 0..8) {
                    val x = w * i / 8f
                    drawLine(lab.gridMinor, Offset(x, 0f), Offset(x, h), 1f)
                }
                for (j in 0..5) {
                    val y = h * j / 5f
                    drawLine(lab.gridMinor, Offset(0f, y), Offset(w, y), 1f)
                }
                val mags = fft.magnitudes
                if (mags.isNotEmpty()) {
                    val maxMag = (mags.maxOrNull() ?: 1f).coerceAtLeast(0.01f)
                    val barW = (w / mags.size).coerceAtLeast(2f)
                    val path = Path()
                    mags.forEachIndexed { idx, m ->
                        val x = w * idx / mags.size.toFloat()
                        val barH = (m / maxMag) * (h * 0.9f)
                        drawLine(
                            color = lab.green.copy(alpha = 0.7f),
                            start = Offset(x, h),
                            end = Offset(x, h - barH),
                            strokeWidth = barW * 0.7f
                        )
                        if (idx == 0) path.moveTo(x, h - barH) else path.lineTo(x, h - barH)
                    }
                    drawPath(path, color = lab.cyan, style = Stroke(width = 2f))
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("3 Pics Dominants Détectés", style = MaterialTheme.typography.titleSmall, color = lab.cyan)
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (fft.peaks.isEmpty()) {
                Text("En attente d'échantillons...", style = MaterialTheme.typography.bodySmall, color = lab.textMuted)
            } else {
                fft.peaks.forEachIndexed { idx, pk ->
                    MonoMetricChip(
                        label = "PIC #${idx + 1}",
                        value = "${"%.1f".format(pk.frequencyHz)} Hz (${"%.2f".format(pk.magnitude)})",
                        color = if (idx == 0) lab.green else lab.cyan,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("Taille FFT & Fenêtrage", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(256, 512, 1024).forEach { sz ->
                FilterChip(
                    selected = state.fftSize == sz,
                    onClick = { viewModel.updateFftConfig(state.fftChannelId, sz, state.fftWindow) },
                    label = { Text("$sz pts", fontFamily = JetBrainsMonoFontFamily) }
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FftWindowType.entries.forEach { win ->
                FilterChip(
                    selected = state.fftWindow == win,
                    onClick = { viewModel.updateFftConfig(state.fftChannelId, state.fftSize, win) },
                    label = { Text(win.label) }
                )
            }
        }
        Text("Canal Source FFT :", style = MaterialTheme.typography.titleSmall)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.channels.filter { !it.isVirtual }.forEach { ch ->
                FilterChip(
                    selected = state.fftChannelId == ch.id,
                    onClick = { viewModel.updateFftConfig(ch.id, state.fftSize, state.fftWindow) },
                    label = { Text(ch.name, fontFamily = JetBrainsMonoFontFamily) }
                )
            }
        }
    }
}

@Composable
private fun PidTunerSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val pid = state.pidConfig
    val sim = state.pidSimulation
    val m = sim.metrics

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabPanelCard(
            title = "Simulateur PID & Analyseur Indiciel",
            subtitle = "${pid.plantType.label} • Profil ${pid.setpointProfile.label}",
            accentColor = lab.amber
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(lab.bg, RoundedCornerShape(10.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    val w = size.width
                    val h = size.height
                    for (j in 0..4) {
                        val y = h * j / 4f
                        drawLine(lab.gridMinor, Offset(0f, y), Offset(w, y), 1f)
                    }
                    val maxY = (maxOf(pid.targetSetpoint * 1.35f, sim.response.maxOrNull() ?: 120f)).coerceAtLeast(20f)
                    val n = sim.response.size
                    if (n >= 2) {
                        val spPath = Path()
                        val yPath = Path()
                        for (i in 0 until n) {
                            val x = w * i / (n - 1).toFloat()
                            val ySp = h - (sim.setpoint[i] / maxY).coerceIn(0f, 1.05f) * h
                            val yVal = h - (sim.response[i] / maxY).coerceIn(-0.05f, 1.05f) * h
                            if (i == 0) {
                                spPath.moveTo(x, ySp); yPath.moveTo(x, yVal)
                            } else {
                                spPath.lineTo(x, ySp); yPath.lineTo(x, yVal)
                            }
                        }
                        drawPath(spPath, lab.amber, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))))
                        drawPath(yPath, lab.cyan, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonoMetricChip("T. MONTÉE", "${"%.2f".format(m.riseTimeSec)} s", lab.cyan, Modifier.weight(1f))
                MonoMetricChip("OVERSHOOT", "${"%.1f".format(m.overshootPct)} %", if (m.overshootPct > 15f) lab.red else lab.green, Modifier.weight(1f))
                MonoMetricChip("ÉTABL. ±2%", "${"%.2f".format(m.settlingTime2PctSec)} s", lab.amber, Modifier.weight(1f))
                MonoMetricChip("ERR STAT.", "${"%.2f".format(m.steadyStateError)}", lab.cyan, Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PidPlantType.entries.forEach { plant ->
                    FilterChip(
                        selected = pid.plantType == plant,
                        onClick = { viewModel.updatePidConfig(plantType = plant) },
                        label = { Text(plant.label) }
                    )
                }
                SetpointProfile.entries.forEach { prof ->
                    FilterChip(
                        selected = pid.setpointProfile == prof,
                        onClick = { viewModel.updatePidConfig(profile = prof) },
                        label = { Text(prof.label) }
                    )
                }
            }

            PidSliderRow("Kp (Prop.)", pid.kp, 0f..6f) { viewModel.updatePidConfig(kp = it) }
            PidSliderRow("Ki (Int.)", pid.ki, 0f..5f) { viewModel.updatePidConfig(ki = it) }
            PidSliderRow("Kd (Dér.)", pid.kd, 0f..1.5f) { viewModel.updatePidConfig(kd = it) }
            PidSliderRow("Consigne", pid.targetSetpoint, 20f..150f) { viewModel.updatePidConfig(target = it) }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Anti-Windup intégral", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = pid.antiWindup, onCheckedChange = { viewModel.updatePidConfig(antiWindup = it) })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Boucle Live active (active E-STOP)", style = MaterialTheme.typography.bodyMedium, color = lab.amber)
                Switch(checked = pid.isLiveLoopActive, onCheckedChange = { viewModel.updatePidConfig(liveLoop = it) })
            }
        }
    }
}

@Composable
private fun PidSliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(86.dp))
        Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.weight(1f))
        Text("${"%.2f".format(value)}", style = LabMonoStyles.readoutMedium, modifier = Modifier.width(54.dp))
    }
}

@Composable
private fun FiltersAndVirtualSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabPanelCard(
            title = "Canaux Virtuels Calculés en Direct",
            subtitle = "Formules temps réel dérivées des capteurs physiques",
            accentColor = lab.green
        ) {
            state.channels.filter { it.isVirtual }.forEach { ch ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = lab.surfaceElevated,
                    border = BorderStroke(1.dp, lab.border),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${ch.name} (${ch.virtualFormula?.label ?: ""})", style = MaterialTheme.typography.titleSmall)
                            Text("Formule : ${ch.virtualFormula?.expression ?: ""}", style = MaterialTheme.typography.labelSmall, color = lab.textMuted)
                        }
                        Text("${"%.2f".format(ch.latestFiltered)} ${ch.unit}", style = LabMonoStyles.readoutMedium, color = lab.green)
                    }
                }
            }
        }

        LabPanelCard(
            title = "Banc de Filtres Numériques",
            subtitle = "Appliquez un filtre sur le canal principal ${state.fftChannelId}"
        ) {
            val targetCh = state.channels.firstOrNull { it.id == state.fftChannelId } ?: state.channels.first()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChannelFilterType.entries.forEach { f ->
                    FilterChip(
                        selected = targetCh.filterType == f,
                        onClick = { viewModel.updateChannelCalibrationAndFilter(targetCh.id, targetCh.scaleA, targetCh.offsetB, f, targetCh.filterAlpha) },
                        label = { Text("${f.label} sur ${targetCh.name}") }
                    )
                }
            }
        }
    }
}
