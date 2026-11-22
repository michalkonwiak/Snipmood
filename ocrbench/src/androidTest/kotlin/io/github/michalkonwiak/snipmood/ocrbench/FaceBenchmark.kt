package io.github.michalkonwiak.snipmood.ocrbench

import android.graphics.BitmapFactory
import android.os.Debug
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs each face detector over a `snipmood-synth --faces` dataset and writes findings for `snipmood-eval`. */
@RunWith(AndroidJUnit4::class)
class FaceBenchmark {
	private val context = InstrumentationRegistry.getInstrumentation().context
	private val dataset = File(context.filesDir, "dataset")
	private val results = File(context.filesDir, "results").apply { mkdirs() }

	private fun asset(name: String): ByteArray = context.assets.open(name).use { it.readBytes() }

	@Test
	fun runEveryFaceEngineOverTheDataset() {
		val labels = JSONObject(File(dataset, "labels.json").readText()).getJSONArray("samples")
		val engines = listOf(
			{ MlKitFace() },
			{ YuNetFace(asset("yunet.onnx")) },
			{ UltraFace(asset("ultraface-rfb320.onnx")) },
		)
		for (create in engines) {
			System.gc()
			val baselineKb = Debug.getPss()
			create().use { run(it, labels, baselineKb) }
		}
	}

	private fun run(engine: FaceEngine, labels: JSONArray, baselineKb: Long) {
		val images = JSONArray()
		val timings = mutableListOf<Long>()
		var peakKb = Debug.getPss()
		BitmapFactory.decodeFile(File(dataset, "images/" + labels.getJSONObject(0).getString("name")).path)?.let { engine.detect(it) }
		for (i in 0 until labels.length()) {
			val name = labels.getJSONObject(i).getString("name")
			val bitmap = BitmapFactory.decodeFile(File(dataset, "images/$name").path) ?: error("cannot decode $name")
			val started = SystemClock.elapsedRealtimeNanos()
			val faces = engine.detect(bitmap)
			timings += (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000
			peakKb = maxOf(peakKb, Debug.getPss())
			val findings = JSONArray()
			for (face in faces) {
				val box = expandFace(face, EXPAND, bitmap.width, bitmap.height)
				findings.put(JSONObject().put("category", "FACE").put("box", JSONArray(listOf(box.left, box.top, box.right, box.bottom))))
			}
			images.put(JSONObject().put("image", name).put("findings", findings))
		}
		val sorted = timings.sorted()
		val report = JSONObject()
			.put("detector", engine.name)
			.put("device", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} API ${android.os.Build.VERSION.SDK_INT} ${android.os.Build.SUPPORTED_ABIS.first()}")
			.put("expand", EXPAND.toDouble())
			.put("median_ms", sorted[sorted.size / 2])
			.put("p90_ms", sorted[(sorted.size * 9) / 10])
			.put("pss_before_engine_mb", baselineKb / 1024)
			.put("peak_pss_mb", peakKb / 1024)
			.put("images", images)
		File(results, "${engine.name}.json").writeText(report.toString())
		assertTrue(images.length() == labels.length())
	}

	private companion object {
		const val EXPAND = 1.6f
	}
}
