package com.example

import com.example.domain.engine.PidAndRoboticsEngine
import com.example.domain.engine.ProtocolAndCyberEngine
import com.example.domain.engine.SignalProcessingEngine
import com.example.domain.model.FftWindowType
import com.example.domain.model.PidConfig
import com.example.domain.model.ProtocolFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

class SEIoTLabEnginesTest {

    @Test
    fun fftDetectsDominantFrequencies() {
        val fs = 60f
        val n = 256
        val samples = (0 until n).map { i ->
            val t = i / fs
            (3.0 * sin(2 * PI * 10.0 * t) + 1.5 * sin(2 * PI * 22.0 * t)).toFloat()
        }
        val fft = SignalProcessingEngine.computeFft(samples, n, fs, FftWindowType.HANN)
        assertTrue(fft.peaks.isNotEmpty())
        assertTrue("Top peak should be near 10 Hz, was ${fft.peaks[0].frequencyHz}", abs(fft.peaks[0].frequencyHz - 10f) < 1.0f)
    }

    @Test
    fun pidSimulationProducesValidStepMetrics() {
        val res = PidAndRoboticsEngine.simulatePid(PidConfig(kp = 1.8f, ki = 0.9f, kd = 0.2f, targetSetpoint = 100f))
        assertTrue(res.response.isNotEmpty())
        assertTrue(res.metrics.riseTimeSec > 0f)
        assertTrue(res.metrics.steadyStateError < 10f)
    }

    @Test
    fun planarArmInverseKinematicsReachesTarget() {
        val sol = PidAndRoboticsEngine.solvePlanarArmIK(1.2f, 0.8f, 1.1f, 0.9f, 0.6f, 2)
        assertFalse(sol.outOfReach)
        val end = sol.joints.last()
        assertEquals(0f, hypot(end.first - 1.2f, end.second - 0.8f), 0.05f)

        val far = PidAndRoboticsEngine.solvePlanarArmIK(3.5f, 3.5f, 1.1f, 0.9f, 0.6f, 2)
        assertTrue(far.outOfReach)
    }

    @Test
    fun protocolDecodersAndSha256Work() {
        val nmea = ProtocolAndCyberEngine.decodeFrame(
            "\$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*47",
            ProtocolFormat.NMEA_GPS
        )
        assertTrue(nmea.valid)
        assertTrue(nmea.fields.isNotEmpty())

        val can = ProtocolAndCyberEngine.decodeFrame("0x181#03 E8 10 20 00 00 4F A1", ProtocolFormat.CAN_BUS)
        assertTrue(can.valid)

        val inj = ProtocolAndCyberEngine.detectPayloadAnomalies("{\"x\":1};DROP TABLE")
        assertNotNull(inj)

        val hash = ProtocolAndCyberEngine.sha256Hex("SEIoT-Lab")
        assertEquals(64, hash.length)
    }
}
