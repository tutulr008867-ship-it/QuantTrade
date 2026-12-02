package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPreferencesState
import com.example.domain.model.ChartSettings
import com.example.domain.model.QuantModelOption
import com.example.domain.model.ThemeVariant
import com.example.domain.model.Timeframe
import com.example.ui.theme.LocalTradingColors

private enum class MenuDialog {
    NONE, PROFILE, GENERAL, CHART_PREFS, AI_PREFS, NOTIFICATIONS, THEME, SUBSCRIPTION, HELP
}

@Composable
fun MenuScreen(
    preferences: UserPreferencesState,
    onUpdateProfile: (String, String) -> Unit,
    onUpdateGeneral: (String, Int, Boolean) -> Unit,
    onUpdateChartSettings: ((ChartSettings) -> ChartSettings) -> Unit,
    onUpdateDefaultTimeframe: (Timeframe) -> Unit,
    onUpdateAiPrefs: (QuantModelOption, Boolean, Boolean) -> Unit,
    onUpdateNotifications: (Boolean, Boolean) -> Unit,
    onUpdateTheme: (ThemeVariant) -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTradingColors.current
    var activeDialog by remember { mutableStateOf(MenuDialog.NONE) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tc.bgDeep)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("Menu & Settings", style = MaterialTheme.typography.headlineSmall, color = tc.textPrimary)
        Spacer(Modifier.height(14.dp))

        // Account Profile Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("menu_profile_card")
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(tc.cardElevated, tc.card)))
                .border(1.dp, tc.cyan.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .clickable { activeDialog = MenuDialog.PROFILE }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(tc.cyan.copy(alpha = 0.2f))
                    .border(1.dp, tc.cyan, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    preferences.profileName.take(1).uppercase(),
                    style = MaterialTheme.typography.titleLarge,
                    color = tc.cyan,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(preferences.profileName, style = MaterialTheme.typography.titleMedium, color = tc.textPrimary, fontWeight = FontWeight.Bold)
                Text(preferences.profileEmail, style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                Spacer(Modifier.height(3.dp))
                Text(
                    "${preferences.subscriptionTier} • Local Device Profile",
                    style = MaterialTheme.typography.labelSmall,
                    color = tc.turquoise
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = "Edit profile", tint = tc.textSecondary)
        }

        Spacer(Modifier.height(18.dp))
        Text("TERMINAL PREFERENCES", style = MaterialTheme.typography.labelSmall, color = tc.textMuted)
        Spacer(Modifier.height(8.dp))

        MenuRowItem(
            icon = Icons.Default.Person,
            title = "Account Profile",
            subtitle = "Trader name & local workspace profile",
            onClick = { activeDialog = MenuDialog.PROFILE }
        )
        MenuRowItem(
            icon = Icons.Default.Settings,
            title = "General Settings",
            subtitle = "${preferences.accountCurrency} • ${preferences.refreshIntervalSec}s refresh",
            onClick = { activeDialog = MenuDialog.GENERAL }
        )
        MenuRowItem(
            icon = Icons.Default.CandlestickChart,
            title = "Chart Preferences",
            subtitle = "Default ${preferences.defaultTimeframe.label} • ${preferences.chartSettings.candleStyle.label}",
            onClick = { activeDialog = MenuDialog.CHART_PREFS }
        )
        MenuRowItem(
            icon = Icons.Default.AutoAwesome,
            title = "AI Preferences",
            subtitle = "${preferences.defaultModel.displayName} • Disclaimer ${if (preferences.showEducationalDisclaimer) "On" else "Off"}",
            onClick = { activeDialog = MenuDialog.AI_PREFS }
        )
        MenuRowItem(
            icon = Icons.Default.Notifications,
            title = "Notification Settings",
            subtitle = if (preferences.notificationsEnabled) "Push alerts enabled" else "Push alerts muted",
            onClick = { activeDialog = MenuDialog.NOTIFICATIONS }
        )
        MenuRowItem(
            icon = Icons.Default.ColorLens,
            title = "Theme Settings",
            subtitle = preferences.themeVariant.label,
            onClick = { activeDialog = MenuDialog.THEME }
        )
        MenuRowItem(
            icon = Icons.Default.WorkspacePremium,
            title = "Subscription Information",
            subtitle = preferences.subscriptionTier,
            onClick = { activeDialog = MenuDialog.SUBSCRIPTION }
        )
        MenuRowItem(
            icon = Icons.AutoMirrored.Filled.HelpOutline,
            title = "Help & Support",
            subtitle = "SMC Glossary, risk disclosures & support",
            onClick = { activeDialog = MenuDialog.HELP }
        )
    }

    when (activeDialog) {
        MenuDialog.PROFILE -> {
            var name by remember { mutableStateOf(preferences.profileName) }
            var email by remember { mutableStateOf(preferences.profileEmail) }
            AlertDialog(
                onDismissRequest = { activeDialog = MenuDialog.NONE },
                containerColor = tc.surface,
                title = { Text("Account Profile", color = tc.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Trader Name") }, singleLine = true)
                        OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true)
                        Text(
                            "Stored locally on device via Room & DataStore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tc.textSecondary
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        onUpdateProfile(name, email)
                        activeDialog = MenuDialog.NONE
                    }) { Text("Save", color = tc.cyan) }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MenuDialog.NONE }) { Text("Cancel", color = tc.textSecondary) }
                }
            )
        }
        MenuDialog.GENERAL -> {
            var currency by remember { mutableStateOf(preferences.accountCurrency) }
            var refresh by remember { mutableStateOf(preferences.refreshIntervalSec) }
            var haptics by remember { mutableStateOf(preferences.hapticsEnabled) }
            AlertDialog(
                onDismissRequest = { activeDialog = MenuDialog.NONE },
                containerColor = tc.surface,
                title = { Text("General Settings", color = tc.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Account Currency", style = MaterialTheme.typography.labelMedium, color = tc.textSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("USD", "EUR", "GBP").forEach { cur ->
                                SelectChip(cur, currency == cur) { currency = cur }
                            }
                        }
                        Text("Market Refresh Interval", style = MaterialTheme.typography.labelMedium, color = tc.textSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 3, 5, 10).forEach { sec ->
                                SelectChip(if (sec == 1) "1s Live" else "${sec}s", refresh == sec) { refresh = sec }
                            }
                        }
                        ToggleLine("Haptic Feedback", haptics) { haptics = it }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        onUpdateGeneral(currency, refresh, haptics)
                        activeDialog = MenuDialog.NONE
                    }) { Text("Save", color = tc.cyan) }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MenuDialog.NONE }) { Text("Close", color = tc.textSecondary) }
                }
            )
        }
        MenuDialog.CHART_PREFS -> {
            AlertDialog(
                onDismissRequest = { activeDialog = MenuDialog.NONE },
                containerColor = tc.surface,
                title = { Text("Chart Preferences", color = tc.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Default Timeframe", style = MaterialTheme.typography.labelMedium, color = tc.textSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(Timeframe.M5, Timeframe.M15, Timeframe.H1, Timeframe.H4, Timeframe.D1).forEach { tf ->
                                SelectChip(tf.label, preferences.defaultTimeframe == tf) {
                                    onUpdateDefaultTimeframe(tf)
                                }
                            }
                        }
                        ToggleLine("Gridlines", preferences.chartSettings.showGridlines) { v ->
                            onUpdateChartSettings { it.copy(showGridlines = v) }
                        }
                        ToggleLine("Candle Countdown", preferences.chartSettings.showCountdown) { v ->
                            onUpdateChartSettings { it.copy(showCountdown = v) }
                        }
                        ToggleLine("OHLC HUD", preferences.chartSettings.showOhlcHud) { v ->
                            onUpdateChartSettings { it.copy(showOhlcHud = v) }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = MenuDialog.NONE }) { Text("Done", color = tc.cyan) }
                }
            )
        }
        MenuDialog.AI_PREFS -> {
            var model by remember { mutableStateOf(preferences.defaultModel) }
            var disclaimer by remember { mutableStateOf(preferences.showEducationalDisclaimer) }
            var autoPlot by remember { mutableStateOf(preferences.autoPlotAiSetup) }
            AlertDialog(
                onDismissRequest = { activeDialog = MenuDialog.NONE },
                containerColor = tc.surface,
                title = { Text("Quant AI Preferences", color = tc.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Default AI Model", style = MaterialTheme.typography.labelMedium, color = tc.textSecondary)
                        QuantModelOption.entries.forEach { opt ->
                            SelectChip(opt.displayName, model == opt) { model = opt }
                        }
                        ToggleLine("Show Educational Disclaimer", disclaimer) { disclaimer = it }
                        ToggleLine("Auto-Plot Trade Setups", autoPlot) { autoPlot = it }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        onUpdateAiPrefs(model, disclaimer, autoPlot)
                        activeDialog = MenuDialog.NONE
                    }) { Text("Save", color = tc.cyan) }
                },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MenuDialog.NONE }) { Text("Cancel", color = tc.textSecondary) }
                }
            )
        }
        MenuDialog.NOTIFICATIONS -> {
            var enabled by remember { mutableStateOf(preferences.notificationsEnabled) }
            var sound by remember { mutableStateOf(preferences.alertSoundEnabled) }
            AlertDialog(
                onDismissRequest = { activeDialog = MenuDialog.NONE },
                containerColor = tc.surface,
                title = { Text("Notification Settings", color = tc.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ToggleLine("Push Notifications", enabled) { enabled = it }
                        ToggleLine("Alert Sound & Vibration", sound) { sound = it }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        onUpdateNotifications(enabled, sound)
                        activeDialog = MenuDialog.NONE
                    }) { Text("Save", color = tc.cyan) }
                }
            )
        }
        MenuDialog.THEME -> {
            AlertDialog(
                onDismissRequest = { activeDialog = MenuDialog.NONE },
                containerColor = tc.surface,
                title = { Text("Theme Settings", color = tc.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeVariant.entries.forEach { variant ->
                            val selected = preferences.themeVariant == variant
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) tc.cyan.copy(alpha = 0.16f) else tc.card)
                                    .border(1.dp, if (selected) tc.cyan else tc.border, RoundedCornerShape(10.dp))
                                    .clickable {
                                        onUpdateTheme(variant)
                                        activeDialog = MenuDialog.NONE
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(variant.label, style = MaterialTheme.typography.titleSmall, color = if (selected) tc.cyan else tc.textPrimary)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = MenuDialog.NONE }) { Text("Close", color = tc.cyan) }
                }
            )
        }
        MenuDialog.SUBSCRIPTION -> {
            AlertDialog(
                onDismissRequest = { activeDialog = MenuDialog.NONE },
                containerColor = tc.surface,
                title = { Text("Subscription Information", color = tc.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Active Plan: ${preferences.subscriptionTier}", style = MaterialTheme.typography.titleSmall, color = tc.cyan)
                        Text("Includes all 7 institutional markets, multi-timeframe SMC overlays (BOS, CHoCH, FVG, BSL/SSL, Order Blocks, Premium/Discount), drawing tools, and Quant AI chart analysis.", style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = MenuDialog.NONE }) { Text("OK", color = tc.cyan) }
                }
            )
        }
        MenuDialog.HELP -> {
            AlertDialog(
                onDismissRequest = { activeDialog = MenuDialog.NONE },
                containerColor = tc.surface,
                title = { Text("Smart Money Concepts Guide", color = tc.textPrimary) },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        Text("BOS: Break of Structure confirming trend continuation.", style = MaterialTheme.typography.bodySmall, color = tc.textPrimary)
                        Text("CHoCH: Change of Character signaling a potential trend shift.", style = MaterialTheme.typography.bodySmall, color = tc.textPrimary)
                        Text("FVG: Fair Value Gap (3-candle price imbalance).", style = MaterialTheme.typography.bodySmall, color = tc.textPrimary)
                        Text("BSL / SSL: Buyside & Sellside Liquidity pools above highs / below lows.", style = MaterialTheme.typography.bodySmall, color = tc.textPrimary)
                        Text("OB: Order Block — last opposing candle before impulsive displacement.", style = MaterialTheme.typography.bodySmall, color = tc.textPrimary)
                        Text("Premium / Discount: Upper/lower 50% of the dealing range.", style = MaterialTheme.typography.bodySmall, color = tc.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text("Educational tool only. Always verify real market risk before trading.", style = MaterialTheme.typography.labelSmall, color = tc.amber)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = MenuDialog.NONE }) { Text("Got It", color = tc.cyan) }
                }
            )
        }
        MenuDialog.NONE -> Unit
    }
}

@Composable
private fun MenuRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val tc = LocalTradingColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tc.card)
            .border(1.dp, tc.border, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tc.cyan.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = tc.cyan, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = tc.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = tc.textMuted)
    }
}

@Composable
private fun SelectChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val tc = LocalTradingColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) tc.cyan.copy(alpha = 0.2f) else tc.card)
            .border(1.dp, if (selected) tc.cyan else tc.border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) tc.cyan else tc.textSecondary)
    }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val tc = LocalTradingColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = tc.textPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = tc.bgDeep, checkedTrackColor = tc.cyan)
        )
    }
}
