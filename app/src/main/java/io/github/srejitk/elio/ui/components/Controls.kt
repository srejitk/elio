package io.github.srejitk.elio.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.srejitk.elio.R
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme
import io.github.srejitk.elio.ui.theme.LocalAnimationsOff
import io.github.srejitk.elio.ui.theme.MotionTokens

/** `.sub-header`: 56dp, 48dp back target, 20/24 semibold title (one line, ellipsis), trailing actions. */
@Composable
fun SubHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    val c = ElioTheme.colors
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = c.text1, modifier = Modifier.size(24.dp))
        }
        Text(
            title, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            style = EbType.rowTitle.copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.015).em),
        )
        trailing()
    }
}

/** Label + `.switch` (52x32 track, 56x48 hit). [name] is what a screen reader calls the switch, for a caller that draws its own label. */
@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, name: String = label) {
    val c = ElioTheme.colors
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = EbType.rowTitle, color = c.text1, modifier = Modifier.weight(1f))
        val off = LocalAnimationsOff.current
        val bg by animateColorAsState(if (checked) c.pill else c.track, animationSpec = if (off) snap() else spring(), label = "swBg")
        val knob by animateColorAsState(if (checked) c.pillInk else c.reserveStrong, animationSpec = if (off) snap() else spring(), label = "swKnob")
        val size by animateDpAsState(if (checked) 24.dp else 16.dp, animationSpec = if (off) snap() else spring(), label = "swSize")
        val x by animateDpAsState(if (checked) 24.dp else 8.dp, animationSpec = if (off) snap() else spring(), label = "swX")
        Box(
            Modifier.width(56.dp).height(48.dp)
                .clickable(role = Role.Switch) { onChange(!checked) }
                .semantics { contentDescription = name; stateDescription = if (checked) "On" else "Off" },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(52.dp, 32.dp).clip(CircleShape).background(bg)
                    .then(if (checked) Modifier else Modifier.border(BorderStroke(2.dp, c.reserveStrong), CircleShape)),
            ) {
                Box(Modifier.offset(x = x, y = (16.dp - size / 2)).size(size).clip(CircleShape).background(knob))
            }
        }
    }
}

/** Label + `.stepper`: 48dp round minus/plus on `track`, 20/600 value. */
@Composable
fun StepperRow(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = EbType.rowTitle, color = c.text1, modifier = Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StepButton(Icons.Filled.Remove, stringResource(R.string.decrease), onMinus)
            Text(
                value, color = c.text1, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 72.dp),
                style = EbType.rowTitle.copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
            )
            StepButton(Icons.Filled.Add, stringResource(R.string.increase), onPlus)
        }
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, onClick: () -> Unit) {
    val c = ElioTheme.colors
    Box(Modifier.size(48.dp).clip(CircleShape).background(c.track).pressClickable(scale = MotionTokens.PRESS_SCALE_SMALL, role = Role.Button, onClick = onClick).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = c.text1, modifier = Modifier.size(22.dp))
    }
}

/** `.seg-choice`: pill track, 44dp segments; selected is the filled pill (the one filled style). */
@Composable
fun SegChoice(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    Row(modifier.fillMaxWidth().clip(CircleShape).background(c.track).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.weight(1f).height(44.dp).clip(CircleShape).background(if (on) c.pill else Color.Transparent)
                    .pressClickable(role = Role.RadioButton) { onSelect(i) }.padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(o, style = EbType.caption.copy(fontWeight = FontWeight.SemiBold), color = if (on) c.pillInk else c.text2, maxLines = 1, overflow = TextOverflow.Clip)
            }
        }
    }
}

/** The keyboard a [Field] opens: the number pad for a number, text otherwise, always with Done. */
internal fun fieldKeyboard(numeric: Boolean) =
    KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text, imeAction = ImeAction.Done)

/**
 * `.field`: 14/500 label, 56dp box radius 16 (1.5dp reserve; 2dp text1 when invalid), optional unit and help/error.
 * [numeric] opens the number pad; a field with a unit is a number unless told otherwise. Done on the keyboard closes it,
 * after [onDone] when there is one.
 */
@Composable
fun Field(
    label: String, value: String, unit: String?, error: String?, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    placeholder: String? = null, numeric: Boolean = unit != null, onDone: (() -> Unit)? = null,
) {
    val c = ElioTheme.colors
    val focus = LocalFocusManager.current
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.fillMaxWidth()) {
        Text(label, style = EbType.caption, color = c.text2, modifier = Modifier.padding(bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().height(56.dp).clip(shape).background(c.card)
                .border(if (error != null) BorderStroke(2.dp, c.text1) else BorderStroke(1.5.dp, c.reserve), shape).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty() && placeholder != null) Text(placeholder, style = EbType.rowTitle, color = c.text2)
                BasicTextField(
                    value, onChange, singleLine = true, cursorBrush = SolidColor(c.text1),
                    // named for TalkBack, which otherwise reads only "edit box"; the error rides along as its state
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = label
                        if (error != null) stateDescription = error
                    },
                    textStyle = EbType.rowTitle.copy(fontWeight = FontWeight.SemiBold, color = c.text1),
                    keyboardOptions = fieldKeyboard(numeric),
                    keyboardActions = KeyboardActions(onDone = { onDone?.invoke(); focus.clearFocus() }),
                )
            }
            if (unit != null) Text(unit, style = EbType.rowTitle, color = c.text2)
        }
        if (error != null) Text(error, style = EbType.label.copy(fontWeight = FontWeight.Medium), color = c.text1, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
    }
}

enum class TagKind { Default, Needed, Optional }

/** `.tag`: 24dp pill, 12/600. Default sits on `track`; Needed is a 1.5dp text1 outline; Optional a 1dp muted outline. */
@Composable
fun Tag(text: String, kind: TagKind, modifier: Modifier = Modifier) {
    val c = ElioTheme.colors
    val shape = CircleShape
    val base = modifier.heightIn(min = 24.dp).clip(shape)
    val m = when (kind) {
        TagKind.Default -> base.background(c.track)
        TagKind.Needed -> base.border(BorderStroke(1.5.dp, c.text1), shape)
        TagKind.Optional -> base.border(BorderStroke(1.dp, c.reserveStrong), shape)
    }
    Box(m.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        Text(
            text, softWrap = false, color = if (kind == TagKind.Needed) c.text1 else c.text2,
            style = EbType.label.copy(fontWeight = if (kind == TagKind.Optional) FontWeight.Medium else FontWeight.SemiBold),
        )
    }
}

/** `.swatch`: 8dp dot + label (legend entry). */
@Composable
fun Swatch(label: String, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = EbType.label, color = ElioTheme.colors.text2)
    }
}
