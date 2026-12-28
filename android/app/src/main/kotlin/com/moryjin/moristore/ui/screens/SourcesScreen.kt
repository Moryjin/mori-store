package com.moryjin.moristore.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moryjin.moristore.MoriStoreViewModel
import com.moryjin.moristore.core.model.SourceKind
import com.moryjin.moristore.core.model.TrustTier
import com.moryjin.moristore.core.ui.components.MoriCard
import com.moryjin.moristore.core.ui.components.MoriTopBar
import com.moryjin.moristore.core.ui.components.TrustTierBadge
import com.moryjin.moristore.core.ui.components.moriSwitchColors
import com.moryjin.moristore.core.ui.theme.MoriTheme

private data class SuggestedRepo(
    val title: String,
    val url: String,
)

private val SUGGESTED_REPOS = listOf(
    SuggestedRepo("F-Droid الرسمي", "https://f-droid.org/repo"),
    SuggestedRepo("IzzyOnDroid", "https://apt.izzysoft.de/fdroid/repo"),
    SuggestedRepo("Obtainium (GitHub)", "https://github.com/ImranR98/Obtainium"),
    SuggestedRepo("NewPipe (GitHub)", "https://github.com/TeamNewPipe/NewPipe"),
)

@Composable
fun SourcesScreen(vm: MoriStoreViewModel) {
    val c = MoriTheme.colors
    val sources by vm.sources.collectAsState()
    val appCounts by vm.sourceAppCounts.collectAsState()
    val syncingSources by vm.syncingSources.collectAsState()
    val isSyncing by vm.isSyncing.collectAsState()
    var inputUrl by remember { mutableStateOf("") }

    val existingUrls = remember(sources) {
        sources.map { it.url.trim().removeSuffix("/").lowercase() }.toSet()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        MoriTopBar(
            title = "المصادر والمستودعات",
            subtitle = "يدعم F-Droid (متدفق) وMori Repo JSON ومستودعات GitHub",
            actions = {
                if (isSyncing) {
                    IconButton(onClick = { vm.cancelAllSyncs() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "إيقاف المزامنة", tint = c.error)
                    }
                } else {
                    IconButton(onClick = { vm.syncAllSources() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "مزامنة الكل", tint = c.primary)
                    }
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "add_card") {
                MoriCard {
                    Text("إضافة مستودع أو مصدر جديد", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "الصق رابط مستودع F-Droid، أو ملف mori-repo.json، أو مستودع GitHub (مثل owner/repo). عند تفعيله يظهر تلقائيًا في تبويب التطبيقات.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = inputUrl,
                        onValueChange = { inputUrl = it },
                        placeholder = {
                            Text(
                                "https://f-droid.org/repo أو owner/repo",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.primary,
                            unfocusedBorderColor = c.border,
                            focusedContainerColor = c.surfaceElevated,
                            unfocusedContainerColor = c.surfaceElevated,
                            focusedTextColor = c.foreground,
                            unfocusedTextColor = c.foreground,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (inputUrl.isNotBlank()) {
                                vm.addSource(inputUrl) { res ->
                                    if (res.isSuccess) inputUrl = ""
                                }
                            }
                        },
                        enabled = inputUrl.isNotBlank(),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إضافة ومزامنة المصدر")
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("إضافة سريعة بضغطة واحدة", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SUGGESTED_REPOS, key = { it.url }) { sug ->
                            val added = sug.url.lowercase() in existingUrls
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (added) c.officialBg else c.surfaceElevated,
                                border = BorderStroke(0.8.dp, if (added) c.primary.copy(alpha = 0.6f) else c.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(enabled = !added) { vm.addSource(sug.url) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = if (added) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = if (added) c.primary else c.foreground,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = sug.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (added) c.primary else c.foreground,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(sources, key = { it.id }) { src ->
                val tier = when (src.kind) {
                    SourceKind.OFFICIAL -> TrustTier.OFFICIAL_MORYJIN
                    SourceKind.FDROID_REPO -> TrustTier.FDROID_REPO
                    SourceKind.MORI_REPO -> TrustTier.EXTERNAL_REPO
                    SourceKind.GITHUB_REPO -> TrustTier.GITHUB_DIRECT
                }
                val count = appCounts[src.id] ?: 0
                val syncStatus = syncingSources[src.id]

                MoriCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrustTierBadge(tier = tier)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (syncStatus != null) {
                                CircularProgressIndicator(
                                    color = c.primary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.padding(horizontal = 6.dp).size(18.dp),
                                )
                            } else if (src.enabled) {
                                IconButton(onClick = { vm.syncSource(src.id) }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "مزامنة", tint = c.primary, modifier = Modifier.size(20.dp))
                                }
                            }
                            if (src.kind != SourceKind.OFFICIAL) {
                                Switch(
                                    checked = src.enabled,
                                    onCheckedChange = { vm.toggleSource(src.id, it) },
                                    colors = moriSwitchColors(),
                                )
                                IconButton(onClick = { vm.removeSource(src.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف المصدر", tint = c.error)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = src.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = c.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = src.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    if (syncStatus != null) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                            color = c.primary,
                            trackColor = c.surfaceElevated,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(syncStatus, style = MaterialTheme.typography.labelSmall, color = c.primary, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = { vm.cancelSync(src.id) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp),
                            ) {
                                Text("إيقاف", style = MaterialTheme.typography.labelSmall, color = c.error)
                            }
                        }
                    } else if (src.lastError.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = c.error.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = c.error, modifier = Modifier.size(16.dp))
                                Text(src.lastError, style = MaterialTheme.typography.labelSmall, color = c.error, modifier = Modifier.weight(1f))
                                if (src.enabled) {
                                    TextButton(onClick = { vm.syncSource(src.id) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                        Text("إعادة", style = MaterialTheme.typography.labelSmall, color = c.primary)
                                    }
                                }
                            }
                        }
                    } else if (!src.enabled) {
                        Text("معطّل مؤقتًا — فعّله ليظهر في قائمة التطبيقات", style = MaterialTheme.typography.labelSmall, color = c.muted)
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.primary, modifier = Modifier.size(15.dp))
                            Text(
                                text = if (count > 0) "مفعّل · $count تطبيق جاهز في القائمة" else "مفعّل وجاهز للمزامنة",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}
