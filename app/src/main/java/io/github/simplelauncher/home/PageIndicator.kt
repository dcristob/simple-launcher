package io.github.simplelauncher.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Page dots; takes the same height but draws nothing when there is a single page. */
@Composable
fun PageIndicator(pageCount: Int, current: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (pageCount <= 1) return@Row
        repeat(pageCount) { i ->
            Box(
                Modifier
                    .size(if (i == current) 8.dp else 6.dp)
                    .background(Color.White.copy(alpha = if (i == current) 0.95f else 0.5f), CircleShape),
            )
        }
    }
}
