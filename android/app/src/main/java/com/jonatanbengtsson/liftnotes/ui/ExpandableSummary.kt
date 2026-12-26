package com.jonatanbengtsson.liftnotes.ui

import androidx.annotation.PluralsRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp

/**
 * The number of [items] in the words of [countText], which shows or hides them below it when tapped. They're
 * hidden at first. A single item is shown right away as its [singleText], and nothing is shown if there are none.
 */
@Composable
fun <T> ExpandableSummary(
    items: List<T>,
    @PluralsRes countText: Int,
    singleText: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    itemContent: @Composable (T) -> Unit
) {
    if (items.isEmpty()) return
    if (items.size == 1) {
        SecondaryText(singleText(items.first()), modifier)
        return
    }
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .toggleable(value = expanded, onValueChange = { expanded = it })
                .padding(top = 4.dp, bottom = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val chevronRotation by animateFloatAsState(if (expanded) 90f else 0f)
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp).rotate(chevronRotation),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = pluralStringResource(countText, items.size, items.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(start = 20.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items.forEach { itemContent(it) }
            }
        }
    }
}
