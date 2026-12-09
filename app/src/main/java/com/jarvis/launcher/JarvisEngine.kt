package com.jarvis.launcher

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.Settings
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Jarvis "miyasi". Hozircha qoidalarga asoslangan (offline) — o'zbek, rus va ingliz so'zlarini tushunadi.
 * Keyinchalik handle() ichiga AI (masalan Claude API) ulash mumkin.
 */
class JarvisEngine(
    private val ctx: Context,
    private val apps: () -> List<AppEntry>,
    private val launch: (AppEntry) -> Unit
) {
    private var torchOn = false

    private val openWords = setOf(
        "och", "ochish", "oching", "ochib", "ishga", "tushir", "tushiring",
        "open", "launch", "start", "run",
        "открой", "открыть", "запусти", "запустить"
    )
    private val filler = setOf(
        "jarvis", "javis", "жарвис", "ilova", "ilovani", "ilovasini", "app", "ni", "ga",
        "menga", "iltimos", "please", "приложение", "мне", "пожалуйста", "dasturni", "dastur"
    )

    private fun norm(s: String): String =
        s.lowercase(Locale.ROOT)
            .replace(Regex("[ʻʼ’‘`´']"), "")
            .replace(Regex("[^\\p{L}\\p{N}+ ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun handle(raw: String): String {
        val text = norm(raw)
        val tokens = text.split(" ").filter { it.isNotEmpty() && it !in filler }

        fun has(vararg w: String) = tokens.any { it in w }

        // 1) Fonar
        if (has("fonar", "fonarik", "chiroq", "flashlight", "torch", "фонарик", "фонарь")) {
            return torch(tokens)
        }

        // 2) Tizim sozlamalari
        if (has("wifi", "вайфай") || (has("wi") && has("fi"))) {
            return openSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi sozlamalari ochilmoqda.")
        }
        if (has("bluetooth", "blyutuz", "блютуз")) {
            return openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth sozlamalari ochilmoqda.")
        }
        if (has("sozlamalar", "sozlama", "settings", "настройки")) {
            return openSettings(Settings.ACTION_SETTINGS, "Sozlamalar ochilmoqda.")
        }

        // 3) Internetdan qidirish
        val searchWords = setOf("qidir", "qidirish", "izla", "izlash", "google", "search", "найди", "поиск")
        if (tokens.isNotEmpty() && tokens[0] in searchWords) {
            val q = tokens.drop(1).joinToString(" ")
            if (q.isBlank()) return "Nimani qidiray?"
            return try {
                val url = "https://www.google.com/search?q=" + URLEncoder.encode(q, "UTF-8")
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "Qidirilmoqda: $q"
            } catch (e: Exception) {
                "Brauzer topilmadi."
            }
        }

        // 4) Qo'ng'iroq
        if (has("qongiroq", "call", "позвони", "telefon", "tel")) {
            val num = Regex("\\+?[0-9][0-9 \\-]{5,}[0-9]").find(raw)?.value?.replace(Regex("[ \\-]"), "")
            return try {
                val uri = if (num != null) Uri.parse("tel:$num") else Uri.parse("tel:")
                ctx.startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                if (num != null) "Raqam terildi: $num" else "Telefon ochilmoqda."
            } catch (e: Exception) {
                "Telefon ilovasini ochib bo‘lmadi."
            }
        }

        // 5) Ilovani ochish ("telegram och", "open youtube")
        if (tokens.any { it in openWords }) {
            val name = tokens.filter { it !in openWords }.joinToString(" ")
            if (name.isBlank()) return "Qaysi ilovani ochay?"
            val app = findApp(name) ?: return "“$name” nomli ilova topilmadi."
            launch(app)
            return "Ochilmoqda: ${app.label}"
        }

        // 6) Oddiy savollar
        if (has("soat", "soati", "vaqt", "time", "время", "час")) {
            return "Hozir soat " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) + "."
        }
        if (has("sana", "bugun", "date", "today", "дата", "число")) {
            val loc = Locale("uz")
            return "Bugun " + SimpleDateFormat("d MMMM yyyy, EEEE", loc).format(Date()) + "."
        }
        if (has("batareya", "zaryad", "battery", "батарея", "заряд")) {
            return battery()
        }
        if (tokens.isEmpty()) return "Ha, eshitaman."
        if (has("salom", "assalomu", "alaykum", "hello", "hi", "hey", "привет", "здравствуйте")) {
            return "Salom! Men Jarvisman. Sizga qanday yordam bera olaman?"
        }
        if (has("yordam", "help", "помощь", "nimalar")) {
            return "Men quyidagilarni qila olaman:\n" +
                "• “telegram och” — ilovani ochish\n" +
                "• “soat nechi”, “bugun sana”\n" +
                "• “batareya” — zaryad darajasi\n" +
                "• “fonar yoq / o‘chir”\n" +
                "• “wifi”, “bluetooth”, “sozlamalar”\n" +
                "• “qidir <so‘z>” — Google'dan izlash\n" +
                "• “qo‘ng‘iroq +998901234567”"
        }

        // 7) Faqat ilova nomi yozilgan bo'lsa — ochamiz
        val direct = findApp(tokens.joinToString(" "))
        if (direct != null) {
            launch(direct)
            return "Ochilmoqda: ${direct.label}"
        }

        return "Tushunmadim. “yordam” deb yozing — nimalar qila olishimni aytaman."
    }

    private fun findApp(q: String): AppEntry? {
        if (q.isBlank()) return null
        val list = apps()
        list.firstOrNull { norm(it.label) == q }?.let { return it }
        list.firstOrNull { norm(it.label).startsWith(q) }?.let { return it }
        list.firstOrNull { norm(it.label).contains(q) }?.let { return it }
        return list.firstOrNull {
            val l = norm(it.label)
            l.length >= 3 && q.contains(l)
        }
    }

    private fun openSettings(action: String, msg: String): String {
        return try {
            ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            msg
        } catch (e: Exception) {
            "Sozlamalarni ochib bo‘lmadi."
        }
    }

    private fun battery(): String {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lvl = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val st = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        if (lvl < 0 || scale <= 0) return "Batareya ma’lumotini olib bo‘lmadi."
        val pct = lvl * 100 / scale
        val charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        return "Batareya: $pct%" + if (charging) " (zaryadlanmoqda)." else "."
    }

    private fun torch(tokens: List<String>): String {
        val offWords = setOf("ochir", "ochirish", "ochiring", "off", "выкл", "выключи")
        val onWords = setOf("yoq", "yoqish", "yoqing", "on", "вкл", "включи")
        val on = when {
            tokens.any { it in offWords } -> false
            tokens.any { it in onWords } -> true
            else -> !torchOn
        }
        return try {
            val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "Bu qurilmada fonar topilmadi."
            cm.setTorchMode(id, on)
            torchOn = on
            if (on) "Fonar yoqildi." else "Fonar o‘chirildi."
        } catch (e: Exception) {
            "Fonarni boshqarib bo‘lmadi."
        }
    }
}
