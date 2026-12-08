package com.example.deliverybox

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelUuid
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.all { it }) {
            startBackgroundBleScan()
        } else {
            statusText.text = "Bluetooth権限が許可されていません"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        statusText = TextView(this).apply {
            textSize = 18f
            setPadding(40, 60, 40, 40)
        }

        val startButton = Button(this).apply {
            text = "▶ バックグラウンド自動解錠を有効化"
            setOnClickListener { checkPermissionsAndStart() }
        }

        val stopButton = Button(this).apply {
            text = "■ バックグラウンド自動解錠を停止"
            setOnClickListener { stopBackgroundBleScan() }
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(30, 30, 30, 30)
            addView(statusText)
            addView(startButton)
            addView(stopButton)
        }
        setContentView(layout)

        // アプリ起動時に現在の保存状態を表示
        updateStatusDisplay()
    }

    private fun updateStatusDisplay() {
        val isEnabled = BleScanReceiver.isScanEnabled(this)
        if (isEnabled) {
            statusText.text = "✅ バックグラウンド監視中！\nアプリを閉じてM5Stampのボタンを押してください。"
        } else {
            statusText.text = "⏸ 現在停止中（自動解錠されません）\nボタンを押して監視を開始してください。"
        }
    }

    private fun checkPermissionsAndStart() {
        val requiredPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        val missing = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isEmpty()) {
            startBackgroundBleScan()
        } else {
            requestPermissionsLauncher.launch(missing.toTypedArray())
        }
    }

    private fun getScanPendingIntent(): PendingIntent {
        val intent = Intent(this, BleScanReceiver::class.java)
        return PendingIntent.getBroadcast(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    @SuppressLint("MissingPermission")
    private fun startBackgroundBleScan() {
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val scanner = bluetoothManager.adapter?.bluetoothLeScanner

        if (scanner == null) {
            statusText.text = "⚠️ Bluetoothをオンにしてください"
            return
        }

        // 1. アプリ内部の状態を「有効」に保存
        BleScanReceiver.setScanEnabled(this, true)

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid.fromString(BleScanReceiver.SERVICE_UUID_STR))
            .build()

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
            .build()

        // 2. OSにスキャン予約を登録
        scanner.startScan(listOf(filter), settings, getScanPendingIntent())
        updateStatusDisplay()
    }

    @SuppressLint("MissingPermission")
    private fun stopBackgroundBleScan() {
        // 1. 何よりも先にアプリ内部の状態を「停止」に保存（即時ブロック用）
        BleScanReceiver.setScanEnabled(this, false)

        // 2. OSに預けていたスキャン予約とPendingIntentを完全に破棄
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val scanner = bluetoothManager.adapter?.bluetoothLeScanner
        val pendingIntent = getScanPendingIntent()

        try {
            scanner?.stopScan(pendingIntent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        pendingIntent.cancel()

        updateStatusDisplay()
    }
}