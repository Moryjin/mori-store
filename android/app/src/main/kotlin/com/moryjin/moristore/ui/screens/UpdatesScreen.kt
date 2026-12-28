package com.moryjin.moristore.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.moryjin.moristore.MoriStoreDomainLogic
import com.moryjin.moristore.MoriStoreViewModel
import com.moryjin.moristore.core.model.UpdateComparisonResult
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import com.moryjin.moristore.core.ui.components.MoriCard
import com.moryjin.moristore.core.ui.components.MoriTopBar
import com.moryjin.moristore.core.ui.theme.MoriTheme

@Composable
fun UpdatesScreen(
    vm: MoriStoreViewModel,
    onOpenApp: (String) -> Unit,
) {
    val c = MoriTheme.colors
    val context = LocalContext.current
    val allApps by vm.apps.collectAsState()
    val installed by vm.installedApps.collectAsState()
    val updates by vm.availableUpdates.collectAsState()
    val downloads by vm.downloads.collectAsState()

    val installedManaged = remember(allApps, installed) {
        MoriStoreDomainLogic.prioritizeByPackage(allApps).filter { app ->
            app.entry.packageName.isNotBlank() && installed.containsKey(app.entry.packageName)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        MoriTopBar(
            title = "التحديثات والمثبّتة",
            subtitle = "${updates.size} تحديث متاح · ${installedManaged.size} تطبيق مثبّت",
            actions = {
                IconButton(onClick = { vm.syncAllSources() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "فحص التحديثات", tint = c.primary)
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text(
                    text = "التحديثات المتاحة (${updates.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.foreground,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
            }
            if (updates.isEmpty()) {
                item {
                    MoriCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text("جميع تطبيقاتك محدثة بالكامل", style = MaterialTheme.typography.titleSmall, color = c.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "اضغط زر التحديث بالأعلى لإعادة فحص الفهرس الرسمي ومصادرك المضافة عبر ETag.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }
            } else {
                items(updates, key = { "upd_${it.compositeKey}" }) { app ->
                    StoreAppRowCard(
                        app = app,
                        comparison = UpdateComparisonResult.UPDATE_AVAILABLE,
                        downloadState = downloads[app.compositeKey],
                        onOpenDetail = { onOpenApp(app.compositeKey) },
                        onActionClick = { vm.downloadAndInstall(context, app) },
                        onCancelDownload = { vm.cancelDownload(app.compositeKey) },
                    )
                }
            }

            if (installedManaged.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "تطبيقاتك المثبّتة من المتجر (${installedManaged.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.foreground,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                    )
                }
                items(installedManaged, key = { "inst_${it.compositeKey}" }) { app ->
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
                            if (cmp == UpdateComparisonResult.UPDATE_AVAILABLE) {
                                vm.downloadAndInstall(context, app)
                            } else {
                                vm.installer.launchInstalledApp(context, app.entry.packageName)
                            }
                        },
                        onCancelDownload = { vm.cancelDownload(app.compositeKey) },
                    )
                }
            }
        }
    }
}
