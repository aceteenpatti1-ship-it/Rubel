package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import org.json.JSONObject

object BrowserVisionAnnotator {

    /**
     * Draws Set-of-Mark (SoM) colored bounding boxes and numbered badges ([0], [1], ...)
     * onto a scaled screenshot of the WebView using DOM viewport bounding rects.
     */
    fun annotateBitmap(source: Bitmap, domSnapshotJson: String): Bitmap {
        val annotated = source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
        runCatching {
            val obj = JSONObject(domSnapshotJson)
            val vw = obj.optDouble("viewportWidth", 0.0).toFloat()
            val vh = obj.optDouble("viewportHeight", 0.0).toFloat()
            val elements = obj.optJSONArray("elements") ?: return@runCatching
            if (vw <= 0f || vh <= 0f || elements.length() == 0) return@runCatching

            val scaleX = annotated.width.toFloat() / vw
            val scaleY = annotated.height.toFloat() / vh
            val canvas = Canvas(annotated)

            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.2f
            }
            val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
            }

            val palette = intArrayOf(
                Color.rgb(16, 185, 129),  // Emerald
                Color.rgb(37, 99, 235),   // Blue
                Color.rgb(217, 119, 6),   // Amber
                Color.rgb(147, 51, 234),  // Purple
                Color.rgb(225, 29, 72)    // Rose
            )

            for (i in 0 until elements.length()) {
                val item = elements.optJSONObject(i) ?: continue
                val rectArr = item.optJSONArray("rect") ?: continue
                if (rectArr.length() < 4) continue

                val left = rectArr.optDouble(0).toFloat() * scaleX
                val top = rectArr.optDouble(1).toFloat() * scaleY
                val right = rectArr.optDouble(2).toFloat() * scaleX
                val bottom = rectArr.optDouble(3).toFloat() * scaleY

                if (right <= 0f || bottom <= 0f || left >= annotated.width || top >= annotated.height) continue

                val idx = item.optInt("i", i)
                val color = palette[idx % palette.size]
                boxPaint.color = color
                badgeBgPaint.color = color

                val clampedLeft = left.coerceIn(1f, annotated.width - 2f)
                val clampedTop = top.coerceIn(1f, annotated.height - 2f)
                val clampedRight = right.coerceIn(clampedLeft + 2f, annotated.width - 1f)
                val clampedBottom = bottom.coerceIn(clampedTop + 2f, annotated.height - 1f)

                canvas.drawRect(clampedLeft, clampedTop, clampedRight, clampedBottom, boxPaint)

                val label = idx.toString()
                val textWidth = textPaint.measureText(label)
                val badgeW = textWidth + 10f
                val badgeH = 22f
                val badgeLeft = clampedLeft.coerceIn(0f, (annotated.width - badgeW).coerceAtLeast(0f))
                val badgeTop = (clampedTop - badgeH + 4f).coerceIn(0f, (annotated.height - badgeH).coerceAtLeast(0f))

                canvas.drawRoundRect(
                    RectF(badgeLeft, badgeTop, badgeLeft + badgeW, badgeTop + badgeH),
                    5f,
                    5f,
                    badgeBgPaint
                )
                canvas.drawText(label, badgeLeft + 5f, badgeTop + 16.5f, textPaint)
            }
        }
        return annotated
    }
}
