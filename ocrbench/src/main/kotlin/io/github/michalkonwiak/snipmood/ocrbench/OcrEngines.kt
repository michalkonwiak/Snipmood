package io.github.michalkonwiak.snipmood.ocrbench

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import android.graphics.Rect
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.RecognizedLine
import io.github.michalkonwiak.snipmood.core.RecognizedWord
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

interface OcrEngine : AutoCloseable {
	val name: String

	fun recognize(bitmap: Bitmap): List<RecognizedLine>
}

class MlKitOcr : OcrEngine {
	override val name = "mlkit-text-recognition-16.0.1-bundled"
	private val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

	override fun recognize(bitmap: Bitmap): List<RecognizedLine> {
		val size = ImageSize(bitmap.width, bitmap.height)
		val text = Tasks.await(client.process(InputImage.fromBitmap(bitmap, 0)))
		return text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
			val words = line.elements.mapNotNull { element -> element.boundingBox?.toPixelRect(size)?.let { RecognizedWord(element.text, it) } }
			words.takeIf { it.isNotEmpty() }?.let(::RecognizedLine)
		}
	}

	override fun close() = client.close()
}

class PaddleOcr(
	override val name: String,
	detModel: ByteArray,
	recModel: ByteArray,
	private val dictionary: List<String>,
) : OcrEngine {
	private val env = OrtEnvironment.getEnvironment()
	private val det: OrtSession = env.createSession(detModel, OrtSession.SessionOptions())
	private val rec: OrtSession = env.createSession(recModel, OrtSession.SessionOptions())

	override fun recognize(bitmap: Bitmap): List<RecognizedLine> {
		val size = ImageSize(bitmap.width, bitmap.height)
		return detectBoxes(bitmap).mapNotNull { box -> recognizeLine(bitmap, box, size) }
	}

	private fun detectBoxes(bitmap: Bitmap): List<Rect> {
		val scale = DET_LONG_SIDE.toFloat() / max(bitmap.width, bitmap.height)
		val w = max(32, ((bitmap.width * scale) / 32f).roundToInt() * 32)
		val h = max(32, ((bitmap.height * scale) / 32f).roundToInt() * 32)
		val input = normalized(Bitmap.createScaledBitmap(bitmap, w, h, true), DET_MEAN, DET_STD)
		val probabilities = OnnxTensor.createTensor(env, input, longArrayOf(1, 3, h.toLong(), w.toLong())).use { tensor ->
			det.run(mapOf("x" to tensor)).use { result -> (result[0] as OnnxTensor).floatBuffer.let { buffer -> FloatArray(buffer.remaining()).also { buffer.get(it) } } }
		}
		val visited = BooleanArray(w * h)
		val boxes = mutableListOf<Rect>()
		val queue = IntArray(w * h)
		for (start in 0 until w * h) {
			if (visited[start] || probabilities[start] < DET_THRESHOLD) continue
			var head = 0
			var tail = 0
			queue[tail++] = start
			visited[start] = true
			var left = w
			var top = h
			var right = 0
			var bottom = 0
			var sum = 0f
			while (head < tail) {
				val index = queue[head++]
				val x = index % w
				val y = index / w
				left = min(left, x); right = max(right, x); top = min(top, y); bottom = max(bottom, y)
				sum += probabilities[index]
				for (neighbor in intArrayOf(index - 1, index + 1, index - w, index + w)) {
					if (neighbor < 0 || neighbor >= w * h || visited[neighbor] || probabilities[neighbor] < DET_THRESHOLD) continue
					if ((neighbor == index - 1 && x == 0) || (neighbor == index + 1 && x == w - 1)) continue
					visited[neighbor] = true
					queue[tail++] = neighbor
				}
			}
			val boxWidth = right - left + 1
			val boxHeight = bottom - top + 1
			if (min(boxWidth, boxHeight) < 3 || sum / tail < BOX_THRESHOLD) continue
			val expand = boxWidth * boxHeight * UNCLIP_RATIO / (2f * (boxWidth + boxHeight))
			val sx = bitmap.width.toFloat() / w
			val sy = bitmap.height.toFloat() / h
			boxes += Rect(
				((left - expand) * sx).toInt().coerceIn(0, bitmap.width - 1),
				((top - expand) * sy).toInt().coerceIn(0, bitmap.height - 1),
				((right + 1 + expand) * sx).toInt().coerceIn(1, bitmap.width),
				((bottom + 1 + expand) * sy).toInt().coerceIn(1, bitmap.height),
			)
		}
		return boxes.sortedWith(compareBy({ it.top }, { it.left }))
	}

	private fun recognizeLine(bitmap: Bitmap, box: Rect, size: ImageSize): RecognizedLine? {
		if (box.width() < 2 || box.height() < 2) return null
		val crop = Bitmap.createBitmap(bitmap, box.left, box.top, box.width(), box.height())
		val width = min(REC_MAX_WIDTH, max(REC_HEIGHT, ceil(REC_HEIGHT * box.width().toFloat() / box.height()).toInt()))
		val input = normalized(Bitmap.createScaledBitmap(crop, width, REC_HEIGHT, true), REC_MEAN, REC_STD)
		val (steps, classes, scores) = OnnxTensor.createTensor(env, input, longArrayOf(1, 3, REC_HEIGHT.toLong(), width.toLong())).use { tensor ->
			rec.run(mapOf("x" to tensor)).use { result ->
				val output = result[0] as OnnxTensor
				val shape = output.info.shape
				val buffer = output.floatBuffer
				Triple(shape[1].toInt(), shape[2].toInt(), FloatArray(buffer.remaining()).also { buffer.get(it) })
			}
		}
		val chars = mutableListOf<Pair<String, Int>>()
		var previous = -1
		for (t in 0 until steps) {
			var best = 0
			var bestScore = Float.NEGATIVE_INFINITY
			for (c in 0 until classes) {
				val s = scores[t * classes + c]
				if (s > bestScore) { bestScore = s; best = c }
			}
			if (best != 0 && best != previous) {
				val symbol = if (best == classes - 1) " " else dictionary.getOrNull(best - 1) ?: ""
				chars += symbol to t
			}
			previous = best
		}
		val stepWidth = box.width().toFloat() / steps
		// CTC emits each character near its center, so a word spans from half a character before
		// its first peak to half a character after its last one. Without this the box cuts glyph edges.
		val glyphSteps = chars.filter { it.first.isNotBlank() }.map { it.second }
		val charWidth = if (glyphSteps.size >= 2) (glyphSteps.last() - glyphSteps.first()) * stepWidth / (glyphSteps.size - 1) else box.height() / 2f
		val words = mutableListOf<RecognizedWord>()
		var current = StringBuilder()
		var firstStep = -1
		var lastStep = -1
		fun flush() {
			if (current.isNotEmpty()) {
				val left = max(box.left, box.left + ((firstStep + 0.5f) * stepWidth - charWidth / 2).toInt())
				val right = min(box.right, box.left + ceil((lastStep + 0.5f) * stepWidth + charWidth / 2).toInt())
				PixelRect.within(size, left, box.top, right, box.bottom)?.let { words += RecognizedWord(current.toString(), it) }
			}
			current = StringBuilder()
			firstStep = -1
		}
		for ((symbol, step) in chars) {
			if (symbol.isBlank()) { flush(); continue }
			if (firstStep < 0) firstStep = step
			lastStep = step
			current.append(symbol)
		}
		flush()
		return words.takeIf { it.isNotEmpty() }?.let(::RecognizedLine)
	}

	private fun normalized(image: Bitmap, mean: FloatArray, std: FloatArray): FloatBuffer {
		val w = image.width
		val h = image.height
		val pixels = IntArray(w * h).also { image.getPixels(it, 0, w, 0, 0, w, h) }
		val buffer = FloatBuffer.allocate(3 * w * h)
		val plane = w * h
		for (i in 0 until plane) {
			val p = pixels[i]
			val b = (p and 0xFF) / 255f
			val g = (p shr 8 and 0xFF) / 255f
			val r = (p shr 16 and 0xFF) / 255f
			buffer.put(i, (b - mean[0]) / std[0])
			buffer.put(plane + i, (g - mean[1]) / std[1])
			buffer.put(2 * plane + i, (r - mean[2]) / std[2])
		}
		return buffer
	}

	override fun close() {
		det.close()
		rec.close()
	}

	companion object {
		private const val DET_LONG_SIDE = 960
		private const val DET_THRESHOLD = 0.3f
		private const val BOX_THRESHOLD = 0.6f
		private const val UNCLIP_RATIO = 1.5f
		private const val REC_HEIGHT = 48
		private const val REC_MAX_WIDTH = 3200
		private val DET_MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
		private val DET_STD = floatArrayOf(0.229f, 0.224f, 0.225f)
		private val REC_MEAN = floatArrayOf(0.5f, 0.5f, 0.5f)
		private val REC_STD = floatArrayOf(0.5f, 0.5f, 0.5f)

		fun dictionaryFromYaml(yaml: String): List<String> {
			val lines = yaml.lines()
			val start = lines.indexOfFirst { it.trim() == "character_dict:" }
			require(start >= 0) { "no character_dict in rec.yml" }
			return lines.drop(start + 1).takeWhile { it.startsWith("  - ") || it == "  -" }.map { line ->
				val value = line.removePrefix("  -").removePrefix(" ")
				when {
					value.length >= 2 && value.startsWith("'") && value.endsWith("'") -> value.substring(1, value.length - 1).replace("''", "'")
					value.length >= 2 && value.startsWith("\"") && value.endsWith("\"") -> value.substring(1, value.length - 1).replace("\\\"", "\"").replace("\\\\", "\\")
					else -> value
				}
			}
		}
	}
}

private fun Rect.toPixelRect(size: ImageSize): PixelRect? = PixelRect.within(size, left, top, right, bottom)
