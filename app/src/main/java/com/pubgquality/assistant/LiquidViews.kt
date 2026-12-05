package com.pubgquality.assistant

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.backdrop.catalog.components.LiquidSlider
import com.kyant.backdrop.catalog.components.LiquidToggle
import kotlinx.coroutines.delay

/**
 * 把现有 View 按钮/开关/滑块原位替换成 Backdrop Catalog 原版组件。
 * 原 View 保留在树里（透明），id、监听器、状态逻辑全部不变；
 * 上层 ComposeView 负责原版液态玻璃的显示与交互。
 */
object LiquidViews {

    fun wrapTree(root: View, backdrop: Backdrop) {
        if (root is ComposeView) return
        try {
            when (root) {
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

    private fun wrapButton(button: GlassButton, backdrop: Backdrop) {
        val parent = button.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(button)
        val params = button.layoutParams ?: return
        val context = button.context

        val frame = FrameLayout(context)
        frame.clipChildren = false
        frame.clipToPadding = false
        parent.removeView(button)
        parent.addView(frame, index, params)

        // 原按钮在包装内恢复自然尺寸：MATCH_PARENT 会把它和 ComposeView 撑满整行，
        // 导致同排的输入框/文字被挤没（AI 页空白、搜索框点不了的根因）
        val matchW = params.width == ViewGroup.LayoutParams.MATCH_PARENT ||
            (params is android.widget.LinearLayout.LayoutParams && params.weight > 0f)
        val matchH = params.height == ViewGroup.LayoutParams.MATCH_PARENT
        val innerW = if (matchW) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        val innerH = if (matchH) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        button.layoutParams = FrameLayout.LayoutParams(innerW, innerH, Gravity.CENTER)
        frame.addView(button)
        button.alpha = 0f

        val text = mutableStateOf(button.text.toString())
        val textColor = mutableStateOf(Color(button.currentTextColor))
        val textSize = (button.textSize / context.resources.displayMetrics.scaledDensity).sp

        val cv = ComposeView(context)
        cv.clipChildren = false
        cv.clipToPadding = false
        RealGlassNav.registerOverlay(cv)
        frame.addView(cv, FrameLayout.LayoutParams(innerW, innerH, Gravity.CENTER))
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
            // wrap_content 场景绝不能用 fillMaxSize，否则 ComposeView 会撑满整页挤没其他内容
            val boxModifier = when {
                matchW && matchH -> Modifier.fillMaxSize()
                matchW -> Modifier.fillMaxWidth()
                matchH -> Modifier.fillMaxHeight()
                else -> Modifier
            }
            Box(boxModifier, contentAlignment = Alignment.Center) {
                LiquidButton(
                    onClick = { if (button.isEnabled) button.performClick() },
                    backdrop = backdrop,
                    modifier = if (matchW) Modifier.fillMaxWidth() else Modifier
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

        val frame = FrameLayout(context)
        frame.clipChildren = false
        frame.clipToPadding = false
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
        frame.addView(
            cv,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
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
                Modifier.fillMaxWidth(),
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
                    backdrop = backdrop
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
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
