package io.github.simplelauncher.home

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.ui.LocalAppearance

const val SEARCH_BAR_TAG = "search_bar"
const val SEARCH_MIC_TAG = "search_mic"
val SEARCH_BAR_HEIGHT = 48.dp

/**
 * The home search pill. A tap opens the drawer's search, the mic starts voice typing, a long press
 * reports its position in window coordinates (as [io.github.simplelauncher.gestures.HomeTouch.LongPress]
 * does). Its touches are consumed here, so the home gesture detector never classifies them.
 */
@Composable
fun SearchBar(
    micAvailable: Boolean,
    onTap: () -> Unit,
    onMic: () -> Unit,
    onLongPress: (Offset) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    var origin by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(Offset.Zero) }
    var pressed by remember { mutableStateOf(false) }
    val surface = MaterialTheme.colorScheme.surface
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = LocalAppearance.current.dock.paddingDp.dp, vertical = 4.dp)
            .height(SEARCH_BAR_HEIGHT)
            .clip(RoundedCornerShape(50))
            .background(if (pressed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f).compositeOver(surface.copy(alpha = 0.85f)) else surface.copy(alpha = 0.85f))
            .onGloballyPositioned {
                origin = it.positionInWindow()
                size = Offset(it.size.width.toFloat(), it.size.height.toFloat())
            }
            .pointerInput(enabled) {
                if (enabled) detectTapGestures(
                    onPress = {
                        pressed = true
                        try { tryAwaitRelease() } finally { pressed = false }
                    },
                    onTap = { tap() },
                    onLongPress = { longPress(origin + it) },
                )
            }
            // Accessibility: the pointer handler above is invisible to TalkBack and switch access.
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (enabled) {
                    onClick { tap(); true }
                    onLongClick { longPress(origin + size / 2f); true }
                }
            }
            .testTag(SEARCH_BAR_TAG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Search,
            contentDescription = null,
            modifier = Modifier.padding(start = 16.dp).size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.search_bar_hint),
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
        if (micAvailable) {
            IconButton(onClick = onMic, enabled = enabled, modifier = Modifier.testTag(SEARCH_MIC_TAG)) {
                Icon(
                    painterResource(R.drawable.ic_mic),
                    contentDescription = stringResource(R.string.search_voice),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
