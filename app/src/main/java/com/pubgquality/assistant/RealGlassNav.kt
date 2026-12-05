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

    /** 把现有 View 内容作为原库 Backdrop：玻璃直接采样真实界面，逐帧更新。 */
    class ViewBackdrop(private val source: View) : Backdrop {

        private val frame = mutableIntStateOf(0)
        private var bitmap: Bitmap? = null
        private var image: ImageBitmap? = null
        private val loc = IntArray(2)
        private var sx = 0
        private var sy = 0

        override val isCoordinatesDependent: Boolean = true

        fun capture() {
            val w = source.width
            val h = source.height
            if (w <= 0 || h <= 0) return
            var bmp = bitmap
            if (bmp == null || bmp.width != w || bmp.height != h) {
                bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bitmap = bmp
                image = bmp.asImageBitmap()
            }
            val canvas = Canvas(bmp)
            canvas.drawColor(
                if (ThemeUtil.isNight(source.context)) android.graphics.Color.BLACK
                else android.graphics.Color.WHITE
            )
            source.getLocationOnScreen(loc)
            sx = loc[0]
            sy = loc[1]
            GlassBackdrop.capturing = true
            // INVISIBLE 才会在 ViewGroup 绘制时彻底跳过；alpha=0 某些路径仍会执行 draw，
            // Compose 覆盖层画进软件画布可能抛异常，把抓帧循环打死（玻璃定格成旧帧）
            val hidden = ArrayList<View>()
            synchronized(overlays) {
                for (v in overlays.keys) {
                    if (v.isAttachedToWindow && v.visibility == View.VISIBLE) {
                        v.visibility = View.INVISIBLE
                        hidden.add(v)
                    }
                }
            }
            try {
                source.draw(canvas)
            } catch (t: Throwable) {
                // 单个视图绘制失败不能中断抓帧循环，否则玻璃就定格成静帧
            } finally {
                for (v in hidden) v.visibility = View.VISIBLE
                GlassBackdrop.capturing = false
            }
            // 每次换新的 ImageBitmap 包装，避免纹理缓存导致玻璃不更新
            image = bmp.asImageBitmap()
            frame.intValue++
        }

        override fun DrawScope.drawBackdrop(
            density: Density,
            coordinates: LayoutCoordinates?,
            layerBlock: (GraphicsLayerScope.() -> Unit)?
        ) {
            frame.intValue // 订阅帧更新，画面变化时重绘玻璃
            val img = image ?: return
            val coords = coordinates ?: return
            val pos = coords.positionOnScreen()
            withTransform({ translate(sx - pos.x, sy - pos.y) }) {
                drawImage(img)
            }
        }
    }

    private class Env(val backdrop: ViewBackdrop) {
        var captureStarted = false
        var paused = false
        var dead = false
    }

    private val envs = java.util.WeakHashMap<Activity, Env>()

    @JvmStatic
    fun attachBar(activity: Activity, content: FrameLayout, selected: Int) {
        // 玻璃挂接任何问题都不能让 App 闪退：失败就退回普通界面
        try {
            attachBarInner(activity, content, selected)
        } catch (t: Throwable) {
        }
    }

    private fun attachBarInner(activity: Activity, content: FrameLayout, selected: Int) {
        val source = content.getChildAt(0) ?: return
        val env = envs.getOrPut(activity) { Env(ViewBackdrop(source)) }
        val backdrop = env.backdrop

        // 后台 Activity 暂停抓帧，销毁时彻底停掉（避免多个页面同时抓帧拖垮内存/性能）
        (activity as? androidx.lifecycle.LifecycleOwner)?.lifecycle?.addObserver(
            androidx.lifecycle.LifecycleEventObserver { _, event ->
                when (event) {
                    androidx.lifecycle.Lifecycle.Event.ON_STOP -> env.paused = true
                    androidx.lifecycle.Lifecycle.Event.ON_RESUME -> env.paused = false
                    androidx.lifecycle.Lifecycle.Event.ON_DESTROY -> {
                        env.dead = true
                        envs.remove(activity)
                    }
                    else -> {}
                }
            }
        )

        // 整页共享一个抓帧循环，底栏 / 按钮 / 开关共用同一份实时背景
        if (!env.captureStarted) {
            env.captureStarted = true
            startCapture(content, backdrop) { !env.paused && !env.dead }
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
            GlassBarContent(activity, backdrop, selected)
        }

        // 按钮 / 开关也换成原版 LiquidButton / LiquidToggle
        LiquidViews.wrapTree(content, backdrop)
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
            DialogGlass(backdrop)
        }

        LiquidViews.wrapTree(root, backdrop)
    }

    /** 原版 DialogContent 的卡片配方：colorControls + blur + lens(24,48,depth) + Plain 高光。 */
    @Composable
    private fun DialogGlass(backdrop: ViewBackdrop) {
        val isLightTheme = !isSystemInDarkTheme()
        val containerColor =
            if (isLightTheme) Color(0xFFFAFAFA).copy(0.6f)
            else Color(0xFF121212).copy(0.4f)
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxSize()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { com.kyant.shapes.RoundedRectangle(48.dp) },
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

    private fun startCapture(target: View, backdrop: ViewBackdrop, active: () -> Boolean = { true }) {
        val choreo = Choreographer.getInstance()
        var last = 0L
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!target.isAttachedToWindow) return
                if (active() && frameTimeNanos - last >= 33_000_000L) {
                    last = frameTimeNanos
                    try {
                        backdrop.capture()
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
    private fun GlassBarContent(activity: Activity, backdrop: ViewBackdrop, selected: Int) {
        var selectedTab by remember { mutableIntStateOf(selected) }
        val contentColor = if (!isSystemInDarkTheme()) Color.Black else Color.White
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
                if (index != selected) {
                    GlassNav.open(activity, index, index > selected, true)
                }
            },
            backdrop = backdrop,
            tabsCount = 5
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
