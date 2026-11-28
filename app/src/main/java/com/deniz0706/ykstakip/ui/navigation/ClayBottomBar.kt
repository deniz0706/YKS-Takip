package com.deniz0706.ykstakip.ui.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deniz0706.ykstakip.ui.theme.clayInset
import com.deniz0706.ykstakip.ui.theme.clayRaised
import com.deniz0706.ykstakip.ui.theme.squishy

/** Floating clay dock shared by phones and tablets. Every item squishes and the icon bounces when selected. */
@Composable
fun ClayBottomBar(
    currentDestination: YksNavDestination,
    onDestinationSelected: (YksNavDestination) -> Unit,
    onQuickAdd: () -> Unit
) {
    val barShape = RoundedCornerShape(30.dp)
    val destinations = BOTTOM_NAV_DESTINATIONS
    Box(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.widthIn(max = 920.dp).fillMaxWidth()
                .clayRaised(shape = barShape, depth = 14.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            destinations.take(3).forEach { destination ->
                ClayNavItem(destination, isSelected(currentDestination, destination),
                    { onDestinationSelected(destination) }, Modifier.weight(1f))
            }
            ClayAddButton(onQuickAdd)
            destinations.drop(3).forEach { destination ->
                ClayNavItem(destination, isSelected(currentDestination, destination),
                    { onDestinationSelected(destination) }, Modifier.weight(1f))
            }
        }
    }
}

private fun isSelected(current: YksNavDestination, destination: YksNavDestination): Boolean =
    current == destination ||
        (current is YksNavDestination.ExamDetail && destination == YksNavDestination.Exams)

private fun shortLabel(destination: YksNavDestination): String = when (destination) {
    YksNavDestination.Home -> "Ana Sayfa"
    YksNavDestination.Exams -> "Deneme"
    YksNavDestination.Statistics -> "Analiz"
    YksNavDestination.Study -> "Çalışma"
    YksNavDestination.AiCoach -> "AI Koç"
    YksNavDestination.Settings -> "Ayarlar"
    is YksNavDestination.ExamDetail -> "Detay"
}

@Composable
private fun ClayNavItem(
    destination: YksNavDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    val bounce by animateFloatAsState(
        targetValue = if (selected) 1.16f else 1f,
        animationSpec = spring(dampingRatio = 0.34f, stiffness = 300f),
        label = "nav-icon-bounce"
    )
    val lift by animateDpAsState(
        targetValue = if (selected) (-3).dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 360f),
        label = "nav-item-lift"
    )
    Column(
        modifier = modifier.padding(horizontal = 1.dp)
            .graphicsLayer { translationY = lift.toPx() }
            .squishy(onClick = onClick, role = Role.Tab, pressedScaleX = 1.06f, pressedScaleY = 0.88f)
            .then(if (selected) Modifier.clayRaised(shape, depth = 8.dp, tint = c.primaryContainer) else Modifier)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = destinationIcon(destination),
            fontSize = 21.sp,
            modifier = Modifier
                .graphicsLayer { scaleX = bounce; scaleY = bounce }
                .alpha(if (selected) 1f else 0.72f)
        )
        Text(
            text = shortLabel(destination),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) c.primary else c.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ClayAddButton(onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.padding(horizontal = 4.dp).size(50.dp)
            .squishy(onClick = onClick, onClickLabel = "Yeni deneme ekle", pressedScaleX = 1.12f, pressedScaleY = 0.82f)
            .clayRaised(shape = CircleShape, depth = 10.dp, tint = c.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text("+", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.onPrimaryContainer)
    }
}
