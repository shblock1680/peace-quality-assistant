package com.pubgquality.assistant

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.catalog.components.LiquidBottomTab
import com.kyant.backdrop.catalog.components.LiquidBottomTabs
import kotlinx.coroutines.launch

/**
 * 把 Backdrop Catalog 原版的 LiquidBottomTabs 挂到 Activity 上。
 * 玻璃效果 100% 由原库渲染，这里只负责把现有 View 界面的实时画面喂给它。
 */
object RealGlassNav {

    /** 所有玻璃覆盖层登记于此：抓帧时必须隐藏，否则玻璃会折射上一帧的玻璃（杂乱反馈）。 */
    private val overlays = java.util.WeakHashMap<View, Boolean>()

    fun registerOverlay(v: View) {
        synchronized(overlays) { overlays[v] = true }
    }

    /** 把现有 View 内容作为原库 Backdrop：底栏采样真实界面，控件可只采样纯背景。 */
    class ViewBackdrop(
        private val source: View,
        private val backgroundOnly: Boolean = false
    ) : Backdrop {

        private companion object {
            const val CAPTURE_SCALE = 0.5f
        }

        private val frame = mutableIntStateOf(0)
        val revision: Int get() = frame.intValue
        // CPU 抓帧与 GPU 显示必须使用不同 Bitmap。复用同一张图会让 RenderThread
        // 在下一轮 Canvas 写入时仍读取它，部分设备上会出现黑块、彩边和竖杠。
        private var captureBitmap: Bitmap? = null
        private var image: ImageBitmap? = null
        private val loc = IntArray(2)
        private var sx = 0
        private var sy = 0

        override val isCoordinatesDependent: Boolean = true

        /** 恢复前台或主题变化时丢弃旧帧；下一帧发布全新的只读快照。 */
        fun invalidate() {
            image = null
            frame.intValue++
        }

        fun capture() {
            val w = source.width
            val h = source.height
            if (w <= 0 || h <= 0) return
            val captureW = (w * CAPTURE_SCALE).toInt().coerceAtLeast(1)
            val captureH = (h * CAPTURE_SCALE).toInt().coerceAtLeast(1)
            var bmp = captureBitmap
            if (bmp == null || bmp.width != captureW || bmp.height != captureH) {
                bmp = Bitmap.createBitmap(captureW, captureH, Bitmap.Config.ARGB_8888)
                captureBitmap = bmp
            } else if (backgroundOnly && image != null) {
                // 控件只采样纯底色/壁纸，内容不随滚动改变，无需反复抓帧。
                return
            }
            val canvas = Canvas(bmp)
            canvas.drawColor(
                if (ThemeUtil.isNight(source.context)) android.graphics.Color.BLACK
                else android.graphics.Color.WHITE
            )
            canvas.scale(CAPTURE_SCALE, CAPTURE_SCALE)
            source.getLocationOnScreen(loc)
            sx = loc[0]
            sy = loc[1]

            if (backgroundOnly) {
                // 按钮/开关/滑块只折射页面底色或壁纸，绝不把设置项文字、
                // 彩色圆点和其他卡片画进背景帧，从采样源头消除“乱折射”。
                drawPageBackground(canvas, w, h)
            } else {
                GlassBackdrop.capturing = true
                // 底栏仍采样真实滚动内容；抓帧时隐藏玻璃覆盖层，避免反馈旧帧。
                val hidden = ArrayList<View>()
                synchronized(overlays) {
                    for (v in overlays.keys) {
                        if (v.isAttachedToWindow && v.visibility == View.VISIBLE) {
                            v.visibility = View.INVISIBLE
                            hidden.add(v)
                        }
                    }
                }
                val saveCount = canvas.save()
                try {
                    // 直接调用 View.draw() 不会套用该 View 自身的滚动偏移；
                    // 手动平移到当前视口，避免设置页底栏始终采样页面顶部。
                    canvas.translate(-source.scrollX.toFloat(), -source.scrollY.toFloat())
                    source.draw(canvas)
                } catch (t: Throwable) {
                    // 单个视图绘制失败不能中断抓帧循环
                } finally {
                    canvas.restoreToCount(saveCount)
                    for (v in hidden) v.visibility = View.VISIBLE
                    GlassBackdrop.capturing = false
                }
            }
            // 发布不可变快照，之后绝不再修改它；旧快照由 Compose/GPU 自行释放。
            // 不能 recycle 旧图，因为 RenderThread 可能仍在使用上一帧。
            image = bmp.copy(Bitmap.Config.ARGB_8888, false).asImageBitmap()
            frame.intValue++
        }

        private fun drawPageBackground(canvas: Canvas, w: Int, h: Int) {
            val context = source.context
            val night = ThemeUtil.isNight(context)
            // 只有主页确实显示了 bgImage 时才采样壁纸；设置、AI、代理等页面
            // 使用各自纯色背景，不能把一张不可见的壁纸折射进按钮。
            val wallpaperView = source.findViewById<View>(R.id.bgImage)
            if (wallpaperView != null && wallpaperView.visibility == View.VISIBLE
                && ThemeUtil.hasWallpaper(context)
            ) {
                val wallpaper = ThemeUtil.cachedWallpaper(context, 900)
                if (wallpaper != null) {
                    // 与 activity_main.xml 的 ImageView.centerCrop 完全一致，禁止拉伸。
                    val scale = maxOf(
                        w.toFloat() / wallpaper.width,
                        h.toFloat() / wallpaper.height
                    )
                    val drawW = wallpaper.width * scale
                    val drawH = wallpaper.height * scale
                    canvas.drawBitmap(
                        wallpaper,
                        android.graphics.Rect(0, 0, wallpaper.width, wallpaper.height),
                        android.graphics.RectF(
                            (w - drawW) / 2f,
                            (h - drawH) / 2f,
                            (w + drawW) / 2f,
                            (h + drawH) / 2f
                        ),
                        null
                    )
                    // 与 MainActivity.applyWallpaper 相同的 69% 深浅色蒙版。
                    canvas.drawColor(if (night) 0xB0000000.toInt() else 0xB0FFFFFF.toInt())
                    return
                }
            }
            var color = if (night) 0xFF121212.toInt() else 0xFFEDEFF4.toInt()
            val id = context.resources.getIdentifier("colorBackground", "attr", context.packageName)
            val value = android.util.TypedValue()
            if (id != 0 && context.theme.resolveAttribute(id, value, true)
                && value.type >= android.util.TypedValue.TYPE_FIRST_COLOR_INT
                && value.type <= android.util.TypedValue.TYPE_LAST_COLOR_INT
            ) {
                color = value.data
            }
            canvas.drawColor(color)
        }

        override fun DrawScope.drawBackdrop(
            density: Density,
            coordinates: LayoutCoordinates?,
            layerBlock: (GraphicsLayerScope.() -> Unit)?
        ) {
            val img = image ?: return
            val coords = coordinates ?: return
            val pos = coords.positionOnScreen()
            withTransform({ translate(sx - pos.x, sy - pos.y) }) {
                drawImage(
                    img,
                    dstSize = androidx.compose.ui.unit.IntSize(
                        width = source.width,
                        height = source.height
                    )
                )
            }
        }
    }

    /**
     * 必须从 DrawBackdropNode.draw() 的 onDrawBehind 调用。
     * 原库的 drawBackdrop() 在离屏 layer.record 内执行，在那里读 Snapshot 状态
     * 不会可靠地订阅重绘；在这里读取才能让每个玻璃组件随背景帧一起刷新。
     */
    @JvmStatic
    fun observeFrame(backdrop: Backdrop) {
        (backdrop as? ViewBackdrop)?.revision
    }

    private class Env(val backdrop: ViewBackdrop, val controlBackdrop: ViewBackdrop) {
        var captureStarted = false
        var paused = false
        var swipePaused = false
        var dead = false
    }

    private val envs = java.util.WeakHashMap<Activity, Env>()

    /** 跟手切页时暂停整页软件抓帧，动画结束后自动恢复实时玻璃。 */
    @JvmStatic
    fun setSwipeCapturePaused(activity: Activity, paused: Boolean) {
        envs[activity]?.swipePaused = paused
    }

    @JvmStatic
    fun attachBar(activity: Activity, content: FrameLayout, selected: Int, fromTab: Int = -1) {
        // 玻璃挂接任何问题都不能让 App 闪退：失败就退回普通界面
        try {
            attachBarInner(activity, content, selected, fromTab)
        } catch (t: Throwable) {
        }
    }

    private fun attachBarInner(activity: Activity, content: FrameLayout, selected: Int, fromTab: Int) {
        val source = content.getChildAt(0) ?: return
        val env = envs.getOrPut(activity) {
            Env(
                ViewBackdrop(source),
                ViewBackdrop(source, backgroundOnly = true)
            )
        }
        val backdrop = env.backdrop

        // 后台 Activity 暂停抓帧，销毁时彻底停掉（避免多个页面同时抓帧拖垮内存/性能）
        (activity as? androidx.lifecycle.LifecycleOwner)?.lifecycle?.addObserver(
            androidx.lifecycle.LifecycleEventObserver { _, event ->
                when (event) {
                    androidx.lifecycle.Lifecycle.Event.ON_STOP -> env.paused = true
                    androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                        env.paused = false
                        // 不显示后台前的陈旧采样；先给中性玻璃底，首帧就绪后再启用折射。
                        env.backdrop.invalidate()
                        env.controlBackdrop.invalidate()
                    }
                    androidx.lifecycle.Lifecycle.Event.ON_DESTROY -> {
                        env.dead = true
                        envs.remove(activity)
                    }
                    else -> {}
                }
            }
        )

        // 同一个循环分别抓真实内容（底栏）和纯背景（按钮/开关/滑块）
        if (!env.captureStarted) {
            env.captureStarted = true
            startCapture(
                content,
                backdrop,
                { !env.paused && !env.swipePaused && !env.dead },
                env.controlBackdrop
            )
        }

        val cv = ComposeView(activity)
        cv.id = R.id.glassBar
        cv.clipChildren = false
        cv.clipToPadding = false
        registerOverlay(cv)
        // 父容器也不能裁剪，否则按压放大时底栏/胶囊超出自身矩形的部分会被切掉
        content.clipChildren = false
        content.clipToPadding = false

        // 视图加高到 88dp：64dp 内容居中，四周各留 12dp 给按压放大（胶囊 56dp→78dp）
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 88)
        )
        params.gravity = Gravity.BOTTOM
        params.setMargins(dp(activity, 16), 0, dp(activity, 16), dp(activity, 2))
        content.addView(cv, params)

        cv.setContent {
            GlassBarContent(activity, backdrop, selected, fromTab)
        }

        // 控件使用独立的纯背景 Backdrop，不再折射设置项和其他 UI
        LiquidViews.wrapTree(content, env.controlBackdrop)
    }

    /** 动态添加的按钮也交给原版 LiquidButton 包装，复用本页纯背景采样。 */
    @JvmStatic
    fun wrapControls(activity: Activity, root: View) {
        if (!ThemeUtil.isGlassStyle(activity)) return
        envs[activity]?.let { LiquidViews.wrapTree(root, it.controlBackdrop) }
    }

    /** 弹窗使用：玻璃采样弹窗背后的 Activity 内容，卡片和按钮都是原版液态玻璃。 */
    @JvmStatic
    fun attachDialog(root: ViewGroup) {
        try {
            attachDialogInner(root)
        } catch (t: Throwable) {
        }
    }

    private fun attachDialogInner(root: ViewGroup) {
        val activity = root.context as? Activity
        val source = activity?.findViewById<FrameLayout>(android.R.id.content)?.getChildAt(0) ?: root
        val backdrop = ViewBackdrop(source)
        startCapture(root, backdrop)

        // 原版 DialogContent 玻璃卡片背景：尺寸跟随卡片，不参与测量（避免撑大弹窗）
        val glassCv = ComposeView(root.context)
        glassCv.clipChildren = false
        glassCv.clipToPadding = false
        registerOverlay(glassCv)
        root.addView(glassCv, 0, FrameLayout.LayoutParams(0, 0))
        root.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val w = r - l
            val h = b - t
            if (w > 0 && h > 0) {
                val lp = glassCv.layoutParams
                if (lp.width != w || lp.height != h) {
                    lp.width = w
                    lp.height = h
                    glassCv.layoutParams = lp
                }
            }
        }
        glassCv.setContent {
            DialogGlass(backdrop, !ThemeUtil.isNight(root.context))
        }

        LiquidViews.wrapTree(root, backdrop)
    }

    /** 原版 DialogContent 的卡片配方：colorControls + blur + lens(24,48,depth) + Plain 高光。 */
    @Composable
    private fun DialogGlass(backdrop: ViewBackdrop, isLightTheme: Boolean) {
        val containerColor =
            if (isLightTheme) Color(0xFFFAFAFA).copy(0.6f)
            else Color(0xFF121212).copy(0.4f)
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxSize()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { com.kyant.shapes.RoundedRectangle(48.dp) },
                    onDrawBehind = { observeFrame(backdrop) },
                    effects = {
                        colorControls(
                            brightness = if (isLightTheme) 0.2f else 0f,
                            saturation = 1.5f
                        )
                        blur(if (isLightTheme) 16.dp.toPx() else 8.dp.toPx())
                        lens(24.dp.toPx(), 48.dp.toPx(), depthEffect = true)
                    },
                    highlight = { com.kyant.backdrop.highlight.Highlight.Plain },
                    onDrawSurface = { drawRect(containerColor) }
                )
        )
    }

    private fun startCapture(
        target: View,
        backdrop: ViewBackdrop,
        active: () -> Boolean = { true },
        vararg additionalBackdrops: ViewBackdrop
    ) {
        val choreo = Choreographer.getInstance()
        var last = 0L
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!target.isAttachedToWindow) return
                if (active() && frameTimeNanos - last >= 50_000_000L) {
                    last = frameTimeNanos
                    try {
                        backdrop.capture()
                        for (additional in additionalBackdrops) {
                            additional.capture()
                        }
                    } catch (t: Throwable) {
                        // 抓帧失败只跳过这一帧，绝不让循环崩溃
                    }
                }
                choreo.postFrameCallback(this)
            }
        }
        target.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                choreo.postFrameCallback(callback)
            }

            override fun onViewDetachedFromWindow(v: View) {
                choreo.removeFrameCallback(callback)
            }
        })
        if (target.isAttachedToWindow) choreo.postFrameCallback(callback)
    }

    @Composable
    private fun GlassBarContent(
        activity: Activity,
        backdrop: ViewBackdrop,
        selected: Int,
        initialFromTab: Int
    ) {
        val hasInitialTransition = initialFromTab in 0 until 5 && initialFromTab != selected
        var selectedTab by remember {
            mutableIntStateOf(if (hasInitialTransition) initialFromTab else selected)
        }
        var initialAnimationPending by remember { mutableIntStateOf(if (hasInitialTransition) 1 else 0) }
        var transitionSerial by remember { mutableIntStateOf(0) }
        var programmaticTab by remember { mutableIntStateOf(-1) }
        val animationScope = androidx.compose.runtime.rememberCoroutineScope()

        fun animateFrom(from: Int) {
            val serial = ++transitionSerial
            programmaticTab = from
            selectedTab = from
            animationScope.launch {
                // 让原库先提交来源索引，再切到目标索引，触发 DampedDragAnimation。
                androidx.compose.runtime.withFrameNanos { }
                androidx.compose.runtime.withFrameNanos { }
                if (serial == transitionSerial) {
                    programmaticTab = selected
                    selectedTab = selected
                }
            }
        }

        if (hasInitialTransition) {
            androidx.compose.runtime.LaunchedEffect(activity, selected, initialFromTab) {
                androidx.compose.runtime.withFrameNanos { }
                androidx.compose.runtime.withFrameNanos { }
                programmaticTab = selected
                selectedTab = selected
                initialAnimationPending = 0
            }
        }

        // Activity 被 REORDER_TO_FRONT / CLEAR_TOP 复用时，Compose 状态也会保留。
        // 复用页同样消费来源 tab，避免只有首次创建页面时才有胶囊过场。
        androidx.compose.runtime.DisposableEffect(activity, selected) {
            val owner = activity as androidx.lifecycle.LifecycleOwner
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    GlassNav.onGlassBarResumed(selected)
                    val from = GlassNav.consumePendingFromTab()
                    if (from in 0 until 5 && from != selected) {
                        initialAnimationPending = 0
                        animateFrom(from)
                    } else if (initialAnimationPending == 0) {
                        selectedTab = selected
                    }
                }
            }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer) }
        }
        val contentColor = if (ThemeUtil.isNight(activity)) Color.White else Color.Black
        val labels = listOf("首页", "浏览器", "AI", "设置", "代理")
        val icons = listOf(
            R.drawable.ic_tab_home,
            R.drawable.ic_tab_browser,
            R.drawable.ic_tab_ai,
            R.drawable.ic_tab_settings,
            R.drawable.ic_tab_proxy
        )

        LiquidBottomTabs(
            selectedTabIndex = { selectedTab },
            onTabSelected = { index ->
                if (programmaticTab == index) {
                    // 来源/目标索引仅用于播放过场，不能再触发一次页面导航。
                    programmaticTab = -1
                } else if (index != selected) {
                    GlassNav.openTab(activity, index)
                }
            },
            backdrop = backdrop,
            tabsCount = 5,
            isLightTheme = !ThemeUtil.isNight(activity)
        ) {
            repeat(5) { index ->
                LiquidBottomTab({ selectedTab = index }) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .paint(
                                painterResource(icons[index]),
                                colorFilter = ColorFilter.tint(contentColor)
                            )
                    )
                    BasicText(
                        labels[index],
                        style = TextStyle(contentColor, 10.sp)
                    )
                }
            }
        }
    }

    private fun dp(activity: Activity, value: Int): Int {
        return Math.round(value * activity.resources.displayMetrics.density)
    }
}
