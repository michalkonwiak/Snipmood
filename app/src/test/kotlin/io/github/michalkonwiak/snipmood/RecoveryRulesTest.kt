package io.github.michalkonwiak.snipmood

import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.EditHistory
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.core.SourceFormat
import io.github.michalkonwiak.snipmood.core.SourceImage
import io.github.michalkonwiak.snipmood.editor.Previews
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Rules that decide what is worth keeping. */
@RunWith(RobolectricTestRunner::class)
class RecoveryRulesTest {
	private val source = SourceImage(SessionId("00000000-0000-4000-8000-000000000001"), ImageSize(40, 80), SourceFormat.PNG, 10)

	private fun open(revision: Long, exporting: Boolean): HomeState.Open {
		val history = EditHistory.of(EditHistory.start(source).current.copy(revision = revision))
		val editing = SessionState.Editing(source, history)
		return HomeState.Open(if (exporting) SessionState.Exporting(editing) else editing, Previews.render(Bitmap.createBitmap(40, 80, Bitmap.Config.ARGB_8888), history.current, template = true))
	}

	@Test
	fun anEditIsWorthKeepingAlsoWhileItIsBeingExported() {
		assertEquals(true, open(revision = 1, exporting = false).worthKeeping)
		assertEquals(true, open(revision = 1, exporting = true).worthKeeping)
		assertEquals(false, open(revision = 0, exporting = true).worthKeeping)
	}

	@Test
	fun anExportThatEndsDuringAnImportIsNotLostWhenTheImportFails() {
		val exporting = open(revision = 1, exporting = true)
		val ended = HomeState.Importing(exporting).withOpen { it.copy(session = (it.session as SessionState.Exporting).editing, showingExport = true, saving = false) }
		val back = ended.openOrHeld()!!.afterFailedImport(FailureReason.StorageFull)
		assertEquals(exporting.let { (it.session as SessionState.Exporting).editing }, back.session)
		assertEquals(FailureReason.StorageFull, back.exportFailure)
		assertEquals(false, back.showingExport)
	}
}
