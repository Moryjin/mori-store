package com.moryjin.moristore.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.moryjin.moristore.MoriStoreDomainLogic
import com.moryjin.moristore.MoriStoreViewModel
import com.moryjin.moristore.buildDownloadStatusLabel
import com.moryjin.moristore.core.model.ApkDownloadState
import com.moryjin.moristore.core.model.DownloadPhase
import com.moryjin.moristore.core.model.ResolvedStoreApp
import com.moryjin.moristore.core.model.SourceKind
import com.moryjin.moristore.core.model.TrustTier
import com.moryjin.moristore.core.model.UpdateComparisonResult
import com.moryjin.moristore.core.model.categoryArabicLabel
import com.moryjin.moristore.core.model.formatByteSizeAr
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import com.moryjin.moristore.core.ui.components.MoriCard
import com.moryjin.moristore.core.ui.components.PlaySearchBar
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

    val featuredOfficial = remember(prioritized) {
        prioritized.filter { it.trustTier == TrustTier.OFFICIAL_MORYJIN }
    }
    val showSpotlight = query.isBlank() && selectedCategory == "ALL" && featuredOfficial.isNotEmpty()
    val officialFiltered = remember(filtered) {
        filtered.filter { it.sourceKind == SourceKind.OFFICIAL }
    }
    val externalFiltered = remember(filtered) {
        filtered.filter { it.sourceKind != SourceKind.OFFICIAL }
    }

    val categories = listOf(
        "ALL" to "لك",
        "knowledge" to "المعرفة",
        "productivity" to "الإنتاجية",
        "messaging" to "المراسلة",
        "tools" to "الأدوات",
        "media" to "الوسائط",
        "EXTERNAL" to "المصادر المضافة",
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // Google Play-style Floating Stadium Search Bar
        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)) {
            PlaySearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "ابحث في موري ستور (${prioritized.size} تطبيق)...",
                isSyncing = isSyncing,
                onSyncClick = { vm.syncAllSources() },
            )
        }

        // Google Play-style Category Tabs
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(categories, key = { it.first }) { (key, label) ->
                val active = selectedCategory == key
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (active) c.officialBg else Color.Transparent,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (active) c.primary.copy(alpha = 0.7f) else c.border,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { selectedCategory = key },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) c.primary else c.muted,
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 7.dp),
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.6.dp, color = c.border.copy(alpha = 0.55f))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            // Editorial Featured Spotlight Carousel (Google Play "مختارات لك")
            if (showSpotlight) {
                item(key = "spotlight_header") {
                    PlaySectionHeader(
                        title = "مختارات موري الرسمية",
                        subtitle = "تطبيقات موقّعة · بلا إعلانات · 0% AI",
                    )
                }
                item(key = "spotlight_carousel") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(featuredOfficial, key = { "hero_${it.compositeKey}" }) { app ->
                            val inst = installed[app.entry.packageName]
                            val cmp = MoriSecurityPolicy.compareVersions(
                                installed = inst,
                                candidateVersionCode = app.entry.latestRelease.versionCode,
                                candidateVersionName = app.entry.latestRelease.versionName,
                            )
                            FeaturedHeroAppCard(
                                app = app,
                                comparison = cmp,
                                downloadState = downloads[app.compositeKey],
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
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty") {
                    Box(modifier = Modifier.padding(16.dp)) {
                        MoriCard {
                            Text("لا توجد تطبيقات مطابقة", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "جرّب كلمة بحث أخرى أو أضف مستودع F-Droid أو GitHub من تبويب المصادر.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                    }
                }
            } else {
                if (officialFiltered.isNotEmpty()) {
                    item(key = "official_section") {
                        PlaySectionHeader(
                            title = if (query.isBlank()) "تطبيقات موري الموثّقة" else "نتائج من الفهرس الرسمي",
                            subtitle = "${officialFiltered.size} تطبيقات · تحقق SHA-256",
                        )
                    }
                    items(officialFiltered, key = { it.compositeKey }) { app ->
                        val inst = installed[app.entry.packageName]
                        val cmp = MoriSecurityPolicy.compareVersions(
                            installed = inst,
                            candidateVersionCode = app.entry.latestRelease.versionCode,
                            candidateVersionName = app.entry.latestRelease.versionName,
                        )
                        StoreAppRowCard(
                            app = app,
                            comparison = cmp,
                            downloadState = downloads[app.compositeKey],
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

                if (externalFiltered.isNotEmpty()) {
                    item(key = "external_section") {
                        PlaySectionHeader(
                            title = if (query.isBlank()) "تطبيقات مصادرك المضافة" else "نتائج من المصادر المضافة",
                            subtitle = "${externalFiltered.size} تطبيق · F-Droid وGitHub",
                        )
                    }
                    items(externalFiltered, key = { it.compositeKey }) { app ->
                        val inst = installed[app.entry.packageName]
                        val cmp = MoriSecurityPolicy.compareVersions(
                            installed = inst,
                            candidateVersionCode = app.entry.latestRelease.versionCode,
                            candidateVersionName = app.entry.latestRelease.versionName,
                        )
                        StoreAppRowCard(
                            app = app,
                            comparison = cmp,
                            downloadState = downloads[app.compositeKey],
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
}

@Composable
private fun PlaySectionHeader(
    title: String,
    subtitle: String? = null,
) {
    val c = MoriTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = c.foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = c.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FeaturedHeroAppCard(
    app: ResolvedStoreApp,
    comparison: UpdateComparisonResult,
    downloadState: ApkDownloadState?,
    onOpenDetail: () -> Unit,
    onActionClick: () -> Unit,
) {
    val c = MoriTheme.colors
    val busy = downloadState?.phase == DownloadPhase.DOWNLOADING ||
        downloadState?.phase == DownloadPhase.VERIFYING ||
        downloadState?.phase == DownloadPhase.INSTALLING

    val accentColor = remember(app.entry.accentHex) {
        runCatching { Color(android.graphics.Color.parseColor(app.entry.accentHex)) }.getOrDefault(Color(0xFF0F5B58))
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = c.surface,
        border = BorderStroke(0.8.dp, c.border.copy(alpha = 0.7f)),
        modifier = Modifier
            .width(292.dp)
            .height(176.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenDetail),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (app.entry.bannerUrl.isNotBlank()) {
                AsyncImage(
                    model = app.entry.bannerUrl,
                    contentDescription = app.entry.displayNameAr(),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(listOf(accentColor.copy(alpha = 0.85f), Color(0xFF0F172A))),
                        ),
                )
            }

            // Smooth dark editorial scrim for guaranteed high-contrast text legibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.18f),
                                0.45f to Color.Black.copy(alpha = 0.52f),
                                1.0f to Color(0xFF0B0E14).copy(alpha = 0.94f),
                            ),
                        ),
                    ),
            )

            // Top badge
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xCC0B141A),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Verified, contentDescription = null, tint = Color(0xFF5CE8BC), modifier = Modifier.size(13.dp))
                    Text(
                        text = "${categoryArabicLabel(app.entry.category)} · v${app.entry.latestRelease.versionName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }

            // Bottom Google Play info bar
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF1A1F28),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.size(44.dp),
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
                            Icon(Icons.Rounded.Apps, contentDescription = null, tint = Color(0xFF5CE8BC))
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.entry.displayNameAr(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = app.entry.displayTaglineAr(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFD6DCE5),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val ctaLabel = when {
                    busy -> "${((downloadState?.progress ?: 0f) * 100).toInt()}%"
                    comparison == UpdateComparisonResult.UPDATE_AVAILABLE -> "تحديث"
                    comparison == UpdateComparisonResult.UP_TO_DATE -> "فتح"
                    else -> "تثبيت"
                }
                Button(
                    onClick = if (busy) onOpenDetail else onActionClick,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = c.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(ctaLabel, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/**
 * Clean, borderless Google Play Store app list row with squircle icon, concise metadata,
 * stadium pill action button, and inline parallel-download speed telemetry.
 */
@Composable
fun StoreAppRowCard(
    app: ResolvedStoreApp,
    comparison: UpdateComparisonResult,
    downloadState: ApkDownloadState?,
    onOpenDetail: () -> Unit,
    onActionClick: () -> Unit,
    onCancelDownload: () -> Unit,
) {
    val c = MoriTheme.colors
    val busy = downloadState?.phase == DownloadPhase.DOWNLOADING ||
        downloadState?.phase == DownloadPhase.VERIFYING ||
        downloadState?.phase == DownloadPhase.INSTALLING

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 58dp Squircle Icon (Google Play hallmark)
            Surface(
                shape = RoundedCornerShape(15.dp),
                color = c.surfaceElevated,
                border = BorderStroke(0.6.dp, c.border),
                modifier = Modifier.size(58.dp),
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
                        Icon(Icons.Rounded.Apps, contentDescription = null, tint = c.primary, modifier = Modifier.size(26.dp))
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = app.entry.displayNameAr(),
                        style = MaterialTheme.typography.titleMedium,
                        color = c.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (app.trustTier == TrustTier.OFFICIAL_MORYJIN || app.trustTier == TrustTier.COMMUNITY_VERIFIED) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "موثّق",
                            tint = c.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                Text(
                    text = app.entry.displayTaglineAr().ifBlank { app.entry.developer.ifBlank { app.sourceName } },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = buildString {
                            append(categoryArabicLabel(app.entry.category))
                            if (app.entry.latestRelease.apkSizeBytes > 0L) {
                                append(" · ")
                                append(formatByteSizeAr(app.entry.latestRelease.apkSizeBytes))
                            }
                            append(" · v")
                            append(app.entry.latestRelease.versionName)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Right/End Google Play Stadium Pill CTA
            if (busy) {
                OutlinedButton(
                    onClick = onCancelDownload,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, c.error),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text("إلغاء", style = MaterialTheme.typography.labelMedium, color = c.error)
                }
            } else {
                val actionLabel = when (comparison) {
                    UpdateComparisonResult.NOT_INSTALLED -> "تثبيت"
                    UpdateComparisonResult.UPDATE_AVAILABLE -> "تحديث"
                    UpdateComparisonResult.UP_TO_DATE -> "فتح"
                    UpdateComparisonResult.DOWNGRADE_BLOCKED -> "أحدث"
                }
                if (comparison == UpdateComparisonResult.UP_TO_DATE || comparison == UpdateComparisonResult.DOWNGRADE_BLOCKED) {
                    OutlinedButton(
                        onClick = onActionClick,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, c.borderInteractive),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp),
                    ) {
                        Text(actionLabel, style = MaterialTheme.typography.labelMedium, color = c.primary)
                    }
                } else {
                    Button(
                        onClick = onActionClick,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp),
                    ) {
                        Text(actionLabel, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        if (downloadState != null && busy) {
            Spacer(modifier = Modifier.height(8.dp))
            if (downloadState.phase == DownloadPhase.DOWNLOADING && downloadState.bytesDownloaded <= 0L) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                    color = c.primary,
                    trackColor = c.surfaceElevated,
                )
            } else {
                LinearProgressIndicator(
                    progress = { downloadState.progress },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                    color = c.primary,
                    trackColor = c.surfaceElevated,
                )
            }
            Text(
                text = buildDownloadStatusLabel(downloadState),
                style = MaterialTheme.typography.labelSmall,
                color = c.primary,
                modifier = Modifier.padding(top = 4.dp),
            )
        } else if (!downloadState?.error.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(downloadState?.error.orEmpty(), style = MaterialTheme.typography.labelSmall, color = c.error)
        }
    }
}
