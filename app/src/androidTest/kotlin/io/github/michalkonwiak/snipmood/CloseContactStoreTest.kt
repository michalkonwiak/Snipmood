package io.github.michalkonwiak.snipmood

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.CloseContact
import io.github.michalkonwiak.snipmood.help.CloseContactStore
import java.io.File
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CloseContactStoreTest {
	@Test
	fun theContactIsEncryptedAndACorruptRecordIsKept() {
		val context = InstrumentationRegistry.getInstrumentation().targetContext
		val directory = File(context.noBackupFilesDir, "contact-store-test").apply { mkdirs() }
		try {
			val store = CloseContactStore(directory)
			val file = File(directory, "close-contact")
			assertNull(store.read())
			val contact = requireNotNull(CloseContact.create("Fixture Person", "+48 600 100 200"))
			store.save(contact)
			val bytes = file.readBytes()
			assertFalse(bytes.decodeToString().contains("Fixture"))
			assertFalse(bytes.decodeToString().contains("600100200"))
			assertEquals(contact, CloseContactStore(directory).read())

			bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
			file.writeBytes(bytes)
			assertThrows(AEADBadTagException::class.java) { store.read() }
			assertArrayEquals(bytes, file.readBytes())

			store.delete()
			assertFalse(file.exists())
			assertNull(store.read())
		} finally {
			directory.deleteRecursively()
		}
	}
}
