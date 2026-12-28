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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.moryjin.moristore.MoriStoreViewModel
import com.moryjin.moristore.buildDownloadStatusLabel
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
            title = "",
            onBack = onBack,
            actions = {
                if (app != null && app.entry.repoUrl.isNotBlank()) {
                    IconButton(onClick = { openSafeHttpsUrl(context, app.entry.repoUrl) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "فتح الشيفرة المصدرية",
                            tint = c.foreground,
                        )
                    }
                }
            },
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
        val effectiveSize = selectedApk?.sizeBytes ?: rel.apkSizeBytes

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Google Play App Header (Large Squircle Icon + Title + Emerald Developer)
            item(key = "header") {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = c.surfaceElevated,
                            border = BorderStroke(0.8.dp, c.border),
                            modifier = Modifier.size(76.dp),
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
                                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = c.primary, modifier = Modifier.size(34.dp))
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = entry.displayNameAr(),
                                style = MaterialTheme.typography.headlineSmall,
                                color = c.foreground,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = entry.developer.ifBlank { app.sourceName },
                                style = MaterialTheme.typography.titleSmall,
                                color = c.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                TrustTierBadge(tier = app.trustTier)
                                MoriStatusPill(label = categoryArabicLabel(entry.category))
                            }
                        }
                    }

                    // 2. Google Play Horizontal Metrics Strip
                    Spacer(modifier = Modifier.height(18.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item { PlayMetricCell(value = formatByteSizeAr(effectiveSize), label = "الحجم") }
                        item { PlayMetricDivider() }
                        item { PlayMetricCell(value = "v${rel.versionName}", label = "الإصدار") }
                        item { PlayMetricDivider() }
                        item {
                            PlayMetricCell(
                                value = if (effectiveSha.isNotBlank()) "SHA-256 ✓" else "بلا بصمة",
                                label = "التحقق",
                                accent = effectiveSha.isNotBlank(),
                            )
                        }
                        item { PlayMetricDivider() }
                        item { PlayMetricCell(value = "Android ${entry.minSdk}+", label = "النظام") }
                        if (entry.license.isNotBlank()) {
                            item { PlayMetricDivider() }
                            item { PlayMetricCell(value = entry.license, label = "الترخيص") }
                        }
                    }

                    if (inst != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "النسخة المثبّتة حاليًا: v${inst.versionName} (${inst.versionCode})",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.primary,
                        )
                    }

                    // 3. Google Play Full-Width Pill Action Row
                    Spacer(modifier = Modifier.height(16.dp))
                    if (dlState != null && busy) {
                        if (dlState.phase == DownloadPhase.DOWNLOADING && dlState.bytesDownloaded <= 0L) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                color = c.primary,
                                trackColor = c.surfaceElevated,
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { dlState.progress },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                color = c.primary,
                                trackColor = c.surfaceElevated,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = buildDownloadStatusLabel(dlState),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.primary,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { vm.cancelDownload(app.compositeKey) },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, c.error),
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                        ) { Text("إلغاء التنزيل", color = c.error) }
                    } else {
                        if (cmp == UpdateComparisonResult.DOWNGRADE_BLOCKED) {
                            Text(
                                text = "النسخة المثبّتة على جهازك أحدث من هذا الإصدار. لتثبيت إصدار أقدم احذف النسخة الحالية يدويًا أولاً.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.error,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (inst != null) {
                                OutlinedButton(
                                    onClick = { vm.installer.requestUninstall(context, entry.packageName) },
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, c.borderInteractive),
                                    modifier = Modifier.weight(1f).height(46.dp),
                                ) {
                                    Text("إلغاء التثبيت", color = c.primary)
                                }
                            }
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
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                    modifier = Modifier.weight(1f).height(46.dp),
                                ) {
                                    Text(
                                        text = when (cmp) {
                                            UpdateComparisonResult.UPDATE_AVAILABLE -> "تحديث"
                                            UpdateComparisonResult.UP_TO_DATE -> "فتح"
                                            else -> "تثبيت"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                    )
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

            // 4. Edge-to-Edge Screenshots Gallery
            if (entry.screenshots.isNotEmpty()) {
                item(key = "screenshots") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(entry.screenshots) { shotUrl ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = c.surfaceElevated,
                                border = BorderStroke(0.8.dp, c.border),
                                modifier = Modifier.width(268.dp).height(164.dp),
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

            // 5. About This App & What's New (Clean Play-style Flat Sections)
            item(key = "about") {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text("لمحة عن هذا التطبيق", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(entry.displayTaglineAr(), style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    val highlights = entry.displayHighlightsAr()
                    if (highlights.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        highlights.forEach { h ->
                            Row(
                                modifier = Modifier.padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = c.primary,
                                    modifier = Modifier.padding(top = 3.dp).size(15.dp),
                                )
                                Text(h, style = MaterialTheme.typography.bodySmall, color = c.foreground)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(thickness = 0.6.dp, color = c.border)
                    Spacer(modifier = Modifier.height(16.dp))

                    Text("ما الجديد في v${rel.versionName}", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(rel.displayChangelogAr(), style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
            }

            // 6. Optional ABI Picker
            if (rel.alternateApks.size > 1) {
                item(key = "abis") {
                    Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                        MoriCard {
                            Text("اختيار ملف APK (تعدد المعماريات)", style = MaterialTheme.typography.titleSmall, color = c.foreground)
                            Spacer(modifier = Modifier.height(8.dp))
                            rel.alternateApks.forEach { asset ->
                                val isSelected = (selectedApk?.downloadUrl ?: rel.apkUrl) == asset.downloadUrl
                                OutlinedButton(
                                    onClick = { selectedApk = asset },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (isSelected) c.primary else c.border),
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
            }

            // 7. Google Play-style Data Safety & Cryptographic Verification Card
            item(key = "safety") {
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    MoriCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
                            Text("أمان البيانات والتحقق التشفيري", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "معرّف الحزمة: ${entry.packageName.ifBlank { "يُكتشف تلقائيًا عند التحقق من APK" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                        Text(
                            text = "المصدر: ${app.sourceName} · تنزيل مشفّر HTTPS فقط",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )

                        if (effectiveSha.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.surfaceElevated,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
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
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ", tint = c.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = c.externalFg, modifier = Modifier.size(16.dp))
                                Text("تنبيه: لم ينشر المصدر بصمة SHA-256 لهذا الإصدار.", style = MaterialTheme.typography.labelSmall, color = c.externalFg)
                            }
                        }

                        if (entry.antiFeatures.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                entry.antiFeatures.take(3).forEach { flag ->
                                    val label = runCatching { AntiFeature.valueOf(flag).arabicLabel }.getOrDefault(flag)
                                    MoriStatusPill(label = label, containerColor = c.externalBg, contentColor = c.externalFg)
                                }
                            }
                        }

                        if (entry.repoUrl.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = { openSafeHttpsUrl(context, entry.repoUrl) },
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, c.primary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("عرض الشيفرة المصدرية", color = c.primary)
                            }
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

@Composable
private fun PlayMetricCell(
    value: String,
    label: String,
    accent: Boolean = false,
) {
    val c = MoriTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = if (accent) c.primary else c.foreground,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = c.muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlayMetricDivider() {
    VerticalDivider(
        modifier = Modifier.height(26.dp),
        thickness = 0.8.dp,
        color = MoriTheme.colors.border,
    )
}
