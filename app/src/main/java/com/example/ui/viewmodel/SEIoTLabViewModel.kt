package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.hardware.ExportArtifact
import com.example.data.hardware.ExportFormat
import com.example.data.hardware.ExportManager
import com.example.data.hardware.HardwareTelemetryBridge
import com.example.data.local.LabDatabase
import com.example.data.local.LabMarkerEntity
import com.example.data.local.LabRepository
import com.example.data.local.LabSessionEntity
import com.example.domain.engine.ArmPoseSolution
import com.example.domain.engine.PidAndRoboticsEngine
import com.example.domain.engine.ProtocolAndCyberEngine
import com.example.domain.engine.SignalProcessingEngine
import com.example.domain.model.AcquisitionSourceType
import com.example.domain.model.AttitudeInputMode
import com.example.domain.model.AutomateRule
import com.example.domain.model.BenchWaveformType
import com.example.domain.model.ChannelFilterType
import com.example.domain.model.DecodedFrameResult
import com.example.domain.model.DemoScenario
import com.example.domain.model.FftResult
import com.example.domain.model.FftWindowType
import com.example.domain.model.FirmwareLanguage
import com.example.domain.model.HardwareDeviceEntry
import com.example.domain.model.ImuPose
import com.example.domain.model.LabModule
import com.example.domain.model.McuBoardType
import com.example.domain.model.NetworkProtocol
import com.example.domain.model.OdometryPoint
import com.example.domain.model.PhoneHardwareAudit
import com.example.domain.model.PidConfig
import com.example.domain.model.PidPlantType
import com.example.domain.model.PidSimulationResult
import com.example.domain.model.PolarScanPoint
import com.example.domain.model.ProtocolFormat
import com.example.domain.model.SecurityAuditFinding
import com.example.domain.model.SetpointProfile
import com.example.domain.model.TelemetryChannel
import com.example.domain.model.TimingMetrics
import com.example.domain.model.TriggerConfig
import com.example.domain.model.TriggerMode
import com.example.domain.model.TriggerSlope
import com.example.domain.model.UserProfileMode
import com.example.domain.model.VirtualFormulaType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class LabUiState(
    val showSplash: Boolean = true,
    val showPermissionPrompt: Boolean = false,
    val darkTheme: Boolean = true,
    val profileMode: UserProfileMode = UserProfileMode.INGENIEUR,
    val activeModule: LabModule = LabModule.ACQUISITION,
    val activeScenario: DemoScenario = DemoScenario.PID_DC_MOTOR,
    val showAboutDialog: Boolean = false,
    val showScenariosSheet: Boolean = false,

    // Acquisition & Télémétrie
    val isAcquiring: Boolean = true,
    val sourceType: AcquisitionSourceType = AcquisitionSourceType.SIMULATOR,
    val usbBaudRate: Int = 115200,
    val networkProtocol: NetworkProtocol = NetworkProtocol.WEBSOCKET,
    val networkUrl: String = NetworkProtocol.WEBSOCKET.defaultUrl,
    val networkPort: Int = NetworkProtocol.WEBSOCKET.defaultPort,
    val networkTopic: String = "/robot/telemetry",
    val channels: List<TelemetryChannel> = defaultChannels(),
    val timingMetrics: TimingMetrics = TimingMetrics(),
    val rxLogs: List<String> = listOf("[INIT] Moteur télémétrie 60 Hz prêt."),
    val txLogs: List<String> = emptyList(),
    val slider1Label: String = "KP",
    val slider1Value: Float = 1.6f,
    val slider2Label: String = "KI",
    val slider2Value: Float = 0.85f,
    val slider3Label: String = "KD",
    val slider3Value: Float = 0.14f,
    val joystickV: Float = 0f,
    val joystickOmega: Float = 0f,
    val eStopTemplate: String = "STOP",
    val eStopTriggered: Boolean = false,
    val discoveredDevices: List<HardwareDeviceEntry> = emptyList(),
    val transportStatus: String = "Simulateur réaliste actif (60 Hz)",

    // Oscillo, FFT & PID
    val selectedOscilloChannels: Set<String> = setOf("PID_OUT", "SETPOINT", "V_BAT"),
    val triggerConfig: TriggerConfig = TriggerConfig(channelId = "PID_OUT", level = 50f),
    val fftChannelId: String = "AX",
    val fftSize: Int = 256,
    val fftWindow: FftWindowType = FftWindowType.HANN,
    val fftResult: FftResult = FftResult(),
    val pidConfig: PidConfig = PidConfig(),
    val pidSimulation: PidSimulationResult = PidAndRoboticsEngine.simulatePid(PidConfig()),

    // Vision 2D/3D & Cinématique
    val attitudeMode: AttitudeInputMode = AttitudeInputMode.EULER,
    val compareRawVsFused: Boolean = true,
    val imuPose: ImuPose = ImuPose(),
    val odomPath: List<OdometryPoint> = listOf(OdometryPoint(0f, 0f, 0f)),
    val targetPath: List<OdometryPoint> = listOf(
        OdometryPoint(0f, 0f, 0f),
        OdometryPoint(1.5f, 0f, 0f),
        OdometryPoint(1.5f, 1.5f, 1.57f),
        OdometryPoint(0f, 1.5f, 3.14f),
        OdometryPoint(0f, 0f, -1.57f)
    ),
    val wheelRadiusCm: Float = 5.0f,
    val wheelBaseCm: Float = 22.0f,
    val omegaLeft: Float = 4.2f,
    val omegaRight: Float = 4.5f,
    val polarScan: List<PolarScanPoint> = PidAndRoboticsEngine.generatePolarLidarScan(0f),
    val minObstacleCm: Float = 36f,
    val armDof: Int = 2,
    val armL1: Float = 1.1f,
    val armL2: Float = 0.9f,
    val armL3: Float = 0.6f,
    val armQ1Deg: Float = 35f,
    val armQ2Deg: Float = 48f,
    val armQ3Deg: Float = -20f,
    val armIkMode: Boolean = true,
    val armTargetX: Float = 1.25f,
    val armTargetY: Float = 0.95f,
    val armSolution: ArmPoseSolution = PidAndRoboticsEngine.solvePlanarArmIK(1.25f, 0.95f, 1.1f, 0.9f, 0.6f, 2),

    // Banc, MCU, Phone & Automate
    val pwmFreqHz: Float = 50f,
    val pwmPulseUs: Float = 1500f,
    val pwmArmed: Boolean = false,
    val stepMotorStepsPerRev: Int = 200,
    val microStepping: Int = 16,
    val stepTargetRpm: Float = 120f,
    val benchWaveform: BenchWaveformType = BenchWaveformType.LIPO_BROWNOUT,
    val benchFreqHz: Float = 3.0f,
    val benchAmp: Float = 5.0f,
    val benchFaultIntensity: Float = 0.6f,
    val benchPreviewSamples: List<Float> = emptyList(),
    val selectedBoard: McuBoardType = McuBoardType.ESP32,
    val dividerVin: Float = 12.6f,
    val dividerR1K: Float = 10f,
    val dividerR2K: Float = 3.3f,
    val i2cSpeedKhz: Float = 400f,
    val i2cBusCapPf: Float = 120f,
    val batteryMah: Float = 2200f,
    val loadCurrentMa: Float = 450f,
    val phoneAudit: PhoneHardwareAudit? = null,
    val automateRules: List<AutomateRule> = defaultAutomateRules(),
    val lastAutomateLog: String = "Aucune alerte seuil déclenchée.",

    // Protocoles, Cyber & Firmware
    val protocolFormat: ProtocolFormat = ProtocolFormat.JSON,
    val frameInput: String = "{\"TEMP_C\":42.5,\"V_BAT\":11.82,\"I_MOT\":2.15,\"PID_OUT\":98.4}",
    val decodedFrame: DecodedFrameResult = ProtocolAndCyberEngine.decodeFrame(
        "{\"TEMP_C\":42.5,\"V_BAT\":11.82,\"I_MOT\":2.15,\"PID_OUT\":98.4}",
        ProtocolFormat.JSON
    ),
    val hmacKey: String = "EXBAUD_SEIOT_2026",
    val securityFindings: List<SecurityAuditFinding> = emptyList(),
    val firmwareLang: FirmwareLanguage = FirmwareLanguage.CPP_ESP32_ARDUINO,
    val generatedFirmware: String = "",

    // Journal TP & Export
    val sessionTitle: String = "TP1_Asservissement_SEIoT",
    val activeSessionId: Long? = null,
    val lastExportArtifact: ExportArtifact? = null,
    val statusBanner: String? = null
) {
    val isTeleopOrActiveControl: Boolean
        get() = pwmArmed || pidConfig.isLiveLoopActive ||
            kotlin.math.abs(joystickV) > 0.05f || kotlin.math.abs(joystickOmega) > 0.05f
}

private fun defaultChannels(): List<TelemetryChannel> = listOf(
    TelemetryChannel("V_BAT", "V_BAT", "V", 1, filterType = ChannelFilterType.LOW_PASS_IIR, filterAlpha = 0.25f),
    TelemetryChannel("I_MOT", "I_MOT", "A", 2),
    TelemetryChannel("TEMP_C", "TEMP_C", "°C", 5),
    TelemetryChannel("AX", "AX", "m/s²", 0),
    TelemetryChannel("AY", "AY", "m/s²", 4),
    TelemetryChannel("AZ", "AZ", "m/s²", 1),
    TelemetryChannel("YAW", "YAW", "°", 0),
    TelemetryChannel("ENC_L", "ENC_L", "ticks", 4),
    TelemetryChannel("PID_OUT", "PID_OUT", "tr/s", 0),
    TelemetryChannel("SETPOINT", "SETPOINT", "tr/s", 2),
    TelemetryChannel("RSSI", "RSSI", "dBm", 3),
    TelemetryChannel("P_W", "P_W", "W", 2, isVirtual = true, virtualFormula = VirtualFormulaType.POWER_VI),
    TelemetryChannel("E_J", "E_J", "J", 1, isVirtual = true, virtualFormula = VirtualFormulaType.ENERGY_J),
    TelemetryChannel("ACC_NORM", "ACC_NORM", "m/s²", 4, isVirtual = true, virtualFormula = VirtualFormulaType.ACCEL_NORM)
)

private fun defaultAutomateRules(): List<AutomateRule> = listOf(
    AutomateRule("r1", "Alerte Brownout LiPo", "V_BAT", "<", 10.6f, "Intent Broadcast Automate", "com.llamalab.automate.intent.action.SEIOT_ALERT", enabled = true),
    AutomateRule("r2", "Surchauffe Contrôleur", "TEMP_C", ">", 62.0f, "Webhook HTTP Local", "http://127.0.0.1:8085/seiot/alert", enabled = true),
    AutomateRule("r3", "Obstacle Critique LiDAR", "MIN_DIST", "<", 25.0f, "Intent Broadcast Automate", "com.llamalab.automate.intent.action.SEIOT_ALERT", enabled = true)
)

class SEIoTLabViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LabRepository(LabDatabase.getInstance(application))
    private val hardwareBridge = HardwareTelemetryBridge(application, viewModelScope)

    private val _uiState = MutableStateFlow(LabUiState())
    val uiState: StateFlow<LabUiState> = _uiState.asStateFlow()

    val savedSessions: StateFlow<List<LabSessionEntity>> = repository.allSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentMarkers: StateFlow<List<LabMarkerEntity>> = repository.recentMarkers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var simTimeSec = 0.0
    private var prevTickNs = System.nanoTime()
    private val dtWindow = ArrayDeque<Float>(64)
    private var totalEnergyJ = 0f
    private var odomX = 0f
    private var odomY = 0f
    private var odomTheta = 0f
    private var imuRawRoll = 0f
    private var imuRawPitch = 0f
    private var imuRawYaw = 0f
    private var imuFusedRoll = 0f
    private var imuFusedPitch = 0f
    private var imuFusedYaw = 0f
    private var livePidY = 0f
    private var livePidDy = 0f
    private var livePidInt = 0f
    private var livePidPrevErr = 0f
    private var lastRuleFireMs = mutableMapOf<String, Long>()

    init {
        refreshPhoneAudit()
        refreshSecurityAndFirmware()
        refreshBenchPreview()

        viewModelScope.launch {
            hardwareBridge.discoveredDevices.collect { devices ->
                _uiState.update { it.copy(discoveredDevices = devices) }
            }
        }
        viewModelScope.launch {
            hardwareBridge.transportStatus.collect { status ->
                _uiState.update { it.copy(transportStatus = status) }
            }
        }
        viewModelScope.launch {
            hardwareBridge.incomingLines.collect { line ->
                ingestExternalLine(line)
            }
        }

        startAcquisitionLoop()
        activateScenario(DemoScenario.PID_DC_MOTOR, switchModule = false)
    }

    private fun startAcquisitionLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(16L) // ~60 Hz
                val state = _uiState.value
                if (!state.isAcquiring) {
                    prevTickNs = System.nanoTime()
                    continue
                }

                val nowNs = System.nanoTime()
                val dtMs = ((nowNs - prevTickNs) / 1_000_000.0).toFloat().coerceIn(4f, 120f)
                prevTickNs = nowNs
                val dtSec = dtMs / 1000f
                simTimeSec += dtSec

                dtWindow.addLast(dtMs)
                if (dtWindow.size > 60) dtWindow.removeFirst()
                val dtAvg = dtWindow.average().toFloat()
                val dtMin = dtWindow.minOrNull() ?: dtMs
                val dtMax = dtWindow.maxOrNull() ?: dtMs
                val jitter = sqrt(dtWindow.map { (it - dtAvg) * (it - dtAvg) }.average()).toFloat()
                val realHz = if (dtAvg > 0f) 1000f / dtAvg else 60f

                stepSimulationAndSensors(state, dtSec, dtMin, dtAvg, dtMax, jitter, realHz)
            }
        }
    }

    private fun stepSimulationAndSensors(
        state: LabUiState,
        dtSec: Float,
        dtMin: Float,
        dtAvg: Float,
        dtMax: Float,
        jitter: Float,
        realHz: Float
    ) {
        val hw = hardwareBridge.snapshot.value
        val t = simTimeSec
        val sc = state.activeScenario

        // 1. Calcul valeurs brutes selon source & scénario actif
        val rawMap = mutableMapOf<String, Float>()

        // Base PID live step
        val sp = if (state.eStopTriggered) 0f else state.pidConfig.targetSetpoint
        val err = sp - livePidY
        livePidInt = if (state.eStopTriggered) 0f else (livePidInt + err * dtSec).coerceIn(-300f, 300f)
        val pidU = if (state.eStopTriggered) 0f else (
            state.pidConfig.kp * err +
                state.pidConfig.ki * livePidInt +
                state.pidConfig.kd * ((err - livePidPrevErr) / dtSec)
            ).coerceIn(-240f, 240f)
        livePidPrevErr = err
        val accelPid = (pidU * 1.45f - 2.6f * livePidDy - 1.2f * livePidY)
        livePidDy += accelPid * dtSec
        livePidY += livePidDy * dtSec

        when (state.sourceType) {
            AcquisitionSourceType.ANDROID_SENSORS -> {
                rawMap["AX"] = if (hw.hasRealAccel) hw.ax else (0.4f * sin(t * 5.0).toFloat())
                rawMap["AY"] = if (hw.hasRealAccel) hw.ay else (0.3f * cos(t * 4.0).toFloat())
                rawMap["AZ"] = if (hw.hasRealAccel) hw.az else 9.81f
                rawMap["YAW"] = hw.yawDeg
                imuRawRoll = hw.rollDeg + Random.nextFloat() * 3f - 1.5f
                imuRawPitch = hw.pitchDeg + Random.nextFloat() * 3f - 1.5f
                imuRawYaw = hw.yawDeg
                imuFusedRoll = 0.9f * imuFusedRoll + 0.1f * hw.rollDeg
                imuFusedPitch = 0.9f * imuFusedPitch + 0.1f * hw.pitchDeg
                imuFusedYaw = 0.9f * imuFusedYaw + 0.1f * hw.yawDeg
            }
            AcquisitionSourceType.ANDROID_AUDIO -> {
                val acoustic = if (hw.hasRealAudio) hw.audioDb else (55f + 20f * sin(t * 28.0).toFloat() + 10f * sin(t * 95.0).toFloat())
                rawMap["AX"] = acoustic
                rawMap["AY"] = hw.ax
                rawMap["AZ"] = hw.az
            }
            AcquisitionSourceType.ANDROID_GPS -> {
                rawMap["ENC_L"] = hw.gpsSpeedMs * 100f
                rawMap["V_BAT"] = (state.phoneAudit?.batteryVoltageMv ?: 3950) / 1000f
            }
            else -> Unit
        }

        // Complément réaliste par scénario (ou si capteur absent)
        when (sc) {
            DemoScenario.PID_DC_MOTOR -> {
                rawMap.putIfAbsent("SETPOINT", sp)
                rawMap.putIfAbsent("PID_OUT", livePidY + Random.nextFloat() * 1.4f - 0.7f)
                rawMap.putIfAbsent("I_MOT", (kotlin.math.abs(pidU) / 55f + 0.4f).coerceIn(0.2f, 8.5f))
                rawMap.putIfAbsent("V_BAT", 12.1f - (rawMap["I_MOT"] ?: 1f) * 0.12f)
                rawMap.putIfAbsent("TEMP_C", 34.0f + (rawMap["I_MOT"] ?: 1f) * 2.1f)
                rawMap.putIfAbsent("ENC_L", (livePidY * 6.0f))
            }
            DemoScenario.IMU_AHRS_FUSION -> {
                val trueRoll = 26f * sin(t * 1.1).toFloat()
                val truePitch = 18f * cos(t * 0.85).toFloat()
                val trueYaw = ((t * 24.0) % 360.0 - 180.0).toFloat()
                if (state.sourceType != AcquisitionSourceType.ANDROID_SENSORS) {
                    imuRawRoll = trueRoll + (Random.nextFloat() * 12f - 6f) + (t * 0.35).toFloat()
                    imuRawPitch = truePitch + (Random.nextFloat() * 10f - 5f)
                    imuRawYaw = trueYaw + (Random.nextFloat() * 8f - 4f)
                    imuFusedRoll = 0.94f * imuFusedRoll + 0.06f * trueRoll
                    imuFusedPitch = 0.94f * imuFusedPitch + 0.06f * truePitch
                    imuFusedYaw = trueYaw
                }
                rawMap.putIfAbsent("AX", 9.81f * sin(trueRoll * PI.toFloat() / 180f) + Random.nextFloat() * 0.6f)
                rawMap.putIfAbsent("AY", 9.81f * sin(truePitch * PI.toFloat() / 180f) + Random.nextFloat() * 0.6f)
                rawMap.putIfAbsent("AZ", 9.81f * cos(trueRoll * PI.toFloat() / 180f))
                rawMap.putIfAbsent("YAW", imuFusedYaw)
                rawMap.putIfAbsent("V_BAT", 11.9f + Random.nextFloat() * 0.06f)
                rawMap.putIfAbsent("TEMP_C", 31.5f)
            }
            DemoScenario.DIFF_ODOM_RADAR -> {
                rawMap.putIfAbsent("ENC_L", state.omegaLeft * 57.3f)
                rawMap.putIfAbsent("V_BAT", 11.75f + Random.nextFloat() * 0.05f)
                rawMap.putIfAbsent("I_MOT", 1.8f + 0.4f * sin(t * 2.5).toFloat())
                rawMap.putIfAbsent("YAW", (odomTheta * 180f / PI.toFloat()))
                rawMap.putIfAbsent("PID_OUT", livePidY)
                rawMap.putIfAbsent("SETPOINT", sp)
            }
            DemoScenario.VIBRATION_FFT -> {
                // Signal multi-fréquences net pour FFT (18 Hz fondamental + 47 Hz déséquilibre + 92 Hz engrenage? -> adapté à 60Hz Nyquist=30Hz: 6 Hz, 14 Hz, 23 Hz!)
                val vib = 3.6f * sin(2 * PI * 6.0 * t).toFloat() +
                    2.1f * sin(2 * PI * 14.0 * t).toFloat() +
                    1.3f * sin(2 * PI * 23.0 * t).toFloat() +
                    (Random.nextFloat() * 0.5f - 0.25f)
                rawMap.putIfAbsent("AX", vib)
                rawMap.putIfAbsent("AY", 1.5f * cos(2 * PI * 14.0 * t).toFloat())
                rawMap.putIfAbsent("AZ", 9.81f + 0.4f * sin(2 * PI * 23.0 * t).toFloat())
                rawMap.putIfAbsent("V_BAT", 12.0f)
                rawMap.putIfAbsent("I_MOT", 2.3f + 0.3f * sin(2 * PI * 6.0 * t).toFloat())
                rawMap.putIfAbsent("TEMP_C", 46.2f)
            }
            DemoScenario.IOT_BROWNOUT_AUTOMATE -> {
                val spikeCycle = t % 6.0
                val isBrownout = spikeCycle in 2.0..2.9
                val iMot = if (isBrownout) 7.8f + Random.nextFloat() * 0.6f else 1.2f + Random.nextFloat() * 0.2f
                val vBat = if (isBrownout) 10.15f + Random.nextFloat() * 0.15f else 11.85f + Random.nextFloat() * 0.06f
                val temp = 54.0f + (if (isBrownout) 10.5f else 3.0f * sin(t * 0.5).toFloat())
                rawMap.putIfAbsent("V_BAT", vBat)
                rawMap.putIfAbsent("I_MOT", iMot)
                rawMap.putIfAbsent("TEMP_C", temp)
                rawMap.putIfAbsent("RSSI", -62f - (if (isBrownout) 14f else 0f) + Random.nextFloat() * 3f)
            }
        }

        // Valeurs par défaut si manquantes
        rawMap.putIfAbsent("V_BAT", 11.85f)
        rawMap.putIfAbsent("I_MOT", 1.35f)
        rawMap.putIfAbsent("TEMP_C", 36.4f)
        rawMap.putIfAbsent("AX", 0.2f * sin(t * 4.0).toFloat())
        rawMap.putIfAbsent("AY", 0.2f * cos(t * 3.0).toFloat())
        rawMap.putIfAbsent("AZ", 9.81f)
        rawMap.putIfAbsent("YAW", imuFusedYaw)
        rawMap.putIfAbsent("ENC_L", 180f)
        rawMap.putIfAbsent("PID_OUT", livePidY)
        rawMap.putIfAbsent("SETPOINT", sp)
        rawMap.putIfAbsent("RSSI", -58f + Random.nextFloat() * 4f)

        // 2. Mise à jour des canaux physiques
        val byId = LinkedHashMap<String, TelemetryChannel>()
        for (ch in state.channels.filter { !it.isVirtual }) {
            val raw = rawMap[ch.id] ?: ch.latestRaw
            val (cal, filt) = SignalProcessingEngine.processSample(raw, ch, gyroRateDegPerSec = hw.gx * 57.3f, dtSec = dtSec)
            val newSamples = (ch.samples + filt).takeLast(512)
            val updated = computeChannelStats(ch, newSamples, raw, cal, filt)
            byId[ch.id] = updated
        }

        // 3. Mise à jour des canaux virtuels
        for (ch in state.channels.filter { it.isVirtual }) {
            val formula = ch.virtualFormula ?: VirtualFormulaType.POWER_VI
            val valVirt = SignalProcessingEngine.evaluateVirtualChannel(formula, byId, totalEnergyJ, dtSec)
            if (formula == VirtualFormulaType.ENERGY_J) totalEnergyJ = valVirt
            val newSamples = (ch.samples + valVirt).takeLast(512)
            byId[ch.id] = computeChannelStats(ch, newSamples, valVirt, valVirt, valVirt)
        }

        // 4. Cinématique odométrie & Radar polaire
        val rM = state.wheelRadiusCm / 100f
        val lM = (state.wheelBaseCm / 100f).coerceAtLeast(0.05f)
        val effWl = if (state.eStopTriggered) 0f else if (kotlin.math.abs(state.joystickV) > 0.05f || kotlin.math.abs(state.joystickOmega) > 0.05f) {
            (state.joystickV - state.joystickOmega * lM / 2f) / rM
        } else state.omegaLeft
        val effWr = if (state.eStopTriggered) 0f else if (kotlin.math.abs(state.joystickV) > 0.05f || kotlin.math.abs(state.joystickOmega) > 0.05f) {
            (state.joystickV + state.joystickOmega * lM / 2f) / rM
        } else state.omegaRight

        val vLin = rM * (effWl + effWr) / 2f
        val wAng = rM * (effWr - effWl) / lM
        odomTheta += wAng * dtSec
        odomX += vLin * cos(odomTheta) * dtSec
        odomY += vLin * sin(odomTheta) * dtSec
        // Recentrage doux si sortie de zone de laboratoire
        if (kotlin.math.hypot(odomX, odomY) > 4.5f) {
            odomX = 0f; odomY = 0f; odomTheta = 0f
        }
        val nextOdomPath = (state.odomPath + OdometryPoint(odomX, odomY, odomTheta)).takeLast(180)
        val scan = PidAndRoboticsEngine.generatePolarLidarScan(t.toFloat())
        val minObstacle = scan.minOfOrNull { it.distanceCm } ?: 200f

        // 5. Quaternion équivalent à partir des angles fusionnés
        val cy = cos(imuFusedYaw * PI.toFloat() / 360f)
        val sy = sin(imuFusedYaw * PI.toFloat() / 360f)
        val cp = cos(imuFusedPitch * PI.toFloat() / 360f)
        val spPitch = sin(imuFusedPitch * PI.toFloat() / 360f)
        val cr = cos(imuFusedRoll * PI.toFloat() / 360f)
        val sr = sin(imuFusedRoll * PI.toFloat() / 360f)
        val qw = cr * cp * cy + sr * spPitch * sy
        val qx = sr * cp * cy - cr * spPitch * sy
        val qy = cr * spPitch * cy + sr * cp * sy
        val qz = cr * cp * sy - sr * spPitch * cy

        // 6. FFT temps réel sur le canal sélectionné
        val fftSrc = byId[state.fftChannelId]?.samples ?: byId.values.firstOrNull()?.samples.orEmpty()
        val fftRes = SignalProcessingEngine.computeFft(fftSrc, state.fftSize, realHz.coerceIn(10f, 200f), state.fftWindow)

        // 7. Évaluation des règles Automate (anti-spam 4s)
        val updatedRules = state.automateRules.toMutableList()
        var automateLog = state.lastAutomateLog
        val nowMs = System.currentTimeMillis()
        for (i in updatedRules.indices) {
            val rule = updatedRules[i]
            if (!rule.enabled) continue
            val measured = if (rule.channelName == "MIN_DIST") minObstacle else (byId[rule.channelName]?.latestFiltered ?: continue)
            val triggered = if (rule.condition == "<") measured < rule.threshold else measured > rule.threshold
            val prevFire = lastRuleFireMs[rule.id] ?: 0L
            if (triggered && nowMs - prevFire > 4000L) {
                lastRuleFireMs[rule.id] = nowMs
                hardwareBridge.triggerAutomateRule(rule, measured)
                val timeStr = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.FRANCE).format(java.util.Date())
                updatedRules[i] = rule.copy(triggerCount = rule.triggerCount + 1, lastTriggeredAt = timeStr)
                automateLog = "[$timeStr] ${rule.name} déclenchée (${rule.channelName}=${"%.2f".format(measured)}) → ${rule.actionType}"
            }
        }

        _uiState.update { cur ->
            cur.copy(
                channels = byId.values.toList(),
                timingMetrics = TimingMetrics(
                    dtMinMs = dtMin,
                    dtAvgMs = dtAvg,
                    dtMaxMs = dtMax,
                    realHz = realHz,
                    jitterMs = jitter,
                    totalFrames = cur.timingMetrics.totalFrames + 1,
                    droppedPackets = cur.timingMetrics.droppedPackets
                ),
                fftResult = fftRes,
                imuPose = ImuPose(
                    rawRollDeg = imuRawRoll,
                    rawPitchDeg = imuRawPitch,
                    rawYawDeg = imuRawYaw,
                    fusedRollDeg = imuFusedRoll,
                    fusedPitchDeg = imuFusedPitch,
                    fusedYawDeg = imuFusedYaw,
                    qw = qw, qx = qx, qy = qy, qz = qz
                ),
                odomPath = nextOdomPath,
                polarScan = scan,
                minObstacleCm = minObstacle,
                automateRules = updatedRules,
                lastAutomateLog = automateLog
            )
        }
    }

    private fun computeChannelStats(
        ch: TelemetryChannel,
        samples: List<Float>,
        raw: Float,
        cal: Float,
        filt: Float
    ): TelemetryChannel {
        if (samples.isEmpty()) return ch
        var minV = Float.POSITIVE_INFINITY
        var maxV = Float.NEGATIVE_INFINITY
        var sum = 0.0
        var sumSq = 0.0
        for (v in samples) {
            if (v < minV) minV = v
            if (v > maxV) maxV = v
            sum += v
            sumSq += v * v
        }
        val n = samples.size
        return ch.copy(
            samples = samples,
            latestRaw = raw,
            latestCalibrated = cal,
            latestFiltered = filt,
            minVal = minV,
            maxVal = maxV,
            avgVal = (sum / n).toFloat(),
            rmsVal = sqrt(sumSq / n).toFloat()
        )
    }

    private fun ingestExternalLine(line: String) {
        val decoded = ProtocolAndCyberEngine.decodeFrame(line, _uiState.value.protocolFormat)
        _uiState.update { cur ->
            cur.copy(
                rxLogs = (cur.rxLogs + line).takeLast(40),
                decodedFrame = decoded
            )
        }
    }

    // --- Actions UI Globales ---
    fun finishSplash(showPermissionPrompt: Boolean) {
        _uiState.update { it.copy(showSplash = false, showPermissionPrompt = showPermissionPrompt) }
    }

    fun dismissPermissionPrompt() {
        _uiState.update { it.copy(showPermissionPrompt = false) }
        refreshPhoneAudit()
    }

    fun selectModule(module: LabModule) {
        _uiState.update { it.copy(activeModule = module) }
        if (module == LabModule.BENCH_PHONE) refreshPhoneAudit()
        if (module == LabModule.PROTOCOLS_CYBER) refreshSecurityAndFirmware()
    }

    fun toggleTheme() = _uiState.update { it.copy(darkTheme = !it.darkTheme) }

    fun toggleProfileMode() = _uiState.update {
        val next = if (it.profileMode == UserProfileMode.INGENIEUR) UserProfileMode.DECOUVERTE else UserProfileMode.INGENIEUR
        it.copy(profileMode = next)
    }

    fun setAboutDialog(show: Boolean) = _uiState.update { it.copy(showAboutDialog = show) }
    fun setScenariosSheet(show: Boolean) = _uiState.update { it.copy(showScenariosSheet = show) }

    fun activateScenario(scenario: DemoScenario, switchModule: Boolean = true) {
        livePidY = 0f; livePidDy = 0f; livePidInt = 0f; livePidPrevErr = 0f
        odomX = 0f; odomY = 0f; odomTheta = 0f
        totalEnergyJ = 0f

        _uiState.update { cur ->
            val nextModule = if (switchModule) scenario.recommendedModule else cur.activeModule
            val nextOscillo = when (scenario) {
                DemoScenario.PID_DC_MOTOR -> setOf("PID_OUT", "SETPOINT", "I_MOT")
                DemoScenario.IMU_AHRS_FUSION -> setOf("AX", "AY", "YAW")
                DemoScenario.DIFF_ODOM_RADAR -> setOf("ENC_L", "YAW", "I_MOT")
                DemoScenario.VIBRATION_FFT -> setOf("AX", "AY", "AZ")
                DemoScenario.IOT_BROWNOUT_AUTOMATE -> setOf("V_BAT", "I_MOT", "TEMP_C")
            }
            val nextPid = when (scenario) {
                DemoScenario.PID_DC_MOTOR -> cur.pidConfig.copy(kp = 1.6f, ki = 0.85f, kd = 0.14f, targetSetpoint = 100f)
                DemoScenario.IOT_BROWNOUT_AUTOMATE -> cur.pidConfig.copy(plantType = PidPlantType.THERMAL_NODE, kp = 2.2f, ki = 0.35f, kd = 0.05f, targetSetpoint = 65f)
                else -> cur.pidConfig
            }
            cur.copy(
                activeScenario = scenario,
                activeModule = nextModule,
                selectedOscilloChannels = nextOscillo,
                fftChannelId = if (scenario == DemoScenario.VIBRATION_FFT) "AX" else "PID_OUT",
                pidConfig = nextPid,
                pidSimulation = PidAndRoboticsEngine.simulatePid(nextPid),
                odomPath = listOf(OdometryPoint(0f, 0f, 0f)),
                eStopTriggered = false,
                showScenariosSheet = false,
                rxLogs = (cur.rxLogs + "[SCÉNARIO] ${scenario.title} chargé.").takeLast(40)
            )
        }
    }

    // --- Module 1 : Sources, Canaux, Téléopération & E-STOP ---
    fun toggleAcquisition() = _uiState.update { it.copy(isAcquiring = !it.isAcquiring) }

    fun selectSource(source: AcquisitionSourceType) {
        hardwareBridge.stopPhoneSensors()
        hardwareBridge.stopAudioCapture()
        hardwareBridge.stopGps()
        when (source) {
            AcquisitionSourceType.ANDROID_SENSORS -> hardwareBridge.startPhoneSensors()
            AcquisitionSourceType.ANDROID_AUDIO -> hardwareBridge.startAudioCapture()
            AcquisitionSourceType.ANDROID_GPS -> hardwareBridge.startGps()
            AcquisitionSourceType.USB_OTG -> hardwareBridge.scanUsbDevices()
            AcquisitionSourceType.BLUETOOTH_SPP -> hardwareBridge.scanBluetoothDevices(bleOnly = false)
            AcquisitionSourceType.BLE_GATT -> hardwareBridge.scanBluetoothDevices(bleOnly = true)
            else -> Unit
        }
        _uiState.update { it.copy(sourceType = source, transportStatus = "Source sélectionnée : ${source.label}") }
    }

    fun scanActiveSourceDevices() {
        when (_uiState.value.sourceType) {
            AcquisitionSourceType.USB_OTG -> hardwareBridge.scanUsbDevices()
            AcquisitionSourceType.BLUETOOTH_SPP -> hardwareBridge.scanBluetoothDevices(bleOnly = false)
            AcquisitionSourceType.BLE_GATT -> hardwareBridge.scanBluetoothDevices(bleOnly = true)
            else -> Unit
        }
    }

    fun connectHardwareDevice(device: HardwareDeviceEntry) {
        when (device.sourceType) {
            AcquisitionSourceType.USB_OTG -> hardwareBridge.connectUsbSerial(device.id, _uiState.value.usbBaudRate)
            AcquisitionSourceType.BLUETOOTH_SPP -> hardwareBridge.connectBluetooth(device.id, isBle = false)
            AcquisitionSourceType.BLE_GATT -> hardwareBridge.connectBluetooth(device.id, isBle = true)
            else -> Unit
        }
    }

    fun updateUsbBaudRate(baud: Int) = _uiState.update { it.copy(usbBaudRate = baud) }

    fun updateNetworkConfig(protocol: NetworkProtocol, url: String, port: Int, topic: String) {
        _uiState.update {
            it.copy(networkProtocol = protocol, networkUrl = url, networkPort = port, networkTopic = topic)
        }
        refreshSecurityAndFirmware()
    }

    fun connectNetworkTransport() {
        val s = _uiState.value
        hardwareBridge.connectNetwork(s.networkProtocol, s.networkUrl, s.networkPort, s.networkTopic)
    }

    fun disconnectTransports() {
        hardwareBridge.disconnectAllTransports()
        _uiState.update { it.copy(transportStatus = "Liaison externe déconnectée — Simulateur actif") }
    }

    fun sendQuickCommand(cmd: String) {
        if (cmd.isBlank()) return
        hardwareBridge.sendTelemetryCommand(cmd, _uiState.value.networkTopic)
        _uiState.update {
            it.copy(txLogs = (it.txLogs + "TX> $cmd").takeLast(30))
        }
    }

    fun updateTxSliders(s1: Float, s2: Float, s3: Float) {
        _uiState.update {
            val nextPid = it.pidConfig.copy(kp = s1, ki = s2, kd = s3)
            it.copy(
                slider1Value = s1,
                slider2Value = s2,
                slider3Value = s3,
                pidConfig = nextPid,
                pidSimulation = PidAndRoboticsEngine.simulatePid(nextPid)
            )
        }
        val cmd = "{\"kp\":${"%.2f".format(s1)},\"ki\":${"%.2f".format(s2)},\"kd\":${"%.2f".format(s3)}}"
        hardwareBridge.sendTelemetryCommand(cmd, _uiState.value.networkTopic)
    }

    fun updateJoystick(v: Float, omega: Float) {
        if (_uiState.value.eStopTriggered) return
        _uiState.update { it.copy(joystickV = v, joystickOmega = omega) }
        if (kotlin.math.abs(v) > 0.05f || kotlin.math.abs(omega) > 0.05f) {
            hardwareBridge.sendTelemetryCommand("CMD_VEL:${"%.2f".format(v)},${"%.2f".format(omega)}", _uiState.value.networkTopic)
        }
    }

    fun triggerEStop() {
        val template = _uiState.value.eStopTemplate.ifBlank { "STOP" }
        hardwareBridge.sendTelemetryCommand(template, _uiState.value.networkTopic)
        vibrateBrief()
        _uiState.update {
            it.copy(
                eStopTriggered = true,
                joystickV = 0f,
                joystickOmega = 0f,
                pwmArmed = false,
                pidConfig = it.pidConfig.copy(isLiveLoopActive = false),
                txLogs = (it.txLogs + "E-STOP!! > $template").takeLast(30),
                rxLogs = (it.rxLogs + "[CRITIQUE] ARRÊT D'URGENCE DÉCLENCHÉ").takeLast(40)
            )
        }
        addMarker("E-STOP déclenché ($template)")
    }

    fun resetEStop() {
        _uiState.update { it.copy(eStopTriggered = false) }
    }

    fun updateEStopTemplate(tpl: String) = _uiState.update { it.copy(eStopTemplate = tpl) }

    fun addCustomChannel(name: String, unit: String, a: Float, b: Float) {
        val clean = name.trim().uppercase().replace(" ", "_")
        if (clean.isEmpty()) return
        _uiState.update { cur ->
            val exists = cur.channels.any { it.id == clean }
            val updated = if (exists) {
                cur.channels.map { if (it.id == clean) it.copy(unit = unit, scaleA = a, offsetB = b) else it }
            } else {
                cur.channels + TelemetryChannel(clean, clean, unit, cur.channels.size % 6, scaleA = a, offsetB = b)
            }
            cur.copy(channels = updated)
        }
    }

    fun updateChannelCalibrationAndFilter(
        channelId: String,
        scaleA: Float,
        offsetB: Float,
        filterType: ChannelFilterType,
        alpha: Float
    ) {
        _uiState.update { cur ->
            cur.copy(
                channels = cur.channels.map {
                    if (it.id == channelId) it.copy(scaleA = scaleA, offsetB = offsetB, filterType = filterType, filterAlpha = alpha)
                    else it
                }
            )
        }
    }

    // --- Module 2 : Oscillo, FFT & PID ---
    fun toggleOscilloChannel(channelId: String) {
        _uiState.update { cur ->
            val next = cur.selectedOscilloChannels.toMutableSet()
            if (next.contains(channelId)) {
                if (next.size > 1) next.remove(channelId)
            } else {
                next.add(channelId)
            }
            cur.copy(selectedOscilloChannels = next)
        }
    }

    fun updateTrigger(mode: TriggerMode, slope: TriggerSlope, level: Float, channelId: String) {
        _uiState.update {
            it.copy(triggerConfig = TriggerConfig(mode, slope, level, channelId, armedSingle = mode == TriggerMode.SINGLE, triggered = true))
        }
    }

    fun updateFftConfig(channelId: String, size: Int, window: FftWindowType) {
        _uiState.update { it.copy(fftChannelId = channelId, fftSize = size, fftWindow = window) }
    }

    fun updatePidConfig(
        plantType: PidPlantType = _uiState.value.pidConfig.plantType,
        profile: SetpointProfile = _uiState.value.pidConfig.setpointProfile,
        target: Float = _uiState.value.pidConfig.targetSetpoint,
        kp: Float = _uiState.value.pidConfig.kp,
        ki: Float = _uiState.value.pidConfig.ki,
        kd: Float = _uiState.value.pidConfig.kd,
        antiWindup: Boolean = _uiState.value.pidConfig.antiWindup,
        liveLoop: Boolean = _uiState.value.pidConfig.isLiveLoopActive
    ) {
        val next = PidConfig(plantType, profile, target, kp, ki, kd, antiWindup, liveLoop && !_uiState.value.eStopTriggered)
        _uiState.update {
            it.copy(
                pidConfig = next,
                pidSimulation = PidAndRoboticsEngine.simulatePid(next),
                slider1Value = kp,
                slider2Value = ki,
                slider3Value = kd
            )
        }
        refreshSecurityAndFirmware()
    }

    // --- Module 3 : Vision 2D/3D & Cinématique ---
    fun setAttitudeMode(mode: AttitudeInputMode) = _uiState.update { it.copy(attitudeMode = mode) }
    fun setCompareRawVsFused(compare: Boolean) = _uiState.update { it.copy(compareRawVsFused = compare) }

    fun updateDiffDriveParams(radiusCm: Float, baseCm: Float, wL: Float, wR: Float) {
        _uiState.update { it.copy(wheelRadiusCm = radiusCm, wheelBaseCm = baseCm, omegaLeft = wL, omegaRight = wR) }
    }

    fun resetOdometry() {
        odomX = 0f; odomY = 0f; odomTheta = 0f
        _uiState.update { it.copy(odomPath = listOf(OdometryPoint(0f, 0f, 0f))) }
    }

    fun updateArmConfig(dof: Int, ikMode: Boolean, q1: Float, q2: Float, q3: Float) {
        _uiState.update { cur ->
            val sol = if (ikMode) {
                PidAndRoboticsEngine.solvePlanarArmIK(cur.armTargetX, cur.armTargetY, cur.armL1, cur.armL2, cur.armL3, dof)
            } else {
                PidAndRoboticsEngine.solvePlanarArmFK(cur.armL1, cur.armL2, cur.armL3, q1, q2, q3, dof)
            }
            cur.copy(armDof = dof, armIkMode = ikMode, armQ1Deg = q1, armQ2Deg = q2, armQ3Deg = q3, armSolution = sol)
        }
    }

    fun dragArmTarget(tx: Float, ty: Float) {
        _uiState.update { cur ->
            val sol = PidAndRoboticsEngine.solvePlanarArmIK(tx, ty, cur.armL1, cur.armL2, cur.armL3, cur.armDof)
            cur.copy(
                armIkMode = true,
                armTargetX = tx,
                armTargetY = ty,
                armQ1Deg = sol.q1Deg,
                armQ2Deg = sol.q2Deg,
                armQ3Deg = sol.q3Deg,
                armSolution = sol
            )
        }
    }

    // --- Module 4 : Banc, MCU, Phone Audit & Automate ---
    fun updatePwm(freqHz: Float, pulseUs: Float, armed: Boolean) {
        val safeArmed = armed && !_uiState.value.eStopTriggered
        _uiState.update { it.copy(pwmFreqHz = freqHz, pwmPulseUs = pulseUs, pwmArmed = safeArmed) }
        if (safeArmed) {
            hardwareBridge.sendTelemetryCommand("PWM:${pulseUs.toInt()}", _uiState.value.networkTopic)
        }
    }

    fun updateStepper(stepsPerRev: Int, microStep: Int, rpm: Float) {
        _uiState.update { it.copy(stepMotorStepsPerRev = stepsPerRev, microStepping = microStep, stepTargetRpm = rpm) }
    }

    fun updateBenchGenerator(waveform: BenchWaveformType, freqHz: Float, amp: Float, fault: Float) {
        _uiState.update { it.copy(benchWaveform = waveform, benchFreqHz = freqHz, benchAmp = amp, benchFaultIntensity = fault) }
        refreshBenchPreview()
    }

    private fun refreshBenchPreview() {
        val s = _uiState.value
        val pts = (0 until 140).map { i ->
            val t = i * 0.025
            SignalProcessingEngine.generateBenchSample(s.benchWaveform, t, s.benchFreqHz.toDouble(), s.benchAmp.toDouble(), s.benchFaultIntensity.toDouble())
        }
        _uiState.update { it.copy(benchPreviewSamples = pts) }
    }

    fun selectMcuBoard(board: McuBoardType) {
        _uiState.update { it.copy(selectedBoard = board) }
        refreshSecurityAndFirmware()
    }

    fun updateCalculators(vin: Float, r1: Float, r2: Float, i2cSpeed: Float, i2cCap: Float, batMah: Float, loadMa: Float) {
        _uiState.update {
            it.copy(
                dividerVin = vin,
                dividerR1K = r1,
                dividerR2K = r2,
                i2cSpeedKhz = i2cSpeed,
                i2cBusCapPf = i2cCap,
                batteryMah = batMah,
                loadCurrentMa = loadMa
            )
        }
    }

    fun refreshPhoneAudit() {
        val audit = hardwareBridge.auditSmartphoneHardware()
        _uiState.update { it.copy(phoneAudit = audit) }
    }

    fun toggleAutomateRule(ruleId: String) {
        _uiState.update { cur ->
            cur.copy(automateRules = cur.automateRules.map { if (it.id == ruleId) it.copy(enabled = !it.enabled) else it })
        }
    }

    fun testFireAutomateRule(rule: AutomateRule) {
        val chVal = _uiState.value.channels.firstOrNull { it.id == rule.channelName }?.latestFiltered ?: rule.threshold
        hardwareBridge.triggerAutomateRule(rule, chVal)
        val timeStr = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.FRANCE).format(java.util.Date())
        _uiState.update { cur ->
            cur.copy(
                automateRules = cur.automateRules.map {
                    if (it.id == rule.id) it.copy(triggerCount = it.triggerCount + 1, lastTriggeredAt = timeStr) else it
                },
                lastAutomateLog = "[$timeStr] Test manuel '${rule.name}' envoyé → ${rule.actionType}"
            )
        }
    }

    // --- Module 5 : Protocoles, Cyber & Firmware ---
    fun decodeFrameInput(format: ProtocolFormat, input: String) {
        val res = ProtocolAndCyberEngine.decodeFrame(input, format)
        _uiState.update { it.copy(protocolFormat = format, frameInput = input, decodedFrame = res) }
        refreshSecurityAndFirmware()
    }

    fun updateHmacKey(key: String) {
        _uiState.update { it.copy(hmacKey = key) }
    }

    fun updateFirmwareLanguage(lang: FirmwareLanguage) {
        _uiState.update { it.copy(firmwareLang = lang) }
        refreshSecurityAndFirmware()
    }

    private fun refreshSecurityAndFirmware() {
        val s = _uiState.value
        val findings = ProtocolAndCyberEngine.auditConfiguredTransport(s.networkProtocol, s.networkUrl, s.frameInput)
        val code = ProtocolAndCyberEngine.generateFirmwareCode(s.firmwareLang, s.selectedBoard, s.channels, s.pidConfig, s.protocolFormat)
        _uiState.update { it.copy(securityFindings = findings, generatedFirmware = code) }
    }

    // --- Module 6 : Journal TP (Room) & Export SHA-256 ---
    fun updateSessionTitle(title: String) = _uiState.update { it.copy(sessionTitle = title) }

    fun addMarker(note: String) {
        val clean = note.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val s = _uiState.value
            val sessionId = ensureActiveSessionId()
            val snap = s.channels.take(4).joinToString(" | ") { "${it.name}=${"%.2f".format(it.latestFiltered)}${it.unit}" }
            repository.addMarker(
                LabMarkerEntity(
                    sessionId = sessionId,
                    elapsedSec = simTimeSec.toFloat(),
                    note = clean,
                    channelSnapshot = snap
                )
            )
            _uiState.update { it.copy(statusBanner = "Marqueur enregistré dans Room : $clean") }
        }
    }

    fun saveCurrentSession() {
        viewModelScope.launch {
            val s = _uiState.value
            val artifact = ExportManager.buildExportArtifact(
                ExportFormat.CSV,
                s.sessionTitle,
                s.sourceType.label,
                s.channels,
                s.pidConfig,
                s.pidSimulation.metrics,
                s.timingMetrics,
                recentMarkers.value
            )
            val chArr = JSONArray()
            s.channels.forEach { ch ->
                chArr.put(JSONObject().apply {
                    put("id", ch.id); put("unit", ch.unit); put("avg", ch.avgVal); put("rms", ch.rmsVal)
                })
            }
            val id = repository.saveSession(
                LabSessionEntity(
                    id = s.activeSessionId ?: 0L,
                    title = s.sessionTitle.ifBlank { "Session_SEIoT" },
                    sourceLabel = "${s.sourceType.label} (${s.activeScenario.title})",
                    scenarioId = s.activeScenario.id,
                    durationSec = simTimeSec.toFloat(),
                    sampleCount = s.timingMetrics.totalFrames.toInt(),
                    pidSummary = "Kp=${s.pidConfig.kp} Ki=${s.pidConfig.ki} Kd=${s.pidConfig.kd} | Over=${"%.1f".format(s.pidSimulation.metrics.overshootPct)}%",
                    channelsJson = chArr.toString(),
                    snapshotCsv = artifact.content.take(4000),
                    sha256Hash = artifact.sha256
                )
            )
            _uiState.update { it.copy(activeSessionId = id, statusBanner = "Session sauvegardée hors ligne (SHA-256: ${artifact.sha256.take(12)}...)") }
        }
    }

    fun deleteSession(id: Long) {
        viewModelScope.launch {
            repository.deleteSession(id)
            if (_uiState.value.activeSessionId == id) {
                _uiState.update { it.copy(activeSessionId = null) }
            }
        }
    }

    fun loadSession(session: LabSessionEntity) {
        _uiState.update {
            it.copy(
                activeSessionId = session.id,
                sessionTitle = session.title,
                statusBanner = "Session '${session.title}' chargée depuis Room."
            )
        }
    }

    private suspend fun ensureActiveSessionId(): Long {
        val current = _uiState.value.activeSessionId
        if (current != null) return current
        val newId = repository.saveSession(
            LabSessionEntity(
                title = _uiState.value.sessionTitle.ifBlank { "TP_SEIoT" },
                sourceLabel = _uiState.value.sourceType.label,
                scenarioId = _uiState.value.activeScenario.id,
                pidSummary = "Kp=${_uiState.value.pidConfig.kp}"
            )
        )
        _uiState.update { it.copy(activeSessionId = newId) }
        return newId
    }

    fun prepareExport(format: ExportFormat): ExportArtifact {
        val s = _uiState.value
        val artifact = ExportManager.buildExportArtifact(
            format = format,
            sessionTitle = s.sessionTitle,
            sourceLabel = s.sourceType.label,
            channels = s.channels,
            pid = s.pidConfig,
            pidMetrics = s.pidSimulation.metrics,
            timing = s.timingMetrics,
            markers = recentMarkers.value
        )
        _uiState.update { it.copy(lastExportArtifact = artifact) }
        s.activeSessionId?.let { id ->
            viewModelScope.launch { repository.updateSessionHash(id, artifact.sha256) }
        }
        return artifact
    }

    fun writeExportToUri(uri: Uri): Boolean {
        val artifact = _uiState.value.lastExportArtifact ?: return false
        val ok = ExportManager.writeToSafUri(getApplication(), uri, artifact.content)
        _uiState.update {
            it.copy(statusBanner = if (ok) "Export enregistré (${artifact.filename})" else "Échec écriture fichier")
        }
        return ok
    }

    fun shareArtifact(artifact: ExportArtifact) {
        ExportManager.shareExportViaFileProvider(getApplication(), artifact)
    }

    fun clearStatusBanner() = _uiState.update { it.copy(statusBanner = null) }

    private fun vibrateBrief() {
        runCatching {
            val ctx = getApplication<Application>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(180)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        hardwareBridge.stopPhoneSensors()
        hardwareBridge.stopAudioCapture()
        hardwareBridge.stopGps()
        hardwareBridge.disconnectAllTransports()
    }
}
