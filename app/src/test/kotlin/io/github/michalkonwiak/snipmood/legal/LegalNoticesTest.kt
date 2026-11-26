package io.github.michalkonwiak.snipmood.legal

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LegalNoticesTest {
	private val assets = ApplicationProvider.getApplicationContext<Context>().assets

	@Test
	fun everyBundledPartHasItsLicenseTextInTheApp() {
		val parts = parseParts(assets.open("third-party.tsv").bufferedReader().use { it.readText() })
		assertEquals(setOf("font", "model", "library"), parts.map { it.kind }.toSet())
		for (part in parts) {
			assertTrue("${part.name} has no license text", part.texts.isNotEmpty())
			for (file in part.texts) assertTrue("${part.name}: $file", assets.open(file).use { it.read() } >= 0)
		}
		val apache = assets.open("Apache-2.0.txt").bufferedReader().use { it.readText() }
		assertTrue(apache.contains("7. Disclaimer of Warranty.") && apache.contains("8. Limitation of Liability."))
	}

	@Test
	fun rowsAreReadByColumn() {
		val parts = parseParts("kind\tname\tversion\tlicense\ttexts\nlibrary\tx:y\t1\tMIT\ta.txt b.txt\n")
		assertEquals(listOf(ThirdPartyPart("library", "x:y", "1", "MIT", listOf("a.txt", "b.txt"))), parts)
	}
}
