package io.github.michalkonwiak.snipmood

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.settings.AppSettings
import java.io.File
import androidx.test.filters.SdkSuppress
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaveTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val exportsDir = File(context.cacheDir, "exports")
	private val inserted = mutableListOf<Uri>()

	@Before
	fun setUp() {
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
		exportsDir.deleteRecursively()
		AppSettings(context).markFirstRunSeen()
		AppSettings(context).setLastPreset(PresetId.STORY_9_16)
	}

	@After
	fun cleanUp() {
		inserted.forEach { context.contentResolver.delete(it, null, null) }
		if (android.os.Build.VERSION.SDK_INT >= 29) savedRows().forEach { context.contentResolver.delete(it, null, null) }
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
		exportsDir.deleteRecursively()
	}

	@Test
	@SdkSuppress(minSdkVersion = 29)
	fun saveWritesTheExactExportToPicturesSnipmood() {
		withExport { exportBytes ->
			compose.onNodeWithText("Save").performClick()
			compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithTextCount("Saved to Pictures/Snipmood.") == 1 }
			val saved = savedRows().single()
			val bytes = context.contentResolver.openInputStream(saved)!!.use { it.readBytes() }
			assertArrayEquals(exportBytes, bytes)
		}
	}

	@Test
	@SdkSuppress(minSdkVersion = 29)
	fun saveAsFileWritesTheExactExportToThePickedDocument() {
		val target = insertImageRow("snipmood-save-target-${System.nanoTime()}.png")
		Intents.init()
		try {
			intending(hasAction(Intent.ACTION_CREATE_DOCUMENT)).respondWith(ActivityResult(Activity.RESULT_OK, Intent().setData(target)))
			withExport { exportBytes ->
				compose.onNodeWithText("Save as file").performClick()
				compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithTextCount("Saved.") == 1 }
				assertArrayEquals(exportBytes, context.contentResolver.openInputStream(target)!!.use { it.readBytes() })
			}
		} finally {
			Intents.release()
		}
	}

	@Test
	fun goingToTheBackgroundKeepsOnlyTheCurrentExport() {
		withExport(onScenario = { scenario ->
			scenario.moveToState(Lifecycle.State.CREATED)
			Thread.sleep(500)
			assertEquals(1, exportsDir.walkTopDown().count { it.isFile })
			scenario.moveToState(Lifecycle.State.RESUMED)
			compose.onNodeWithContentDescription("Back").performClick()
			compose.onNodeWithText("Format").performClick()
			compose.onNodeWithText("Rotate").performClick()
			compose.waitForIdle()
			scenario.moveToState(Lifecycle.State.CREATED)
			Thread.sleep(500)
			assertTrue("exports left: ${exportsDir.walkTopDown().filter { it.isFile }.toList()}", exportsDir.walkTopDown().none { it.isFile })
		})
	}

	private fun withExport(onScenario: (ActivityScenario<MainActivity>) -> Unit = {}, body: (ByteArray) -> Unit = {}) {
		val source = FixtureProvider.uri("green-120x240.png")
		val share = Intent(Intent.ACTION_SEND).setClass(context, MainActivity::class.java).setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, source).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(share).use { scenario ->
			compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
			compose.onNodeWithText("Export").performClick()
			compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithTextCount("Share") == 1 }
			val exportBytes = exportsDir.walkTopDown().single { it.isFile }.readBytes()
			body(exportBytes)
			onScenario(scenario)
		}
	}

	private fun insertImageRow(name: String, fill: Boolean = false): Uri {
		val values = ContentValues().apply {
			put(MediaStore.Images.Media.DISPLAY_NAME, name)
			put(MediaStore.Images.Media.MIME_TYPE, "image/png")
			put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SnipmoodTest")
		}
		val uri = context.contentResolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)!!
		inserted += uri
		if (fill) {
			val bitmap = Bitmap.createBitmap(120, 240, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(30, 160, 90)) }
			context.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
		}
		return uri
	}

	private fun savedRows(): List<Uri> {
		val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
		val rows = mutableListOf<Uri>()
		context.contentResolver.query(
			collection,
			arrayOf(MediaStore.Images.Media._ID),
			"${MediaStore.Images.Media.RELATIVE_PATH} = ? AND ${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?",
			arrayOf("Pictures/Snipmood/", "Snipmood-%"),
			null,
		)?.use { cursor -> while (cursor.moveToNext()) rows += android.content.ContentUris.withAppendedId(collection, cursor.getLong(0)) }
		return rows
	}
}
