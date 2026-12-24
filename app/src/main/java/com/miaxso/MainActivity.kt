package com.miaxso

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.webkit.WebView
import android.widget.*
import java.util.concurrent.ConcurrentHashMap

class MainActivity : Activity(), TransferEngine.Listener {
    private val bg = Color.rgb(7, 10, 25)
    private val panel = Color.rgb(22, 28, 51)
    private val cyan = Color.rgb(40, 220, 255)
    private val purple = Color.rgb(153, 80, 255)
    private lateinit var engine: TransferEngine
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var progressText: TextView
    private val peers = ConcurrentHashMap<String, MiaxPeer>()
    private var selectedPeer: MiaxPeer? = null
    private var pendingPin: String = ""
    private val pickFile = 4101
    private val pickFolder = 4102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = TransferEngine(this)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        showHome()
    }

    private fun page(title: String): LinearLayout {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 26, 22, 22)
            background = MiaxGlass.background()
            background = MiaxGlass.background()
        }
        val top = TextView(this).apply {
            text = "‹    $title"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, 4, 0, 22)
            setOnClickListener { showHome() }
        }
        layout.addView(top)
        return layout
    }

    private fun showHome() {
        val box = page("Miax_so")
        val logo = TextView(this).apply {
            text = "↔"; textSize = 64f; gravity = android.view.Gravity.CENTER; setTextColor(cyan)
        }
        box.addView(logo, LinearLayout.LayoutParams(-1, 96))
        val title = TextView(this).apply {
            text = "Miax_so"; textSize = 34f; gravity = android.view.Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
        }
        box.addView(title)
        val sub = TextView(this).apply {
            text = "نقل ملفاتك بسرعة وخصوصية"; textSize = 14f
            gravity = android.view.Gravity.CENTER; setTextColor(Color.LTGRAY); setPadding(0, 8, 0, 24)
        }
        box.addView(sub)
        addCard(box, "إرسال ملفات", "اكتشف الأجهزة القريبة وأرسل ملفاتك", cyan) { showSend() }
        addCard(box, "استقبال ملفات", "اجعل هاتفك جاهزاً لاستقبال الملفات", purple) { showReceive() }
        addCard(box, "سجل عمليات النقل", "الملفات المرسلة والمستلمة", cyan) { showHistory() }
        addCard(box, "ألعاب بدون إنترنت", "التعبان وألعاب خفيفة", cyan) { showGames() }
        addCard(box, "الإعدادات وحقوق المطوّر", "معلومات التطبيق وحقوق الملكية", purple) { showAbout() }
        box.addView(TextView(this).apply {
            text = "© 2026 Miax_so"; gravity = android.view.Gravity.CENTER
            setTextColor(Color.GRAY); setPadding(0, 20, 0, 0)
        })
        setContentView(box)
    }

    private fun addCard(parent: LinearLayout, title: String, detail: String, accent: Int, action: () -> Unit) {
        val card = TextView(this).apply {
            text = "$title\n$detail"; textSize = 17f; setTextColor(Color.WHITE)
            setPadding(20, 18, 20, 18); background = MiaxGlass.surface()
            elevation = 10f
            setOnClickListener { action() }
        }
        var downX = 0f
        var downY = 0f
        var dragged = false
        card.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX - view.translationX
                    downY = event.rawY - view.translationY
                    dragged = false
                    view.animate().scaleX(0.985f).scaleY(0.985f).setDuration(90).start()
                    false
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (kotlin.math.abs(dx) > 12 || kotlin.math.abs(dy) > 12) dragged = true
                    if (dragged) { view.translationX = dx.coerceIn(-36f, 36f); view.translationY = dy.coerceIn(-24f, 24f) }
                    dragged
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(150).start()
                    if (dragged) view.animate().translationX(0f).translationY(0f).setDuration(220).start()
                    dragged
                }
                else -> false
            }
        }
        val lp = LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 7, 0, 7)
        parent.addView(card, lp)
    }

    private fun showSend() {
        val box = page("إرسال الملفات")
        status = label("يجب أن يكون الهاتفان على شبكة Wi-Fi نفسها حالياً.")
        box.addView(status)
        box.addView(button("البحث عن أجهزة Miax_so", cyan) {
            peers.clear()
            engine.discover(this) { peer ->
                runOnUiThread {
                    if (!peers.containsKey(peer.name)) {
                        peers[peer.name] = peer
                        box.addView(button("📱  ${peer.name}  —  اختر", purple) {
                            selectedPeer = peer
                            engine.stopDiscovery()
                            askPairingPin()
                        })
                    }
                }
            }
        })
        box.addView(button("البحث عن أجهزة Bluetooth المقترنة", purple) {
            withBluetoothPermission {
                engine.discoverBluetooth(this) { peer ->
                    runOnUiThread {
                        val key = "bt:" + peer.name
                        if (!peers.containsKey(key)) {
                            peers[key] = peer
                            box.addView(button("Bluetooth • ${peer.name} — اختر", purple) {
                                selectedPeer = peer
                                askPairingPin()
                            })
                        }
                    }
                }
            }
        })
        box.addView(button("اختيار ملفات للإرسال", purple) {
            if (selectedPeer == null) toast("ابحث عن جهاز واختره أولاً") else askPairingPin()
        })
        box.addView(button("إرسال مجلد كامل", cyan) {
            if (selectedPeer == null) toast("اختر الجهاز أولاً") else startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), pickFolder)
        })
        addProgress(box)
        box.addView(button("إيقاف مؤقت", purple) { engine.pauseTransfer(); status.text = "تم إيقاف الإرسال مؤقتاً" })
        box.addView(button("استئناف النقل", cyan) { engine.resumeTransfer(); status.text = "جارٍ استئناف الإرسال" })
        box.addView(button("إلغاء النقل", purple) { engine.cancelTransfer(); status.text = "تم طلب إلغاء النقل" })
        setContentView(box)
    }

    private fun openPicker() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }, pickFile)
    }

    @Deprecated("Legacy activity result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickFolder && resultCode == RESULT_OK) {
            val tree = data?.data ?: return
            try { contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            val peer = selectedPeer ?: return toast("اختر الجهاز أولاً")
            val files = collectTreeFiles(tree)
            if (files.isEmpty()) return toast("المجلد فارغ أو لا يمكن قراءته")
            val pinField = EditText(this).apply { hint = "رمز الاستقبال من 6 أرقام"; inputType = android.text.InputType.TYPE_CLASS_NUMBER; filters = arrayOf(android.text.InputFilter.LengthFilter(6)) }
            AlertDialog.Builder(this).setTitle("رمز الاقتران").setView(pinField)
                .setPositiveButton("إرسال") { _, _ ->
                    val pin = pinField.text.toString()
                    if (!pin.matches(Regex("[0-9]{6}"))) toast("رمز غير صالح")
                    else {
                        status.text = "جارٍ إرسال ${files.size} ملف من المجلد"
                        engine.sendBatch(peer, files, pin, this)
                        MiaxHistory.add(this, "مرسل", files.joinToString { it.name }, files.sumOf { it.size.coerceAtLeast(0) })
                    }
                }.setNegativeButton("إلغاء", null).show()
            return
        }
        if (requestCode == pickFile && resultCode == RESULT_OK) {
            val peer = selectedPeer ?: return toast("اختر الجهاز أولاً")
            val uris = ArrayList<Uri>()
            data?.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri)
            } ?: data?.data?.let { uris.add(it) }
            if (uris.isEmpty()) return
            val files = uris.map { uri -> MiaxTransferFile(uri, queryName(uri), querySize(uri)) }
            status.text = "جارٍ إرسال ${files.size} ملف إلى ${peer.name}"
            engine.sendBatch(peer, files, pendingPin, this)
            MiaxHistory.add(this, "مرسل", files.joinToString { it.name }, files.sumOf { it.size.coerceAtLeast(0) })
        }
    }

    private fun showReceive() {
        val box = page("استقبال الملفات")
        status = label("شغّل الاستقبال هنا، ثم ابحث عن هذا الهاتف من الهاتف المرسل.")
        box.addView(status)
        box.addView(button("تشغيل الاستقبال", cyan) { withBluetoothPermission { engine.startReceiving(this) } })
        box.addView(label("سيظهر رمز اقتران من 6 أرقام بعد تشغيل الاستقبال. لا تشاركه إلا مع الشخص الذي تريد استقبال ملف منه."))
        box.addView(button("إيقاف الاستقبال", purple) { engine.stop(); status.text = "تم إيقاف الاستقبال" })
        addProgress(box)
        setContentView(box)
    }

    private fun addProgress(box: LinearLayout) {
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        progressText = label("")
        box.addView(progress); box.addView(progressText)
    }

    private fun showHistory() {
        val box = page("سجل النقل")
        val entries = MiaxHistory.read(this)
        if (entries.isEmpty()) box.addView(label("لا توجد عمليات نقل بعد."))
        else entries.asReversed().forEach { item ->
            box.addView(label("${item.direction} • ${item.name}\n${item.whenText}\n${format(item.bytes)}"))
        }
        box.addView(button("مسح السجل", purple) { MiaxHistory.clear(this); showHistory() })
        setContentView(box)
    }

    private fun collectTreeFiles(tree: Uri): List<MiaxTransferFile> {
        val out = ArrayList<MiaxTransferFile>()
        val root = android.provider.DocumentsContract.getTreeDocumentId(tree)
        fun walk(id: String, relativePath: String) {
            val children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
            contentResolver.query(children, arrayOf(
                android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
                android.provider.DocumentsContract.Document.COLUMN_SIZE
            ), null, null, null)?.use { cur ->
                val idCol=cur.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol=cur.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol=cur.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol=cur.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_SIZE)
                while(cur.moveToNext()) {
                    val childId=cur.getString(idCol)
                    val name=cur.getString(nameCol) ?: "file"
                    if(cur.getString(mimeCol)==android.provider.DocumentsContract.Document.MIME_TYPE_DIR) walk(childId, if (relativePath.isBlank()) name else "$relativePath/$name")
                    else {
                        val uri=android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, childId)
                        val size=if(sizeCol>=0 && !cur.isNull(sizeCol)) cur.getLong(sizeCol) else -1L
                        out.add(MiaxTransferFile(uri,name,size,relativePath))
                    }
                }
            }
        }
        walk(root, "")
        return out
    }

    private fun showGames() {
        val box = page("ألعاب Miax_so")
        box.addView(button("🐍 لعبة التعبان", cyan) {
            val web = WebView(this).apply {
                settings.javaScriptEnabled = true
                loadUrl("file:///android_asset/games/snake.html")
            }
            setContentView(web)
        })
        box.addView(button("🧠 لعبة الذاكرة", purple) {
            val web = WebView(this).apply {
                settings.javaScriptEnabled = true
                loadUrl("file:///android_asset/games/memory.html")
            }
            setContentView(web)
        })
        box.addView(label("الألعاب تعمل على الهاتف دون إنترنت."))
        setContentView(box)
    }

    private fun showAbout() {
        val box = page("حول Miax_so")
        box.addView(label("Miax_so\n\nتطبيق مشاركة ملفات محلي لنظام Android.\n\nالمطوّر ومالك المشروع: mmgg3yn-png\n\n© 2026 Miax_so — جميع الحقوق محفوظة.\n\nوضع النقل المحلي لا يرفع ملفاتك إلى خادم خارجي."))
        box.addView(button("فتح مستودع GitHub", cyan) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/mmgg3yn-png/Img")))
        })
        setContentView(box)
    }

    private fun button(text: String, accent: Int, action: () -> Unit) = Button(this).apply {
        this.text = text; setTextColor(Color.WHITE); background = MiaxGlass.button()
        setOnClickListener { action() }
        val lp = LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 7, 0, 7); layoutParams = lp
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text; textSize = 15f; setTextColor(Color.LTGRAY); setPadding(0, 12, 0, 16)
    }

    private fun queryName(uri: Uri): String {
        var name = "shared_file"
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (i >= 0) name = c.getString(i) ?: name
            }
        }
        return name
    }

    private fun querySize(uri: Uri): Long {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val i = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                if (i >= 0 && !c.isNull(i)) return c.getLong(i)
            }
        }
        return try { contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L }
        catch (_: Exception) { -1L }
    }

    private fun askPairingPin() {
        val field = EditText(this).apply {
            hint = "رمز الاقتران من الهاتف المستقبل"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(android.text.InputFilter.LengthFilter(6))
        }
        AlertDialog.Builder(this).setTitle("اقتران آمن")
            .setMessage("أدخل رمز الاقتران الظاهر على الهاتف المستقبل.")
            .setView(field)
            .setPositiveButton("متابعة") { _, _ ->
                val pin = field.text.toString()
                if (!pin.matches(Regex("[0-9]{6}"))) toast("أدخل رمزاً من 6 أرقام")
                else { pendingPin = pin; openPicker() }
            }
            .setNegativeButton("إلغاء", null).show()
    }

    override fun onPairingCode(code: String) {
        runOnUiThread { if (::status.isInitialized) status.text = "رمز الاقتران الآمن: $code\nأدخل هذا الرمز في الهاتف المرسل. لا تشاركه مع غير الشخص المقصود." }
    }

    override fun onStatus(message: String) {
        runOnUiThread { if (::status.isInitialized) status.text = message }
    }

    override fun onProgress(done: Long, total: Long) {
        runOnUiThread {
            if (::progress.isInitialized && total > 0) progress.progress = ((done * 1000 / total).coerceIn(0, 1000)).toInt()
            if (::progressText.isInitialized) progressText.text = "${format(done)} / ${format(total)}"
        }
    }

    override fun onIncoming(name: String, size: Long, decision: (Boolean) -> Unit) {
        runOnUiThread {
            AlertDialog.Builder(this).setTitle("ملف وارد")
                .setMessage("هل تريد استقبال $name؟\nالحجم: ${if (size < 0) "غير معروف" else format(size)}")
                .setPositiveButton("استقبال") { _, _ -> decision(true) }
                .setNegativeButton("رفض") { _, _ -> decision(false) }
                .setOnCancelListener { decision(false) }.show()
        }
    }

    override fun onReceived(fileName: String) { runOnUiThread { MiaxHistory.add(this, "مستلم", fileName, 0); toast("تم حفظ الملف: $fileName") } }
    override fun onError(message: String) {
        runOnUiThread { if (::status.isInitialized) status.text = "خطأ: $message"; toast(message) }
    }

    private fun format(v: Long): String {
        if (v < 0) return "غير معروف"
        if (v < 1024) return "$v B"
        val kb = v / 1024.0
        if (kb < 1024) return String.format("%.1f KB", kb)
        val mb = kb / 1024
        if (mb < 1024) return String.format("%.1f MB", mb)
        return String.format("%.2f GB", mb / 1024)
    }

    private var pendingBluetoothAction: (() -> Unit)? = null
    private val bluetoothPermissionRequest = 4103

    private fun withBluetoothPermission(action: () -> Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingBluetoothAction = action
            requestPermissions(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT), bluetoothPermissionRequest)
        } else action()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == bluetoothPermissionRequest) {
            val action = pendingBluetoothAction
            pendingBluetoothAction = null
            if (grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) action?.invoke()
            else toast("إذن Bluetooth مطلوب لاستخدام النقل عبر Bluetooth")
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    override fun onDestroy() {
        if (isFinishing) engine.stop()
        super.onDestroy()
    }
}
