

package com.sns.phone

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator

class EdgeLightingView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private var rotationAngle = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 14f
    }

    private val colors = intArrayOf(
        Color.parseColor("#00E676"), // Neon Green
        Color.parseColor("#00B0FF"), // Blue
        Color.parseColor("#FF4081"), // Pink
        Color.parseColor("#FFD600"), // Gold
        Color.parseColor("#00E676")
    )

    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 2800
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            rotationAngle = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val shader = SweepGradient(cx, cy, colors, null)
        val matrix = Matrix().apply { postRotate(rotationAngle, cx, cy) }
        shader.setLocalMatrix(matrix)
        paint.shader = shader

        val rect = RectF(7f, 7f, width - 7f, height - 7f)
        canvas.drawRoundRect(rect, 48f, 48f, paint)
    }
}


