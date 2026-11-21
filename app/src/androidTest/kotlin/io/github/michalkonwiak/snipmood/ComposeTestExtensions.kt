package io.github.michalkonwiak.snipmood

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText

fun ComposeTestRule.onAllNodesWithTextCount(text: String): Int = onAllNodesWithText(text).fetchSemanticsNodes().size

fun ComposeTestRule.onAllNodesWithContentDescriptionCount(description: String): Int =
	onAllNodesWithContentDescription(description).fetchSemanticsNodes().size
