package com.example.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.ui.theme.TerminalColorPalette

data class StyledSpan(
    val text: String,
    val fgColorIndex: Int? = null,
    val fgRgb: Int? = null,
    val bgColorIndex: Int? = null,
    val bold: Boolean = false,
    val underline: Boolean = false,
)

private data class CellStyle(
    val fgColorIndex: Int? = null,
    val fgRgb: Int? = null,
    val bgColorIndex: Int? = null,
    val bold: Boolean = false,
    val underline: Boolean = false,
)

data class TerminalLine(
    val segments: List<StyledSpan> = emptyList(),
) {
    val plainText: String
        get() = buildString {
            for (seg in segments) append(seg.text)
        }
}

/**
 * Stateful ANSI/VT100 terminal screen & scrollback buffer.
 * Tracks per-cell styles so carriage-return (\r), backspace (\b),
 * and CSI erase (\u001B[K) always render accurately.
 */
class AnsiTerminalBuffer(
    private var maxScrollbackLines: Int = 2000,
) {
    private val lines = mutableListOf(StringBuilder())
    private val cellStyles = mutableListOf(mutableListOf<CellStyle>())
    private var cursorRow = 0
    private var cursorCol = 0

    private var currentStyle = CellStyle()

    private val escapeAccumulator = StringBuilder()
    private var inEscape = false

    @Synchronized
    fun setMaxScrollback(maxLines: Int) {
        maxScrollbackLines = maxLines.coerceIn(500, 10000)
        trimScrollback()
    }

    @Synchronized
    fun appendText(chunk: String) {
        for (ch in chunk) {
            if (inEscape) {
                escapeAccumulator.append(ch)
                if (isEscapeSequenceComplete(escapeAccumulator)) {
                    processEscapeSequence(escapeAccumulator.toString())
                    escapeAccumulator.clear()
                    inEscape = false
                }
                continue
            }

            when (ch) {
                '\u001B' -> {
                    inEscape = true
                    escapeAccumulator.clear()
                    escapeAccumulator.append(ch)
                }
                '\r' -> {
                    cursorCol = 0
                }
                '\n' -> {
                    cursorRow++
                    cursorCol = 0
                    ensureRowExists(cursorRow)
                    trimScrollback()
                }
                '\b' -> {
                    if (cursorCol > 0) cursorCol--
                }
                '\t' -> {
                    val spaces = 4 - (cursorCol % 4)
                    repeat(spaces) { writePrintableChar(' ') }
                }
                '\u0007' -> {
                    // Handled at session controller level
                }
                else -> {
                    if (ch.code >= 0x20) {
                        writePrintableChar(ch)
                    }
                }
            }
        }
    }

    @Synchronized
    fun clear() {
        lines.clear()
        cellStyles.clear()
        lines.add(StringBuilder())
        cellStyles.add(mutableListOf())
        cursorRow = 0
        cursorCol = 0
    }

    @Synchronized
    fun snapshotLines(): List<TerminalLine> {
        return lines.mapIndexed { idx, sb ->
            val styles = cellStyles[idx]
            if (sb.isEmpty()) {
                TerminalLine(emptyList())
            } else {
                val spans = mutableListOf<StyledSpan>()
                var runStart = 0
                var runStyle = styles.getOrElse(0) { CellStyle() }
                for (col in 1 until sb.length) {
                    val st = styles.getOrElse(col) { CellStyle() }
                    if (st != runStyle) {
                        spans.add(
                            StyledSpan(
                                text = sb.substring(runStart, col),
                                fgColorIndex = runStyle.fgColorIndex,
                                fgRgb = runStyle.fgRgb,
                                bgColorIndex = runStyle.bgColorIndex,
                                bold = runStyle.bold,
                                underline = runStyle.underline,
                            ),
                        )
                        runStart = col
                        runStyle = st
                    }
                }
                spans.add(
                    StyledSpan(
                        text = sb.substring(runStart, sb.length),
                        fgColorIndex = runStyle.fgColorIndex,
                        fgRgb = runStyle.fgRgb,
                        bgColorIndex = runStyle.bgColorIndex,
                        bold = runStyle.bold,
                        underline = runStyle.underline,
                    ),
                )
                TerminalLine(spans)
            }
        }
    }

    @Synchronized
    fun snapshotPlainText(): String = lines.joinToString("\n") { it.toString() }

    private fun writePrintableChar(ch: Char) {
        ensureRowExists(cursorRow)
        val sb = lines[cursorRow]
        val styles = cellStyles[cursorRow]
        while (sb.length < cursorCol) {
            sb.append(' ')
            styles.add(CellStyle())
        }
        if (cursorCol < sb.length) {
            sb.setCharAt(cursorCol, ch)
            styles[cursorCol] = currentStyle
        } else {
            sb.append(ch)
            styles.add(currentStyle)
        }
        cursorCol++
    }

    private fun ensureRowExists(row: Int) {
        while (lines.size <= row) {
            lines.add(StringBuilder())
            cellStyles.add(mutableListOf())
        }
    }

    private fun trimScrollback() {
        while (lines.size > maxScrollbackLines) {
            lines.removeAt(0)
            cellStyles.removeAt(0)
            if (cursorRow > 0) cursorRow--
        }
    }

    private fun isEscapeSequenceComplete(buf: CharSequence): Boolean {
        if (buf.length < 2) return false
        val second = buf[1]
        if (second == '[') {
            if (buf.length > 64) return true
            val last = buf.last()
            return last.code in 0x40..0x7E && buf.length >= 3
        }
        if (second == ']') {
            val str = buf.toString()
            return str.endsWith('\u0007') || str.endsWith("\u001B\\") || buf.length > 256
        }
        return true
    }

    private fun processEscapeSequence(seq: String) {
        if (!seq.startsWith("\u001B[")) return
        val cmd = seq.last()
        val paramsRaw = seq.substring(2, seq.length - 1)
        when (cmd) {
            'm' -> applySgr(paramsRaw)
            'J' -> {
                val mode = paramsRaw.toIntOrNull() ?: 0
                if (mode == 2 || mode == 3) {
                    clear()
                }
            }
            'K' -> {
                ensureRowExists(cursorRow)
                val sb = lines[cursorRow]
                val styles = cellStyles[cursorRow]
                if (cursorCol < sb.length) {
                    sb.delete(cursorCol, sb.length)
                    while (styles.size > cursorCol) {
                        styles.removeAt(styles.lastIndex)
                    }
                }
            }
            'H', 'f' -> {
                if (paramsRaw.isEmpty()) {
                    cursorRow = 0
                    cursorCol = 0
                }
            }
            'G' -> {
                cursorCol = ((paramsRaw.toIntOrNull() ?: 1) - 1).coerceAtLeast(0)
            }
        }
    }

    private fun applySgr(paramsRaw: String) {
        if (paramsRaw.isBlank()) {
            currentStyle = CellStyle()
            return
        }
        val codes = paramsRaw.split(';').mapNotNull { it.toIntOrNull() }
        var i = 0
        while (i < codes.size) {
            when (val code = codes[i]) {
                0 -> currentStyle = CellStyle()
                1 -> currentStyle = currentStyle.copy(bold = true)
                4 -> currentStyle = currentStyle.copy(underline = true)
                22 -> currentStyle = currentStyle.copy(bold = false)
                24 -> currentStyle = currentStyle.copy(underline = false)
                in 30..37 -> currentStyle = currentStyle.copy(fgRgb = null, fgColorIndex = code - 30)
                39 -> currentStyle = currentStyle.copy(fgColorIndex = null, fgRgb = null)
                in 40..47 -> currentStyle = currentStyle.copy(bgColorIndex = code - 40)
                49 -> currentStyle = currentStyle.copy(bgColorIndex = null)
                in 90..97 -> currentStyle = currentStyle.copy(fgRgb = null, fgColorIndex = (code - 90) + 8)
                in 100..107 -> currentStyle = currentStyle.copy(bgColorIndex = (code - 100) + 8)
                38 -> {
                    if (i + 2 < codes.size && codes[i + 1] == 5) {
                        currentStyle = currentStyle.copy(fgRgb = xterm256ToRgb(codes[i + 2]), fgColorIndex = null)
                        i += 2
                    } else if (i + 4 < codes.size && codes[i + 1] == 2) {
                        val rgb = (0xFF shl 24) or
                            ((codes[i + 2] and 0xFF) shl 16) or
                            ((codes[i + 3] and 0xFF) shl 8) or
                            (codes[i + 4] and 0xFF)
                        currentStyle = currentStyle.copy(fgRgb = rgb, fgColorIndex = null)
                        i += 4
                    }
                }
            }
            i++
        }
    }

    private fun xterm256ToRgb(idx: Int): Int {
        if (idx < 16) {
            return when (idx) {
                0 -> 0xFF000000.toInt()
                1 -> 0xFFCD3131.toInt()
                2 -> 0xFF0DBC79.toInt()
                3 -> 0xFFE5E510.toInt()
                4 -> 0xFF2472C8.toInt()
                5 -> 0xFFBC3FBC.toInt()
                6 -> 0xFF11A8CD.toInt()
                7 -> 0xFFE5E5E5.toInt()
                8 -> 0xFF666666.toInt()
                9 -> 0xFFF14C4C.toInt()
                10 -> 0xFF23D18B.toInt()
                11 -> 0xFFF5F543.toInt()
                12 -> 0xFF3B8EEA.toInt()
                13 -> 0xFFD670D6.toInt()
                14 -> 0xFF29B8DB.toInt()
                else -> 0xFFFFFFFF.toInt()
            }
        }
        if (idx in 16..231) {
            val c = idx - 16
            val r = (c / 36) * 51
            val g = ((c % 36) / 6) * 51
            val b = (c % 6) * 51
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val gray = ((idx - 232) * 10 + 8).coerceIn(0, 255)
        return (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
    }

    companion object {
        fun renderAnnotatedLine(line: TerminalLine, palette: TerminalColorPalette): AnnotatedString {
            return buildAnnotatedString {
                for (span in line.segments) {
                    val fg = when {
                        span.fgRgb != null -> Color(span.fgRgb)
                        span.fgColorIndex != null && span.fgColorIndex in palette.ansiPalette.indices ->
                            palette.ansiPalette[span.fgColorIndex]
                        else -> palette.foreground
                    }
                    val bg = if (span.bgColorIndex != null && span.bgColorIndex in palette.ansiPalette.indices) {
                        palette.ansiPalette[span.bgColorIndex]
                    } else {
                        Color.Unspecified
                    }
                    pushStyle(
                        SpanStyle(
                            color = fg,
                            background = bg,
                            fontWeight = if (span.bold) FontWeight.Bold else FontWeight.Normal,
                            textDecoration = if (span.underline) TextDecoration.Underline else TextDecoration.None,
                        ),
                    )
                    append(span.text)
                    pop()
                }
            }
        }
    }
}
