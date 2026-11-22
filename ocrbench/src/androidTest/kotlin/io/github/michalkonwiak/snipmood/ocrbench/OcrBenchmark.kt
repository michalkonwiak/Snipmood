package io.github.michalkonwiak.snipmood.ocrbench

import android.graphics.BitmapFactory
import android.os.Debug
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.TextMatchers
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OcrBenchmark {
	private val instrumentation = InstrumentationRegistry.getInstrumentation()
	private val context = instrumentation.context
	private val files = context.filesDir
	private val dataset = File(files, "dataset")
	private val results = File(files, "results").apply { mkdirs() }

	private fun asset(name: String): ByteArray = context.assets.open(name).use { it.readBytes() }

	@Test
	fun runEveryEngineOverTheDataset() {
		val labels = JSONObject(File(dataset, "labels.json").readText()).getJSONArray("samples")
		val limit = InstrumentationRegistry.getArguments().getString("limit")?.toInt() ?: labels.length()
		// Engines are built one at a time so the memory figures belong to one engine.
		val engines = listOf(
			{ MlKitOcr() },
			{ PaddleOcr("pp-ocrv5-mobile-onnxruntime-1.32.0", asset("det.onnx"), asset("rec.onnx"), PaddleOcr.dictionaryFromYaml(String(asset("rec.yml")))) },
			{ PaddleOcr("pp-ocrv5-latin-mobile-onnxruntime-1.32.0", asset("det.onnx"), asset("rec-latin.onnx"), PaddleOcr.dictionaryFromYaml(String(asset("rec-latin.yml")))) },
		)
		for (create in engines) {
			System.gc()
			val baselineKb = Debug.getPss()
			create().use { run(it, labels, minOf(limit, labels.length()), baselineKb) }
		}
	}

	private fun run(engine: OcrEngine, labels: JSONArray, count: Int, baselineKb: Long) {
		val images = JSONArray()
		val timings = mutableListOf<Long>()
		var peakKb = Debug.getPss()
		BitmapFactory.decodeFile(File(dataset, "images/" + labels.getJSONObject(0).getString("name")).path)?.let { engine.recognize(it) }
		for (i in 0 until count) {
			val name = labels.getJSONObject(i).getString("name")
			val bitmap = BitmapFactory.decodeFile(File(dataset, "images/$name").path) ?: error("cannot decode $name")
			val size = ImageSize(bitmap.width, bitmap.height)
			val started = SystemClock.elapsedRealtimeNanos()
			val lines = engine.recognize(bitmap)
			val matches = lines.flatMap { TextMatchers.find(it, size) }
			timings += (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000
			val findings = JSONArray()
			for (m in matches) {
				findings.put(JSONObject().put("category", m.category.name).put("box", JSONArray(listOf(m.box.left, m.box.top, m.box.right, m.box.bottom))).put("text", m.text).put("confidence", m.confidence.name))
			}
			val recognized = JSONArray()
			for (line in lines) {
				val b = line.words
				recognized.put(JSONObject().put("text", line.text).put("box", JSONArray(listOf(b.minOf { it.box.left }, b.minOf { it.box.top }, b.maxOf { it.box.right }, b.maxOf { it.box.bottom }))))
			}
			peakKb = maxOf(peakKb, Debug.getPss())
			images.put(JSONObject().put("image", name).put("findings", findings).put("lines", recognized))
		}
		val sorted = timings.sorted()
		val report = JSONObject()
			.put("detector", engine.name)
			.put("device", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} API ${android.os.Build.VERSION.SDK_INT} ${android.os.Build.SUPPORTED_ABIS.first()}")
			.put("median_ms", sorted[sorted.size / 2])
			.put("p90_ms", sorted[(sorted.size * 9) / 10])
			.put("pss_before_engine_mb", baselineKb / 1024)
			.put("peak_pss_mb", peakKb / 1024)
			.put("images", images)
		File(results, "${engine.name}.json").writeText(report.toString())
		assertTrue(images.length() == count)
	}
}
