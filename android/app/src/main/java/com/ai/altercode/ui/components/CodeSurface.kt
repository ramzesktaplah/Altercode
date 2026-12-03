package com.ai.altercode.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ai.altercode.data.CodeLanguage
import com.ai.altercode.ui.theme.LocalCodeColors
import com.ai.altercode.ui.theme.MonoFamily
import com.ai.altercode.ui.theme.SyntaxHighlighter

private val codeTextStyle = TextStyle(
    fontFamily = MonoFamily,
    fontSize = 13.sp,
    lineHeight = 22.sp
)

/** Fast line counter that avoids splitting strings into lists. */
private fun countLines(text: String): Int = if (text.isEmpty()) 1 else text.count { it == '\n' } + 1

/** Read-only, syntax-highlighted code view with a line-number gutter. */
@Composable
fun CodeBlock(
    code: String,
    language: CodeLanguage,
    modifier: Modifier = Modifier
) {
    val codeColors = LocalCodeColors.current
    val highlighted = remember(code, language, codeColors) {
        SyntaxHighlighter.highlight(code, language, codeColors)
    }
    val lineCount = remember(code) { countLines(code) }

    Row(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 14.dp)
    ) {
        LineGutter(lineCount = lineCount)
        Text(
            text = highlighted,
            style = codeTextStyle,
            softWrap = false,
            modifier = Modifier
                .defaultMinSize(minWidth = 220.dp)
                .padding(end = 20.dp)
        )
    }
}

/** Plain-prose viewer used for AI explanations. */
@Composable
fun ProseBlock(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        text.split("\n").forEach { line ->
            if (line.isBlank()) return@forEach
            val cleaned = line.replace("**", "").replace("`", "").trimEnd()
            val isHeading = cleaned.endsWith(":") && cleaned.length < 60
            Text(
                text = cleaned,
                style = if (isHeading) {
                    MaterialTheme.typography.titleMedium
                } else {
                    MaterialTheme.typography.bodyLarge
                },
                color = if (isHeading) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

/** Editable code field with gutter, monospace type, and live highlighting. */
@Composable
fun CodeEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    language: CodeLanguage,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val codeColors = LocalCodeColors.current
    val lineCount = remember(value.text) { countLines(value.text) }
    // Current cursor line (1-based) drives the active gutter highlight.
    val activeLine = remember(value.text, value.selection) {
        val cursor = value.selection.end.coerceIn(0, value.text.length)
        value.text.substring(0, cursor).count { it == '\n' } + 1
    }
    val transformation = remember(language, codeColors) {
        VisualTransformation { original ->
            androidx.compose.ui.text.input.TransformedText(
                SyntaxHighlighter.highlight(original.text, language, codeColors),
                androidx.compose.ui.text.input.OffsetMapping.Identity
            )
        }
    }

    // Keeps the caret visible while typing: whenever the cursor moves, the
    // scrollable container scrolls so the cursor rectangle stays in view.
    // (BasicTextField alone doesn't scroll ancestors, so we drive it here.)
    val bringCursorIntoView = remember { BringIntoViewRequester() }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    LaunchedEffect(value.selection) {
        val layout = layoutResult ?: return@LaunchedEffect
        val cursor = value.selection.end.coerceIn(0, value.text.length)
        runCatching { bringCursorIntoView.bringIntoView(layout.getCursorRect(cursor)) }
    }

    // Dragging the code hides the keyboard, so the whole file can be
    // reviewed without the IME covering half the screen.
    val keyboard = LocalSoftwareKeyboardController.current
    val dismissKeyboardOnScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (consumed.y != 0f) keyboard?.hide()
                return Offset.Zero
            }
        }
    }

    Row(
        modifier = modifier
            .nestedScroll(dismissKeyboardOnScroll)
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 14.dp)
    ) {
        LineGutter(lineCount = lineCount, activeLine = activeLine)
        // The requester lives on the text container so the cursor rect is in
        // this node's own coordinates — the scroll then targets it exactly.
        Box(modifier = Modifier.bringIntoViewRequester(bringCursorIntoView)) {
            if (value.text.isEmpty()) {
                Text(
                    text = "Paste or type your code here…",
                    style = codeTextStyle,
                    color = codeColors.comment
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                textStyle = codeTextStyle.copy(color = codeColors.plain),
                // Sits inside the Row's horizontal scroll, so the field gets
                // an infinite width constraint and lays out one visual row
                // per code line — gutter numbers always stay aligned.
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                visualTransformation = transformation,
                onTextLayout = { layoutResult = it },
                modifier = Modifier
                    .defaultMinSize(minWidth = 240.dp)
                    .padding(end = 20.dp)
            )
        }
    }
}

@Composable
private fun LineGutter(lineCount: Int, activeLine: Int = 0) {
    val codeColors = LocalCodeColors.current
    val activeColor = MaterialTheme.colorScheme.primary
    val gutterColor = codeColors.gutter

    // Optimization: Build line numbers as a single AnnotatedString to render 1 Text node
    // instead of emitting N individual Text composables inside a Column.
    val gutterText = remember(lineCount, activeLine, activeColor, gutterColor) {
        buildAnnotatedString {
            for (line in 1..lineCount) {
                val color = if (line == activeLine) activeColor else gutterColor
                withStyle(SpanStyle(color = color)) {
                    append(line.toString())
                }
                if (line < lineCount) append("\n")
            }
        }
    }

    Text(
        text = gutterText,
        style = codeTextStyle,
        textAlign = TextAlign.End,
        modifier = Modifier
            .width(if (lineCount >= 100) 42.dp else 32.dp)
            .padding(end = 12.dp)
    )
}

/** Convenience wrapper to render an annotated string in the shared code style. */
@Composable
fun MonoText(text: AnnotatedString, modifier: Modifier = Modifier) {
    Text(text = text, style = codeTextStyle, modifier = modifier)
}

/** Fills its parent with the shared code text style (used for measuring/preview). */
@Composable
fun CodeStyleProvider(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalTextStyle provides codeTextStyle,
        content = content
    )
}

/** Empty helper kept for layout composition in screens. */
@Composable
fun FillBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.fillMaxSize()) { content() }
}
