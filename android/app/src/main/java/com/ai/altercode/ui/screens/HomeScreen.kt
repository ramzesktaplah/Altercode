package com.ai.altercode.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ai.altercode.R
import com.ai.altercode.data.CodeAction
import com.ai.altercode.data.CodeLanguage
import com.ai.altercode.data.UsageTracker
import com.ai.altercode.ui.components.AlterCodeBottomBar
import com.ai.altercode.ui.components.AlterCodeMark
import com.ai.altercode.ui.components.CodeEditor
import com.ai.altercode.ui.components.LanguageLogo
import com.ai.altercode.ui.navigation.Routes

private val actionIcons: Map<CodeAction, Int> = mapOf(
    CodeAction.CONVERT to R.drawable.ic_action_convert,
    CodeAction.REFACTOR to R.drawable.ic_action_refactor,
    CodeAction.FIX to R.drawable.ic_action_fix,
    CodeAction.EXPLAIN to R.drawable.ic_action_explain
)

/**
 * Subtle press-scale effect: gently shrinks the button while pressed and
 * springs back on release for tactile feedback. Pair with an
 * [MutableInteractionSource] passed to the button so presses are observed.
 */
@Composable
private fun Modifier.pressScale(interactionSource: MutableInteractionSource): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pressScale"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** The workspace: language pickers, the code editor, and the four AI actions. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    onOpenSnippet: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateTab: (String) -> Unit,
    viewModel: HomeViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val openSnippetId by viewModel.openSnippet.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var menuExpanded by remember { mutableStateOf(false) }

    var editorValue by remember { mutableStateOf(TextFieldValue(state.code)) }
    LaunchedEffect(state.code) {
        if (state.code != editorValue.text) {
            editorValue = TextFieldValue(state.code, androidx.compose.ui.text.TextRange(state.code.length))
        }
    }

    LaunchedEffect(openSnippetId) {
        val id = openSnippetId ?: return@LaunchedEffect
        viewModel.consumeOpenSnippet()
        onOpenSnippet(id)
    }

    // Editor expand/collapse. Opening the keyboard auto-expands the editor
    // (remembered so it can be undone), and the keyboard closing folds it
    // back unless the user expanded it manually. While expanded — manually
    // or via the IME — the feature tabs, language panel, generate button
    // and bottom nav all fold away so the editor owns the screen.
    val isImeVisible = WindowInsets.isImeVisible
    var wasImeVisible by remember { mutableStateOf(false) }
    var autoExpandedByIme by remember { mutableStateOf(false) }
    LaunchedEffect(isImeVisible) {
        if (isImeVisible && !wasImeVisible) {
            if (!state.isEditorExpanded) {
                autoExpandedByIme = true
                viewModel.toggleEditorExpanded()
            }
        } else if (!isImeVisible && wasImeVisible) {
            if (autoExpandedByIme && state.isEditorExpanded) {
                viewModel.toggleEditorExpanded()
            }
            autoExpandedByIme = false
        }
        wasImeVisible = isImeVisible
    }
    val immersive = state.isEditorExpanded

    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        viewModel.dismissNotice()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AlterCodeMark(braceSize = 22.sp, dotSize = 5.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "AlterCode",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (state.freeRunsRemaining > 0 && !state.isAdGateActive) {
                            Spacer(Modifier.width(12.dp))
                            FreeRunsBadge(remaining = state.freeRunsRemaining)
                        }
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "More options",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Prompt presets & settings") },
                                onClick = {
                                    menuExpanded = false
                                    onOpenSettings()
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            // The bottom nav folds away in expanded mode so the editor (and
            // the keyboard) sit flush against the screen edge.
            AnimatedVisibility(
                visible = !immersive,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                AlterCodeBottomBar(currentRoute = Routes.HOME, onSelect = onNavigateTab)
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // In collapsed mode: feature tabs and both language pickers,
            // in one compact block. They fold away when the editor expands.
            AnimatedVisibility(
                visible = !immersive,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Action buttons sit on top. Tapping one only selects it —
                    // nothing is generated until the Generate button is pressed.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CodeAction.entries.forEach { action ->
                            ActionCard(
                                action = action,
                                isSelected = state.selectedAction == action,
                                isRunning = state.runningAction == action,
                                enabled = !state.isRunning,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.selectAction(action)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Both pickers live in one rounded panel (see design ref).
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        LanguageSection(
                            label = "Source Language",
                            labelIcon = Icons.Filled.Code,
                            selected = state.sourceLanguage,
                            options = CodeLanguage.sourceOptions,
                            onSelect = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.setSourceLanguage(it)
                            }
                        )

                        // Convert is the only action with a second output language, so the
                        // target picker slides away for Refactor / Fix / Explain.
                        AnimatedVisibility(
                            visible = state.selectedAction == CodeAction.CONVERT,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            LanguageSection(
                                label = "Target Language (Convert Output)",
                                labelIcon = Icons.Filled.ArrowForward,
                                selected = state.targetLanguage,
                                options = CodeLanguage.targetOptions,
                                onSelect = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.setTargetLanguage(it)
                                },
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                }
            }

            EditorCard(
                state = state,
                editorValue = editorValue,
                onEditorChange = {
                    editorValue = it
                    viewModel.setCode(it.text)
                },
                onToggleExpand = {
                    val collapsing = state.isEditorExpanded
                    viewModel.toggleEditorExpanded()
                    // Collapsing (the arrows by the delete icon) also drops
                    // the keyboard so the full code can be reviewed.
                    if (collapsing) keyboard?.hide()
                },
                onPaste = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.pasteFromClipboard()
                },
                onClear = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.clearCode()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            AnimatedVisibility(
                visible = state.error != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                ErrorBanner(
                    message = state.error.orEmpty(),
                    onDismiss = viewModel::dismissError
                )
            }

            val detected = state.detectedLanguage
            val sourceLabel = when {
                state.sourceLanguage.isConcrete -> state.sourceLanguage.label
                detected != null -> detected.label
                else -> "Auto"
            }
            val generateLabel = if (state.selectedAction == CodeAction.CONVERT) {
                "Convert ($sourceLabel → ${state.targetLanguage.label})"
            } else {
                "${state.selectedAction.label} ($sourceLabel)"
            }
            AnimatedVisibility(
                visible = !immersive,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                GenerateButton(
                    label = generateLabel,
                    isRunning = state.isRunning,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.run(state.selectedAction)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Ad gate dialog — shown when free runs are exhausted.
    if (state.showAdGateDialog) {
        AdGateDialog(
            freeRunsLimit = UsageTracker.FREE_RUNS,
            rewardRuns = UsageTracker.REWARD_RUNS,
            isAdLoading = state.isAdLoading,
            onWatchAd = {
                // Cast context to Activity — the compositor runs inside MainActivity.
                val activity = context.findActivity()
                if (activity != null) {
                    viewModel.watchAdAndContinue(activity)
                }
            },
            onDismiss = viewModel::dismissAdGateDialog
        )
    }
}

/**
 * Walks up the CompositionLocalContext chain to find the Activity.
 * This avoids passing Activity explicitly through the composable tree.
 */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var ctx = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
private fun FreeRunsBadge(remaining: Int) {
    Box(
        modifier = Modifier
            .background(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                shape = RoundedCornerShape(50)
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                shape = RoundedCornerShape(50)
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$remaining free",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun AdGateDialog(
    freeRunsLimit: Int,
    rewardRuns: Int,
    isAdLoading: Boolean,
    onWatchAd: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Icon(
                imageVector = Icons.Filled.PlayCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = "Free runs used up",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Text(
                text = "You've used all $freeRunsLimit free AI runs. Watch a short video to unlock $rewardRuns more runs and keep converting code.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onWatchAd,
                enabled = !isAdLoading,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.height(48.dp)
            ) {
                if (isAdLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Loading ad…")
                } else {
                    Icon(
                        imageVector = Icons.Filled.PlayCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Watch ad & continue")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Not now", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
private fun EditorCard(
    state: HomeUiState,
    editorValue: TextFieldValue,
    onEditorChange: (TextFieldValue) -> Unit,
    onToggleExpand: () -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderAlpha by animateFloatAsState(
        targetValue = if (state.isRunning) 1f else 0.55f,
        animationSpec = tween(400),
        label = "borderAlpha"
    )
    val borderColor = if (state.isRunning) {
        MaterialTheme.colorScheme.primary.copy(alpha = borderAlpha)
    } else {
        MaterialTheme.colorScheme.outline
    }

    Column(
        modifier = modifier
            .background(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(20.dp)
            )
            .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(20.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50)
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LanguageLogo(language = state.editorLanguage, size = 18.dp)
                Text(
                    text = when {
                        state.sourceLanguage.isConcrete -> state.sourceLanguage.label
                        state.detectedLanguage != null -> "${state.detectedLanguage.label} detected"
                        else -> "Auto-detect"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onPaste) {
                Icon(
                    imageVector = Icons.Filled.ContentPaste,
                    contentDescription = "Paste from clipboard",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onClear) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = "Clear editor",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onToggleExpand) {
                Icon(
                    imageVector = if (state.isEditorExpanded) {
                        Icons.Filled.CloseFullscreen
                    } else {
                        Icons.Filled.OpenInFull
                    },
                    contentDescription = if (state.isEditorExpanded) "Collapse editor" else "Expand editor",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (state.isRunning) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            CodeEditor(
                value = editorValue,
                onValueChange = onEditorChange,
                language = state.editorLanguage,
                enabled = !state.isRunning,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp)
            )
        }
    }
}

/** Card-style action button (design ref): 3D icon on top, label below. */
@Composable
private fun ActionCard(
    action: CodeAction,
    isSelected: Boolean,
    isRunning: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                }
            )
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                },
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isRunning) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Image(
                painter = painterResource(actionIcons.getValue(action)),
                contentDescription = null,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = action.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

/** Full-width run button under the editor: names the action and language it will run. */
@Composable
private fun GenerateButton(
    label: String,
    isRunning: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = !isRunning,
        interactionSource = interaction,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .pressScale(interaction)
    ) {
        if (isRunning) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = if (isRunning) "Working…" else label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Labeled, horizontally scrolling row of language chips (design ref: picker bands). */
@Composable
private fun LanguageSection(
    label: String,
    labelIcon: ImageVector,
    selected: CodeLanguage,
    options: List<CodeLanguage>,
    onSelect: (CodeLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Icon(
                imageVector = labelIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { language ->
                if (language == CodeLanguage.AUTO) {
                    AutoChip(
                        isSelected = language == selected,
                        onClick = { onSelect(language) }
                    )
                } else {
                    LanguageChip(
                        language = language,
                        isSelected = language == selected,
                        onClick = { onSelect(language) }
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
        }
    }
}

/** Square chip holding just the language's logo mark (design ref). */
@Composable
private fun LanguageChip(
    language: CodeLanguage,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(shape)
            .background(
                if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                }
            )
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                },
                shape = shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        LanguageLogo(language = language, size = 30.dp)
    }
}

/** The Auto option keeps its wordmark beside the sparkle icon (design ref). */
@Composable
private fun AutoChip(isSelected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .height(52.dp)
            .clip(shape)
            .background(
                if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                }
            )
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                },
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = "Auto",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Dismiss",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
