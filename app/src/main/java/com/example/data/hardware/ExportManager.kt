package com.example.data.hardware

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.LabMarkerEntity
import com.example.domain.engine.ProtocolAndCyberEngine
import com.example.domain.model.PidConfig
import com.example.domain.model.PidMetrics
import com.example.domain.model.TelemetryChannel
import com.example.domain.model.TimingMetrics
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportFormat(val ext: String, val mimeType: String, val label: String) {
    CSV("csv", "text/csv", "CSV Mesures"),
    JSON("json", "application/json", "JSON Structuré"),
    MARKDOWN("md", "text/markdown", "Rapport TP (.md)")
}

data class ExportArtifact(
    val filename: String,
    val content: String,
    val sha256: String,
    val format: ExportFormat
)

object ExportManager {

    fun buildExportArtifact(
        format: ExportFormat,
        sessionTitle: String,
        sourceLabel: String,
        channels: List<TelemetryChannel>,
        pid: PidConfig,
        pidMetrics: PidMetrics,
        timing: TimingMetrics,
        markers: List<LabMarkerEntity>
    ): ExportArtifact {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.FRANCE).format(Date())
        val isoTime = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date())
        val safeTitle = sessionTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifEmpty { "TP_SEIoT" }

        val rawContent = when (format) {
            ExportFormat.CSV -> buildCsv(channels, timing, markers, isoTime)
            ExportFormat.JSON -> buildJson(sessionTitle, sourceLabel, channels, pid, pidMetrics, timing, markers, isoTime)
            ExportFormat.MARKDOWN -> buildMarkdownReport(sessionTitle, sourceLabel, channels, pid, pidMetrics, timing, markers, isoTime)
        }

        val hash = ProtocolAndCyberEngine.sha256Hex(rawContent)
        val finalContent = when (format) {
            ExportFormat.CSV -> "$rawContent\n# SHA256_INTEGRITY=$hash\n# TIMESTAMP=$isoTime\n# AUTHOR=GBAGUIDI Exauce ({ Ex Baud })\n"
            ExportFormat.JSON -> {
                val obj = JSONObject(rawContent)
                obj.put("sha256_payload_before_seal", hash)
                obj.toString(2)
            }
            ExportFormat.MARKDOWN -> "$rawContent\n---\n**Empreinte d'intégrité SHA-256 (corps certifié)** : `$hash`  \n**Horodatage** : `$isoTime`  \n**Généré par** : SEIoT-Lab — GBAGUIDI Exaucé (`{ Ex Baud }`)\n"
        }
        val finalHash = ProtocolAndCyberEngine.sha256Hex(finalContent)

        return ExportArtifact(
            filename = "SEIoT_${safeTitle}_$stamp.${format.ext}",
            content = finalContent,
            sha256 = finalHash,
            format = format
        )
    }

    private fun buildCsv(
        channels: List<TelemetryChannel>,
        timing: TimingMetrics,
        markers: List<LabMarkerEntity>,
        isoTime: String
    ): String = buildString {
        appendLine("# SEIoT-Lab CSV Export | Date=$isoTime | FreqHz=${"%.2f".format(timing.realHz)} | JitterMs=${"%.2f".format(timing.jitterMs)}")
        val active = channels.filter { it.samples.isNotEmpty() }
        val maxLen = active.maxOfOrNull { it.samples.size } ?: 0
        append("index,")
        appendLine(active.joinToString(",") { "${it.name}(${it.unit})" })
        for (i in 0 until maxLen) {
            append(i).append(',')
            appendLine(active.joinToString(",") { ch ->
                val v = ch.samples.getOrNull(i) ?: ch.latestFiltered
                String.format(Locale.US, "%.4f", v)
            })
        }
        if (markers.isNotEmpty()) {
            appendLine("# MARQUEURS_TP")
            markers.forEach { m ->
                appendLine("# t=${String.format(Locale.US, "%.2f", m.elapsedSec)}s | ${m.note} | ${m.channelSnapshot}")
            }
        }
    }

    private fun buildJson(
        title: String,
        sourceLabel: String,
        channels: List<TelemetryChannel>,
        pid: PidConfig,
        pidMetrics: PidMetrics,
        timing: TimingMetrics,
        markers: List<LabMarkerEntity>,
        isoTime: String
    ): String {
        val root = JSONObject()
        root.put("app", "SEIoT-Lab")
        root.put("author", "GBAGUIDI Exaucé ({ Ex Baud })")
        root.put("session_title", title)
        root.put("source", sourceLabel)
        root.put("exported_at", isoTime)

        root.put("timing", JSONObject().apply {
            put("dt_min_ms", timing.dtMinMs)
            put("dt_avg_ms", timing.dtAvgMs)
            put("dt_max_ms", timing.dtMaxMs)
            put("real_hz", timing.realHz)
            put("jitter_ms", timing.jitterMs)
            put("total_frames", timing.totalFrames)
        })

        root.put("pid", JSONObject().apply {
            put("plant", pid.plantType.label)
            put("kp", pid.kp)
            put("ki", pid.ki)
            put("kd", pid.kd)
            put("setpoint", pid.targetSetpoint)
            put("anti_windup", pid.antiWindup)
            put("rise_time_s", pidMetrics.riseTimeSec)
            put("overshoot_pct", pidMetrics.overshootPct)
            put("settling_2pct_s", pidMetrics.settlingTime2PctSec)
            put("steady_error", pidMetrics.steadyStateError)
        })

        val chArr = JSONArray()
        channels.forEach { ch ->
            chArr.put(JSONObject().apply {
                put("id", ch.id)
                put("name", ch.name)
                put("unit", ch.unit)
                put("scale_a", ch.scaleA)
                put("offset_b", ch.offsetB)
                put("filter", ch.filterType.label)
                put("min", ch.minVal)
                put("max", ch.maxVal)
                put("avg", ch.avgVal)
                put("rms", ch.rmsVal)
                put("samples_tail", JSONArray(ch.samples.takeLast(64).map { it.toDouble() }))
            })
        }
        root.put("channels", chArr)

        val mArr = JSONArray()
        markers.forEach { m ->
            mArr.put(JSONObject().apply {
                put("elapsed_s", m.elapsedSec)
                put("note", m.note)
                put("snapshot", m.channelSnapshot)
            })
        }
        root.put("markers", mArr)
        return root.toString(2)
    }

    private fun buildMarkdownReport(
        title: String,
        sourceLabel: String,
        channels: List<TelemetryChannel>,
        pid: PidConfig,
        pidMetrics: PidMetrics,
        timing: TimingMetrics,
        markers: List<LabMarkerEntity>,
        isoTime: String
    ): String = buildString {
        appendLine("# Rapport de Travaux Pratiques — $title")
        appendLine()
        appendLine("- **Station** : SEIoT-Lab (100% Hors-Ligne)")
        appendLine("- **Source active** : $sourceLabel")
        appendLine("- **Date d'export** : $isoTime")
        appendLine("- **Cadence mesurée** : ${"%.2f".format(timing.realHz)} Hz (dt moy = ${"%.2f".format(timing.dtAvgMs)} ms, jitter = ${"%.2f".format(timing.jitterMs)} ms)")
        appendLine()
        appendLine("## 1. Synthèse des Canaux de Télémétrie")
        appendLine("| Canal | Unité | Filtre | Min | Moy | Max | RMS |")
        appendLine("|---|---|---|---|---|---|---|")
        channels.forEach { ch ->
            appendLine("| ${ch.name} | ${ch.unit} | ${ch.filterType.label} | ${"%.2f".format(ch.minVal)} | ${"%.2f".format(ch.avgVal)} | ${"%.2f".format(ch.maxVal)} | ${"%.2f".format(ch.rmsVal)} |")
        }
        appendLine()
        appendLine("## 2. Paramètres & Performances Asservissement PID")
        appendLine("- Modèle : ${pid.plantType.label} | Profil : ${pid.setpointProfile.label}")
        appendLine("- Gains : `Kp=${pid.kp}`, `Ki=${pid.ki}`, `Kd=${pid.kd}` (Anti-Windup=${pid.antiWindup})")
        appendLine("- Temps de montée : `${"%.2f".format(pidMetrics.riseTimeSec)} s` | Dépassement : `${"%.1f".format(pidMetrics.overshootPct)} %` | Établissement ±2% : `${"%.2f".format(pidMetrics.settlingTime2PctSec)} s` | Erreur statique : `${"%.2f".format(pidMetrics.steadyStateError)}`")
        appendLine()
        appendLine("## 3. Journal des Annotations Horodatées (${markers.size})")
        if (markers.isEmpty()) {
            appendLine("_Aucun marqueur enregistré._")
        } else {
            markers.forEach { m ->
                appendLine("- **[t = ${"%.2f".format(m.elapsedSec)}s]** ${m.note} — _(${m.channelSnapshot})_")
            }
        }
        appendLine()
    }

    fun writeToSafUri(context: Context, uri: Uri, content: String): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(content.toByteArray(Charsets.UTF_8))
                os.flush()
            }
            true
        }.getOrDefault(false)
    }

    fun shareExportViaFileProvider(context: Context, artifact: ExportArtifact) {
        runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(dir, artifact.filename)
            outFile.writeText(artifact.content, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = artifact.format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "SEIoT-Lab Export (${artifact.filename}) [SHA256:${artifact.sha256.take(12)}]")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Partager ${artifact.filename}"))
        }
    }
}
