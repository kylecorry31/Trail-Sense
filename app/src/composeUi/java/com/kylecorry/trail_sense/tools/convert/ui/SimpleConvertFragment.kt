package com.kylecorry.trail_sense.tools.convert.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.AttrRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.R as MaterialR
import com.kylecorry.trail_sense.R

abstract class SimpleConvertFragment<T>(private val defaultFrom: T, private val defaultTo: T) :
    Fragment() {

    abstract val units: List<T>

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                TrailSenseConvertTheme { textColorPrimary, textColorSecondary ->
                    SimpleConvertScreen(
                        unitNames = units.map { getUnitName(it) },
                        initialFromIndex = units.indexOf(defaultFrom).coerceAtLeast(0),
                        initialToIndex = units.indexOf(defaultTo).coerceAtLeast(0),
                        textColorPrimary = textColorPrimary,
                        textColorSecondary = textColorSecondary,
                        onConvert = { amountText, fromIndex, toIndex ->
                            convert(
                                amountText.toFloatOrNull() ?: 0.0f,
                                units[fromIndex],
                                units[toIndex]
                            )
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val root = view ?: return
        root.post {
            root.requestLayout()
            var current = root.parent
            while (current is View) {
                current.requestLayout()
                current = current.parent
            }
        }
    }

    abstract fun convert(amount: Float, from: T, to: T): String

    abstract fun getUnitName(unit: T): String
}

private fun resolveThemeColor(
    context: Context,
    @AttrRes attr: Int,
    fallback: Color
): Color {
    val typedValue = TypedValue()
    if (!context.theme.resolveAttribute(attr, typedValue, true)) {
        return fallback
    }
    if (typedValue.resourceId != 0) {
        val colorStateList = ContextCompat.getColorStateList(context, typedValue.resourceId)
        if (colorStateList != null) {
            return Color(colorStateList.defaultColor)
        }
        return Color(ContextCompat.getColor(context, typedValue.resourceId))
    }
    if (typedValue.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT) {
        return Color(typedValue.data)
    }
    return fallback
}

@Composable
private fun TrailSenseConvertTheme(
    content: @Composable (textColorPrimary: Color, textColorSecondary: Color) -> Unit
) {
    val context = LocalContext.current
    val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val defaults = if (isNight) darkColorScheme() else lightColorScheme()
    val colorScheme = remember(context.theme, isNight) {
        defaults.copy(
            primary = resolveThemeColor(context, androidx.appcompat.R.attr.colorPrimary, defaults.primary),
            onPrimary = resolveThemeColor(context, MaterialR.attr.colorOnPrimary, defaults.onPrimary),
            primaryContainer = resolveThemeColor(context, MaterialR.attr.colorPrimaryContainer, defaults.primaryContainer),
            onPrimaryContainer = resolveThemeColor(context, MaterialR.attr.colorOnPrimaryContainer, defaults.onPrimaryContainer),
            secondary = resolveThemeColor(context, MaterialR.attr.colorSecondary, defaults.secondary),
            onSecondary = resolveThemeColor(context, MaterialR.attr.colorOnSecondary, defaults.onSecondary),
            secondaryContainer = resolveThemeColor(context, MaterialR.attr.colorSecondaryContainer, defaults.secondaryContainer),
            onSecondaryContainer = resolveThemeColor(context, MaterialR.attr.colorOnSecondaryContainer, defaults.onSecondaryContainer),
            tertiary = resolveThemeColor(context, MaterialR.attr.colorTertiary, defaults.tertiary),
            onTertiary = resolveThemeColor(context, MaterialR.attr.colorOnTertiary, defaults.onTertiary),
            tertiaryContainer = resolveThemeColor(context, MaterialR.attr.colorTertiaryContainer, defaults.tertiaryContainer),
            onTertiaryContainer = resolveThemeColor(context, MaterialR.attr.colorOnTertiaryContainer, defaults.onTertiaryContainer),
            error = resolveThemeColor(context, androidx.appcompat.R.attr.colorError, defaults.error),
            onError = resolveThemeColor(context, MaterialR.attr.colorOnError, defaults.onError),
            errorContainer = resolveThemeColor(context, MaterialR.attr.colorErrorContainer, defaults.errorContainer),
            onErrorContainer = resolveThemeColor(context, MaterialR.attr.colorOnErrorContainer, defaults.onErrorContainer),
            background = resolveThemeColor(context, android.R.attr.colorBackground, defaults.background),
            onBackground = resolveThemeColor(context, MaterialR.attr.colorOnBackground, defaults.onBackground),
            surface = resolveThemeColor(context, MaterialR.attr.colorSurface, defaults.surface),
            onSurface = resolveThemeColor(context, MaterialR.attr.colorOnSurface, defaults.onSurface),
            surfaceVariant = resolveThemeColor(context, MaterialR.attr.colorSurfaceVariant, defaults.surfaceVariant),
            onSurfaceVariant = resolveThemeColor(context, MaterialR.attr.colorOnSurfaceVariant, defaults.onSurfaceVariant),
            outline = resolveThemeColor(context, MaterialR.attr.colorOutline, defaults.outline),
            outlineVariant = resolveThemeColor(context, MaterialR.attr.colorOutlineVariant, defaults.outlineVariant),
            inverseSurface = resolveThemeColor(context, MaterialR.attr.colorSurfaceInverse, defaults.inverseSurface),
            inverseOnSurface = resolveThemeColor(context, MaterialR.attr.colorOnSurfaceInverse, defaults.inverseOnSurface),
            inversePrimary = resolveThemeColor(context, MaterialR.attr.colorPrimaryInverse, defaults.inversePrimary),
            surfaceDim = resolveThemeColor(context, MaterialR.attr.colorSurfaceDim, defaults.surfaceDim),
            surfaceBright = resolveThemeColor(context, MaterialR.attr.colorSurfaceBright, defaults.surfaceBright),
            surfaceContainerLowest = resolveThemeColor(context, MaterialR.attr.colorSurfaceContainerLowest, defaults.surfaceContainerLowest),
            surfaceContainerLow = resolveThemeColor(context, MaterialR.attr.colorSurfaceContainerLow, defaults.surfaceContainerLow),
            surfaceContainer = resolveThemeColor(context, MaterialR.attr.colorSurfaceContainer, defaults.surfaceContainer),
            surfaceContainerHigh = resolveThemeColor(context, MaterialR.attr.colorSurfaceContainerHigh, defaults.surfaceContainerHigh),
            surfaceContainerHighest = resolveThemeColor(context, MaterialR.attr.colorSurfaceContainerHighest, defaults.surfaceContainerHighest),
        )
    }
    val textColorPrimary = remember(context.theme, colorScheme) {
        resolveThemeColor(context, android.R.attr.textColorPrimary, colorScheme.onSurface)
    }
    val textColorSecondary = remember(context.theme, colorScheme) {
        resolveThemeColor(context, android.R.attr.textColorSecondary, colorScheme.onSurfaceVariant)
    }
    MaterialTheme(colorScheme = colorScheme) {
        content(textColorPrimary, textColorSecondary)
    }
}

@Composable
private fun SimpleConvertScreen(
    unitNames: List<String>,
    initialFromIndex: Int,
    initialToIndex: Int,
    textColorPrimary: Color,
    textColorSecondary: Color,
    onConvert: (amountText: String, fromIndex: Int, toIndex: Int) -> String
) {
    val amountState = rememberTextFieldState()
    val amountText = amountState.text.toString()
    var fromIndex by rememberSaveable { mutableIntStateOf(initialFromIndex) }
    var toIndex by rememberSaveable { mutableIntStateOf(initialToIndex) }

    val result = remember(amountText, fromIndex, toIndex) {
        onConvert(amountText, fromIndex, toIndex)
    }

    val labelStyle = MaterialTheme.typography.bodyMedium.copy(
        lineHeight = 19.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = true)
    )
    val resultStyle = MaterialTheme.typography.displayLarge.copy(
        platformStyle = PlatformTextStyle(includeFontPadding = true)
    )

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Spacer(modifier = Modifier.height(37.5.dp))

        OutlinedTextField(
            state = amountState,
            inputTransformation = SignedDecimalInputTransformation,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.None
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.distance_from),
            style = labelStyle,
            color = textColorSecondary,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        UnitDropdown(
            selectedIndex = fromIndex,
            unitNames = unitNames,
            textColor = textColorPrimary,
            arrowColor = textColorSecondary,
            popupBackgroundColor = MaterialTheme.colorScheme.surface,
            onSelected = { fromIndex = it }
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.distance_to),
                    style = labelStyle,
                    color = textColorSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                UnitDropdown(
                    selectedIndex = toIndex,
                    unitNames = unitNames,
                    textColor = textColorPrimary,
                    arrowColor = textColorSecondary,
                    popupBackgroundColor = MaterialTheme.colorScheme.surface,
                    onSelected = { toIndex = it }
                )
            }

            IconButton(
                onClick = {
                    val previousFrom = fromIndex
                    fromIndex = toIndex
                    toIndex = previousFrom
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(width = 48.dp, height = 44.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_import_export),
                    contentDescription = null,
                    tint = textColorSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(30.dp))

        Text(
            text = result,
            style = resultStyle,
            color = textColorSecondary,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

internal object SignedDecimalInputTransformation : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val proposed = asCharSequence()
        if (isValidSignedDecimal(proposed)) {
            return
        }

        val original = originalText
        val maxPrefix = originalSelection.min.coerceAtMost(minOf(original.length, proposed.length))
        var prefixLen = 0
        while (
            prefixLen < maxPrefix &&
            original[prefixLen] == proposed[prefixLen]
        ) {
            prefixLen++
        }

        val minOrigEnd = originalSelection.max.coerceIn(prefixLen, original.length)
        var origEnd = original.length
        var newEnd = proposed.length
        while (
            origEnd > minOrigEnd &&
            newEnd > prefixLen &&
            original[origEnd - 1] == proposed[newEnd - 1]
        ) {
            origEnd--
            newEnd--
        }

        val inserted = proposed.subSequence(prefixLen, newEnd)
        val sanitized = sanitizeInsertedSignedDecimal(
            originalText = original,
            replaceStart = prefixLen,
            replaceEnd = origEnd,
            inserted = inserted
        )

        if (prefixLen == origEnd && sanitized.isEmpty()) {
            revertAllChanges()
            return
        }

        replace(prefixLen, newEnd, sanitized)
        selection = TextRange(prefixLen + sanitized.length)
        if (!isValidSignedDecimal(asCharSequence())) {
            revertAllChanges()
        }
    }
}

internal fun isValidSignedDecimal(text: CharSequence): Boolean {
    var hasDot = false
    for (i in text.indices) {
        val ch = text[i]
        when {
            ch in '0'..'9' -> Unit
            ch == '-' -> if (i != 0) return false
            ch == '.' -> {
                if (hasDot) return false
                hasDot = true
            }
            else -> return false
        }
    }
    return true
}

internal fun sanitizeInsertedSignedDecimal(
    originalText: CharSequence,
    replaceStart: Int,
    replaceEnd: Int,
    inserted: CharSequence
): String {
    val prefix = originalText.subSequence(0, replaceStart)
    val suffix = originalText.subSequence(replaceEnd, originalText.length)

    if (suffix.isNotEmpty() && suffix[0] == '-') {
        return ""
    }

    var hasDot = prefix.contains('.') || suffix.contains('.')
    val result = StringBuilder(inserted.length)
    for (i in inserted.indices) {
        val ch = inserted[i]
        when {
            ch in '0'..'9' -> result.append(ch)
            ch == '-' && prefix.isEmpty() && result.isEmpty() -> result.append(ch)
            ch == '.' && !hasDot -> {
                hasDot = true
                result.append(ch)
            }
        }
    }
    return result.toString()
}

@Composable
private fun UnitDropdown(
    selectedIndex: Int,
    unitNames: List<String>,
    textColor: Color,
    arrowColor: Color,
    popupBackgroundColor: Color,
    onSelected: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val rootView = LocalView.current

    val itemTextStyle = MaterialTheme.typography.bodyMedium.copy(
        lineHeight = 19.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = true)
    )

    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coordinates ->
                    anchorWidthPx = coordinates.size.width
                }
                .clickable(role = Role.DropdownList) { expanded = true }
                .drawBehind {
                    val arrowWidth = 10.dp.toPx()
                    val arrowHeight = 5.dp.toPx()
                    val rightMargin = 20.dp.toPx()
                    val cx = size.width - rightMargin - arrowWidth / 2f
                    val cy = size.height / 2f
                    val path = Path().apply {
                        moveTo(cx - arrowWidth / 2f, cy - arrowHeight / 2f)
                        lineTo(cx + arrowWidth / 2f, cy - arrowHeight / 2f)
                        lineTo(cx, cy + arrowHeight / 2f)
                        close()
                    }
                    drawPath(path = path, color = arrowColor)
                }
                .padding(start = 16.dp, top = 16.dp, end = 40.dp, bottom = 16.dp)
        ) {
            Text(
                text = unitNames[selectedIndex],
                style = itemTextStyle,
                color = textColor
            )
        }

        if (expanded) {
            val popupWidthDp = with(density) {
                (anchorWidthPx.toDp() - 48.dp).coerceAtLeast(160.dp)
            }
            val visibleFrame = remember { Rect() }
            rootView.getWindowVisibleDisplayFrame(visibleFrame)
            val maxPopupHeightDp = with(density) {
                val frameHeight = visibleFrame.height().takeIf { it > 0 }
                    ?: rootView.rootView.height
                (frameHeight - 16.dp.roundToPx()).coerceAtLeast(200.dp.roundToPx()).toDp()
            }
            val scrollState = rememberScrollState()
            val positionProvider = remember {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect,
                        windowSize: IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: IntSize
                    ): IntOffset {
                        val y = if (anchorBounds.top + popupContentSize.height <= windowSize.height) {
                            anchorBounds.top
                        } else {
                            (windowSize.height - popupContentSize.height).coerceAtLeast(0)
                        }
                        return IntOffset(x = anchorBounds.left, y = y)
                    }
                }
            }

            LaunchedEffect(expanded, selectedIndex) {
                if (scrollState.maxValue > 0 && selectedIndex > 0) {
                    val itemHeightPx = with(density) { 51.dp.roundToPx() }
                    val targetScroll = (selectedIndex * itemHeightPx).coerceAtMost(scrollState.maxValue)
                    scrollState.scrollTo(targetScroll)
                }
            }

            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                Surface(
                    color = popupBackgroundColor,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .width(popupWidthDp)
                        .heightIn(max = maxPopupHeightDp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                    ) {
                        for ((index, name) in unitNames.withIndex()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelected(index)
                                        expanded = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = name,
                                    style = itemTextStyle,
                                    color = textColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
