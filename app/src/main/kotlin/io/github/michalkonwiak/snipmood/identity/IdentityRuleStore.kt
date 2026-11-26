package io.github.michalkonwiak.snipmood.identity

import io.github.michalkonwiak.snipmood.core.PrivacyRule
import io.github.michalkonwiak.snipmood.core.RuleId
import io.github.michalkonwiak.snipmood.core.RuleKind
import io.github.michalkonwiak.snipmood.storage.SealedFile
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

internal class IdentityRuleStore(noBackupFilesDir: File) {
	private val file = SealedFile(noBackupFilesDir, "identity-rules", "snipmood-identity-rules")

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
		val json = JSONArray((file.read() ?: return emptyList()).decodeToString())
		return List(json.length()) { index ->
			val row = json.getJSONObject(index)
			val id = RuleId(row.getString("id"))
			requireNotNull(PrivacyRule.restore(id, RuleKind.valueOf(row.getString("kind")), row.getString("value")))
		}
	}

	private fun writeRules(rules: List<PrivacyRule>) {
		if (rules.isEmpty()) return file.delete()
		val json = JSONArray()
		for (rule in rules) {
			json.put(JSONObject().put("id", rule.id.value).put("kind", rule.kind.name).put("value", rule.value))
		}
		file.write(json.toString().encodeToByteArray())
	}

	private companion object {
		val lock = Any()
	}
}
