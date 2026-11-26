package io.github.michalkonwiak.snipmood.detect

import android.content.Context
import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
import io.github.michalkonwiak.snipmood.core.IdentityMatcher
import io.github.michalkonwiak.snipmood.core.PrivacyRule
import io.github.michalkonwiak.snipmood.core.DetectionFailure
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.DetectionRuns
import io.github.michalkonwiak.snipmood.core.DetectorRef
import io.github.michalkonwiak.snipmood.core.DetectorResult
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import io.github.michalkonwiak.snipmood.core.TextMatchers
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** One detector. It reads the source bitmap and returns findings in source space. It never writes pixels. */
public interface Detector {
	public val ref: DetectorRef
	public val categories: Set<SensitiveCategory>

	public fun detect(source: Bitmap): List<DetectionFinding>
}

/** OCR with the ADR-0005 models, then the deterministic matchers in `core`. */
public class TextDetector(context: Context, phoneRegions: List<String>, rules: List<PrivacyRule> = emptyList()) : Detector {
	private val assets = context.applicationContext.assets
	private val phoneRegions = phoneRegions.toList()
	private val rules = rules.toList()

	override val ref: DetectorRef = REF
	override val categories: Set<SensitiveCategory> =
		if (rules.isEmpty()) TEXT_CATEGORIES else TEXT_CATEGORIES + SensitiveCategory.MY_IDENTITY_MATCH

	override fun detect(source: Bitmap): List<DetectionFinding> {
		fun asset(name: String): ByteArray = assets.open(name).use { it.readBytes() }
		val dictionary = PaddleTextRecognizer.dictionaryFromYaml(asset("rec-latin.yml").decodeToString())
		return PaddleTextRecognizer.open(asset("det.onnx"), asset("rec-latin.onnx"), dictionary).use { recognizer ->
			val bounds = ImageSize(source.width, source.height)
			val lines = recognizer.recognize(source)
			lines.zip(TextMatchers.findAll(lines, bounds, phoneRegions)).flatMap { (line, matches) ->
				val identity = IdentityMatcher.find(line, bounds, rules)
				val ordinary = matches.filterNot { it.box in identity }
				identity.map { DetectionFinding(FindingId.random(), SensitiveCategory.MY_IDENTITY_MATCH, it, DetectionConfidence.HIGH, ref) } +
					ordinary.map { DetectionFinding(FindingId.random(), it.category, it.box, it.confidence, ref) }
			}
		}
	}

	public companion object {
		public val REF: DetectorRef = DetectorRef("ocr.ppocrv5-latin-mobile", "det-a4319856.rec-78881130")
		private val TEXT_CATEGORIES = setOf(
			SensitiveCategory.ONE_TIME_CODE,
			SensitiveCategory.ACCOUNT_NUMBER,
			SensitiveCategory.CARD_NUMBER,
			SensitiveCategory.PESEL,
			SensitiveCategory.PASSWORD,
			SensitiveCategory.ADDRESS,
			SensitiveCategory.EMAIL,
			SensitiveCategory.PHONE,
			SensitiveCategory.URL,
			SensitiveCategory.INVITE_LINK,
			SensitiveCategory.HANDLE,
		)
	}
}

/**
 * Runs each detector on its own thread with a time limit and combines the results with [DetectionRuns.complete]. A
 * detector that throws or runs out of time becomes a failed result for its categories. Its thread is abandoned, not
 * killed, because native inference cannot be interrupted, and its late result is ignored.
 */
public class SmartHide(private val timeoutMillis: Long) : AutoCloseable {
	private val executor: ExecutorService = Executors.newCachedThreadPool { task ->
		Thread(task, "snipmood-detect").apply { isDaemon = true }
	}

	/**
	 * Runs every detector in [detectors] and blocks until each has finished or timed out. Call it off the main
	 * thread. The caller passes the whole list on each run, so no path can drop a detector.
	 */
	public fun run(source: Bitmap, detectors: List<Detector>): DetectionRun {
		val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
		val pending = detectors.map { detector -> detector to executor.submit<List<DetectionFinding>> { detector.detect(source) } }
		return try {
			val results = pending.map { (detector, future) ->
				val outcome = try {
					DetectorResult.Outcome.Found(future.get(maxOf(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS))
				} catch (_: TimeoutException) {
					DetectorResult.Outcome.Failed(DetectionFailure.TIMEOUT)
				} catch (_: ExecutionException) {
					DetectorResult.Outcome.Failed(DetectionFailure.ENGINE_ERROR)
				}
				DetectorResult(detector.ref, detector.categories, outcome)
			}
			DetectionRuns.complete(results)
		} finally {
			pending.forEach { (_, future) -> future.cancel(true) }
		}
	}

	override fun close() {
		executor.shutdownNow()
	}
}
