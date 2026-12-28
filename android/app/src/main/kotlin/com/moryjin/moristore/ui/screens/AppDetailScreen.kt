package com.moryjin.moristore.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.moryjin.moristore.MoriStoreViewModel
import com.moryjin.moristore.core.model.AlternateApkAsset
import com.moryjin.moristore.core.model.AntiFeature
import com.moryjin.moristore.core.model.DownloadPhase
import com.moryjin.moristore.core.model.UpdateComparisonResult
import com.moryjin.moristore.core.model.categoryArabicLabel
import com.moryjin.moristore.core.model.formatByteSizeAr
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import com.moryjin.moristore.core.ui.components.MoriCard
import com.moryjin.moristore.core.ui.components.MoriStatusPill
import com.moryjin.moristore.core.ui.components.MoriTopBar
import com.moryjin.moristore.core.ui.components.TrustTierBadge
import com.moryjin.moristore.core.ui.components.openSafeHttpsUrl
import com.moryjin.moristore.core.ui.theme.MoriTheme

@Composable
fun AppDetailScreen(
    compositeKey: String,
    vm: MoriStoreViewModel,
    onBack: () -> Unit,
) {
    val c = MoriTheme.colors
    val context = LocalContext.current
    val allApps by vm.apps.collectAsState()
    val installed by vm.installedApps.collectAsState()
    val downloads by vm.downloads.collectAsState()

    val app = remember(allApps, compositeKey) { allApps.firstOrNull { it.compositeKey == compositeKey } }
    var selectedApk by remember(compositeKey) { mutableStateOf<AlternateApkAsset?>(null) }
    var showNoChecksumWarning by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        MoriTopBar(
            title = app?.entry?.displayNameAr() ?: "تفاصيل التطبيق",
            subtitle = app?.sourceName,
            onBack = onBack,
        )

        if (app == null) {
            Box(modifier = Modifier.padding(16.dp)) {
                MoriCard {
                    Text("تعذر العثور على التطبيق في الفهرس الحالي.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
            }
            return
        }

        val entry = app.entry
        val rel = entry.latestRelease
        val inst = installed[entry.packageName]
        val cmp = MoriSecurityPolicy.compareVersions(inst, rel.versionCode, rel.versionName)
        val dlState = downloads[app.compositeKey]
        val busy = dlState?.phase == DownloadPhase.DOWNLOADING ||
            dlState?.phase == DownloadPhase.VERIFYING ||
            dlState?.phase == DownloadPhase.INSTALLING
        val effectiveSha = selectedApk?.sha256 ?: rel.apkSha256

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MoriCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = c.surfaceElevated,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.size(68.dp),
                        ) {
                            if (entry.iconUrl.isNotBlank()) {
                                AsyncImage(
                                    model = entry.iconUrl,
                                    contentDescription = entry.displayNameAr(),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = c.primary, modifier = Modifier.size(32.dp))
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(entry.displayNameAr(), style = MaterialTheme.typography.headlineSmall, color = c.foreground)
                            Text(
                                text = "${entry.developer.ifBlank { app.sourceName }} · ${categoryArabicLabel(entry.category)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TrustTierBadge(tier = app.trustTier)
                                MoriStatusPill(label = "v${rel.versionName}")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(entry.displayTaglineAr(), style = MaterialTheme.typography.bodyMedium, color = c.foreground)

                    if (inst != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "النسخة المثبّتة على جهازك: v${inst.versionName} (${inst.versionCode})",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.primary,
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    if (busy && dlState != null) {
                        LinearProgressIndicator(
                            progress = { dlState.progress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                            color = c.primary,
                            trackColor = c.border,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { vm.cancelDownload(app.compositeKey) },
                            border = BorderStroke(1.dp, c.error),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("إلغاء التنزيل", color = c.error) }
                    } else {
                        if (cmp == UpdateComparisonResult.DOWNGRADE_BLOCKED) {
                            Text(
                                text = "النسخة المثبّتة على جهازك أحدث من هذا الإصدار. لتثبيت إصدار أقدم احذف النسخة الحالية يدويًا بعد حفظ بياناتك.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.error,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (cmp != UpdateComparisonResult.DOWNGRADE_BLOCKED) {
                                Button(
                                    onClick = {
                                        if (cmp == UpdateComparisonResult.UP_TO_DATE) {
                                            vm.installer.launchInstalledApp(context, entry.packageName)
                                        } else if (effectiveSha.isBlank()) {
                                            showNoChecksumWarning = true
                                        } else {
                                            vm.downloadAndInstall(context, app, selectedApk)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        when (cmp) {
                                            UpdateComparisonResult.UPDATE_AVAILABLE -> "تحديث (${formatByteSizeAr(selectedApk?.sizeBytes ?: rel.apkSizeBytes)})"
                                            UpdateComparisonResult.UP_TO_DATE -> "فتح التطبيق"
                                            else -> "تثبيت (${formatByteSizeAr(selectedApk?.sizeBytes ?: rel.apkSizeBytes)})"
                                        },
                                    )
                                }
                            }
                            if (inst != null) {
                                OutlinedButton(
                                    onClick = { vm.installer.requestUninstall(context, entry.packageName) },
                                    border = BorderStroke(1.dp, c.error),
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = c.error, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    if (!dlState?.error.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(dlState?.error.orEmpty(), style = MaterialTheme.typography.labelSmall, color = c.error)
                    }
                }
            }

            if (entry.screenshots.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(entry.screenshots) { shotUrl ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.width(260.dp).height(160.dp),
                            ) {
                                AsyncImage(
                                    model = shotUrl,
                                    contentDescription = "لقطة شاشة",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }

            item {
                MoriCard {
                    Text("ما الجديد في الإصدار v${rel.versionName}", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(rel.displayChangelogAr(), style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    val highlights = entry.displayHighlightsAr()
                    if (highlights.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        highlights.forEach { h ->
                            Text("• $h", style = MaterialTheme.typography.bodySmall, color = c.foreground, modifier = Modifier.padding(vertical = 2.dp))
                        }
                    }
                }
            }

            if (rel.alternateApks.size > 1) {
                item {
                    MoriCard {
                        Text("اختيار ملف APK (تعدد المعماريات)", style = MaterialTheme.typography.titleSmall, color = c.foreground)
                        Spacer(modifier = Modifier.height(8.dp))
                        rel.alternateApks.forEach { asset ->
                            val isSelected = (selectedApk?.downloadUrl ?: rel.apkUrl) == asset.downloadUrl
                            OutlinedButton(
                                onClick = { selectedApk = asset },
                                border = BorderStroke(1.dp, if (isSelected) c.primary else c.borderInteractive),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            ) {
                                Text(
                                    text = "${asset.name} (${formatByteSizeAr(asset.sizeBytes)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) c.primary else c.foreground,
                                )
                            }
                        }
                    }
                }
            }

            item {
                MoriCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = c.officialFg, modifier = Modifier.size(18.dp))
                        Text("التحقق والأمان والمصدر", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("معرّف الحزمة: ${entry.packageName.ifBlank { "يُكتشف عند التحقق من APK" }}", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    Text("الترخيص: ${entry.license.ifBlank { "مفتوح المصدر" }} · Android ${entry.minSdk}+", style = MaterialTheme.typography.bodySmall, color = c.muted)

                    if (effectiveSha.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "SHA-256: $effectiveSha",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.officialFg,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("SHA-256", effectiveSha))
                                    Toast.makeText(context, "تم نسخ بصمة SHA-256", Toast.LENGTH_SHORT).show()
                                },
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ SHA-256", tint = c.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = c.externalFg, modifier = Modifier.size(16.dp))
                            Text("تحذير: لم ينشر المصدر بصمة SHA-256 لهذا الإصدار.", style = MaterialTheme.typography.labelSmall, color = c.externalFg)
                        }
                    }

                    if (entry.antiFeatures.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        entry.antiFeatures.forEach { flag ->
                            val label = runCatching { AntiFeature.valueOf(flag).arabicLabel }.getOrDefault(flag)
                            MoriStatusPill(label = "تنبيه: $label", containerColor = c.externalBg, contentColor = c.externalFg)
                        }
                    }

                    if (entry.repoUrl.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { openSafeHttpsUrl(context, entry.repoUrl) },
                            border = BorderStroke(1.dp, c.primary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("فتح الشيفرة المصدرية على المتصفح", color = c.primary)
                        }
                    }
                }
            }
        }
    }

    if (showNoChecksumWarning && app != null) {
        AlertDialog(
            onDismissRequest = { showNoChecksumWarning = false },
            title = { Text("تثبيت دون بصمة SHA-256") },
            text = { Text("لم يوفّر هذا المصدر بصمة SHA-256 للتحقق من سلامة الملف. هل تثق بهذا المصدر وترغب بمتابعة التنزيل عبر HTTPS؟") },
            confirmButton = {
                Button(onClick = {
                    showNoChecksumWarning = false
                    vm.downloadAndInstall(context, app, selectedApk)
                }) { Text("متابعة") }
            },
            dismissButton = {
                TextButton(onClick = { showNoChecksumWarning = false }) { Text("إلغاء") }
            },
        )
    }
}
