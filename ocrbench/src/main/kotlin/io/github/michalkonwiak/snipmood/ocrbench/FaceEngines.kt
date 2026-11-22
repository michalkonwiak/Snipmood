package io.github.michalkonwiak.snipmood.ocrbench

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtLoggingLevel
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.nio.FloatBuffer
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A face detector under evaluation. Boxes are in source pixels, before any expansion. */
interface FaceEngine : AutoCloseable {
	val name: String

	fun detect(bitmap: Bitmap): List<RectF>
}

/** Grows a face box around its center so the cover also hides hair and the edge of a round avatar. */
fun expandFace(box: RectF, factor: Float, width: Int, height: Int): Rect {
	val side = max(box.width(), box.height()) * factor
	val cx = box.centerX()
	val cy = box.centerY()
	return Rect(
		(cx - side / 2).roundToInt().coerceIn(0, width - 1),
		(cy - side / 2).roundToInt().coerceIn(0, height - 1),
		(cx + side / 2).roundToInt().coerceIn(1, width),
		(cy + side / 2).roundToInt().coerceIn(1, height),
	)
}

/**
 * Runs a fixed-size model over the image in overlapping tiles. The image is first scaled so its width is
 * [scaledWidth]. Tiles shorter than the model input are padded with black.
 */
private fun tiles(bitmap: Bitmap, scaledWidth: Int, tileW: Int, tileH: Int, detectTile: (Bitmap) -> List<Pair<RectF, Float>>): List<Pair<RectF, Float>> {
	val scale = scaledWidth.toFloat() / bitmap.width
	val scaled = Bitmap.createScaledBitmap(bitmap, scaledWidth, max(1, (bitmap.height * scale).roundToInt()), true)
	val stepX = max(1, tileW * 3 / 4)
	val stepY = max(1, tileH * 3 / 4)
	val found = mutableListOf<Pair<RectF, Float>>()
	var y = 0
	while (true) {
		var x = 0
		while (true) {
			val tile = Bitmap.createBitmap(tileW, tileH, Bitmap.Config.ARGB_8888)
			Canvas(tile).apply {
				drawColor(Color.BLACK)
				drawBitmap(scaled, Rect(x, y, min(x + tileW, scaled.width), min(y + tileH, scaled.height)), Rect(0, 0, min(tileW, scaled.width - x), min(tileH, scaled.height - y)), null)
			}
			for ((box, score) in detectTile(tile)) {
				found += RectF((box.left + x) / scale, (box.top + y) / scale, (box.right + x) / scale, (box.bottom + y) / scale) to score
			}
			if (x + tileW >= scaled.width) break
			x += stepX
		}
		if (y + tileH >= scaled.height) break
		y += stepY
	}
	return nms(found, 0.3f)
}

private fun nms(boxes: List<Pair<RectF, Float>>, threshold: Float): List<Pair<RectF, Float>> {
	val kept = mutableListOf<Pair<RectF, Float>>()
	for (candidate in boxes.sortedByDescending { it.second }) {
		if (kept.none { iou(it.first, candidate.first) > threshold }) kept += candidate
	}
	return kept
}

private fun iou(a: RectF, b: RectF): Float {
	val w = max(0f, min(a.right, b.right) - max(a.left, b.left))
	val h = max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
	val inter = w * h
	val union = a.width() * a.height() + b.width() * b.height() - inter
	return if (union <= 0f) 0f else inter / union
}

private fun planes(image: Bitmap, rgb: Boolean, transform: (Int) -> Float): FloatBuffer {
	val w = image.width
	val h = image.height
	val pixels = IntArray(w * h).also { image.getPixels(it, 0, w, 0, 0, w, h) }
	val plane = w * h
	val buffer = FloatBuffer.allocate(3 * plane)
	for (i in 0 until plane) {
		val p = pixels[i]
		val r = p shr 16 and 0xFF
		val g = p shr 8 and 0xFF
		val b = p and 0xFF
		buffer.put(i, transform(if (rgb) r else b))
		buffer.put(plane + i, transform(g))
		buffer.put(2 * plane + i, transform(if (rgb) b else r))
	}
	return buffer
}

private fun session(env: OrtEnvironment, model: ByteArray): OrtSession =
	env.createSession(model, OrtSession.SessionOptions().apply { setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR) })

/** YuNet 2023mar (OpenCV Zoo, MIT). Decoding follows OpenCV `FaceDetectorYN`: score = sqrt(cls * obj). */
class YuNetFace(model: ByteArray, private val threshold: Float = 0.6f) : FaceEngine {
	override val name = "yunet-2023mar-onnxruntime-1.32.0"
	private val env = OrtEnvironment.getEnvironment(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR).also { it.setTelemetry(false) }
	private val net = session(env, model)

	override fun detect(bitmap: Bitmap): List<RectF> = tiles(bitmap, SCALED_WIDTH, SIZE, SIZE) { tile ->
		val input = planes(tile, rgb = false) { it.toFloat() }
		OnnxTensor.createTensor(env, input, longArrayOf(1, 3, SIZE.toLong(), SIZE.toLong())).use { tensor ->
			net.run(mapOf("input" to tensor)).use { result ->
				fun out(name: String): FloatArray = (result.get(name).get() as OnnxTensor).floatBuffer.let { b -> FloatArray(b.remaining()).also { b.get(it) } }
				buildList {
					for (stride in intArrayOf(8, 16, 32)) {
						val cls = out("cls_$stride")
						val obj = out("obj_$stride")
						val bbox = out("bbox_$stride")
						val cols = SIZE / stride
						for (index in cls.indices) {
							val score = sqrt(cls[index].coerceIn(0f, 1f) * obj[index].coerceIn(0f, 1f))
							if (score < threshold) continue
							val cx = (index % cols + bbox[index * 4]) * stride
							val cy = (index / cols + bbox[index * 4 + 1]) * stride
							val w = exp(bbox[index * 4 + 2]) * stride
							val h = exp(bbox[index * 4 + 3]) * stride
							add(RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2) to score)
						}
					}
				}
			}
		}
	}.map { it.first }

	override fun close() = net.close()

	companion object {
		private const val SIZE = 640
		private const val SCALED_WIDTH = 640
	}
}

/** UltraFace RFB-320 with built-in postprocessing (MIT). Input 320 by 240, RGB, (x - 127) / 128. */
class UltraFace(model: ByteArray, private val threshold: Float = 0.7f) : FaceEngine {
	override val name = "ultraface-rfb320-onnxruntime-1.32.0"
	private val env = OrtEnvironment.getEnvironment(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR).also { it.setTelemetry(false) }
	private val net = session(env, model)

	override fun detect(bitmap: Bitmap): List<RectF> = tiles(bitmap, SCALED_WIDTH, WIDTH, HEIGHT) { tile ->
		val input = planes(tile, rgb = true) { (it - 127f) / 128f }
		OnnxTensor.createTensor(env, input, longArrayOf(1, 3, HEIGHT.toLong(), WIDTH.toLong())).use { tensor ->
			net.run(mapOf("input" to tensor)).use { result ->
				val scores = (result.get("scores").get() as OnnxTensor).floatBuffer.let { b -> FloatArray(b.remaining()).also { b.get(it) } }
				val boxes = (result.get("boxes").get() as OnnxTensor).floatBuffer.let { b -> FloatArray(b.remaining()).also { b.get(it) } }
				(0 until scores.size / 2).mapNotNull { i ->
					val score = scores[i * 2 + 1]
					if (score < threshold) return@mapNotNull null
					RectF(boxes[i * 4] * WIDTH, boxes[i * 4 + 1] * HEIGHT, boxes[i * 4 + 2] * WIDTH, boxes[i * 4 + 3] * HEIGHT) to score
				}
			}
		}
	}.map { it.first }

	override fun close() = net.close()

	companion object {
		private const val WIDTH = 320
		private const val HEIGHT = 240
		private const val SCALED_WIDTH = 640
	}
}

/** ML Kit face detection, bundled model, fast mode. A baseline only: it is not open source and sends usage metrics. */
class MlKitFace : FaceEngine {
	override val name = "mlkit-face-detection-bundled"
	private val client = FaceDetection.getClient(
		FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).setMinFaceSize(0.02f).build(),
	)

	override fun detect(bitmap: Bitmap): List<RectF> =
		Tasks.await(client.process(InputImage.fromBitmap(bitmap, 0))).map { RectF(it.boundingBox) }

	override fun close() = client.close()
}
