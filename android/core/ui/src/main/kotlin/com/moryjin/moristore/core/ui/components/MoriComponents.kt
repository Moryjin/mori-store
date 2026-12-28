package com.moryjin.moristore.core.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moryjin.moristore.core.model.TrustTier
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import com.moryjin.moristore.core.ui.theme.MoriTheme

enum class MoriTab(val route: String, val label: String, val icon: ImageVector) {
    EXPLORE("explore", "التطبيقات", Icons.Rounded.Apps),
    UPDATES("updates", "التحديثات", Icons.Rounded.SystemUpdateAlt),
    SOURCES("sources", "المصادر", Icons.Rounded.Public),
    SETTINGS("settings", "الإعدادات", Icons.Rounded.Settings),
}

fun openSafeHttpsUrl(context: Context, rawUrl: String) {
    if (!MoriSecurityPolicy.isSafeHttpsUrl(rawUrl)) {
        Toast.makeText(context, "الرابط غير آمن (يلزم HTTPS صالح)", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl.trim())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        Toast.makeText(context, "تعذر فتح الرابط في المتصفح", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun moriSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = MoriTheme.colors.onPrimary,
    checkedTrackColor = MoriTheme.colors.primary,
    uncheckedThumbColor = MoriTheme.colors.muted,
    uncheckedTrackColor = MoriTheme.colors.surfaceElevated,
    uncheckedBorderColor = MoriTheme.colors.border,
)

@Composable
fun MoriCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MoriTheme.colors.surface,
    borderColor: Color = MoriTheme.colors.border.copy(alpha = 0.65f),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick) else Modifier,
            ),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(0.8.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun TrustTierBadge(tier: TrustTier, modifier: Modifier = Modifier) {
    val c = MoriTheme.colors
    val (bg, fg, icon) = when (tier) {
        TrustTier.OFFICIAL_MORYJIN -> Triple(c.officialBg, c.officialFg, Icons.Rounded.Verified)
        TrustTier.COMMUNITY_VERIFIED -> Triple(c.officialBg, c.officialFg, Icons.Rounded.Verified)
        TrustTier.FDROID_REPO -> Triple(c.githubBg, c.githubFg, Icons.Rounded.Storefront)
        TrustTier.EXTERNAL_REPO -> Triple(c.externalBg, c.externalFg, Icons.Rounded.Public)
        TrustTier.GITHUB_DIRECT -> Triple(c.githubBg, c.githubFg, Icons.Rounded.Code)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
            Text(tier.arabicBadge, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
        }
    }
}

@Composable
fun MoriStatusPill(
    label: String,
    containerColor: Color = MoriTheme.colors.surfaceElevated,
    contentColor: Color = MoriTheme.colors.foreground,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, shape = RoundedCornerShape(999.dp), color = containerColor) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun MoriTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = MoriTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع", tint = c.foreground)
            }
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = c.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/**
 * Google Play-style floating stadium search pill with integrated brand badge and sync control.
 */
@Composable
fun PlaySearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    isSyncing: Boolean,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MoriTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(28.dp),
        color = c.surfaceElevated,
        border = BorderStroke(0.8.dp, c.border.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = c.muted,
                modifier = Modifier.size(21.dp),
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.foreground),
                    cursorBrush = SolidColor(c.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "مسح البحث", tint = c.muted, modifier = Modifier.size(18.dp))
                }
            }
            Surface(
                shape = CircleShape,
                color = c.officialBg,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isSyncing, onClick = onSyncClick),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = c.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "تحديث الفهرس",
                            tint = c.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MoriBottomBar(
    currentRoute: String,
    updatesCount: Int,
    onSelect: (MoriTab) -> Unit,
) {
    val c = MoriTheme.colors
    Column {
        HorizontalDivider(thickness = 0.6.dp, color = c.border.copy(alpha = 0.7f))
        NavigationBar(
            containerColor = c.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.navigationBarsPadding(),
        ) {
            MoriTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(tab) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = c.primary,
                        selectedTextColor = c.primary,
                        indicatorColor = c.officialBg,
                        unselectedIconColor = c.muted,
                        unselectedTextColor = c.muted,
                    ),
                    icon = {
                        if (tab == MoriTab.UPDATES && updatesCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge(containerColor = c.primary, contentColor = c.onPrimary) {
                                        Text("$updatesCount")
                                    }
                                },
                            ) {
                                Icon(tab.icon, contentDescription = tab.label)
                            }
                        } else {
                            Icon(tab.icon, contentDescription = tab.label)
                        }
                    },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
    }
}

@Composable
fun MoriTabletRail(
    currentRoute: String,
    updatesCount: Int,
    onSelect: (MoriTab) -> Unit,
) {
    val c = MoriTheme.colors
    NavigationRail(containerColor = c.surface) {
        Spacer(modifier = Modifier.width(8.dp))
        MoriTab.entries.forEach { tab ->
            NavigationRailItem(
                selected = currentRoute == tab.route,
                onClick = { onSelect(tab) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = c.primary,
                    selectedTextColor = c.primary,
                    indicatorColor = c.officialBg,
                    unselectedIconColor = c.muted,
                    unselectedTextColor = c.muted,
                ),
                icon = {
                    if (tab == MoriTab.UPDATES && updatesCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(containerColor = c.primary, contentColor = c.onPrimary) {
                                    Text("$updatesCount")
                                }
                            },
                        ) {
                            Icon(tab.icon, contentDescription = tab.label)
                        }
                    } else {
                        Icon(tab.icon, contentDescription = tab.label)
                    }
                },
                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
}
