package io.github.michalkonwiak.snipmood.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import io.github.michalkonwiak.snipmood.ui.Icons
import io.github.michalkonwiak.snipmood.ui.Notice
import io.github.michalkonwiak.snipmood.ui.PrimaryButton
import io.github.michalkonwiak.snipmood.ui.ScreenBar
import io.github.michalkonwiak.snipmood.ui.Segmented
import io.github.michalkonwiak.snipmood.ui.TonalButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.michalkonwiak.snipmood.ChoiceDialog
import io.github.michalkonwiak.snipmood.ui.IconAction
import androidx.activity.compose.BackHandler
import android.graphics.Bitmap
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.michalkonwiak.snipmood.ui.ZoomableImage
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.ui.diagnosticCode
import io.github.michalkonwiak.snipmood.ui.messageRes
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.RebuildMode
import io.github.michalkonwiak.snipmood.RebuildState
import io.github.michalkonwiak.snipmood.Removed
import io.github.michalkonwiak.snipmood.core.Side
import io.github.michalkonwiak.snipmood.core.TextBlock
import io.github.michalkonwiak.snipmood.core.Transcript
import io.github.michalkonwiak.snipmood.core.TranscriptItem
import io.github.michalkonwiak.snipmood.render.RebuildOptions

/**
 * Rebuild mode (ADR-0007): the user checks what was read before anything is drawn. Every edit redraws the preview, and
 * only the reviewed transcript reaches the new image.
 */
@Composable
internal fun RebuildScreen(
	state: RebuildState,
	onEdit: ((RebuildState.Review) -> RebuildState.Review) -> Unit,
	onApply: () -> Unit,
	onClose: () -> Unit,
	onRetry: () -> Unit,
	modifier: Modifier = Modifier,
	/** The screenshot being rebuilt has edits of its own, which the rebuilt image replaces. */
	replacesEdit: Boolean = false,
	failure: FailureReason? = null,
	onUndoRemoval: () -> Unit = {},
	onInsertMessage: (Int, TranscriptItem.Message) -> Unit = { _, _ -> },
) {
	var confirm by rememberSaveable { mutableStateOf(false) }
	var leaving by rememberSaveable { mutableStateOf(false) }
	val leave = { if ((state as? RebuildState.Review)?.edited == true) leaving = true else onClose() }
	BackHandler(onBack = leave)
	if (leaving) {
		ChoiceDialog(
			title = stringResource(R.string.rebuild_leave_title),
			body = stringResource(R.string.rebuild_leave_body),
			primary = stringResource(R.string.rebuild_leave_stay),
			secondary = stringResource(R.string.close_discard),
			onPrimary = { leaving = false },
			onSecondary = {
				leaving = false
				onClose()
			},
			onDismiss = { leaving = false },
		)
	}
	if (confirm) {
		ChoiceDialog(
			title = stringResource(R.string.rebuild_replace_title),
			body = stringResource(R.string.rebuild_replace_body),
			primary = stringResource(R.string.replace_keep),
			secondary = stringResource(R.string.rebuild_apply),
			onPrimary = { confirm = false },
			onSecondary = {
				confirm = false
				onApply()
			},
			onDismiss = { confirm = false },
		)
	}
	Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
		ScreenBar(stringResource(R.string.rebuild_title), Icons.Close, stringResource(R.string.rebuild_cancel), leave)
		when (state) {
			RebuildState.Closed -> Unit
			RebuildState.Scanning -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
				Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
					CircularProgressIndicator()
					Text(stringResource(R.string.rebuild_reading), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
				}
			}
			RebuildState.Failed -> Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
				Notice(Icons.Info, stringResource(R.string.rebuild_failed), Modifier.fillMaxWidth(), MaterialTheme.colorScheme.error)
				TonalButton(stringResource(R.string.smart_hide_retry), onRetry, Modifier.fillMaxWidth())
			}
			is RebuildState.Review -> {
				failure?.let {
					Notice(
						Icons.Info,
						stringResource(R.string.failure_with_code, stringResource(it.messageRes()), it.diagnosticCode()),
						Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
						MaterialTheme.colorScheme.error,
					)
				}
				Review(state, onEdit, onInsertMessage, Modifier.weight(1f))
				if (state.removed.isNotEmpty()) {
					Row(
						Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp).background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium).padding(start = 16.dp, end = 4.dp),
						verticalAlignment = Alignment.CenterVertically,
					) {
						Text(
							stringResource(if (state.removed.last() is Removed.FromChat) R.string.rebuild_removed_chat else R.string.rebuild_removed_text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
						TextButton(onClick = onUndoRemoval, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.undo)) }
					}
				}
				val elsewhere = state.corrected - state.mode
				if (elsewhere.isNotEmpty()) {
					// Beside the button, so nobody publishes here what they took out in another mode.
					Notice(
						Icons.Info,
						stringResource(R.string.rebuild_elsewhere, stringResource(state.mode.label()), elsewhere.map { stringResource(it.label()) }.joinToString()),
						Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
						MaterialTheme.colorScheme.error,
					)
				}
				PrimaryButton(
					stringResource(R.string.rebuild_apply),
					{ if (replacesEdit) confirm = true else onApply() },
					Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 12.dp),
					enabled = state.previewReady && when (state.mode) {
						RebuildMode.POST -> true
						RebuildMode.CHAT -> state.transcript.items.isNotEmpty()
						RebuildMode.TEXT -> state.blocks.any { it.text.isNotBlank() }
					},
				)
			}
		}
	}
}

@Composable
private fun Review(state: RebuildState.Review, onEdit: ((RebuildState.Review) -> RebuildState.Review) -> Unit, onInsert: (Int, TranscriptItem.Message) -> Unit, modifier: Modifier) {
	val options = state.options
	fun options(change: (RebuildOptions) -> RebuildOptions) = onEdit { it.copy(options = change(it.options)) }
	val remove = { what: Removed ->
		onEdit { review ->
			when (what) {
				is Removed.FromChat -> review.copy(transcript = Transcript(review.transcript.items.filterIndexed { i, _ -> i != what.index }), removed = review.removed + what)
				is Removed.FromText -> review.copy(blocks = review.blocks.filterIndexed { i, _ -> i != what.index }, removed = review.removed + what)
			}
		}
	}
	var large by rememberSaveable { mutableStateOf(false) }
	// Only the picture of this very draft is shown or enlarged.
	val preview = state.preview?.takeIf { state.previewReady }
	val last = state.preview
	// Said only when drawing takes long enough to notice, so typing changes nothing on the card but the picture.
	var slow by remember { mutableStateOf(state.preview == null) }
	LaunchedEffect(state.previewReady, state.preview == null) {
		if (!state.previewReady && state.preview != null) delay(400)
		slow = !state.previewReady
	}
	if (large && preview != null) FullPreview(preview) { large = false }
	// The modes and the preview stay in place above the text, so a change far down the list can be seen without scrolling.
	Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
		// Every reading is offered, so a wrong automatic choice is one tap to fix.
		val modes = RebuildMode.entries.filter { it != RebuildMode.POST || state.post != null }
		Segmented(
			modes,
			state.mode,
			{ stringResource(it.label()) },
			{ mode -> onEdit { it.copy(mode = mode) } },
		)
		Row(
			Modifier
				.fillMaxWidth()
				.clip(MaterialTheme.shapes.medium)
				.background(MaterialTheme.colorScheme.surfaceContainer)
				.clickable(enabled = preview != null, onClickLabel = stringResource(R.string.rebuild_preview_expand)) { large = true }
				.padding(10.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(14.dp),
		) {
			Box(Modifier.size(width = 64.dp, height = 88.dp), contentAlignment = Alignment.Center) {
				// The last picture stays while the next one is drawn, so typing does not make it blink.
				if (last != null) {
					Image(
						last.asImageBitmap(),
						contentDescription = stringResource(if (state.previewReady) R.string.rebuild_preview else R.string.rebuild_preview_updating),
						modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.extraSmall),
						contentScale = ContentScale.Fit,
					)
				}
				if (slow) {
					Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center) {
						CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
					}
				}
			}
			Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
				Text(
					stringResource(
						when (state.mode) {
							RebuildMode.POST -> R.string.rebuild_explanation_post
							RebuildMode.TEXT -> R.string.rebuild_explanation_text
							RebuildMode.CHAT -> R.string.rebuild_explanation
						},
					),
					style = MaterialTheme.typography.bodyMedium,
				)
				if (modes.size > 1) {
					Text(stringResource(R.string.rebuild_mode_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
				}
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					Icon(Icons.Expand, contentDescription = null, modifier = Modifier.size(18.dp))
					Text(stringResource(R.string.rebuild_preview_expand), style = MaterialTheme.typography.titleSmall)
				}
			}
		}
	}
	Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
		val post = state.post
		if (state.mode == RebuildMode.TEXT) {
			TextBlocks(state.blocks, remove) { blocks -> onEdit { it.copy(blocks = blocks) } }
		} else if (state.mode == RebuildMode.POST && post != null) {
			OutlinedTextField(
				value = post.caption,
				onValueChange = { caption -> onEdit { it.copy(post = it.post?.copy(caption = caption)) } },
				label = { Text(stringResource(R.string.rebuild_caption)) },
				modifier = Modifier.fillMaxWidth(),
			)
		} else {
			val speakers = speakerCount(state.transcript)
			TranscriptItems(state.transcript, options, speakers, remove, onInsert) { transcript -> onEdit { it.copy(transcript = transcript) } }
			if (speakers > 1) {
				Text(stringResource(R.string.rebuild_speakers), style = MaterialTheme.typography.titleSmall)
				for (speaker in 0 until speakers) {
					OutlinedTextField(
						value = options.nameOf(speaker),
						onValueChange = { name ->
							options { o ->
								val names = MutableList(maxOf(speakers, o.speakerNames.size)) { o.speakerNames.getOrNull(it) ?: "" }
								names[speaker] = name.take(30)
								o.copy(speakerNames = names)
							}
						},
						label = { Text(stringResource(R.string.rebuild_speaker_label, speaker + 1)) },
						singleLine = true,
						modifier = Modifier.fillMaxWidth(),
					)
				}
			}
		}
		Text(stringResource(R.string.rebuild_look), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
		val nameField: @Composable () -> Unit = {
			OutlinedTextField(
				value = options.themName,
				onValueChange = { name -> options { it.copy(themName = name.take(30)) } },
				label = { Text(stringResource(if (state.mode == RebuildMode.POST) R.string.rebuild_author_name else R.string.rebuild_their_name)) },
				singleLine = true,
				modifier = Modifier.fillMaxWidth(),
			)
		}
		if (state.mode == RebuildMode.TEXT) {
			// A text card shows no names.
		} else if (state.mode == RebuildMode.POST) {
			SwitchRow(stringResource(R.string.rebuild_show_name), options.showAvatars) { on -> options { it.copy(showAvatars = on) } }
			// The name only matters when the card shows it.
			if (options.showAvatars) nameField()
		} else {
			nameField()
			SwitchRow(stringResource(R.string.rebuild_show_dates), options.showSeparators) { on -> options { it.copy(showSeparators = on) } }
		}
		SwitchRow(stringResource(R.string.rebuild_dark), options.dark) { on -> options { it.copy(dark = on) } }
	}
}

/** The whole rebuilt image over the text, which stays where it was. */
@Composable
private fun FullPreview(preview: Bitmap, onClose: () -> Unit) {
	Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
		Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
			Column(Modifier.safeDrawingPadding().padding(horizontal = 8.dp)) {
				ScreenBar(stringResource(R.string.rebuild_preview_title), Icons.Back, stringResource(R.string.back_to_editing), onClose)
				ZoomableImage(remember(preview) { preview.asImageBitmap() }, stringResource(R.string.rebuild_preview), Modifier.weight(1f).fillMaxWidth())
			}
		}
	}
}

/**
 * The transcript as the chat it will become. Every bubble is typed in where it stands. The name above it changes who
 * said it, and the menu next to it adds a message above or below, or removes this one.
 */
@Composable
private fun TranscriptItems(transcript: Transcript, options: RebuildOptions, speakers: Int, onRemove: (Removed) -> Unit, onInsert: (Int, TranscriptItem.Message) -> Unit, onChange: (Transcript) -> Unit) {
	// The bubble to move the keyboard to, once it is there.
	var wanted by remember { mutableStateOf<Int?>(null) }
	fun replace(index: Int, item: TranscriptItem?) =
		onChange(Transcript(transcript.items.toMutableList().apply { if (item == null) removeAt(index) else set(index, item) }))
	/** An empty message at [index], by the person of [like], ready to type in. */
	fun add(index: Int, like: TranscriptItem?) {
		val message = (like as? TranscriptItem.Message)?.copy(text = "") ?: TranscriptItem.Message(Side.THEM, "")
		onInsert(index, message)
		wanted = index
	}
	if (transcript.items.isEmpty()) {
		Text(stringResource(R.string.rebuild_empty))
		TonalButton(stringResource(R.string.rebuild_add_message), { add(0, null) }, Modifier.fillMaxWidth(), icon = Icons.Plus)
	}
	transcript.items.forEachIndexed { index, item ->
		val mine = (item as? TranscriptItem.Message)?.side == Side.ME
		Column(
			Modifier.fillMaxWidth().padding(vertical = 4.dp),
			horizontalAlignment = when {
				item is TranscriptItem.Separator -> Alignment.CenterHorizontally
				mine -> Alignment.End
				else -> Alignment.Start
			},
		) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				when (item) {
					is TranscriptItem.Message -> Text(
						when {
							mine -> stringResource(R.string.rebuild_side_me)
							speakers > 1 -> options.nameOf(item.speaker)
							else -> stringResource(R.string.rebuild_side_them)
						},
						style = MaterialTheme.typography.labelMedium,
						color = MaterialTheme.colorScheme.onSurfaceVariant,
						modifier = Modifier
							.clip(MaterialTheme.shapes.small)
							.clickable(onClickLabel = stringResource(R.string.rebuild_change_speaker), role = Role.Button) { replace(index, nextSpeaker(item, speakers)) }
							.heightIn(min = 48.dp)
							.wrapContentHeight()
							.padding(horizontal = 10.dp),
					)
					is TranscriptItem.Separator -> Text(stringResource(R.string.rebuild_separator), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
				}
				BubbleMenu(
					onAddAbove = { add(index, item) },
					onAddBelow = { add(index + 1, item) },
					onRemove = { onRemove(Removed.FromChat(index, item)) },
				)
			}
			val focus = remember { FocusRequester() }
			LaunchedEffect(wanted) {
				if (wanted == index) {
					focus.requestFocus()
					wanted = null
				}
			}
			EditableBubble(
				text = if (item is TranscriptItem.Message) item.text else (item as TranscriptItem.Separator).text,
				kind = when {
					item is TranscriptItem.Separator -> BubbleKind.SEPARATOR
					mine -> BubbleKind.MINE
					else -> BubbleKind.THEIRS
				},
				onText = { text ->
					replace(
						index,
						when (item) {
							is TranscriptItem.Message -> item.copy(text = text)
							is TranscriptItem.Separator -> item.copy(text = text)
						},
					)
				},
				modifier = Modifier.focusRequester(focus),
			)
		}
	}
}

@Composable
private fun BubbleMenu(onAddAbove: () -> Unit, onAddBelow: () -> Unit, onRemove: () -> Unit) {
	var open by remember { mutableStateOf(false) }
	Box {
		IconAction(Icons.More, stringResource(R.string.rebuild_more), { open = true })
		DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.medium, containerColor = MaterialTheme.colorScheme.background, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
			for ((label, icon, action) in listOf(
				Triple(R.string.rebuild_add_above, Icons.AddAbove, onAddAbove),
				Triple(R.string.rebuild_add_below, Icons.AddBelow, onAddBelow),
				Triple(R.string.rebuild_remove, Icons.Trash, onRemove),
			)) {
				DropdownMenuItem(
					text = { Text(stringResource(label), style = MaterialTheme.typography.titleSmall) },
					leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
					onClick = {
						open = false
						action()
					},
				)
			}
		}
	}
}

private enum class BubbleKind { MINE, THEIRS, SEPARATOR }

@Composable
private fun EditableBubble(text: String, kind: BubbleKind, onText: (String) -> Unit, modifier: Modifier) {
	val colors = MaterialTheme.colorScheme
	val ink = if (kind == BubbleKind.MINE) colors.onPrimary else colors.onSurface
	BasicTextField(
		value = text,
		onValueChange = onText,
		textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink),
		cursorBrush = SolidColor(ink),
		modifier = modifier
			.width(IntrinsicSize.Max)
			.widthIn(min = 72.dp, max = 300.dp)
			.heightIn(min = 48.dp),
		decorationBox = { field ->
			Box(
				Modifier
					.background(
						when (kind) {
							BubbleKind.MINE -> colors.primary
							BubbleKind.THEIRS -> colors.surfaceContainerHigh
							BubbleKind.SEPARATOR -> colors.surfaceContainer
						},
						when (kind) {
							BubbleKind.MINE -> RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)
							BubbleKind.THEIRS -> RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
							BubbleKind.SEPARATOR -> CircleShape
						},
					)
					.heightIn(min = 48.dp)
					.padding(horizontal = 18.dp, vertical = 12.dp),
				contentAlignment = Alignment.CenterStart,
			) {
				if (text.isEmpty()) Text(stringResource(R.string.rebuild_type_here), style = MaterialTheme.typography.bodyLarge, color = ink.copy(alpha = 0.6f))
				field()
			}
		},
	)
}

@Composable
private fun TextBlocks(blocks: List<TextBlock>, onRemove: (Removed) -> Unit, onChange: (List<TextBlock>) -> Unit) {
	fun replace(index: Int, block: TextBlock?) = onChange(blocks.toMutableList().apply { if (block == null) removeAt(index) else set(index, block) })
	if (blocks.isEmpty()) Text(stringResource(R.string.rebuild_empty))
	blocks.forEachIndexed { index, block ->
		Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
				OutlinedButton(onClick = { replace(index, block.copy(heading = !block.heading)) }, shape = MaterialTheme.shapes.small) {
					Text(stringResource(if (block.heading) R.string.rebuild_block_heading else R.string.rebuild_block_paragraph))
				}
				Spacer(Modifier.weight(1f))
				IconAction(Icons.Trash, stringResource(R.string.rebuild_remove), { onRemove(Removed.FromText(index, block)) })
			}
			OutlinedTextField(value = block.text, onValueChange = { replace(index, block.copy(text = it)) }, modifier = Modifier.fillMaxWidth())
		}
	}
}

/** The number of other people in the chat: one more than the highest speaker index, at least one. */
private fun speakerCount(transcript: Transcript): Int =
	transcript.items.filterIsInstance<TranscriptItem.Message>().filter { it.side == Side.THEM }.maxOfOrNull { it.speaker + 1 } ?: 1

/** Tapping the side button walks through the other speakers, then Me, then back to the first speaker. */
private fun nextSpeaker(message: TranscriptItem.Message, speakers: Int): TranscriptItem.Message = when {
	message.side == Side.ME -> message.copy(side = Side.THEM, speaker = 0)
	message.speaker + 1 < speakers -> message.copy(speaker = message.speaker + 1)
	else -> message.copy(side = Side.ME, speaker = 0)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
	Row(
		Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
		verticalAlignment = Alignment.CenterVertically,
	) {
		Text(label, Modifier.weight(1f))
		Switch(checked = checked, onCheckedChange = null)
	}
}

private fun RebuildMode.label(): Int = when (this) {
	RebuildMode.CHAT -> R.string.rebuild_mode_chat
	RebuildMode.POST -> R.string.rebuild_mode_post
	RebuildMode.TEXT -> R.string.rebuild_mode_text
}
