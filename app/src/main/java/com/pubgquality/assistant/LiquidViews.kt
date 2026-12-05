package com.pubgquality.assistant

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.backdrop.catalog.components.LiquidSlider
import com.kyant.backdrop.catalog.components.LiquidToggle
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.delay

/**
 * 把现有 View 按钮/开关/滑块原位替换成 Backdrop Catalog 原版组件。
 * 原 View 保留在树里（透明），id、监听器、状态逻辑全部不变；
 * 上层 ComposeView 负责原版液态玻璃的显示与交互。
 */
object LiquidViews {

    /**
     * 原 View 独占占位测量，ComposeView 绝不参与父布局尺寸计算。
     * 玻璃层在原 View 四周多渲染 8dp，给按压放大、位移和高光留空间；
     * 这部分只是视觉缓冲区，不会改变输入框、搜索按钮或 API 设置项的位置。
     */
    private class OverlayHost(context: Context) : FrameLayout(context) {
        private var original: View? = null
        private var overlay: View? = null
        private val effectPadding = Math.round(8f * resources.displayMetrics.density)

        init {
            clipChildren = false
            clipToPadding = false
        }

        fun bind(original: View, overlay: View) {
            this.original = original
            this.overlay = overlay
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val child = original
            val glass = overlay
            if (child == null || glass == null) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                return
            }

            // 只让原 View 决定占位，避免 MATCH_PARENT 的 ComposeView 把同排内容挤没。
            measureChild(child, widthMeasureSpec, heightMeasureSpec)
            val desiredWidth = Math.max(child.measuredWidth, suggestedMinimumWidth)
            val desiredHeight = Math.max(child.measuredHeight, suggestedMinimumHeight)
            val width = resolveSize(desiredWidth, widthMeasureSpec)
            val height = resolveSize(desiredHeight, heightMeasureSpec)
            setMeasuredDimension(width, height)

            child.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
            )
            glass.measure(
                MeasureSpec.makeMeasureSpec(width + effectPadding * 2, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height + effectPadding * 2, MeasureSpec.EXACTLY)
            )
        }

        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            val child = original
            val glass = overlay
            if (child == null || glass == null) {
                super.onLayout(changed, left, top, right, bottom)
                return
            }
            val width = right - left
            val height = bottom - top
            child.layout(0, 0, width, height)
            glass.layout(
                -effectPadding,
                -effectPadding,
                width + effectPadding,
                height + effectPadding
            )
        }
    }

    fun wrapTree(root: View, backdrop: Backdrop) {
        if (root is ComposeView) return
        try {
            when (root) {
                is GlassCard -> attachCard(root, backdrop)
                is GlassButton -> {
                    wrapButton(root, backdrop)
                    return
                }
                is MaterialSwitch -> {
                    wrapSwitch(root, backdrop)
                    return
                }
                is Slider -> {
                    wrapSlider(root, backdrop)
                    return
                }
            }
        } catch (t: Throwable) {
            // 单个组件替换失败不影响其它组件和整页
        }
        if (root is ViewGroup) {
            // 先复制一份，包装过程会改子列表
            val children = (0 until root.childCount).map { root.getChildAt(it) }
            for (child in children) {
                wrapTree(child, backdrop)
            }
        }
    }

    /** 原视图不可见/移除时，Compose 覆盖层同步隐藏。 */
    private fun syncVisibility(original: View, cv: ComposeView) {
        cv.visibility = original.visibility
    }

    private fun allowEffectOverflow(parent: ViewGroup) {
        parent.clipChildren = false
        parent.clipToPadding = false
    }

    /** 卡片与按钮/底栏共用原版 Backdrop，不再运行旧 GlassBackdrop 整页抓帧。 */
    private fun attachCard(card: GlassCard, backdrop: Backdrop) {
        if (card.composeGlass || !ThemeUtil.isGlassStyle(card.context)) return
        val cv = ComposeView(card.context)
        cv.clipChildren = false
        cv.clipToPadding = false
        RealGlassNav.registerOverlay(cv)
        card.addView(
            cv,
            0,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        cv.setContent {
            val night = ThemeUtil.isNight(card.context)
            val containerColor = if (night) Color(0x66121212) else Color(0x99FAFAFA)
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedRectangle(20.dp) },
                        onDrawBehind = { RealGlassNav.observeFrame(backdrop) },
                        effects = {
                            vibrancy()
                            blur(8.dp.toPx())
                            lens(16.dp.toPx(), 32.dp.toPx(), chromaticAberration = true)
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    )
            )
        }
        card.setComposeGlass(true)
    }

    private fun wrapButton(button: GlassButton, backdrop: Backdrop) {
        val parent = button.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(button)
        val params = button.layoutParams ?: return
        val context = button.context

        val frame = OverlayHost(context)
        allowEffectOverflow(parent)
        parent.removeView(button)
        parent.addView(frame, index, params)

        val matchW = params.width == ViewGroup.LayoutParams.MATCH_PARENT ||
            (params is android.widget.LinearLayout.LayoutParams && params.weight > 0f)
        val matchH = params.height == ViewGroup.LayoutParams.MATCH_PARENT
        val innerW = if (matchW) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        val innerH = if (matchH) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        button.layoutParams = FrameLayout.LayoutParams(innerW, innerH)
        frame.addView(button)
        button.alpha = 0f

        val text = mutableStateOf(button.text.toString())
        val textColor = mutableStateOf(Color(button.currentTextColor))
        val textSize = (button.textSize / context.resources.displayMetrics.scaledDensity).sp

        val cv = ComposeView(context)
        cv.clipChildren = false
        cv.clipToPadding = false
        RealGlassNav.registerOverlay(cv)
        frame.addView(cv)
        frame.bind(button, cv)
        cv.setContent {
            LaunchedEffect(button) {
                while (true) {
                    if (text.value != button.text.toString()) text.value = button.text.toString()
                    val c = Color(button.currentTextColor)
                    if (textColor.value != c) textColor.value = c
                    syncVisibility(button, cv)
                    delay(300)
                }
            }
            // OverlayHost 给 ComposeView 精确尺寸；8dp 内边距对应它的负边界，
            // 所以正常按钮仍占原来的位置，按压特效则有额外空间可以完整显示。
            Box(
                Modifier.fillMaxSize().padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                // 首帧或后台恢复期间也保持可读的中性玻璃底，绝不短暂露出黑块。
                val surface = if (ThemeUtil.isNight(context)) {
                    Color(0x66121212)
                } else {
                    Color(0x66FAFAFA)
                }
                LiquidButton(
                    onClick = { if (button.isEnabled) button.performClick() },
                    backdrop = backdrop,
                    modifier = if (matchW) Modifier.fillMaxWidth() else Modifier,
                    surfaceColor = surface
                ) {
                    // 透明文字只用于撑尺寸，避免文字被玻璃效果层二次光栅化发虚
                    BasicText(
                        text.value,
                        modifier = Modifier.alpha(0f),
                        style = TextStyle(textColor.value, textSize)
                    )
                }
                // 清晰文字单独画在玻璃层之上
                BasicText(
                    text.value,
                    style = TextStyle(textColor.value, textSize)
                )
            }
        }
    }

    private fun wrapSwitch(switch: MaterialSwitch, backdrop: Backdrop) {
        val parent = switch.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(switch)
        val params = switch.layoutParams ?: return
        val context = switch.context

        val frame = OverlayHost(context)
        allowEffectOverflow(parent)
        parent.removeView(switch)
        parent.addView(frame, index, params)

        switch.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        frame.addView(switch)
        switch.alpha = 0f

        val checked = mutableStateOf(switch.isChecked)
        val label = switch.text?.toString() ?: ""
        val labelColor = Color(switch.currentTextColor)
        val labelSize = (switch.textSize / context.resources.displayMetrics.scaledDensity).sp

        val cv = ComposeView(context)
        cv.clipChildren = false
        cv.clipToPadding = false
        RealGlassNav.registerOverlay(cv)
        frame.addView(cv)
        frame.bind(switch, cv)
        cv.setContent {
            // 原开关被隐藏后，文字标签由 Compose 绘制；状态轮询同步（外部代码可能直接改 isChecked）
            LaunchedEffect(switch) {
                while (true) {
                    if (checked.value != switch.isChecked) checked.value = switch.isChecked
                    syncVisibility(switch, cv)
                    delay(300)
                }
            }
            Row(
                Modifier.fillMaxSize().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (label.isNotEmpty()) {
                    BasicText(
                        label,
                        modifier = Modifier.weight(1f),
                        style = TextStyle(labelColor, labelSize)
                    )
                }
                LiquidToggle(
                    selected = { checked.value },
                    onSelect = { value ->
                        checked.value = value
                        if (switch.isChecked != value) switch.isChecked = value
                    },
                    backdrop = backdrop,
                    isLightTheme = !ThemeUtil.isNight(context)
                )
            }
        }
    }

    private fun wrapSlider(slider: Slider, backdrop: Backdrop) {
        val parent = slider.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(slider)
        val params = slider.layoutParams ?: return
        val context = slider.context

        val frame = FrameLayout(context)
        frame.clipChildren = false
        frame.clipToPadding = false
        parent.removeView(slider)
        parent.addView(frame, index, params)

        slider.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        frame.addView(slider)
        slider.alpha = 0f

        val value = mutableStateOf(slider.value)

        val cv = ComposeView(context)
        cv.clipChildren = false
        cv.clipToPadding = false
        RealGlassNav.registerOverlay(cv)
        frame.addView(
            cv,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        cv.setContent {
            LaunchedEffect(slider) {
                while (true) {
                    if (value.value != slider.value) value.value = slider.value
                    syncVisibility(slider, cv)
                    delay(300)
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                LiquidSlider(
                    value = { value.value },
                    onValueChange = { v ->
                        // 写回原 Slider（自动吸附 stepSize 并触发原监听器）
                        slider.value = v
                        value.value = slider.value
                    },
                    valueRange = slider.valueFrom..slider.valueTo,
                    visibilityThreshold = 0.001f,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                    isLightTheme = !ThemeUtil.isNight(context)
                )
            }
        }
    }
}
