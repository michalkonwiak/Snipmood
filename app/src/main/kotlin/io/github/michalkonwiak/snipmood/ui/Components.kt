package io.github.michalkonwiak.snipmood.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.Place
import androidx.compose.ui.unit.dp

/** An icon-only button. [label] is what TalkBack says and what the button does. */
@Composable
internal fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
	IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(48.dp)) {
		Icon(icon, contentDescription = label, modifier = Modifier.size(24.dp))
	}
}

/** The one main action on a screen. */
@Composable
internal fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
	Button(
		onClick = onClick,
		enabled = enabled,
		modifier = modifier.heightIn(min = 56.dp),
		shape = MaterialTheme.shapes.medium,
		contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
	) {
		icon?.let { Icon(it, contentDescription = null, modifier = Modifier.padding(end = 10.dp).size(22.dp)) }
		Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
	}
}

/** A quieter action next to or under the main one. */
@Composable
internal fun TonalButton(
	text: String,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
	icon: ImageVector? = null,
	enabled: Boolean = true,
	color: Color = MaterialTheme.colorScheme.onSurface,
) {
	Button(
		onClick = onClick,
		enabled = enabled,
		modifier = modifier.heightIn(min = 52.dp),
		shape = MaterialTheme.shapes.medium,
		contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
		colors = ButtonDefaults.buttonColors(
			containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
			contentColor = color,
			disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
		),
	) {
		icon?.let { Icon(it, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(20.dp)) }
		Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
	}
}

/** The bar on top of a screen: a way back, a title, and one optional action. */
@Composable
internal fun ScreenBar(
	title: String,
	navigation: ImageVector,
	navigationLabel: String,
	onNavigate: () -> Unit,
	modifier: Modifier = Modifier,
	trailing: @Composable RowScope.() -> Unit = {},
) {
	Row(modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
		IconAction(navigation, navigationLabel, onNavigate)
		Text(
			title,
			style = MaterialTheme.typography.titleLarge,
			modifier = Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() },
		)
		trailing()
	}
}

/** One choice out of a few, side by side. */
@Composable
internal fun <T> Segmented(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
	Row(
		modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium).padding(4.dp).selectableGroup(),
		horizontalArrangement = Arrangement.spacedBy(4.dp),
	) {
		for (option in options) {
			val chosen = option == selected
			Box(
				Modifier
					.weight(1f)
					.heightIn(min = 48.dp)
					.clip(MaterialTheme.shapes.small)
					.background(if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent)
					.selectable(selected = chosen, role = Role.RadioButton, onClick = { onSelect(option) })
					.padding(horizontal = 6.dp, vertical = 8.dp),
				contentAlignment = Alignment.Center,
			) {
				Text(
					label(option),
					style = MaterialTheme.typography.titleSmall,
					color = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
					textAlign = TextAlign.Center,
				)
			}
		}
	}
}

/** A row in a list that opens something. */
@Composable
internal fun ListRow(icon: ImageVector, title: String, onClick: () -> Unit, modifier: Modifier = Modifier, detail: String? = null) {
	Surface(onClick = onClick, color = Color.Transparent, shape = MaterialTheme.shapes.medium, modifier = modifier.fillMaxWidth()) {
		Row(
			Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(16.dp),
		) {
			Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
			Column(Modifier.weight(1f)) {
				Text(title, style = MaterialTheme.typography.titleMedium)
				detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
			}
			Icon(Icons.Next, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
		}
	}
}

/** A titled group of settings. */
@Composable
internal fun Section(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
	Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
		Text(
			title,
			style = MaterialTheme.typography.titleSmall,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
			modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
		)
		content()
	}
}

/** A short message with an icon, for states and confirmations. */
@Composable
internal fun Notice(icon: ImageVector, text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
	Row(
		modifier
			.widthIn(max = 560.dp)
			.background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)
			.padding(horizontal = 14.dp, vertical = 12.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(12.dp),
	) {
		Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = color)
		Text(text, style = MaterialTheme.typography.bodyMedium, color = color, modifier = Modifier.weight(1f))
	}
}

/** Pages as bars, the current one long: the same bar that covers things. */
@Composable
internal fun PageBars(count: Int, current: Int, description: String, modifier: Modifier = Modifier) {
	Row(
		modifier.semantics { contentDescription = description },
		horizontalArrangement = Arrangement.spacedBy(6.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		for (page in 0 until count) {
			val width by animateDpAsState(if (page == current) 28.dp else 8.dp, label = "page")
			Box(
				Modifier.size(width, 8.dp).background(
					if (page == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
					CircleShape,
				),
			)
		}
	}
}

/** Where something is in the picture, in words. */
@Composable
internal fun placeName(place: Place): String = stringResource(
	when (place.down) {
		-1 -> R.string.place_top
		1 -> R.string.place_bottom
		else -> R.string.place_middle
	},
) + stringResource(
	when (place.across) {
		-1 -> R.string.place_left
		1 -> R.string.place_right
		else -> R.string.place_center
	},
)
