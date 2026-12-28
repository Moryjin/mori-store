package com.moryjin.moristore.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.moryjin.moristore.MoriStoreViewModel
import com.moryjin.moristore.core.model.SourceKind
import com.moryjin.moristore.core.model.TrustTier
import com.moryjin.moristore.core.ui.components.MoriCard
import com.moryjin.moristore.core.ui.components.MoriTopBar
import com.moryjin.moristore.core.ui.components.TrustTierBadge
import com.moryjin.moristore.core.ui.theme.MoriTheme

@Composable
fun SourcesScreen(vm: MoriStoreViewModel) {
    val c = MoriTheme.colors
    val sources by vm.sources.collectAsState()
    var inputUrl by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        MoriTopBar(
            title = "المصادر والمستودعات",
            subtitle = "أضف أي ملف Mori Repo JSON أو مستودع GitHub مباشر",
            actions = {
                IconButton(onClick = { vm.syncAllSources() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "مزامنة الكل", tint = c.primary)
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MoriCard(borderColor = c.primary.copy(alpha = 0.45f)) {
                    Text("إضافة مصدر جديد", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "الصق رابط ملف JSON بصيغة Mori Repo عبر HTTPS، أو رابط مستودع GitHub مثل github.com/owner/repo أو owner/repo مباشرةً.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = inputUrl,
                        onValueChange = { inputUrl = it },
                        placeholder = { Text("https://github.com/owner/repo أو https://.../mori-repo.json", style = MaterialTheme.typography.bodySmall, color = c.muted) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.primary,
                            unfocusedBorderColor = c.borderInteractive,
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
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إضافة المصدر ومزامنته")
                    }
                }
            }

            items(sources, key = { it.id }) { src ->
                val tier = when (src.kind) {
                    SourceKind.OFFICIAL -> TrustTier.OFFICIAL_MORYJIN
                    SourceKind.MORI_REPO -> TrustTier.EXTERNAL_REPO
                    SourceKind.GITHUB_REPO -> TrustTier.GITHUB_DIRECT
                }
                MoriCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrustTierBadge(tier = tier)
                        if (src.kind != SourceKind.OFFICIAL) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = src.enabled,
                                    onCheckedChange = { vm.toggleSource(src.id, it) },
                                )
                                IconButton(onClick = { vm.removeSource(src.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "حذف المصدر", tint = c.error)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(src.displayName, style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    Text(src.url, style = MaterialTheme.typography.bodySmall, color = c.muted)
                    if (src.lastError.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("آخر ملاحظة: ${src.lastError}", style = MaterialTheme.typography.labelSmall, color = c.error)
                    }
                }
            }
        }
    }
}
