package com.example.gnssstarter

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var spinner: Spinner
    private lateinit var btnConnect: Button
    private lateinit var txtStatus: TextView
    private lateinit var txtFix: TextView
    private lateinit var edName: EditText
    private lateinit var edPole: EditText
    private lateinit var chkFixed: CheckBox
    private lateinit var txtSaved: TextView

    private var devices: List<BluetoothDevice> = emptyList()
    private val link = BtGnss()
    private val fix = Fix()          // touched only by the reader thread
    private var latest: Fix? = null  // touched only by the UI thread

    private val csvHeader =
        "name,lat,lon,height_msl,geoid_sep,height_ellipsoid,pole_height,ground_msl," +
        "fix,sats,hdop,lat_std,lon_std,alt_std,utc"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        spinner = findViewById(R.id.spinnerDevices)
        btnConnect = findViewById(R.id.btnConnect)
        txtStatus = findViewById(R.id.txtStatus)
        txtFix = findViewById(R.id.txtFix)
        edName = findViewById(R.id.edName)
        edPole = findViewById(R.id.edPole)
        chkFixed = findViewById(R.id.chkFixed)
        txtSaved = findViewById(R.id.txtSaved)

        btnConnect.setOnClickListener { onConnectClicked() }
        findViewById<Button>(R.id.btnSave).setOnClickListener { savePoint() }
        findViewById<Button>(R.id.btnExport).setOnClickListener { exportCsv() }

        updateSavedCount()

        if (hasBtPermission()) {
            loadDevices()
        } else {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        if (devices.isEmpty() && hasBtPermission() && !link.isConnected) loadDevices()
    }

    override fun onDestroy() {
        link.close()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (hasBtPermission()) loadDevices() else txtStatus.text = "Bluetooth permission denied"
    }

    private fun hasBtPermission(): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun loadDevices() {
        val adapter = (getSystemService(BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (adapter == null || !adapter.isEnabled) {
            txtStatus.text = "Turn Bluetooth on, then reopen the app"
            return
        }
        devices = adapter.bondedDevices.toList()
        spinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            devices.map { "${it.name} (${it.address})" }
        )
        if (devices.isEmpty()) txtStatus.text = "No paired devices. Pair the receiver in Android Bluetooth settings first."
    }

    private fun onConnectClicked() {
        if (link.isConnected) {
            link.close()
            return
        }
        val i = spinner.selectedItemPosition
        if (i < 0 || i >= devices.size) {
            txtStatus.text = "Pair the receiver in Android Bluetooth settings first"
            return
        }
        txtStatus.text = "Connecting..."
        btnConnect.text = "Cancel"
        link.connect(
            devices[i],
            onLine = { handleLine(it) },
            onState = { msg, connected ->
                runOnUiThread {
                    txtStatus.text = msg
                    btnConnect.text = if (connected) "Disconnect" else "Connect"
                }
            }
        )
    }

    private fun handleLine(line: String) {
        if (Nmea.parse(line, fix)) {
            val snap = fix.copy()
            runOnUiThread {
                latest = snap
                showFix(snap)
            }
        }
    }

    private fun fmt(v: Double, digits: Int): String =
        if (v.isNaN()) "-" else String.format(Locale.US, "%.${digits}f", v)

    private fun showFix(f: Fix) {
        val ellip = if (f.altMsl.isNaN()) Double.NaN else f.altMsl + f.geoidSep
        txtFix.text = buildString {
            appendLine("Fix:        ${Nmea.qualityText(f.quality)}")
            appendLine("Lat:        ${fmt(f.lat, 9)}")
            appendLine("Lon:        ${fmt(f.lon, 9)}")
            appendLine("Height MSL: ${fmt(f.altMsl, 3)} m")
            appendLine("Ellipsoid:  ${fmt(ellip, 3)} m")
            appendLine("Satellites: ${f.sats}   HDOP: ${fmt(f.hdop, 1)}")
            appendLine("Corr. age:  ${fmt(f.diffAge, 1)} s")
            appendLine("Std lat/lon/alt: ${fmt(f.latStd, 3)} / ${fmt(f.lonStd, 3)} / ${fmt(f.altStd, 3)} m")
            append("UTC: ${f.utc}")
        }
    }

    private fun pointsFile() = File(filesDir, "points.csv")

    private fun savePoint() {
        val f = latest
        if (f == null || f.quality == 0 || f.lat.isNaN() || f.lon.isNaN()) {
            toast("No position yet")
            return
        }
        if (chkFixed.isChecked && f.quality != 4) {
            toast("Not RTK Fixed (${Nmea.qualityText(f.quality)}). Point not saved.")
            return
        }
        val pole = edPole.text.toString().toDoubleOrNull() ?: 0.0
        val name = edName.text.toString().trim().ifEmpty { "P1" }.replace(',', ' ')
        val ellip = f.altMsl + f.geoidSep
        val ground = f.altMsl - pole

        val file = pointsFile()
        if (!file.exists()) file.writeText(csvHeader + "\n")
        val row = listOf(
            name,
            fmt(f.lat, 9), fmt(f.lon, 9),
            fmt(f.altMsl, 3), fmt(f.geoidSep, 3), fmt(ellip, 3),
            fmt(pole, 3), fmt(ground, 3),
            Nmea.qualityText(f.quality), f.sats.toString(), fmt(f.hdop, 1),
            fmt(f.latStd, 3), fmt(f.lonStd, 3), fmt(f.altStd, 3),
            f.utc
        ).joinToString(",")
        file.appendText(row + "\n")

        toast("Saved $name")
        edName.setText(nextName(name))
        updateSavedCount()
    }

    private fun nextName(name: String): String {
        val m = Regex("^(.*?)(\\d+)$").find(name) ?: return name + "1"
        val digits = m.groupValues[2]
        val next = (digits.toLong() + 1).toString().padStart(digits.length, '0')
        return m.groupValues[1] + next
    }

    private fun updateSavedCount() {
        val file = pointsFile()
        val n = if (file.exists()) maxOf(0, file.readLines().size - 1) else 0
        txtSaved.text = "Saved: $n points"
    }

    private fun exportCsv() {
        val file = pointsFile()
        if (!file.exists()) {
            toast("No points saved yet")
            return
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "Export points"))
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
