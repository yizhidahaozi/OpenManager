/*
 * Copyright (c) 2027 OpenManager
 * All Rights Reserved.
 */

package me.zhanghai.android.files.localsend

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.graphics.PathParser
import com.google.android.material.chip.ChipGroup
import me.zhanghai.android.files.theme.custom.OpenManagerPalette

/** The pieces of [LocalSendScreen]. */
internal class Views(private val activity: Activity) {
    /** From Material Icons (Apache 2.0): the numbers of the resources of the app change with each version, and this code does not. */
    enum class Icon(val path: String) {
        PHONE("M15.5,1h-8C6.12,1 5,2.12 5,3.5v17C5,21.88 6.12,23 7.5,23h8c1.38,0 2.5,-1.12 2.5,-2.5v-17C18,2.12 16.88,1 15.5,1zM11.5,22c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5zM16,18H7V4h9v14z"),
        COMPUTER("M20,18c1.1,0 1.99,-0.9 1.99,-2L22,6c0,-1.1 -0.9,-2 -2,-2H4c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2H0v2h24v-2h-4zM4,6h16v10H4V6z"),
        WIFI("M1,9l2,2c4.97,-4.97 13.03,-4.97 18,0l2,-2C16.93,2.93 7.08,2.93 1,9zM9,17l3,3 3,-3c-1.65,-1.66 -4.34,-1.66 -6,0zM5,13l2,2c2.76,-2.76 7.24,-2.76 10,0l2,-2C15.14,9.14 8.87,9.14 5,13z"),
        FILES("M10,4H4c-1.1,0 -1.99,0.9 -1.99,2L2,18c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8c0,-1.1 -0.9,-2 -2,-2h-8l-2,-2z"),
        EDIT("M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75L3,17.25zM20.71,7.04c0.39,-0.39 0.39,-1.02 0,-1.41l-2.34,-2.34c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83 3.75,3.75 1.83,-1.83z"),
        LOCK("M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2zM12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2zM15.1,8H8.9V6c0,-1.71 1.39,-3.1 3.1,-3.1 1.71,0 3.1,1.39 3.1,3.1v2z"),
        REFRESH("M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z"),
        ADD("M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"),
        CLOSE("M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z"),
        UP("M9,16h6v-6h4l-7,-7 -7,7h4zM5,18h14v2H5z"),
        DOWN("M19,9h-4V3H9v6H5l7,7 7,-7zM5,18v2h14v-2H5z")
    }

    val palette = OpenManagerPalette.from(activity)

    fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    private fun drawable(icon: Icon, color: Int, size: Int): Drawable = IconDrawable(PathParser.createPathFromPathData(icon.path), color, dp(size)).apply { setBounds(0, 0, dp(size), dp(size)) }

    fun text(value: CharSequence, size: Float = 13f, color: Int = palette.textSecondary, isBold: Boolean = false) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (isBold) typeface = Typeface.DEFAULT_BOLD
    }

    fun column(vararg views: View) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        for (view in views) addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun card(vararg views: View) = column(*views).apply {
        setPadding(dp(14), dp(6), dp(14), dp(6))
        background = box(palette.cardBg, 14, true)
    }

    private fun box(color: Int, radius: Int, hasBorder: Boolean) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (hasBorder) setStroke(1, palette.dividerLineColor)
    }

    /** An icon, a title with a detail below and, at the end, [end]. */
    fun row(icon: Icon, title: String, detail: String?, end: View? = null, onClick: (() -> Unit)? = null) = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(52)
        setPadding(0, dp(6), 0, dp(6))
        addView(ImageView(activity).apply { setImageDrawable(drawable(icon, palette.accentColor, 24)) }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(14) })
        val texts = column()
        if (title.isNotEmpty()) texts.addView(text(title, 15f, palette.textPrimary, true))
        if (!detail.isNullOrEmpty()) texts.addView(text(detail, 12.5f))
        addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (end != null) addView(end, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
        if (onClick != null) {
            setOnClickListener { onClick() }
            val ripple = TypedValue()
            activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
            setBackgroundResource(ripple.resourceId)
        }
    }

    fun switch(icon: Icon, title: String, detail: String, isOn: Boolean, onChanged: (Boolean) -> Unit): View {
        val mark = SwitchCompat(activity).apply {
            isChecked = isOn
            contentDescription = title
            setOnCheckedChangeListener { _, checked -> onChanged(checked) }
        }
        return row(icon, title, detail, mark) { mark.toggle() }
    }

    /** What it says and how far it is: [Progress.show] changes it without making it again. */
    inner class Progress(icon: Icon, title: String, onCancel: (() -> Unit)?) {
        private val detail = text("", 12.5f)
        private val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(palette.accentColor)
        }
        private val texts = column(text(title, 15f, palette.textPrimary, true), detail)
        val view: View = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
            addView(ImageView(activity).apply { setImageDrawable(drawable(icon, palette.accentColor, 24)) }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(14) })
            if (onCancel != null) texts.addView(bar)
            addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (onCancel != null) addView(ImageView(activity).apply {
                setImageDrawable(drawable(Icon.CLOSE, palette.textSecondary, 20))
                scaleType = ImageView.ScaleType.CENTER
                contentDescription = Texts.CANCEL.get()
                setOnClickListener { onCancel() }
            }, LinearLayout.LayoutParams(dp(44), dp(44)))
        }

        fun show(text: String, part: Float?) {
            detail.text = text
            bar.isIndeterminate = part == null
            if (part != null) bar.progress = (part * 1000).toInt()
        }
    }

    fun button(icon: Icon, label: String, onClick: () -> Unit) = TextView(activity).apply {
        text = label
        textSize = 13.5f
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(40)
        setTextColor(palette.textPrimary)
        setPadding(dp(12), dp(8), dp(14), dp(8))
        setCompoundDrawablesRelative(drawable(icon, palette.textPrimary, 18), null, null, null)
        compoundDrawablePadding = dp(8)
        background = box(palette.screenBg, 10, true)
        setOnClickListener { onClick() }
    }

    /** Those that do not fit go below. */
    fun buttons(vararg all: View) = ChipGroup(activity).apply {
        chipSpacingHorizontal = dp(8)
        chipSpacingVertical = dp(8)
        setPadding(0, dp(8), 0, dp(4))
        for (button in all) addView(button)
    }

    private class IconDrawable(private val path: Path, color: Int, private val size: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

        override fun draw(canvas: Canvas) {
            val saved = canvas.save()
            canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
            canvas.scale(bounds.width() / 24f, bounds.height() / 24f)
            canvas.drawPath(path, paint)
            canvas.restoreToCount(saved)
        }

        override fun getIntrinsicWidth(): Int = size
        override fun getIntrinsicHeight(): Int = size
        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(filter: ColorFilter?) {
            paint.colorFilter = filter
            invalidateSelf()
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
