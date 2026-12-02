package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.engine.PidAndRoboticsEngine
import com.example.domain.model.AttitudeInputMode
import com.example.domain.model.UserProfileMode
import com.example.ui.components.DiscoveryHintCard
import com.example.ui.components.LabPanelCard
import com.example.ui.components.MonoMetricChip
import com.example.ui.theme.LabMonoStyles
import com.example.ui.theme.LocalLabColors
import com.example.ui.viewmodel.LabUiState
import com.example.ui.viewmodel.SEIoTLabViewModel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VisionRoboticsScreen(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Cube 3D IMU", "Odométrie & Radar", "Bras Cinématique")
    val isDiscovery = state.profileMode == UserProfileMode.DECOUVERTE

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    text = { Text(title, maxLines = 1, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("vision_tab_$idx")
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
                        0 -> "Comparez l'orientation IMU brute (qui dérive et tremble) avec la pose fusionnée (filtre complémentaire / quaternions) sur le châssis 3D."
                        1 -> "L'odométrie calcule la position (x, y, θ) à partir des vitesses de roues gauche/droite ; le radar polaire 360° repère les obstacles."
                        else -> "En Cinématique Directe vous réglez les angles q1, q2, q3 ; en Cinématique Inverse, touchez le canevas pour placer la cible (x, y)."
                    }
                )
            }

            when (tab) {
                0 -> item { Imu3DCubeSection(state, viewModel) }
                1 -> item { OdometryAndRadarSection(state, viewModel) }
                else -> item { ArmKinematicsSection(state, viewModel) }
            }
        }
    }
}

@Composable
private fun Imu3DCubeSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val pose = state.imuPose
    val useQuat = state.attitudeMode == AttitudeInputMode.QUATERNION

    LabPanelCard(
        title = "Châssis 3D IMU / AHRS Temps Réel",
        subtitle = "Projection matricielle 3D • ${state.attitudeMode.label}",
        accentColor = lab.cyan
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AttitudeInputMode.entries.forEach { m ->
                FilterChip(
                    selected = state.attitudeMode == m,
                    onClick = { viewModel.setAttitudeMode(m) },
                    label = { Text(m.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Comparer Brut (bruité) vs Fusionné", style = MaterialTheme.typography.bodySmall)
            Switch(checked = state.compareRawVsFused, onCheckedChange = viewModel::setCompareRawVsFused)
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.compareRawVsFused) {
                CubeViewport(
                    title = "BRUT (Dérive)",
                    roll = pose.rawRollDeg,
                    pitch = pose.rawPitchDeg,
                    yaw = pose.rawYawDeg,
                    useQuat = false,
                    qw = pose.qw, qx = pose.qx, qy = pose.qy, qz = pose.qz,
                    accent = lab.amber,
                    modifier = Modifier.weight(1f).height(200.dp)
                )
            }
            CubeViewport(
                title = "FUSIONNÉ (AHRS)",
                roll = pose.fusedRollDeg,
                pitch = pose.fusedPitchDeg,
                yaw = pose.fusedYawDeg,
                useQuat = useQuat,
                qw = pose.qw, qx = pose.qx, qy = pose.qy, qz = pose.qz,
                accent = lab.cyan,
                modifier = Modifier.weight(1f).height(200.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MonoMetricChip("ROLL", "${"%.1f".format(pose.fusedRollDeg)}°", lab.red, Modifier.weight(1f))
            MonoMetricChip("PITCH", "${"%.1f".format(pose.fusedPitchDeg)}°", lab.green, Modifier.weight(1f))
            MonoMetricChip("YAW", "${"%.1f".format(pose.fusedYawDeg)}°", lab.cyan, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "q = [w=${"%.2f".format(pose.qw)}, x=${"%.2f".format(pose.qx)}, y=${"%.2f".format(pose.qy)}, z=${"%.2f".format(pose.qz)}]",
            style = LabMonoStyles.codeBlock,
            color = lab.textMuted
        )
    }
}

@Composable
private fun CubeViewport(
    title: String,
    roll: Float,
    pitch: Float,
    yaw: Float,
    useQuat: Boolean,
    qw: Float,
    qx: Float,
    qy: Float,
    qz: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    Box(modifier = modifier.background(lab.bg, RoundedCornerShape(10.dp))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scale = size.minDimension * 0.24f
            val (faces, axes) = PidAndRoboticsEngine.project3DCube(
                roll, pitch, yaw, useQuat, qw, qx, qy, qz, size.width, size.height, scale
            )
            faces.forEach { face ->
                if (face.points.size >= 4) {
                    val p = Path().apply {
                        moveTo(face.points[0].first, face.points[0].second)
                        for (i in 1 until face.points.size) lineTo(face.points[i].first, face.points[i].second)
                        close()
                    }
                    val fillCol = if (face.faceIndex == 1) lab.green.copy(alpha = 0.28f) else accent.copy(alpha = 0.14f)
                    drawPath(p, fillCol)
                    drawPath(p, if (face.faceIndex == 1) lab.green else accent, style = Stroke(2f))
                }
            }
            axes.forEach { ax ->
                val c = when (ax.axisIndex) {
                    0 -> lab.red
                    1 -> lab.green
                    else -> lab.cyan
                }
                drawLine(c, Offset(ax.x1, ax.y1), Offset(ax.x2, ax.y2), 3f, StrokeCap.Round)
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
        )
    }
}

@Composable
private fun OdometryAndRadarSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val rM = state.wheelRadiusCm / 100f
    val lM = (state.wheelBaseCm / 100f).coerceAtLeast(0.05f)
    val vLin = rM * (state.omegaLeft + state.omegaRight) / 2f
    val wAng = rM * (state.omegaRight - state.omegaLeft) / lM

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabPanelCard(
            title = "Odométrie 2D & Base Différentielle",
            subtitle = "Trajectoire réelle (cyan) vs consigne carrée (ambre)",
            accentColor = lab.cyan,
            trailing = {
                OutlinedButton(onClick = viewModel::resetOdometry) { Text("RAZ") }
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(lab.bg, RoundedCornerShape(10.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val pxPerM = size.minDimension / 6.5f

                    drawLine(lab.gridMinor, Offset(cx, 0f), Offset(cx, size.height), 1.5f)
                    drawLine(lab.gridMinor, Offset(0f, cy), Offset(size.width, cy), 1.5f)

                    // Consigne carrée
                    val tPath = Path()
                    state.targetPath.forEachIndexed { idx, pt ->
                        val sx = cx + (pt.x - 0.75f) * pxPerM
                        val sy = cy - (pt.y - 0.75f) * pxPerM
                        if (idx == 0) tPath.moveTo(sx, sy) else tPath.lineTo(sx, sy)
                    }
                    drawPath(tPath, lab.amber.copy(alpha = 0.5f), style = Stroke(2f))

                    // Trajectoire odométrique
                    if (state.odomPath.size >= 2) {
                        val oPath = Path()
                        state.odomPath.forEachIndexed { idx, pt ->
                            val sx = cx + pt.x * pxPerM
                            val sy = cy - pt.y * pxPerM
                            if (idx == 0) oPath.moveTo(sx, sy) else oPath.lineTo(sx, sy)
                        }
                        drawPath(oPath, lab.cyan, style = Stroke(3f, cap = StrokeCap.Round))
                    }
                    val last = state.odomPath.lastOrNull()
                    if (last != null) {
                        val rx = cx + last.x * pxPerM
                        val ry = cy - last.y * pxPerM
                        drawCircle(lab.green, 10f, Offset(rx, ry))
                        drawLine(
                            lab.green,
                            Offset(rx, ry),
                            Offset(rx + 20f * cos(last.thetaRad), ry - 20f * sin(last.thetaRad)),
                            3f
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonoMetricChip("v calculé", "${"%.2f".format(vLin)} m/s", lab.cyan, Modifier.weight(1f))
                MonoMetricChip("ω calculé", "${"%.2f".format(wAng)} rad/s", lab.green, Modifier.weight(1f))
                val last = state.odomPath.lastOrNull()
                MonoMetricChip("POSE (x,y)", "${"%.2f".format(last?.x ?: 0f)}, ${"%.2f".format(last?.y ?: 0f)}", lab.amber, Modifier.weight(1f))
            }

            DriveSlider("ω Gauche (rad/s)", state.omegaLeft, -10f..10f) {
                viewModel.updateDiffDriveParams(state.wheelRadiusCm, state.wheelBaseCm, it, state.omegaRight)
            }
            DriveSlider("ω Droite (rad/s)", state.omegaRight, -10f..10f) {
                viewModel.updateDiffDriveParams(state.wheelRadiusCm, state.wheelBaseCm, state.omegaLeft, it)
            }
            DriveSlider("Entraxe L (cm)", state.wheelBaseCm, 10f..45f) {
                viewModel.updateDiffDriveParams(state.wheelRadiusCm, it, state.omegaLeft, state.omegaRight)
            }
        }

        LabPanelCard(
            title = "Radar Polaire 2D (LiDAR / Ultrason)",
            subtitle = "Obstacle le plus proche : ${"%.1f".format(state.minObstacleCm)} cm",
            accentColor = if (state.minObstacleCm < 30f) lab.red else lab.green
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(lab.bg, RoundedCornerShape(10.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxR = size.minDimension / 2f - 8f
                    listOf(0.33f, 0.66f, 1f).forEach { frac ->
                        drawCircle(lab.gridMinor, maxR * frac, Offset(cx, cy), style = Stroke(1.2f))
                    }
                    state.polarScan.forEach { pt ->
                        val rad = pt.angleDeg * PI.toFloat() / 180f
                        val norm = (pt.distanceCm / 220f).coerceIn(0f, 1f) * maxR
                        val px = cx + norm * cos(rad)
                        val py = cy - norm * sin(rad)
                        val col = if (pt.distanceCm < 45f) lab.red else lab.green
                        drawLine(col.copy(alpha = 0.25f), Offset(cx, cy), Offset(px, py), 1.5f)
                        drawCircle(col, 4.5f, Offset(px, py))
                    }
                    drawCircle(lab.cyan, 7f, Offset(cx, cy))
                }
            }
        }
    }
}

@Composable
private fun DriveSlider(label: String, v: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(105.dp))
        Slider(value = v, onValueChange = onChange, valueRange = range, modifier = Modifier.weight(1f))
        Text("${"%.1f".format(v)}", style = LabMonoStyles.readoutMedium, modifier = Modifier.width(46.dp))
    }
}

@Composable
private fun ArmKinematicsSection(
    state: LabUiState,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val sol = state.armSolution
    val totalReach = if (state.armDof >= 3) (state.armL1 + state.armL2 + state.armL3) else (state.armL1 + state.armL2)

    LabPanelCard(
        title = "Bras Robotique Planaire (${state.armDof} DDL)",
        subtitle = if (state.armIkMode) "Mode Cinématique Inverse : glissez la cible sur le canevas" else "Mode Cinématique Directe : réglez les angles",
        accentColor = if (sol.outOfReach) lab.red else lab.green
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = state.armDof == 2, onClick = { viewModel.updateArmConfig(2, state.armIkMode, state.armQ1Deg, state.armQ2Deg, state.armQ3Deg) }, label = { Text("2 DDL") })
            FilterChip(selected = state.armDof == 3, onClick = { viewModel.updateArmConfig(3, state.armIkMode, state.armQ1Deg, state.armQ2Deg, state.armQ3Deg) }, label = { Text("3 DDL") })
            FilterChip(selected = state.armIkMode, onClick = { viewModel.updateArmConfig(state.armDof, !state.armIkMode, state.armQ1Deg, state.armQ2Deg, state.armQ3Deg) }, label = { Text(if (state.armIkMode) "IK Tactile" else "FK Directe") })
        }

        if (sol.outOfReach) {
            Text("ALERTE : Cible hors d'atteinte (rayon max = ${"%.2f".format(totalReach)} m)", style = MaterialTheme.typography.labelLarge, color = lab.red)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .background(lab.bg, RoundedCornerShape(10.dp))
                .pointerInput(state.armDof) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height * 0.78f
                        val scale = minOf(size.width, size.height) * 0.32f
                        val tx = (change.position.x - cx) / scale
                        val ty = (cy - change.position.y) / scale
                        viewModel.dragArmTarget(tx, ty)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height * 0.78f
                val scale = size.minDimension * 0.32f

                // Cercle d'atteinte maximale
                drawCircle(lab.gridMajor, totalReach * scale, Offset(cx, cy), style = Stroke(1.5f))
                drawLine(lab.gridMinor, Offset(0f, cy), Offset(size.width, cy), 1.5f)
                drawLine(lab.gridMinor, Offset(cx, 0f), Offset(cx, size.height), 1.5f)

                val pts = sol.joints.map { Offset(cx + it.first * scale, cy - it.second * scale) }
                for (i in 0 until pts.size - 1) {
                    drawLine(if (i == 0) lab.cyan else lab.green, pts[i], pts[i + 1], 10f, StrokeCap.Round)
                    drawCircle(lab.amber, 8f, pts[i])
                }
                pts.lastOrNull()?.let { drawCircle(lab.cyan, 11f, it) }

                if (state.armIkMode) {
                    val tx = cx + state.armTargetX * scale
                    val ty = cy - state.armTargetY * scale
                    drawCircle(if (sol.outOfReach) lab.red else lab.amber, 14f, Offset(tx, ty), style = Stroke(3f))
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MonoMetricChip("q1", "${"%.1f".format(sol.q1Deg)}°", lab.cyan, Modifier.weight(1f))
            MonoMetricChip("q2", "${"%.1f".format(sol.q2Deg)}°", lab.green, Modifier.weight(1f))
            if (state.armDof >= 3) {
                MonoMetricChip("q3", "${"%.1f".format(sol.q3Deg)}°", lab.amber, Modifier.weight(1f))
            }
        }

        if (!state.armIkMode) {
            DriveSlider("Angle q1 (°)", state.armQ1Deg, -150f..150f) {
                viewModel.updateArmConfig(state.armDof, false, it, state.armQ2Deg, state.armQ3Deg)
            }
            DriveSlider("Angle q2 (°)", state.armQ2Deg, -150f..150f) {
                viewModel.updateArmConfig(state.armDof, false, state.armQ1Deg, it, state.armQ3Deg)
            }
            if (state.armDof >= 3) {
                DriveSlider("Angle q3 (°)", state.armQ3Deg, -150f..150f) {
                    viewModel.updateArmConfig(state.armDof, false, state.armQ1Deg, state.armQ2Deg, it)
                }
            }
        }
    }
}
