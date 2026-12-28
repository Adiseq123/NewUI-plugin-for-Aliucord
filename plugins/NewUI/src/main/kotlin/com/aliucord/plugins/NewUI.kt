package com.aliucord.plugins

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Resources
import android.content.res.TypedArray
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.aliucord.Logger
import com.aliucord.Utils
import com.aliucord.api.SettingsAPI
import com.aliucord.fragments.SettingsPage
import com.discord.views.CheckedSetting
import android.widget.SeekBar
import com.aliucord.annotations.AliucordPlugin
import com.aliucord.entities.Plugin
import com.aliucord.patcher.after
import com.discord.app.AppFragment
import com.discord.utilities.color.ColorCompat
import com.discord.widgets.channels.list.WidgetChannelsList
import com.discord.widgets.guilds.list.WidgetGuildsList
import com.discord.widgets.home.WidgetHome
import com.discord.widgets.tabs.WidgetTabsHost
import com.facebook.drawee.view.SimpleDraweeView
import de.robv.android.xposed.XC_MethodHook
import java.lang.reflect.Modifier
import java.util.Locale

@AliucordPlugin
class NewUI : Plugin() {

    private val DEBUG = false
    init {
        settingsTab = SettingsTab(NewUISettings::class.java, SettingsTab.Type.PAGE).withArgs(settings)
    }

    private val AMOLED: Boolean get() = settings.getBool("amoled", true)
    private val EFFECTS: Boolean get() = settings.getBool("effects", true)

    private fun curve(radiusDp: Int): Float = dp(radiusDp) * settings.getInt("curve", 100) / 100f
    private val USER_CARD = true
    private val ACTIVE_BOXES = true

    private val log = Logger("NewUI")

    private val BLACK: Int get() = Color.parseColor(if (AMOLED) "#000000" else "#202225")
    private val SURFACE: Int get() = Color.parseColor(if (AMOLED) "#0A0A0C" else "#292B2F")
    private val PANEL_BG: Int get() = Color.parseColor(if (AMOLED) "#000000" else "#2F3136")
    private val BORDER = Color.parseColor("#2A2A2F")
    private val BLURPLE = Color.parseColor("#5865F2")
    private val GRAY = Color.parseColor("#949BA4")
    private val HEADER_TAG = "newui_header"
    private val CARD_TAG = "newui_user_card"

    private class CardViews(
        val shield: FrameLayout,
        val avatar: SimpleDraweeView,
        val name: TextView,
        val sub: TextView,
        val card: LinearLayout,
        val tag: LinearLayout,
        val tagBadge: SimpleDraweeView,
        val tagText: TextView,
        val frame: FrameLayout
    )

    private class MeData(
        val name: String,
        val sub: String,
        val avatarUrl: String,
        val id: Long?,
        val tagText: String?,
        val tagUrl: String?
    )

    private class ActiveFriend(
        val name: String,
        val avatar: Bitmap?,
        val status: String,
        val activity: String?,
        val kind: String,
        val seen: Long,
        val position: Int
    )

    private var cardViews: CardViews? = null
    private var cardRoot: View? = null
    private var overlayHost: ViewGroup? = null
    private var overlayListener: ViewTreeObserver.OnGlobalLayoutListener? = null
    private var tabBar: View? = null
    private var guildListRef: RecyclerView? = null
    private var lastRefresh = 0L
    private var lastAvatarUrl = ""
    private var lastTagUrl = ""
    private var lastColorsKey = "?"

    private var effectOverlay: View? = null
    private var peEffect: Any? = null
    private var peColors: IntArray? = null
    private var peLoading = false
    private var peLastRequest = 0L
    private var activeRow: LinearLayout? = null
    private var activeScroll: HorizontalScrollView? = null
    private var activeSig = ""
    private var lastActive = 0L
    private var activeEmpty = 0
    private val reported = HashSet<String>()

    private fun dp(v: Int) = (v * Resources.getSystem().displayMetrics.density).toInt()

    private fun sdp(v: Int): Int =
        (dp(v) * maxOf(1f, Resources.getSystem().configuration.fontScale)).toInt()
    private fun id(name: String) = Utils.getResId(name, "id")

    private val errorLog = StringBuilder()

    private val recordedKeys = HashSet<String>()

    private fun record(tag: String, e: Throwable?) {

        if (!recordedKeys.add(tag + "|" + (e?.javaClass?.name ?: "") + "|" + (e?.message ?: ""))) return
        if (errorLog.length > 20000) return
        try {
            log.error(tag, e)
        } catch (x: Throwable) {

        }
        errorLog.append("[").append(tag).append("] ")
        if (e != null) {
            errorLog.append(e.javaClass.name).append(": ").append(e.message ?: "").append("\n")
            for (frame in e.stackTrace.take(6)) errorLog.append("    at ").append(frame.toString()).append("\n")
        } else {
            errorLog.append("(brak wyjatku)\n")
        }
        copyErrors()
    }

    private fun recordInfo(tag: String, text: String) {
        errorLog.append("[").append(tag).append("] ").append(text).append("\n")
        copyErrors()
    }

    private fun copyErrors() {
        if (!DEBUG) return
        try {
            Utils.setClipboard("NewUI", errorLog.toString())
        } catch (x: Throwable) {

        }
    }

    private fun reportOnce(tag: String, e: Throwable) {
        record(tag, e)
        if (DEBUG && reported.add(tag)) {
            Utils.showToast("NewUI $tag: " + e.javaClass.simpleName + " (skopiowano do schowka)")
        }
    }

    private fun card(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = curve(radiusDp)
        setStroke(dp(1), BORDER)
    }

    private class PanelDrawable(
        private val radius: Float,
        private val strokeW: Float,
        fill: Int,
        stroke: Int
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fill
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stroke
            style = Paint.Style.STROKE
            strokeWidth = strokeW
        }

        override fun draw(canvas: Canvas) {
            val l = bounds.left.toFloat()
            val t = bounds.top.toFloat()
            val r = bounds.right.toFloat()
            val b = bounds.bottom.toFloat()
            val rad = radius

            val fillPath = Path().apply {
                moveTo(l, b)
                lineTo(l, t + rad)
                arcTo(RectF(l, t, l + 2 * rad, t + 2 * rad), 180f, 90f, false)
                lineTo(r, t)
                lineTo(r, b)
                close()
            }
            canvas.drawPath(fillPath, fillPaint)

            val half = strokeW / 2f
            val rr = rad - half
            val strokePath = Path().apply {
                moveTo(l + half, b)
                lineTo(l + half, t + rad)
                arcTo(RectF(l + half, t + half, l + half + 2 * rr, t + half + 2 * rr), 180f, 90f, false)
                lineTo(r, t + half)
            }
            canvas.drawPath(strokePath, strokePaint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}

        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }

    private class BellDrawable(tint: Int) : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint
            style = Paint.Style.FILL
        }

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            val ox = bounds.left.toFloat()
            val oy = bounds.top.toFloat()
            fun x(v: Float) = ox + v * w
            fun y(v: Float) = oy + v * h

            val body = Path().apply {
                moveTo(x(0.20f), y(0.76f))
                lineTo(x(0.27f), y(0.66f))
                lineTo(x(0.27f), y(0.38f))
                arcTo(RectF(x(0.27f), y(0.14f), x(0.73f), y(0.62f)), 180f, 180f, false)
                lineTo(x(0.73f), y(0.66f))
                lineTo(x(0.80f), y(0.76f))
                close()
            }
            canvas.drawPath(body, p)
            canvas.drawCircle(x(0.5f), y(0.87f), w * 0.07f, p)
            canvas.drawCircle(x(0.5f), y(0.13f), w * 0.05f, p)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}

        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class ChevronDrawable(tint: Int) : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            p.strokeWidth = w * 0.14f
            val path = Path().apply {
                moveTo(bounds.left + w * 0.22f, bounds.top + h * 0.38f)
                lineTo(bounds.left + w * 0.50f, bounds.top + h * 0.66f)
                lineTo(bounds.left + w * 0.78f, bounds.top + h * 0.38f)
            }
            canvas.drawPath(path, p)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}

        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private fun circleClip(view: View) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setOval(0, 0, v.width, v.height)
            }
        }
        view.clipToOutline = true
    }

    private fun amoled(c: Int): Int {
        if (Color.alpha(c) < 255) return c
        val r = Color.red(c)
        val g = Color.green(c)
        val b = Color.blue(c)
        val mx = maxOf(r, g, b)
        val mn = minOf(r, g, b)
        if (mx > 0x50 || mx - mn > 0x28) return c
        return if (mx < 0x3c) BLACK else SURFACE
    }

    private fun mapCsl(csl: ColorStateList): ColorStateList {
        val def = csl.defaultColor
        if (!csl.isStateful) {
            val m = amoled(def)
            return if (m == def) csl else ColorStateList.valueOf(m)
        }
        val states = arrayOf(
            intArrayOf(android.R.attr.state_pressed),
            intArrayOf(-android.R.attr.state_enabled),
            intArrayOf(android.R.attr.state_selected),
            intArrayOf(android.R.attr.state_checked),
            intArrayOf()
        )
        var changed = false
        val colors = IntArray(states.size) { i ->
            val o = csl.getColorForState(states[i], def)
            val m = amoled(o)
            if (m != o) changed = true
            m
        }
        return if (changed) ColorStateList(states, colors) else csl
    }

    private fun hookResult(cls: Class<*>, name: String, map: (Any?) -> Any?, vararg params: Class<*>) {
        try {
            patcher.patch(cls, name, arrayOf<Class<*>>(*params), object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        val r = param.result
                        val m = map(r)
                        if (m != r) param.result = m
                    } catch (e: Throwable) {

                    }
                }
            })
        } catch (e: Throwable) {
            record("hook " + cls.simpleName + "." + name, e)
        }
    }

    private fun typedValueHook() = object : XC_MethodHook() {
        override fun afterHookedMethod(param: MethodHookParam) {
            try {
                if (param.method.name == "resolveAttribute" && param.result != true) return
                val tv = param.args[1] as? TypedValue ?: return
                if (tv.type in 0x1c..0x1f) tv.data = amoled(tv.data)
            } catch (e: Throwable) {

            }
        }
    }

    private fun installAmoled() {
        val intMap: (Any?) -> Any? = { r -> if (r is Int) amoled(r) else r }
        val cslMap: (Any?) -> Any? = { r -> if (r is ColorStateList) mapCsl(r) else r }
        val drawMap: (Any?) -> Any? = { r ->
            if (r is ColorDrawable) {
                val c = r.color
                val m = amoled(c)
                if (m != c) ColorDrawable(m) else r
            } else r
        }

        hookResult(ColorCompat::class.java, "getThemedColor", intMap, Context::class.java, Int::class.java)
        hookResult(ColorCompat::class.java, "getColor", intMap, Context::class.java, Int::class.java)

        hookResult(TypedArray::class.java, "getColor", intMap, Int::class.java, Int::class.java)
        hookResult(TypedArray::class.java, "getColorStateList", cslMap, Int::class.java)
        hookResult(TypedArray::class.java, "getDrawable", drawMap, Int::class.java)
        hookResult(Resources::class.java, "getColor", intMap, Int::class.java, Resources.Theme::class.java)
        hookResult(Resources::class.java, "getColorStateList", cslMap, Int::class.java, Resources.Theme::class.java)
        hookResult(Resources::class.java, "getDrawable", drawMap, Int::class.java, Resources.Theme::class.java)

        val tvParams = arrayOf<Class<*>>(Int::class.java, TypedValue::class.java, Boolean::class.java)
        try {
            patcher.patch(Resources.Theme::class.java, "resolveAttribute", tvParams, typedValueHook())
        } catch (e: Throwable) {
            record("hook resolveAttribute", e)
        }
        try {
            patcher.patch("android.content.res.ResourcesImpl", "getValue", tvParams, typedValueHook())
        } catch (e: Throwable) {
            record("hook ResourcesImpl.getValue", e)
        }
    }

    private fun systemBars(fragment: Fragment) {
        try {
            fragment.requireActivity().window.apply {
                statusBarColor = BLACK
                navigationBarColor = BLACK
                setBackgroundDrawable(ColorDrawable(BLACK))
            }
        } catch (e: Throwable) {
            record("system bars", e)
        }
    }

    private fun streamStore(match: (Class<*>) -> Boolean): Any? {
        val ss = Class.forName("com.discord.stores.StoreStream")
        for (m in ss.methods) {
            if (m.parameterCount != 0 || !Modifier.isStatic(m.modifiers) || !match(m.returnType)) continue
            try {
                m.invoke(null)?.let { return it }
            } catch (e: Throwable) {

            }
        }
        try {
            val comp = ss.getField("Companion").get(null)
            if (comp != null) {
                for (m in comp.javaClass.methods) {
                    if (m.parameterCount != 0 || !match(m.returnType)) continue
                    try {
                        m.invoke(comp)?.let { return it }
                    } catch (e: Throwable) {

                    }
                }
            }
        } catch (e: Throwable) {

        }
        return null
    }

    private fun findMap(store: Any, check: (Any) -> Boolean): Map<*, *>? {
        for (m in store.javaClass.methods) {
            if (m.parameterCount != 0 || !Map::class.java.isAssignableFrom(m.returnType)) continue
            try {
                val r = m.invoke(store) as? Map<*, *> ?: continue
                val first = r.values.firstOrNull() ?: continue
                if (check(first)) return r
            } catch (e: Throwable) {

            }
        }
        return null
    }

    private fun callStr(obj: Any, name: String): String? = try {
        obj.javaClass.getMethod(name).invoke(obj) as? String
    } catch (e: Throwable) {
        null
    }

    private fun callLong(obj: Any, name: String): Long? = try {
        (obj.javaClass.getMethod(name).invoke(obj) as? Number)?.toLong()
    } catch (e: Throwable) {
        null
    }

    private fun blank(s: CharSequence?): Boolean {
        if (s == null) return true
        for (i in 0 until s.length) {
            if (!Character.isWhitespace(s[i])) return false
        }
        return true
    }

    private fun starts(s: String, p: String): Boolean = s.length >= p.length && s.substring(0, p.length) == p

    private fun avatarUrl(userId: Long?, hash: String?): String {
        if (userId == null) return ""
        return if (hash != null && !blank(hash)) {
            "https://cdn.discordapp.com/avatars/$userId/$hash.png?size=128"
        } else {
            "https://cdn.discordapp.com/embed/avatars/${(userId shr 22) % 6}.png"
        }
    }

    private fun prop(obj: Any, name: String): Any? {
        val cap = Character.toUpperCase(name[0]).toString() + name.substring(1)
        for (g in arrayOf("get$cap", "is$cap")) {
            try {
                return obj.javaClass.getMethod(g).invoke(obj)
            } catch (e: Throwable) {

            }
        }
        var c: Class<*>? = obj.javaClass
        while (c != null) {
            try {
                val f = c.getDeclaredField(name)
                f.isAccessible = true
                return f.get(obj)
            } catch (e: Throwable) {

            }
            c = c.superclass
        }
        return null
    }

    private fun primaryGuildOf(user: Any): Any? {
        var c: Class<*>? = user.javaClass
        while (c != null) {
            for (f in c.declaredFields) {
                if (f.type.name.endsWith("PrimaryGuild")) {
                    try {
                        f.isAccessible = true
                        return f.get(user)
                    } catch (e: Throwable) {

                    }
                }
            }
            c = c.superclass
        }
        return null
    }

    private fun myThemeColors(myId: Long): IntArray? {
        val store = streamStore { it.simpleName.contains("UserProfile") } ?: return null
        for (m in store.javaClass.methods) {
            if (m.parameterCount != 1 || m.parameterTypes[0] != Long::class.javaPrimitiveType) continue
            if (!m.returnType.name.endsWith("UserProfile")) continue
            val up = (try {
                m.invoke(store, myId)
            } catch (e: Throwable) {
                null
            }) ?: continue
            val data = prop(up, "userProfile") ?: continue
            val colors = prop(data, "themeColors") as? IntArray ?: continue
            if (colors.size >= 2) return colors
        }
        return null
    }

    private class FxLayer(
        val src: String,
        val start: Long,
        val loop: Boolean,
        val loopDelay: Long,
        val x: Int,
        val y: Int,
        val z: Int
    )

    private class FxProfile(val layers: List<FxLayer>, val colors: IntArray?, val sku: String)

    private var fxSku = ""

    private fun peMaybeRequest(myId: Long) {
        val now = System.currentTimeMillis()
        val interval = if (peColors == null && peEffect == null) 30000L else 300000L
        if (peLoading || now - peLastRequest < interval) return
        peLastRequest = now
        peLoading = true
        val main = Handler(Looper.getMainLooper())
        Thread {
            var result: FxProfile? = null
            var error: Throwable? = null
            try {
                result = fetchFx(myId)
            } catch (e: Throwable) {
                error = e
            }
            main.post {
                peLoading = false
                val failed = error
                if (failed != null) reportOnce("efekty-pobieranie", failed)
                val profile = result
                if (profile != null) applyFx(profile)
            }
        }.start()
    }

    private fun getJson(route: String): org.json.JSONObject {
        val response = com.aliucord.Http.Request.newDiscordRNRequest(route).execute()
        if (!response.ok()) throw IllegalStateException("HTTP " + response.statusCode + " " + route)
        return org.json.JSONObject(response.text())
    }

    private fun fetchFx(myId: Long): FxProfile {
        val json = getJson("/users/$myId/profile")
        val userProfile = json.optJSONObject("user_profile")

        var colors: IntArray? = null
        val theme = userProfile?.optJSONArray("theme_colors")
        if (theme != null && theme.length() >= 2) colors = intArrayOf(theme.optInt(0), theme.optInt(1))

        val effectRef = userProfile?.optJSONObject("profile_effect")
        val sku = effectRef?.optString("sku_id", "") ?: ""
        if (sku.length == 0) return FxProfile(ArrayList(), colors, "")

        val product = getJson("/collectibles-products/$sku")
        val layers = ArrayList<FxLayer>()
        collectLayers(product, sku, layers, 0)
        val sorted = ArrayList(layers)
        java.util.Collections.sort(sorted) { a, b -> a.z - b.z }
        return FxProfile(sorted, colors, sku)
    }

    private fun collectLayers(node: org.json.JSONObject, sku: String, out: ArrayList<FxLayer>, depth: Int) {
        if (depth > 4 || out.size > 0) return
        val effects = node.optJSONArray("effects")
        val nodeSku = node.optString("sku_id", "")
        if (effects != null && (nodeSku.length == 0 || nodeSku == sku)) {
            for (i in 0 until effects.length()) {
                val e = effects.optJSONObject(i) ?: continue
                var src = e.optString("src", "")
                val random = e.optJSONArray("randomizedSources") ?: e.optJSONArray("randomized_sources")
                if (random != null && random.length() > 0) {
                    val pick = random.optJSONObject((System.currentTimeMillis() % random.length()).toInt())
                    if (pick != null) src = pick.optString("src", src)
                }
                if (src.length == 0) continue
                val pos = e.optJSONObject("position")
                val delay = if (e.has("loopDelay")) e.optLong("loopDelay") else e.optLong("loop_delay")
                val z = if (e.has("zIndex")) e.optInt("zIndex") else e.optInt("z_index")
                out.add(
                    FxLayer(
                        src, e.optLong("start"), e.optBoolean("loop"), delay,
                        pos?.optInt("x") ?: 0, pos?.optInt("y") ?: 0, z
                    )
                )
            }
        }
        for (key in arrayOf("items", "variants", "bundled_products")) {
            val children = node.optJSONArray(key) ?: continue
            for (i in 0 until children.length()) {
                collectLayers(children.optJSONObject(i) ?: continue, sku, out, depth + 1)
            }
        }
    }

    private fun applyFx(profile: FxProfile) {
        try {
            peColors = profile.colors
            if (profile.sku != fxSku) {
                disposeEffect()
                fxSku = profile.sku
            }
            peEffect = if (profile.layers.size > 0) profile.layers else null
            val cv = cardViews ?: return
            if (!EFFECTS) return
            applyCardGradient(cv, peColors)
            attachEffect(cv, peEffect)
            if (reported.add("efekty-info")) {
                recordInfo("efekty", "sku=" + profile.sku + " warstwy=" + profile.layers.size + " kolory=" + (peColors != null))
            }
        } catch (e: Throwable) {
            reportOnce("efekty-profilu", e)
        }
    }

    private fun attachEffect(cv: CardViews, effect: Any?) {
        if (effectOverlay != null || effect == null) return
        @Suppress("UNCHECKED_CAST")
        val layers = effect as List<FxLayer>
        val view = FxView(cv.frame.context, layers) { e -> record("efekty-odtwarzanie", e) }
        cv.frame.addView(
            view,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        effectOverlay = view
    }

    private fun disposeEffect() {
        val view = effectOverlay ?: return
        effectOverlay = null
        (view as? FxView)?.stop()
        (view.parent as? ViewGroup)?.removeView(view)
    }

    private class ApngFrame(
        val x: Int,
        val y: Int,
        val w: Int,
        val h: Int,
        val delay: Long,
        val dispose: Int,
        val blend: Int,
        val data: java.io.ByteArrayOutputStream
    )

    private class Apng(val width: Int, val height: Int, val header: ByteArray, val extra: ByteArray, val frames: List<ApngFrame>) {
        var duration = 0L

        fun decode(frame: ApngFrame): Bitmap? {
            val png = java.io.ByteArrayOutputStream()
            png.write(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10))
            val ihdr = header.clone()
            putInt(ihdr, 0, frame.w)
            putInt(ihdr, 4, frame.h)
            chunk(png, "IHDR", ihdr)
            png.write(extra)
            chunk(png, "IDAT", frame.data.toByteArray())
            chunk(png, "IEND", ByteArray(0))
            val bytes = png.toByteArray()
            return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }

        private fun putInt(a: ByteArray, at: Int, v: Int) {
            a[at] = (v ushr 24).toByte()
            a[at + 1] = (v ushr 16).toByte()
            a[at + 2] = (v ushr 8).toByte()
            a[at + 3] = v.toByte()
        }

        private fun chunk(out: java.io.ByteArrayOutputStream, type: String, body: ByteArray) {
            val head = ByteArray(8)
            putInt(head, 0, body.size)
            for (i in 0..3) head[4 + i] = type[i].toInt().toByte()
            val crc = java.util.zip.CRC32()
            crc.update(head, 4, 4)
            crc.update(body)
            val tail = ByteArray(4)
            putInt(tail, 0, crc.value.toInt())
            out.write(head)
            out.write(body)
            out.write(tail)
        }

        companion object {
            fun parse(bytes: ByteArray): Apng {
                val input = java.io.DataInputStream(java.io.ByteArrayInputStream(bytes))
                input.readLong()
                var header = ByteArray(13)
                var width = 0
                var height = 0
                val extra = java.io.ByteArrayOutputStream()
                val frames = ArrayList<ApngFrame>()
                var current: ApngFrame? = null
                var animated = false
                while (input.available() >= 12) {
                    val length = input.readInt()
                    val typeBytes = ByteArray(4)
                    input.readFully(typeBytes)
                    val type = String(typeBytes, java.nio.charset.Charset.forName("US-ASCII"))
                    val body = ByteArray(length)
                    input.readFully(body)
                    input.readInt()
                    val data = java.io.DataInputStream(java.io.ByteArrayInputStream(body))
                    if (type == "IHDR") {
                        header = body
                        width = data.readInt()
                        height = data.readInt()
                    } else if (type == "PLTE" || type == "tRNS") {
                        val crc = java.util.zip.CRC32()
                        crc.update(typeBytes)
                        crc.update(body)
                        val out = java.io.DataOutputStream(extra)
                        out.writeInt(length)
                        out.write(typeBytes)
                        out.write(body)
                        out.writeInt(crc.value.toInt())
                    } else if (type == "acTL") {
                        animated = true
                    } else if (type == "fcTL") {
                        data.readInt()
                        val w = data.readInt()
                        val h = data.readInt()
                        val x = data.readInt()
                        val y = data.readInt()
                        val num = data.readUnsignedShort()
                        var den = data.readUnsignedShort()
                        if (den == 0) den = 100
                        val dispose = data.readByte().toInt()
                        val blend = data.readByte().toInt()
                        val delay = maxOf(20L, num * 1000L / den)
                        val frame = ApngFrame(x, y, w, h, delay, dispose, blend, java.io.ByteArrayOutputStream())
                        frames.add(frame)
                        current = frame
                    } else if (type == "IDAT") {
                        if (!animated && current == null) {
                            val frame = ApngFrame(0, 0, width, height, 100L, 0, 0, java.io.ByteArrayOutputStream())
                            frames.add(frame)
                            current = frame
                        }
                        current?.data?.write(body)
                    } else if (type == "fdAT") {
                        current?.data?.write(body, 4, body.size - 4)
                    } else if (type == "IEND") {
                        break
                    }
                }
                val result = Apng(width, height, header, extra.toByteArray(), frames)
                for (f in frames) result.duration += f.delay
                return result
            }
        }
    }

    private class FxState(val layer: FxLayer, val image: Apng) {
        val bitmap: Bitmap = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        private val canvas = Canvas(bitmap)
        private var index = -1
        private var backup: Bitmap? = null
        private val clear = Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        }

        fun seek(time: Long): Boolean {
            var t = time - layer.start
            if (t < 0) return false
            if (layer.loop) {
                t %= maxOf(1L, image.duration + layer.loopDelay)
            } else if (t >= image.duration) {
                return false
            }
            var target = 0
            var sum = 0L
            while (target < image.frames.size - 1 && sum + image.frames[target].delay <= t) {
                sum += image.frames[target].delay
                target++
            }
            if (target < index) {
                bitmap.eraseColor(0)
                index = -1
            }
            while (index < target) {
                if (index >= 0) disposeFrame(image.frames[index])
                index++
                drawFrame(image.frames[index])
            }
            return true
        }

        private fun area(f: ApngFrame) = android.graphics.Rect(f.x, f.y, f.x + f.w, f.y + f.h)

        private fun drawFrame(f: ApngFrame) {
            if (f.dispose == 2) backup = bitmap.copy(Bitmap.Config.ARGB_8888, true)
            val part = image.decode(f) ?: return
            if (f.blend == 0) canvas.drawRect(area(f), clear)
            canvas.drawBitmap(part, f.x.toFloat(), f.y.toFloat(), null)
            part.recycle()
        }

        private fun disposeFrame(f: ApngFrame) {
            if (f.dispose == 1) {
                canvas.drawRect(area(f), clear)
            } else if (f.dispose == 2) {
                val old = backup ?: return
                canvas.drawRect(area(f), clear)
                canvas.drawBitmap(old, area(f), area(f), null)
            }
        }
    }

    private class FxView(
        context: Context,
        private val layers: List<FxLayer>,
        private val onError: (Throwable) -> Unit
    ) : View(context) {
        @Volatile private var running = true
        @Volatile private var shown = false
        private var front: Bitmap? = null
        private var back: Bitmap? = null
        private val lock = Any()
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        init {
            Thread { play() }.start()
        }

        fun stop() {
            running = false
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
                MeasureSpec.getSize(heightMeasureSpec)
            } else {
                0
            }
            setMeasuredDimension(w, h)
        }

        override fun onDraw(canvas: Canvas) {
            synchronized(lock) {
                val bmp = front
                if (bmp != null) canvas.drawBitmap(bmp, 0f, 0f, null)
            }
        }

        private fun load(url: String): Apng {
            val address = java.net.URL(url)
            val host = address.host
            if (address.protocol != "https" || (host != "cdn.discordapp.com" && host != "media.discordapp.net")) {
                throw IllegalStateException("obcy adres efektu: $host")
            }
            val file = java.io.File(context.cacheDir, "newui_fx_" + Integer.toHexString(url.hashCode()))
            if (file.exists()) {
                val bytes = ByteArray(file.length().toInt())
                val input = java.io.DataInputStream(java.io.FileInputStream(file))
                try {
                    input.readFully(bytes)
                } finally {
                    input.close()
                }
                return Apng.parse(bytes)
            }
            val connection = address.openConnection() as java.net.HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            val out = java.io.ByteArrayOutputStream()
            try {
                if (connection.responseCode != 200) throw IllegalStateException("HTTP " + connection.responseCode)
                val input = connection.inputStream
                val buffer = ByteArray(16384)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > 33554432) throw IllegalStateException("za duzy plik efektu")
                }
                input.close()
            } finally {
                connection.disconnect()
            }
            val bytes = out.toByteArray()
            val image = Apng.parse(bytes)
            val stream = java.io.FileOutputStream(file)
            try {
                stream.write(bytes)
            } finally {
                stream.close()
            }
            return image
        }

        private fun play() {
            try {
                val states = ArrayList<FxState>()
                for (layer in layers) states.add(FxState(layer, load(layer.src)))
                var time = 0L
                val dst = android.graphics.RectF()
                while (running) {
                    val w = width
                    val h = height
                    if (!shown || !isShown || w <= 0 || h <= 0) {
                        Thread.sleep(300)
                        continue
                    }
                    val began = System.currentTimeMillis()
                    var target = back
                    if (target == null || target.width != w || target.height != h) {
                        target = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    }
                    target.eraseColor(0)
                    val canvas = Canvas(target)

                    val scale = w / 450f
                    for (state in states) {
                        if (!state.seek(time)) continue
                        val left = state.layer.x * scale
                        val top = state.layer.y * scale
                        dst.set(left, top, left + w, top + w * state.bitmap.height / state.bitmap.width.toFloat())
                        canvas.drawBitmap(state.bitmap, null, dst, paint)
                    }
                    synchronized(lock) {
                        back = front
                        front = target
                    }
                    postInvalidate()
                    Thread.sleep(maxOf(10L, 50L - (System.currentTimeMillis() - began)))
                    time += maxOf(50L, System.currentTimeMillis() - began)
                }
            } catch (e: Throwable) {
                post { onError(e) }
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            shown = true
        }

        override fun onDetachedFromWindow() {
            shown = false
            super.onDetachedFromWindow()
        }
    }

    private fun darken(c: Int, f: Float): Int =
        Color.rgb((Color.red(c) * f).toInt(), (Color.green(c) * f).toInt(), (Color.blue(c) * f).toInt())

    private fun applyCardGradient(cv: CardViews, cols: IntArray?) {
        val key = if (cols == null) "" else cols[0].toString() + "," + cols[1]
        if (key == lastColorsKey) return
        lastColorsKey = key
        cv.card.background = if (cols == null) {
            card(BLACK, 26)
        } else {
            GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(darken(cols[0], 0.55f), darken(cols[1], 0.55f))
            ).apply {
                cornerRadius = curve(26)
                setStroke(dp(1), BORDER)
            }
        }
    }

    private fun meData(): MeData? {
        val users = streamStore { it.name == "com.discord.stores.StoreUser" } ?: return null
        val candidates = users.javaClass.methods
            .filter { it.parameterCount == 0 && it.returnType.name.endsWith("MeUser") }
            .sortedBy { if (it.name == "getMe") 0 else 1 }
        for (m in candidates) {
            try {
                val me = m.invoke(users) ?: continue
                val username = callStr(me, "getUsername") ?: continue
                if (blank(username) || username == "EMPTY_USERNAME") continue
                val global = callStr(me, "getGlobalName")
                val id = callLong(me, "getId")
                val url = avatarUrl(id, callStr(me, "getAvatar"))

                var tagText: String? = null
                var tagUrl: String? = null
                val pg = primaryGuildOf(me)
                if (pg != null) {
                    val enabled = prop(pg, "identityEnabled") as? Boolean
                    val tag = prop(pg, "tag") as? String
                    val gid = (prop(pg, "identityGuildId") as? Number)?.toLong()
                    val badge = prop(pg, "badge") as? String
                    if (enabled == true && tag != null && !blank(tag) && gid != null && badge != null) {
                        tagText = tag
                        tagUrl = "https://cdn.discordapp.com/guild-tag-badges/$gid/$badge.png"
                    }
                }

                return if (global != null && !blank(global)) {
                    MeData(global, username, url, id, tagText, tagUrl)
                } else {
                    MeData(username, "", url, id, tagText, tagUrl)
                }
            } catch (e: Throwable) {
                record("konto", e)
            }
        }
        return null
    }

    private var activeList: RecyclerView? = null
    private val activeMap = LinkedHashMap<String, ActiveFriend>()

    private val ACT_PREFIXES = arrayOf(
        "W grze ", "Słucha ", "Ogląda ", "Streamuje ", "Rywalizuje w ",
        "Playing ", "Listening to ", "Watching ", "Streaming ", "Competing in "
    )
    private val ACT_KINDS = arrayOf(
        "PLAYING", "LISTENING", "WATCHING", "STREAMING", "COMPETING",
        "PLAYING", "LISTENING", "WATCHING", "STREAMING", "COMPETING"
    )

    private fun snapshot(v: View): Bitmap? {
        if (v.width <= 0 || v.height <= 0) return null
        return try {
            val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(bmp))
            bmp
        } catch (e: Throwable) {
            null
        }
    }

    private fun classify(bmp: Bitmap?): String {
        if (bmp == null) return "offline"
        var online = 0
        var idle = 0
        var dnd = 0
        for (ix in 1..3) {
            for (iy in 1..3) {
                val c = bmp.getPixel(bmp.width * ix / 4, bmp.height * iy / 4)
                if (Color.alpha(c) < 40) continue
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                if (g > r + 30 && g > b + 30) online++
                else if (r > 190 && g > 140 && b < 130) idle++
                else if (r > 190 && g < 120 && b < 120) dnd++
            }
        }
        val best = maxOf(online, idle, dnd)
        if (best < 2) return "offline"
        return if (best == online) "online" else if (best == dnd) "dnd" else "idle"
    }

    private fun scanRows(list: RecyclerView) {
        val now = System.currentTimeMillis()
        val avatarId = id("channels_list_item_private_avatar")
        val nameId = id("channels_list_item_private_name")
        val statusId = id("channel_list_item_private_status")
        val descId = id("channels_list_item_private_desc")

        for (i in 0 until list.childCount) {
            val row = list.getChildAt(i)
            val nameV = row.findViewById<View>(nameId) as? TextView ?: continue
            val avatarV = row.findViewById<View>(avatarId) ?: continue
            val statusV = row.findViewById<View>(statusId) ?: continue
            val name = nameV.text.toString()
            if (blank(name)) continue

            val status = classify(snapshot(statusV))
            if (status == "offline") {
                activeMap.remove(name)
                continue
            }

            val desc = (row.findViewById<View>(descId) as? TextView)?.text?.toString() ?: ""
            var activity: String? = null
            var kind = ""
            for (k in 0 until ACT_PREFIXES.size) {
                val pre = ACT_PREFIXES[k]
                if (starts(desc, pre)) {
                    val rest = desc.substring(pre.length)
                    if (!blank(rest)) {
                        activity = rest
                        kind = ACT_KINDS[k]
                    }
                    break
                }
            }
            activeMap[name] = ActiveFriend(name, snapshot(avatarV), status, activity, kind, now, list.getChildAdapterPosition(row))
        }

        val iter = activeMap.entries.iterator()
        while (iter.hasNext()) {
            if (now - iter.next().value.seen > 600000L) iter.remove()
        }
    }

    private fun statusColor(s: String) = when (s) {
        "idle" -> Color.parseColor("#F0B232")
        "dnd" -> Color.parseColor("#F23F43")
        else -> Color.parseColor("#23A55A")
    }

    private fun kindEmoji(kind: String) = when {
        kind.contains("LISTEN") -> "🎧 "
        kind.contains("WATCH") -> "📺 "
        kind.contains("STREAM") -> "📡 "
        kind.contains("COMPET") -> "🏆 "
        else -> "🎮 "
    }

    private fun clickRowByName(list: RecyclerView, name: String): Boolean {
        val nameId = id("channels_list_item_private_name")
        for (i in 0 until list.childCount) {
            val row = list.getChildAt(i)
            val tv = row.findViewById<View>(nameId) as? TextView ?: continue
            if (tv.text.toString() != name) continue
            if (row.performClick()) return true
            if (tv.performClick()) return true
            val av = row.findViewById<View>(id("channels_list_item_private_avatar"))
            if (av != null && av.performClick()) return true
        }
        return false
    }

    private fun openConversation(f: ActiveFriend) {
        try {
            val list = activeList ?: return
            if (clickRowByName(list, f.name)) return

            if (f.position >= 0) {
                list.scrollToPosition(f.position)
                list.post {
                    list.post {
                        try {
                            if (!clickRowByName(list, f.name) && DEBUG) {
                                Utils.showToast("NewUI: nie znaleziono rozmowy " + f.name)
                            }
                        } catch (e: Throwable) {
                            reportOnce("kafelek", e)
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            reportOnce("kafelek", e)
        }
    }

    private fun buildActiveCard(ctx: Context, f: ActiveFriend): View {
        val pl = Locale.getDefault().language == "pl"
        val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = card(SURFACE, 16)
            setPadding(dp(10), dp(8), dp(16), dp(8))
            minimumWidth = dp(150)
            minimumHeight = sdp(64)
            setOnClickListener { openConversation(f) }
        }

        val avatarWrap = FrameLayout(ctx)
        val av = ImageView(ctx).apply {
            setBackgroundColor(Color.parseColor("#1E1F22"))
            scaleType = ImageView.ScaleType.CENTER_CROP
            circleClip(this)
            if (f.avatar != null) setImageBitmap(f.avatar)
        }
        avatarWrap.addView(av, FrameLayout.LayoutParams(dp(42), dp(42)))
        val dot = View(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(statusColor(f.status))
                setStroke(dp(2), SURFACE)
            }
        }
        avatarWrap.addView(dot, FrameLayout.LayoutParams(dp(15), dp(15), Gravity.BOTTOM or Gravity.END))
        box.addView(avatarWrap, LinearLayout.LayoutParams(dp(42), dp(42)))

        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, 0, 0)
        }
        texts.addView(TextView(ctx).apply {
            text = f.name
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = medium
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(150)
        })
        texts.addView(TextView(ctx).apply {
            text = if (f.activity != null) {
                kindEmoji(f.kind) + f.activity
            } else when (f.status) {
                "idle" -> if (pl) "Zaraz wracam" else "Idle"
                "dnd" -> if (pl) "Nie przeszkadzać" else "Do Not Disturb"
                else -> "Online"
            }
            setTextColor(GRAY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(150)
        })
        box.addView(texts, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return box
    }

    private fun refreshActive() {
        val row = activeRow ?: return
        val scroll = activeScroll ?: return
        val list = activeList ?: return
        try {
            scanRows(list)
            val all = ArrayList(activeMap.values)

            val ordered = ArrayList<ActiveFriend>()
            for (f in all) if (f.activity != null) ordered.add(f)
            for (f in all) if (f.activity == null) ordered.add(f)
            val shown = if (ordered.size > 12) ArrayList(ordered.subList(0, 12)) else ordered

            val sig = StringBuilder()
            for (f in shown) {
                val a = f.avatar
                val px = if (a != null && a.width > 0 && a.height > 0) a.getPixel(a.width / 2, a.height / 2) else 0
                sig.append(f.name).append(':').append(f.status).append(':').append(f.activity).append(':').append(px).append('|')
            }
            val signature = sig.toString()
            if (signature == activeSig) return
            activeSig = signature

            row.removeAllViews()
            if (shown.isEmpty()) {
                scroll.visibility = View.GONE
                return
            }
            scroll.visibility = View.VISIBLE
            for (f in shown) {
                row.addView(
                    buildActiveCard(row.context, f),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(8)
                    }
                )
            }
        } catch (e: Throwable) {
            reportOnce("aktywni", e)
        }
    }

    private fun findBottomBar(root: View): View? {
        val resId = id("tabs_host_bottom_navigation_view")
        if (resId != 0) root.findViewById<View>(resId)?.let { return it }
        fun walk(v: View): View? {
            if (v.javaClass.name.contains("BottomNavigation")) return v
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            }
            return null
        }
        return walk(root)
    }

    private fun hasClick(v: View) = v.isClickable || v.hasOnClickListeners()

    private fun describeView(v: View, depth: Int, sb: StringBuilder) {
        for (k in 0 until depth) sb.append("  ")
        val name = try {
            if (v.id != View.NO_ID) v.resources.getResourceEntryName(v.id) else "-"
        } catch (e: Throwable) {
            "?"
        }
        sb.append(v.javaClass.name).append(" id=").append(name)
            .append(" click=").append(hasClick(v)).append(" sel=").append(v.isSelected)
            .append(" ch=").append(if (v is ViewGroup) v.childCount else 0)
        if (v is TextView) sb.append(" text=").append(v.text.toString())
        sb.append("\n")
        if (v is ViewGroup && depth < 7) {
            for (i in 0 until v.childCount) describeView(v.getChildAt(i), depth + 1, sb)
        }
    }

    private fun toggleTab(name: String) {
        try {
            val bar = tabBar ?: throw IllegalStateException("brak paska")
            val target = bar.findViewById<View>(id("tabs_host_bottom_nav_" + name + "_item"))
            val home = bar.findViewById<View>(id("tabs_host_bottom_nav_home_item"))
            if (target == null || home == null) {
                val sb = StringBuilder()
                describeView(bar, 0, sb)
                recordInfo("pasek", sb.toString())
                throw IllegalStateException("nie znaleziono zakladki " + name)
            }
            if (target.isSelected && target !== home) home.performClick() else target.performClick()
        } catch (e: Throwable) {
            reportOnce("zakladki", e)
        }
    }

    private fun refreshCard(bar: View) {
        val cv = cardViews ?: return
        val native = bar.findViewById<View>(id("user_avatar_presence_status"))
        val dot = cv.shield.findViewWithTag<ImageView>("newui_status")
        if (native != null && dot != null) {
            val image = snapshot(native)
            if (image != null) {
                dot.setImageBitmap(image)
                dot.visibility = View.VISIBLE
            }
        }
        val me = try {
            meData()
        } catch (e: Throwable) {
            reportOnce("konto", e)
            null
        }
        if (me != null) {
            cv.name.text = me.name
            cv.sub.text = me.sub
            cv.sub.visibility = if (blank(me.sub)) View.GONE else View.VISIBLE
            if (me.avatarUrl.isNotEmpty() && me.avatarUrl != lastAvatarUrl) {
                lastAvatarUrl = me.avatarUrl
                cv.avatar.setImageURI(Uri.parse(me.avatarUrl))
            }

            val tagUrl = me.tagUrl
            val tagText = me.tagText
            if (tagUrl != null && tagText != null) {
                cv.tagText.text = tagText
                cv.tag.visibility = View.VISIBLE
                if (tagUrl != lastTagUrl) {
                    lastTagUrl = tagUrl
                    cv.tagBadge.setImageURI(Uri.parse(tagUrl))
                }
            } else {
                cv.tag.visibility = View.GONE
            }

            if (!EFFECTS) disposeEffect()
            if (EFFECTS && me.id != null) peMaybeRequest(me.id)
            val cols = if (!EFFECTS) null else peColors ?: (try {
                if (me.id != null) myThemeColors(me.id) else null
            } catch (e: Throwable) {
                record("kolory-profilu", e)
                null
            })
            applyCardGradient(cv, cols)
            val eff = peEffect
            if (EFFECTS && eff != null && effectOverlay == null) attachEffect(cv, eff)

            if (reported.add("karta-info")) {
                recordInfo("karta", "tag=" + (tagText != null) + ", kolory profilu=" + (cols != null))
            }
        } else {
            if (cv.name.text.isNullOrEmpty()) cv.name.text = if (Locale.getDefault().language == "pl") "Ty" else "You"
        }
    }

    private fun buildUserCard(ctx: Context): CardViews {
        val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        val shield = FrameLayout(ctx).apply {
            tag = CARD_TAG
            isClickable = true
            clipChildren = false
            clipToPadding = false
        }

        val cardView = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = card(BLACK, 26)
            setPadding(dp(48), 0, dp(6), 0)
            minimumHeight = sdp(52)
            setOnClickListener { toggleTab("user_settings") }
        }

        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val name = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = medium
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END

            maxWidth = (Resources.getSystem().displayMetrics.widthPixels * 0.34f).toInt()
        }
        val tagBadge = SimpleDraweeView(ctx)
        val tagText = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
        }
        val tag = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.argb(46, 255, 255, 255))
                cornerRadius = curve(5)
            }
            setPadding(dp(5), dp(1), dp(6), dp(1))
        }
        tag.addView(tagBadge, LinearLayout.LayoutParams(dp(14), dp(14)))
        tag.addView(tagText, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(3) })
        val chevron = ImageView(ctx).apply {
            setImageDrawable(ChevronDrawable(Color.parseColor("#B5BAC1")))
        }
        val nameRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        nameRow.addView(name)
        nameRow.addView(tag, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(6) })
        nameRow.addView(chevron, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(2) })
        val sub = TextView(ctx).apply {
            setTextColor(GRAY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        texts.addView(nameRow)
        texts.addView(sub)
        cardView.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val bell = ImageView(ctx).apply {
            setImageDrawable(BellDrawable(Color.parseColor("#B5BAC1")))
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { toggleTab("mentions") }
        }
        cardView.addView(bell, LinearLayout.LayoutParams(dp(44), dp(44)))

        val cardFrame = FrameLayout(ctx)
        roundOutline(cardFrame, curve(26))
        cardFrame.addView(
            cardView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        shield.addView(
            cardFrame,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL
            ).apply {
                setMargins(dp(24), 0, dp(12), 0)
            }
        )

        val avatar = SimpleDraweeView(ctx).apply {
            setBackgroundColor(Color.parseColor("#1E1F22"))
            circleClip(this)
            setOnClickListener { toggleTab("user_settings") }
        }
        shield.addView(
            avatar,
            FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER_VERTICAL or Gravity.START).apply {
                setMargins(dp(12), 0, 0, 0)
            }
        )

        val status = ImageView(ctx).apply {
            this.tag = "newui_status"
            visibility = View.GONE
            setPadding(dp(2), dp(2), dp(2), dp(2))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(BLACK)
            }
        }
        shield.addView(
            status,
            FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER_VERTICAL or Gravity.START).apply {
                setMargins(dp(50), dp(19), 0, 0)
            }
        )

        return CardViews(shield, avatar, name, sub, cardView, tag, tagBadge, tagText, cardFrame)
    }

    private fun removeUserCard() {
        disposeEffect()
        try {
            val host = overlayHost
            val l = overlayListener
            if (host != null && l != null && host.viewTreeObserver.isAlive) {
                host.viewTreeObserver.removeOnGlobalLayoutListener(l)
            }
            cardViews?.shield?.let { (it.parent as? ViewGroup)?.removeView(it) }
        } catch (e: Throwable) {
            record("remove card", e)
        }
        cardViews = null
        overlayListener = null
        overlayHost = null
        cardRoot = null
        lastAvatarUrl = ""
        lastTagUrl = ""
        lastColorsKey = "?"
    }

    private fun syncCard(content: ViewGroup, bar: View, shield: View) {
        val tabs = bar.findViewById<View>(id("tabs_host_bottom_nav_tabs_container")) ?: bar
        if (tabs.height <= 0) return

        val loc = IntArray(2)
        tabs.getLocationInWindow(loc)
        val cl = IntArray(2)
        content.getLocationInWindow(cl)

        val h = maxOf(tabs.height, sdp(60))
        val top = loc[1] - cl[1] - (h - tabs.height) / 2
        val lp = shield.layoutParams as? FrameLayout.LayoutParams ?: return
        if (lp.topMargin != top || lp.height != h || lp.gravity != Gravity.TOP) {
            lp.topMargin = top
            lp.height = h
            lp.gravity = Gravity.TOP
            shield.layoutParams = lp
        }
        shield.translationY = 0f

        val cardTop = loc[1] + (tabs.height - sdp(56)) / 2
        padList(activeList, cardTop)
        padList(guildListRef, cardTop)
    }

    private fun padList(list: View?, cardTopInWindow: Int) {
        if (list == null || !list.isAttachedToWindow || list.height <= 0) return
        val ll = IntArray(2)
        list.getLocationInWindow(ll)
        val p = maxOf(0, ll[1] + list.height - cardTopInWindow) + dp(8)
        if (list.paddingBottom != p) {
            list.setPadding(list.paddingLeft, list.paddingTop, list.paddingRight, p)
        }
    }

    private fun installUserCard(root: View, bar: View) {
        try {
            removeUserCard()
            val content = root.rootView.findViewById<ViewGroup>(android.R.id.content) ?: return
            val cv = buildUserCard(root.context)
            cardViews = cv
            cardRoot = root
            overlayHost = content

            content.addView(
                cv.shield,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP
                )
            )

            bar.alpha = 0f

            val listener = ViewTreeObserver.OnGlobalLayoutListener {
                try {
                    val target = if (bar.isShown) View.VISIBLE else View.GONE
                    if (cv.shield.visibility != target) cv.shield.visibility = target
                    syncCard(content, bar, cv.shield)

                    val now = System.currentTimeMillis()
                    if (now - lastRefresh > 2000) {
                        lastRefresh = now
                        refreshCard(bar)
                    }
                } catch (e: Throwable) {
                    record("card sync", e)
                }
            }
            overlayListener = listener
            content.viewTreeObserver.addOnGlobalLayoutListener(listener)
            refreshCard(bar)
        } catch (e: Throwable) {
            reportOnce("karta", e)
        }
    }

    private fun openAddFriend(ctx: Context) {
        try {
            @Suppress("UNCHECKED_CAST")
            val cls = Class.forName("com.discord.widgets.friends.WidgetFriendsAddById") as Class<out AppFragment>
            Utils.openPage(ctx, cls)
        } catch (e: Throwable) {
            reportOnce("dodaj-znajomych", e)
        }
    }

    private fun buildHeader(ctx: Context, search: View?, group: View?, icon: Drawable?): View {
        val pl = Locale.getDefault().language == "pl"
        val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(PANEL_BG)
            setPadding(dp(16), dp(14), dp(16), dp(10))
            tag = HEADER_TAG
        }

        container.addView(TextView(ctx).apply {
            text = if (pl) "Wiadomości" else "Messages"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            typeface = medium
        })

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val h = sdp(36)

        val searchBtn = FrameLayout(ctx).apply {
            background = card(SURFACE, 10)
            setOnClickListener { search?.performClick() }
        }
        if (icon != null) {
            searchBtn.addView(
                ImageView(ctx).apply { setImageDrawable(icon) },
                FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
            )
        } else {
            searchBtn.addView(
                TextView(ctx).apply {
                    text = "🔍"
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                },
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            )
        }
        row.addView(searchBtn, LinearLayout.LayoutParams(dp(30), h))

        val addBtn = TextView(ctx).apply {
            text = if (pl) "Dodaj znajomych" else "Add friends"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = medium
            gravity = Gravity.CENTER
            background = card(SURFACE, 10)
            setOnClickListener { openAddFriend(ctx) }
            setOnLongClickListener {
                toggleTab("friends")
                true
            }
        }
        row.addView(addBtn, LinearLayout.LayoutParams(0, h, 1f).apply {
            setMargins(dp(12), 0, dp(12), 0)
        })

        val plusBtn = TextView(ctx).apply {
            text = "+"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(BLURPLE)
                cornerRadius = curve(10)
            }
            setOnClickListener { group?.performClick() }
        }
        row.addView(plusBtn, LinearLayout.LayoutParams(dp(30), h))

        container.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        if (ACTIVE_BOXES) {
            val scroll = HorizontalScrollView(ctx).apply {
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                visibility = View.GONE
            }
            val activity = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            scroll.addView(activity, ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            container.addView(scroll, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) })
            activeScroll = scroll
            activeRow = activity
            activeSig = ""
        }

        return container
    }

    private fun injectHeader(root: View) {
        val appBar = root.findViewById<ViewGroup>(id("app_bar_layout")) ?: return
        if (appBar.findViewWithTag<View>(HEADER_TAG) != null) return
        val oldBar = root.findViewById<View>(id("channels_list_private_channels_header")) ?: return
        val search = root.findViewById<View>(id("channels_list_search"))
        val group = root.findViewById<View>(id("channels_list_start_group"))
        activeList = root.findViewById<RecyclerView>(id("channels_list"))

        val icon = (search as? TextView)?.compoundDrawablesRelative
            ?.firstOrNull { it != null }?.constantState?.newDrawable()?.mutate()
        icon?.setTint(Color.WHITE)

        val header = buildHeader(root.context, search, group, icon)

        oldBar.alpha = 0f
        oldBar.minimumHeight = 0
        oldBar.layoutParams = oldBar.layoutParams.apply { height = 1 }

        appBar.addView(
            header, 0,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        appBar.viewTreeObserver.addOnGlobalLayoutListener {
            val target = if (oldBar.visibility == View.VISIBLE) View.VISIBLE else View.GONE
            if (header.visibility != target) header.visibility = target
            if (ACTIVE_BOXES && target == View.VISIBLE) {
                val now = System.currentTimeMillis()
                if (now - lastActive > 1500) {
                    lastActive = now
                    refreshActive()
                }
            }
        }
    }

    private fun roundOutline(view: View, radius: Float) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setRoundRect(0, 0, v.width, v.height, radius)
            }
        }
        view.clipToOutline = true
    }

    private var guildSetter: java.lang.reflect.Method? = null
    private var guildFactory: java.lang.reflect.Method? = null

    private fun styleGuildItem(item: View) {
        try {
            val avatar = item.findViewById<View>(id("guilds_item_avatar")) ?: return
            val hierarchy = avatar.javaClass.getMethod("getHierarchy").invoke(avatar) ?: return
            var setter = guildSetter
            var factory = guildFactory
            if (setter == null || factory == null) {
                for (m in hierarchy.javaClass.methods) {
                    if (m.parameterCount != 1) continue
                    val pt = m.parameterTypes[0]
                    val f = pt.methods.firstOrNull {
                        Modifier.isStatic(it.modifiers) && it.parameterCount == 1 &&
                            it.parameterTypes[0] == Float::class.javaPrimitiveType && it.returnType == pt
                    }
                    if (f != null) {
                        setter = m
                        factory = f
                        break
                    }
                }
                if (setter == null || factory == null) {
                    throw IllegalStateException("brak settera rounding w " + hierarchy.javaClass.name)
                }
                guildSetter = setter
                guildFactory = factory
            }
            for (nm in arrayOf("guilds_item_avatar_wrap", "guilds_item_avatar", "guilds_item_avatar_text")) {
                item.findViewById<View>(id(nm))?.let { roundOutline(it, curve(12)) }
            }
            val st = setter ?: throw IllegalStateException("brak settera")
            val fa = factory ?: throw IllegalStateException("brak fabryki")
            val rp = fa.invoke(null, curve(12))
            st.invoke(hierarchy, rp)
        } catch (e: Throwable) {
            reportOnce("ikony-serwerow", e)
        }
    }

    override fun start(context: Context) {
        if (DEBUG) Utils.showToast("NewUI v7 załadowany")

        if (AMOLED) installAmoled()

        if (USER_CARD) {
            patcher.after<WidgetTabsHost>("onViewBound", View::class.java) {
                try {
                    val root = it.args[0] as View
                    val bar = findBottomBar(root)
                    if (bar == null) {
                        if (DEBUG) Utils.showToast("NewUI: nie znaleziono dolnego paska")
                        return@after
                    }
                    tabBar = bar
                    if (root.isAttachedToWindow) installUserCard(root, bar)
                    root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                        override fun onViewAttachedToWindow(v: View) {
                            installUserCard(root, bar)
                        }

                        override fun onViewDetachedFromWindow(v: View) {
                            if (cardRoot === root) removeUserCard()
                        }
                    })
                } catch (e: Throwable) {
                    reportOnce("pasek", e)
                }
            }
        }

        patcher.after<WidgetGuildsList>("onViewBound", View::class.java) {
            try {
                val root = it.args[0] as View
                root.setBackgroundColor(BLACK)
                val list = root.findViewById<RecyclerView>(id("guild_list"))
                guildListRef = list
                if (list != null) {
                    if (USER_CARD) {
                        list.clipToPadding = false
                        list.setPadding(list.paddingLeft, list.paddingTop, list.paddingRight, dp(84))
                    }
                    list.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
                        override fun onChildViewAttachedToWindow(view: View) {
                            styleGuildItem(view)

                            view.postDelayed({ styleGuildItem(view) }, 300)
                        }
                        override fun onChildViewDetachedFromWindow(view: View) {}
                    })
                }
            } catch (e: Throwable) {
                record("guilds", e)
            }
        }

        patcher.after<WidgetChannelsList>("onViewBound", View::class.java) {
            try {
                val root = it.args[0] as View
                root.background = PanelDrawable(maxOf(1f, curve(24)), dp(1).toFloat(), PANEL_BG, BORDER)
                root.findViewById<View>(id("app_bar_layout"))?.setBackgroundColor(PANEL_BG)
                val list = root.findViewById<RecyclerView>(id("channels_list"))
                list?.setBackgroundColor(PANEL_BG)
                if (USER_CARD && list != null) {
                    list.clipToPadding = false
                    list.setPadding(list.paddingLeft, list.paddingTop, list.paddingRight, dp(84))
                }
                injectHeader(root)
            } catch (e: Throwable) {
                record("channels", e)
            }
        }

        patcher.after<WidgetHome>("onViewBound", View::class.java) {
            try {
                val root = it.args[0] as View
                root.setBackgroundColor(BLACK)
                systemBars(it.thisObject as Fragment)
            } catch (e: Throwable) {
                record("home", e)
            }
        }
    }

    override fun stop(context: Context) {
        removeUserCard()
        tabBar?.alpha = 1f
        patcher.unpatchAll()
    }
}

class NewUISettings(private val settings: SettingsAPI) : SettingsPage() {
    override fun onViewBound(view: View) {
        super.onViewBound(view)
        setActionBarTitle("NewUI")
        val ctx = view.context

        addToggle("Profile effects", "Profile effect and theme colors on the bottom card", "effects")
        addToggle("AMOLED theme", "Pure black across the whole app", "amoled")

        val label = TextView(ctx)
        label.setTextColor(Color.WHITE)
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        val density = ctx.resources.displayMetrics.density
        label.setPadding((16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt(), (8 * density).toInt())
        val current = settings.getInt("curve", 100)
        label.text = "Corner roundness: $current%"
        addView(label)

        val seek = SeekBar(ctx)
        seek.max = 100
        seek.progress = current
        seek.setPadding(seek.paddingLeft, seek.paddingTop, seek.paddingLeft + (10 * density).toInt(), seek.paddingBottom)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                label.text = "Corner roundness: $value%"
            }

            override fun onStartTrackingTouch(bar: SeekBar) {}

            override fun onStopTrackingTouch(bar: SeekBar) {
                settings.setInt("curve", bar.progress)
                Utils.promptRestart()
            }
        })
        addView(seek)
    }

    private fun addToggle(title: String, subtitle: String, key: String) {
        val item = Utils.createCheckedSetting(requireContext(), CheckedSetting.ViewType.SWITCH, title, subtitle)
        item.isChecked = settings.getBool(key, true)
        item.setOnCheckedListener {
            settings.setBool(key, item.isChecked)
            Utils.promptRestart()
        }
        addView(item)
    }
}
