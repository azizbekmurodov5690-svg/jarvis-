package com.jarvis.launcher

import android.animation.ValueAnimator
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.SpannableStringBuilder
import android.text.Spannable
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.abs

class MainActivity : Activity() {

    private lateinit var root: FrameLayout
    private lateinit var panel: LinearLayout
    private lateinit var sheet: LinearLayout
    private lateinit var orb: OrbView
    private lateinit var status: TextView
    private lateinit var chat: TextView
    private lateinit var chatScroll: ScrollView
    private lateinit var input: EditText
    private lateinit var grid: GridView

    private val adapter = AppAdapter()
    private var apps: List<AppEntry> = emptyList()
    private lateinit var engine: JarvisEngine

    private var insetTop = 0
    private var insetBottom = 0
    private var lastHeight = 0
    private var collapsedTop = 0f
    private var maxTop = 0f
    private var sheetTop = 0f
    private var expanded = false
    private var anim: ValueAnimator? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val ui = Handler(Looper.getMainLooper())

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            loadApps()
        }
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        buildUi()

        engine = JarvisEngine(this, { apps }, { launchApp(it) })

        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale("uz")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                ttsReady = r >= TextToSpeech.LANG_AVAILABLE
            }
        }

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(pkgReceiver, f, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(pkgReceiver, f)
        }

        loadApps()
        say("Salom! Men Jarvisman. “yordam” deb yozing yoki mikrofonni bosing.", speak = false)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // Home tugmasi bosilganda — ilovalar paneli joyiga qaytadi
        if (intent != null && intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            hideKeyboard()
            input.clearFocus()
            if (maxTop > 0f) snapTo(collapsedTop)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (expanded) snapTo(collapsedTop)
        // Launcherda "orqaga" hech narsa yopmaydi
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(pkgReceiver) } catch (_: Exception) {}
        tts?.stop()
        tts?.shutdown()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        orb.mode = 0
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK) {
            val list = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val said = list?.firstOrNull()
            if (!said.isNullOrBlank()) submit(said)
        }
    }

    // ---------------------------------------------------------------- UI

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Int): Float = v * resources.displayMetrics.density

    private fun buildUi() {
        root = FrameLayout(this)

        // ---- Yuqori qism: Jarvis paneli
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xE6020A12.toInt(), 0xB3051826.toInt())
            )
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(300), Gravity.TOP
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "J . A . R . V . I . S"
            setTextColor(0xFF00E5FF.toInt())
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.15f
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextClock(this).apply {
            format24Hour = "HH:mm"
            format12Hour = "HH:mm"
            setTextColor(0xCCFFFFFF.toInt())
            textSize = 12f
        })
        panel.addView(header, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        orb = OrbView(this)
        panel.addView(orb, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(104)).apply { topMargin = dp(4) })

        status = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(0xFFE6FBFF.toInt())
            textSize = 14f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        panel.addView(status, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(2)
            bottomMargin = dp(6)
        })

        chat = TextView(this).apply {
            setTextColor(0xCCFFFFFF.toInt())
            textSize = 14f
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        chatScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(chat)
        }
        panel.addView(chatScroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // ---- Yozish / mikrofon qatori
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(4), 0)
            background = GradientDrawable().apply {
                cornerRadius = dpf(26)
                setColor(0x2200E5FF)
                setStroke(dp(1), 0x5500E5FF)
            }
        }
        input = EditText(this).apply {
            background = null
            setTextColor(Color.WHITE)
            setHintTextColor(0x88FFFFFF.toInt())
            hint = "Jarvisga yozing…"
            textSize = 15f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_SEND) {
                    submit(text.toString())
                    true
                } else false
            }
        }
        bar.addView(input, LinearLayout.LayoutParams(0, dp(48), 1f))
        bar.addView(iconButton(R.drawable.ic_mic) { startVoice() }, LinearLayout.LayoutParams(dp(44), dp(44)))
        bar.addView(iconButton(R.drawable.ic_send) { submit(input.text.toString()) }, LinearLayout.LayoutParams(dp(44), dp(44)))
        panel.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(50)))

        // ---- Pastki qism: ilovalar varag'i
        sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                val r = dpf(28)
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                setColor(0xE8081018.toInt())
                setStroke(dp(1), 0x3300E5FF)
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(500), Gravity.TOP
            )
        }

        // Yarim oy tutqichi — pastga tortilsa ilovalar pastga tushadi
        val handleRow = FrameLayout(this)
        handleRow.addView(MoonView(this), FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER))
        handleRow.setOnTouchListener(handleTouch())
        sheet.addView(handleRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))

        grid = GridView(this).apply {
            numColumns = 4
            verticalSpacing = dp(12)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            selector = ColorDrawable(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(8), dp(4), dp(8), dp(8))
            adapter = this@MainActivity.adapter
            setOnItemClickListener { _, _, pos, _ -> launchApp(this@MainActivity.adapter.items[pos]) }
            setOnItemLongClickListener { _, v, pos, _ ->
                showAppMenu(v, this@MainActivity.adapter.items[pos])
                true
            }
        }
        sheet.addView(grid, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        root.addView(panel)
        root.addView(sheet)
        setContentView(root)

        root.setOnApplyWindowInsetsListener { _, ins ->
            @Suppress("DEPRECATION")
            run {
                insetTop = ins.stableInsetTop
                insetBottom = ins.stableInsetBottom
            }
            layoutSheet()
            ins
        }
        root.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val h = bottom - top
            if (h != lastHeight) {
                lastHeight = h
                layoutSheet()
            }
        }
    }

    private fun iconButton(res: Int, onClick: () -> Unit): ImageView =
        ImageView(this).apply {
            setImageResource(res)
            setColorFilter(0xFF00E5FF.toInt())
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { onClick() }
        }

    // ---------------------------------------------------------------- sheet geometry

    private fun layoutSheet() {
        val h = root.height
        if (h <= 0) return
        collapsedTop = maxOf(h * 0.38f, (insetTop + dp(300)).toFloat())
        maxTop = maxOf(collapsedTop + dp(120), (h - dp(52) - insetBottom).toFloat())

        (sheet.layoutParams as FrameLayout.LayoutParams).height = (h - collapsedTop).toInt()
        sheet.setPadding(0, 0, 0, insetBottom)
        panel.setPadding(dp(16), insetTop + dp(6), dp(16), dp(8))
        sheet.requestLayout()

        applySheetTop(if (expanded) maxTop else collapsedTop)
    }

    private fun applySheetTop(t: Float) {
        sheetTop = t
        sheet.translationY = t
        val lp = panel.layoutParams
        lp.height = t.toInt()
        panel.layoutParams = lp
    }

    private fun snapTo(target: Float) {
        expanded = target >= maxTop - 1f
        anim?.cancel()
        anim = ValueAnimator.ofFloat(sheetTop, target).apply {
            duration = 240
            interpolator = DecelerateInterpolator()
            addUpdateListener { applySheetTop(it.animatedValue as Float) }
            start()
        }
    }

    private fun handleTouch() = object : View.OnTouchListener {
        private var downY = 0f
        private var startTop = 0f
        private var moved = false
        private var vt: VelocityTracker? = null
        private val slop = ViewConfiguration.get(this@MainActivity).scaledTouchSlop

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    anim?.cancel()
                    downY = e.rawY
                    startTop = sheetTop
                    moved = false
                    vt = VelocityTracker.obtain().also { it.addMovement(e) }
                    hideKeyboard()
                }
                MotionEvent.ACTION_MOVE -> {
                    vt?.addMovement(e)
                    val dy = e.rawY - downY
                    if (abs(dy) > slop) moved = true
                    if (moved) applySheetTop((startTop + dy).coerceIn(collapsedTop, maxTop))
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    vt?.addMovement(e)
                    vt?.computeCurrentVelocity(1000)
                    val vy = vt?.yVelocity ?: 0f
                    vt?.recycle()
                    vt = null
                    if (!moved && e.actionMasked == MotionEvent.ACTION_UP) {
                        snapTo(if (expanded) collapsedTop else maxTop)
                    } else {
                        val mid = (collapsedTop + maxTop) / 2f
                        val target = when {
                            vy > 900f -> maxTop
                            vy < -900f -> collapsedTop
                            sheetTop > mid -> maxTop
                            else -> collapsedTop
                        }
                        snapTo(target)
                    }
                }
            }
            return true
        }
    }

    // ---------------------------------------------------------------- apps

    private fun loadApps() {
        thread {
            val pm = packageManager
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val list = pm.queryIntentActivities(main, 0)
                .filter { it.activityInfo.packageName != packageName }
                .map {
                    AppEntry(
                        it.loadLabel(pm).toString(),
                        it.activityInfo.packageName,
                        it.activityInfo.name,
                        it.loadIcon(pm)
                    )
                }
                .sortedBy { it.label.lowercase(Locale.getDefault()) }
            runOnUiThread {
                apps = list
                adapter.items = list
                adapter.notifyDataSetChanged()
            }
        }
    }

    private fun launchApp(app: AppEntry) {
        try {
            val i = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(app.pkg, app.cls)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            startActivity(i)
        } catch (e: Exception) {
            say("“${app.label}” ni ochib bo‘lmadi.", speak = false)
        }
    }

    private fun showAppMenu(anchor: View, app: AppEntry) {
        val m = PopupMenu(this, anchor)
        m.menu.add(0, 1, 0, "Ilova haqida")
        m.menu.add(0, 2, 1, "O‘chirish")
        m.setOnMenuItemClickListener {
            try {
                when (it.itemId) {
                    1 -> startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))
                    )
                    2 -> startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}")))
                }
            } catch (_: Exception) {
            }
            true
        }
        m.show()
    }

    private inner class AppAdapter : BaseAdapter() {
        var items: List<AppEntry> = emptyList()

        private inner class Holder(val icon: ImageView, val label: TextView)

        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v: View
            val h: Holder
            if (convertView == null) {
                val col = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(dp(2), dp(4), dp(2), dp(4))
                }
                val ic = ImageView(this@MainActivity)
                col.addView(ic, LinearLayout.LayoutParams(dp(52), dp(52)))
                val tv = TextView(this@MainActivity).apply {
                    setTextColor(Color.WHITE)
                    textSize = 11.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                }
                col.addView(tv, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(4)
                })
                h = Holder(ic, tv)
                col.tag = h
                v = col
            } else {
                v = convertView
                @Suppress("UNCHECKED_CAST")
                h = v.tag as Holder
            }
            val app = items[position]
            h.icon.setImageDrawable(app.icon)
            h.label.text = app.label
            return v
        }
    }

    // ---------------------------------------------------------------- Jarvis

    private fun submit(t: String) {
        val q = t.trim()
        if (q.isEmpty()) return
        input.setText("")
        hideKeyboard()
        appendChat("Siz: ", 0xFF8EE7FF.toInt(), q)
        orb.mode = 2
        ui.postDelayed({
            val reply = try {
                engine.handle(q)
            } catch (e: Exception) {
                "Xatolik: ${e.message}"
            }
            orb.mode = 0
            say(reply, speak = true)
        }, 350)
    }

    private fun say(text: String, speak: Boolean) {
        status.text = text
        appendChat("Jarvis: ", 0xFF00E5FF.toInt(), text)
        if (speak && ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
        }
    }

    private fun appendChat(label: String, color: Int, text: String) {
        val sb = SpannableStringBuilder()
        sb.append(label)
        sb.setSpan(ForegroundColorSpan(color), 0, label.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(text).append("\n")
        chat.append(sb)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun startVoice() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Gapiring…")
        }
        try {
            orb.mode = 1
            @Suppress("DEPRECATION")
            startActivityForResult(i, REQ_VOICE)
        } catch (e: ActivityNotFoundException) {
            orb.mode = 0
            say("Ovozli kiritish topilmadi (Google ilovasini o‘rnating).", speak = false)
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(input.windowToken, 0)
    }

    companion object {
        private const val REQ_VOICE = 77
    }
}
