package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LabMonoStyles
import com.example.ui.theme.LocalLabColors
import kotlinx.coroutines.delay
import kotlin.math.sin

@Composable
fun ExBaudSplashScreen(
    onFinished: () -> Unit
) {
    val lab = LocalLabColors.current
    val transition = rememberInfiniteTransition(label = "splash_anim")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "wave_phase"
    )
    val scanY by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "scanline"
    )

    LaunchedEffect(Unit) {
        delay(1900)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070B12))
    ) {
        Image(
            painter = painterResource(id = R.drawable.exbaud_cover),
            contentDescription = "Bannière cyber { Ex Baud }",
            contentScale = ContentScale.Crop,
            alpha = 0.42f,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xD9070B12),
                            Color(0x99070B12),
                            Color(0xF2070B12)
                        )
                    )
                )
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val step = 48.dp.toPx()
            var x = 0f
            while (x < w) {
                drawLine(Color(0x1A00E5FF), Offset(x, 0f), Offset(x, h), 1f)
                x += step
            }
            var y = 0f
            while (y < h) {
                drawLine(Color(0x1A00E5FF), Offset(0f, y), Offset(w, y), 1f)
                y += step
            }
            val scanPos = scanY * h
            drawLine(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, lab.cyan.copy(alpha = 0.55f), Color.Transparent)),
                start = Offset(0f, scanPos),
                end = Offset(w, scanPos),
                strokeWidth = 3f
            )
            // Mini trace oscilloscope
            val wavePath = Path()
            val cy = h * 0.72f
            val amp = 26.dp.toPx()
            for (px in 0..w.toInt() step 8) {
                val nx = px / w
                val wy = cy + sin(nx * 14f + phase) * amp * sin(nx * Math.PI).toFloat()
                if (px == 0) wavePath.moveTo(px.toFloat(), wy) else wavePath.lineTo(px.toFloat(), wy)
            }
            drawPath(wavePath, color = lab.green.copy(alpha = 0.85f), style = Stroke(width = 3.5f, cap = StrokeCap.Round))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xCC0D1420),
                    border = BorderStroke(1.dp, lab.cyan.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "{ Ex Baud } // IFRI CYBER",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = lab.cyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                TextButton(
                    onClick = onFinished,
                    modifier = Modifier.testTag("splash_skip_button")
                ) {
                    Text("Passer →", color = lab.cyan, fontFamily = JetBrainsMonoFontFamily)
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painter = painterResource(id = R.drawable.exbaud_avatar),
                    contentDescription = "Avatar GBAGUIDI Exaucé",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .border(2.dp, lab.cyan, CircleShape)
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "SEIoT-Lab",
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "SYSTEMES EMBARQUES · ROBOTIQUE · DSP · CYBER",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = lab.green
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "par GBAGUIDI Exaucé — { Ex Baud }",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB5C7DF)
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xCC0D1420),
                border = BorderStroke(1.dp, lab.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "INIT MOTEUR 60HZ • FFT • PID • ROOM • SHA-256",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        color = lab.cyan
                    )
                    Text(
                        text = "100% HORS-LIGNE",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = lab.green
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionOnboardingDialog(
    onRequestPermissions: () -> Unit,
    onContinueSimulatorOnly: () -> Unit
) {
    val lab = LocalLabColors.current
    AlertDialog(
        onDismissRequest = onContinueSimulatorOnly,
        containerColor = lab.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        icon = {
            Icon(Icons.Default.Security, contentDescription = null, tint = lab.cyan)
        },
        title = {
            Text("Permissions Matérielles du Banc", style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Pour exploiter les capteurs réels du smartphone et vos cartes embarquées, SEIoT-Lab propose d’activer :",
                    style = MaterialTheme.typography.bodyMedium
                )
                PermissionRow(Icons.Default.Bluetooth, "Bluetooth / BLE", "Liaison HC-05, ESP32 BLE GATT et télémétrie robot.")
                PermissionRow(Icons.Default.Mic, "Microphone", "Mesure dB acoustique et analyse spectrale FFT vibratoire.")
                PermissionRow(Icons.Default.LocationOn, "Localisation GPS", "Coopération NMEA/GPS et découverte BLE matérielle.")
                PermissionRow(Icons.Default.Usb, "USB OTG & Export SAF", "Aucune permission de stockage large requise.")
            }
        },
        confirmButton = {
            Button(
                onClick = onRequestPermissions,
                modifier = Modifier.testTag("grant_permissions_button")
            ) {
                Text("Autoriser maintenant")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onContinueSimulatorOnly,
                modifier = Modifier.testTag("skip_permissions_button")
            ) {
                Text("Mode Simulateur seul")
            }
        }
    )
}

@Composable
private fun PermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String
) {
    val lab = LocalLabColors.current
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, contentDescription = null, tint = lab.cyan, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = lab.textMuted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExBaudAboutDialog(
    onDismiss: () -> Unit
) {
    val lab = LocalLabColors.current
    val context = LocalContext.current
    var showMitDialog by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(18.dp),
            color = lab.surface,
            border = BorderStroke(1.dp, lab.cyan.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.exbaud_cover),
                        contentDescription = "Couverture cyber { Ex Baud }",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0x55070B12), Color(0xE60D1420))
                                )
                            )
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .testTag("close_about_dialog")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Fermer", tint = Color.White)
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.exbaud_avatar),
                            contentDescription = "Photo développeur GBAGUIDI Exaucé",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .border(2.dp, lab.cyan, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "GBAGUIDI Exaucé",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Text(
                                "{ Ex Baud }",
                                style = LabMonoStyles.readoutMedium,
                                color = lab.cyan
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = lab.surfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, lab.border)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Étudiant en Sécurité informatique (Cybersécurité) à l’IFRI",
                                style = MaterialTheme.typography.titleSmall,
                                color = lab.green
                            )
                            Text(
                                "Expertises : Cybersécurité · Automatisation No-Code (Automate) · Bidouillage avancé Android (ROM custom, mise à niveau système, root, diagnostic matériel & conseil choix smartphone)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "« Je veux faire de la politique ! »",
                                style = MaterialTheme.typography.titleSmall,
                                color = lab.amber,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text("Liens & Réseaux", style = MaterialTheme.typography.titleSmall, color = lab.cyan)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SocialLinkChip("GitHub", "https://github.com/exbaud", context)
                        SocialLinkChip("LinkedIn", "https://www.linkedin.com/in/exaucé-gbaguidi-a2053a446", context)
                        SocialLinkChip("Reddit", "https://www.reddit.com/u/RealisticDeer6260/s/eRvrFa8rhs", context)
                        SocialLinkChip("Luma", "https://luma.com/user/usr-ckdlQOG32qPJ7rZ", context)
                        SocialLinkChip("Facebook / Messenger", "https://www.facebook.com/Uzijorda", context)
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = lab.surfaceElevated,
                        border = BorderStroke(1.dp, lab.green.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("WhatsApp Business", style = MaterialTheme.typography.labelLarge, color = lab.green)
                                Text("@exbaud", style = LabMonoStyles.readoutMedium)
                            }
                            Row {
                                IconButton(onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("WhatsApp", "@exbaud"))
                                    Toast.makeText(context, "Identifiant @exbaud copié", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copier @exbaud", tint = lab.cyan)
                                }
                                IconButton(onClick = {
                                    openExternalUrl(context, "https://wa.me/message")
                                }) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Ouvrir WhatsApp", tint = lab.green)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = lab.border)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Gavel, contentDescription = null, tint = lab.cyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Licence MIT — Open Source", style = MaterialTheme.typography.bodySmall, color = lab.textMuted)
                        }
                        OutlinedButton(
                            onClick = { showMitDialog = true },
                            modifier = Modifier.testTag("mit_license_button")
                        ) {
                            Text("Consulter MIT")
                        }
                    }
                }
            }
        }
    }

    if (showMitDialog) {
        AlertDialog(
            onDismissRequest = { showMitDialog = false },
            containerColor = lab.surface,
            title = { Text("Licence MIT — SEIoT-Lab", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        text = MIT_LICENSE_TEXT,
                        style = LabMonoStyles.codeBlock,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showMitDialog = false }) {
                    Text("Fermer")
                }
            }
        )
    }
}

@Composable
private fun SocialLinkChip(label: String, url: String, context: Context) {
    val lab = LocalLabColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = lab.surfaceElevated,
        border = BorderStroke(1.dp, lab.border),
        modifier = Modifier.clickable { openExternalUrl(context, url) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = lab.cyan)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = label, tint = lab.textMuted, modifier = Modifier.size(14.dp))
        }
    }
}

fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Aucun navigateur compatible trouvé", Toast.LENGTH_SHORT).show()
    }
}

private const val MIT_LICENSE_TEXT = """MIT License

Copyright (c) 2026 GBAGUIDI Exaucé ({ Ex Baud })

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE."""
