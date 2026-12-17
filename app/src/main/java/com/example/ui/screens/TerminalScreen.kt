package com.example.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.DistroEnvironmentEntity
import com.example.data.preferences.AppSettings
import com.example.domain.model.DistroId
import com.example.terminal.AnsiTerminalBuffer
import com.example.terminal.PtySessionController
import com.example.ui.components.StatusPill
import com.example.ui.components.brandColor
import com.example.ui.theme.InfinityDimens
import com.example.ui.theme.InfinityError
import com.example.ui.theme.InfinityPrimary
import com.example.ui.theme.TerminalPalettes
import com.example.ui.theme.resolveTerminalFontFamily
import kotlinx.coroutines.flow.collectLatest

@Composable
fun TerminalScreen(
    installedDistros: Map<DistroId, DistroEnvironmentEntity>,
    sessions: List<PtySessionController>,
    activeSessionId: String?,
    settings: AppSettings,
    onSelectSession: (String) -> Unit,
    onNewSession: (DistroId) -> Unit,
    onCloseSession: (String) -> Unit,
    onNavigateToDistros: () -> Unit,
) {
    val activeController = sessions.firstOrNull { it.sessionId == activeSessionId } ?: sessions.firstOrNull()
    val installedList = DistroId.entries.filter { installedDistros[it]?.isInstalled == true }

    if (activeController == null) {
        EmptyTerminalView(
            installedList = installedList,
            onNewSession = onNewSession,
            onNavigateToDistros = onNavigateToDistros,
        )
        return
    }

    val sessionState by activeController.state.collectAsStateWithLifecycle()
    val palette = remember(settings.terminalColorScheme) { TerminalPalettes.byId(settings.terminalColorScheme) }
    val fontFamily = remember(settings.terminalFontFamily) { resolveTerminalFontFamily(settings.terminalFontFamily) }
    val clipboard = LocalClipboardManager.current

    var commandInput by remember(activeController.sessionId) { mutableStateOf("") }
    var historyCursor by remember(activeController.sessionId) { mutableIntStateOf(-1) }
    var ctrlArmed by remember { mutableStateOf(false) }
    var altArmed by remember { mutableStateOf(false) }
    var shiftArmed by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val density = LocalDensity.current

    val toneGenerator = remember {
        try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
        } catch (_: Exception) {
            null
        }
    }
    DisposableEffect(Unit) {
        onDispose { toneGenerator?.release() }
    }

    LaunchedEffect(activeController, settings.bellSoundEnabled) {
        activeController.bellEvents.collectLatest {
            if (settings.bellSoundEnabled) {
                toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
            }
        }
    }

    LaunchedEffect(sessionState.lines.size) {
        if (sessionState.lines.isNotEmpty()) {
            listState.scrollToItem(sessionState.lines.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        // Session Tabs & Actions Bar (compact 48dp toolbar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                sessions.forEach { session ->
                    val isSelected = session.sessionId == activeController.sessionId
                    Surface(
                        shape = RoundedCornerShape(InfinityDimens.CornerSmall),
                        color = if (isSelected) session.distro.brandColor().copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) session.distro.brandColor() else MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .widthIn(min = 104.dp)
                            .height(36.dp)
                            .clickable { onSelectSession(session.sessionId) }
                            .testTag("terminal_tab_${session.sessionId}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                        ) {
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier.padding(end = 6.dp),
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onCloseSession(session.sessionId) }
                                    .testTag("close_tab_${session.sessionId}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close ${session.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }

                // Quick "+ Ubuntu" / "+ Kali" compact buttons for installed distros
                installedList.forEach { distro ->
                    Surface(
                        shape = RoundedCornerShape(InfinityDimens.CornerSmall),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, distro.brandColor().copy(alpha = 0.55f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                            .clickable { onNewSession(distro) }
                            .testTag("new_session_${distro.id}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "New ${distro.displayName} session",
                                tint = distro.brandColor(),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = distro.displayName.substringBefore(" "),
                                style = MaterialTheme.typography.labelSmall,
                                color = distro.brandColor(),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(44.dp)
                        .clip(RoundedCornerShape(InfinityDimens.CornerSmall))
                        .clickable {
                            clipboard.setText(AnnotatedString(activeController.getPlainText()))
                        }
                        .testTag("terminal_copy_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "Copy terminal output",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(44.dp)
                        .clip(RoundedCornerShape(InfinityDimens.CornerSmall))
                        .clickable {
                            val clip = clipboard.getText()?.text
                            if (!clip.isNullOrEmpty()) {
                                commandInput += clip
                            }
                        }
                        .testTag("terminal_paste_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentPaste,
                        contentDescription = "Paste from clipboard",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(44.dp)
                        .clip(RoundedCornerShape(InfinityDimens.CornerSmall))
                        .clickable { activeController.clearScreen() }
                        .testTag("terminal_clear_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ClearAll,
                        contentDescription = "Clear terminal",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

        // Runtime Info Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background.copy(alpha = 0.92f))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${sessionState.runtimeModeLabel} • ${sessionState.columns}x${sessionState.rows}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.promptPrimary,
            )
            StatusPill(
                text = if (sessionState.isRunning) "PTY Active" else "Exited",
                color = if (sessionState.isRunning) palette.promptSecondary else InfinityError,
            )
        }

        // Terminal Output Viewport (with text selection + dynamic resize measurement)
        SelectionContainer(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    val charWidthPx = with(density) { (settings.terminalFontSizeSp * 0.62f).sp.toPx() }.coerceAtLeast(6f)
                    val lineHeightPx = with(density) { (settings.terminalFontSizeSp * 1.38f).sp.toPx() }.coerceAtLeast(12f)
                    val cols = (size.width / charWidthPx).toInt().coerceIn(40, 240)
                    val rows = (size.height / lineHeightPx).toInt().coerceIn(10, 100)
                    activeController.resize(cols, rows)
                },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("terminal_output_list"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(sessionState.lines) { line ->
                    val annotated = remember(line, palette) {
                        AnsiTerminalBuffer.renderAnnotatedLine(line, palette)
                    }
                    Text(
                        text = annotated,
                        style = TextStyle(
                            fontFamily = fontFamily,
                            fontSize = settings.terminalFontSizeSp.sp,
                            lineHeight = (settings.terminalFontSizeSp * 1.38f).sp,
                            color = palette.foreground,
                        ),
                    )
                }
            }
        }

        // Extra Keyboard Toolbar (ESC, TAB, CTRL, ALT, SHIFT, UP, DOWN, LEFT, RIGHT, HOME, END)
        if (settings.extraKeyboardEnabled) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ExtraKeyButton("ESC", false) { activeController.sendRaw("\u001B") }
                ExtraKeyButton("TAB", false) { activeController.sendRaw("\t") }
                ExtraKeyButton("CTRL", ctrlArmed) { ctrlArmed = !ctrlArmed }
                ExtraKeyButton("ALT", altArmed) { altArmed = !altArmed }
                ExtraKeyButton("SHIFT", shiftArmed) { shiftArmed = !shiftArmed }
                ExtraKeyButton("UP", false) {
                    val hist = sessionState.commandHistory
                    if (hist.isNotEmpty()) {
                        val nextIdx = (historyCursor + 1).coerceAtMost(hist.lastIndex)
                        historyCursor = nextIdx
                        commandInput = hist[nextIdx]
                    } else {
                        activeController.sendRaw("\u001B[A")
                    }
                }
                ExtraKeyButton("DOWN", false) {
                    val hist = sessionState.commandHistory
                    if (historyCursor > 0) {
                        historyCursor--
                        commandInput = hist[historyCursor]
                    } else {
                        historyCursor = -1
                        commandInput = ""
                        activeController.sendRaw("\u001B[B")
                    }
                }
                ExtraKeyButton("LEFT", false) { activeController.sendRaw("\u001B[D") }
                ExtraKeyButton("RIGHT", false) { activeController.sendRaw("\u001B[C") }
                ExtraKeyButton("HOME", false) { activeController.sendRaw("\u001B[H") }
                ExtraKeyButton("END", false) { activeController.sendRaw("\u001B[F") }
                ExtraKeyButton("CTRL+C", false) {
                    activeController.sendInterrupt()
                    ctrlArmed = false
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

        // Interactive Command Line Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (ctrlArmed) "^" else "$",
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.promptPrimary,
                ),
            )
            BasicTextField(
                value = commandInput,
                onValueChange = { newVal ->
                    if (ctrlArmed && newVal.length > commandInput.length) {
                        val ch = newVal.last().uppercaseChar()
                        if (ch in 'A'..'Z') {
                            val ctrlChar = (ch.code - 'A'.code + 1).toChar().toString()
                            activeController.sendRaw(ctrlChar)
                            if (ch == 'L') activeController.clearScreen()
                            ctrlArmed = false
                            return@BasicTextField
                        }
                    }
                    if (altArmed && newVal.length > commandInput.length) {
                        val ch = newVal.last()
                        activeController.sendRaw("\u001B$ch")
                        altArmed = false
                        return@BasicTextField
                    }
                    commandInput = if (shiftArmed && newVal.length > commandInput.length) {
                        commandInput + newVal.substring(commandInput.length).uppercase()
                    } else {
                        newVal
                    }
                    shiftArmed = false
                },
                singleLine = true,
                cursorBrush = SolidColor(palette.cursor),
                textStyle = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = 14.sp,
                    color = palette.foreground,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        activeController.executeCommand(commandInput)
                        commandInput = ""
                        historyCursor = -1
                    },
                ),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(InfinityDimens.CornerSmall))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(InfinityDimens.CornerSmall),
                            )
                            .background(palette.background)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        if (commandInput.isEmpty()) {
                            Text(
                                text = "Enter Bash command for ${activeController.distro.displayName}...",
                                style = TextStyle(
                                    fontFamily = fontFamily,
                                    fontSize = 13.sp,
                                    color = palette.foreground.copy(alpha = 0.48f),
                                ),
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("terminal_command_input"),
            )

            IconButton(
                onClick = {
                    activeController.executeCommand(commandInput)
                    commandInput = ""
                    historyCursor = -1
                },
                modifier = Modifier.testTag("terminal_send_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Run command",
                    tint = InfinityPrimary,
                )
            }
        }
    }
}

@Composable
private fun ExtraKeyButton(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(InfinityDimens.CornerSmall),
        color = if (active) InfinityPrimary else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (active) InfinityPrimary else MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clickable(onClick = onClick)
            .testTag("extra_key_$label"),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 11.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun EmptyTerminalView(
    installedList: List<DistroId>,
    onNewSession: (DistroId) -> Unit,
    onNavigateToDistros: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(InfinityDimens.ScreenPadding),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(InfinityDimens.ComponentGap),
        ) {
            Icon(
                imageVector = Icons.Outlined.Terminal,
                contentDescription = null,
                tint = InfinityPrimary,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = "No Active Terminal Session",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (installedList.isEmpty()) {
                    "Install Ubuntu or Kali Linux first to launch an interactive Bash shell."
                } else {
                    "Launch an interactive Bash terminal session for an installed Linux distribution."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (installedList.isEmpty()) {
                Button(
                    onClick = onNavigateToDistros,
                    shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = InfinityPrimary, contentColor = Color.White),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("Install a Linux Distribution")
                }
            } else {
                installedList.forEach { distro ->
                    Button(
                        onClick = { onNewSession(distro) },
                        shape = RoundedCornerShape(InfinityDimens.CornerMedium),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = distro.brandColor(), contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("empty_launch_${distro.id}"),
                    ) {
                        Text("Launch ${distro.displayName} Terminal")
                    }
                }
            }
        }
    }
}
