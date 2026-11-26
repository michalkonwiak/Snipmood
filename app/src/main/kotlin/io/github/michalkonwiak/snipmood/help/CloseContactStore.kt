package io.github.michalkonwiak.snipmood.help

import io.github.michalkonwiak.snipmood.core.CloseContact
import io.github.michalkonwiak.snipmood.storage.SealedFile
import java.io.File
import org.json.JSONObject

/** The close person, encrypted under its own key in no-backup storage, like My Identity rules. */
internal class CloseContactStore(noBackupFilesDir: File) {
	private val file = SealedFile(noBackupFilesDir, "close-contact", "snipmood-close-contact")

	fun read(): CloseContact? = synchronized(lock) {
		val json = JSONObject((file.read() ?: return null).decodeToString())
		requireNotNull(CloseContact.create(json.getString("name"), json.getString("phone")))
	}

	fun save(contact: CloseContact): CloseContact = synchronized(lock) {
		file.write(JSONObject().put("name", contact.name).put("phone", contact.phone.value).toString().encodeToByteArray())
		contact
	}

	fun delete(): CloseContact? = synchronized(lock) {
		file.delete()
		null
	}

	private companion object {
		val lock = Any()
	}
}
