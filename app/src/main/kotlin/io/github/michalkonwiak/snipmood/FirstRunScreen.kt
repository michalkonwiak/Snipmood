package io.github.michalkonwiak.snipmood

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.ui.CoverScene
import io.github.michalkonwiak.snipmood.ui.FindScene
import io.github.michalkonwiak.snipmood.ui.Icons
import io.github.michalkonwiak.snipmood.ui.PageBars
import io.github.michalkonwiak.snipmood.ui.PrimaryButton
import io.github.michalkonwiak.snipmood.ui.RedrawScene
import kotlinx.coroutines.launch

private class Tour(@param:StringRes val title: Int, @param:StringRes val body: Int, val scene: @Composable (Boolean, Modifier) -> Unit)

private val tour = listOf(
	Tour(R.string.intro_cover_title, R.string.intro_cover_body) { active, modifier -> CoverScene(active, modifier) },
	Tour(R.string.intro_find_title, R.string.intro_find_body) { active, modifier -> FindScene(active, modifier) },
	Tour(R.string.intro_redraw_title, R.string.intro_redraw_body) { active, modifier -> RedrawScene(active, modifier) },
)

/** The four statements everyone sees before they start (FR-FR-1). */
private val statements = listOf(
	Triple(Icons.Phone, R.string.first_run_local_title, R.string.first_run_local),
	Triple(Icons.Cover, R.string.first_run_cover_title, R.string.first_run_cover),
	Triple(Icons.Look, R.string.first_run_check_title, R.string.first_run_check),
	Triple(Icons.Ask, R.string.first_run_consent_title, R.string.first_run_consent),
)

/**
 * The introduction: three scenes of what Snipmood does, then the four statements. Skipping jumps to the statements,
 * so nobody starts without seeing them.
 */
@Composable
fun FirstRunScreen(onDone: () -> Unit) {
	val last = tour.size
	val pager = rememberPagerState { tour.size + 1 }
	val scope = rememberCoroutineScope()
	fun go(page: Int) = scope.launch { pager.animateScrollToPage(page) }
	BackHandler(enabled = pager.currentPage > 0) { go(pager.currentPage - 1) }
	Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
		Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterEnd) {
			if (pager.currentPage < last) {
				TextButton(onClick = { go(last) }) { Text(stringResource(R.string.intro_skip), style = MaterialTheme.typography.titleSmall) }
			}
		}
		HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
			if (page < last) TourPage(tour[page], active = pager.settledPage == page) else Statements()
		}
		Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
			PageBars(last + 1, pager.currentPage, stringResource(R.string.intro_page, pager.currentPage + 1, last + 1), Modifier.align(Alignment.CenterHorizontally))
			PrimaryButton(
				stringResource(if (pager.currentPage == last) R.string.first_run_done else R.string.intro_next),
				onClick = { if (pager.currentPage == last) onDone() else go(pager.currentPage + 1) },
				modifier = Modifier.fillMaxWidth(),
			)
		}
	}
}

@Composable
private fun TourPage(page: Tour, active: Boolean) {
	BoxWithConstraints(Modifier.fillMaxSize()) {
		// Large text and short windows keep the words and drop the scene.
		val roomy = maxHeight >= 440.dp && LocalDensity.current.fontScale < 1.6f
		Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
			if (roomy) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { page.scene(active, Modifier.widthIn(max = 420.dp)) }
			Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
				Text(stringResource(page.title), style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
				Text(stringResource(page.body), minLines = 3, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
			}
		}
	}
}

@Composable
private fun Statements() {
	Column(
		Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 8.dp),
		verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
	) {
		Text(stringResource(R.string.first_run_title), style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
		for ((icon, title, text) in statements) Statement(icon, stringResource(title), stringResource(text))
	}
}

@Composable
private fun Statement(icon: ImageVector, title: String, text: String) {
	Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
		Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape), contentAlignment = Alignment.Center) {
			Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
		}
		Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
			Text(title, style = MaterialTheme.typography.titleLarge)
			Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
	}
}
