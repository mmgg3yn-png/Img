package com.miaxso

import android.content.Context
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
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class MiaxPeer(val name: String, val host: InetAddress, val port: Int)

class TransferEngine(private val context: Context) {
    interface Listener {
        fun onStatus(message: String)
        fun onProgress(done: Long, total: Long)
        fun onIncoming(name: String, size: Long, decision: (Boolean) -> Unit)
        fun onReceived(fileName: String)
        fun onError(message: String)
    }
    companion object {
        const val SERVICE_TYPE = "_miaxso._tcp."
        private const val BUFFER_SIZE = 256 * 1024
    }
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var server: ServerSocket? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private val running = AtomicBoolean(false)

    fun startReceiving(listener: Listener) {
        if (!running.compareAndSet(false, true)) return
        Thread {
            try {
                val ss = ServerSocket(0).apply { reuseAddress = true }
                server = ss
                advertise(ss.localPort, listener)
                listener.onStatus("جاهز للاستقبال — ابحث عن هذا الهاتف من الجهاز الآخر")
                while (running.get()) {
                    val socket = ss.accept()
                    Thread { handleIncoming(socket, listener) }.start()
                }
            } catch (e: Exception) {
                if (running.get()) listener.onError(e.message ?: "تعذر تشغيل الاستقبال")
            }
        }.start()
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

    fun send(peer: MiaxPeer, uri: android.net.Uri, displayName: String, size: Long, listener: Listener) {
        Thread {
            try {
                listener.onStatus("جارٍ تجهيز الملف والتحقق من بصمته…")
                val digest = MessageDigest.getInstance("SHA-256")
                context.contentResolver.openInputStream(uri).use { input ->
                    requireNotNull(input) { "تعذر فتح الملف" }
                    val b = ByteArray(BUFFER_SIZE)
                    while (true) { val n = input.read(b); if (n < 0) break; digest.update(b, 0, n) }
                }
                val hash = digest.digest()
                Socket().use { socket ->
                    socket.connect(java.net.InetSocketAddress(peer.host, peer.port), 15000)
                    socket.tcpNoDelay = true
                    val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), BUFFER_SIZE))
                    val safeName = displayName.substringAfterLast('/').take(240).ifBlank { "file" }
                    out.writeUTF(safeName); out.writeLong(size); out.writeInt(hash.size); out.write(hash); out.flush()
                    context.contentResolver.openInputStream(uri).use { input ->
                        requireNotNull(input)
                        val buffer = ByteArray(BUFFER_SIZE)
                        var sent = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n); sent += n; listener.onProgress(sent, size)
                        }
                        out.flush()
                    }
                    socket.shutdownOutput()
                    if (DataInputStream(socket.getInputStream()).readUTF() != "OK") throw IllegalStateException("لم يتم تأكيد سلامة الملف")
                }
                listener.onStatus("اكتمل الإرسال بنجاح")
            } catch (e: Exception) { listener.onError(e.message ?: "فشل الإرسال") }
        }.start()
    }

    private fun handleIncoming(socket: Socket, listener: Listener) {
        socket.use { s ->
            try {
                s.soTimeout = 120000
                val input = DataInputStream(BufferedInputStream(s.getInputStream(), BUFFER_SIZE))
                val name = input.readUTF().substringAfterLast('/').take(240).ifBlank { "received_file" }
                val size = input.readLong()
                require(size == -1L || size in 0..(50L * 1024 * 1024 * 1024)) { "حجم الملف غير صالح أو يتجاوز 50 GB" }
                val hashLength = input.readInt()
                require(hashLength == 32) { "بصمة الملف غير صالحة" }
                val expected = ByteArray(hashLength); input.readFully(expected)
                val latch = CountDownLatch(1)
                var accepted = false
                listener.onIncoming(name, size) { accepted = it; latch.countDown() }
                if (!latch.await(2, TimeUnit.MINUTES) || !accepted) {
                    DataOutputStream(s.getOutputStream()).apply { writeUTF("REJECTED"); flush() }
                    return
                }
                val saved = saveIncoming(name, size, expected, input, listener)
                DataOutputStream(s.getOutputStream()).apply { writeUTF("OK"); flush() }
                listener.onReceived(saved)
            } catch (e: Exception) { listener.onError(e.message ?: "تعذر استقبال الملف") }
        }
    }

    private fun saveIncoming(name: String, size: Long, expected: ByteArray, input: DataInputStream, listener: Listener): String {
        val safeName = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(120).ifBlank { "received_file" }
        val dir = File(context.getExternalFilesDir(null), "received").apply { mkdirs() }
        val temp = File(dir, "$safeName.part")
        val digest = MessageDigest.getInstance("SHA-256")
        temp.outputStream().buffered(BUFFER_SIZE).use { out ->
            val buffer = ByteArray(BUFFER_SIZE); var received = 0L
            while (size < 0 || received < size) {
                val wanted = if (size < 0) buffer.size else minOf(buffer.size.toLong(), size - received).toInt()
                val n = input.read(buffer, 0, wanted)
                if (n < 0) {
                    if (size >= 0 && received != size) throw IllegalStateException("انقطع الاتصال أثناء النقل")
                    break
                }
                out.write(buffer, 0, n); digest.update(buffer, 0, n); received += n
                if (received > 50L * 1024 * 1024 * 1024) throw IllegalStateException("الملف يتجاوز 50 GB")
                listener.onProgress(received, size)
            }
        }
        if (!MessageDigest.isEqual(expected, digest.digest())) {
            temp.delete()
            throw IllegalStateException("فشل التحقق من سلامة الملف")
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Miax_so")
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
                return "Download/Miax_so/$safeName"
            } catch (e: Exception) {
                context.contentResolver.delete(uri, null, null)
                throw e
            }
        }
        val legacyDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Miax_so").apply { mkdirs() }
        val finalFile = File(legacyDir, safeName)
        if (finalFile.exists()) finalFile.delete()
        if (!temp.renameTo(finalFile)) throw IllegalStateException("تعذر حفظ الملف")
        return finalFile.absolutePath
    }

    fun stopDiscovery() {
        discovery?.let { try { nsd.stopServiceDiscovery(it) } catch (_: Exception) {} }
        discovery = null
    }
    fun stop() {
        running.set(false); stopDiscovery()
        registration?.let { try { nsd.unregisterService(it) } catch (_: Exception) {} }
        registration = null
        try { server?.close() } catch (_: Exception) {}
        server = null
    }
}
