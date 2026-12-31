package io.github.kuddev.pebrel.mobile.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.kuddev.pebrel.mobile.R
import io.github.kuddev.pebrel.mobile.connection.*
import io.github.kuddev.pebrel.mobile.session.*
import io.github.kuddev.pebrel.terminal.TerminalFrame
import kotlinx.coroutines.*

private fun TerminalFrame.logicalText() = buildString {
    rows.forEachIndexed { i, row ->
        append(row?.text?.trimEnd().orEmpty())
        if (wrapped?.getOrNull(i) != true) appendLine()
    }
}

internal class PathPicker {
    var visible by mutableStateOf(false)
    var initial by mutableStateOf("")
    var recent by mutableStateOf(emptyList<String>())
    var destination by mutableStateOf<String?>(null)
    var sshPane by mutableStateOf<DesktopPane?>(null)
    var directory by mutableStateOf("")

    fun show(selected: String = "", context: String = "") {
        val found = TerminalPaths.scan(context)
        initial = found.firstOrNull { selected.isNotBlank() && it.contains(selected.trim()) }
            ?: TerminalPaths.scan(selected).firstOrNull() ?: found.firstOrNull() ?: selected.trim().take(1024)
        recent = (found + recent).distinct().take(40)
        visible = true
    }
}

// Keep paths in memory only while viewing this terminal. Sample immutable frames off the UI thread.
@Composable
internal fun terminalFiles(repository: SessionRepository, identity: String,
                           desktop: DesktopWorkspace? = null, pane: DesktopPane? = null,
                           local: LocalSession? = null): PathPicker {
    val state = remember(identity, desktop?.runtimeProcess, desktop?.connectionGeneration, local?.terminal) {
        PathPicker().apply {
            destination = local?.id
            sshPane = pane?.takeIf { !it.sshDestination.isNullOrBlank() }
            directory = sshPane?.cwd?.takeIf { it.startsWith('/') }.orEmpty()
        }
    }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(state, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last: TerminalFrame? = null
            var legacy = ""
            while (isActive) {
                val output = repository.output.value.takeIf { desktop != null && it.target == identity }
                val frame = local?.terminal?.frame ?: output?.frame
                val text = if (frame == null) output?.text.orEmpty() else ""
                if (!state.visible && (frame !== last || text != legacy)) {
                    last = frame
                    legacy = text
                    val paths = withContext(Dispatchers.Default) { TerminalPaths.scan(frame?.logicalText() ?: text) }
                    if (paths.isNotEmpty()) state.recent = (paths + state.recent).distinct().take(40)
                }
                delay(1200)
            }
        }
    }
    if (state.visible) key(state) { FilePickerDialog(state, repository, desktop, pane, local) }
    return state
}

@Composable
private fun FilePickerDialog(state: PathPicker, repository: SessionRepository, desktop: DesktopWorkspace?,
                             pane: DesktopPane?, local: LocalSession?) {
    val sessions by repository.sessions.collectAsStateWithLifecycle()
    val hosts = sessions.filter { it.files != null && it.status == "ready" && (local == null || it.id == local.id) }
    val remote = hosts.find { it.id == state.destination }
    val sources = desktop?.panes.orEmpty().filter { !it.sshDestination.isNullOrBlank() && !it.tabId.isNullOrBlank() }
    val bound = state.sshPane
    val ssh = sources.find { bound != null && it.id == bound.id && it.window == bound.window &&
        it.tabId == bound.tabId && it.sshDestination == bound.sshDestination }
    val pc = desktop != null && pane?.sshDestination == null && state.destination == null && bound == null
    val viaDesktop = pc || ssh != null
    var path by remember { mutableStateOf(state.initial) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var file by remember { mutableStateOf<DesktopTab?>(null) }
    var pdf by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }
    LaunchedEffect(state) {
        if (desktop != null && pane != null && desktop.status == "ready") {
            try {
                val tail = repository.desktopTabs(desktop.id).recentOutput(pane)
                val paths = withContext(Dispatchers.Default) { TerminalPaths.scan(tail) }
                state.recent = (state.recent.take(1) + paths + state.recent).distinct().take(40)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Older hosts still have the on-screen list. */ }
        }
    }
    var entry by remember { mutableStateOf<SftpEntry?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val base = if (pc) pane?.cwd.orEmpty() else state.directory
    val absolute = TerminalPaths.resolve(path.trim(), base, !pc)
    val clipboard = rememberReaderClipboard(stringResource(R.string.paths_title)) { failure = "clipboard_failed" }
    fun close() { state.visible = false }
    fun back() {
        if (pdf != null) pdf = null
        else if (file != null || entry != null) { file = null; entry = null } else close()
    }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            val tab = file
            val remoteEntry = entry
            val document = pdf
            if (document != null) {
                TerminalPdf(document.first, document.second, ::back)
            } else if (tab != null && desktop != null) {
                val current = desktop.tabs.find { it.key == tab.key } ?: tab
                if (current.readable) DesktopFileScreen(desktop, current, repository, ::back, ::back, { file = it })
                else LaunchedEffect(tab) { file = null; failure = "unsupported_file" }
            } else if (remoteEntry != null && remote != null) {
                SftpFileScreen(remote, SftpTab(remoteEntry.path, remote.id, remoteEntry), ::back, ::back, { entry = it }, ::back)
            } else Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.paths_title), style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.alignByBaseline())
                    TextButton(::close, Modifier.alignByBaseline()) { Text(stringResource(R.string.close)) }
                }
                LazyColumn(Modifier.weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Box {
                            OutlinedButton({ menu = true }, enabled = !busy) {
                                Text(when {
                                    ssh != null -> stringResource(R.string.paths_ssh) + " · " + ssh.sshDestination + " #" + ssh.id
                                    pc -> stringResource(R.string.paths_pc) + " · " + desktop?.host?.name.orEmpty()
                                    remote != null -> "SFTP · " + remote.host?.name + " · " + remote.host?.address
                                    else -> stringResource(R.string.paths_connect)
                                } + " ▾")
                            }
                            DropdownMenu(menu, { menu = false }) {
                                if (desktop != null && pane?.sshDestination == null) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.paths_pc)) }, onClick = {
                                        state.destination = null; state.sshPane = null
                                        state.directory = ""; failure = null; menu = false
                                    })
                                }
                                sources.forEach { source ->
                                    DropdownMenuItem(text = {
                                        Text(stringResource(R.string.paths_ssh) + " · " + source.sshDestination +
                                            " #" + source.id + " · " + source.displayTitle)
                                    }, onClick = {
                                        state.destination = null
                                        state.sshPane = source
                                        state.directory = source.cwd.takeIf { it.startsWith('/') }.orEmpty()
                                        failure = null; menu = false
                                    })
                                }
                                hosts.forEach { host ->
                                    DropdownMenuItem(text = {
                                        Text(host.host?.name.orEmpty() + " · " + host.host?.user + "@" +
                                            host.host?.address + ":" + host.host?.port + " · " + host.title)
                                    }, onClick = {
                                        if (state.destination != host.id) state.directory = ""
                                        state.sshPane = null
                                        state.destination = host.id; failure = null; menu = false
                                    })
                                }
                                if (hosts.isEmpty() && sources.isEmpty()) DropdownMenuItem(text = { Text(stringResource(R.string.paths_hint)) },
                                    enabled = false, onClick = {})
                            }
                        }
                        if (!viaDesktop && remote == null) Text(stringResource(R.string.paths_hint))
                        if (ssh != null) Text(stringResource(R.string.paths_ssh_note), style = MaterialTheme.typography.bodySmall)
                    }
                    item {
                        OutlinedTextField(path, { path = it; failure = null }, Modifier.fillMaxWidth(),
                            enabled = !busy, label = { Text(stringResource(R.string.paths_path)) }, maxLines = 4)
                        if (!pc && !path.startsWith('/')) {
                            OutlinedTextField(state.directory, { state.directory = it; failure = null },
                                Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                                label = { Text(stringResource(R.string.paths_dir)) })
                        }
                        if (absolute != null && absolute != path) Text(absolute, style = MaterialTheme.typography.bodySmall)
                        if (viaDesktop) Text(stringResource(if (desktop?.allowInput == true) {
                            if (pc && path.endsWith(".pdf", true)) R.string.paths_pdf else R.string.paths_notice
                        }
                            else R.string.composer_pc_read_only_short), style = MaterialTheme.typography.bodySmall)
                        if (path.isNotBlank() && absolute == null) Text(stringResource(R.string.paths_absolute))
                        failure?.let { Text(when {
                            pc && path.endsWith(".pdf", true) && it == "invalid_params" -> stringResource(R.string.paths_pdf_update)
                            bound != null && it in setOf("invalid_params", "method_not_found", "ssh_not_ready") ->
                                stringResource(R.string.paths_ssh_error)
                            viaDesktop -> tabFailureText(it)
                            else -> sftpFailureText(it)
                        },
                            color = MaterialTheme.colorScheme.error) }
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    item { Text(stringResource(R.string.paths_recent), style = MaterialTheme.typography.titleMedium) }
                    items(state.recent, key = { it }) { candidate ->
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer,
                            onClick = {
                                path = candidate
                                failure = null
                                scope.launch { listState.scrollToItem(0) }
                            }, enabled = !busy) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(candidate.substringAfterLast('/').substringAfterLast('\\'),
                                    style = MaterialTheme.typography.titleSmall)
                                Text(candidate, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ clipboard.copy(absolute ?: path, 0) }, enabled = path.isNotBlank()) {
                        Text(stringResource(if (clipboard.copied == 0) R.string.reader_copied else R.string.reader_copy))
                    }
                    Button({
                        val target = absolute ?: return@Button
                        busy = true
                        scope.launch {
                            try {
                                if (viaDesktop && desktop != null && pane != null) {
                                    val client = repository.desktopTabs(desktop.id)
                                    if (pc && target.endsWith(".pdf", ignoreCase = true)) {
                                        val owner = desktop.tabs.first { it.window == pane.window && it.id == pane.tabId }
                                        pdf = target.substringAfterLast('/').substringAfterLast('\\') to client.read(owner, target).bytes
                                    } else {
                                        file = client.openFile(ssh?.window ?: pane.window, target, ssh)
                                    }
                                } else if (remote != null) {
                                    val result = checkNotNull(remote.files).stat(target)
                                    if (result.directory) failure = "SFTP_FILE_TYPE" else entry = result
                                }
                            } catch (e: CancellationException) { throw e }
                            catch (e: Exception) { failure = if (viaDesktop) tabFailureCode(e) else sftpFailureCode(e) }
                            finally { busy = false }
                        }
                    }, enabled = !busy && absolute != null && (if (viaDesktop) desktop?.allowInput == true &&
                        desktop.status == "ready" else remote != null)) { Text(stringResource(R.string.paths_view)) }
                }
            }
        }
    }
}
