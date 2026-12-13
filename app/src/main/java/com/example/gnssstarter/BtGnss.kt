package com.example.gnssstarter

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID

/** Reads NMEA lines from a classic Bluetooth (SPP) GNSS receiver on a background thread. */
class BtGnss {

    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var running = false

    val isConnected: Boolean get() = running

    /** onLine and onState are called from the background thread. */
    @SuppressLint("MissingPermission")
    fun connect(
        device: BluetoothDevice,
        onLine: (String) -> Unit,
        onState: (message: String, connected: Boolean) -> Unit
    ) {
        if (running) return
        running = true
        Thread {
            var s: BluetoothSocket? = null
            var msg = "Disconnected"
            try {
                s = device.createRfcommSocketToServiceRecord(sppUuid)
                socket = s
                s.connect()
                onState("Connected to ${device.name}", true)
                val reader = BufferedReader(InputStreamReader(s.inputStream, Charsets.ISO_8859_1))
                while (running) {
                    val line = reader.readLine() ?: break
                    onLine(line)
                }
            } catch (e: Exception) {
                if (running) msg = "Connection lost: ${e.message}"
            } finally {
                try { s?.close() } catch (_: Exception) {}
                if (socket === s) {
                    socket = null
                    running = false
                }
                onState(msg, false)
            }
        }.start()
    }

    fun close() {
        running = false
        try { socket?.close() } catch (_: Exception) {}
    }
}
