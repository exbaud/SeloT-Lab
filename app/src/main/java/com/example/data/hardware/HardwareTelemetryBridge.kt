package com.example.data.hardware

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.example.domain.model.AcquisitionSourceType
import com.example.domain.model.AutomateRule
import com.example.domain.model.HardwareDeviceEntry
import com.example.domain.model.NetworkProtocol
import com.example.domain.model.PhoneHardwareAudit
import com.example.domain.model.SensorAuditItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.log10
import kotlin.math.sqrt

data class LiveHardwareSnapshot(
    val ax: Float = 0f,
    val ay: Float = 0f,
    val az: Float = 9.81f,
    val gx: Float = 0f,
    val gy: Float = 0f,
    val gz: Float = 0f,
    val mx: Float = 22f,
    val my: Float = -5f,
    val mz: Float = 40f,
    val rollDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val yawDeg: Float = 0f,
    val lightLux: Float = 320f,
    val pressureHpa: Float = 1013.2f,
    val proximityCm: Float = 5f,
    val audioDb: Float = 42f,
    val latitude: Double = 6.414,
    val longitude: Double = 2.341,
    val gpsSpeedMs: Float = 0f,
    val hasRealAccel: Boolean = false,
    val hasRealGyro: Boolean = false,
    val hasRealAudio: Boolean = false,
    val hasRealGps: Boolean = false
)

class HardwareTelemetryBridge(
    private val context: Context,
    private val scope: CoroutineScope
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _snapshot = MutableStateFlow(LiveHardwareSnapshot())
    val snapshot: StateFlow<LiveHardwareSnapshot> = _snapshot.asStateFlow()

    private val _incomingLines = MutableSharedFlow<String>(extraBufferCapacity = 128)
    val incomingLines = _incomingLines.asSharedFlow()

    private val _discoveredDevices = MutableStateFlow<List<HardwareDeviceEntry>>(emptyList())
    val discoveredDevices: StateFlow<List<HardwareDeviceEntry>> = _discoveredDevices.asStateFlow()

    private val _transportStatus = MutableStateFlow("Prêt (Simulateur / Capteurs)")
    val transportStatus: StateFlow<String> = _transportStatus.asStateFlow()

    private var sensorsActive = false
    private var audioJob: Job? = null
    private var gpsRegistered = false
    private var usbConnection: UsbDeviceConnection? = null
    private var usbOutEndpoint: UsbEndpoint? = null
    private var usbReadJob: Job? = null
    private var btSocket: BluetoothSocket? = null
    private var btReadJob: Job? = null
    private var bleGatt: BluetoothGatt? = null
    private var bleScanning = false

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private var webSocket: WebSocket? = null
    private var tcpSocket: Socket? = null
    private var netJob: Job? = null
    private var udpSocket: DatagramSocket? = null
    private var activeNetTarget: Pair<String, Int>? = null
    private var activeNetProtocol: NetworkProtocol = NetworkProtocol.WEBSOCKET

    fun startPhoneSensors() {
        if (sensorsActive) return
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val mag = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val rot = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val light = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
        val press = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        val prox = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

        listOfNotNull(accel, gyro, mag, rot, light, press, prox).forEach { s ->
            sensorManager.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME)
        }
        sensorsActive = true
        _snapshot.value = _snapshot.value.copy(
            hasRealAccel = accel != null,
            hasRealGyro = gyro != null
        )
    }

    fun stopPhoneSensors() {
        if (!sensorsActive) return
        sensorManager.unregisterListener(this)
        sensorsActive = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        val cur = _snapshot.value
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val roll = (atan2(ay.toDouble(), az.toDouble()) * 180.0 / PI).toFloat()
                val pitch = (atan2(-ax.toDouble(), sqrt((ay * ay + az * az).toDouble())) * 180.0 / PI).toFloat()
                _snapshot.value = cur.copy(ax = ax, ay = ay, az = az, rollDeg = roll, pitchDeg = pitch)
            }
            Sensor.TYPE_GYROSCOPE -> {
                _snapshot.value = cur.copy(gx = event.values[0], gy = event.values[1], gz = event.values[2])
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val yaw = (atan2(event.values[1].toDouble(), event.values[0].toDouble()) * 180.0 / PI).toFloat()
                _snapshot.value = cur.copy(mx = event.values[0], my = event.values[1], mz = event.values[2], yawDeg = yaw)
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                val rm = FloatArray(9)
                val orient = FloatArray(3)
                SensorManager.getRotationMatrixFromVector(rm, event.values)
                SensorManager.getOrientation(rm, orient)
                _snapshot.value = cur.copy(
                    yawDeg = Math.toDegrees(orient[0].toDouble()).toFloat(),
                    pitchDeg = Math.toDegrees(orient[1].toDouble()).toFloat(),
                    rollDeg = Math.toDegrees(orient[2].toDouble()).toFloat()
                )
            }
            Sensor.TYPE_LIGHT -> _snapshot.value = cur.copy(lightLux = event.values[0])
            Sensor.TYPE_PRESSURE -> _snapshot.value = cur.copy(pressureHpa = event.values[0])
            Sensor.TYPE_PROXIMITY -> _snapshot.value = cur.copy(proximityCm = event.values[0])
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    @SuppressLint("MissingPermission")
    fun startAudioCapture(): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            _transportStatus.value = "Micro refusé : mode simulateur audio actif"
            return false
        }
        if (audioJob?.isActive == true) return true
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(1024)
        val recorder = runCatching {
            AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf)
        }.getOrNull() ?: return false

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        audioJob = scope.launch(Dispatchers.IO) {
            val buf = ShortArray(minBuf / 2)
            runCatching {
                recorder.startRecording()
                _snapshot.value = _snapshot.value.copy(hasRealAudio = true)
                while (isActive) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val s = buf[i].toDouble()
                            sumSq += s * s
                        }
                        val rms = sqrt(sumSq / read).coerceAtLeast(1.0)
                        val db = (20.0 * log10(rms)).toFloat().coerceIn(20f, 110f)
                        _snapshot.value = _snapshot.value.copy(audioDb = db)
                    }
                    delay(40)
                }
            }.onFailure {
                _snapshot.value = _snapshot.value.copy(hasRealAudio = false)
            }
            runCatching {
                recorder.stop()
                recorder.release()
            }
        }
        return true
    }

    fun stopAudioCapture() {
        audioJob?.cancel()
        audioJob = null
        _snapshot.value = _snapshot.value.copy(hasRealAudio = false)
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            _snapshot.value = _snapshot.value.copy(
                latitude = location.latitude,
                longitude = location.longitude,
                gpsSpeedMs = location.speed,
                hasRealGps = true
            )
        }
        @Deprecated("Deprecated in API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    }

    @SuppressLint("MissingPermission")
    fun startGps(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            _transportStatus.value = "GPS sans permission : trame NMEA simulée"
            return false
        }
        val lm = locationManager ?: return false
        if (gpsRegistered) return true
        return runCatching {
            val provider = if (fine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                LocationManager.GPS_PROVIDER
            } else {
                LocationManager.NETWORK_PROVIDER
            }
            lm.requestLocationUpdates(provider, 1000L, 0.5f, locationListener, context.mainLooper)
            gpsRegistered = true
            true
        }.getOrDefault(false)
    }

    fun stopGps() {
        if (gpsRegistered) {
            runCatching { locationManager?.removeUpdates(locationListener) }
            gpsRegistered = false
        }
    }

    // --- USB OTG Série (CDC-ACM / CH340 / CP210x / FTDI) ---
    fun scanUsbDevices(): List<HardwareDeviceEntry> {
        val list = usbManager.deviceList.values.map { dev ->
            val driverHint = when (dev.vendorId) {
                0x1A86 -> "CH340/CH341"
                0x10C4 -> "CP210x"
                0x0403 -> "FTDI"
                0x2341, 0x2E8A, 0x303A -> "CDC-ACM / MCU Natif"
                else -> "USB Série"
            }
            HardwareDeviceEntry(
                id = dev.deviceName,
                name = dev.productName ?: "Périphérique USB ${dev.vendorId}",
                detail = "$driverHint • VID:0x%04X PID:0x%04X".format(dev.vendorId, dev.productId),
                sourceType = AcquisitionSourceType.USB_OTG
            )
        }
        _discoveredDevices.value = list
        return list
    }

    fun connectUsbSerial(deviceId: String, baudRate: Int) {
        val device: UsbDevice? = usbManager.deviceList.values.firstOrNull { it.deviceName == deviceId }
        if (device == null) {
            _transportStatus.value = "USB OTG : Aucun module physique — flux simulé prêt"
            return
        }
        if (!usbManager.hasPermission(device)) {
            val pi = PendingIntent.getBroadcast(
                context,
                0,
                Intent("com.example.USB_PERMISSION"),
                PendingIntent.FLAG_IMMUTABLE
            )
            usbManager.requestPermission(device, pi)
            _transportStatus.value = "Permission USB demandée pour ${device.productName}"
            return
        }
        usbReadJob?.cancel()
        runCatching {
            val intf = device.getInterface(0)
            val conn = usbManager.openDevice(device) ?: error("Ouverture USB échouée")
            conn.claimInterface(intf, true)
            var epIn: UsbEndpoint? = null
            var epOut: UsbEndpoint? = null
            for (i in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(i)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN) epIn = ep else epOut = ep
                }
            }
            // Configuration line coding CDC-ACM standard (baudRate, 8N1)
            val lineCoding = byteArrayOf(
                (baudRate and 0xFF).toByte(),
                ((baudRate shr 8) and 0xFF).toByte(),
                ((baudRate shr 16) and 0xFF).toByte(),
                ((baudRate shr 24) and 0xFF).toByte(),
                0, 0, 8
            )
            conn.controlTransfer(0x21, 0x20, 0, 0, lineCoding, lineCoding.size, 500)
            conn.controlTransfer(0x21, 0x22, 0x03, 0, null, 0, 500)
            usbConnection = conn
            usbOutEndpoint = epOut
            _transportStatus.value = "USB connecté (${device.productName} @ $baudRate bps)"

            val readerEp = epIn ?: return
            usbReadJob = scope.launch(Dispatchers.IO) {
                val buf = ByteArray(256)
                val sb = StringBuilder()
                while (isActive) {
                    val len = conn.bulkTransfer(readerEp, buf, buf.size, 100)
                    if (len > 0) {
                        sb.append(String(buf, 0, len, Charsets.UTF_8))
                        var nl = sb.indexOf('\n')
                        while (nl >= 0) {
                            val line = sb.substring(0, nl).trim()
                            sb.delete(0, nl + 1)
                            if (line.isNotEmpty()) _incomingLines.tryEmit(line)
                            nl = sb.indexOf('\n')
                        }
                    }
                }
            }
        }.onFailure {
            _transportStatus.value = "Erreur USB : ${it.message}"
        }
    }

    // --- Bluetooth Classic (SPP) & BLE GATT ---
    private fun hasBtConnectPerm(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else true

    private fun hasBtScanPerm(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
    } else true

    @SuppressLint("MissingPermission")
    fun scanBluetoothDevices(bleOnly: Boolean) {
        val adapter: BluetoothAdapter? = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _transportStatus.value = "Bluetooth désactivé ou indisponible (émulateur)"
            _discoveredDevices.value = emptyList()
            return
        }
        if (!hasBtConnectPerm() || !hasBtScanPerm()) {
            _transportStatus.value = "Permissions Bluetooth requises (API 31+)"
            return
        }

        if (!bleOnly) {
            val paired = adapter.bondedDevices?.map { dev ->
                HardwareDeviceEntry(
                    id = dev.address,
                    name = dev.name ?: "SPP ${dev.address}",
                    detail = "Bluetooth Classic Appairé • ${dev.address}",
                    sourceType = AcquisitionSourceType.BLUETOOTH_SPP
                )
            } ?: emptyList()
            _discoveredDevices.value = paired
            _transportStatus.value = "${paired.size} module(s) SPP appairé(s) trouvé(s)"
        } else {
            val scanner = adapter.bluetoothLeScanner ?: return
            val found = mutableMapOf<String, HardwareDeviceEntry>()
            val cb = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val dev = result.device
                    val label = dev.name ?: "BLE Node"
                    found[dev.address] = HardwareDeviceEntry(
                        id = dev.address,
                        name = label,
                        detail = "BLE GATT • RSSI ${result.rssi} dBm • ${dev.address}",
                        sourceType = AcquisitionSourceType.BLE_GATT
                    )
                    _discoveredDevices.value = found.values.toList()
                }
            }
            bleScanning = true
            _transportStatus.value = "Scan BLE GATT en cours (5s)..."
            scanner.startScan(cb)
            scope.launch {
                delay(5000)
                if (bleScanning) {
                    runCatching { scanner.stopScan(cb) }
                    bleScanning = false
                    _transportStatus.value = "Scan BLE terminé (${found.size} périphérique(s))"
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectBluetooth(address: String, isBle: Boolean) {
        val adapter = btManager?.adapter ?: return
        if (!hasBtConnectPerm()) return
        val device: BluetoothDevice = runCatching { adapter.getRemoteDevice(address) }.getOrNull() ?: return
        if (!isBle) {
            btReadJob?.cancel()
            btReadJob = scope.launch(Dispatchers.IO) {
                runCatching {
                    val sppUuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
                    val sock = device.createRfcommSocketToServiceRecord(sppUuid)
                    sock.connect()
                    btSocket = sock
                    _transportStatus.value = "SPP connecté : ${device.name ?: address}"
                    val reader = sock.inputStream.bufferedReader()
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        if (line.isNotBlank()) _incomingLines.tryEmit(line)
                    }
                }.onFailure {
                    _transportStatus.value = "Échec SPP (${it.message})"
                }
            }
        } else {
            bleGatt?.close()
            bleGatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        _transportStatus.value = "BLE connecté : ${device.name ?: address}"
                        gatt.discoverServices()
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        _transportStatus.value = "BLE déconnecté"
                    }
                }
            })
        }
    }

    // --- Réseau (WebSocket, TCP, UDP, MQTT 3.1.1, rosbridge) ---
    fun connectNetwork(protocol: NetworkProtocol, hostOrUrl: String, port: Int, topic: String) {
        disconnectNetwork()
        activeNetProtocol = protocol
        val cleanHost = hostOrUrl.trim()
        when (protocol) {
            NetworkProtocol.WEBSOCKET, NetworkProtocol.ROSBRIDGE -> {
                val url = if (cleanHost.startsWith("ws://") || cleanHost.startsWith("wss://")) cleanHost
                else "ws://$cleanHost:$port"
                val req = Request.Builder().url(url).build()
                webSocket = httpClient.newWebSocket(req, object : WebSocketListener() {
                    override fun onOpen(ws: WebSocket, response: Response) {
                        _transportStatus.value = "${protocol.label} connecté ($url)"
                        if (protocol == NetworkProtocol.ROSBRIDGE) {
                            val sub = JSONObject().apply {
                                put("op", "subscribe")
                                put("topic", topic)
                            }.toString()
                            ws.send(sub)
                        }
                    }

                    override fun onMessage(ws: WebSocket, text: String) {
                        _incomingLines.tryEmit(text)
                    }

                    override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                        _transportStatus.value = "${protocol.label} hors-ligne (${t.message})"
                    }
                })
            }
            NetworkProtocol.TCP -> {
                netJob = scope.launch(Dispatchers.IO) {
                    runCatching {
                        val sock = Socket()
                        sock.connect(InetSocketAddress(cleanHost, port), 4000)
                        tcpSocket = sock
                        _transportStatus.value = "TCP connecté ($cleanHost:$port)"
                        val reader = sock.getInputStream().bufferedReader()
                        while (isActive) {
                            val line = reader.readLine() ?: break
                            _incomingLines.tryEmit(line)
                        }
                    }.onFailure {
                        _transportStatus.value = "TCP non joignable (${it.message})"
                    }
                }
            }
            NetworkProtocol.UDP -> {
                activeNetTarget = cleanHost to port
                netJob = scope.launch(Dispatchers.IO) {
                    runCatching {
                        val sock = DatagramSocket(port)
                        udpSocket = sock
                        _transportStatus.value = "UDP écoute port $port → $cleanHost"
                        val buf = ByteArray(1024)
                        val pkt = DatagramPacket(buf, buf.size)
                        while (isActive) {
                            sock.receive(pkt)
                            val msg = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                            _incomingLines.tryEmit(msg)
                        }
                    }.onFailure {
                        _transportStatus.value = "UDP arrêt (${it.message})"
                    }
                }
            }
            NetworkProtocol.MQTT -> {
                val host = cleanHost.removePrefix("mqtt://").removePrefix("mqtts://").substringBefore(":")
                netJob = scope.launch(Dispatchers.IO) {
                    runCatching {
                        val sock = Socket()
                        sock.connect(InetSocketAddress(host, port), 4000)
                        tcpSocket = sock
                        // Paquet MQTT 3.1.1 CONNECT minimal
                        sock.getOutputStream().write(buildMqttConnectPacket("SEIoT-Lab-ExBaud"))
                        sock.getOutputStream().flush()
                        _transportStatus.value = "MQTT 3.1.1 connecté ($host:$port • $topic)"
                    }.onFailure {
                        _transportStatus.value = "Broker MQTT hors-ligne (${it.message})"
                    }
                }
            }
        }
    }

    fun sendTelemetryCommand(payload: String, topic: String = "/seiot/cmd") {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val bytes = (payload + "\n").toByteArray(Charsets.UTF_8)
                usbConnection?.let { conn ->
                    usbOutEndpoint?.let { ep -> conn.bulkTransfer(ep, bytes, bytes.size, 250) }
                }
                btSocket?.outputStream?.write(bytes)
                webSocket?.let { ws ->
                    if (activeNetProtocol == NetworkProtocol.ROSBRIDGE) {
                        val pub = JSONObject().apply {
                            put("op", "publish")
                            put("topic", topic)
                            put("msg", JSONObject().put("data", payload))
                        }.toString()
                        ws.send(pub)
                    } else {
                        ws.send(payload)
                    }
                }
                tcpSocket?.let { sock ->
                    if (activeNetProtocol == NetworkProtocol.MQTT) {
                        sock.getOutputStream().write(buildMqttPublishPacket(topic, payload))
                    } else {
                        sock.getOutputStream().write(bytes)
                    }
                    sock.getOutputStream().flush()
                }
                val udpTarget = activeNetTarget
                if (activeNetProtocol == NetworkProtocol.UDP && udpTarget != null) {
                    val addr = InetAddress.getByName(udpTarget.first)
                    val pkt = DatagramPacket(bytes, bytes.size, addr, udpTarget.second)
                    udpSocket?.send(pkt)
                }
            }
        }
    }

    fun disconnectAllTransports() {
        usbReadJob?.cancel()
        runCatching { usbConnection?.close() }
        usbConnection = null
        btReadJob?.cancel()
        runCatching { btSocket?.close() }
        btSocket = null
        bleGatt?.close()
        bleGatt = null
        disconnectNetwork()
    }

    private fun disconnectNetwork() {
        netJob?.cancel()
        webSocket?.close(1000, "Disconnect")
        webSocket = null
        runCatching { tcpSocket?.close() }
        tcpSocket = null
        runCatching { udpSocket?.close() }
        udpSocket = null
    }

    private fun buildMqttConnectPacket(clientId: String): ByteArray {
        val out = ByteArrayOutputStream()
        val body = ByteArrayOutputStream()
        // Protocol Name "MQTT"
        body.write(0); body.write(4)
        body.write("MQTT".toByteArray())
        body.write(4) // Protocol level 3.1.1
        body.write(0x02) // Clean session
        body.write(0); body.write(60) // Keep alive 60s
        val cid = clientId.toByteArray()
        body.write((cid.size shr 8) and 0xFF); body.write(cid.size and 0xFF)
        body.write(cid)
        val payload = body.toByteArray()
        out.write(0x10)
        out.write(payload.size)
        out.write(payload)
        return out.toByteArray()
    }

    private fun buildMqttPublishPacket(topic: String, message: String): ByteArray {
        val tBytes = topic.toByteArray()
        val mBytes = message.toByteArray()
        val body = ByteArrayOutputStream()
        body.write((tBytes.size shr 8) and 0xFF); body.write(tBytes.size and 0xFF)
        body.write(tBytes)
        body.write(mBytes)
        val payload = body.toByteArray()
        val out = ByteArrayOutputStream()
        out.write(0x30)
        out.write(payload.size.coerceAtMost(127))
        out.write(payload)
        return out.toByteArray()
    }

    /**
     * Audit matériel complet du smartphone utilisé comme banc de test robotique.
     */
    fun auditSmartphoneHardware(): PhoneHardwareAudit {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 85
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 3920) ?: 3920
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 285) ?: 285
        val tech = batteryIntent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Li-ion"
        val statusCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val statusLabel = when (statusCode) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "En charge"
            BatteryManager.BATTERY_STATUS_FULL -> "Chargée"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Sur batterie"
            else -> "Nominal"
        }

        val checks = listOf(
            "Accéléromètre" to Sensor.TYPE_ACCELEROMETER,
            "Gyroscope" to Sensor.TYPE_GYROSCOPE,
            "Magnétomètre" to Sensor.TYPE_MAGNETIC_FIELD,
            "Vecteur Rotation (AHRS)" to Sensor.TYPE_ROTATION_VECTOR,
            "Baromètre / Pression" to Sensor.TYPE_PRESSURE,
            "Luminosité" to Sensor.TYPE_LIGHT,
            "Proximité" to Sensor.TYPE_PROXIMITY
        )
        val sensorItems = checks.map { (name, type) ->
            val s = sensorManager.getDefaultSensor(type)
            if (s != null) {
                val maxHz = if (s.minDelay > 0) "${(1_000_000 / s.minDelay)} Hz" else "Sur événement"
                SensorAuditItem(name, true, s.vendor, maxHz)
            } else {
                SensorAuditItem(name, false, "Absent (Simulateur actif)", "—")
            }
        }

        val usbHost = context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        val ble = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val btEnabled = runCatching { btManager?.adapter?.isEnabled == true }.getOrDefault(false)

        // Vérification indicative lecture seule (non intrusive)
        val suPaths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su")
        val hasSu = suPaths.any { File(it).exists() }
        val testKeys = Build.TAGS?.contains("test-keys") == true
        val rootInfo = when {
            hasSu -> "Binaire su détecté (accès root / ROM custom probable)"
            testKeys -> "Build test-keys détecté (ROM custom / environnement dev)"
            else -> "Stock / Non rooté (release-keys)"
        }

        var score = 35
        score += sensorItems.count { it.present } * 6
        if (usbHost) score += 12
        if (ble) score += 8
        if (pct >= 30) score += 3
        score = score.coerceIn(0, 100)

        val reco = when {
            score >= 85 -> "Excellent banc embarqué : IMU 9-axes + USB OTG + BLE prêts pour robotique mobile."
            score >= 65 -> "Bon banc de laboratoire : capteurs principaux présents, USB/BLE exploitable."
            else -> "Capteurs limités (ou émulateur) : idéal avec le simulateur SEIoT-Lab intégré."
        }

        return PhoneHardwareAudit(
            modelName = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            batteryVoltageMv = voltageMv,
            batteryTempC = tempTenths / 10f,
            batteryLevelPct = pct,
            batteryTech = tech,
            batteryStatus = statusLabel,
            usbOtgSupported = usbHost,
            bleSupported = ble,
            bluetoothEnabled = btEnabled,
            rootOrUnlockIndicators = rootInfo,
            sensors = sensorItems,
            roboticsScore = score,
            recommendation = reco
        )
    }

    /**
     * Déclenche la passerelle No-Code Automate (Broadcast Intent Android) + Webhook HTTP local optionnel.
     */
    fun triggerAutomateRule(rule: AutomateRule, measuredValue: Float) {
        val intent = Intent("com.llamalab.automate.intent.action.SEIOT_ALERT").apply {
            putExtra("seiot_rule_name", rule.name)
            putExtra("seiot_channel", rule.channelName)
            putExtra("seiot_value", measuredValue)
            putExtra("seiot_threshold", rule.threshold)
            putExtra("seiot_condition", rule.condition)
            putExtra("seiot_author", "{ Ex Baud }")
        }
        runCatching { context.sendBroadcast(intent) }

        if (rule.actionType.contains("Webhook", ignoreCase = true) &&
            (rule.targetEndpoint.startsWith("http://") || rule.targetEndpoint.startsWith("https://"))
        ) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val bodyJson = JSONObject().apply {
                        put("source", "SEIoT-Lab")
                        put("author", "{ Ex Baud }")
                        put("rule", rule.name)
                        put("channel", rule.channelName)
                        put("value", measuredValue.toDouble())
                        put("threshold", rule.threshold.toDouble())
                    }.toString()
                    val req = Request.Builder()
                        .url(rule.targetEndpoint)
                        .post(bodyJson.toRequestBody("application/json".toMediaType()))
                        .build()
                    httpClient.newCall(req).execute().close()
                }
            }
        }
    }
}
