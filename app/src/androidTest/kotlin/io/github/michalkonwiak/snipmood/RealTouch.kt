package io.github.michalkonwiak.snipmood

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.test.platform.app.InstrumentationRegistry

/**
 * Touch input sent through the system, like a finger on the screen: each event goes through the window and the whole
 * view hierarchy. Compose's own test input skips that path, so these helpers catch what only a phone would show.
 * Points are in window coordinates.
 */
object RealTouch {
	private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

	fun drag(from: Offset, to: Offset, steps: Int = 20, stepMillis: Long = 16, whileHeld: () -> Unit = {}) {
		val down = SystemClock.uptimeMillis()
		send(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, from.x, from.y, 0))
		for (i in 1..steps) {
			val p = from + (to - from) * (i / steps.toFloat())
			send(MotionEvent.obtain(down, down + i * stepMillis, MotionEvent.ACTION_MOVE, p.x, p.y, 0))
		}
		// A still finger sends no events, so anything that happens now comes from the app itself.
		whileHeld()
		send(MotionEvent.obtain(down, down + (steps + 1) * stepMillis, MotionEvent.ACTION_UP, to.x, to.y, 0))
	}

	/** Two fingers that start [startGap] apart around [center] and spread horizontally to [endGap]. */
	fun pinch(center: Offset, startGap: Float, endGap: Float, steps: Int = 20, stepMillis: Long = 16) {
		val down = SystemClock.uptimeMillis()
		fun points(gap: Float) = listOf(center - Offset(gap / 2, 0f), center + Offset(gap / 2, 0f))
		send(event(down, down, MotionEvent.ACTION_DOWN, points(startGap).take(1)))
		send(event(down, down + 8, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), points(startGap)))
		for (i in 1..steps) {
			val gap = startGap + (endGap - startGap) * (i / steps.toFloat())
			send(event(down, down + 8 + i * stepMillis, MotionEvent.ACTION_MOVE, points(gap)))
		}
		val end = down + 8 + (steps + 1) * stepMillis
		send(event(down, end, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), points(endGap)))
		send(event(down, end + 8, MotionEvent.ACTION_UP, points(endGap).take(1)))
	}

	private fun event(down: Long, time: Long, action: Int, points: List<Offset>): MotionEvent {
		val properties = Array(points.size) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
		val coords = Array(points.size) { i -> MotionEvent.PointerCoords().apply { x = points[i].x; y = points[i].y; pressure = 1f; size = 1f } }
		return MotionEvent.obtain(down, time, action, points.size, properties, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
	}

	private fun send(event: MotionEvent) {
		event.source = InputDevice.SOURCE_TOUCHSCREEN
		instrumentation.sendPointerSync(event)
		event.recycle()
	}
}
