package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.PriceAlertEntity
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.MarketQuote
import com.example.domain.model.PriceFormatter
import com.example.domain.model.Timeframe
import com.example.ui.theme.LocalTradingColors

@Composable
fun AlertsScreen(
    alerts: List<PriceAlertEntity>,
    quotes: Map<String, MarketQuote>,
    activeSymbol: String,
    onSaveAlert: (
        existingId: Long,
        symbol: String,
        timeframeLabel: String,
        alertType: String,
        condition: String,
        bias: String,
        targetPrice: Double,
        note: String
    ) -> Unit,
    onToggleAlert: (PriceAlertEntity) -> Unit,
    onDeleteAlert: (Long) -> Unit,
    onTestTrigger: (PriceAlertEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTradingColors.current
    val context = LocalContext.current

    var hasNotifPerm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
    }

    var editingAlert by remember { mutableStateOf<PriceAlertEntity?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var filterTab by remember { mutableStateOf("ALL") } // ALL, ACTIVE, TRIGGERED

    val filtered = remember(alerts, filterTab) {
        when (filterTab) {
            "ACTIVE" -> alerts.filter { !it.isTriggered && it.isEnabled }
            "TRIGGERED" -> alerts.filter { it.isTriggered }
            else -> alerts
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tc.bgDeep)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Alerts", style = MaterialTheme.typography.headlineSmall, color = tc.textPrimary)
                Text("Price levels & SMC indicator triggers", style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("alerts_create_button")
                    .clip(RoundedCornerShape(10.dp))
                    .background(tc.cyan.copy(alpha = 0.16f))
                    .border(1.dp, tc.cyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable {
                        editingAlert = null
                        showCreateSheet = true
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Add, contentDescription = "Create alert", tint = tc.cyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Alert", style = MaterialTheme.typography.labelLarge, color = tc.cyan)
                }
            }
        }

        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tc.amber.copy(alpha = 0.14f))
                    .border(1.dp, tc.amber.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .clickable { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.NotificationsOff, contentDescription = null, tint = tc.amber)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enable Push Notifications", style = MaterialTheme.typography.titleSmall, color = tc.textPrimary)
                    Text("Tap to allow alert notifications when targets hit.", style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                }
                Text("Allow", style = MaterialTheme.typography.labelLarge, color = tc.amber)
            }
        }

        Spacer(Modifier.height(12.dp))

        // Filter Chips
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ALL" to "All (${alerts.size})", "ACTIVE" to "Active", "TRIGGERED" to "Triggered").forEach { (key, label) ->
                val selected = filterTab == key
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) tc.cyan.copy(alpha = 0.18f) else tc.card)
                        .border(1.dp, if (selected) tc.cyan else tc.border, RoundedCornerShape(8.dp))
                        .clickable { filterTab = key }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) tc.cyan else tc.textSecondary)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = tc.cyan.copy(alpha = 0.5f), modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(10.dp))
                Text("No Alerts Configured", style = MaterialTheme.typography.titleMedium, color = tc.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Create price level or SMC BOS/FVG alerts to receive instant notifications.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.textSecondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(filtered, key = { it.id }) { alert ->
                    val inst = InstrumentCatalog.find(alert.symbol)
                    val isBull = alert.bias == "BULLISH"
                    val biasColor = if (isBull) tc.bullGreen else tc.bearRed

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alert_card_${alert.id}")
                            .clip(RoundedCornerShape(14.dp))
                            .background(tc.card)
                            .border(1.dp, if (alert.isTriggered) tc.amber.copy(alpha = 0.6f) else tc.border, RoundedCornerShape(14.dp))
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(alert.symbol, style = MaterialTheme.typography.titleMedium, color = tc.textPrimary, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(6.dp))
                            Text(alert.timeframeLabel, style = MaterialTheme.typography.labelSmall, color = tc.cyan)
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(biasColor.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(alert.bias, style = MaterialTheme.typography.labelSmall, color = biasColor)
                            }
                            if (alert.isTriggered) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(tc.amber.copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("TRIGGERED", style = MaterialTheme.typography.labelSmall, color = tc.amber)
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            Switch(
                                checked = alert.isEnabled,
                                onCheckedChange = { onToggleAlert(alert) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = tc.bgDeep,
                                    checkedTrackColor = tc.cyan,
                                    uncheckedTrackColor = tc.cardElevated
                                )
                            )
                        }

                        Spacer(Modifier.height(4.dp))
                        val desc = if (alert.alertType == "PRICE") {
                            "Price ${alert.condition} ${PriceFormatter.formatPrice(alert.targetPrice, inst.decimals)}"
                        } else {
                            "Indicator Signal: ${alert.condition}"
                        }
                        Text(desc, style = MaterialTheme.typography.labelLarge, color = tc.textPrimary)
                        if (alert.note.isNotBlank()) {
                            Text(alert.note, style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { onTestTrigger(alert) }) {
                                Text("Test Push", style = MaterialTheme.typography.labelMedium, color = tc.turquoise)
                            }
                            IconButton(
                                onClick = {
                                    editingAlert = alert
                                    showCreateSheet = true
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit alert", tint = tc.textSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onDeleteAlert(alert.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete alert", tint = tc.bearRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        AlertEditorSheet(
            initial = editingAlert,
            defaultSymbol = activeSymbol,
            quotes = quotes,
            onSave = { id, sym, tf, type, cond, bias, price, note ->
                onSaveAlert(id, sym, tf, type, cond, bias, price, note)
                showCreateSheet = false
            },
            onDismiss = { showCreateSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertEditorSheet(
    initial: PriceAlertEntity?,
    defaultSymbol: String,
    quotes: Map<String, MarketQuote>,
    onSave: (Long, String, String, String, String, String, Double, String) -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTradingColors.current
    var symbol by remember { mutableStateOf(initial?.symbol ?: defaultSymbol) }
    var timeframe by remember { mutableStateOf(initial?.timeframeLabel ?: Timeframe.M15.label) }
    var alertType by remember { mutableStateOf(initial?.alertType ?: "PRICE") }
    var condition by remember { mutableStateOf(initial?.condition ?: "ABOVE") }
    var bias by remember { mutableStateOf(initial?.bias ?: "BULLISH") }
    val inst = InstrumentCatalog.find(symbol)
    val defaultPrice = initial?.targetPrice ?: quotes[symbol]?.price ?: inst.referencePrice
    var priceText by remember(symbol) {
        mutableStateOf(PriceFormatter.formatCompactPrice(defaultPrice, inst.decimals))
    }
    var note by remember { mutableStateOf(initial?.note ?: "") }

    val priceConditions = listOf("ABOVE", "BELOW", "CROSSES")
    val indicatorConditions = listOf("BOS", "CHOCH", "BULL_FVG", "BEAR_FVG", "RSI_OB", "RSI_OS")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tc.surface,
        contentColor = tc.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                if (initial == null) "Create Alert" else "Edit Alert",
                style = MaterialTheme.typography.titleLarge,
                color = tc.textPrimary
            )
            Spacer(Modifier.height(12.dp))

            Text("Instrument", style = MaterialTheme.typography.labelMedium, color = tc.textSecondary)
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                InstrumentCatalog.coreInstruments.forEach { item ->
                    val sel = item.symbol == symbol
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) tc.cyan.copy(alpha = 0.2f) else tc.card)
                            .border(1.dp, if (sel) tc.cyan else tc.border, RoundedCornerShape(8.dp))
                            .clickable { symbol = item.symbol }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(item.symbol, style = MaterialTheme.typography.labelMedium, color = if (sel) tc.cyan else tc.textSecondary)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Alert Type", style = MaterialTheme.typography.labelMedium, color = tc.textSecondary)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("PRICE" to "Price Level", "INDICATOR" to "Indicator / SMC").forEach { (k, label) ->
                    val sel = alertType == k
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) tc.cyan.copy(alpha = 0.2f) else tc.card)
                            .border(1.dp, if (sel) tc.cyan else tc.border, RoundedCornerShape(10.dp))
                            .clickable {
                                alertType = k
                                condition = if (k == "PRICE") "ABOVE" else "BOS"
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLarge, color = if (sel) tc.cyan else tc.textSecondary)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Bias", style = MaterialTheme.typography.labelMedium, color = tc.textSecondary)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("BULLISH" to tc.bullGreen, "BEARISH" to tc.bearRed).forEach { (b, col) ->
                    val sel = bias == b
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) col.copy(alpha = 0.2f) else tc.card)
                            .border(1.dp, if (sel) col else tc.border, RoundedCornerShape(10.dp))
                            .clickable { bias = b }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(b, style = MaterialTheme.typography.labelLarge, color = if (sel) col else tc.textSecondary)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Condition", style = MaterialTheme.typography.labelMedium, color = tc.textSecondary)
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val options = if (alertType == "PRICE") priceConditions else indicatorConditions
                options.forEach { cond ->
                    val sel = condition == cond
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) tc.cyan.copy(alpha = 0.2f) else tc.card)
                            .border(1.dp, if (sel) tc.cyan else tc.border, RoundedCornerShape(8.dp))
                            .clickable { condition = cond }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(cond, style = MaterialTheme.typography.labelMedium, color = if (sel) tc.cyan else tc.textSecondary)
                    }
                }
            }

            if (alertType == "PRICE") {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Target Price") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = tc.cyan,
                        unfocusedBorderColor = tc.border,
                        focusedTextColor = tc.textPrimary,
                        unfocusedTextColor = tc.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tc.cyan,
                    unfocusedBorderColor = tc.border,
                    focusedTextColor = tc.textPrimary,
                    unfocusedTextColor = tc.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    val parsed = priceText.toDoubleOrNull() ?: defaultPrice
                    onSave(initial?.id ?: 0L, symbol, timeframe, alertType, condition, bias, parsed, note)
                },
                colors = ButtonDefaults.buttonColors(containerColor = tc.cyan, contentColor = tc.bgDeep),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("alert_save_button")
            ) {
                Text("Save Alert", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}
