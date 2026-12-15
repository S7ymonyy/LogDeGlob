package pl.getdatrip.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import pl.getdatrip.ui.theme.*

@Composable
internal fun Disclosure(title: String, icon: ImageVector, opened: Boolean, toggle: () -> Unit,
                        detail: String? = null, badge: Int? = null, flat: Boolean = false) {
    val motion = LocalAppMotion.current
    val accent = GetDaTripDesign.colors.accent
    val info = if (opened) word("Rozwinięte","Expanded") else word("Zwinięte","Collapsed")
    val rotation by animateFloatAsState(if (opened) 180f else 0f,
        animationSpec=tween(if (motion.enabled) motion.duration(200) else 0), label="disclosure")
    val surface = if (flat) Modifier else Modifier.softPress().tripSurface(RoundedCornerShape(19.dp))
    Row(Modifier.fillMaxWidth().then(surface).heightIn(min=52.dp).semantics { stateDescription=info }
        .clickable(role=Role.Button, onClick=toggle).padding(if(flat) 0.dp else 14.dp),
        horizontalArrangement=Arrangement.spacedBy(10.dp), verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,tint=accent)
        Column(Modifier.weight(1f)) {
            Text(title, style=MaterialTheme.typography.titleMedium)
            if (detail != null) Muted(detail)
        }
        if (badge != null) Surface(shape=CircleShape,color=accent.copy(.14f),contentColor=accent) {
            Text(badge.toString(), Modifier.padding(horizontal=10.dp,vertical=3.dp),style=MaterialTheme.typography.labelLarge)
        }
        Icon(Icons.Rounded.ExpandMore, null, Modifier.rotate(rotation), tint=GetDaTripDesign.colors.mutedText)
    }
}
