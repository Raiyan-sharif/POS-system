package com.supperpos.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.usecase.ChartPoint

@Composable
internal fun SalesTrendChartCard(
    points: List<ChartPoint>,
    selectedDays: Int,
    moneyConfig: MoneyFormatConfig,
    onSelectDays: (Int) -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val peakMinor = points.maxOfOrNull { it.amountMinor }?.coerceAtLeast(1L) ?: 1L
    val totalMinor = points.sumOf { it.amountMinor }

    Card(modifier = Modifier.fillMaxWidth().testTag("dashboard_trend_card")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.dashboard_sales_trend), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedDays == 7,
                        onClick = { onSelectDays(7) },
                        label = { Text("7D") },
                        modifier = Modifier.testTag("chip_trend_7d")
                    )
                    FilterChip(
                        selected = selectedDays == 30,
                        onClick = { onSelectDays(30) },
                        label = { Text("30D") },
                        modifier = Modifier.testTag("chip_trend_30d")
                    )
                }
            }
            Text(
                stringResource(
                    R.string.dashboard_trend_total,
                    selectedDays,
                    MoneyFormatter.format(Money(totalMinor), moneyConfig)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            BarCanvasChart(points = points, maxMinor = peakMinor, barColor = primaryColor)
            if (points.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(points.first().label, style = MaterialTheme.typography.labelSmall)
                    Text(points.last().label, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
internal fun BreakdownBarCard(
    title: String,
    points: List<ChartPoint>,
    moneyConfig: MoneyFormatConfig,
    emptyText: String,
    modifier: Modifier = Modifier
) {
    val maxVal = points.maxOfOrNull { it.amountMinor }?.coerceAtLeast(1L) ?: 1L
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (points.isEmpty()) {
                Text(
                    emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                points.forEach { pt ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(pt.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(
                                MoneyFormatter.format(Money(pt.amountMinor), moneyConfig),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (pt.amountMinor.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BarCanvasChart(points: List<ChartPoint>, maxMinor: Long, barColor: Color) {
    Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
        if (points.isEmpty()) return@Canvas
        val slotWidth = size.width / points.size.toFloat()
        val barWidth = (slotWidth * 0.62f).coerceAtLeast(2f)
        val xOffset = (slotWidth - barWidth) / 2f
        points.forEachIndexed { idx, pt ->
            val ratio = (pt.amountMinor.toFloat() / maxMinor.toFloat()).coerceIn(0f, 1f)
            val barH = (size.height * ratio).coerceAtLeast(if (pt.amountMinor > 0L) 4f else 1f)
            drawRect(
                color = if (pt.amountMinor > 0L) barColor else barColor.copy(alpha = 0.2f),
                topLeft = Offset(x = idx * slotWidth + xOffset, y = size.height - barH),
                size = Size(width = barWidth, height = barH)
            )
        }
    }
}
