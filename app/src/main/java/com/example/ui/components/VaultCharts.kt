package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.ui.theme.ChartOtherSlice
import com.example.ui.theme.ChartSlicePalette
import kotlin.math.atan2
import kotlin.math.roundToLong
import kotlin.math.sqrt

data class DonutSliceItem(
  val name: String,
  val valuePaise: Long,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackerDonutChart(
  items: List<DonutSliceItem>,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
) {
  val sorted = remember(items) {
    items.filter { it.valuePaise > 0L }.sortedByDescending { it.valuePaise }
  }
  val total = sorted.sumOf { it.valuePaise }
  if (total <= 0L) {
    Text(
      text = "Nothing to show yet.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }

  val slices = remember(sorted) {
    if (sorted.size > 6) {
      val top5 = sorted.take(5).mapIndexed { idx, item ->
        Triple(item.name, item.valuePaise, ChartSlicePalette[idx % ChartSlicePalette.size])
      }
      val otherSum = sorted.drop(5).sumOf { it.valuePaise }
      top5 + Triple("Other (${sorted.size - 5})", otherSum, ChartOtherSlice)
    } else {
      sorted.mapIndexed { idx, item ->
        Triple(item.name, item.valuePaise, ChartSlicePalette[idx % ChartSlicePalette.size])
      }
    }
  }

  var tappedInfo by remember(slices) { mutableStateOf<String?>(null) }

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(124.dp)
          .pointerInput(slices, total) {
            detectTapGestures { offset ->
              val cx = size.width / 2f
              val cy = size.height / 2f
              val dx = offset.x - cx
              val dy = offset.y - cy
              val dist = sqrt(dx * dx + dy * dy)
              if (dist < size.width * 0.18f || dist > size.width * 0.5f) {
                tappedInfo = null
                return@detectTapGestures
              }
              var angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0
              if (angleDeg < 0) angleDeg += 360.0
              var acc = 0.0
              for ((name, value, _) in slices) {
                val sweep = (value.toDouble() / total.toDouble()) * 360.0
                if (angleDeg in acc..(acc + sweep)) {
                  val pct = ((value * 100.0) / total).roundToLong()
                  tappedInfo = "$name: ${CurrencyFormatter.formatPaise(value, currency)} ($pct%)"
                  break
                }
                acc += sweep
              }
            }
          },
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.size(116.dp)) {
          val strokeWidth = 22.dp.toPx()
          val inset = strokeWidth / 2f
          val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
          var startAngle = -90f
          val gap = if (slices.size > 1) 2.5f else 0f
          slices.forEach { (_, value, color) ->
            val sweep = (value.toFloat() / total.toFloat()) * 360f
            drawArc(
              color = color,
              startAngle = startAngle,
              sweepAngle = (sweep - gap).coerceAtLeast(1f),
              useCenter = false,
              topLeft = Offset(inset, inset),
              size = arcSize,
              style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
            )
            startAngle += sweep
          }
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        slices.forEach { (name, value, color) ->
          val pct = ((value * 100.0) / total).roundToLong()
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = name,
              style = MaterialTheme.typography.bodySmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = CurrencyFormatter.formatPaise(value, currency),
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = "$pct%",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    if (tappedInfo != null) {
      Spacer(Modifier.height(6.dp))
      Text(
        text = tappedInfo!!,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

data class BarSeries(
  val name: String,
  val color: Color,
  val valuesPaise: List<Long>,
)

@Composable
fun TrackerGroupedBarChart(
  labels: List<String>,
  series: List<BarSeries>,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
) {
  val maxVal = remember(series) {
    series.flatMap { it.valuesPaise }.maxOrNull()?.coerceAtLeast(1L) ?: 1L
  }
  val lineColor = MaterialTheme.colorScheme.outline

  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = "max ${CurrencyFormatter.formatCompactPaise(maxVal, currency)}",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(4.dp))
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(140.dp),
    ) {
      val slotCount = labels.size.coerceAtLeast(1)
      val slotWidth = size.width / slotCount
      val baseLineY = size.height - 10.dp.toPx()
      val chartHeight = baseLineY - 8.dp.toPx()
      val barWidth = minOf(12.dp.toPx(), ((slotWidth - 10.dp.toPx()) / series.size.coerceAtLeast(1)))
      val gap = 2.dp.toPx()

      drawLine(
        color = lineColor,
        start = Offset(0f, baseLineY),
        end = Offset(size.width, baseLineY),
        strokeWidth = 1.dp.toPx(),
      )

      labels.indices.forEach { idx ->
        val groupWidth = series.size * barWidth + (series.size - 1).coerceAtLeast(0) * gap
        val startX = idx * slotWidth + (slotWidth - groupWidth) / 2f
        series.forEachIndexed { sIdx, s ->
          val value = s.valuesPaise.getOrElse(idx) { 0L }
          if (value > 0L) {
            val h = (value.toFloat() / maxVal.toFloat()) * chartHeight
            val x = startX + sIdx * (barWidth + gap)
            drawRoundRect(
              color = s.color,
              topLeft = Offset(x, baseLineY - h),
              size = Size(barWidth, h),
              cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceAround,
    ) {
      labels.forEach { label ->
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      series.forEach { s ->
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(10.dp)
              .clip(RoundedCornerShape(3.dp))
              .background(s.color),
          )
          Spacer(Modifier.width(5.dp))
          Text(s.name, style = MaterialTheme.typography.bodySmall)
        }
      }
    }
  }
}

@Composable
fun TrackerNetWorthLineChart(
  labels: List<String>,
  valuesPaise: List<Long>,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
) {
  if (valuesPaise.isEmpty()) return
  val maxVal = maxOf(0L, valuesPaise.maxOrNull() ?: 0L)
  val minVal = minOf(0L, valuesPaise.minOrNull() ?: 0L)
  val span = (maxVal - minVal).coerceAtLeast(1L)
  val lineColor = MaterialTheme.colorScheme.outline
  val strokeColor = ChartSlicePalette[0]
  val cardColor = MaterialTheme.colorScheme.surface

  Column(modifier = modifier.fillMaxWidth()) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Text(
        text = CurrencyFormatter.formatCompactPaise(valuesPaise.last(), currency),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp),
      )
      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(130.dp)
          .padding(top = 12.dp, bottom = 4.dp),
      ) {
        val padX = 18.dp.toPx()
        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
        val usableH = (size.height - 20.dp.toPx()).coerceAtLeast(1f)
        fun xAt(i: Int): Float = padX + i * usableW / (labels.size - 1).coerceAtLeast(1)
        fun yAt(v: Long): Float = 10.dp.toPx() + ((maxVal - v).toFloat() / span.toFloat()) * usableH

        val zeroY = yAt(0L)
        drawLine(
          color = lineColor,
          start = Offset(0f, zeroY),
          end = Offset(size.width, zeroY),
          strokeWidth = 1.dp.toPx(),
        )

        val path = Path()
        valuesPaise.forEachIndexed { idx, v ->
          val pt = Offset(xAt(idx), yAt(v))
          if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        drawPath(path = path, color = strokeColor, style = Stroke(width = 2.5.dp.toPx()))

        valuesPaise.forEachIndexed { idx, v ->
          val pt = Offset(xAt(idx), yAt(v))
          drawCircle(color = cardColor, radius = 6.dp.toPx(), center = pt)
          drawCircle(color = strokeColor, radius = 4.dp.toPx(), center = pt)
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      labels.forEach { label ->
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
