package com.github.keeganwitt.applist

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import com.google.android.material.R as MaterialR

internal class AppListScrollbar(
    recyclerView: RecyclerView,
    private val adapter: RecyclerView.Adapter<*>,
    private val visibleLabel: () -> String?,
) : RecyclerView.ItemDecoration(),
    RecyclerView.OnItemTouchListener {
    private val metrics = recyclerView.resources.displayMetrics
    private val thumbColor = MaterialColors.getColor(recyclerView, MaterialR.attr.colorOutline)
    private val bubbleColor = MaterialColors.getColor(recyclerView, MaterialR.attr.colorSurfaceContainerLowest)
    private val labelColor = MaterialColors.getColor(recyclerView, MaterialR.attr.colorOnSurface)
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val outlinePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MaterialColors.getColor(recyclerView, MaterialR.attr.colorOutlineVariant)
            style = Paint.Style.STROKE
            strokeWidth = metrics.density
        }
    private val bubbleBounds = RectF()
    private val edgeInset = 24 * metrics.density
    private val thumbHalfWidth = 2 * metrics.density
    private val thumbHalfHeight = 24 * metrics.density
    private val bubbleRadius = 24 * metrics.density
    private val bubbleGap = 36 * metrics.density
    private val labelPadding = 10 * metrics.density
    private val labelSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 22f, metrics)
    private var dragOffset: Float? = null

    override fun onDrawOver(
        canvas: Canvas,
        parent: RecyclerView,
        state: RecyclerView.State,
    ) {
        val scrollDistance = scrollDistance(parent)
        if (scrollDistance <= 0 || thumbTravel(parent) <= 0) return

        val x = thumbX(parent)
        val y = thumbY(parent, scrollDistance)
        paint.color = thumbColor
        canvas.drawRoundRect(
            x - thumbHalfWidth,
            y - thumbHalfHeight,
            x + thumbHalfWidth,
            y + thumbHalfHeight,
            thumbHalfWidth,
            thumbHalfWidth,
            paint,
        )

        if (dragOffset == null) return
        val label = visibleLabel()?.takeUnless(String::isBlank) ?: return
        paint.textSize = labelSize
        val availableTextWidth = (parent.width - edgeInset - bubbleGap - 3 * labelPadding).coerceAtLeast(0f)
        val text =
            TextUtils
                .ellipsize(label.replace('\n', ' ').replace('\r', ' '), paint, availableTextWidth, TextUtils.TruncateAt.END)
                .toString()
        val bubbleHalfWidth = maxOf(bubbleRadius, paint.measureText(text) / 2 + labelPadding)
        val direction = if (parent.layoutDirection == View.LAYOUT_DIRECTION_RTL) 1 else -1
        val bubbleX = x + direction * (bubbleHalfWidth + bubbleGap)
        bubbleBounds.set(
            bubbleX - bubbleHalfWidth,
            y - bubbleRadius,
            bubbleX + bubbleHalfWidth,
            y + bubbleRadius,
        )
        paint.color = bubbleColor
        canvas.drawRoundRect(bubbleBounds, bubbleRadius, bubbleRadius, paint)
        canvas.drawRoundRect(bubbleBounds, bubbleRadius, bubbleRadius, outlinePaint)
        paint.color = labelColor
        canvas.drawText(text, bubbleX, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    override fun onInterceptTouchEvent(
        recyclerView: RecyclerView,
        event: MotionEvent,
    ): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return false
        val scrollDistance = scrollDistance(recyclerView)
        if (scrollDistance <= 0 || thumbTravel(recyclerView) <= 0) return false

        val offset = event.y - thumbY(recyclerView, scrollDistance)
        if (abs(offset) > thumbHalfHeight || abs(event.x - thumbX(recyclerView)) > 16 * metrics.density) return false

        dragOffset = offset
        recyclerView.requestDisallowInterceptTouchEvent(true)
        recyclerView.invalidate()
        return true
    }

    override fun onTouchEvent(
        recyclerView: RecyclerView,
        event: MotionEvent,
    ) {
        val offset = dragOffset ?: return
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val travel = thumbTravel(recyclerView)
                val scrollDistance = scrollDistance(recyclerView)
                if (travel <= 0 || scrollDistance <= 0) return
                val fraction = ((event.y - offset - thumbHalfHeight) / travel).coerceIn(0f, 1f)
                when (fraction) {
                    0f -> {
                        recyclerView.scrollToPosition(0)
                    }

                    1f -> {
                        recyclerView.scrollToPosition(adapter.itemCount - 1)
                    }

                    else -> {
                        val targetOffset = (fraction * scrollDistance).roundToInt()
                        recyclerView.scrollBy(0, targetOffset - recyclerView.computeVerticalScrollOffset())
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> {
                dragOffset = null
                recyclerView.invalidate()
            }
        }
    }

    override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) = Unit

    private fun scrollDistance(view: RecyclerView): Int = view.computeVerticalScrollRange() - view.computeVerticalScrollExtent()

    private fun thumbTravel(view: RecyclerView): Float = view.height - 2 * thumbHalfHeight

    private fun thumbX(view: RecyclerView): Float =
        if (view.layoutDirection == View.LAYOUT_DIRECTION_RTL) edgeInset else view.width - edgeInset

    private fun thumbY(
        view: RecyclerView,
        scrollDistance: Int,
    ): Float {
        val fraction = (view.computeVerticalScrollOffset().toFloat() / scrollDistance).coerceIn(0f, 1f)
        return thumbHalfHeight + thumbTravel(view) * fraction
    }
}

internal fun AppItemUiModel.scrollbarLabel(
    field: AppInfoField,
    locale: Locale,
    formatMonthYear: (Long) -> String,
): String? {
    if (field.isDate) return scrollbarTimestamp?.let(formatMonthYear) ?: infoText
    if (field.isSize) return infoText

    val text =
        when (field) {
            AppInfoField.APP_NAME -> appName

            AppInfoField.PACKAGE_NAME -> packageName

            AppInfoField.VERSION,
            AppInfoField.MIN_SDK,
            AppInfoField.TARGET_SDK,
            AppInfoField.GRANTED_PERMISSIONS,
            AppInfoField.REQUESTED_PERMISSIONS,
            -> return infoText

            else -> return null
        }.trimStart()
    if (text.isEmpty()) return "#"
    val initial = text.codePointAt(0)
    return if (Character.isLetterOrDigit(initial)) {
        text.substring(0, Character.charCount(initial)).uppercase(locale)
    } else {
        "#"
    }
}
