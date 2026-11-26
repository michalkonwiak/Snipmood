package io.github.michalkonwiak.snipmood.storage

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * One file encrypted with AES-256-GCM under its own Android Keystore key ([ADR-0006]).
 * The record is a format byte, a fresh IV, and the authenticated ciphertext. Callers serialize access.
 */
internal class SealedFile(directory: File, name: String, private val keyAlias: String) {
	private val file = AtomicFile(File(directory, name))

	/** The plaintext, or null when nothing is stored. A record that fails to authenticate throws and stays on disk. */
	fun read(): ByteArray? {
		val record = try {
			file.readFully()
		} catch (failure: FileNotFoundException) {
			if (file.baseFile.exists()) throw failure
			return null
		}
		require(record.size >= 1 + IV_BYTES + TAG_BITS / 8 && record.first() == VERSION)
		val cipher = Cipher.getInstance(TRANSFORMATION)
		val key = existingKey() ?: throw IOException("Missing key")
		cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, record, 1, IV_BYTES))
		return cipher.doFinal(record, 1 + IV_BYTES, record.size - 1 - IV_BYTES)
	}

	fun write(plain: ByteArray) {
		val cipher = Cipher.getInstance(TRANSFORMATION)
		cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey())
		check(cipher.iv.size == IV_BYTES)
		val record = byteArrayOf(VERSION) + cipher.iv + cipher.doFinal(plain)
		val output = file.startWrite()
		try {
			output.write(record)
			file.finishWrite(output)
		} catch (failure: Throwable) {
			file.failWrite(output)
			throw failure
		}
		if (!file.readFully().contentEquals(record)) throw IOException("Could not save")
	}

	fun delete() {
		file.delete()
		if (file.baseFile.exists()) throw IOException("Could not remove")
	}

	private fun existingKey(): SecretKey? =
		KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.getKey(keyAlias, null) as SecretKey?

	private fun createKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
		init(
			KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
				.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
				.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
				.setRandomizedEncryptionRequired(true)
				.setKeySize(256)
				.build(),
		)
		generateKey()
	}

	private companion object {
		const val ANDROID_KEYSTORE = "AndroidKeyStore"
		const val TRANSFORMATION = "AES/GCM/NoPadding"
		const val IV_BYTES = 12
		const val TAG_BITS = 128
		const val VERSION: Byte = 1
	}
}
