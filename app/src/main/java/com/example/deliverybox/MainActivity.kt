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
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.ParcelUuid
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var badgeText: TextView
    private lateinit var stateTitleText: TextView
    private lateinit var stateDetailText: TextView
    private lateinit var btStatusText: TextView
    private lateinit var lastUpdatedText: TextView
    private lateinit var statusCard: LinearLayout
    private lateinit var startButton: Button
    private lateinit var stopButton: Button

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.all { it }) {
            startBackgroundBleScan()
        } else {
            showMessage("Bluetooth権限が許可されていません", isError = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F3F4F6"))
        }

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 48, 40, 48)
        }

        val headerTitle = TextView(this).apply {
            text = "置き配ボックス 自動解錠"
            textSize = 22f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#111827"))
        }

        val headerSub = TextView(this).apply {
            text = "M5Stamp Pico Mate / BLE バックグラウンド監視"
            textSize = 13f
            setTextColor(Color.parseColor("#6B7280"))
            setPadding(0, 6, 0, 28)
        }

        // ステータスカード
        badgeText = TextView(this).apply {
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(20, 8, 20, 8)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        stateTitleText = TextView(this).apply {
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 16, 0, 8)
        }

        stateDetailText = TextView(this).apply {
            textSize = 14f
            setLineSpacing(6f, 1.15f)
            setPadding(0, 0, 0, 16)
        }

        val divider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                2
            ).apply {
                topMargin = 4
                bottomMargin = 14
            }
            setBackgroundColor(Color.parseColor("#E5E7EB"))
        }

        btStatusText = TextView(this).apply {
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, 6)
        }

        lastUpdatedText = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#6B7280"))
        }

        statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
            background = createCardDrawable(
                bgColor = Color.WHITE,
                strokeColor = Color.parseColor("#D1D5DB"),
                radiusPx = 28f
            )
            addView(badgeText)
            addView(stateTitleText)
            addView(stateDetailText)
            addView(divider)
            addView(btStatusText)
            addView(lastUpdatedText)
        }

        val cardParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 28
        }
        rootLayout.addView(headerTitle)
        rootLayout.addView(headerSub)
        rootLayout.addView(statusCard, cardParams)

        // 操作ボタン群
        startButton = Button(this).apply {
            text = "▶  監視を有効化（自動解錠 ON）"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(24, 32, 24, 32)
            background = createButtonDrawable(Color.parseColor("#16A34A"), 20f)
            setOnClickListener { checkPermissionsAndStart() }
        }

        stopButton = Button(this).apply {
            text = "■  監視を停止（自動解錠 OFF）"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(24, 32, 24, 32)
            background = createButtonDrawable(Color.parseColor("#DC2626"), 20f)
            setOnClickListener { stopBackgroundBleScan() }
        }

        val startBtnParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 16
        }

        rootLayout.addView(startButton, startBtnParams)
        rootLayout.addView(stopButton)

        scrollView.addView(rootLayout)
        setContentView(scrollView)

        updateStatusDisplay()
    }

    override fun onResume() {
        super.onResume()
        // 画面に戻ったときにも Bluetooth 状態や停止状態を最新化
        updateStatusDisplay()
    }

    private fun isBluetoothEnabled(): Boolean {
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return bluetoothManager?.adapter?.isEnabled == true
    }

    private fun updateStatusDisplay(customNotice: String? = null, isError: Boolean = false) {
        val isScanEnabled = BleScanReceiver.isScanEnabled(this)
        val isBtOn = isBluetoothEnabled()

        // Bluetooth 状態表示
        if (isBtOn) {
            btStatusText.text = "Bluetooth: ON（利用可能）"
            btStatusText.setTextColor(Color.parseColor("#15803D"))
        } else {
            btStatusText.text = "Bluetooth: OFF（端末のBluetoothを有効にしてください）"
            btStatusText.setTextColor(Color.parseColor("#B91C1C"))
        }

        // メイン状態カード（稼働中 / 停止中）
        if (isScanEnabled) {
            badgeText.text = "RUNNING / 稼働中"
            badgeText.setTextColor(Color.parseColor("#166534"))
            badgeText.background = createBadgeDrawable(Color.parseColor("#DCFCE7"))

            stateTitleText.text = "バックグラウンド監視中"
            stateTitleText.setTextColor(Color.parseColor("#14532D"))

            val baseDetail = if (isBtOn) {
                "アプリを閉じてもM5Stampの信号を待ち受けます。\n解錠を止めたい場合は「監視を停止」を押してください。"
            } else {
                "監視設定はONですが、BluetoothがOFFのためスキャンできません。\nBluetoothをONにしてください。"
            }
            stateDetailText.text = if (customNotice != null) "$customNotice\n$baseDetail" else baseDetail
            stateDetailText.setTextColor(Color.parseColor("#1F2937"))

            statusCard.background = createCardDrawable(
                bgColor = Color.parseColor("#F0FDF4"),
                strokeColor = if (isBtOn) Color.parseColor("#22C55E") else Color.parseColor("#F59E0B"),
                radiusPx = 28f
            )

            setButtonEnabledVisual(startButton, enabled = false, activeColor = Color.parseColor("#16A34A"))
            setButtonEnabledVisual(stopButton, enabled = true, activeColor = Color.parseColor("#DC2626"))
        } else {
            badgeText.text = "STOPPED / 停止中"
            badgeText.setTextColor(Color.parseColor("#374151"))
            badgeText.background = createBadgeDrawable(Color.parseColor("#E5E7EB"))

            stateTitleText.text = "バックグラウンド停止中"
            stateTitleText.setTextColor(Color.parseColor("#111827"))

            val baseDetail = "BLEスキャンと自動解錠は完全にブロックされています。\n利用するときは「監視を有効化」を押してください。"
            stateDetailText.text = if (customNotice != null) "$customNotice\n$baseDetail" else baseDetail
            stateDetailText.setTextColor(
                if (isError) Color.parseColor("#B91C1C") else Color.parseColor("#374151")
            )

            statusCard.background = createCardDrawable(
                bgColor = if (isError) Color.parseColor("#FEF2F2") else Color.WHITE,
                strokeColor = if (isError) Color.parseColor("#EF4444") else Color.parseColor("#9CA3AF"),
                radiusPx = 28f
            )

            setButtonEnabledVisual(startButton, enabled = true, activeColor = Color.parseColor("#16A34A"))
            setButtonEnabledVisual(stopButton, enabled = false, activeColor = Color.parseColor("#DC2626"))
        }

        val nowStr = timeFormat.format(Date())
        lastUpdatedText.text = "最終表示更新: $nowStr"
    }

    private fun showMessage(message: String, isError: Boolean = false) {
        updateStatusDisplay(customNotice = "※ $message", isError = isError)
    }

    private fun setButtonEnabledVisual(button: Button, enabled: Boolean, activeColor: Int) {
        button.isEnabled = enabled
        button.alpha = if (enabled) 1.0f else 0.42f
        button.background = createButtonDrawable(
            color = if (enabled) activeColor else Color.parseColor("#9CA3AF"),
            radiusPx = 20f
        )
    }

    private fun createCardDrawable(bgColor: Int, strokeColor: Int, radiusPx: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(bgColor)
            setStroke(4, strokeColor)
        }
    }

    private fun createBadgeDrawable(bgColor: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f
            setColor(bgColor)
        }
    }

    private fun createButtonDrawable(color: Int, radiusPx: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(color)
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

        if (scanner == null || bluetoothManager.adapter?.isEnabled != true) {
            BleScanReceiver.setScanEnabled(this, false)
            showMessage("BluetoothがOFFのため監視を開始できません", isError = true)
            return
        }

        BleScanReceiver.setScanEnabled(this, true)

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid.fromString(BleScanReceiver.SERVICE_UUID_STR))
            .build()

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
            .build()

        scanner.startScan(listOf(filter), settings, getScanPendingIntent())
        updateStatusDisplay()
    }

    @SuppressLint("MissingPermission")
    private fun stopBackgroundBleScan() {
        BleScanReceiver.setScanEnabled(this, false)

        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter = bluetoothManager.adapter
        val scanner = if (adapter?.isEnabled == true) adapter.bluetoothLeScanner else null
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
