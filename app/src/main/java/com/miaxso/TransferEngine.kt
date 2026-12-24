package com.miaxso

import android.content.Context
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.crypto.Mac
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.UUID

data class MiaxPeer(val name: String, val host: InetAddress?, val port: Int, val bluetoothDevice: BluetoothDevice? = null)
data class MiaxTransferFile(val uri: android.net.Uri, val name: String, val size: Long, val relativePath: String = "")

class TransferEngine(private val context: Context) {
    interface Listener {
        fun onStatus(message: String)
        fun onPairingCode(code: String)
        fun onProgress(done: Long, total: Long)
        fun onIncoming(name: String, size: Long, decision: (Boolean) -> Unit)
        fun onReceived(fileName: String)
        fun onError(message: String)
    }
    companion object {
        const val SERVICE_TYPE = "_miaxso._tcp."
        private const val BUFFER_SIZE = 256 * 1024
        private const val MAGIC = 0x4D585332
        private const val MAX_CHUNK = 256 * 1024
        private val BLUETOOTH_UUID: UUID = UUID.fromString("8b3f3d7a-9d52-4a5b-9b2c-6a4d4d584f31")
    }
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var server: ServerSocket? = null
    private var bluetoothServer: BluetoothServerSocket? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private val running = AtomicBoolean(false)
    @Volatile private var paused = false
    @Volatile private var cancelled = false
    private val pauseMonitor = Object()

    fun pauseTransfer() { paused = true }
    fun resumeTransfer() { synchronized(pauseMonitor) { paused = false; pauseMonitor.notifyAll() } }
    fun cancelTransfer() { cancelled = true; resumeTransfer() }
    private fun awaitTransferPermission() {
        synchronized(pauseMonitor) {
            while (paused && !cancelled) pauseMonitor.wait()
        }
        if (cancelled) throw InterruptedException("تم إلغاء النقل")
    }
    @Volatile private var pairingCode: String = ""

    fun startReceiving(listener: Listener) {
        if (!running.compareAndSet(false, true)) return
        val serviceIntent = android.content.Intent(context, TransferForegroundService::class.java).apply { action = TransferForegroundService.ACTION_START }
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(serviceIntent) else context.startService(serviceIntent)
        Thread {
            try {
                val ss = ServerSocket(0).apply { reuseAddress = true }
                server = ss
                pairingCode = (SecureRandom().nextInt(900000) + 100000).toString()
                advertise(ss.localPort, listener)
                listener.onStatus("جاهز للاستقبال — ابحث عن هذا الهاتف من الجهاز الآخر")
                listener.onPairingCode(pairingCode)
                startBluetoothReceiver(listener)
                while (running.get()) {
                    val socket = ss.accept()
                    Thread { handleIncoming(socket, socket.getInputStream(), socket.getOutputStream(), listener) }.start()
                }
            } catch (e: Exception) {
                if (running.get()) listener.onError(e.message ?: "تعذر تشغيل الاستقبال")
            }
        }.start()
    }

    private fun startBluetoothReceiver(listener: Listener) {
        try {
            val adapter = BluetoothAdapter.getDefaultAdapter() ?: return
            if (!adapter.isEnabled) {
                listener.onStatus("Bluetooth غير مفعّل — استقبال Wi-Fi ما زال جاهزاً")
                return
            }
            val btServer = adapter.listenUsingRfcommWithServiceRecord("Miax_so", BLUETOOTH_UUID)
            bluetoothServer = btServer
            Thread {
                while (running.get()) {
                    try {
                        val client = btServer.accept()
                        Thread { handleIncoming(client, client.inputStream, client.outputStream, listener) }.start()
                    } catch (e: Exception) {
                        if (running.get()) listener.onError("تعذر استقبال Bluetooth: ${e.message}")
                        break
                    }
                }
            }.start()
        } catch (e: SecurityException) {
            listener.onStatus("اسمح لتطبيق Miax_so باستخدام Bluetooth لتفعيل الاستقبال الاحتياطي")
        } catch (e: Exception) {
            listener.onStatus("تعذر تفعيل Bluetooth؛ سيبقى استقبال Wi-Fi متاحاً")
        }
    }

    fun discoverBluetooth(listener: Listener, found: (MiaxPeer) -> Unit) {
        try {
            val adapter = BluetoothAdapter.getDefaultAdapter()
                ?: throw IllegalStateException("هذا الهاتف لا يدعم Bluetooth")
            if (!adapter.isEnabled) throw IllegalStateException("فعّل Bluetooth أولاً")
            val devices = adapter.bondedDevices ?: emptySet<BluetoothDevice>()
            if (devices.isEmpty()) {
                listener.onStatus("لا توجد أجهزة Bluetooth مقترنة. اربط الهاتفين من إعدادات Bluetooth أولاً.")
                return
            }
            devices.forEach { device ->
                found(MiaxPeer(device.name ?: "Bluetooth device", null, 0, device))
            }
            listener.onStatus("اختر جهازاً مقترناً لإرسال الملفات عبر Bluetooth")
        } catch (e: SecurityException) {
            listener.onError("امنح Miax_so إذن Bluetooth ثم أعد المحاولة")
        } catch (e: Exception) {
            listener.onError(e.message ?: "تعذر البحث عبر Bluetooth")
        }
    }

    private fun advertise(port: Int, listener: Listener) {
        val info = NsdServiceInfo().apply {
            serviceName = "Miax_so-" + Build.MODEL.take(18)
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val reg = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) { listener.onError("تعذر إعلان الجهاز على الشبكة ($errorCode)") }
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registration = reg
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, reg)
    }

    fun discover(listener: Listener, found: (MiaxPeer) -> Unit) {
        stopDiscovery()
        val d = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) { listener.onStatus("نبحث عن أجهزة Miax_so…") }
            override fun onServiceFound(service: NsdServiceInfo) {
                if (!service.serviceType.contains("_miaxso")) return
                nsd.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, code: Int) {}
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val host = info.host
                        if (host != null) found(MiaxPeer(info.serviceName, host, info.port))
                    }
                })
            }
            override fun onServiceLost(service: NsdServiceInfo) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStartDiscoveryFailed(type: String, code: Int) { listener.onError("فشل البحث عن الأجهزة ($code)") }
            override fun onStopDiscoveryFailed(type: String, code: Int) {}
        }
        discovery = d
        try { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, d) }
        catch (e: Exception) { listener.onError(e.message ?: "تعذر بدء البحث") }
    }

    fun send(peer: MiaxPeer, uri: android.net.Uri, displayName: String, size: Long, pin: String, listener: Listener, relativePath: String = "") {
        Thread {
            try {
                require(pin.matches(Regex("[0-9]{6}"))) { "رمز الاقتران يجب أن يتكون من 6 أرقام" }
                listener.onStatus("جارٍ تجهيز الملف والتحقق من بصمته…")
                val digest = MessageDigest.getInstance("SHA-256")
                context.contentResolver.openInputStream(uri).use { input ->
                    requireNotNull(input) { "تعذر فتح الملف" }
                    val b = ByteArray(BUFFER_SIZE)
                    while (true) { val n = input.read(b); if (n < 0) break; digest.update(b, 0, n) }
                }
                val hash = digest.digest()
                val connection: Closeable
                val inputStream: InputStream
                val outputStream: OutputStream
                if (peer.bluetoothDevice != null) {
                    val bt = peer.bluetoothDevice.createRfcommSocketToServiceRecord(BLUETOOTH_UUID)
                    listener.onStatus("جارٍ الاتصال عبر Bluetooth…")
                    bt.connect()
                    connection = bt
                    inputStream = bt.inputStream
                    outputStream = bt.outputStream
                } else {
                    val host = requireNotNull(peer.host) { "عنوان الجهاز غير متاح" }
                    val socket = Socket()
                    socket.connect(java.net.InetSocketAddress(host, peer.port), 15000)
                    socket.soTimeout = 120000
                    socket.tcpNoDelay = true
                    connection = socket
                    inputStream = socket.getInputStream()
                    outputStream = socket.getOutputStream()
                }
                connection.use {
                    val out = DataOutputStream(BufferedOutputStream(outputStream, BUFFER_SIZE))
                    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                    out.writeInt(MAGIC); out.write(salt)
                    val key = deriveKey(pin, salt)
                    val safeName = displayName.substringAfterLast('/').take(240).ifBlank { "file" }
                    val metadataBytes = java.io.ByteArrayOutputStream().use { bytes ->
                        DataOutputStream(bytes).use { meta ->
                            meta.writeUTF(safeName); meta.writeLong(size); meta.writeUTF(sanitizeRelativePath(relativePath)); meta.writeInt(hash.size); meta.write(hash)
                        }
                        bytes.toByteArray()
                    }
                    writeEncryptedChunk(out, key, metadataBytes)
                    out.flush()
                    val ackInput = DataInputStream(inputStream)
                    val ack = DataInputStream(readEncryptedChunk(ackInput, key).inputStream())
                    if (!ack.readBoolean()) throw IllegalStateException("رفض الهاتف المستقبل استقبال الملف")
                    val resumeAt = ack.readLong()
                    require(resumeAt >= 0 && (size < 0 || resumeAt <= size)) { "موضع الاستكمال غير صالح" }
                    context.contentResolver.openInputStream(uri).use { input ->
                        requireNotNull(input)
                        skipFully(input, resumeAt)
                        val buffer = ByteArray(MAX_CHUNK)
                        var sent = resumeAt
                        listener.onProgress(sent, size)
                        while (true) {
                            awaitTransferPermission()
                            val n = input.read(buffer)
                            if (n < 0) break
                            writeEncryptedChunk(out, key, buffer.copyOf(n))
                            sent += n; listener.onProgress(sent, size)
                        }
                    }
                    out.writeInt(0); out.flush()
                    val reply = DataInputStream(inputStream).readUTF()
                    if (reply != "OK") throw IllegalStateException("لم يتم تأكيد سلامة الملف: $reply")
                }
                listener.onStatus("اكتمل الإرسال المشفر بنجاح")
            } catch (e: Exception) { listener.onError(e.message ?: "فشل الإرسال") }
        }.start()
    }

    fun sendBatch(peer: MiaxPeer, files: List<MiaxTransferFile>, pin: String, listener: Listener) {
        cancelled = false
        paused = false
        val serviceIntent = android.content.Intent(context, TransferForegroundService::class.java).apply { action = TransferForegroundService.ACTION_START }
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(serviceIntent) else context.startService(serviceIntent)
        Thread {
            try {
                for ((index, file) in files.withIndex()) {
                    val latch = CountDownLatch(1)
                    var failed = false
                    val relay = object : Listener {
                        override fun onStatus(message: String) {
                            listener.onStatus("(${index + 1}/${files.size}) $message")
                            if (message == "اكتمل الإرسال المشفر بنجاح") latch.countDown()
                        }
                        override fun onPairingCode(code: String) {}
                        override fun onProgress(done: Long, total: Long) { listener.onProgress(done, total) }
                        override fun onIncoming(name: String, size: Long, decision: (Boolean) -> Unit) { decision(false) }
                        override fun onReceived(fileName: String) {}
                        override fun onError(message: String) {
                            failed = true
                            listener.onError("${file.name}: $message")
                            latch.countDown()
                        }
                    }
                    send(peer, file.uri, file.name, file.size, pin, relay, file.relativePath)
                    latch.await()
                    if (failed || cancelled) return@Thread
                }
                listener.onStatus("اكتمل إرسال جميع الملفات (${files.size})")
            } catch (e: Exception) {
                listener.onError(e.message ?: "توقف الإرسال")
            } finally {
                context.stopService(android.content.Intent(context, TransferForegroundService::class.java))
            }
        }.start()
    }

    private fun deriveKey(pin: String, salt: ByteArray): SecretKeySpec {
        // PBKDF2-HMAC-SHA256 implemented with Mac for compatibility down to Android 6.
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(pin.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val block = ByteArray(salt.size + 4)
        System.arraycopy(salt, 0, block, 0, salt.size)
        block[block.size - 1] = 1
        var u = mac.doFinal(block)
        val result = u.copyOf()
        repeat(149999) {
            u = mac.doFinal(u)
            for (i in result.indices) result[i] = (result[i].toInt() xor u[i].toInt()).toByte()
        }
        return SecretKeySpec(result, "AES")
    }

    private fun writeEncryptedChunk(out: DataOutputStream, key: SecretKeySpec, plain: ByteArray) {
        val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce))
        val encrypted = cipher.doFinal(plain)
        out.writeInt(plain.size); out.write(nonce); out.write(encrypted)
    }

    private fun handleIncoming(connection: Closeable, inputStream: InputStream, outputStream: OutputStream, listener: Listener) {
        connection.use {
            try {
                val raw = DataInputStream(BufferedInputStream(inputStream, BUFFER_SIZE))
                require(raw.readInt() == MAGIC) { "إصدار بروتوكول غير مدعوم — حدّث التطبيق على الجهازين" }
                val salt = ByteArray(16); raw.readFully(salt)
                val key = deriveKey(pairingCode, salt)
                val first = readEncryptedChunk(raw, key)
                val meta = DataInputStream(first.inputStream())
                val name = meta.readUTF().substringAfterLast('/').take(240).ifBlank { "received_file" }
                val size = meta.readLong()
                require(size == -1L || size in 0..(50L * 1024 * 1024 * 1024)) { "حجم الملف غير صالح أو يتجاوز 50 GB" }
                val relativePath = sanitizeRelativePath(meta.readUTF())
                val hashLength = meta.readInt()
                require(hashLength == 32) { "بصمة الملف غير صالحة" }
                val expected = ByteArray(hashLength); meta.readFully(expected)
                val latch = CountDownLatch(1)
                var accepted = false
                listener.onIncoming(name, size) { accepted = it; latch.countDown() }
                if (!latch.await(2, TimeUnit.MINUTES) || !accepted) {
                    val denied = java.io.ByteArrayOutputStream().use { bytes ->
                        DataOutputStream(bytes).use { it.writeBoolean(false); it.writeLong(0L) }
                        bytes.toByteArray()
                    }
                    writeEncryptedChunk(DataOutputStream(outputStream), key, denied)
                    return
                }
                val partial = partialFile(name, relativePath, expected)
                if (size >= 0 && partial.exists() && partial.length() > size) partial.delete()
                val resumeAt = if (size >= 0 && partial.exists()) partial.length() else 0L
                if (size < 0) partial.delete()
                val acceptedBytes = java.io.ByteArrayOutputStream().use { bytes ->
                    DataOutputStream(bytes).use { it.writeBoolean(true); it.writeLong(resumeAt) }
                    bytes.toByteArray()
                }
                writeEncryptedChunk(DataOutputStream(outputStream), key, acceptedBytes)
                val saved = saveIncoming(name, relativePath, size, expected, resumeAt, raw, key, listener)
                DataOutputStream(outputStream).apply { writeUTF("OK"); flush() }
                listener.onReceived(saved)
            } catch (e: javax.crypto.AEADBadTagException) {
                try { DataOutputStream(outputStream).apply { writeUTF("BAD_PIN"); flush() } } catch (_: Exception) {}
                listener.onError("رمز الاقتران غير صحيح أو البيانات تعرضت للتلاعب")
            } catch (e: Exception) { listener.onError(e.message ?: "تعذر استقبال الملف") }
        }
    }

    private fun readEncryptedChunk(input: DataInputStream, key: SecretKeySpec): ByteArray {
        val length = input.readInt()
        require(length in 1..MAX_CHUNK) { "حجم جزء النقل غير صالح" }
        val nonce = ByteArray(12); input.readFully(nonce)
        val encrypted = ByteArray(length + 16); input.readFully(encrypted)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce))
        return cipher.doFinal(encrypted)
    }

    private fun saveIncoming(name: String, relativePath: String, size: Long, expected: ByteArray, resumeAt: Long, input: DataInputStream, key: SecretKeySpec, listener: Listener): String {
        val safeName = name.replace(Regex("[/:*?\"<>|]"), "_").replace(92.toChar(), '_').take(120).ifBlank { "received_file" }
        val dir = File(context.getExternalFilesDir(null), "received").apply { mkdirs() }
        val temp = partialFile(safeName, relativePath, expected)
        val digest = MessageDigest.getInstance("SHA-256")
        var received = 0L
        if (resumeAt > 0L) {
            FileInputStream(temp).buffered(BUFFER_SIZE).use { prefix ->
                val buffer = ByteArray(BUFFER_SIZE)
                while (true) { val n = prefix.read(buffer); if (n < 0) break; digest.update(buffer, 0, n); received += n }
            }
            require(received == resumeAt) { "تعذر التحقق من الجزء المحفوظ للاستكمال" }
        }
        FileOutputStream(temp, true).buffered(BUFFER_SIZE).use { out ->
            var nextLength = input.readInt()
            while (nextLength != 0) {
                require(nextLength in 1..MAX_CHUNK) { "حجم جزء النقل غير صالح" }
                val nonce = ByteArray(12); input.readFully(nonce)
                val encrypted = ByteArray(nextLength + 16); input.readFully(encrypted)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce))
                val chunk = cipher.doFinal(encrypted)
                if (size >= 0 && received + chunk.size > size) throw IllegalStateException("تجاوز حجم الملف المعلن")
                out.write(chunk); digest.update(chunk); received += chunk.size
                if (received > 50L * 1024 * 1024 * 1024) throw IllegalStateException("الملف يتجاوز 50 GB")
                listener.onProgress(received, size)
                nextLength = input.readInt()
            }
        }
        if (size >= 0 && received != size) throw IllegalStateException("حجم الملف المستلم لا يطابق الحجم المعلن")
        if (!MessageDigest.isEqual(expected, digest.digest())) {
            temp.delete()
            throw IllegalStateException("فشل التحقق من سلامة الملف")
        }
        val uniqueName = uniqueFileName(safeName, relativePath)
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Miax_so" + if (relativePath.isBlank()) "" else "/$relativePath")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("تعذر إنشاء الملف في مجلد التنزيلات")
            try {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    temp.inputStream().buffered().use { it.copyTo(output, BUFFER_SIZE) }
                } ?: throw IllegalStateException("تعذر كتابة الملف")
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                context.contentResolver.update(uri, done, null, null)
                temp.delete()
                return "Download/Miax_so/" + (if (relativePath.isBlank()) "" else "$relativePath/") + uniqueName
            } catch (e: Exception) {
                context.contentResolver.delete(uri, null, null)
                throw e
            }
        }
        val legacyDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Miax_so" + if (relativePath.isBlank()) "" else "/$relativePath").apply { mkdirs() }
        val finalFile = File(legacyDir, uniqueName)
        if (!temp.renameTo(finalFile)) throw IllegalStateException("تعذر حفظ الملف")
        return finalFile.absolutePath
    }

    private fun partialFile(name: String, relativePath: String, expected: ByteArray): File {
        val dir = File(context.getExternalFilesDir(null), "received").apply { mkdirs() }
        val safeName = name.replace(Regex("[/:*?\"<>|]"), "_").replace(92.toChar(), '_').take(120).ifBlank { "received_file" }
        val digest = MessageDigest.getInstance("SHA-256").digest((sanitizeRelativePath(relativePath) + "/" + safeName).toByteArray(Charsets.UTF_8) + expected)
        val id = digest.joinToString("") { "%02x".format(it) }
        return File(dir, "$id.part")
    }

    private fun skipFully(input: java.io.InputStream, count: Long) {
        var remaining = count
        val buffer = ByteArray(8192)
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) remaining -= skipped
            else {
                val n = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (n < 0) throw IllegalStateException("تعذر استكمال قراءة الملف من موضعه المحفوظ")
                remaining -= n
            }
        }
    }

    private fun sanitizeRelativePath(path: String): String = path.split('/').map { it.trim().replace(Regex("[^A-Za-z0-9 _.-]"), "_") }.filter { it.isNotBlank() && it != "." && it != ".." }.joinToString("/")

    private fun uniqueFileName(name: String, relativePath: String): String {
        val dir = if (Build.VERSION.SDK_INT >= 29) {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Miax_so" + if (relativePath.isBlank()) "" else "/$relativePath")
        } else {
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Miax_so" + if (relativePath.isBlank()) "" else "/$relativePath")
        }
        dir.mkdirs()
        var candidate = name
        var index = 1
        while (File(dir, candidate).exists()) {
            val dot = name.lastIndexOf('.')
            candidate = if (dot > 0) name.substring(0, dot) + " ($index)" + name.substring(dot)
                else "$name ($index)"
            index++
        }
        return candidate
    }

    fun stopDiscovery() {
        discovery?.let { try { nsd.stopServiceDiscovery(it) } catch (_: Exception) {} }
        discovery = null
    }
    fun stop() {
        running.set(false); cancelled = true; resumeTransfer(); stopDiscovery()
        registration?.let { try { nsd.unregisterService(it) } catch (_: Exception) {} }
        registration = null
        try { server?.close() } catch (_: Exception) {}
        server = null
        try { bluetoothServer?.close() } catch (_: Exception) {}
        bluetoothServer = null
        context.stopService(android.content.Intent(context, TransferForegroundService::class.java))
    }
}
