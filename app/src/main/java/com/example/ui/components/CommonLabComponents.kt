package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Brightness7
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.DemoScenario
import com.example.domain.model.LabModule
import com.example.domain.model.UserProfileMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LabMonoStyles
import com.example.ui.theme.LocalLabColors

@Composable
fun LabPanelCard(
    title: String,
    subtitle: String? = null,
    accentColor: Color? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val lab = LocalLabColors.current
    val borderCol = accentColor?.copy(alpha = 0.45f) ?: lab.border
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = lab.surface,
        border = BorderStroke(1.dp, borderCol)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = accentColor ?: MaterialTheme.colorScheme.onSurface
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = lab.textMuted
                        )
                    }
                }
                if (trailing != null) trailing()
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun DiscoveryHintCard(
    visible: Boolean,
    title: String,
    explanation: String,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    AnimatedVisibility(visible = visible) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = lab.cyan.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, lab.cyan.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.School,
                    contentDescription = "Mode Découverte",
                    tint = lab.cyan,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Découverte • $title",
                        style = MaterialTheme.typography.titleSmall,
                        color = lab.cyan
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = explanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun MonoMetricChip(
    label: String,
    value: String,
    color: Color? = null,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    val fg = color ?: lab.cyan
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = lab.surfaceElevated,
        border = BorderStroke(1.dp, lab.border)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = lab.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = value, style = LabMonoStyles.readoutMedium, color = fg, maxLines = 1)
        }
    }
}

@Composable
fun LabTopBar(
    activeModule: LabModule,
    profileMode: UserProfileMode,
    darkTheme: Boolean,
    realHz: Float,
    eStopTriggered: Boolean,
    onToggleProfile: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenScenarios: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val lab = LocalLabColors.current
    Surface(
        color = lab.surface,
        border = BorderStroke(1.dp, lab.border)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(if (eStopTriggered) lab.red else lab.green, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = activeModule.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "SEIoT-Lab • ${"%.1f".format(realHz)} Hz • ${if (eStopTriggered) "E-STOP ACTIF" else "NOMINAL"}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (eStopTriggered) lab.red else lab.textMuted
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = lab.surfaceElevated,
                        border = BorderStroke(1.dp, lab.cyan.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clickable(onClick = onOpenAbout)
                            .testTag("exbaud_badge_button")
                    ) {
                        Text(
                            text = "{ Ex Baud }",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = lab.cyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.size(40.dp).testTag("theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (darkTheme) Icons.Default.Brightness7 else Icons.Default.Brightness4,
                            contentDescription = "Basculer thème clair/sombre",
                            tint = lab.amber
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (profileMode == UserProfileMode.DECOUVERTE) lab.green.copy(alpha = 0.16f) else lab.surfaceElevated,
                    border = BorderStroke(1.dp, if (profileMode == UserProfileMode.DECOUVERTE) lab.green else lab.border),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onToggleProfile)
                        .testTag("profile_mode_switch")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (profileMode == UserProfileMode.INGENIEUR) Icons.Default.Engineering else Icons.Default.School,
                            contentDescription = null,
                            tint = if (profileMode == UserProfileMode.DECOUVERTE) lab.green else lab.cyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = profileMode.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (profileMode == UserProfileMode.DECOUVERTE) lab.green else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = lab.cyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, lab.cyan.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenScenarios)
                        .testTag("demo_scenarios_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.Science, contentDescription = null, tint = lab.cyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scénarios 1-Clic", style = MaterialTheme.typography.labelLarge, color = lab.cyan, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun EStopFloatingButton(
    eStopTriggered: Boolean,
    onTriggerEStop: () -> Unit,
    onResetEStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    FloatingActionButton(
        onClick = { if (eStopTriggered) onResetEStop() else onTriggerEStop() },
        containerColor = if (eStopTriggered) lab.amber else lab.red,
        contentColor = Color.White,
        elevation = FloatingActionButtonDefaults.elevation(8.dp),
        modifier = modifier.testTag("estop_floating_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Dangerous, contentDescription = "Arrêt d'urgence E-STOP")
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (eStopTriggered) "RÉARMER" else "E-STOP",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoScenariosSheet(
    activeScenario: DemoScenario,
    onSelectScenario: (DemoScenario) -> Unit,
    onDismiss: () -> Unit
) {
    val lab = LocalLabColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = lab.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Scénarios Démo Prêts en 1 Clic", style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Fermer")
                }
            }
            Text(
                "Chargez instantanément un banc d'essai complet hors ligne :",
                style = MaterialTheme.typography.bodySmall,
                color = lab.textMuted
            )
            DemoScenario.entries.forEach { sc ->
                val selected = sc == activeScenario
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) lab.cyan.copy(alpha = 0.14f) else lab.surfaceElevated,
                    border = BorderStroke(1.dp, if (selected) lab.cyan else lab.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectScenario(sc) }
                        .testTag("scenario_${sc.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.PlayCircle,
                            contentDescription = null,
                            tint = if (selected) lab.cyan else lab.green,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sc.title, style = MaterialTheme.typography.titleSmall, color = if (selected) lab.cyan else MaterialTheme.colorScheme.onSurface)
                            Text(sc.subtitle, style = MaterialTheme.typography.bodySmall, color = lab.textMuted)
                        }
                    }
                }
            }
        }
    }
}
