package com.github.keeganwitt.applist

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.roundToInt
import com.google.android.material.R as MaterialR

@RunWith(RobolectricTestRunner::class)
@Config(application = TestAppListApplication::class)
class AppListScrollbarTest {
    private lateinit var recyclerView: RecyclerView
    private lateinit var layoutManager: LinearLayoutManager
    private lateinit var scrollbar: AppListScrollbar
    private var itemCount = 20
    private var showLetter = true
    private var labelOverride: String? = null

    @Before
    fun setup() {
        val context =
            ContextThemeWrapper(
                ApplicationProvider.getApplicationContext<Context>(),
                MaterialR.style.Theme_Material3_DayNight,
            )
        recyclerView = RecyclerView(context)
        layoutManager = LinearLayoutManager(context)
        recyclerView.layoutManager = layoutManager
        val adapter =
            object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun onCreateViewHolder(
                    parent: ViewGroup,
                    viewType: Int,
                ): RecyclerView.ViewHolder {
                    val row = View(parent.context)
                    row.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(100f).roundToInt())
                    return object : RecyclerView.ViewHolder(row) {}
                }

                override fun onBindViewHolder(
                    holder: RecyclerView.ViewHolder,
                    position: Int,
                ) = Unit

                override fun getItemCount(): Int = this@AppListScrollbarTest.itemCount
            }
        recyclerView.adapter = adapter
        scrollbar =
            AppListScrollbar(recyclerView, adapter) {
                if (showLetter) labelOverride ?: ('A' + layoutManager.findFirstVisibleItemPosition()).toString() else null
            }
        recyclerView.addItemDecoration(scrollbar)
        recyclerView.addOnItemTouchListener(scrollbar)
        layoutList()
    }

    @Test
    fun `value bubble displays a version on one line and skips a blank label`() {
        val canvas = mockk<Canvas>(relaxed = true)
        val thumbX = recyclerView.width - dp(24f)
        assertTrue(touch(MotionEvent.ACTION_DOWN, thumbX, dp(24f)))

        labelOverride = "1.19.0\nbeta"
        scrollbar.onDrawOver(canvas, recyclerView, RecyclerView.State())
        verify(exactly = 1) { canvas.drawText("1.19.0 beta", any(), any(), any()) }

        labelOverride = " "
        scrollbar.onDrawOver(canvas, recyclerView, RecyclerView.State())
        verify(exactly = 1) { canvas.drawText(any<String>(), any(), any(), any()) }
        touch(MotionEvent.ACTION_CANCEL, thumbX, dp(24f))
    }

    @Test
    fun `drag changes the visible row and shows its letter until release`() {
        val canvas = mockk<Canvas>(relaxed = true)
        val thumbX = recyclerView.width - dp(24f)
        assertFalse(intercepts(MotionEvent.ACTION_DOWN, dp(100f), dp(24f)))
        assertFalse(intercepts(MotionEvent.ACTION_DOWN, thumbX, dp(100f)))
        assertFalse(intercepts(MotionEvent.ACTION_MOVE, thumbX, dp(24f)))
        assertTrue(touch(MotionEvent.ACTION_DOWN, thumbX, dp(24f)))
        scrollbar.onDrawOver(canvas, recyclerView, RecyclerView.State())
        verify(exactly = 1) { canvas.drawText("A", thumbX - dp(60f), any(), any()) }
        verify(exactly = 2) {
            canvas.drawRoundRect(
                match<RectF> { it.right == thumbX - dp(36f) && it.height() == dp(48f) },
                dp(24f),
                dp(24f),
                any(),
            )
        }

        touch(MotionEvent.ACTION_MOVE, thumbX, recyclerView.height / 2f)
        assertTrue(layoutManager.findFirstVisibleItemPosition() > 0)
        val visibleLetter = ('A' + layoutManager.findFirstVisibleItemPosition()).toString()
        scrollbar.onDrawOver(canvas, recyclerView, RecyclerView.State())
        verify(exactly = 1) { canvas.drawText(visibleLetter, any(), any(), any()) }

        showLetter = false
        scrollbar.onDrawOver(canvas, recyclerView, RecyclerView.State())
        showLetter = true
        touch(MotionEvent.ACTION_UP, thumbX, recyclerView.height / 2f)
        scrollbar.onDrawOver(canvas, recyclerView, RecyclerView.State())
        verify(exactly = 2) { canvas.drawText(any<String>(), any(), any(), any()) }
    }

    @Test
    fun `drag reaches both ends with the thumb on the left in RTL`() {
        recyclerView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val thumbX = dp(24f)
        assertTrue(touch(MotionEvent.ACTION_DOWN, thumbX, dp(24f)))
        val canvas = mockk<Canvas>(relaxed = true)
        scrollbar.onDrawOver(canvas, recyclerView, RecyclerView.State())
        verify { canvas.drawText("A", dp(84f), any(), any()) }
        touch(MotionEvent.ACTION_MOVE, thumbX, recyclerView.height.toFloat())
        layoutList()
        assertEquals(itemCount - 1, layoutManager.findLastVisibleItemPosition())
        touch(MotionEvent.ACTION_MOVE, thumbX, 0f)
        layoutList()
        assertEquals(0, layoutManager.findFirstCompletelyVisibleItemPosition())
        touch(MotionEvent.ACTION_CANCEL, thumbX, 0f)
    }

    @Test
    fun `list that fits on screen has no thumb to draw or drag`() {
        itemCount = 1
        recyclerView.adapter?.notifyDataSetChanged()
        layoutList()
        assertThumbUnavailable()
    }

    @Test
    fun `thumb disappears when the viewport becomes too short during a drag`() {
        val thumbX = recyclerView.width - dp(24f)
        assertTrue(touch(MotionEvent.ACTION_DOWN, thumbX, dp(24f)))
        layoutList(heightDp = 40f)
        touch(MotionEvent.ACTION_MOVE, thumbX, dp(32f))
        assertEquals(0, layoutManager.findFirstVisibleItemPosition())
        touch(MotionEvent.ACTION_CANCEL, thumbX, dp(32f))
        assertThumbUnavailable()
    }

    @Test
    fun `drag stops scrolling when filtered results fit on screen`() {
        val thumbX = recyclerView.width - dp(24f)
        assertTrue(touch(MotionEvent.ACTION_DOWN, thumbX, dp(24f)))
        itemCount = 1
        recyclerView.adapter?.notifyDataSetChanged()
        layoutList()
        touch(MotionEvent.ACTION_MOVE, thumbX, dp(500f))
        assertEquals(0, layoutManager.findFirstVisibleItemPosition())

        withTouch(MotionEvent.ACTION_POINTER_UP, thumbX, dp(500f)) { scrollbar.onTouchEvent(recyclerView, it) }
        touch(MotionEvent.ACTION_UP, thumbX, dp(500f))
        assertThumbUnavailable()
    }

    private fun assertThumbUnavailable() {
        val canvas = mockk<Canvas>(relaxed = true)
        scrollbar.onDrawOver(canvas, recyclerView, RecyclerView.State())
        verify(exactly = 0) { canvas.drawRoundRect(any(), any(), any(), any(), any(), any(), any()) }
        assertFalse(intercepts(MotionEvent.ACTION_DOWN, recyclerView.width - dp(24f), dp(24f)))
    }

    private fun layoutList(heightDp: Float = 600f) {
        val width = dp(360f).roundToInt()
        val height = dp(heightDp).roundToInt()
        recyclerView.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        recyclerView.layout(0, 0, width, height)
    }

    private fun dp(value: Float): Float = value * recyclerView.resources.displayMetrics.density

    private fun intercepts(
        action: Int,
        x: Float,
        y: Float,
    ): Boolean = withTouch(action, x, y) { scrollbar.onInterceptTouchEvent(recyclerView, it) }

    private fun touch(
        action: Int,
        x: Float,
        y: Float,
    ): Boolean = withTouch(action, x, y, recyclerView::dispatchTouchEvent)

    private fun <T> withTouch(
        action: Int,
        x: Float,
        y: Float,
        handle: (MotionEvent) -> T,
    ): T {
        val event = MotionEvent.obtain(0, 0, action, x, y, 0)
        return try {
            handle(event)
        } finally {
            event.recycle()
        }
    }
}
