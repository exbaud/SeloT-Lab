package com.example.domain.engine

import com.example.domain.model.PidConfig
import com.example.domain.model.PidMetrics
import com.example.domain.model.PidPlantType
import com.example.domain.model.PidSimulationResult
import com.example.domain.model.PolarScanPoint
import com.example.domain.model.SetpointProfile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class ProjectedCubeFace(
    val points: List<Pair<Float, Float>>,
    val depth: Float,
    val faceIndex: Int
)

data class ProjectedAxis(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val label: String,
    val axisIndex: Int
)

data class ArmPoseSolution(
    val q1Deg: Float,
    val q2Deg: Float,
    val q3Deg: Float,
    val joints: List<Pair<Float, Float>>,
    val outOfReach: Boolean
)

object PidAndRoboticsEngine {

    /**
     * Simulateur PID en boucle fermée (Moteur CC ou Système Thermique) avec calcul des métriques indicielles.
     */
    fun simulatePid(config: PidConfig, durationSec: Float = 5.0f): PidSimulationResult {
        val dt = 0.01f
        val steps = (durationSec / dt).toInt().coerceIn(100, 1000)

        val times = ArrayList<Float>(steps)
        val setpoints = ArrayList<Float>(steps)
        val responses = ArrayList<Float>(steps)
        val efforts = ArrayList<Float>(steps)

        var y = 0f
        var dy = 0f
        var integral = 0f
        var prevErr = 0f

        val uMax = 240f
        val target = config.targetSetpoint

        for (i in 0 until steps) {
            val t = i * dt
            val sp = when (config.setpointProfile) {
                SetpointProfile.STEP -> if (t >= 0.2f) target else 0f
                SetpointProfile.TRAPEZOIDAL_RAMP -> {
                    when {
                        t < 0.2f -> 0f
                        t < 1.4f -> target * ((t - 0.2f) / 1.2f)
                        else -> target
                    }
                }
                SetpointProfile.S_CURVE -> {
                    val u = ((t - 0.2f) / 1.4f).coerceIn(0f, 1f)
                    target * (u * u * (3f - 2f * u))
                }
            }

            val err = sp - y
            val pTerm = config.kp * err
            val candIntegral = integral + err * dt
            val dTerm = config.kd * ((err - prevErr) / dt)
            val rawU = pTerm + config.ki * candIntegral + dTerm
            val satU = rawU.coerceIn(-uMax, uMax)

            // Anti-windup par clamping conditionnel
            if (!config.antiWindup || abs(rawU) < uMax || (err * rawU) <= 0f) {
                integral = candIntegral.coerceIn(-500f, 500f)
            }

            // Dynamique du procédé
            when (config.plantType) {
                PidPlantType.DC_MOTOR -> {
                    // Modèle 2e ordre sous-amorti représentatif d'un moteur CC avec inertie + frottement
                    val accel = (satU * 1.45f - 2.6f * dy - 1.2f * y)
                    dy += accel * dt
                    y += dy * dt
                }
                PidPlantType.THERMAL_NODE -> {
                    // Modèle thermique 1er ordre + inertie capteur
                    val tau = 0.85f
                    val targetTemp = satU * 0.95f
                    val dTemp = (targetTemp - y) / tau
                    y += dTemp * dt
                }
            }

            prevErr = err
            times.add(t)
            setpoints.add(sp)
            responses.add(y)
            efforts.add(satU)
        }

        val metrics = computeStepMetrics(times, responses, target)
        return PidSimulationResult(times, setpoints, responses, efforts, metrics)
    }

    private fun computeStepMetrics(times: List<Float>, y: List<Float>, target: Float): PidMetrics {
        if (times.isEmpty() || abs(target) < 1e-3f) return PidMetrics()
        val y10 = 0.1f * target
        val y90 = 0.9f * target
        var t10: Float? = null
        var t90: Float? = null
        var peak = Float.NEGATIVE_INFINITY

        for (i in y.indices) {
            val v = y[i]
            if (v > peak) peak = v
            if (t10 == null && v >= y10) t10 = times[i]
            if (t90 == null && v >= y90) t90 = times[i]
        }

        val riseTime = if (t10 != null && t90 != null) (t90 - t10).coerceAtLeast(0f) else 0f
        val overshoot = (((peak - target) / target) * 100f).coerceAtLeast(0f)

        var settle2 = times.last()
        var settle5 = times.last()
        for (i in y.indices.reversed()) {
            if (abs(y[i] - target) > 0.02f * abs(target)) {
                settle2 = times.getOrElse(i + 1) { times.last() }
                break
            }
            if (i == 0) settle2 = 0f
        }
        for (i in y.indices.reversed()) {
            if (abs(y[i] - target) > 0.05f * abs(target)) {
                settle5 = times.getOrElse(i + 1) { times.last() }
                break
            }
            if (i == 0) settle5 = 0f
        }

        val steadyErr = abs(target - y.last())
        return PidMetrics(
            riseTimeSec = riseTime,
            overshootPct = overshoot,
            settlingTime2PctSec = settle2,
            settlingTime5PctSec = settle5,
            steadyStateError = steadyErr
        )
    }

    /**
     * Projection 3D d'un châssis parallélépipédique IMU + repère XYZ par angles d'Euler ou Quaternions.
     */
    fun project3DCube(
        rollDeg: Float,
        pitchDeg: Float,
        yawDeg: Float,
        useQuaternion: Boolean,
        qw: Float = 1f,
        qx: Float = 0f,
        qy: Float = 0f,
        qz: Float = 0f,
        width: Float,
        height: Float,
        scale: Float
    ): Pair<List<ProjectedCubeFace>, List<ProjectedAxis>> {
        val rotMatrix = if (useQuaternion) {
            quaternionToMatrix(qw, qx, qy, qz)
        } else {
            eulerToMatrix(rollDeg, pitchDeg, yawDeg)
        }

        // Châssis 3D robotique (allongé sur l'axe avant Z)
        val hx = 0.95f
        val hy = 0.36f
        val hz = 1.35f
        val verts = listOf(
            floatArrayOf(-hx, -hy, -hz), // 0
            floatArrayOf(hx, -hy, -hz),  // 1
            floatArrayOf(hx, hy, -hz),   // 2
            floatArrayOf(-hx, hy, -hz),  // 3
            floatArrayOf(-hx, -hy, hz),  // 4
            floatArrayOf(hx, -hy, hz),   // 5
            floatArrayOf(hx, hy, hz),    // 6
            floatArrayOf(-hx, hy, hz)    // 7
        )

        val transformed = verts.map { rotatePoint(it, rotMatrix) }
        val projected = transformed.map { projectPoint(it, width, height, scale) }

        val facesIdx = listOf(
            listOf(0, 1, 2, 3), // Arrière
            listOf(4, 5, 6, 7), // Avant (nez robot)
            listOf(0, 1, 5, 4), // Dessous
            listOf(2, 3, 7, 6), // Dessus
            listOf(0, 3, 7, 4), // Gauche
            listOf(1, 2, 6, 5)  // Droite
        )

        val faces = facesIdx.mapIndexed { idx, list ->
            val avgDepth = list.map { transformed[it][2] }.average().toFloat()
            ProjectedCubeFace(
                points = list.map { projected[it] },
                depth = avgDepth,
                faceIndex = idx
            )
        }.sortedBy { it.depth }

        val origin = projectPoint(floatArrayOf(0f, 0f, 0f), width, height, scale)
        val axX = projectPoint(rotatePoint(floatArrayOf(1.7f, 0f, 0f), rotMatrix), width, height, scale)
        val axY = projectPoint(rotatePoint(floatArrayOf(0f, 1.4f, 0f), rotMatrix), width, height, scale)
        val axZ = projectPoint(rotatePoint(floatArrayOf(0f, 0f, 2.0f), rotMatrix), width, height, scale)

        val axes = listOf(
            ProjectedAxis(origin.first, origin.second, axX.first, axX.second, "X", 0),
            ProjectedAxis(origin.first, origin.second, axY.first, axY.second, "Y", 1),
            ProjectedAxis(origin.first, origin.second, axZ.first, axZ.second, "Z", 2)
        )

        return faces to axes
    }

    private fun eulerToMatrix(rollDeg: Float, pitchDeg: Float, yawDeg: Float): FloatArray {
        val r = (rollDeg * PI / 180.0).toFloat()
        val p = (pitchDeg * PI / 180.0).toFloat()
        val y = (yawDeg * PI / 180.0).toFloat()
        val cr = cos(r); val sr = sin(r)
        val cp = cos(p); val sp = sin(p)
        val cy = cos(y); val sy = sin(y)
        return floatArrayOf(
            cy * cp, cy * sp * sr - sy * cr, cy * sp * cr + sy * sr,
            sy * cp, sy * sp * sr + cy * cr, sy * sp * cr - cy * sr,
            -sp, cp * sr, cp * cr
        )
    }

    private fun quaternionToMatrix(w: Float, x: Float, y: Float, z: Float): FloatArray {
        val norm = sqrt(w * w + x * x + y * y + z * z).coerceAtLeast(1e-5f)
        val nw = w / norm; val nx = x / norm; val ny = y / norm; val nz = z / norm
        return floatArrayOf(
            1 - 2 * (ny * ny + nz * nz), 2 * (nx * ny - nz * nw), 2 * (nx * nz + ny * nw),
            2 * (nx * ny + nz * nw), 1 - 2 * (nx * nx + nz * nz), 2 * (ny * nz - nx * nw),
            2 * (nx * nz - ny * nw), 2 * (ny * nz + nx * nw), 1 - 2 * (nx * nx + ny * ny)
        )
    }

    private fun rotatePoint(p: FloatArray, m: FloatArray): FloatArray {
        return floatArrayOf(
            m[0] * p[0] + m[1] * p[1] + m[2] * p[2],
            m[3] * p[0] + m[4] * p[1] + m[5] * p[2],
            m[6] * p[0] + m[7] * p[1] + m[8] * p[2]
        )
    }

    private fun projectPoint(p: FloatArray, width: Float, height: Float, scale: Float): Pair<Float, Float> {
        val camDist = 5.2f
        val z = (camDist - p[2]).coerceAtLeast(1.2f)
        val factor = (camDist / z) * scale
        val sx = width / 2f + p[0] * factor
        val sy = height / 2f - p[1] * factor
        return sx to sy
    }

    /**
     * Génère un balayage Radar/LiDAR polaire 2D réaliste avec obstacles dynamiques.
     */
    fun generatePolarLidarScan(phaseRad: Float): List<PolarScanPoint> {
        val pts = ArrayList<PolarScanPoint>(72)
        for (deg in 0 until 360 step 5) {
            val rad = deg * PI.toFloat() / 180f
            // Enceinte rectangulaire simulée + 2 obstacles mobiles
            var dist = (175f + 25f * cos(rad * 2f)).coerceIn(60f, 220f)
            // Obstacle 1 autour de 35°
            val obs1Angle = 35f + 15f * sin(phaseRad * 0.4f)
            val d1 = abs(((deg - obs1Angle + 540f) % 360f) - 180f)
            if (d1 < 14f) {
                dist = minOf(dist, 34f + d1 * 2.1f)
            }
            // Obstacle 2 autour de 210°
            val obs2Angle = 210f
            val d2 = abs(((deg - obs2Angle + 540f) % 360f) - 180f)
            if (d2 < 18f) {
                dist = minOf(dist, 68f + d2 * 1.8f)
            }
            pts.add(PolarScanPoint(deg.toFloat(), dist))
        }
        return pts
    }

    /**
     * Cinématique directe pour bras planaire 2 ou 3 DDL.
     */
    fun solvePlanarArmFK(
        l1: Float,
        l2: Float,
        l3: Float,
        q1Deg: Float,
        q2Deg: Float,
        q3Deg: Float,
        dof: Int
    ): ArmPoseSolution {
        val r1 = q1Deg * PI.toFloat() / 180f
        val r2 = (q1Deg + q2Deg) * PI.toFloat() / 180f
        val r3 = (q1Deg + q2Deg + q3Deg) * PI.toFloat() / 180f

        val x1 = l1 * cos(r1)
        val y1 = l1 * sin(r1)
        val x2 = x1 + l2 * cos(r2)
        val y2 = y1 + l2 * sin(r2)
        val joints = if (dof >= 3) {
            val x3 = x2 + l3 * cos(r3)
            val y3 = y2 + l3 * sin(r3)
            listOf(0f to 0f, x1 to y1, x2 to y2, x3 to y3)
        } else {
            listOf(0f to 0f, x1 to y1, x2 to y2)
        }
        return ArmPoseSolution(q1Deg, q2Deg, q3Deg, joints, outOfReach = false)
    }

    /**
     * Cinématique inverse analytique (2 DDL) / poignet orienté (3 DDL) vers la cible (targetX, targetY).
     */
    fun solvePlanarArmIK(
        targetX: Float,
        targetY: Float,
        l1: Float,
        l2: Float,
        l3: Float,
        dof: Int
    ): ArmPoseSolution {
        val totalMax = if (dof >= 3) (l1 + l2 + l3) else (l1 + l2)
        val distTotal = hypot(targetX, targetY)
        val outOfReach = distTotal > totalMax * 0.995f || distTotal < abs(l1 - l2) * 0.6f

        val wristX: Float
        val wristY: Float
        val phi = atan2(targetY, targetX)

        if (dof >= 3) {
            // Maintien du poignet aligné sur le vecteur cible pour résolution analytique propre
            val effL3 = l3.coerceAtMost(distTotal * 0.45f)
            wristX = targetX - effL3 * cos(phi)
            wristY = targetY - effL3 * sin(phi)
        } else {
            wristX = targetX
            wristY = targetY
        }

        val maxReach12 = (l1 + l2) * 0.995f
        val minReach12 = abs(l1 - l2) + 0.05f
        var wx = wristX
        var wy = wristY
        val wd = hypot(wx, wy).coerceAtLeast(1e-4f)
        if (wd > maxReach12) {
            wx = wx / wd * maxReach12
            wy = wy / wd * maxReach12
        } else if (wd < minReach12) {
            wx = wx / wd * minReach12
            wy = wy / wd * minReach12
        }

        val r2 = wx * wx + wy * wy
        val cosQ2 = ((r2 - l1 * l1 - l2 * l2) / (2f * l1 * l2)).coerceIn(-1f, 1f)
        val q2 = acos(cosQ2) // coude vers le bas / positif
        val k1 = l1 + l2 * cos(q2)
        val k2 = l2 * sin(q2)
        val q1 = atan2(wy, wx) - atan2(k2, k1)

        val q1Deg = (q1 * 180f / PI.toFloat())
        val q2Deg = (q2 * 180f / PI.toFloat())
        val q3Deg = if (dof >= 3) ((phi * 180f / PI.toFloat()) - q1Deg - q2Deg) else 0f

        val fk = solvePlanarArmFK(l1, l2, l3, q1Deg, q2Deg, q3Deg, dof)
        return fk.copy(outOfReach = outOfReach)
    }
}
