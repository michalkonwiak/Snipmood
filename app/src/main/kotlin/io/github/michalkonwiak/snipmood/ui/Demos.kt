package io.github.michalkonwiak.snipmood.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R

/*
 * Small scenes that show what Snipmood does, on made-up chats: an older person with a bank code, a child's parent, and
 * somebody in a hurry. They are the people Snipmood is for. They play once when they come into view and stay on
 * their last frame, which the system's "Remove animations" setting shows straight away. Screen readers skip them.
 */

private class Story(@param:StringRes val name: Int, @param:StringRes val first: Int, @param:StringRes val second: Int, @param:StringRes val secret: Int, @param:StringRes val answer: Int)

private val elder = Story(R.string.demo_elder_name, R.string.demo_elder_first, R.string.demo_elder_second, R.string.demo_elder_secret, R.string.demo_elder_answer)
private val child = Story(R.string.demo_child_name, R.string.demo_child_first, R.string.demo_child_second, R.string.demo_child_secret, R.string.demo_child_answer)

private val incoming = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
private val outgoing = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)

@Composable
private fun rememberScene(active: Boolean, millis: Int): () -> Float {
	val progress = remember { Animatable(0f) }
	LaunchedEffect(active) {
		if (active) progress.animateTo(1f, tween(millis, easing = FastOutSlowInEasing)) else progress.snapTo(0f)
	}
	return { progress.value }
}

/** How far a step that takes the [from]..[to] part of a scene has come. */
private fun step(progress: Float, from: Float, to: Float): Float = ((progress - from) / (to - from)).coerceIn(0f, 1f)

/** Text with a solid bar that slides over it from the left. */
@Composable
private fun Hidden(text: String, style: TextStyle, color: Color, bar: Color, covered: () -> Float) {
	Text(
		text,
		style = style,
		color = color,
		modifier = Modifier.drawWithContent {
			drawContent()
			val pad = 3.dp.toPx()
			val width = (size.width + 2 * pad) * covered()
			if (width > 0f) drawRoundRect(bar, Offset(-pad, 0f), Size(width, size.height), CornerRadius(5.dp.toPx()))
		},
	)
}

@Composable
private fun Bubble(mine: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
	val colors = MaterialTheme.colorScheme
	Box(
		modifier
			.widthIn(max = 300.dp)
			.background(if (mine) colors.primary else colors.surfaceContainerHigh, if (mine) outgoing else incoming)
			.padding(horizontal = 18.dp, vertical = 13.dp),
	) { content() }
}

/** The chat a scene is about. Each part can be covered, found, or left alone. */
@Composable
private fun Chat(story: Story, face: @Composable () -> Unit, name: @Composable () -> Unit, address: @Composable () -> Unit, modifier: Modifier) {
	val colors = MaterialTheme.colorScheme
	val text = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(500))
	Column(modifier.fillMaxWidth().clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(10.dp)) {
		Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
			face()
			name()
		}
		Bubble(mine = false) { Text(stringResource(story.first), style = text, color = colors.onSurface) }
		Bubble(mine = false) {
			Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
				Text(stringResource(story.second), style = text, color = colors.onSurface)
				address()
			}
		}
		Bubble(mine = true, Modifier.align(Alignment.End)) { Text(stringResource(story.answer), style = text, color = colors.onPrimary) }
	}
}

@Composable
private fun Face(@StringRes name: Int, covered: Float) {
	val colors = MaterialTheme.colorScheme
	Box(Modifier.size(60.dp).background(lerp(colors.surfaceContainerHighest, colors.primary, covered), CircleShape), contentAlignment = Alignment.Center) {
		Text(stringResource(name).take(1), style = MaterialTheme.typography.headlineMedium, color = colors.onSurface.copy(alpha = 1f - covered))
	}
}

/** The signature scene: a chat where the face, the name, and the bank code get covered. */
@Composable
internal fun CoverScene(active: Boolean, modifier: Modifier = Modifier) {
	val scene = rememberScene(active, 2200)
	val colors = MaterialTheme.colorScheme
	Chat(
		elder,
		face = { Face(elder.name, step(scene(), 0.15f, 0.32f)) },
		name = { Hidden(stringResource(elder.name), MaterialTheme.typography.headlineSmall, colors.onSurface, colors.primary) { step(scene(), 0.3f, 0.54f) } },
		address = { Hidden(stringResource(elder.secret), MaterialTheme.typography.titleLarge, colors.onSurface, colors.primary) { step(scene(), 0.58f, 0.86f) } },
		modifier,
	)
}

/** A frame that closes in on something, then says what it is. */
@Composable
private fun Found(label: String, shown: () -> Float, content: @Composable () -> Unit) {
	val colors = MaterialTheme.colorScheme
	Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(10.dp)) {
		Box(
			Modifier.drawWithContent {
				drawContent()
				val gap = 5.dp.toPx() + 14.dp.toPx() * (1f - shown())
				drawRoundRect(
					colors.primary.copy(alpha = shown()),
					Offset(-gap, -gap),
					Size(size.width + 2 * gap, size.height + 2 * gap),
					CornerRadius(10.dp.toPx()),
					style = Stroke(2.5.dp.toPx()),
				)
			},
		) { content() }
		Text(
			label,
			style = MaterialTheme.typography.labelMedium,
			color = colors.onPrimary,
			modifier = Modifier
				.graphicsLayer { alpha = shown() }
				.background(colors.primary, RoundedCornerShape(6.dp))
				.padding(horizontal = 8.dp, vertical = 3.dp),
		)
	}
}

/** Smart Hide: frames close in on what it found in a chat about a child, one after another. */
@Composable
internal fun FindScene(active: Boolean, modifier: Modifier = Modifier) {
	val scene = rememberScene(active, 2000)
	val colors = MaterialTheme.colorScheme
	Chat(
		child,
		face = { Found(stringResource(R.string.smart_hide_avatar), { step(scene(), 0.05f, 0.35f) }) { Face(child.name, 0f) } },
		name = {
			Found(stringResource(R.string.smart_hide_identity), { step(scene(), 0.3f, 0.6f) }) {
				Text(stringResource(child.name), style = MaterialTheme.typography.headlineSmall, color = colors.onSurface)
			}
		},
		address = {
			Box(Modifier.padding(start = 5.dp, top = 8.dp, bottom = 2.dp)) {
				Found(stringResource(R.string.smart_hide_email), { step(scene(), 0.6f, 0.95f) }) {
					Text(stringResource(child.secret), style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
				}
			}
		},
		modifier.padding(start = 6.dp),
	)
}

/** Rebuild: a chat in a made-up app's colors drains into Snipmood's own, and the name goes. */
@Composable
internal fun RedrawScene(active: Boolean, modifier: Modifier = Modifier) {
	val scene = rememberScene(active, 2000)
	val colors = MaterialTheme.colorScheme
	val text = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(500))
	val neutral = step(scene(), 0.4f, 0.8f)
	val theirs = lerp(Color(0xFFFFD6EC), colors.surfaceContainerHigh, neutral)
	val mine = lerp(Color(0xFFB5179E), colors.primary, neutral)
	val shape = RoundedCornerShape(8.dp + 12.dp * neutral)
	Column(modifier.fillMaxWidth().clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(10.dp)) {
		Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
			val person = stringResource(R.string.demo_person)
			Box(Modifier.size(60.dp).background(lerp(Color(0xFFB5179E), colors.surfaceContainerHighest, neutral), CircleShape), contentAlignment = Alignment.Center) {
				Text(
					if (neutral < 0.5f) stringResource(R.string.demo_hurry_name).take(1) else person.takeLast(1),
					style = MaterialTheme.typography.headlineMedium,
					color = lerp(Color.White, colors.onSurface, neutral),
				)
			}
			Text(if (neutral < 0.5f) stringResource(R.string.demo_hurry_name) else person, style = MaterialTheme.typography.headlineSmall)
		}
		val ink = lerp(Color(0xFF3A0A2A), colors.onSurface, neutral)
		for (line in listOf(R.string.demo_hurry_first, R.string.demo_hurry_second)) {
			Box(Modifier.background(theirs, shape).padding(horizontal = 18.dp, vertical = 13.dp)) { Text(stringResource(line), style = text, color = ink) }
		}
		Box(Modifier.align(Alignment.End).background(mine, shape).padding(horizontal = 18.dp, vertical = 13.dp)) {
			Text(stringResource(R.string.demo_hurry_answer), style = text, color = lerp(Color.White, colors.onPrimary, neutral))
		}
	}
}

/** Smart Hide at work: a band of light that passes down the image until the check ends. */
@Composable
internal fun ScanSweep(modifier: Modifier = Modifier) {
	val position by rememberInfiniteTransition(label = "scan").animateFloat(
		0f,
		1f,
		infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
		label = "scan",
	)
	Canvas(modifier.clipToBounds()) {
		drawRect(Color.Black.copy(alpha = 0.35f))
		val band = 120.dp.toPx()
		val bottom = (size.height + band) * position
		drawRect(
			Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.45f)), bottom - band, bottom),
			Offset(0f, bottom - band),
			Size(size.width, band),
		)
		drawRect(Color.White, Offset(0f, bottom - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
	}
}
