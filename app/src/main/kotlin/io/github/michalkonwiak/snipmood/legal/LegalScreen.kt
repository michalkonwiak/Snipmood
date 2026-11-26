package io.github.michalkonwiak.snipmood.legal

import android.content.res.AssetManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.ui.Icons
import io.github.michalkonwiak.snipmood.ui.ListRow
import io.github.michalkonwiak.snipmood.ui.ScreenBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One bundled part, as `license-report` lists it in `licenses/third-party.tsv`. */
data class ThirdPartyPart(val kind: String, val name: String, val version: String, val license: String, val texts: List<String>)

internal fun parseParts(tsv: String): List<ThirdPartyPart> = tsv.lineSequence().drop(1).filter { it.isNotBlank() }.map { line ->
	val (kind, name, version, license, texts) = line.split('\t')
	ThirdPartyPart(kind, name, version, license, texts.split(' ').filter { it.isNotEmpty() })
}.toList()

private fun AssetManager.text(name: String): String = open(name).bufferedReader().use { it.readText() }

/** The license texts to show, by file. Null while they load. */
@Composable
private fun assetText(vararg files: String): String? {
	val assets = LocalContext.current.assets
	return produceState<String?>(null, *files) {
		value = withContext(Dispatchers.IO) { files.joinToString("\n\n") { assets.text(it) } }
	}.value
}

@Composable
internal fun LegalScreen(onClose: () -> Unit) {
	// The license being read, as its files joined by spaces.
	var reading by rememberSaveable { mutableStateOf<String?>(null) }
	var title by rememberSaveable { mutableStateOf("") }
	val close = { if (reading != null) reading = null else onClose() }
	BackHandler(onBack = close)
	Column(Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = 8.dp)) {
		ScreenBar(reading?.let { title } ?: stringResource(R.string.legal_title), Icons.Back, stringResource(R.string.back_to_editing), close)
		val open = reading
		if (open != null) {
			LicenseText(open.split(' '))
		} else {
			Overview { name, files ->
				title = name
				reading = files.joinToString(" ")
			}
		}
	}
}

@Composable
private fun Overview(onOpen: (String, List<String>) -> Unit) {
	val assets = LocalContext.current.assets
	val parts = produceState<List<ThirdPartyPart>?>(null) {
		value = withContext(Dispatchers.IO) { parseParts(assets.text(PARTS)) }
	}.value
	val license = stringResource(R.string.legal_app_license)
	LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
		item {
			Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
				for (text in listOf(R.string.legal_intro, R.string.legal_privacy, R.string.legal_sharing)) {
					Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
				}
			}
		}
		item {
			Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)) {
				ListRow(Icons.File, license, { onOpen(license, listOf(APP_LICENSE)) }, detail = "Apache License 2.0")
			}
		}
		item {
			Text(
				stringResource(R.string.legal_parts),
				style = MaterialTheme.typography.titleSmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				modifier = Modifier.padding(top = 12.dp, start = 4.dp).semantics { heading() },
			)
		}
		if (parts == null) {
			item { CircularProgressIndicator(Modifier.padding(16.dp)) }
		} else {
			items(parts, key = { it.kind + it.name }) { part ->
				Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)) {
					ListRow(Icons.File, part.name, { onOpen(part.name, part.texts) }, detail = "${part.version} · ${part.license}")
				}
			}
		}
	}
}

@Composable
private fun LicenseText(files: List<String>) {
	val text = assetText(*files.toTypedArray())
	if (text == null) {
		CircularProgressIndicator(Modifier.padding(16.dp))
		return
	}
	// Long notices are split into paragraphs, so only what is on screen is laid out. The texts wrap at 80 columns,
	// so the lines of a paragraph are joined and wrap to the screen instead.
	val paragraphs = text.split(Regex("\n\\s*\n")).filter { it.isNotBlank() }.map { paragraph ->
		paragraph.lines().joinToString(" ") { it.trim() }.trim()
	}
	LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
		items(paragraphs) { paragraph ->
			Text(paragraph, style = MaterialTheme.typography.bodyMedium)
		}
	}
}

private const val PARTS = "third-party.tsv"
private const val APP_LICENSE = "Apache-2.0.txt"
