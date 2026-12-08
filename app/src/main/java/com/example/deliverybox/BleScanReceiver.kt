package com.example.deliverybox

import android.annotation.SuppressLint
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class BleScanReceiver : BroadcastReceiver() {

    companion object {
        const val SERVICE_UUID_STR = "4fafc201-1fb5-459e-8fcc-c5c9c331914b"
        val SERVICE_UUID: UUID = UUID.fromString(SERVICE_UUID_STR)
        val CHALLENGE_CHAR_UUID: UUID = UUID.fromString("beb5483e-36e1-4688-b7f5-ea07361b26a8")
        val RESPONSE_CHAR_UUID: UUID = UUID.fromString("1c95d5e3-d8f7-413a-bf3d-7a2e5d7be87e")
        const val SECRET_KEY = "ここを自分だけの秘密の合言葉に変更する"

        private const val PREFS_NAME = "delivery_box_prefs"
        private const val KEY_SCAN_ENABLED = "scan_enabled"

        private var lastConnectTime = 0L

        fun setScanEnabled(context: Context, enabled: Boolean) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SCAN_ENABLED, enabled)
                .apply()
        }

        fun isScanEnabled(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_SCAN_ENABLED, false)
        }
    }

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        if (!isScanEnabled(context)) return

        val results: List<ScanResult>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT, ScanResult::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT)
        }

        val result = results?.firstOrNull() ?: return

        // 距離判定（RSSIが-65dBm以上なら接続）
        if (result.rssi < -65) return

        // 10秒以内の連続接続を防止
        val now = System.currentTimeMillis()
        if (now - lastConnectTime < 10000) return
        lastConnectTime = now

        val pendingResult = goAsync()
        connectAndAuth(context.applicationContext, result.device, pendingResult)
    }

    @SuppressLint("MissingPermission")
    private fun connectAndAuth(context: Context, device: BluetoothDevice, pendingResult: PendingResult) {
        var responseChar: BluetoothGattCharacteristic? = null

        device.connectGatt(context, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    gatt.close()
                    pendingResult.finish()
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val service = gatt.getService(SERVICE_UUID)
                if (service == null) {
                    gatt.disconnect()
                    return
                }
                val challengeChar = service.getCharacteristic(CHALLENGE_CHAR_UUID)
                responseChar = service.getCharacteristic(RESPONSE_CHAR_UUID)

                if (challengeChar != null) {
                    gatt.readCharacteristic(challengeChar)
                } else {
                    gatt.disconnect()
                }
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == CHALLENGE_CHAR_UUID) {
                    writeSignature(gatt, responseChar, value)
                } else {
                    gatt.disconnect()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == CHALLENGE_CHAR_UUID) {
                    writeSignature(gatt, responseChar, characteristic.value)
                } else {
                    gatt.disconnect()
                }
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                Log.d("DeliveryBox", "認証データ送信完了！解錠成功")
                gatt.disconnect()
            }
        }, BluetoothDevice.TRANSPORT_LE)
    }

    @SuppressLint("MissingPermission")
    private fun writeSignature(
        gatt: BluetoothGatt,
        respChar: BluetoothGattCharacteristic?,
        challengeBytes: ByteArray
    ) {
        if (respChar == null) {
            gatt.disconnect()
            return
        }

        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(SECRET_KEY.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val signature = mac.doFinal(challengeBytes)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(respChar, signature, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
        } else {
            @Suppress("DEPRECATION")
            respChar.value = signature
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(respChar)
        }
    }
}


