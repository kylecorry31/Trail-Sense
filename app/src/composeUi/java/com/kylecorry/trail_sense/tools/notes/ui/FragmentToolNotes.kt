package com.kylecorry.trail_sense.tools.notes.ui

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.AttrRes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.tools.notes.domain.Note
import com.kylecorry.trail_sense.tools.notes.infrastructure.NoteRepo
import com.kylecorry.trail_sense.tools.qr.infrastructure.NoteQREncoder
import kotlinx.coroutines.launch

class FragmentToolNotes : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val appContext = requireContext().applicationContext
        val notesRepo = NoteRepo.getInstance(appContext)
        val notesLiveData = notesRepo.getNotes()

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                TrailSenseNotesTheme {
                    val rawNotes by notesLiveData.observeAsState(emptyList())
                    val notes = remember(rawNotes) {
                        rawNotes.sortedByDescending { it.createdOn }
                    }
                    NotesScreen(
                        notes = notes,
                        onAddNote = {
                            findNavController().navigate(
                                R.id.action_fragmentToolNotes_to_fragmentToolNotesCreate
                            )
                        },
                        onEditNote = { note ->
                            findNavController().navigate(
                                R.id.action_fragmentToolNotes_to_fragmentToolNotesCreate,
                                Bundle().apply { putLong("edit_note_id", note.id) }
                            )
                        },
                        onShowQr = { note -> showQR(note) },
                        onDeleteNote = { note -> deleteNote(note, notesRepo) }
                    )
                }
            }
        }
    }

    private fun showQR(note: Note) {
        CustomUiUtils.showQR(
            this,
            note.title ?: getString(android.R.string.untitled),
            NoteQREncoder().encode(note)
        )
    }

    private fun deleteNote(note: Note, notesRepo: NoteRepo) {
        viewLifecycleOwner.lifecycleScope.launch {
            onIO {
                notesRepo.deleteNote(note)
            }
        }
    }
}

@Immutable
private data class NotesTextColors(
    val primary: Color,
    val secondary: Color
)

private val LocalNotesTextColors = staticCompositionLocalOf {
    NotesTextColors(primary = Color.Unspecified, secondary = Color.Unspecified)
}

private fun Context.resolveThemeColor(
    @AttrRes attr: Int,
    fallback: Color
): Color {
    val typedValue = TypedValue()
    if (!theme.resolveAttribute(attr, typedValue, true)) {
        return fallback
    }
    return when {
        typedValue.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT -> {
            Color(typedValue.data)
        }
        typedValue.resourceId != 0 -> {
            val csl = ContextCompat.getColorStateList(this, typedValue.resourceId)
            if (csl != null) {
                Color(csl.defaultColor)
            } else {
                Color(ContextCompat.getColor(this, typedValue.resourceId))
            }
        }
        else -> fallback
    }
}

private fun Context.resolveDialogWidth(screenWidthDp: Int, screenHeightDp: Int): Dp {
    val dialogThemeValue = TypedValue()
    val dialogTheme = if (theme.resolveAttribute(AppCompatR.attr.alertDialogTheme, dialogThemeValue, true) &&
        dialogThemeValue.resourceId != 0
    ) {
        ContextThemeWrapper(this, dialogThemeValue.resourceId).theme
    } else {
        theme
    }
    val attr = if (screenWidthDp < screenHeightDp) {
        android.R.attr.windowMinWidthMinor
    } else {
        android.R.attr.windowMinWidthMajor
    }
    val typedValue = TypedValue()
    val resolved = if (dialogTheme.resolveAttribute(attr, typedValue, true) &&
        typedValue.type == TypedValue.TYPE_FRACTION
    ) {
        typedValue.getFraction(screenWidthDp.toFloat(), screenWidthDp.toFloat())
    } else {
        screenWidthDp * 0.9f
    }
    // Subtract the 16dp horizontal inset on each side of platform AlertDialog background
    return (resolved - 32f).coerceAtLeast(280f).dp
}

@Composable
private fun TrailSenseNotesTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isDark = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val base = if (isDark) darkColorScheme() else lightColorScheme()

    val colorScheme = remember(context, isDark) {
        base.copy(
            primary = context.resolveThemeColor(AppCompatR.attr.colorPrimary, base.primary),
            onPrimary = context.resolveThemeColor(MaterialR.attr.colorOnPrimary, base.onPrimary),
            primaryContainer = context.resolveThemeColor(MaterialR.attr.colorPrimaryContainer, base.primaryContainer),
            onPrimaryContainer = context.resolveThemeColor(MaterialR.attr.colorOnPrimaryContainer, base.onPrimaryContainer),
            secondary = context.resolveThemeColor(MaterialR.attr.colorSecondary, base.secondary),
            onSecondary = context.resolveThemeColor(MaterialR.attr.colorOnSecondary, base.onSecondary),
            secondaryContainer = context.resolveThemeColor(MaterialR.attr.colorSecondaryContainer, base.secondaryContainer),
            onSecondaryContainer = context.resolveThemeColor(MaterialR.attr.colorOnSecondaryContainer, base.onSecondaryContainer),
            tertiary = context.resolveThemeColor(MaterialR.attr.colorTertiary, base.tertiary),
            onTertiary = context.resolveThemeColor(MaterialR.attr.colorOnTertiary, base.onTertiary),
            tertiaryContainer = context.resolveThemeColor(MaterialR.attr.colorTertiaryContainer, base.tertiaryContainer),
            onTertiaryContainer = context.resolveThemeColor(MaterialR.attr.colorOnTertiaryContainer, base.onTertiaryContainer),
            error = context.resolveThemeColor(AppCompatR.attr.colorError, base.error),
            onError = context.resolveThemeColor(MaterialR.attr.colorOnError, base.onError),
            errorContainer = context.resolveThemeColor(MaterialR.attr.colorErrorContainer, base.errorContainer),
            onErrorContainer = context.resolveThemeColor(MaterialR.attr.colorOnErrorContainer, base.onErrorContainer),
            background = context.resolveThemeColor(android.R.attr.colorBackground, base.background),
            onBackground = context.resolveThemeColor(MaterialR.attr.colorOnBackground, base.onBackground),
            surface = context.resolveThemeColor(MaterialR.attr.colorSurface, base.surface),
            onSurface = context.resolveThemeColor(MaterialR.attr.colorOnSurface, base.onSurface),
            surfaceVariant = context.resolveThemeColor(MaterialR.attr.colorSurfaceVariant, base.surfaceVariant),
            onSurfaceVariant = context.resolveThemeColor(MaterialR.attr.colorOnSurfaceVariant, base.onSurfaceVariant),
            outline = context.resolveThemeColor(MaterialR.attr.colorOutline, base.outline),
            outlineVariant = context.resolveThemeColor(MaterialR.attr.colorOutlineVariant, base.outlineVariant),
            inverseSurface = context.resolveThemeColor(MaterialR.attr.colorSurfaceInverse, base.inverseSurface),
            inverseOnSurface = context.resolveThemeColor(MaterialR.attr.colorOnSurfaceInverse, base.inverseOnSurface),
            inversePrimary = context.resolveThemeColor(MaterialR.attr.colorPrimaryInverse, base.inversePrimary),
            surfaceDim = context.resolveThemeColor(MaterialR.attr.colorSurfaceDim, base.surfaceDim),
            surfaceBright = context.resolveThemeColor(MaterialR.attr.colorSurfaceBright, base.surfaceBright),
            surfaceContainerLowest = context.resolveThemeColor(MaterialR.attr.colorSurfaceContainerLowest, base.surfaceContainerLowest),
            surfaceContainerLow = context.resolveThemeColor(MaterialR.attr.colorSurfaceContainerLow, base.surfaceContainerLow),
            surfaceContainer = context.resolveThemeColor(MaterialR.attr.colorSurfaceContainer, base.surfaceContainer),
            surfaceContainerHigh = context.resolveThemeColor(MaterialR.attr.colorSurfaceContainerHigh, base.surfaceContainerHigh),
            surfaceContainerHighest = context.resolveThemeColor(MaterialR.attr.colorSurfaceContainerHighest, base.surfaceContainerHighest)
        )
    }

    val textColors = remember(context, isDark, colorScheme) {
        NotesTextColors(
            primary = context.resolveThemeColor(android.R.attr.textColorPrimary, colorScheme.onSurface),
            secondary = context.resolveThemeColor(android.R.attr.textColorSecondary, colorScheme.onSurfaceVariant)
        )
    }

    MaterialTheme(colorScheme = colorScheme) {
        CompositionLocalProvider(
            LocalNotesTextColors provides textColors,
            content = content
        )
    }
}

@Composable
private fun NotesScreen(
    notes: List<Note>,
    onAddNote: () -> Unit,
    onEditNote: (Note) -> Unit,
    onShowQr: (Note) -> Unit,
    onDeleteNote: (Note) -> Unit
) {
    var pendingDeleteNote by remember { mutableStateOf<Note?>(null) }
    val textColors = LocalNotesTextColors.current

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.tool_notes_title),
                    color = textColors.primary,
                    style = TextStyle(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        platformStyle = PlatformTextStyle(includeFontPadding = true)
                    )
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (notes.isEmpty()) {
                    Text(
                        text = stringResource(R.string.notes_empty_text),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColors.primary,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {
                        items(notes, key = { it.id }) { note ->
                            NoteListItem(
                                note = note,
                                onEdit = { onEditNote(note) },
                                onShowQr = { onShowQr(note) },
                                onRequestDelete = { pendingDeleteNote = note }
                            )
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onAddNote,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_add),
                contentDescription = null
            )
        }
    }

    val noteToDelete = pendingDeleteNote
    if (noteToDelete != null) {
        DeleteNoteDialog(
            noteTitle = noteDisplayTitle(noteToDelete),
            onDismiss = { pendingDeleteNote = null },
            onConfirm = {
                pendingDeleteNote = null
                onDeleteNote(noteToDelete)
            }
        )
    }
}

@Composable
private fun DeleteNoteDialog(
    noteTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val dialogWidth = remember(context, configuration.screenWidthDp, configuration.screenHeightDp) {
        context.resolveDialogWidth(configuration.screenWidthDp, configuration.screenHeightDp)
    }
    val textColors = LocalNotesTextColors.current
    val cornerRadius = dimensionResource(R.dimen.rounded_corner_size)

    val dialogFallbackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val dialogContainerColor = remember(context, dialogFallbackColor) {
        context.resolveThemeColor(
            android.R.attr.colorBackgroundFloating,
            dialogFallbackColor
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.width(dialogWidth),
            shape = RoundedCornerShape(cornerRadius),
            color = dialogContainerColor
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.delete_note_title),
                    color = textColors.primary,
                    style = TextStyle(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        platformStyle = PlatformTextStyle(includeFontPadding = true)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 18.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = noteTitle,
                    color = textColors.primary,
                    style = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal,
                        platformStyle = PlatformTextStyle(includeFontPadding = true)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                )
                Spacer(modifier = Modifier.height(28.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
                    ) {
                        Text(text = stringResource(android.R.string.cancel))
                    }
                    TextButton(
                        onClick = onConfirm,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
                    ) {
                        Text(text = stringResource(android.R.string.ok))
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteListItem(
    note: Note,
    onEdit: () -> Unit,
    onShowQr: () -> Unit,
    onRequestDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val title = noteDisplayTitle(note)
    val contents = note.contents ?: ""
    val textColors = LocalNotesTextColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .combinedClickable(
                    onClick = onEdit,
                    onLongClick = {}
                )
                .padding(start = 16.dp, end = 16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = textColors.primary
            )
            if (contents.isNotEmpty()) {
                Text(
                    text = contents,
                    style = MaterialTheme.typography.bodySmall,
                    color = textColors.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        Box(modifier = Modifier.padding(end = 8.dp)) {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    painter = painterResource(
                        com.kylecorry.andromeda.views.R.drawable.andromeda_menu_dots
                    ),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.86f),
                    modifier = Modifier.size(24.dp)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                offset = DpOffset(x = 8.dp, y = (-8).dp),
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.widthIn(min = 196.dp)
            ) {
                val menuItemStyle = TextStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal,
                    platformStyle = PlatformTextStyle(includeFontPadding = true)
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.qr_code),
                            color = textColors.primary,
                            style = menuItemStyle
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    onClick = {
                        menuExpanded = false
                        onShowQr()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.delete),
                            color = textColors.primary,
                            style = menuItemStyle
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    onClick = {
                        menuExpanded = false
                        onRequestDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun noteDisplayTitle(note: Note): String {
    return if (note.title?.trim().isNullOrEmpty()) {
        stringResource(android.R.string.untitled)
    } else {
        note.title
    }
}
