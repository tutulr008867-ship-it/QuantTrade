package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.InstrumentCategory
import com.example.domain.model.MarketQuote
import com.example.domain.model.PriceFormatter
import com.example.ui.components.LiveStatusPill
import com.example.ui.components.SparklineChart
import com.example.ui.theme.LocalTradingColors

@Composable
fun WatchlistScreen(
    watchlistSymbols: List<String>,
    quotes: Map<String, MarketQuote>,
    isLoading: Boolean,
    onOpenChart: (String) -> Unit,
    onAddSymbol: (String) -> Unit,
    onRemoveSymbol: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTradingColors.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(InstrumentCategory.ALL) }
    var showAddSheet by remember { mutableStateOf(false) }

    val filteredInstruments = remember(watchlistSymbols, searchQuery, selectedCategory) {
        watchlistSymbols.map { InstrumentCatalog.find(it) }.filter { inst ->
            val matchesSearch = searchQuery.isBlank() ||
                inst.symbol.contains(searchQuery, ignoreCase = true) ||
                inst.name.contains(searchQuery, ignoreCase = true)
            val matchesCat = selectedCategory == InstrumentCategory.ALL || inst.category == selectedCategory
            matchesSearch && matchesCat
        }
    }

    val anyLive = quotes.values.any { it.isLive }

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Watchlist", style = MaterialTheme.typography.headlineSmall, color = tc.textPrimary)
                    Spacer(Modifier.width(8.dp))
                    LiveStatusPill(isLive = anyLive, sourceLabel = if (anyLive) "Live Feed" else "Demo Mode")
                }
                Text("Tap a market to open its chart", style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("watchlist_add_button")
                    .clip(RoundedCornerShape(10.dp))
                    .background(tc.cyan.copy(alpha = 0.16f))
                    .border(1.dp, tc.cyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable { showAddSheet = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Add, contentDescription = "Add market", tint = tc.cyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", style = MaterialTheme.typography.labelLarge, color = tc.cyan)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search symbol or name...", color = tc.textMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = tc.textSecondary) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search", tint = tc.textSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = tc.card,
                unfocusedContainerColor = tc.card,
                focusedBorderColor = tc.cyan,
                unfocusedBorderColor = tc.border,
                focusedTextColor = tc.textPrimary,
                unfocusedTextColor = tc.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("watchlist_search_input")
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InstrumentCategory.entries.forEach { cat ->
                val selected = cat == selectedCategory
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) tc.cyan.copy(alpha = 0.18f) else tc.card)
                        .border(1.dp, if (selected) tc.cyan else tc.border, RoundedCornerShape(8.dp))
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        cat.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) tc.cyan else tc.textSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 18.dp)
        ) {
            items(filteredInstruments, key = { it.symbol }) { inst ->
                val quote = quotes[inst.symbol]
                val price = quote?.price ?: inst.referencePrice
                val change = quote?.change ?: 0.0
                val changePct = quote?.changePercent ?: 0.0
                val isPos = change >= 0.0

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("watchlist_item_${inst.symbol}")
                        .clip(RoundedCornerShape(14.dp))
                        .background(tc.card)
                        .border(1.dp, tc.border, RoundedCornerShape(14.dp))
                        .clickable { onOpenChart(inst.symbol) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1.25f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                inst.symbol,
                                style = MaterialTheme.typography.titleMedium,
                                color = tc.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                inst.category.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = tc.turquoise,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(tc.turquoise.copy(alpha = 0.14f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(inst.name, style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                        if (quote != null && !quote.isLive) {
                            Text("Demo Feed", style = MaterialTheme.typography.labelSmall, color = tc.amber)
                        }
                    }

                    SparklineChart(
                        values = quote?.sparkline ?: listOf(price * 0.998, price * 0.999, price),
                        isBullish = isPos,
                        modifier = Modifier
                            .width(60.dp)
                            .height(28.dp)
                    )

                    Spacer(Modifier.width(10.dp))

                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(0.95f)) {
                        Text(
                            PriceFormatter.formatPrice(price, inst.decimals),
                            style = MaterialTheme.typography.labelLarge,
                            color = tc.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background((if (isPos) tc.bullGreen else tc.bearRed).copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "${PriceFormatter.formatSignedChange(change, inst.decimals)} (${PriceFormatter.formatPercent(changePct)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPos) tc.bullGreen else tc.bearRed
                            )
                        }
                    }

                    IconButton(
                        onClick = { onRemoveSymbol(inst.symbol) },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("remove_watchlist_${inst.symbol}")
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Remove ${inst.symbol}",
                            tint = tc.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddWatchlistSymbolSheet(
            existingSymbols = watchlistSymbols,
            onAdd = { sym ->
                onAddSymbol(sym)
                showAddSheet = false
            },
            onDismiss = { showAddSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddWatchlistSymbolSheet(
    existingSymbols: List<String>,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTradingColors.current
    val available = InstrumentCatalog.allInstruments.filter { it.symbol !in existingSymbols }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tc.surface,
        contentColor = tc.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("Add Instrument", style = MaterialTheme.typography.titleLarge, color = tc.textPrimary)
            Text("Select a symbol to add to your watchlist", style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
            Spacer(Modifier.height(14.dp))
            if (available.isEmpty()) {
                Text("All catalog symbols are already in your watchlist.", style = MaterialTheme.typography.bodyMedium, color = tc.textSecondary)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(available, key = { it.symbol }) { inst ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tc.card)
                                .border(1.dp, tc.border, RoundedCornerShape(12.dp))
                                .clickable { onAdd(inst.symbol) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(inst.symbol, style = MaterialTheme.typography.titleMedium, color = tc.textPrimary)
                                Text(inst.name, style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                            }
                            Icon(Icons.Default.Add, contentDescription = "Add ${inst.symbol}", tint = tc.cyan)
                        }
                    }
                }
            }
        }
    }
}
