package com.example.domain.engine

import com.example.domain.model.DecodedField
import com.example.domain.model.DecodedFrameResult
import com.example.domain.model.FirmwareLanguage
import com.example.domain.model.McuBoardType
import com.example.domain.model.McuPinConstraint
import com.example.domain.model.NetworkProtocol
import com.example.domain.model.PidConfig
import com.example.domain.model.ProtocolFormat
import com.example.domain.model.SecurityAuditFinding
import com.example.domain.model.TelemetryChannel
import org.json.JSONObject
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class BusTroubleshootingGuide(
    val busName: String,
    val symptoms: String,
    val checklist: List<String>
)

object ProtocolAndCyberEngine {

    fun sha256Hex(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun hmacSha256Hex(payload: String, secretKey: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secretKey.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun crc8Maxim(bytes: ByteArray): Int {
        var crc = 0
        for (b in bytes) {
            var data = b.toInt() and 0xFF
            for (i in 0 until 8) {
                val mix = (crc xor data) and 0x01
                crc = crc ushr 1
                if (mix != 0) crc = crc xor 0x8C
                data = data ushr 1
            }
        }
        return crc and 0xFF
    }

    fun crc16Modbus(bytes: ByteArray): Int {
        var crc = 0xFFFF
        for (b in bytes) {
            crc = crc xor (b.toInt() and 0xFF)
            for (i in 0 until 8) {
                crc = if ((crc and 0x0001) != 0) (crc ushr 1) xor 0xA001 else crc ushr 1
            }
        }
        return crc and 0xFFFF
    }

    fun decodeFrame(rawInput: String, format: ProtocolFormat): DecodedFrameResult {
        val trimmed = rawInput.trim()
        val cyberAlert = detectPayloadAnomalies(trimmed)
        if (trimmed.isEmpty()) {
            return DecodedFrameResult(format, false, "Trame vide", emptyList(), "—", cyberAlert)
        }

        return when (format) {
            ProtocolFormat.CSV -> {
                val parts = trimmed.split(",", ";").map { it.trim() }
                val fields = parts.mapIndexed { idx, v ->
                    val ok = v.toFloatOrNull() != null
                    DecodedField("CH_${idx + 1}", v, if (ok) "FLOAT" else "TEXTE")
                }
                DecodedFrameResult(format, parts.isNotEmpty(), "${parts.size} colonne(s) CSV détectée(s)", fields, "Pas de CRC natif (CSV)", cyberAlert)
            }
            ProtocolFormat.JSON -> {
                runCatching {
                    val obj = JSONObject(trimmed)
                    val fields = mutableListOf<DecodedField>()
                    obj.keys().forEach { k ->
                        fields.add(DecodedField(k, obj.opt(k)?.toString() ?: "null", "JSON"))
                    }
                    DecodedFrameResult(format, true, "Objet JSON valide (${fields.size} champs)", fields, "Intégrité structurelle OK", cyberAlert)
                }.getOrElse {
                    DecodedFrameResult(format, false, "JSON invalide : ${it.message}", emptyList(), "Erreur syntaxe JSON", cyberAlert)
                }
            }
            ProtocolFormat.KEY_VALUE -> {
                val pairs = trimmed.split(",", " ", ";").filter { it.contains("=") || it.contains(":") }
                val fields = pairs.map { p ->
                    val sep = if (p.contains("=")) "=" else ":"
                    val kv = p.split(sep, limit = 2)
                    DecodedField(kv[0].trim(), kv.getOrElse(1) { "" }.trim(), "KV")
                }
                DecodedFrameResult(format, fields.isNotEmpty(), "${fields.size} paire(s) Clé=Valeur", fields, "Validation syntaxique OK", cyberAlert)
            }
            ProtocolFormat.NMEA_GPS -> {
                val starIdx = trimmed.indexOf('*')
                val hasHeader = trimmed.startsWith("$")
                var xorCalc = 0
                val body = if (hasHeader && starIdx > 1) trimmed.substring(1, starIdx) else trimmed.removePrefix("$")
                body.forEach { xorCalc = xorCalc xor it.code }
                val expectedHex = "%02X".format(xorCalc)
                val providedHex = if (starIdx in 1 until trimmed.length - 1) trimmed.substring(starIdx + 1).take(2).uppercase() else "ABSENT"
                val valid = hasHeader && expectedHex == providedHex
                val cols = body.split(",")
                val fields = listOf(
                    DecodedField("Phrase NMEA", cols.firstOrNull() ?: "?", if (valid) "OK" else "WARN"),
                    DecodedField("Heure / UTC", cols.getOrElse(1) { "—" }),
                    DecodedField("Latitude", "${cols.getOrElse(2) { "—" }} ${cols.getOrElse(3) { "" }}"),
                    DecodedField("Longitude", "${cols.getOrElse(4) { "—" }} ${cols.getOrElse(5) { "" }}")
                )
                DecodedFrameResult(
                    format,
                    valid,
                    if (valid) "Trame NMEA valide" else "Checksum NMEA invalide ou absent",
                    fields,
                    "XOR calculé: *$expectedHex | Reçu: *$providedHex",
                    cyberAlert
                )
            }
            ProtocolFormat.HEX_BINARY -> {
                val bytes = parseHexBytes(trimmed)
                if (bytes == null || bytes.isEmpty()) {
                    DecodedFrameResult(format, false, "Octets hexadécimaux invalides (ex: AA 55 04 10 2F)", emptyList(), "Erreur parsing HEX", cyberAlert)
                } else {
                    val crc8 = crc8Maxim(bytes)
                    val crc16 = crc16Modbus(bytes)
                    val sum8 = bytes.sumOf { it.toInt() and 0xFF } and 0xFF
                    val fields = bytes.mapIndexed { idx, b ->
                        DecodedField("Byte[$idx]", "0x%02X (${b.toInt() and 0xFF})".format(b), "HEX")
                    }
                    DecodedFrameResult(
                        format,
                        true,
                        "${bytes.size} octet(s) binaire(s) décodé(s)",
                        fields,
                        "Sum8: 0x%02X | CRC-8: 0x%02X | CRC-16 Modbus: 0x%04X".format(sum8, crc8, crc16),
                        cyberAlert
                    )
                }
            }
            ProtocolFormat.CAN_BUS -> {
                // Format supporté: "0x181#11 22 33 44 55 66 77 88" ou "181#11223344"
                val parts = trimmed.split("#", limit = 2)
                val idStr = parts.getOrNull(0)?.trim()?.removePrefix("0x")?.removePrefix("0X") ?: ""
                val idVal = idStr.toLongOrNull(16)
                val payload = parseHexBytes(parts.getOrElse(1) { "" })
                if (idVal == null || payload == null || payload.size > 8) {
                    DecodedFrameResult(format, false, "Format CAN attendu: 0x181#11 22 33 44 55 66 77 88 (max 8 octets)", emptyList(), "Erreur trame CAN", cyberAlert)
                } else {
                    val isExt = idVal > 0x7FF
                    val fields = mutableListOf(
                        DecodedField("CAN ID", "0x${idVal.toString(16).uppercase()} (${if (isExt) "29-bit Ext" else "11-bit Std"})", "CAN"),
                        DecodedField("DLC", "${payload.size} octets", "OK")
                    )
                    if (payload.size >= 2) {
                        val u16 = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
                        fields.add(DecodedField("Word0 (Big-Endian)", "$u16 (0x%04X)".format(u16)))
                    }
                    payload.forEachIndexed { i, b ->
                        fields.add(DecodedField("D$i", "0x%02X (${b.toInt() and 0xFF})".format(b)))
                    }
                    DecodedFrameResult(format, true, "Trame CAN décodée (DLC=${payload.size})", fields, "Arbitrage ID OK", cyberAlert)
                }
            }
            ProtocolFormat.MODBUS_DYNAMIXEL -> {
                val bytes = parseHexBytes(trimmed)
                if (bytes == null || bytes.size < 4) {
                    DecodedFrameResult(format, false, "Trame Modbus/Dynamixel >= 4 octets requise", emptyList(), "Erreur longueur", cyberAlert)
                } else if ((bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xFF) == 0xFF) {
                    // Dynamixel Protocol 1.0: FF FF ID LEN INST ... CHK
                    val id = bytes[2].toInt() and 0xFF
                    val len = bytes[3].toInt() and 0xFF
                    val inst = bytes.getOrNull(4)?.let { it.toInt() and 0xFF } ?: 0
                    val sum = bytes.drop(2).dropLast(1).sumOf { it.toInt() and 0xFF }
                    val expectedChk = (sum.inv()) and 0xFF
                    val gotChk = bytes.last().toInt() and 0xFF
                    DecodedFrameResult(
                        format,
                        expectedChk == gotChk,
                        "Trame Dynamixel 1.0 ID=$id",
                        listOf(
                            DecodedField("ID Servo", "$id"),
                            DecodedField("Longueur", "$len"),
                            DecodedField("Instruction", "0x%02X".format(inst))
                        ),
                        "Checksum Dynamixel calculé: 0x%02X | Reçu: 0x%02X".format(expectedChk, gotChk),
                        cyberAlert
                    )
                } else {
                    // Modbus RTU: ADDR FUNC DATA... CRC_LO CRC_HI
                    val addr = bytes[0].toInt() and 0xFF
                    val func = bytes[1].toInt() and 0xFF
                    val dataOnly = bytes.copyOfRange(0, bytes.size - 2)
                    val calcCrc = crc16Modbus(dataOnly)
                    val gotCrc = (bytes[bytes.size - 2].toInt() and 0xFF) or ((bytes[bytes.size - 1].toInt() and 0xFF) shl 8)
                    DecodedFrameResult(
                        format,
                        calcCrc == gotCrc,
                        "Trame Modbus RTU Esclave=$addr Func=0x%02X".format(func),
                        listOf(
                            DecodedField("Adresse Esclave", "$addr"),
                            DecodedField("Code Fonction", "0x%02X".format(func)),
                            DecodedField("Payload", "${bytes.size - 4} octet(s)")
                        ),
                        "CRC-16 Modbus calculé: 0x%04X | Reçu: 0x%04X".format(calcCrc, gotCrc),
                        cyberAlert
                    )
                }
            }
        }
    }

    private fun parseHexBytes(input: String): ByteArray? {
        val cleaned = input.replace("0x", "", ignoreCase = true)
            .replace(",", " ")
            .trim()
        val tokens = if (cleaned.contains(" ")) cleaned.split(Regex("\\s+")) else cleaned.chunked(2)
        if (tokens.isEmpty()) return null
        val out = ByteArray(tokens.size)
        for (i in tokens.indices) {
            val v = tokens[i].toIntOrNull(16) ?: return null
            if (v !in 0..255) return null
            out[i] = v.toByte()
        }
        return out
    }

    fun detectPayloadAnomalies(payload: String): String? {
        val lower = payload.lowercase()
        return when {
            lower.contains("nan") || lower.contains("inf") -> "Anomalie détectée : valeur flottante non définie (NaN / Inf)."
            lower.contains("<script") || lower.contains("';") || lower.contains(";drop") ||
                lower.contains("; drop") || lower.contains("drop table") || lower.contains("--") ||
                payload.contains('\u0000') ->
                "ALERTE CYBER : Motif d'injection ou caractère nul détecté dans la trame !"
            payload.length > 512 -> "Avertissement : Trame surdimensionnée (${payload.length} car.) — risque de dépassement de tampon MCU."
            else -> null
        }
    }

    fun auditConfiguredTransport(
        protocol: NetworkProtocol,
        url: String,
        samplePayload: String
    ): List<SecurityAuditFinding> {
        val findings = mutableListOf<SecurityAuditFinding>()
        val u = url.trim().lowercase()
        when {
            protocol == NetworkProtocol.MQTT && !u.startsWith("mqtts://") ->
                findings.add(SecurityAuditFinding("CRIT", "Broker MQTT en clair (port 1883)", "Les identifiants et commandes robot circulent sans TLS. Utilisez mqtts:// (8883) sur réseau non isolé."))
            (protocol == NetworkProtocol.WEBSOCKET || protocol == NetworkProtocol.ROSBRIDGE) && u.startsWith("ws://") ->
                findings.add(SecurityAuditFinding("WARN", "WebSocket non chiffré (ws://)", "Préférez wss:// avec certificat TLS hors laboratoire local isolé."))
            protocol == NetworkProtocol.TCP || protocol == NetworkProtocol.UDP ->
                findings.add(SecurityAuditFinding("WARN", "Socket TCP/UDP brut sans authentification", "Ajoutez un tag HMAC-SHA256 ou un numéro de séquence anti-rejeu sur les commandes critiques (E-STOP / PWM)."))
            else ->
                findings.add(SecurityAuditFinding("OK", "Transport chiffré configuré", "Le canal utilise un préfixe TLS sécurisé."))
        }

        val anomaly = detectPayloadAnomalies(samplePayload)
        if (anomaly != null) {
            findings.add(SecurityAuditFinding("CRIT", "Anomalie de Trame Détectée", anomaly))
        } else {
            findings.add(SecurityAuditFinding("OK", "Intégrité syntaxique de la trame", "Aucune injection ni NaN détecté sur l'échantillon analysé."))
        }
        return findings
    }

    fun getMcuPinConstraints(board: McuBoardType): List<McuPinConstraint> = when (board) {
        McuBoardType.ESP32 -> listOf(
            McuPinConstraint("GPIO34–39", listOf("ADC1"), "3.3V", "OK", "Entrée seule uniquement (pas de PWM ni pull-up interne)."),
            McuPinConstraint("GPIO4 / 25–27", listOf("ADC2", "PWM", "DAC"), "3.3V", "WARN", "Conflit Wi-Fi : ADC2 inutilisable lorsque le Wi-Fi est actif !"),
            McuPinConstraint("GPIO21 / 22", listOf("I2C SDA/SCL"), "3.3V", "OK", "Bus I2C standard. Ajouter pull-up 4.7 kΩ vers 3.3V."),
            McuPinConstraint("GPIO0 / 2 / 12", listOf("STRAPPING"), "3.3V", "CRIT", "Broches de boot (strapping) : ne pas forcer à l'état critique au démarrage.")
        )
        McuBoardType.ESP32_S3 -> listOf(
            McuPinConstraint("GPIO1–10", listOf("ADC1", "PWM"), "3.3V", "OK", "Canaux ADC1 sûrs même avec Wi-Fi/BLE actifs."),
            McuPinConstraint("GPIO19 / 20", listOf("USB D-/D+"), "3.3V", "WARN", "Réservés à l'USB OTG natif (console série CDC)."),
            McuPinConstraint("GPIO8 / 9", listOf("I2C"), "3.3V", "OK", "Matrice GPIO flexible pour I2C/SPI/UART.")
        )
        McuBoardType.STM32_BLUEPILL -> listOf(
            McuPinConstraint("PA0–PA7", listOf("ADC12", "PWM TIM2/3"), "3.3V", "OK", "Entrées analogiques 12 bits (0–3.3V strict)."),
            McuPinConstraint("PB6 / PB7", listOf("I2C1", "UART1"), "5V Tol.", "OK", "Broches tolérantes 5V en numérique (pas en mode ADC)."),
            McuPinConstraint("PA11 / PA12", listOf("CAN RX/TX", "USB"), "3.3V", "WARN", "USB et CAN1 partagent la SRAM et les broches sur STM32F103.")
        )
        McuBoardType.ARDUINO_UNO -> listOf(
            McuPinConstraint("A0–A5", listOf("ADC 10-bit", "I2C A4/A5"), "5.0V", "WARN", "Niveaux 5V : utiliser un pont diviseur ou level-shifter pour capteurs 3.3V !"),
            McuPinConstraint("D3, D5, D6, D9–11", listOf("PWM"), "5.0V", "OK", "Sorties PWM ~490/980 Hz (8 bits)."),
            McuPinConstraint("D0 / D1", listOf("UART RX/TX"), "5.0V", "WARN", "Partagé avec le convertisseur USB-Série.")
        )
        McuBoardType.RPI_PICO -> listOf(
            McuPinConstraint("GP26–GP28", listOf("ADC0–2"), "3.3V", "OK", "3 canaux ADC 12 bits seulement. VREF propre recommandé."),
            McuPinConstraint("GP0 / GP1", listOf("UART0", "I2C0"), "3.3V", "OK", "Broches flexibles via multiplexeur matériel."),
            McuPinConstraint("GP2–GP15", listOf("PWM", "SPI", "PIO"), "3.3V", "OK", "Supports PWM 16 canaux et machines d'état PIO.")
        )
    }

    fun getBusTroubleshootingGuides(): List<BusTroubleshootingGuide> = listOf(
        BusTroubleshootingGuide(
            busName = "Bus I2C (SDA / SCL)",
            symptoms = "Capteur non détecté, bus bloqué à 0V ou NACK constant",
            checklist = listOf(
                "Vérifier la présence de résistances de pull-up (2.2 kΩ à 4.7 kΩ vers 3.3V).",
                "Contrôler les conflits d'adresse 7 bits (ex: deux MPU6050 sur 0x68 sans AD0 à VCC).",
                "Si SDA est figé à LOW après reset MCU, envoyer 9 impulsions d'horloge sur SCL."
            )
        ),
        BusTroubleshootingGuide(
            busName = "Bus SPI (MOSI / MISO / SCK / CS)",
            symptoms = "Lecture 0xFF ou 0x00, données décalées d'un bit",
            checklist = listOf(
                "Aligner le mode SPI (CPOL / CPHA : Mode 0 vs Mode 3) avec la datasheet du capteur.",
                "Vérifier que la broche CS (Chip Select) passe bien à LOW avant la transaction.",
                "Réduire la fréquence SCK (< 1 MHz) si les fils dupont dépassent 15 cm."
            )
        ),
        BusTroubleshootingGuide(
            busName = "Liaison UART / USB-Série",
            symptoms = "Caractères illisibles, trames tronquées ou silence complet",
            checklist = listOf(
                "Croiser TX ↔ RX et relier impérativement la masse commune (GND).",
                "Vérifier le baudrate exact (115200 / 921600) et l'horloge HSE sur STM32.",
                "Adapter les niveaux logiques 5V ↔ 3.3V avant raccordement."
            )
        ),
        BusTroubleshootingGuide(
            busName = "Bus CAN (CAN_H / CAN_L)",
            symptoms = "Erreurs d'acquittement (ACK Error), Bus-Off rapide",
            checklist = listOf(
                "Mesurer ~60 Ω entre CAN_H et CAN_L hors tension (deux terminaisons de 120 Ω en parallèle).",
                "Un nœud isolé sans autre nœud actif ne reçoit pas de bit ACK et passe en erreur.",
                "Vérifier le même débit binaire (ex. 500 kbps / 1 Mbps) et le Point d'Échantillonnage."
            )
        )
    )

    fun generateFirmwareCode(
        language: FirmwareLanguage,
        board: McuBoardType,
        channels: List<TelemetryChannel>,
        pid: PidConfig,
        format: ProtocolFormat
    ): String {
        val activeCh = channels.filter { !it.isVirtual }.take(4).ifEmpty { channels.take(2) }
        val names = activeCh.joinToString(", ") { it.name }
        return when (language) {
            FirmwareLanguage.CPP_ESP32_ARDUINO -> buildString {
                appendLine("/*")
                appendLine(" * Firmware généré par SEIoT-Lab — Auteur : GBAGUIDI Exaucé ({ Ex Baud })")
                appendLine(" * Cible : ${board.label} | Format télémétrie : ${format.label}")
                appendLine(" * Canaux : $names")
                appendLine(" */")
                appendLine("#include <Arduino.h>")
                appendLine()
                appendLine("volatile bool estopActive = false;")
                appendLine("float kp = ${pid.kp}f, ki = ${pid.ki}f, kd = ${pid.kd}f;")
                appendLine("float setpoint = ${pid.targetSetpoint}f;")
                appendLine("float integral = 0.0f, prevErr = 0.0f;")
                appendLine("unsigned long lastMs = 0;")
                appendLine()
                appendLine("void setup() {")
                appendLine("  Serial.begin(115200);")
                appendLine("  delay(150);")
                appendLine("  Serial.println(\"{\\\"status\\\":\\\"SEIoT-Lab READY\\\",\\\"author\\\":\\\"{ Ex Baud }\\\"}\");")
                appendLine("}")
                appendLine()
                appendLine("void loop() {")
                appendLine("  if (Serial.available()) {")
                appendLine("    String cmd = Serial.readStringUntil('\\n');")
                appendLine("    cmd.trim();")
                appendLine("    if (cmd.indexOf(\"STOP\") >= 0 || cmd.indexOf(\"estop\") >= 0) estopActive = true;")
                appendLine("  }")
                appendLine("  unsigned long now = millis();")
                appendLine("  if (now - lastMs < 20) return; // 50 Hz déterministe")
                appendLine("  float dt = (now - lastMs) / 1000.0f; lastMs = now;")
                appendLine("  float vBat = analogRead(34) * (3.3f / 4095.0f) * 4.0f;")
                appendLine("  float mes = estopActive ? 0.0f : vBat * 10.0f;")
                appendLine("  float err = setpoint - mes;")
                appendLine("  integral = constrain(integral + err * dt, -200.0f, 200.0f);")
                appendLine("  float u = estopActive ? 0.0f : (kp * err + ki * integral + kd * (err - prevErr) / dt);")
                appendLine("  prevErr = err;")
                if (format == ProtocolFormat.JSON) {
                    appendLine("  Serial.printf(\"{\\\"V_BAT\\\":%.2f,\\\"PID_OUT\\\":%.2f,\\\"U\\\":%.2f}\\n\", vBat, mes, u);")
                } else {
                    appendLine("  Serial.printf(\"%.2f,%.2f,%.2f\\n\", vBat, mes, u);")
                }
                appendLine("}")
            }
            FirmwareLanguage.CPP_STM32 -> buildString {
                appendLine("/*")
                appendLine(" * Firmware STM32 HAL — Généré par SEIoT-Lab ({ Ex Baud })")
                appendLine(" * Cible : ${board.label} | Format : ${format.label}")
                appendLine(" */")
                appendLine("#include \"main.h\"")
                appendLine("#include <stdio.h>")
                appendLine("#include <string.h>")
                appendLine()
                appendLine("static float kp = ${pid.kp}f, ki = ${pid.ki}f, kd = ${pid.kd}f;")
                appendLine("static volatile uint8_t estop = 0;")
                appendLine()
                appendLine("void SEIoT_TelemetryTick(UART_HandleTypeDef *huart, float vBat, float meas) {")
                appendLine("  char txBuf[128];")
                appendLine("  float err = ${pid.targetSetpoint}f - meas;")
                appendLine("  float u = estop ? 0.0f : (kp * err);")
                if (format == ProtocolFormat.JSON) {
                    appendLine("  int n = snprintf(txBuf, sizeof(txBuf), \"{\\\"V_BAT\\\":%.2f,\\\"PID_OUT\\\":%.2f,\\\"U\\\":%.2f}\\r\\n\", vBat, meas, u);")
                } else {
                    appendLine("  int n = snprintf(txBuf, sizeof(txBuf), \"V_BAT=%.2f,PID_OUT=%.2f,U=%.2f\\r\\n\", vBat, meas, u);")
                }
                appendLine("  HAL_UART_Transmit(huart, (uint8_t*)txBuf, (uint16_t)n, 50);")
                appendLine("}")
            }
            FirmwareLanguage.MICROPYTHON -> buildString {
                appendLine("# Firmware MicroPython — SEIoT-Lab / GBAGUIDI Exaucé ({ Ex Baud })")
                appendLine("# Cible : ${board.label} | Canaux : $names")
                appendLine("import machine, time, math")
                appendLine()
                appendLine("adc = machine.ADC(machine.Pin(26 if 'Pico' in '${board.label}' else 34))")
                appendLine("kp, ki, kd = ${pid.kp}, ${pid.ki}, ${pid.kd}")
                appendLine("setpoint = ${pid.targetSetpoint}")
                appendLine("integral, prev_err, estop = 0.0, 0.0, False")
                appendLine()
                appendLine("while True:")
                appendLine("    t0 = time.ticks_ms()")
                appendLine("    raw = adc.read_u16() * 3.3 / 65535.0")
                appendLine("    v_bat = raw * 4.0")
                appendLine("    err = setpoint - (v_bat * 10.0)")
                appendLine("    integral = max(-200.0, min(200.0, integral + err * 0.02))")
                appendLine("    u = 0.0 if estop else (kp * err + ki * integral + kd * (err - prev_err) / 0.02)")
                appendLine("    prev_err = err")
                if (format == ProtocolFormat.JSON) {
                    appendLine("    print('{\"V_BAT\":%.2f,\"PID_OUT\":%.2f,\"U\":%.2f}' % (v_bat, v_bat * 10.0, u))")
                } else {
                    appendLine("    print('%.2f,%.2f,%.2f' % (v_bat, v_bat * 10.0, u))")
                }
                appendLine("    time.sleep_ms(20)")
            }
        }
    }
}
