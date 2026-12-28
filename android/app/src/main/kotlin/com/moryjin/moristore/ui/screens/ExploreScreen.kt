package com.moryjin.moristore.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.moryjin.moristore.MoriStoreDomainLogic
import com.moryjin.moristore.MoriStoreViewModel
import com.moryjin.moristore.core.model.DownloadPhase
import com.moryjin.moristore.core.model.ResolvedStoreApp
import com.moryjin.moristore.core.model.UpdateComparisonResult
import com.moryjin.moristore.core.model.formatByteSizeAr
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import com.moryjin.moristore.core.ui.components.MoriCard
import com.moryjin.moristore.core.ui.components.MoriSearchField
import com.moryjin.moristore.core.ui.components.MoriStatusPill
import com.moryjin.moristore.core.ui.components.MoriTopBar
import com.moryjin.moristore.core.ui.components.TrustTierBadge
import com.moryjin.moristore.core.ui.theme.MoriTheme

@Composable
fun ExploreScreen(
    vm: MoriStoreViewModel,
    onOpenApp: (String) -> Unit,
) {
    val c = MoriTheme.colors
    val context = LocalContext.current
    val allApps by vm.apps.collectAsState()
    val installed by vm.installedApps.collectAsState()
    val downloads by vm.downloads.collectAsState()
    val isSyncing by vm.isSyncing.collectAsState()

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }

    val prioritized = remember(allApps) { MoriStoreDomainLogic.prioritizeByPackage(allApps) }
    val filtered = remember(prioritized, query, selectedCategory) {
        MoriStoreDomainLogic.filterApps(prioritized, query, selectedCategory)
    }

    val categories = listOf(
        "ALL" to "الكل",
        "knowledge" to "المعرفة",
        "productivity" to "الإنتاجية",
        "messaging" to "المراسلة",
        "tools" to "الأدوات",
        "EXTERNAL" to "مصادر مضافة",
    )

    Column(modifier = Modifier.fillMaxSize()) {
        MoriTopBar(
            title = "موري ستور",
            subtitle = "متجر تطبيقات مفتوح · تحقق SHA-256 · 0% AI",
            actions = {
                if (isSyncing) {
                    CircularProgressIndicator(
                        color = c.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.padding(10.dp).size(20.dp),
                    )
                } else {
                    IconButton(onClick = { vm.syncAllSources() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "تحديث الفهرس", tint = c.primary)
                    }
                }
            },
        )

        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            MoriSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "ابحث عن تطبيق أو مطور أو حزمة...",
            )
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(categories, key = { it.first }) { (key, label) ->
                val active = selectedCategory == key
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (active) c.primary else c.surface,
                    border = BorderStroke(1.dp, if (active) c.primary else c.borderInteractive),
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { selectedCategory = key },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) c.onPrimary else c.foreground,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (filtered.isEmpty()) {
                item {
                    MoriCard {
                        Text("لا توجد تطبيقات مطابقة", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "جرّب كلمة بحث أخرى أو أضف مصدرًا خارجيًا أو رابط مستودع GitHub من تبويب المصادر.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }
            } else {
                items(filtered, key = { it.compositeKey }) { app ->
                    val inst = installed[app.entry.packageName]
                    val cmp = MoriSecurityPolicy.compareVersions(
                        installed = inst,
                        candidateVersionCode = app.entry.latestRelease.versionCode,
                        candidateVersionName = app.entry.latestRelease.versionName,
                    )
                    val dlState = downloads[app.compositeKey]
                    StoreAppRowCard(
                        app = app,
                        comparison = cmp,
                        downloadState = dlState,
                        onOpenDetail = { onOpenApp(app.compositeKey) },
                        onActionClick = {
                            when (cmp) {
                                UpdateComparisonResult.UP_TO_DATE -> {
                                    if (!vm.installer.launchInstalledApp(context, app.entry.packageName)) {
                                        onOpenApp(app.compositeKey)
                                    }
                                }
                                UpdateComparisonResult.DOWNGRADE_BLOCKED -> onOpenApp(app.compositeKey)
                                else -> vm.downloadAndInstall(context, app)
                            }
                        },
                        onCancelDownload = { vm.cancelDownload(app.compositeKey) },
                    )
                }
            }
        }
    }
}

@Composable
fun StoreAppRowCard(
    app: ResolvedStoreApp,
    comparison: UpdateComparisonResult,
    downloadState: com.moryjin.moristore.core.model.ApkDownloadState?,
    onOpenDetail: () -> Unit,
    onActionClick: () -> Unit,
    onCancelDownload: () -> Unit,
) {
    val c = MoriTheme.colors
    val busy = downloadState?.phase == DownloadPhase.DOWNLOADING ||
        downloadState?.phase == DownloadPhase.VERIFYING ||
        downloadState?.phase == DownloadPhase.INSTALLING

    MoriCard(onClick = onOpenDetail) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrustTierBadge(tier = app.trustTier)
            MoriStatusPill(label = "v${app.entry.latestRelease.versionName}")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.surfaceElevated,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.size(54.dp),
            ) {
                if (app.entry.iconUrl.isNotBlank()) {
                    AsyncImage(
                        model = app.entry.iconUrl,
                        contentDescription = app.entry.displayNameAr(),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(Icons.Rounded.Apps, contentDescription = null, tint = c.primary)
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.entry.displayNameAr(),
                    style = MaterialTheme.typography.titleMedium,
                    color = c.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = app.entry.displayTaglineAr(),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = formatByteSizeAr(app.entry.latestRelease.apkSizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.muted,
                )
                if (app.entry.latestRelease.apkSha256.isNotBlank()) {
                    Icon(Icons.Rounded.Verified, contentDescription = "SHA-256 موثّق", tint = c.officialFg, modifier = Modifier.size(14.dp))
                    Text("SHA-256", style = MaterialTheme.typography.labelSmall, color = c.officialFg)
                }
            }

            if (busy) {
                OutlinedButton(
                    onClick = onCancelDownload,
                    border = BorderStroke(1.dp, c.error),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("إلغاء", style = MaterialTheme.typography.labelMedium, color = c.error)
                }
            } else {
                val actionLabel = when (comparison) {
                    UpdateComparisonResult.NOT_INSTALLED -> "تثبيت"
                    UpdateComparisonResult.UPDATE_AVAILABLE -> "تحديث"
                    UpdateComparisonResult.UP_TO_DATE -> "فتح"
                    UpdateComparisonResult.DOWNGRADE_BLOCKED -> "نسخة أحدث"
                }
                if (comparison == UpdateComparisonResult.UP_TO_DATE || comparison == UpdateComparisonResult.DOWNGRADE_BLOCKED) {
                    OutlinedButton(
                        onClick = onActionClick,
                        border = BorderStroke(1.dp, c.borderInteractive),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Text(actionLabel, style = MaterialTheme.typography.labelMedium, color = c.foreground)
                    }
                } else {
                    Button(
                        onClick = onActionClick,
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Text(actionLabel, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        if (busy && downloadState != null) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { downloadState.progress },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                color = c.primary,
                trackColor = c.border,
            )
            val statusTxt = when (downloadState.phase) {
                DownloadPhase.VERIFYING -> "جارٍ التحقق من بصمة SHA-256..."
                DownloadPhase.INSTALLING -> "جارٍ فتح مثبّت النظام..."
                else -> "جارٍ التنزيل... ${(downloadState.progress * 100).toInt()}%"
            }
            Text(statusTxt, style = MaterialTheme.typography.labelSmall, color = c.primary, modifier = Modifier.padding(top = 4.dp))
        } else if (!downloadState?.error.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(downloadState?.error.orEmpty(), style = MaterialTheme.typography.labelSmall, color = c.error)
        }
    }
}
