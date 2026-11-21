package io.github.michalkonwiak.snipmood

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.PrivacyRule
import io.github.michalkonwiak.snipmood.core.RuleKind
import io.github.michalkonwiak.snipmood.identity.IdentityRuleStore
import java.io.File
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IdentityRuleStoreTest {
	@Test
	fun writesUseFreshIvsAndCorruptCiphertextCannotBeReadOrReplaced() {
		val context = InstrumentationRegistry.getInstrumentation().targetContext
		val directory = File(context.noBackupFilesDir, "identity-store-test").apply { mkdirs() }
		try {
			val store = IdentityRuleStore(directory)
			val file = File(directory, "identity-rules")
			val rule = requireNotNull(PrivacyRule.create(RuleKind.HANDLE, "@fixture_only"))
			store.save(rule)
			val first = file.readBytes()
			store.save(rule)
			val second = file.readBytes()
			assertFalse(first.copyOfRange(1, 13).contentEquals(second.copyOfRange(1, 13)))
			assertEquals(rule.value, IdentityRuleStore(directory).read().single().value)

			second[second.lastIndex] = (second.last().toInt() xor 1).toByte()
			file.writeBytes(second)
			assertThrows(AEADBadTagException::class.java) { store.read() }
			assertThrows(AEADBadTagException::class.java) { store.delete(rule.id) }
			assertArrayEquals(second, file.readBytes())
		} finally {
			directory.deleteRecursively()
		}
	}

}
