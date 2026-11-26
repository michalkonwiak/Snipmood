package io.github.michalkonwiak.snipmood.detect

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtLoggingLevel
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.DetectorRef
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import java.nio.FloatBuffer
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Finds faces with YuNet 2023mar (ADR-0005, decision 7) and proposes a square cover 1.6 times the face, so hair and
 * the rim of a round avatar are hidden too. Faces in avatars are reported as [SensitiveCategory.FACE], and `DetectionRuns.complete` joins them with the avatar
 * the avatar detector finds. `AVATAR`
 * stays unchecked, because an avatar without a face, such as a logo, is not found.
 */
public class FaceDetector(context: Context) : Detector {
	private val assets = context.applicationContext.assets

	override val ref: DetectorRef = REF
	override val categories: Set<SensitiveCategory> = setOf(SensitiveCategory.FACE)

	override fun detect(source: Bitmap): List<DetectionFinding> {
		val model = assets.open(MODEL).use { it.readBytes() }
		val env = OrtEnvironment.getEnvironment(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR)
		env.setTelemetry(false)
		val faces = OrtSession.SessionOptions().use { options ->
			options.setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR)
			env.createSession(model, options).use { session -> detectFaces(env, session, source) }
		}
		val bounds = ImageSize(source.width, source.height)
		return faces.mapNotNull { face ->
			FaceGeometry.cover(face, bounds)?.let { DetectionFinding(FindingId.random(), SensitiveCategory.FACE, it, DetectionConfidence.HIGH, ref) }
		}
	}

	/** Runs the 640 by 640 model over the source scaled to 640 wide, in tiles that overlap by a quarter. */
	private fun detectFaces(env: OrtEnvironment, session: OrtSession, source: Bitmap): List<FaceGeometry.Box> {
		val scale = SIZE.toFloat() / source.width
		val scaled = Bitmap.createScaledBitmap(source, SIZE, max(1, (source.height * scale).roundToInt()), true)
		val found = mutableListOf<FaceGeometry.Box>()
		val tile = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(tile)
		for (top in FaceGeometry.tileStarts(scaled.height, SIZE)) {
			if (Thread.currentThread().isInterrupted) throw InterruptedException()
			canvas.drawColor(Color.BLACK)
			val bottom = min(top + SIZE, scaled.height)
			canvas.drawBitmap(scaled, Rect(0, top, SIZE, bottom), Rect(0, 0, SIZE, bottom - top), null)
			for (box in runTile(env, session, tile)) {
				found += FaceGeometry.Box(box.left / scale, (box.top + top) / scale, box.right / scale, (box.bottom + top) / scale, box.score)
			}
		}
		return FaceGeometry.suppress(found, NMS_IOU)
	}

	/** Decoding follows OpenCV `FaceDetectorYN`: score = sqrt(cls * obj), boxes from stride offsets and exp sizes. */
	private fun runTile(env: OrtEnvironment, session: OrtSession, tile: Bitmap): List<FaceGeometry.Box> {
		val pixels = IntArray(SIZE * SIZE).also { tile.getPixels(it, 0, SIZE, 0, 0, SIZE, SIZE) }
		val plane = SIZE * SIZE
		val input = FloatBuffer.allocate(3 * plane)
		for (i in 0 until plane) {
			val p = pixels[i]
			input.put(i, (p and 0xFF).toFloat())
			input.put(plane + i, (p shr 8 and 0xFF).toFloat())
			input.put(2 * plane + i, (p shr 16 and 0xFF).toFloat())
		}
		return OnnxTensor.createTensor(env, input, longArrayOf(1, 3, SIZE.toLong(), SIZE.toLong())).use { tensor ->
			session.run(mapOf("input" to tensor)).use { result ->
				fun output(name: String): FloatArray =
					(result.get(name).get() as OnnxTensor).floatBuffer.let { buffer -> FloatArray(buffer.remaining()).also { buffer.get(it) } }
				buildList {
					for (stride in STRIDES) {
						val cls = output("cls_$stride")
						val obj = output("obj_$stride")
						val bbox = output("bbox_$stride")
						val columns = SIZE / stride
						for (index in cls.indices) {
							val score = sqrt(cls[index].coerceIn(0f, 1f) * obj[index].coerceIn(0f, 1f))
							if (score < SCORE_THRESHOLD) continue
							val cx = (index % columns + bbox[index * 4]) * stride
							val cy = (index / columns + bbox[index * 4 + 1]) * stride
							val w = exp(bbox[index * 4 + 2]) * stride
							val h = exp(bbox[index * 4 + 3]) * stride
							add(FaceGeometry.Box(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, score))
						}
					}
				}
			}
		}
	}

	public companion object {
		public val REF: DetectorRef = DetectorRef("face.yunet", "2023mar-8f2383e4")
		private const val MODEL = "yunet.onnx"
		private const val SIZE = 640
		private val STRIDES = intArrayOf(8, 16, 32)
		private const val SCORE_THRESHOLD = 0.6f
		private const val NMS_IOU = 0.3f
	}
}

/** Pure geometry for [FaceDetector], kept apart so it can be tested without a model. */
internal object FaceGeometry {
	const val EXPAND = 1.6f

	data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float, val score: Float) {
		val width: Float get() = right - left
		val height: Float get() = bottom - top
	}

	/** Tile tops that cover [length] with tiles of [size], overlapping by a quarter. The last tile ends at the edge. */
	fun tileStarts(length: Int, size: Int): List<Int> {
		if (length <= size) return listOf(0)
		val step = size * 3 / 4
		val starts = generateSequence(0) { it + step }.takeWhile { it + size < length }.toMutableList()
		starts += length - size
		return starts
	}

	fun suppress(boxes: List<Box>, threshold: Float): List<Box> {
		val kept = mutableListOf<Box>()
		for (candidate in boxes.sortedByDescending { it.score }) {
			if (kept.none { iou(it, candidate) > threshold }) kept += candidate
		}
		return kept
	}

	fun iou(a: Box, b: Box): Float {
		val w = max(0f, min(a.right, b.right) - max(a.left, b.left))
		val h = max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
		val inter = w * h
		val union = a.width * a.height + b.width * b.height - inter
		return if (union <= 0f) 0f else inter / union
	}

	/** A square [EXPAND] times the longer side of the face, centered on it and clipped to the image. */
	fun cover(face: Box, bounds: ImageSize): PixelRect? {
		val side = max(face.width, face.height) * EXPAND
		val cx = (face.left + face.right) / 2
		val cy = (face.top + face.bottom) / 2
		return PixelRect.within(
			bounds,
			(cx - side / 2).toInt().coerceAtLeast(0),
			(cy - side / 2).toInt().coerceAtLeast(0),
			kotlin.math.ceil(cx + side / 2).toInt().coerceAtMost(bounds.width),
			kotlin.math.ceil(cy + side / 2).toInt().coerceAtMost(bounds.height),
		)
	}
}
