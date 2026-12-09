package com.veiren.elderease.health

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

sealed class BleConnectionState {
    data object Idle : BleConnectionState()
    data object Scanning : BleConnectionState()
    data class Connecting(val deviceName: String) : BleConnectionState()
    data class Connected(val deviceName: String) : BleConnectionState()
    data class Error(val message: String) : BleConnectionState()
}

data class BleVitalDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val deviceTypeLabel: String
)

class BleVitalsManager(private val context: Context) {

    companion object {
        private const val TAG = "BleVitalsManager"
        private const val SCAN_TIMEOUT_MS = 12_000L

        val UUID_BP_SERVICE: UUID = UUID.fromString("00001810-0000-1000-8000-00805f9b34fb")
        val UUID_HR_SERVICE: UUID = UUID.fromString("0000180D-0000-1000-8000-00805f9b34fb")
        val UUID_PLX_SERVICE: UUID = UUID.fromString("00001822-0000-1000-8000-00805f9b34fb")

        val UUID_BP_MEASUREMENT: UUID = UUID.fromString("00002A35-0000-1000-8000-00805f9b34fb")
        val UUID_HR_MEASUREMENT: UUID = UUID.fromString("00002A37-0000-1000-8000-00805f9b34fb")
        val UUID_PLX_SPOT_CHECK: UUID = UUID.fromString("00002A5E-0000-1000-8000-00805f9b34fb")
        val UUID_PLX_CONTINUOUS: UUID = UUID.fromString("00002A5F-0000-1000-8000-00805f9b34fb")

        val UUID_CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private val _connectionState = MutableStateFlow<BleConnectionState>(BleConnectionState.Idle)
    val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<BleVitalDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<BleVitalDevice>> = _discoveredDevices.asStateFlow()

    private val _incomingReadings = MutableSharedFlow<ParsedVital>(extraBufferCapacity = 16)
    val incomingReadings: SharedFlow<ParsedVital> = _incomingReadings.asSharedFlow()

    private val bluetoothManager: BluetoothManager?
        get() = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeScanner: BluetoothLeScanner? = null
    private var activeGatt: BluetoothGatt? = null
    private val discoveredBluetoothDevices = LinkedHashMap<String, BluetoothDevice>()
    private val descriptorWriteQueue = ArrayDeque<Pair<BluetoothGattCharacteristic, ByteArray>>()
    private var isWritingDescriptor = false

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _connectionState.value = BleConnectionState.Error("Please turn on Bluetooth first.")
            return
        }
        if (!hasBlePermissions()) {
            _connectionState.value = BleConnectionState.Error("Bluetooth permission is required to scan.")
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _connectionState.value = BleConnectionState.Error("BLE scanner is unavailable on this device.")
            return
        }

        stopScanInternal()
        discoveredBluetoothDevices.clear()
        _discoveredDevices.value = emptyList()
        _connectionState.value = BleConnectionState.Scanning

        val filters = listOf(
            ScanFilter.Builder().setServiceUuid(ParcelUuid(UUID_BP_SERVICE)).build(),
            ScanFilter.Builder().setServiceUuid(ParcelUuid(UUID_HR_SERVICE)).build(),
            ScanFilter.Builder().setServiceUuid(ParcelUuid(UUID_PLX_SERVICE)).build()
        )
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        activeScanner = scanner
        try {
            scanner.startScan(filters, settings, scanCallback)
            mainHandler.postDelayed({ stopScan() }, SCAN_TIMEOUT_MS)
        } catch (e: Exception) {
            Log.e(TAG, "BLE scan failed", e)
            _connectionState.value = BleConnectionState.Error("Scan failed: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        stopScanInternal()
        if (_connectionState.value is BleConnectionState.Scanning) {
            _connectionState.value = BleConnectionState.Idle
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScanInternal() {
        mainHandler.removeCallbacksAndMessages(null)
        try {
            if (hasBlePermissions()) {
                activeScanner?.stopScan(scanCallback)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping scan", e)
        } finally {
            activeScanner = null
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val name = device.name?.takeIf { it.isNotBlank() } ?: "BLE Health Sensor"
            val uuids = result.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty()
            val label = when {
                UUID_BP_SERVICE in uuids -> "BP Cuff"
                UUID_PLX_SERVICE in uuids -> "Pulse Oximeter"
                UUID_HR_SERVICE in uuids -> "Heart Rate Sensor"
                else -> "Health Sensor"
            }

            discoveredBluetoothDevices[address] = device
            val entry = BleVitalDevice(name = name, address = address, rssi = result.rssi, deviceTypeLabel = label)
            val current = _discoveredDevices.value.toMutableList()
            val existingIdx = current.indexOfFirst { it.address == address }
            if (existingIdx >= 0) current[existingIdx] = entry else current.add(entry)
            _discoveredDevices.value = current
        }

        override fun onScanFailed(errorCode: Int) {
            _connectionState.value = BleConnectionState.Error("BLE scan failed (code $errorCode)")
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToDevice(address: String) {
        if (!hasBlePermissions()) {
            _connectionState.value = BleConnectionState.Error("Bluetooth Connect permission is required.")
            return
        }
        val device = discoveredBluetoothDevices[address]
        if (device == null) {
            _connectionState.value = BleConnectionState.Error("Device not found. Scan again.")
            return
        }
        stopScanInternal()
        disconnect()

        val name = device.name?.takeIf { it.isNotBlank() } ?: address
        _connectionState.value = BleConnectionState.Connecting(name)
        activeGatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        descriptorWriteQueue.clear()
        isWritingDescriptor = false
        try {
            if (hasBlePermissions()) {
                activeGatt?.disconnect()
                activeGatt?.close()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error disconnecting GATT", e)
        } finally {
            activeGatt = null
            if (_connectionState.value !is BleConnectionState.Error) {
                _connectionState.value = BleConnectionState.Idle
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val deviceName = gatt.device?.name?.takeIf { it.isNotBlank() } ?: gatt.device?.address ?: "Sensor"
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                _connectionState.value = BleConnectionState.Connected(deviceName)
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (_connectionState.value !is BleConnectionState.Error) {
                    _connectionState.value = BleConnectionState.Idle
                }
                gatt.close()
                if (activeGatt == gatt) activeGatt = null
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            descriptorWriteQueue.clear()

            gatt.getService(UUID_BP_SERVICE)?.getCharacteristic(UUID_BP_MEASUREMENT)?.let {
                descriptorWriteQueue.addLast(it to BluetoothGattDescriptor.ENABLE_INDICATION_VALUE)
            }
            gatt.getService(UUID_HR_SERVICE)?.getCharacteristic(UUID_HR_MEASUREMENT)?.let {
                descriptorWriteQueue.addLast(it to BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            }
            gatt.getService(UUID_PLX_SERVICE)?.getCharacteristic(UUID_PLX_SPOT_CHECK)?.let {
                descriptorWriteQueue.addLast(it to BluetoothGattDescriptor.ENABLE_INDICATION_VALUE)
            }
            gatt.getService(UUID_PLX_SERVICE)?.getCharacteristic(UUID_PLX_CONTINUOUS)?.let {
                descriptorWriteQueue.addLast(it to BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            }

            writeNextDescriptor(gatt)
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            isWritingDescriptor = false
            writeNextDescriptor(gatt)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleCharacteristicBytes(characteristic.uuid, value)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            handleCharacteristicBytes(characteristic.uuid, bytes)
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeNextDescriptor(gatt: BluetoothGatt) {
        if (isWritingDescriptor || descriptorWriteQueue.isEmpty()) return
        val (characteristic, enableBytes) = descriptorWriteQueue.removeFirst()
        gatt.setCharacteristicNotification(characteristic, true)
        val cccd = characteristic.getDescriptor(UUID_CCCD)
        if (cccd == null) {
            writeNextDescriptor(gatt)
            return
        }
        isWritingDescriptor = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(cccd, enableBytes)
        } else {
            @Suppress("DEPRECATION")
            cccd.value = enableBytes
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(cccd)
        }
    }

    private fun handleCharacteristicBytes(uuid: UUID, bytes: ByteArray) {
        when (uuid) {
            UUID_BP_MEASUREMENT -> {
                BleGattParsers.parseBloodPressureMeasurement(bytes)?.let { bp ->
                    _incomingReadings.tryEmit(ParsedVital.BloodPressure(bp.systolicMmHg, bp.diastolicMmHg))
                    bp.pulseBpm?.let { _incomingReadings.tryEmit(ParsedVital.HeartRate(it)) }
                }
            }
            UUID_HR_MEASUREMENT -> {
                BleGattParsers.parseHeartRateMeasurement(bytes)?.let { bpm ->
                    _incomingReadings.tryEmit(ParsedVital.HeartRate(bpm))
                }
            }
            UUID_PLX_SPOT_CHECK, UUID_PLX_CONTINUOUS -> {
                BleGattParsers.parsePulseOximeterMeasurement(bytes)?.let { spo2 ->
                    _incomingReadings.tryEmit(ParsedVital.Spo2(spo2.spo2Percent))
                    spo2.pulseBpm?.let { _incomingReadings.tryEmit(ParsedVital.HeartRate(it)) }
                }
            }
        }
    }
}
