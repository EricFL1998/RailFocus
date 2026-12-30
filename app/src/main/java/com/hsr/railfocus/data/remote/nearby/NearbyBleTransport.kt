package com.hsr.railfocus.data.remote.nearby

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout

/** Foreground-only transport. Scope cancellation disconnects and stops every Android BLE resource. */
@SuppressLint("MissingPermission")
class NearbyBleTransport(context: Context) {
    private val app = context.applicationContext
    private val lock = Mutex()
    private val manager get() = app.getSystemService(BluetoothManager::class.java)

    fun requiredPermissions(role: NearbyRole): Array<String> = when (role) {
        NearbyRole.HOST -> arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        NearbyRole.GUEST -> arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
    }

    fun hasRequiredPermissions(role: NearbyRole): Boolean = requiredPermissions(role).all {
        app.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    fun isAvailable(role: NearbyRole): Boolean = try {
        hasRequiredPermissions(role) && manager?.adapter?.let { adapter ->
            adapter.isEnabled && if (role == NearbyRole.HOST) adapter.bluetoothLeAdvertiser != null else adapter.bluetoothLeScanner != null
        } == true
    } catch (_: SecurityException) { false }

    /** Must be called in a page/lifecycle scoped job after user opt-in. Never bonds or uses system pairing. */
    suspend fun exchange(role: NearbyRole, tokenHex: String): NearbyExchange {
        check(lock.tryLock()) { "nearby_busy" }
        try {
            check(isAvailable(role)) { "nearby_unavailable" }
            val token = NearbyWire.parseHex(tokenHex, 32)
            try {
                return withTimeout(110_000L) {
                    if (role == NearbyRole.HOST) host(token) else guest(token)
                }
            } finally { token.fill(0) }
        } finally { lock.unlock() }
    }

    private sealed interface Event {
        data object ServiceReady : Event
        data object Advertised : Event
        data object Connected : Event
        data object Discovered : Event
        data object Subscribed : Event
        data object Sent : Event
        data class Device(val device: BluetoothDevice) : Event
        data class Frame(val bytes: ByteArray) : Event
        data class Failed(val code: String) : Event
    }

    private fun Channel<Event>.emit(event: Event) {
        if (trySend(event).isFailure) close(IllegalStateException("nearby_event_overflow"))
    }
    private suspend inline fun <reified T : Event> Channel<Event>.expect(): T {
        val event = receive()
        if (event is Event.Failed) error(event.code)
        check(event is T) { "nearby_unexpected_event" }
        return event
    }

    private suspend fun Channel<Event>.receiveMessage(type: Int): ByteArray {
        val assembler = NearbyWire.Assembler(type)
        while (true) assembler.accept(expect<Event.Frame>().bytes)?.let { return it }
    }

    private suspend fun host(token: ByteArray): NearbyExchange {
        val adapter = checkNotNull(manager?.adapter)
        val advertiser = checkNotNull(adapter.bluetoothLeAdvertiser)
        val events = Channel<Event>(32)
        val incoming = Channel<Event>(32)
        fun fail(code: String) { events.emit(Event.Failed(code)); incoming.close(IllegalStateException(code)) }
        val selected = AtomicReference<BluetoothDevice?>(null)
        val serverRef = AtomicReference<BluetoothGattServer?>(null)
        val latestFrame = AtomicReference<ByteArray?>(null)
        val rx = BluetoothGattCharacteristic(RX, BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE)
        val tx = BluetoothGattCharacteristic(TX, BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ)
        val cccd = BluetoothGattDescriptor(CCCD, BluetoothGattDescriptor.PERMISSION_WRITE or BluetoothGattDescriptor.PERMISSION_READ)
        tx.addDescriptor(cccd)
        val service = BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
            addCharacteristic(rx); addCharacteristic(tx)
        }
        fun reply(device: BluetoothDevice, id: Int, status: Int, offset: Int = 0, bytes: ByteArray? = null) {
            try {
                if (serverRef.get()?.sendResponse(device, id, status, offset, bytes) != true)
                    fail("nearby_response_failed")
            } catch (_: Exception) { fail("nearby_response_failed") }
        }
        val callback = object : BluetoothGattServerCallback() {
            override fun onServiceAdded(status: Int, service: BluetoothGattService) {
                events.emit(if (status == BluetoothGatt.GATT_SUCCESS && service.uuid == SERVICE) Event.ServiceReady else Event.Failed("nearby_service_failed"))
            }
            override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
                if (selected.get() == device && (status != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED))
                    fail("nearby_disconnected")
            }
            override fun onDescriptorWriteRequest(device: BluetoothDevice, requestId: Int,
                descriptor: BluetoothGattDescriptor, preparedWrite: Boolean, responseNeeded: Boolean,
                offset: Int, value: ByteArray) {
                val valid = descriptor.uuid == CCCD && descriptor.characteristic.uuid == TX && !preparedWrite && offset == 0 &&
                    value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                if (!valid || !selected.compareAndSet(null, device)) {
                    if (responseNeeded) reply(device, requestId, BluetoothGatt.GATT_FAILURE)
                    return
                }
                if (responseNeeded) reply(device, requestId, BluetoothGatt.GATT_SUCCESS)
                events.emit(Event.Device(device))
            }
            override fun onDescriptorReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, descriptor: BluetoothGattDescriptor) {
                if (descriptor.uuid == CCCD && offset == 0 && device == selected.get())
                    reply(device, requestId, BluetoothGatt.GATT_SUCCESS, bytes = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                else reply(device, requestId, BluetoothGatt.GATT_FAILURE)
            }
            override fun onCharacteristicReadRequest(device: BluetoothDevice, requestId: Int, offset: Int,
                characteristic: BluetoothGattCharacteristic) {
                val frame = latestFrame.get()
                if (device == selected.get() && characteristic.uuid == TX && offset == 0 && frame != null)
                    reply(device, requestId, BluetoothGatt.GATT_SUCCESS, bytes = frame.copyOf())
                else reply(device, requestId, BluetoothGatt.GATT_FAILURE)
            }
            override fun onCharacteristicWriteRequest(device: BluetoothDevice, requestId: Int,
                characteristic: BluetoothGattCharacteristic, preparedWrite: Boolean, responseNeeded: Boolean,
                offset: Int, value: ByteArray) {
                val valid = device == selected.get() && characteristic.uuid == RX && !preparedWrite && offset == 0 &&
                    responseNeeded && value.size in 4..20
                if (responseNeeded) reply(device, requestId, if (valid) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_FAILURE)
                if (valid) incoming.emit(Event.Frame(value.copyOf()))
                else if (device == selected.get()) fail("nearby_bad_write")
            }
            override fun onNotificationSent(device: BluetoothDevice, status: Int) {
                if (device == selected.get()) events.emit(if (status == BluetoothGatt.GATT_SUCCESS) Event.Sent else Event.Failed("nearby_notify_failed"))
            }
        }
        val advertiseCallback = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) { events.emit(Event.Advertised) }
            override fun onStartFailure(errorCode: Int) { events.emit(Event.Failed("nearby_advertise_failed")) }
        }
        var server: BluetoothGattServer? = null
        try {
            val openServer = checkNotNull(manager?.openGattServer(app, callback)) { "nearby_server_failed" }
            server = openServer
            serverRef.set(openServer)
            check(openServer.addService(service)) { "nearby_service_failed" }
            events.expect<Event.ServiceReady>()
            advertiser.startAdvertising(AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setConnectable(true).setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).build(),
                AdvertiseData.Builder().setIncludeDeviceName(false).addServiceUuid(ParcelUuid(SERVICE)).build(), advertiseCallback)
            // Connection/subscription callbacks can race with advertising callback, but a client
            // cannot subscribe before the service is published. Keep first selected device only.
            val first = events.receive()
            val device = when (first) {
                Event.Advertised -> events.expect<Event.Device>().device
                is Event.Device -> { events.expect<Event.Advertised>(); first.device }
                is Event.Failed -> error(first.code)
                else -> error("nearby_unexpected_event")
            }
            runCatching { advertiser.stopAdvertising(advertiseCallback) }
            suspend fun notifyMessage(type: Int, bytes: ByteArray) {
                for (frame in NearbyWire.frames(type, bytes)) {
                    latestFrame.getAndSet(frame)?.fill(0)
                    val sent = if (Build.VERSION.SDK_INT >= 33) {
                        openServer.notifyCharacteristicChanged(device, tx, false, frame) == BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        tx.value = frame
                        @Suppress("DEPRECATION")
                        openServer.notifyCharacteristicChanged(device, tx, false)
                    }
                    check(sent) { "nearby_notify_failed" }
                    events.expect<Event.Sent>()
                }
            }
            return NearbyWire.handshake(NearbyRole.HOST, token, ::notifyMessage, { type -> incoming.receiveMessage(type) })
        } finally {
            latestFrame.getAndSet(null)?.fill(0)
            runCatching { advertiser.stopAdvertising(advertiseCallback) }
            selected.get()?.let { device -> runCatching { server?.cancelConnection(device) } }
            runCatching { server?.clearServices() }; runCatching { server?.close() }
            events.cancel(); incoming.cancel()
        }
    }

    private suspend fun guest(token: ByteArray): NearbyExchange {
        val adapter = checkNotNull(manager?.adapter)
        val scanner = checkNotNull(adapter.bluetoothLeScanner)
        // A moderately close RSSI is only a candidate hint, never a proof of physical contact.
        val scan = Channel<BluetoothDevice>(1)
        val scanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (result.rssi >= -75) scan.trySend(result.device)
            }
            override fun onScanFailed(errorCode: Int) { scan.close(IllegalStateException("nearby_scan_failed")) }
        }
        val device: BluetoothDevice
        try {
            scanner.startScan(listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE)).build()),
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanCallback)
            device = scan.receive()
        } finally { runCatching { scanner.stopScan(scanCallback) }; scan.cancel() }
        val events = Channel<Event>(32)
        val incoming = Channel<Event>(32)
        fun fail(code: String) { events.emit(Event.Failed(code)); incoming.close(IllegalStateException(code)) }
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                when {
                    status != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED -> fail("nearby_disconnected")
                    newState == BluetoothProfile.STATE_CONNECTED -> events.emit(Event.Connected)
                }
            }
            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                events.emit(if (status == BluetoothGatt.GATT_SUCCESS) Event.Discovered else Event.Failed("nearby_discover_failed"))
            }
            override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                events.emit(if (status == BluetoothGatt.GATT_SUCCESS && descriptor.uuid == CCCD) Event.Subscribed else Event.Failed("nearby_subscribe_failed"))
            }
            override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
                events.emit(if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == RX) Event.Sent else Event.Failed("nearby_write_failed"))
            }
            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
                if (characteristic.uuid == TX) incoming.emit(Event.Frame(value.copyOf())) else fail("nearby_bad_notification")
            }
            @Suppress("DEPRECATION")
            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                // New Android releases call the immutable-value overload instead.
                if (Build.VERSION.SDK_INT < 33) onCharacteristicChanged(gatt, characteristic, characteristic.value ?: byteArrayOf())
            }
        }
        var gatt: BluetoothGatt? = null
        try {
            val connection = checkNotNull(device.connectGatt(app, false, callback, BluetoothDevice.TRANSPORT_LE)) { "nearby_connect_failed" }
            gatt = connection
            events.expect<Event.Connected>()
            check(connection.discoverServices()) { "nearby_discover_failed" }
            events.expect<Event.Discovered>()
            val service = checkNotNull(connection.getService(SERVICE))
            val rx = checkNotNull(service.getCharacteristic(RX))
            val tx = checkNotNull(service.getCharacteristic(TX))
            val cccd = checkNotNull(tx.getDescriptor(CCCD))
            check(connection.setCharacteristicNotification(tx, true)) { "nearby_subscribe_failed" }
            val subscribed = if (Build.VERSION.SDK_INT >= 33) {
                connection.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                connection.writeDescriptor(cccd)
            }
            check(subscribed) { "nearby_subscribe_failed" }; events.expect<Event.Subscribed>()
            suspend fun writeMessage(type: Int, bytes: ByteArray) {
                for (frame in NearbyWire.frames(type, bytes)) {
                    val sent = if (Build.VERSION.SDK_INT >= 33) {
                        connection.writeCharacteristic(rx, frame, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
                    } else {
                        rx.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                        @Suppress("DEPRECATION")
                        rx.value = frame
                        @Suppress("DEPRECATION")
                        connection.writeCharacteristic(rx)
                    }
                    check(sent) { "nearby_write_failed" }; events.expect<Event.Sent>()
                }
            }
            return NearbyWire.handshake(NearbyRole.GUEST, token, ::writeMessage, { type -> incoming.receiveMessage(type) })
        } finally {
            runCatching { gatt?.disconnect() }; runCatching { gatt?.close() }; events.cancel(); incoming.cancel()
        }
    }

    companion object {
        val SERVICE: UUID = UUID.fromString("d8a7f801-4faf-4dcd-934f-124cd33d9020")
        val RX: UUID = UUID.fromString("d8a7f801-4faf-4dcd-934f-124cd33d9021")
        val TX: UUID = UUID.fromString("d8a7f801-4faf-4dcd-934f-124cd33d9022")
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
