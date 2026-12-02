package com.example.domain.model

enum class LabModule(val title: String, val shortLabel: String) {
    ACQUISITION("Acquisition & Télémétrie", "Acquisition"),
    OSCILLO_PID("Oscillo, FFT & PID", "Oscillo/PID"),
    VISION_ROBOTICS("Vision 2D/3D & Cinématique", "Vision 3D"),
    BENCH_PHONE("Banc MCU, Phone & Automate", "Banc/Phone"),
    PROTOCOLS_CYBER("Protocoles, Cyber & Firmware", "Protocoles"),
    JOURNAL_TP("Journal TP & Export SHA-256", "Journal TP")
}

enum class UserProfileMode(val label: String) {
    INGENIEUR("Ingénieur / Labo"),
    DECOUVERTE("Découverte")
}

enum class DemoScenario(
    val id: String,
    val title: String,
    val subtitle: String,
    val recommendedModule: LabModule
) {
    PID_DC_MOTOR(
        id = "pid_dc_motor",
        title = "1. Asservissement PID Moteur CC",
        subtitle = "Consigne échelon + réponse oscillante à régler en direct",
        recommendedModule = LabModule.OSCILLO_PID
    ),
    IMU_AHRS_FUSION(
        id = "imu_ahrs_fusion",
        title = "2. Fusion IMU 6-Axes (AHRS)",
        subtitle = "Signal brut dérivant vs filtre complémentaire sur cube 3D",
        recommendedModule = LabModule.VISION_ROBOTICS
    ),
    DIFF_ODOM_RADAR(
        id = "diff_odom_radar",
        title = "3. Odométrie Robot + Radar Polaire",
        subtitle = "Parcours carré avec glissement + obstacles détectés",
        recommendedModule = LabModule.VISION_ROBOTICS
    ),
    VIBRATION_FFT(
        id = "vibration_fft",
        title = "4. Vibration Moteur & Analyse FFT",
        subtitle = "Multi-fréquences (18 Hz, 47 Hz, 92 Hz) + harmoniques",
        recommendedModule = LabModule.OSCILLO_PID
    ),
    IOT_BROWNOUT_AUTOMATE(
        id = "iot_brownout_automate",
        title = "5. Nœud IoT + Brownout & Automate",
        subtitle = "Chute V_BAT < 3.4V au pic courant + déclenchement alerte",
        recommendedModule = LabModule.BENCH_PHONE
    )
}

enum class AcquisitionSourceType(val label: String) {
    SIMULATOR("Simulateur Intégré"),
    ANDROID_SENSORS("Capteurs Smartphone"),
    ANDROID_AUDIO("Microphone (dB / FFT)"),
    ANDROID_GPS("GPS / NMEA"),
    USB_OTG("USB OTG Série"),
    BLUETOOTH_SPP("Bluetooth Classic (SPP)"),
    BLE_GATT("BLE GATT"),
    NETWORK("Réseau (WS/TCP/UDP/MQTT)")
}

enum class NetworkProtocol(val label: String, val defaultPort: Int, val defaultUrl: String) {
    WEBSOCKET("WebSocket", 8080, "ws://192.168.4.1:8080/ws"),
    TCP("TCP Socket", 9000, "192.168.4.1"),
    UDP("UDP Socket", 9001, "192.168.4.1"),
    MQTT("MQTT 3.1.1", 1883, "mqtt://192.168.4.1:1883"),
    ROSBRIDGE("rosbridge (ROS 2)", 9090, "ws://192.168.4.1:9090")
}

enum class ChannelFilterType(val label: String) {
    NONE("Aucun (Brut)"),
    LOW_PASS_IIR("Passe-Bas IIR"),
    HIGH_PASS_IIR("Passe-Haut IIR"),
    MOVING_AVERAGE("Moyenne Glissante"),
    COMPLEMENTARY("Filtre Complémentaire")
}

enum class VirtualFormulaType(val label: String, val expression: String, val unit: String) {
    POWER_VI("Puissance P = V × I", "V_BAT * I_MOT", "W"),
    ENERGY_J("Énergie Cumulée", "∫ P dt", "J"),
    ACCEL_NORM("Norme Accélération", "sqrt(AX² + AY² + AZ²)", "m/s²"),
    PID_ERROR("Erreur e = Consigne - Mesure", "SETPOINT - PID_OUT", "u"),
    ENCODER_RPM("Vitesse Encodeur", "ENC_L → RPM", "tr/min")
}

data class TelemetryChannel(
    val id: String,
    val name: String,
    val unit: String,
    val colorIndex: Int,
    val scaleA: Float = 1f,
    val offsetB: Float = 0f,
    val filterType: ChannelFilterType = ChannelFilterType.NONE,
    val filterAlpha: Float = 0.2f,
    val visible: Boolean = true,
    val isVirtual: Boolean = false,
    val virtualFormula: VirtualFormulaType? = null,
    val samples: List<Float> = emptyList(),
    val latestRaw: Float = 0f,
    val latestCalibrated: Float = 0f,
    val latestFiltered: Float = 0f,
    val minVal: Float = 0f,
    val maxVal: Float = 0f,
    val avgVal: Float = 0f,
    val rmsVal: Float = 0f
)

data class TimingMetrics(
    val dtMinMs: Float = 16.0f,
    val dtAvgMs: Float = 16.6f,
    val dtMaxMs: Float = 18.2f,
    val realHz: Float = 60.0f,
    val jitterMs: Float = 0.8f,
    val totalFrames: Long = 0L,
    val droppedPackets: Int = 0
)

enum class TriggerMode(val label: String) {
    AUTO("Auto"),
    NORMAL("Normal"),
    SINGLE("Single-Shot")
}

enum class TriggerSlope(val label: String) {
    RISING("Front Montant ↑"),
    FALLING("Front Descendant ↓")
}

data class TriggerConfig(
    val mode: TriggerMode = TriggerMode.AUTO,
    val slope: TriggerSlope = TriggerSlope.RISING,
    val level: Float = 0f,
    val channelId: String = "AX",
    val armedSingle: Boolean = false,
    val triggered: Boolean = true
)

enum class FftWindowType(val label: String) {
    RECTANGULAR("Rectangulaire"),
    HANN("Hann"),
    HAMMING("Hamming")
}

data class FftPeak(
    val frequencyHz: Float,
    val magnitude: Float
)

data class FftResult(
    val frequencies: List<Float> = emptyList(),
    val magnitudes: List<Float> = emptyList(),
    val peaks: List<FftPeak> = emptyList(),
    val sampleRateHz: Float = 60f
)

enum class PidPlantType(val label: String) {
    DC_MOTOR("Moteur CC (Vitesse/Pos)"),
    THERMAL_NODE("Système Thermique")
}

enum class SetpointProfile(val label: String) {
    STEP("Échelon"),
    TRAPEZOIDAL_RAMP("Rampe Trapézoïdale"),
    S_CURVE("Courbe en S")
}

data class PidConfig(
    val plantType: PidPlantType = PidPlantType.DC_MOTOR,
    val setpointProfile: SetpointProfile = SetpointProfile.STEP,
    val targetSetpoint: Float = 100f,
    val kp: Float = 1.6f,
    val ki: Float = 0.85f,
    val kd: Float = 0.14f,
    val antiWindup: Boolean = true,
    val isLiveLoopActive: Boolean = false
)

data class PidMetrics(
    val riseTimeSec: Float = 0f,
    val overshootPct: Float = 0f,
    val settlingTime2PctSec: Float = 0f,
    val settlingTime5PctSec: Float = 0f,
    val steadyStateError: Float = 0f
)

data class PidSimulationResult(
    val timeSec: List<Float> = emptyList(),
    val setpoint: List<Float> = emptyList(),
    val response: List<Float> = emptyList(),
    val effort: List<Float> = emptyList(),
    val metrics: PidMetrics = PidMetrics()
)

enum class AttitudeInputMode(val label: String) {
    EULER("Angles d'Euler (R/P/Y)"),
    QUATERNION("Quaternions (w, x, y, z)")
}

data class ImuPose(
    val rawRollDeg: Float = 0f,
    val rawPitchDeg: Float = 0f,
    val rawYawDeg: Float = 0f,
    val fusedRollDeg: Float = 0f,
    val fusedPitchDeg: Float = 0f,
    val fusedYawDeg: Float = 0f,
    val qw: Float = 1f,
    val qx: Float = 0f,
    val qy: Float = 0f,
    val qz: Float = 0f
)

data class OdometryPoint(
    val x: Float,
    val y: Float,
    val thetaRad: Float
)

data class PolarScanPoint(
    val angleDeg: Float,
    val distanceCm: Float
)

enum class BenchWaveformType(val label: String) {
    SINE("Sinus"),
    SQUARE("Carré"),
    TRIANGLE("Triangle"),
    RAMP("Rampe"),
    WHITE_NOISE("Bruit Blanc"),
    BUTTON_BOUNCE("Rebonds Bouton"),
    THERMAL_DRIFT("Dérive Thermique"),
    LIPO_BROWNOUT("LiPo + Brownout"),
    PACKET_LOSS("Perte de Paquets")
}

enum class McuBoardType(val label: String, val logicVoltage: String, val notes: String) {
    ESP32("ESP32 DevKit", "3.3V", "ADC2 indisponible quand le Wi-Fi est actif. GPIO 34-39 en entrée seule."),
    ESP32_S3("ESP32-S3", "3.3V", "USB-OTG natif sur GPIO19/20. Éviter GPIO0/45/46 au boot (strapping)."),
    STM32_BLUEPILL("STM32F103 BluePill", "3.3V (5V tol. partiel)", "Broches PB3/PB4 réservées JTAG par défaut. CAN sur PA11/PA12."),
    ARDUINO_UNO("Arduino Uno / Nano", "5.0V", "Attention : 5V direct détruit un capteur 3.3V sans pont diviseur !"),
    RPI_PICO("Raspberry Pi Pico", "3.3V", "Seulement 3 broches ADC (GP26-28). PIO programmable pour PWM/UART.")
}

data class McuPinConstraint(
    val pinName: String,
    val functions: List<String>,
    val level: String,
    val status: String,
    val warning: String?
)

enum class ProtocolFormat(val label: String) {
    CSV("CSV"),
    JSON("JSON"),
    KEY_VALUE("Clé=Valeur"),
    NMEA_GPS("NMEA GPS"),
    HEX_BINARY("Hex Binaire / CRC"),
    CAN_BUS("Bus CAN (ID + 8B)"),
    MODBUS_DYNAMIXEL("Modbus / Dynamixel")
}

data class DecodedField(
    val key: String,
    val value: String,
    val status: String = "OK"
)

data class DecodedFrameResult(
    val format: ProtocolFormat,
    val valid: Boolean,
    val summary: String,
    val fields: List<DecodedField>,
    val checksumInfo: String,
    val securityAlert: String? = null
)

data class SecurityAuditFinding(
    val severity: String, // OK, WARN, CRIT
    val title: String,
    val detail: String
)

enum class FirmwareLanguage(val label: String) {
    CPP_ESP32_ARDUINO("C++ (Arduino / ESP32)"),
    CPP_STM32("C/C++ (STM32 HAL)"),
    MICROPYTHON("MicroPython (ESP32 / Pico)")
}

data class AutomateRule(
    val id: String,
    val name: String,
    val channelName: String,
    val condition: String, // "<" or ">"
    val threshold: Float,
    val actionType: String, // "Intent Broadcast Automate", "Webhook HTTP Local", "Torche / Alerte"
    val targetEndpoint: String,
    val enabled: Boolean = true,
    val triggerCount: Int = 0,
    val lastTriggeredAt: String = "Jamais"
)

data class SensorAuditItem(
    val name: String,
    val present: Boolean,
    val vendor: String,
    val maxFreqHz: String
)

data class PhoneHardwareAudit(
    val modelName: String,
    val androidVersion: String,
    val abi: String,
    val batteryVoltageMv: Int,
    val batteryTempC: Float,
    val batteryLevelPct: Int,
    val batteryTech: String,
    val batteryStatus: String,
    val usbOtgSupported: Boolean,
    val bleSupported: Boolean,
    val bluetoothEnabled: Boolean,
    val rootOrUnlockIndicators: String,
    val sensors: List<SensorAuditItem>,
    val roboticsScore: Int,
    val recommendation: String
)

data class HardwareDeviceEntry(
    val id: String,
    val name: String,
    val detail: String,
    val sourceType: AcquisitionSourceType
)
