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
    private val AMOLED = true
    private val USER_CARD = true
    private val ACTIVE_BOXES = true

    private val log = Logger("NewUI")

    private val BLACK = Color.parseColor("#000000")
    private val SURFACE = Color.parseColor("#0A0A0C")
    private val BORDER = Color.parseColor("#2A2A2F")
    private val BLURPLE = Color.parseColor("#5865F2")
    private val GRAY = Color.parseColor("#949BA4")
    private val HEADER_TAG = "newui_header"
    private val CARD_TAG = "newui_user_card"

    private class CardViews(
        val shield: FrameLayout,
        val avatar: SimpleDraweeView,
        val name: TextView,
        val sub: TextView
    )

    private class MeData(val name: String, val sub: String, val avatarUrl: String)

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
        cornerRadius = dp(radiusDp).toFloat()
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
                val url = avatarUrl(callLong(me, "getId"), callStr(me, "getAvatar"))
                return if (global != null && !blank(global)) MeData(global, username, url) else MeData(username, "", url)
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
        }
        val sub = TextView(ctx).apply {
            setTextColor(GRAY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        texts.addView(name)
        texts.addView(sub)
        cardView.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val bell = ImageView(ctx).apply {
            setImageDrawable(BellDrawable(Color.parseColor("#B5BAC1")))
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { toggleTab("mentions") }
        }
        cardView.addView(bell, LinearLayout.LayoutParams(dp(44), dp(44)))

        shield.addView(
            cardView,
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

        return CardViews(shield, avatar, name, sub)
    }

    private fun removeUserCard() {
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
            setBackgroundColor(BLACK)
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
                cornerRadius = dp(10).toFloat()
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
                item.findViewById<View>(id(nm))?.let { roundOutline(it, dp(12).toFloat()) }
            }
            val st = setter ?: throw IllegalStateException("brak settera")
            val fa = factory ?: throw IllegalStateException("brak fabryki")
            val rp = fa.invoke(null, dp(12).toFloat())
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
                root.background = PanelDrawable(dp(24).toFloat(), dp(1).toFloat(), BLACK, BORDER)
                root.findViewById<View>(id("app_bar_layout"))?.setBackgroundColor(BLACK)
                val list = root.findViewById<RecyclerView>(id("channels_list"))
                list?.setBackgroundColor(BLACK)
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
