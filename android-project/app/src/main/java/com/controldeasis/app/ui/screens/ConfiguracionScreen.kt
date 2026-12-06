package com.controldeasis.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.controldeasis.app.backup.BackupPreview
import com.controldeasis.app.backup.RestoreMode
import com.controldeasis.app.data.local.AppSettingsEntity
import com.controldeasis.app.domain.AttendanceDomain
import com.controldeasis.app.ui.components.BrandEmblemImage
import com.controldeasis.app.ui.components.CardPanel
import com.controldeasis.app.ui.components.KpiMetricTile
import com.controldeasis.app.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfiguracionScreen(
    settings: AppSettingsEntity,
    eventsCount: Int,
    peopleCount: Int,
    attendancesCount: Int,
    backupPreview: BackupPreview?,
    onSelectLogoImage: () -> Unit,
    pendingLogoOverride: Pair<Boolean, String?>?,
    onResetPendingLogo: () -> Unit,
    onSaveBranding: (commercialName: String, organizationName: String, logoBase64: String?) -> Unit,
    onExportBackupDownload: () -> Unit,
    onShareBackupZip: () -> Unit,
    onPickBackupZip: () -> Unit,
    onCancelBackupPreview: () -> Unit,
    onConfirmRestore: (RestoreMode) -> Unit
) {
    var commercialName by remember(settings) { mutableStateOf(settings.commercialName) }
    var organizationName by remember(settings) { mutableStateOf(settings.organizationName) }
    var draftLogoBase64 by remember(settings) { mutableStateOf(settings.logoBase64) }

    LaunchedEffect(pendingLogoOverride) {
        if (pendingLogoOverride != null) {
            draftLogoBase64 = if (pendingLogoOverride.first) pendingLogoOverride.second else null
            onResetPendingLogo()
        }
    }

    var restoreMode by remember { mutableStateOf(RestoreMode.MERGE_SKIP_DUPLICATES) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Identidad visual editable
        item {
            CardPanel {
                Text(
                    text = "Configuración e identidad comercial",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = DarkGrayText
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Personaliza el nombre comercial, organización y logotipo que aparecen en la aplicación y en los reportes PDF/Excel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGrayText
                )

                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = commercialName,
                    onValueChange = { commercialName = it },
                    label = { Text("Nombre comercial de la aplicación") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = organizationName,
                    onValueChange = { organizationName = it },
                    label = { Text("Nombre de la organización") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LightGraySurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        BrandEmblemImage(
                            logoBase64 = draftLogoBase64,
                            size = 64.dp,
                            contentDescription = "Logotipo actual"
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Logotipo editable", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = DarkGrayText)
                            Text(
                                text = "Se almacena localmente en el dispositivo para incluirlo automáticamente en tus reportes PDF y Excel.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedGrayText
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onSelectLogoImage,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, BorderStrong),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = DarkGrayText)
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Seleccionar imagen", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                                if (!draftLogoBase64.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = { draftLogoBase64 = null },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, RedDangerBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = RedDanger)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Quitar logotipo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { onSaveBranding(commercialName, organizationName, draftLogoBase64) },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                ) {
                    Text("Guardar identidad visual", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Respaldos e importación + Recuperación entre dispositivos
        item {
            CardPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Respaldos ZIP y traslado a otro dispositivo",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = DarkGrayText
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Exporta e importa toda la información (eventos, directorio de personal con sus fotos de identificación, listas de asistencia, estados, estadísticas e historial) sin Internet ni nube.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Default.Archive, contentDescription = null, tint = GreenPrimary)
                }

                Spacer(Modifier.height(14.dp))

                // 1. Exportar respaldo completo
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, BorderGray),
                    color = PureWhite,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("1. Exportar respaldo completo (.zip)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = DarkGrayText)
                        Text(
                            text = "Genera un archivo ZIP con datos JSON, fotografías de identificación del personal y firma de integridad SHA-256 ($eventsCount eventos · $peopleCount personas · $attendancesCount registros).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onExportBackupDownload,
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("EXPORTAR RESPALDO COMPLETO", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = onShareBackupZip,
                                colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                                shape = RoundedCornerShape(12.dp),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Compartir ZIP", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // 2. Importar y restaurar respaldo
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, BorderGray),
                    color = PureWhite,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("2. Importar y restaurar respaldo (.zip)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = DarkGrayText)
                        Text(
                            text = "Valida integridad, detecta duplicados y muestra un resumen detallado antes de confirmar cualquier cambio en la base local.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText
                        )
                        Button(
                            onClick = onPickBackupZip,
                            colors = ButtonDefaults.buttonColors(containerColor = GreenSecondary, contentColor = PureWhite),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("IMPORTAR RESPALDO (.zip)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Vista previa e inspección SHA-256 del ZIP seleccionado
                backupPreview?.let { preview ->
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, BorderStrong),
                        color = BackgroundSlate,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!preview.validIntegrity || preview.manifest == null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = RedDanger)
                                    Column {
                                        Text("Archivo de respaldo inválido", fontWeight = FontWeight.Bold, color = RedDanger)
                                        Text(preview.errorMessage ?: "Error desconocido", style = MaterialTheme.typography.bodySmall, color = RedDanger)
                                    }
                                }
                                TextButton(onClick = onCancelBackupPreview, modifier = Modifier.align(Alignment.End)) {
                                    Text("Cerrar", color = DarkGrayText)
                                }
                            } else {
                                val m = preview.manifest
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GreenSecondary)
                                    Column {
                                        Text("Integridad SHA-256 verificada correctamente", fontWeight = FontWeight.Bold, color = GreenSecondary)
                                        Text(
                                            text = "Origen: ${m.deviceLabel} · Exportado: ${AttendanceDomain.formatSpanishDateTime(m.exportedAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedGrayText
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    KpiMetricTile(
                                        label = "Eventos (${preview.duplicateEventsCount} coinc.)",
                                        value = m.eventsCount.toString(),
                                        containerColor = PureWhite,
                                        borderColor = BorderGray,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiMetricTile(
                                        label = "Personal (${preview.duplicatePeopleCount} coinc.)",
                                        value = m.peopleCount.toString(),
                                        containerColor = PureWhite,
                                        borderColor = BorderGray,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    KpiMetricTile(
                                        label = "Asistencias",
                                        value = m.attendancesCount.toString(),
                                        containerColor = PureWhite,
                                        borderColor = BorderGray,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiMetricTile(
                                        label = "Historial",
                                        value = m.historyCount.toString(),
                                        containerColor = PureWhite,
                                        borderColor = BorderGray,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiMetricTile(
                                        label = "Fotos ID",
                                        value = preview.photosAvailableCount.toString(),
                                        valueColor = GreenSecondary,
                                        containerColor = GreenSoftBg,
                                        borderColor = GreenSoftBorder,
                                        labelColor = GreenSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Text("Selecciona cómo aplicar la restauración:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = DarkGrayText)

                                RestoreOptionCard(
                                    selected = restoreMode == RestoreMode.MERGE_SKIP_DUPLICATES,
                                    title = "Combinar sin sobrescribir duplicados",
                                    desc = "Agrega únicamente eventos, personal e historiales nuevos conservando intactos los registros actuales.",
                                    onClick = { restoreMode = RestoreMode.MERGE_SKIP_DUPLICATES }
                                )
                                RestoreOptionCard(
                                    selected = restoreMode == RestoreMode.MERGE_UPDATE,
                                    title = "Combinar y actualizar coincidencias",
                                    desc = "Fusiona ambos dispositivos actualizando registros coincidentes con la versión del respaldo.",
                                    onClick = { restoreMode = RestoreMode.MERGE_UPDATE }
                                )
                                RestoreOptionCard(
                                    selected = restoreMode == RestoreMode.REPLACE_ALL,
                                    title = "Restauración completa (Nuevo dispositivo)",
                                    desc = "Reemplaza la base local con una réplica exacta del dispositivo origen, conservando relaciones, estadísticas e historial.",
                                    onClick = { restoreMode = RestoreMode.REPLACE_ALL }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = onCancelBackupPreview) {
                                        Text("Cancelar", color = DarkGrayText)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = { onConfirmRestore(restoreMode) },
                                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Confirmar restauración", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Procedimiento guiado entre dispositivos
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LightGraySurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Smartphone, contentDescription = null, tint = GreenSecondary, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Procedimiento de recuperación en otro teléfono Android",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = DarkGrayText
                            )
                        }
                        Text("1. En el teléfono original selecciona EXPORTAR RESPALDO COMPLETO para crear el archivo ZIP.", style = MaterialTheme.typography.bodySmall, color = MutedGrayText)
                        Text("2. Guárdalo en el teléfono o envíalo por WhatsApp, cable USB o Bluetooth al nuevo dispositivo.", style = MaterialTheme.typography.bodySmall, color = MutedGrayText)
                        Text("3. Instala la aplicación en el nuevo dispositivo y abre Configuración -> IMPORTAR RESPALDO.", style = MaterialTheme.typography.bodySmall, color = MutedGrayText)
                        Text("4. Selecciona el archivo ZIP, verifica la firma SHA-256 y el resumen previo, y confirma la restauración.", style = MaterialTheme.typography.bodySmall, color = MutedGrayText)
                    }
                }
            }
        }
    }
}

@Composable
private fun RestoreOptionCard(
    selected: Boolean,
    title: String,
    desc: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = PureWhite,
        border = BorderStroke(1.dp, if (selected) GreenPrimary else BorderGray),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.padding(10.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = GreenPrimary)
            )
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = DarkGrayText)
                Text(desc, style = MaterialTheme.typography.labelSmall, color = MutedGrayText)
            }
        }
    }
}
