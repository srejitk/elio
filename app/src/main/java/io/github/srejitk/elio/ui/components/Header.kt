package io.github.srejitk.elio.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.srejitk.elio.ui.theme.EbType
import io.github.srejitk.elio.ui.theme.ElioTheme

enum class HeaderLead { BACK, CLOSE, DOWN }

/** Round-6 screen header: 56 dp row, 48 dp lead target, title over optional detail, trailing slot at the end. */
@Composable
fun ElioHeader(
    title: String,
    lead: HeaderLead,
    onLead: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    leadLabel: String? = null,
    titleMaxLines: Int = 1,
    detailMaxLines: Int = 1,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val c = ElioTheme.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 8.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val (icon, desc) = when (lead) {
            HeaderLead.BACK -> Icons.AutoMirrored.Filled.KeyboardArrowLeft to "Back"
            HeaderLead.CLOSE -> Icons.Filled.Close to "Close"
            HeaderLead.DOWN -> Icons.Filled.KeyboardArrowDown to "Minimise"
        }
        Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onLead), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = leadLabel ?: desc, tint = c.text1, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(title, style = EbType.headerTitle, color = c.text1, maxLines = titleMaxLines, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            if (detail != null) Text(detail, style = EbType.headerDetail, color = c.text2, maxLines = detailMaxLines, overflow = TextOverflow.Ellipsis)
        }
        CompositionLocalProvider(LocalContentColor provides c.text1) { trailing() }
    }
}
