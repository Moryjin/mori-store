package com.moryjin.moristore.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.moryjin.moristore.MoriStoreViewModel
import com.moryjin.moristore.core.model.MoriThemeMode
import com.moryjin.moristore.core.ui.components.MoriCard
import com.moryjin.moristore.core.ui.components.MoriTopBar
import com.moryjin.moristore.core.ui.components.moriSwitchColors
import com.moryjin.moristore.core.ui.theme.MoriTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(vm: MoriStoreViewModel) {
    val c = MoriTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsState()
    var tokenInput by remember(settings.githubToken) { mutableStateOf(settings.githubToken) }
    var ioStatus by remember { mutableStateOf("") }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val payload = vm.repo.exportUserSourcesJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                        ?: error("تعذر فتح الملف")
                }
                ioStatus = "تم تصدير قائمة مصادرك بنجاح."
            }.onFailure { ioStatus = "تعذر تصدير المصادر." }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("الملف فارغ")
                }
                val count = vm.repo.importUserSourcesJson(raw).getOrThrow()
                vm.syncAllSources()
                ioStatus = "تم استيراد $count مصدر بنجاح."
            }.onFailure { ioStatus = "تعذرت قراءة ملف المصادر." }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        MoriTopBar(title = "الإعدادات والخصوصية", subtitle = "موري ستور · مفتوح المصدر (MIT)")

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MoriCard {
                    Text("مظهر التطبيق", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MoriThemeMode.entries.forEach { mode ->
                            val selected = settings.themeMode == mode
                            if (selected) {
                                Button(
                                    onClick = { vm.setThemeMode(mode) },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                    modifier = Modifier.weight(1f),
                                ) { Text(mode.arabicLabel) }
                            } else {
                                OutlinedButton(
                                    onClick = { vm.setThemeMode(mode) },
                                    border = BorderStroke(1.dp, c.borderInteractive),
                                    modifier = Modifier.weight(1f),
                                ) { Text(mode.arabicLabel, color = c.foreground) }
                            }
                        }
                    }
                }
            }

            item {
                MoriCard {
                    Text("فحص التحديثات التلقائي (إشعار فقط)", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "يدوي", 6 to "6 س", 12 to "12 س", 24 to "24 س").forEach { (hrs, label) ->
                            val selected = settings.autoCheckIntervalHours == hrs
                            if (selected) {
                                Button(
                                    onClick = {
                                        if (hrs > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        vm.setAutoCheckInterval(hrs)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                ) { Text(label, style = MaterialTheme.typography.labelSmall) }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        if (hrs > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        vm.setAutoCheckInterval(hrs)
                                    },
                                    border = BorderStroke(1.dp, c.borderInteractive),
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                ) { Text(label, style = MaterialTheme.typography.labelSmall, color = c.foreground) }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("الفحص التلقائي عبر Wi-Fi فقط", style = MaterialTheme.typography.bodyMedium, color = c.foreground)
                        Switch(
                            checked = settings.wifiOnlyDownloads,
                            onCheckedChange = { vm.setWifiOnly(it) },
                            colors = moriSwitchColors(),
                        )
                    }
                }
            }

            item {
                MoriCard {
                    Text("رمز GitHub شخصي اختياري (Token)", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "يبقى محلياً على جهازك فقط. يفيد إذا كنت تتابع عشرات مستودعات GitHub المباشرة لتوسيع حد API من 60 إلى 5000 طلب/ساعة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        placeholder = { Text("ghp_... (اختياري)", color = c.muted) },
                        visualTransformation = PasswordVisualTransformation(),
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
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { vm.setGitHubToken(tokenInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                    ) { Text("حفظ الرمز محلياً") }
                }
            }

            item {
                MoriCard {
                    Text("تصدير واستيراد المصادر", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    if (ioStatus.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(ioStatus, style = MaterialTheme.typography.labelMedium, color = c.primary)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { exportLauncher.launch("mori-store-sources.json") },
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            modifier = Modifier.weight(1f),
                        ) { Text("تصدير JSON") }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                            border = BorderStroke(1.dp, c.primary),
                            modifier = Modifier.weight(1f),
                        ) { Text("استيراد JSON", color = c.primary) }
                    }
                }
            }

            item {
                MoriCard {
                    Text("الخصوصية والأمان في موري ستور", style = MaterialTheme.typography.titleSmall, color = c.officialFg)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "لا إعلانات، لا تتبع، لا حسابات، وصفر ذكاء اصطناعي. جميع الاتصالات مشفّرة بـ HTTPS فقط مع فحص التحويلات، وكل حزمة تُفحص بصمتها SHA-256 وتطابق شهادة التوقيع قبل الترقية.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
            }
        }
    }
}
