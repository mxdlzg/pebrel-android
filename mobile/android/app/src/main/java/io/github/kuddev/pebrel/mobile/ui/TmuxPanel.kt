package io.github.kuddev.pebrel.mobile.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kuddev.pebrel.mobile.R
import io.github.kuddev.pebrel.mobile.connection.TmuxAction

private val pages = listOf(
    R.string.tmux_window to listOf(
        TmuxAction.PREVIOUS to R.string.tmux_previous,
        TmuxAction.NEXT to R.string.tmux_next,
        TmuxAction.NEW to R.string.tmux_new,
        TmuxAction.LAST to R.string.tmux_last,
        TmuxAction.WINDOWS to R.string.tmux_windows,
        TmuxAction.RENAME to R.string.tmux_rename,
    ),
    R.string.tmux_pane to listOf(
        TmuxAction.HORIZONTAL to R.string.tmux_horizontal,
        TmuxAction.VERTICAL to R.string.tmux_vertical,
        TmuxAction.ZOOM to R.string.tmux_zoom,
        TmuxAction.CYCLE to R.string.tmux_cycle,
        TmuxAction.NUMBERS to R.string.tmux_numbers,
        TmuxAction.COPY to R.string.tmux_copy,
    ),
    R.string.tmux_navigate to listOf(
        TmuxAction.LEFT to R.string.tmux_left,
        TmuxAction.UP to R.string.tmux_up,
        TmuxAction.DOWN to R.string.tmux_down,
        TmuxAction.RIGHT to R.string.tmux_right,
        TmuxAction.SESSIONS to R.string.tmux_sessions,
        TmuxAction.DETACH to R.string.tmux_detach,
    ),
)

@Composable
internal fun TmuxPanel(prefix: Char, changePrefix: (Char) -> Unit, close: () -> Unit, send: (TmuxAction) -> Unit) {
    var page by remember { mutableIntStateOf(0) }
    var choosing by remember { mutableStateOf(false) }
    var detach by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().heightIn(max = 200.dp).verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    pages.forEachIndexed { index, (label, _) ->
                        FilterChip(selected = page == index, onClick = { page = index },
                            label = { Text(stringResource(label)) })
                        Spacer(Modifier.width(4.dp))
                    }
                    Box {
                        TextButton({ choosing = true }) { Text("Ctrl+" + prefix.uppercaseChar()) }
                        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                            for (letter in listOf('b', 'a') + ('c'..'z')) {
                                DropdownMenuItem(text = {
                                    Text(stringResource(R.string.tmux_prefix) + " Ctrl+" + letter.uppercaseChar())
                                }, onClick = { changePrefix(letter); choosing = false })
                            }
                        }
                    }
                }
                TextButton(close) { Text(stringResource(R.string.close)) }
            }
            pages[page].second.chunked(3).forEach { actions ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    actions.forEach { (action, label) ->
                        FilledTonalButton(onClick = {
                            if (action == TmuxAction.DETACH) detach = true
                            else {
                                send(action)
                                when (action) {
                                    TmuxAction.WINDOWS, TmuxAction.SESSIONS, TmuxAction.RENAME, TmuxAction.COPY -> close()
                                    else -> Unit
                                }
                            }
                        }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(4.dp)) { Text(stringResource(label)) }
                    }
                }
            }
        }
    }
    if (detach) AlertDialog(onDismissRequest = { detach = false },
        text = { Text(stringResource(R.string.tmux_confirm)) },
        confirmButton = {
            TextButton({ detach = false; send(TmuxAction.DETACH); close() }) {
                Text(stringResource(R.string.tmux_detach))
            }
        },
        dismissButton = { TextButton({ detach = false }) { Text(stringResource(R.string.close)) } })
}
