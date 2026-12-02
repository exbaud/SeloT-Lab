package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.hardware.ExportFormat
import com.example.data.local.LabMarkerEntity
import com.example.data.local.LabSessionEntity
import com.example.domain.model.UserProfileMode
import com.example.ui.components.DiscoveryHintCard
import com.example.ui.components.LabPanelCard
import com.example.ui.theme.LabMonoStyles
import com.example.ui.theme.LocalLabColors
import com.example.ui.viewmodel.LabUiState
import com.example.ui.viewmodel.SEIoTLabViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalTpScreen(
    state: LabUiState,
    sessions: List<LabSessionEntity>,
    markers: List<LabMarkerEntity>,
    viewModel: SEIoTLabViewModel
) {
    val lab = LocalLabColors.current
    val context = LocalContext.current
    val isDiscovery = state.profileMode == UserProfileMode.DECOUVERTE
    var markerInput by remember { mutableStateOf("") }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            viewModel.writeExportToUri(uri)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DiscoveryHintCard(
                visible = isDiscovery,
                title = "Journal Scientifique & Intégrité SHA-256",
                explanation = "Sauvegardez vos sessions hors ligne dans Room et exportez un fichier CSV, JSON ou Rapport Markdown scellé par une empreinte cryptographique SHA-256."
            )
        }

        // 1. Session & Annotations rapides
        item {
            LabPanelCard(
                title = "Session TP & Marqueurs Horodatés",
                subtitle = "Persistance locale Room 100% hors ligne",
                accentColor = lab.cyan
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.sessionTitle,
                        onValueChange = viewModel::updateSessionTitle,
                        label = { Text("Nom du TP / Essai") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("session_title_input")
                    )
                    Button(
                        onClick = viewModel::saveCurrentSession,
                        modifier = Modifier.testTag("save_session_button")
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sauver")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = markerInput,
                        onValueChange = { markerInput = it },
                        label = { Text("Note d'observation (ex: Changement Kp=2.1)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("marker_note_input")
                    )
                    Button(
                        onClick = {
                            if (markerInput.isNotBlank()) {
                                viewModel.addMarker(markerInput)
                                markerInput = ""
                            }
                        },
                        modifier = Modifier.testTag("add_marker_button")
                    ) {
                        Icon(Icons.Default.AddComment, contentDescription = "Ajouter marqueur")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Changement Kp", "Patinage roue", "Pic courant démarrage", "Brownout détecté").forEach { preset ->
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.addMarker(preset) },
                            label = { Text("+ $preset", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        // 2. Exportation & Empreinte SHA-256
        item {
            LabPanelCard(
                title = "Export Scientifique Certifié (SHA-256)",
                subtitle = "Génération locale CSV / JSON / Rapport TP + signature cryptographique",
                accentColor = lab.green
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExportFormat.entries.forEach { fmt ->
                        OutlinedButton(
                            onClick = { viewModel.prepareExport(fmt) },
                            modifier = Modifier.weight(1f).testTag("prepare_export_${fmt.ext}")
                        ) {
                            Text(fmt.ext.uppercase(), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                state.lastExportArtifact?.let { art ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = lab.surfaceElevated,
                        border = BorderStroke(1.dp, lab.green.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = lab.green, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("${art.filename} prêt", style = MaterialTheme.typography.titleSmall, color = lab.green)
                            }
                            Text("SHA-256 : ${art.sha256}", style = LabMonoStyles.codeBlock, color = lab.cyan)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { safLauncher.launch(art.filename) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Enregistrer")
                                }
                                OutlinedButton(onClick = { viewModel.shareArtifact(art) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Partager")
                                }
                                IconButton(onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("SHA-256", art.sha256))
                                    Toast.makeText(context, "Empreinte SHA-256 copiée", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copier SHA-256", tint = lab.cyan)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Marqueurs récents
        item {
            LabPanelCard(
                title = "Marqueurs Enregistrés (${markers.size})",
                subtitle = "Annotations horodatées avec snapshot canaux"
            ) {
                if (markers.isEmpty()) {
                    Text("Aucun marqueur pour le moment. Ajoutez une note ci-dessus.", style = MaterialTheme.typography.bodySmall, color = lab.textMuted)
                } else {
                    markers.take(15).forEach { m ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = lab.surfaceElevated,
                            border = BorderStroke(1.dp, lab.border),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("t=${"%.1f".format(m.elapsedSec)}s — ${m.note}", style = MaterialTheme.typography.titleSmall, color = lab.cyan)
                                Text(m.channelSnapshot, style = LabMonoStyles.codeBlock, color = lab.textMuted)
                            }
                        }
                    }
                }
            }
        }

        // 4. Sessions sauvegardées Room
        item {
            Text("Historique des Sessions Room (${sessions.size})", style = MaterialTheme.typography.titleMedium)
        }
        items(sessions, key = { it.id }) { session ->
            val dateStr = remember(session.createdAtMs) {
                SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(session.createdAtMs))
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = lab.surface,
                border = BorderStroke(1.dp, lab.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.loadSession(session) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(session.title, style = MaterialTheme.typography.titleSmall, color = lab.cyan)
                        Text("$dateStr • ${session.sourceLabel}", style = MaterialTheme.typography.bodySmall, color = lab.textMuted)
                        if (session.pidSummary.isNotBlank()) {
                            Text(session.pidSummary, style = LabMonoStyles.codeBlock, color = lab.green)
                        }
                        if (session.sha256Hash.isNotBlank()) {
                            Text("SHA-256: ${session.sha256Hash.take(20)}...", style = LabMonoStyles.codeBlock, color = lab.amber)
                        }
                    }
                    IconButton(onClick = { viewModel.deleteSession(session.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Supprimer session", tint = lab.red)
                    }
                }
            }
        }
    }
}
