package io.github.michalkonwiak.snipmood.identity

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import io.github.michalkonwiak.snipmood.core.PrivacyRule
import io.github.michalkonwiak.snipmood.core.RuleId
import io.github.michalkonwiak.snipmood.core.RuleKind
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

internal class IdentityRuleStore(noBackupFilesDir: File) {
	private val file = AtomicFile(File(noBackupFilesDir, "identity-rules"))

	fun read(): List<PrivacyRule> = synchronized(lock) { readRules() }

	fun save(rule: PrivacyRule): List<PrivacyRule> = synchronized(lock) {
		val rules = readRules()
		val next = if (rules.any { it.id == rule.id }) rules.map { if (it.id == rule.id) rule else it } else rules + rule
		next.also(::writeRules)
	}

	fun delete(id: RuleId): List<PrivacyRule> = synchronized(lock) {
		val rules = readRules()
		val remaining = rules.filterNot { it.id == id }
		if (remaining.size != rules.size) writeRules(remaining)
		remaining
	}

	private fun readRules(): List<PrivacyRule> {
		val record = try {
			file.readFully()
		} catch (failure: FileNotFoundException) {
			if (file.baseFile.exists()) throw failure
			return emptyList()
		}
		require(record.size >= 1 + IV_BYTES + TAG_BITS / 8 && record.first() == VERSION)
		val cipher = Cipher.getInstance(TRANSFORMATION)
		val iv = GCMParameterSpec(TAG_BITS, record, 1, IV_BYTES)
		val key = existingKey() ?: throw IOException("Missing identity key")
		cipher.init(Cipher.DECRYPT_MODE, key, iv)
		val json = JSONArray(cipher.doFinal(record, 1 + IV_BYTES, record.size - 1 - IV_BYTES).decodeToString())
		return List(json.length()) { index ->
			val row = json.getJSONObject(index)
			val id = RuleId(row.getString("id"))
			requireNotNull(PrivacyRule.restore(id, RuleKind.valueOf(row.getString("kind")), row.getString("value")))
		}
	}

	private fun writeRules(rules: List<PrivacyRule>) {
		if (rules.isEmpty()) {
			file.delete()
			if (file.baseFile.exists()) throw IOException("Could not remove identity rules")
			return
		}
		val json = JSONArray()
		for (rule in rules) {
			json.put(JSONObject().put("id", rule.id.value).put("kind", rule.kind.name).put("value", rule.value))
		}
		val cipher = Cipher.getInstance(TRANSFORMATION)
		cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey())
		check(cipher.iv.size == IV_BYTES)
		val record = byteArrayOf(VERSION) + cipher.iv + cipher.doFinal(json.toString().encodeToByteArray())
		val output = file.startWrite()
		try {
			output.write(record)
			file.finishWrite(output)
		} catch (failure: Throwable) {
			file.failWrite(output)
			throw failure
		}
		if (!file.readFully().contentEquals(record)) throw IOException("Could not save identity rules")
	}

	private fun existingKey(): SecretKey? =
		KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.getKey(KEY_ALIAS, null) as SecretKey?

	private fun createKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
		init(
			KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
				.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
				.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
				.setRandomizedEncryptionRequired(true)
				.setKeySize(256)
				.build(),
		)
		generateKey()
	}

	private companion object {
		val lock = Any()
		const val ANDROID_KEYSTORE = "AndroidKeyStore"
		const val KEY_ALIAS = "snipmood-identity-rules"
		const val TRANSFORMATION = "AES/GCM/NoPadding"
		const val IV_BYTES = 12
		const val TAG_BITS = 128
		const val VERSION: Byte = 1
	}
}
