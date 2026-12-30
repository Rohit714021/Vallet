package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CategoryType
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.BreakdownTimePoint
import com.example.domain.BudgetSpendingTrendPoint
import com.example.domain.BudgetVsActualSummary
import com.example.domain.WantNeedTypeRow
import com.example.ui.theme.ChartOtherSlice
import com.example.ui.theme.ChartSlicePalette
import com.example.ui.theme.CoolSapphire
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.InvestmentYellow
import com.example.ui.theme.LoanBlue
import com.example.ui.theme.WarmAmber
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

data class DonutSliceItem(
  val name: String,
  val valuePaise: Long,
  val color: Color? = null,
)

@Composable
fun TrackerDonutChart(
  items: List<DonutSliceItem>,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
  centerLabel: String = "Total",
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
        Triple(item.name, item.valuePaise, item.color ?: ChartSlicePalette[idx % ChartSlicePalette.size])
      }
      val otherSum = sorted.drop(5).sumOf { it.valuePaise }
      top5 + Triple("Other (${sorted.size - 5})", otherSum, ChartOtherSlice)
    } else {
      sorted.mapIndexed { idx, item ->
        Triple(item.name, item.valuePaise, item.color ?: ChartSlicePalette[idx % ChartSlicePalette.size])
      }
    }
  }

  var selectedIndex by remember(slices) { mutableStateOf<Int?>(null) }
  var animateIn by remember(slices) { mutableStateOf(false) }
  LaunchedEffect(slices) {
    animateIn = true
  }
  val sweepProgress by animateFloatAsState(
    targetValue = if (animateIn) 1f else 0f,
    animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
    label = "donut_sweep",
  )

  val activeSlice = selectedIndex?.let { slices.getOrNull(it) }

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(134.dp)
          .pointerInput(slices, total) {
            detectTapGestures { offset ->
              val cx = size.width / 2f
              val cy = size.height / 2f
              val dx = offset.x - cx
              val dy = offset.y - cy
              val dist = sqrt(dx * dx + dy * dy)
              if (dist < size.width * 0.22f || dist > size.width * 0.5f) {
                selectedIndex = null
                return@detectTapGestures
              }
              var angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0
              if (angleDeg < 0) angleDeg += 360.0
              var acc = 0.0
              slices.forEachIndexed { idx, (_, value, _) ->
                val sweep = (value.toDouble() / total.toDouble()) * 360.0
                if (angleDeg in acc..(acc + sweep)) {
                  selectedIndex = if (selectedIndex == idx) null else idx
                  return@detectTapGestures
                }
                acc += sweep
              }
            }
          },
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.size(124.dp)) {
          val baseStroke = 20.dp.toPx()
          val activeStroke = 25.dp.toPx()
          var startAngle = -90f
          val gap = if (slices.size > 1) 2.5f else 0f
          slices.forEachIndexed { idx, (_, value, color) ->
            val isSelected = selectedIndex == idx
            val dimmed = selectedIndex != null && !isSelected
            val strokeWidth = if (isSelected) activeStroke else baseStroke
            val inset = activeStroke / 2f
            val arcSize = Size(size.width - activeStroke, size.height - activeStroke)
            val rawSweep = (value.toFloat() / total.toFloat()) * 360f * sweepProgress
            drawArc(
              color = if (dimmed) color.copy(alpha = 0.35f) else color,
              startAngle = startAngle,
              sweepAngle = (rawSweep - gap).coerceAtLeast(1f),
              useCenter = false,
              topLeft = Offset(inset, inset),
              size = arcSize,
              style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
            )
            startAngle += (value.toFloat() / total.toFloat()) * 360f
          }
        }

        Column(
          modifier = Modifier.width(72.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          if (activeSlice != null) {
            Text(
              text = CurrencyFormatter.formatPercent(activeSlice.second, total),
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = activeSlice.third,
            )
            Text(
              text = activeSlice.first,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
            )
          } else {
            Text(
              text = centerLabel,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
            Text(
              text = CurrencyFormatter.formatCompactPaise(total, currency),
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
            )
          }
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        slices.forEachIndexed { idx, (name, value, color) ->
          val pctStr = CurrencyFormatter.formatPercent(value, total)
          val isSelected = selectedIndex == idx
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(6.dp))
              .background(
                if (isSelected) color.copy(alpha = 0.14f) else Color.Transparent,
              )
              .clickable { selectedIndex = if (isSelected) null else idx }
              .padding(horizontal = 4.dp, vertical = 3.dp),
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
              style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
              ),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = CurrencyFormatter.formatPaise(value, currency),
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = pctStr,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    if (activeSlice != null) {
      val pctStr = CurrencyFormatter.formatPercent(activeSlice.second, total)
      Spacer(Modifier.height(8.dp))
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, activeSlice.third.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
          ) {
            Box(
              modifier = Modifier
                .size(9.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(activeSlice.third),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = activeSlice.first,
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = "${CurrencyFormatter.formatPaise(activeSlice.second, currency)} ($pctStr)",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = activeSlice.third,
          )
        }
      }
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
  var selectedMonthIdx by remember(labels, series) { mutableStateOf<Int?>(null) }

  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = "max ${CurrencyFormatter.formatCompactPaise(maxVal, currency)} · tap a month for details",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(4.dp))
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(140.dp)
        .pointerInput(labels.size) {
          detectTapGestures { offset ->
            val count = labels.size.coerceAtLeast(1)
            val idx = ((offset.x / size.width) * count).toInt().coerceIn(0, count - 1)
            selectedMonthIdx = if (selectedMonthIdx == idx) null else idx
          }
        },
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
        val isDimmed = selectedMonthIdx != null && selectedMonthIdx != idx
        val groupWidth = series.size * barWidth + (series.size - 1).coerceAtLeast(0) * gap
        val startX = idx * slotWidth + (slotWidth - groupWidth) / 2f
        series.forEachIndexed { sIdx, s ->
          val value = s.valuesPaise.getOrElse(idx) { 0L }
          if (value > 0L) {
            val h = (value.toFloat() / maxVal.toFloat()) * chartHeight
            val x = startX + sIdx * (barWidth + gap)
            drawRoundRect(
              color = if (isDimmed) s.color.copy(alpha = 0.35f) else s.color,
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
      labels.forEachIndexed { idx, label ->
        val isSel = selectedMonthIdx == idx
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
          ),
          color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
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

    val selIdx = selectedMonthIdx
    if (selIdx != null && selIdx in labels.indices) {
      Spacer(Modifier.height(8.dp))
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        val summary = series.joinToString(" · ") { s ->
          val v = s.valuesPaise.getOrElse(selIdx) { 0L }
          "${s.name}: ${CurrencyFormatter.formatPaise(v, currency)}"
        }
        Text(
          text = "${labels[selIdx]} — $summary",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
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
  val labelTextColor = MaterialTheme.colorScheme.onSurface
  val labelStyle = MaterialTheme.typography.labelSmall.copy(
    fontSize = 10.sp,
    fontWeight = FontWeight.SemiBold,
  )
  val textMeasurer = rememberTextMeasurer()

  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val availWidth = maxWidth
    val count = valuesPaise.size.coerceAtLeast(1)
    val minColWidth = 92.dp
    val colWidth = maxOf(availWidth / count, minColWidth)
    val contentWidth = colWidth * count
    val needsScroll = contentWidth > availWidth + 1.dp
    val hScroll = rememberScrollState()

    Column(
      modifier = Modifier.fillMaxWidth(),
    ) {
      val formattedLabels = remember(valuesPaise, currency) {
        valuesPaise.map { CurrencyFormatter.formatPaise(it, currency, forceDecimals = true) }
      }

      val scrollModifier = if (needsScroll) {
        Modifier.fillMaxWidth().horizontalScroll(hScroll)
      } else {
        Modifier.fillMaxWidth()
      }

      Row(modifier = scrollModifier) {
        Column(modifier = Modifier.width(if (needsScroll) contentWidth else availWidth)) {
          Canvas(
            modifier = Modifier
              .fillMaxWidth()
              .height(166.dp),
          ) {
            val topMargin = 28.dp.toPx()
            val bottomMargin = 16.dp.toPx()
            val usableH = (size.height - topMargin - bottomMargin).coerceAtLeast(1f)
            val colPx = size.width / count.toFloat()

            fun xAt(i: Int): Float = colPx * i + colPx / 2f
            fun yAt(v: Long): Float = topMargin + ((maxVal - v).toFloat() / span.toFloat()) * usableH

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

              val amountStr = formattedLabels[idx]
              val measured = textMeasurer.measure(
                text = amountStr,
                style = labelStyle.merge(TextStyle(color = labelTextColor)),
              )
              val textW = measured.size.width.toFloat()
              val textH = measured.size.height.toFloat()
              val textX = (pt.x - textW / 2f).coerceIn(2.dp.toPx(), (size.width - textW - 2.dp.toPx()).coerceAtLeast(2.dp.toPx()))
              val aboveY = pt.y - textH - 8.dp.toPx()
              val textY = if (aboveY >= 2.dp.toPx()) aboveY else (pt.y + 8.dp.toPx()).coerceAtMost(size.height - textH - 2.dp.toPx())
              drawRoundRect(
                color = cardColor.copy(alpha = 0.88f),
                topLeft = Offset(textX - 3.dp.toPx(), textY - 1.dp.toPx()),
                size = Size(textW + 6.dp.toPx(), textH + 2.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
              )
              drawText(
                textLayoutResult = measured,
                topLeft = Offset(textX, textY),
              )
            }
          }

          Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEach { label ->
              Box(
                modifier = Modifier.width(if (needsScroll) colWidth else availWidth / count),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun TrackerSpendingTrendLineChart(
  points: List<BudgetSpendingTrendPoint>,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
) {
  if (points.isEmpty()) return

  val maxVal = remember(points) {
    points.maxOfOrNull { maxOf(it.plannedBudgetPaise, it.spentPaise) }?.coerceAtLeast(1L) ?: 1L
  }
  val hasBudget = remember(points) { points.any { it.plannedBudgetPaise > 0L } }
  val hasSpending = remember(points) { points.any { it.spentPaise > 0L } }

  var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }
  val lineColor = MaterialTheme.colorScheme.outline
  val spentColor = ExpenseRed
  val budgetColor = CoolSapphire
  val cardColor = MaterialTheme.colorScheme.surface

  val labelIndices = remember(points) {
    if (points.size <= 7) {
      points.indices.toList()
    } else {
      val step = ((points.size - 1) / 5.0).coerceAtLeast(1.0)
      val picked = (0..5).map { (it * step).roundToLong().toInt().coerceIn(0, points.lastIndex) }.distinct()
      if (picked.lastOrNull() == points.lastIndex) picked else (picked + points.lastIndex).distinct()
    }
  }

  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = if (hasSpending || hasBudget) {
        "max ${CurrencyFormatter.formatCompactPaise(maxVal, currency)} · tap any point to inspect"
      } else {
        "No spending recorded in this range yet."
      },
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(6.dp))

    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(156.dp)
        .pointerInput(points.size) {
          detectTapGestures { offset ->
            val padX = 14.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val norm = ((offset.x - padX) / usableW).coerceIn(0f, 1f)
            val idx = if (points.size <= 1) 0 else (norm * (points.size - 1)).roundToLong().toInt().coerceIn(0, points.lastIndex)
            selectedIdx = if (selectedIdx == idx) null else idx
          }
        },
    ) {
      val padX = 14.dp.toPx()
      val topPad = 10.dp.toPx()
      val bottomPad = 10.dp.toPx()
      val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
      val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

      fun xAt(i: Int): Float = if (points.size <= 1) padX + usableW / 2f else padX + i * usableW / (points.size - 1)
      fun yAt(v: Long): Float = topPad + (1f - (v.coerceAtLeast(0L).toFloat() / maxVal.toFloat())) * usableH

      // Horizontal reference lines (0%, 50%, 100%)
      val gridDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
      listOf(0L, maxVal / 2L, maxVal).forEachIndexed { idx, v ->
        val y = yAt(v)
        drawLine(
          color = lineColor.copy(alpha = if (idx == 0) 0.9f else 0.45f),
          start = Offset(padX, y),
          end = Offset(size.width - padX, y),
          strokeWidth = 1.dp.toPx(),
          pathEffect = if (idx == 0) null else gridDash,
        )
      }

      // Vertical highlight if a point is selected
      selectedIdx?.let { idx ->
        val x = xAt(idx)
        drawLine(
          color = lineColor,
          start = Offset(x, topPad),
          end = Offset(x, topPad + usableH),
          strokeWidth = 1.dp.toPx(),
        )
      }

      // Shaded area under Actual Spending curve
      if (points.size >= 2) {
        val fillPath = Path().apply {
          moveTo(xAt(0), yAt(0L))
          points.forEachIndexed { idx, p -> lineTo(xAt(idx), yAt(p.spentPaise)) }
          lineTo(xAt(points.lastIndex), yAt(0L))
          close()
        }
        drawPath(
          path = fillPath,
          brush = Brush.verticalGradient(
            colors = listOf(spentColor.copy(alpha = 0.24f), spentColor.copy(alpha = 0.02f)),
            startY = topPad,
            endY = topPad + usableH,
          ),
        )
      }

      // Planned budget dashed line
      if (hasBudget) {
        val budgetPath = Path()
        points.forEachIndexed { idx, p ->
          val pt = Offset(xAt(idx), yAt(p.plannedBudgetPaise))
          if (idx == 0) budgetPath.moveTo(pt.x, pt.y) else budgetPath.lineTo(pt.x, pt.y)
        }
        drawPath(
          path = budgetPath,
          color = budgetColor,
          style = Stroke(
            width = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
            cap = StrokeCap.Round,
          ),
        )
      }

      // Actual spending solid line
      val spentPath = Path()
      points.forEachIndexed { idx, p ->
        val pt = Offset(xAt(idx), yAt(p.spentPaise))
        if (idx == 0) spentPath.moveTo(pt.x, pt.y) else spentPath.lineTo(pt.x, pt.y)
      }
      drawPath(
        path = spentPath,
        color = spentColor,
        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
      )

      // Data point markers
      points.forEachIndexed { idx, p ->
        val isSel = selectedIdx == idx
        if (hasBudget) {
          val bPt = Offset(xAt(idx), yAt(p.plannedBudgetPaise))
          drawCircle(color = cardColor, radius = if (isSel) 5.dp.toPx() else 3.5.dp.toPx(), center = bPt)
          drawCircle(color = budgetColor, radius = if (isSel) 3.5.dp.toPx() else 2.2.dp.toPx(), center = bPt)
        }
        val sPt = Offset(xAt(idx), yAt(p.spentPaise))
        drawCircle(color = cardColor, radius = if (isSel) 6.5.dp.toPx() else 4.5.dp.toPx(), center = sPt)
        drawCircle(color = spentColor, radius = if (isSel) 4.5.dp.toPx() else 3.dp.toPx(), center = sPt)
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      labelIndices.forEach { idx ->
        val isSel = selectedIdx == idx
        Text(
          text = points[idx].label,
          style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
          ),
          color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    Row(
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(10.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(spentColor),
        )
        Spacer(Modifier.width(5.dp))
        Text("Actual spending", style = MaterialTheme.typography.bodySmall)
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(10.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(budgetColor),
        )
        Spacer(Modifier.width(5.dp))
        Text("Planned budget", style = MaterialTheme.typography.bodySmall)
      }
    }

    val sel = selectedIdx?.let { points.getOrNull(it) }
    if (sel != null) {
      val prev = selectedIdx?.let { if (it > 0) points[it - 1] else null }
      val momDelta = if (prev != null && prev.spentPaise > 0L) {
        val rawPct = ((sel.spentPaise - prev.spentPaise) * 100.0) / prev.spentPaise
        " · ${CurrencyFormatter.formatPercent(rawPct, showPlus = true)} vs ${prev.label}"
      } else ""
      val diff = sel.plannedBudgetPaise - sel.spentPaise
      val status = when {
        sel.plannedBudgetPaise <= 0L -> ""
        diff < 0L -> " · Over by ${CurrencyFormatter.formatPaise(-diff, currency)}"
        else -> " · Under by ${CurrencyFormatter.formatPaise(diff, currency)}"
      }
      Spacer(Modifier.height(8.dp))
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
          1.dp,
          if (sel.plannedBudgetPaise > 0L && sel.spentPaise > sel.plannedBudgetPaise) {
            spentColor.copy(alpha = 0.55f)
          } else {
            ElectricMint.copy(alpha = 0.4f)
          },
        ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "${sel.label} — Spent: ${CurrencyFormatter.formatPaise(sel.spentPaise, currency)} · Budget: ${CurrencyFormatter.formatPaise(sel.plannedBudgetPaise, currency)}$status$momDelta",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
      }
    }
  }
}

@Composable
fun TrackerWantNeedPercentChart(
  rows: List<com.example.domain.WantNeedTypeRow>,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
) {
  if (rows.isEmpty()) return
  val lineColor = MaterialTheme.colorScheme.outline
  val needColor = ElectricMint
  val wantColor = com.example.ui.theme.WarmAmber
  var selectedIdx by remember(rows) { mutableStateOf<Int?>(null) }

  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = "0%–100% split by Need vs Want · tap a group to inspect",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(6.dp))

    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(140.dp)
        .pointerInput(rows.size) {
          detectTapGestures { offset ->
            val count = rows.size.coerceAtLeast(1)
            val idx = ((offset.x / size.width) * count).toInt().coerceIn(0, count - 1)
            selectedIdx = if (selectedIdx == idx) null else idx
          }
        },
    ) {
      val slotCount = rows.size.coerceAtLeast(1)
      val slotWidth = size.width / slotCount
      val topPad = 8.dp.toPx()
      val baseLineY = size.height - 10.dp.toPx()
      val chartHeight = (baseLineY - topPad).coerceAtLeast(1f)
      val barWidth = minOf(18.dp.toPx(), ((slotWidth - 18.dp.toPx()) / 2f).coerceAtLeast(6.dp.toPx()))
      val gap = 4.dp.toPx()
      val gridDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)

      listOf(0f, 0.5f, 1f).forEachIndexed { idx, frac ->
        val y = baseLineY - frac * chartHeight
        drawLine(
          color = if (idx == 0) lineColor else lineColor.copy(alpha = 0.45f),
          start = Offset(0f, y),
          end = Offset(size.width, y),
          strokeWidth = 1.dp.toPx(),
          pathEffect = if (idx == 0) null else gridDash,
        )
      }

      rows.forEachIndexed { idx, row ->
        val isDimmed = selectedIdx != null && selectedIdx != idx
        val groupWidth = barWidth * 2f + gap
        val startX = idx * slotWidth + (slotWidth - groupWidth) / 2f

        val needFrac = (row.needPct / 100.0).toFloat().coerceIn(0f, 1f)
        if (needFrac > 0f) {
          val h = (needFrac * chartHeight).coerceAtLeast(3.dp.toPx())
          drawRoundRect(
            color = if (isDimmed) needColor.copy(alpha = 0.35f) else needColor,
            topLeft = Offset(startX, baseLineY - h),
            size = Size(barWidth, h),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
          )
        }

        val wantFrac = (row.wantPct / 100.0).toFloat().coerceIn(0f, 1f)
        if (wantFrac > 0f) {
          val h = (wantFrac * chartHeight).coerceAtLeast(3.dp.toPx())
          drawRoundRect(
            color = if (isDimmed) wantColor.copy(alpha = 0.35f) else wantColor,
            topLeft = Offset(startX + barWidth + gap, baseLineY - h),
            size = Size(barWidth, h),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceAround,
    ) {
      rows.forEachIndexed { idx, row ->
        val isSel = selectedIdx == idx
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = row.label,
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold,
            ),
            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${CurrencyFormatter.formatPercent(row.needPct)} / ${CurrencyFormatter.formatPercent(row.wantPct)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(needColor))
        Spacer(Modifier.width(5.dp))
        Text("Need %", style = MaterialTheme.typography.bodySmall)
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(wantColor))
        Spacer(Modifier.width(5.dp))
        Text("Want %", style = MaterialTheme.typography.bodySmall)
      }
    }

    val sel = selectedIdx?.let { rows.getOrNull(it) }
    if (sel != null) {
      Spacer(Modifier.height(8.dp))
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "${sel.label} — Need: ${CurrencyFormatter.formatPercent(sel.needPct)} (${CurrencyFormatter.formatPaise(sel.needPaise, currency)}) · Want: ${CurrencyFormatter.formatPercent(sel.wantPct)} (${CurrencyFormatter.formatPaise(sel.wantPaise, currency)})",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
      }
    }
  }
}

@Composable
fun CompactPieChart(
  items: List<DonutSliceItem>,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
  emptyLabel: String = "No data",
) {
  val slices = remember(items) {
    items.filter { it.valuePaise > 0L }.mapIndexed { idx, item ->
      Triple(item.name, item.valuePaise, item.color ?: ChartSlicePalette[idx % ChartSlicePalette.size])
    }
  }
  val total = slices.sumOf { it.second }
  if (total <= 0L) {
    Box(
      modifier = modifier.size(116.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = emptyLabel,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
    return
  }

  var selectedIdx by remember(slices) { mutableStateOf<Int?>(null) }
  var animateIn by remember(slices) { mutableStateOf(false) }
  LaunchedEffect(slices) { animateIn = true }
  val sweepProgress by animateFloatAsState(
    targetValue = if (animateIn) 1f else 0f,
    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
    label = "compact_pie_sweep",
  )

  val surfaceColor = MaterialTheme.colorScheme.surface
  val active = selectedIdx?.let { slices.getOrNull(it) }

  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Canvas(
      modifier = Modifier
        .size(116.dp)
        .pointerInput(slices, total) {
          detectTapGestures { offset ->
            val cx = size.width / 2f
            val cy = size.height / 2f
            val dx = offset.x - cx
            val dy = offset.y - cy
            val dist = sqrt(dx * dx + dy * dy)
            if (dist > size.width * 0.5f) {
              selectedIdx = null
              return@detectTapGestures
            }
            var angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0
            if (angleDeg < 0) angleDeg += 360.0
            var acc = 0.0
            slices.forEachIndexed { idx, (_, value, _) ->
              val sweep = (value.toDouble() / total.toDouble()) * 360.0
              if (angleDeg in acc..(acc + sweep)) {
                selectedIdx = if (selectedIdx == idx) null else idx
                return@detectTapGestures
              }
              acc += sweep
            }
          }
        },
    ) {
      var startAngle = -90f
      slices.forEachIndexed { idx, (_, value, color) ->
        val isSel = selectedIdx == idx
        val dimmed = selectedIdx != null && !isSel
        val rawSweep = (value.toFloat() / total.toFloat()) * 360f * sweepProgress
        drawArc(
          color = if (dimmed) color.copy(alpha = 0.35f) else color,
          startAngle = startAngle,
          sweepAngle = rawSweep.coerceAtLeast(0.5f),
          useCenter = true,
          size = size,
        )
        if (slices.size > 1) {
          drawArc(
            color = surfaceColor,
            startAngle = startAngle,
            sweepAngle = rawSweep.coerceAtLeast(0.5f),
            useCenter = true,
            size = size,
            style = Stroke(width = 1.5.dp.toPx()),
          )
        }
        startAngle += (value.toFloat() / total.toFloat()) * 360f
      }
    }

    if (active != null) {
      val pctStr = CurrencyFormatter.formatPercent(active.second, total)
      Text(
        text = "${active.first}: $pctStr",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = active.third,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
    } else {
      Text(
        text = "Total ${CurrencyFormatter.formatPaise(total, currency)}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

data class CategoryBarItem(
  val label: String,
  val actualPaise: Long,
  val targetPaise: Long,
  val color: Color,
)

@Composable
fun CategoryPieWithLegend(
  items: List<DonutSliceItem>,
  currency: VaultCurrency,
  emptyLabel: String,
  modifier: Modifier = Modifier,
) {
  val slices = remember(items) {
    items.filter { it.valuePaise > 0L }.mapIndexed { idx, item ->
      Triple(item.name, item.valuePaise, item.color ?: ChartSlicePalette[idx % ChartSlicePalette.size])
    }
  }
  val total = slices.sumOf { it.second }
  if (total <= 0L) {
    Text(
      text = emptyLabel,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    CompactPieChart(
      items = items,
      currency = currency,
      emptyLabel = emptyLabel,
    )
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      slices.take(6).forEach { (name, value, color) ->
        val pctStr = CurrencyFormatter.formatPercent(value, total)
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(9.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(color),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = "$pctStr · ${CurrencyFormatter.formatPaise(value, currency)}",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
          )
        }
      }
      if (slices.size > 6) {
        Text(
          text = "+${slices.size - 6} more categories",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
fun CategoryBreakdownBarChart(
  items: List<CategoryBarItem>,
  actualLabel: String,
  targetLabel: String,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
) {
  val visible = remember(items) { items.take(8) }
  if (visible.isEmpty()) return
  val maxPaise = remember(visible) {
    visible.maxOf { maxOf(it.actualPaise, it.targetPaise) }.coerceAtLeast(1L)
  }
  val lineColor = MaterialTheme.colorScheme.outline
  val targetColor = CoolSapphire
  var selectedIdx by remember(visible) { mutableStateOf<Int?>(null) }

  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = "Tap a category bar group to inspect amounts",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(6.dp))

    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(152.dp)
        .pointerInput(visible.size) {
          detectTapGestures { offset ->
            val count = visible.size.coerceAtLeast(1)
            val idx = ((offset.x / size.width) * count).toInt().coerceIn(0, count - 1)
            selectedIdx = if (selectedIdx == idx) null else idx
          }
        },
    ) {
      val slotCount = visible.size.coerceAtLeast(1)
      val slotWidth = size.width / slotCount
      val topPad = 8.dp.toPx()
      val baseLineY = size.height - 8.dp.toPx()
      val chartHeight = (baseLineY - topPad).coerceAtLeast(1f)
      val barWidth = minOf(15.dp.toPx(), ((slotWidth - 14.dp.toPx()) / 2f).coerceAtLeast(5.dp.toPx()))
      val gap = 3.dp.toPx()
      val gridDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)

      listOf(0f, 0.5f, 1f).forEachIndexed { idx, frac ->
        val y = baseLineY - frac * chartHeight
        drawLine(
          color = if (idx == 0) lineColor else lineColor.copy(alpha = 0.45f),
          start = Offset(0f, y),
          end = Offset(size.width, y),
          strokeWidth = 1.dp.toPx(),
          pathEffect = if (idx == 0) null else gridDash,
        )
      }

      visible.forEachIndexed { idx, item ->
        val isDimmed = selectedIdx != null && selectedIdx != idx
        val hasTarget = item.targetPaise > 0L
        val groupWidth = if (hasTarget) barWidth * 2f + gap else barWidth
        val startX = idx * slotWidth + (slotWidth - groupWidth) / 2f

        val actualFrac = (item.actualPaise.toFloat() / maxPaise.toFloat()).coerceIn(0f, 1f)
        if (item.actualPaise > 0L) {
          val h = (actualFrac * chartHeight).coerceAtLeast(3.dp.toPx())
          drawRoundRect(
            color = if (isDimmed) item.color.copy(alpha = 0.35f) else item.color,
            topLeft = Offset(startX, baseLineY - h),
            size = Size(barWidth, h),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
          )
        }

        if (hasTarget) {
          val targetFrac = (item.targetPaise.toFloat() / maxPaise.toFloat()).coerceIn(0f, 1f)
          val h = (targetFrac * chartHeight).coerceAtLeast(3.dp.toPx())
          drawRoundRect(
            color = if (isDimmed) targetColor.copy(alpha = 0.25f) else targetColor.copy(alpha = 0.7f),
            topLeft = Offset(startX + barWidth + gap, baseLineY - h),
            size = Size(barWidth, h),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceAround,
    ) {
      visible.forEachIndexed { idx, item ->
        val isSel = selectedIdx == idx
        Text(
          text = item.label.take(7),
          style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
          ),
          color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center,
          modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(visible.first().color))
        Spacer(Modifier.width(5.dp))
        Text(actualLabel, style = MaterialTheme.typography.bodySmall)
      }
      if (visible.any { it.targetPaise > 0L }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(targetColor.copy(alpha = 0.7f)))
          Spacer(Modifier.width(5.dp))
          Text(targetLabel, style = MaterialTheme.typography.bodySmall)
        }
      }
    }

    val sel = selectedIdx?.let { visible.getOrNull(it) }
    if (sel != null) {
      val pctText = if (sel.targetPaise > 0L) {
        " (${((sel.actualPaise * 100.0) / sel.targetPaise).roundToLong()}%)"
      } else ""
      Spacer(Modifier.height(8.dp))
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "${sel.label} — $actualLabel: ${CurrencyFormatter.formatPaise(sel.actualPaise, currency)} · $targetLabel: ${if (sel.targetPaise > 0L) CurrencyFormatter.formatPaise(sel.targetPaise, currency) else "Not set"}$pctText",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
      }
    }
  }
}

@Composable
fun CategoryBreakdownLineChart(
  points: List<BreakdownTimePoint>,
  actualLabel: String,
  targetLabel: String,
  actualColor: Color,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
) {
  if (points.isEmpty()) return
  val maxPaise = remember(points) {
    points.maxOf { maxOf(it.actualPaise, it.targetPaise) }.coerceAtLeast(1L)
  }
  val hasTarget = remember(points) { points.any { it.targetPaise > 0L } }
  val lineColor = MaterialTheme.colorScheme.outline
  val targetColor = CoolSapphire
  val cardColor = MaterialTheme.colorScheme.surface
  var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }

  val labelIndices = remember(points.size) {
    when {
      points.size <= 6 -> points.indices.toList()
      else -> {
        val step = ((points.size - 1) / 4).coerceAtLeast(1)
        ((0 until points.size step step).toList() + (points.size - 1)).distinct()
      }
    }
  }

  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = "Tap a point on the timeline to inspect values",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(6.dp))

    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(152.dp)
        .pointerInput(points.size) {
          detectTapGestures { offset ->
            if (points.size == 1) {
              selectedIdx = if (selectedIdx == 0) null else 0
            } else {
              val hPad = 12.dp.toPx()
              val usableW = (size.width - hPad * 2f).coerceAtLeast(1f)
              val raw = ((offset.x - hPad) / usableW) * (points.size - 1)
              val idx = kotlin.math.round(raw).toInt().coerceIn(0, points.size - 1)
              selectedIdx = if (selectedIdx == idx) null else idx
            }
          }
        },
    ) {
      val hPad = 12.dp.toPx()
      val vPadTop = 10.dp.toPx()
      val vPadBot = 10.dp.toPx()
      val usableW = (size.width - hPad * 2f).coerceAtLeast(1f)
      val usableH = (size.height - vPadTop - vPadBot).coerceAtLeast(1f)
      val gridDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
      val targetDash = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), 0f)

      listOf(0f, 0.5f, 1f).forEachIndexed { idx, frac ->
        val y = vPadTop + usableH * (1f - frac)
        drawLine(
          color = if (idx == 0) lineColor else lineColor.copy(alpha = 0.45f),
          start = Offset(hPad, y),
          end = Offset(size.width - hPad, y),
          strokeWidth = 1.dp.toPx(),
          pathEffect = if (idx == 0) null else gridDash,
        )
      }

      fun xAt(index: Int): Float = if (points.size == 1) {
        size.width / 2f
      } else {
        hPad + (index.toFloat() / (points.size - 1).toFloat()) * usableW
      }

      fun yAt(paise: Long): Float {
        val ratio = (paise.toFloat() / maxPaise.toFloat()).coerceIn(0f, 1f)
        return vPadTop + usableH * (1f - ratio)
      }

      if (points.size >= 2) {
        val fillPath = Path().apply {
          moveTo(xAt(0), vPadTop + usableH)
          points.forEachIndexed { idx, p -> lineTo(xAt(idx), yAt(p.actualPaise)) }
          lineTo(xAt(points.lastIndex), vPadTop + usableH)
          close()
        }
        drawPath(
          path = fillPath,
          brush = Brush.verticalGradient(
            colors = listOf(actualColor.copy(alpha = 0.24f), Color.Transparent),
            startY = vPadTop,
            endY = vPadTop + usableH,
          ),
        )
      }

      if (hasTarget) {
        if (points.size >= 2) {
          val tPath = Path().apply {
            points.forEachIndexed { idx, p ->
              val pt = Offset(xAt(idx), yAt(p.targetPaise))
              if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
            }
          }
          drawPath(
            path = tPath,
            color = targetColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, pathEffect = targetDash),
          )
        } else {
          val y = yAt(points.first().targetPaise)
          drawLine(
            color = targetColor,
            start = Offset(hPad, y),
            end = Offset(size.width - hPad, y),
            strokeWidth = 2.dp.toPx(),
            pathEffect = targetDash,
          )
        }
      }

      if (points.size >= 2) {
        val aPath = Path().apply {
          points.forEachIndexed { idx, p ->
            val pt = Offset(xAt(idx), yAt(p.actualPaise))
            if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
          }
        }
        drawPath(
          path = aPath,
          color = actualColor,
          style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
        )
      }

      points.forEachIndexed { idx, p ->
        val isSel = selectedIdx == idx
        if (isSel) {
          drawLine(
            color = lineColor,
            start = Offset(xAt(idx), vPadTop),
            end = Offset(xAt(idx), vPadTop + usableH),
            strokeWidth = 1.dp.toPx(),
            pathEffect = gridDash,
          )
        }
        if (hasTarget) {
          val tPt = Offset(xAt(idx), yAt(p.targetPaise))
          drawCircle(color = cardColor, radius = if (isSel) 5.dp.toPx() else 3.2.dp.toPx(), center = tPt)
          drawCircle(color = targetColor, radius = if (isSel) 3.2.dp.toPx() else 2.dp.toPx(), center = tPt)
        }
        val aPt = Offset(xAt(idx), yAt(p.actualPaise))
        drawCircle(color = cardColor, radius = if (isSel) 6.dp.toPx() else 4.2.dp.toPx(), center = aPt)
        drawCircle(color = actualColor, radius = if (isSel) 4.2.dp.toPx() else 2.8.dp.toPx(), center = aPt)
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      labelIndices.forEach { idx ->
        val isSel = selectedIdx == idx
        Text(
          text = points[idx].label,
          style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
          ),
          color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(actualColor))
        Spacer(Modifier.width(5.dp))
        Text(actualLabel, style = MaterialTheme.typography.bodySmall)
      }
      if (hasTarget) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(targetColor))
          Spacer(Modifier.width(5.dp))
          Text(targetLabel, style = MaterialTheme.typography.bodySmall)
        }
      }
    }

    val sel = selectedIdx?.let { points.getOrNull(it) }
    if (sel != null) {
      Spacer(Modifier.height(8.dp))
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "${sel.label} — $actualLabel: ${CurrencyFormatter.formatPaise(sel.actualPaise, currency)}${if (sel.targetPaise > 0L) " · $targetLabel: ${CurrencyFormatter.formatPaise(sel.targetPaise, currency)}" else ""}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
      }
    }
  }
}

private val NeedOrange = Color(0xFFFF9F0A)
private val WantCyan = Color(0xFF00E5FF)

@Composable
fun DashboardTopOverviewWidget(
  monthLabel: String,
  yearLabel: String,
  onPrevMonth: () -> Unit,
  onNextMonth: () -> Unit,
  onPrevYear: () -> Unit,
  onNextYear: () -> Unit,
  incomeActualPaise: Long,
  expenseActualPaise: Long,
  investActualPaise: Long,
  loanActualPaise: Long,
  plannedBudgetPaise: Long,
  wantNeedByType: List<WantNeedTypeRow>,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
  incomeSubtitle: String? = null,
) {
  val basis = if (plannedBudgetPaise > 0L) plannedBudgetPaise else incomeActualPaise
  val basisWord = if (plannedBudgetPaise > 0L) "Budget" else "Income"
  fun pctText(amount: Long): String {
    val pctStr = CurrencyFormatter.formatPercent(amount, basis)
    return "$pctStr of $basisWord"
  }

  val orderedTypes = listOf(
    CategoryType.INCOME to "Income",
    CategoryType.EXPENSE to "Expense",
    CategoryType.INVESTMENT to "Investment",
    CategoryType.LOAN to "Loan",
  )
  val rowsByType = remember(wantNeedByType) { wantNeedByType.associateBy { it.type } }
  val totalNeedPaise = remember(wantNeedByType) { wantNeedByType.sumOf { it.needPaise } }
  val totalWantPaise = remember(wantNeedByType) { wantNeedByType.sumOf { it.wantPaise } }
  val totalNeedWant = totalNeedPaise + totalWantPaise
  val overallNeedPct = if (totalNeedWant > 0L) ((totalNeedPaise * 100.0) / totalNeedWant).roundToLong() else 0L
  val overallWantPct = if (totalNeedWant > 0L) (100L - overallNeedPct).coerceAtLeast(0L) else 0L

  var selectedGroupIdx by remember(wantNeedByType) { mutableStateOf<Int?>(null) }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Side-by-side < Month > and < Year > pill switchers matching reference
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.weight(1.1f),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onPrevMonth,
            modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp).testTag("dash_prev_month"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
              contentDescription = "Previous month",
            )
          }
          Text(
            text = monthLabel,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = InvestmentYellow,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("dash_month_label"),
          )
          IconButton(
            onClick = onNextMonth,
            modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp).testTag("dash_next_month"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = "Next month",
            )
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.weight(0.9f),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onPrevYear,
            modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp).testTag("dash_prev_year"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
              contentDescription = "Previous year",
            )
          }
          Text(
            text = yearLabel,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = InvestmentYellow,
            maxLines = 1,
            modifier = Modifier.testTag("dash_year_label"),
          )
          IconButton(
            onClick = onNextYear,
            modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp).testTag("dash_next_year"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = "Next year",
            )
          }
        }
      }
    }

    // Combined 4-column horizontal KPI + Want Vs Need card
    TrackerCard(modifier = Modifier.testTag("dashboard_top_overview_card")) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        OverviewTypeMetricCell(
          topSub = incomeSubtitle ?: "",
          amountText = CurrencyFormatter.formatPaise(incomeActualPaise, currency, forceDecimals = true),
          label = "Income",
          amountColor = IncomeGreen,
          modifier = Modifier.weight(1f).testTag("overview_kpi_income"),
        )
        OverviewTypeMetricCell(
          topSub = pctText(expenseActualPaise),
          amountText = CurrencyFormatter.formatPaise(expenseActualPaise, currency, forceDecimals = true),
          label = "Expense",
          amountColor = ExpenseRed,
          modifier = Modifier.weight(1f).testTag("overview_kpi_expense"),
        )
        OverviewTypeMetricCell(
          topSub = pctText(investActualPaise),
          amountText = CurrencyFormatter.formatPaise(investActualPaise, currency, forceDecimals = true),
          label = "Investment",
          amountColor = InvestmentYellow,
          modifier = Modifier.weight(1f).testTag("overview_kpi_investment"),
        )
        OverviewTypeMetricCell(
          topSub = pctText(loanActualPaise),
          amountText = CurrencyFormatter.formatPaise(loanActualPaise, currency, forceDecimals = true),
          label = "Loan",
          amountColor = LoanBlue,
          modifier = Modifier.weight(1f).testTag("overview_kpi_loan"),
        )
      }

      Spacer(Modifier.height(10.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Spacer(Modifier.height(10.dp))

      // Want Vs Need Header + Overall Need/Want legend
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Want Vs Need",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(NeedOrange))
            Spacer(Modifier.width(4.dp))
            Text(
              text = "${CurrencyFormatter.formatPercent(overallNeedPct.toDouble())} Need",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = NeedOrange,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(WantCyan))
            Spacer(Modifier.width(4.dp))
            Text(
              text = "${CurrencyFormatter.formatPercent(overallWantPct.toDouble())} Want",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = WantCyan,
            )
          }
        }
      }

      Spacer(Modifier.height(12.dp))

      // 4 Grouped Need/Want Bar Columns (Income, Expense, Investment, Loan)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        orderedTypes.forEachIndexed { idx, (type, displayLabel) ->
          val row = rowsByType[type]
          val needPaise = row?.needPaise ?: 0L
          val wantPaise = row?.wantPaise ?: 0L
          val needPctStr = CurrencyFormatter.formatPercent(row?.needPct ?: 0.0)
          val wantPctStr = CurrencyFormatter.formatPercent(row?.wantPct ?: 0.0)
          val isSel = selectedGroupIdx == idx

          Column(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(8.dp))
              .background(if (isSel) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
              .clickable { selectedGroupIdx = if (isSel) null else idx }
              .padding(vertical = 4.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
              Text(
                text = needPctStr,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
              )
              Text(
                text = wantPctStr,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
              )
            }
            Spacer(Modifier.height(4.dp))

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
              horizontalArrangement = Arrangement.SpaceEvenly,
              verticalAlignment = Alignment.Bottom,
            ) {
              val needFrac = ((row?.needPct ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
              val wantFrac = ((row?.wantPct ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
              Box(
                modifier = Modifier
                  .width(22.dp)
                  .height((60.dp * needFrac).coerceAtLeast(5.dp))
                  .clip(RoundedCornerShape(5.dp))
                  .background(NeedOrange),
              )
              Box(
                modifier = Modifier
                  .width(22.dp)
                  .height((60.dp * wantFrac).coerceAtLeast(5.dp))
                  .clip(RoundedCornerShape(5.dp))
                  .background(WantCyan),
              )
            }

            Spacer(Modifier.height(4.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
              Text(
                text = CurrencyFormatter.formatCompactPaise(needPaise, currency),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = CurrencyFormatter.formatCompactPaise(wantPaise, currency),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            Spacer(Modifier.height(5.dp))
            HorizontalDivider(
              modifier = Modifier.fillMaxWidth(0.86f),
              color = MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text = displayLabel,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      val selIdx = selectedGroupIdx
      if (selIdx != null && selIdx in orderedTypes.indices) {
        val (type, label) = orderedTypes[selIdx]
        val row = rowsByType[type]
        val nVal = CurrencyFormatter.formatPaise(row?.needPaise ?: 0L, currency, forceDecimals = true)
        val wVal = CurrencyFormatter.formatPaise(row?.wantPaise ?: 0L, currency, forceDecimals = true)
        Spacer(Modifier.height(8.dp))
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "$label — Need: ${CurrencyFormatter.formatPercent(row?.needPct ?: 0.0)} ($nVal) · Want: ${CurrencyFormatter.formatPercent(row?.wantPct ?: 0.0)} ($wVal)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun OverviewTypeMetricCell(
  topSub: String,
  amountText: String,
  label: String,
  amountColor: Color,
  modifier: Modifier = Modifier,
) {
  val amtSize = when {
    amountText.length >= 13 -> 11.sp
    amountText.length >= 10 -> 12.sp
    else -> 14.sp
  }
  Column(
    modifier = modifier.padding(horizontal = 2.dp, vertical = 4.dp),
    horizontalAlignment = Alignment.Start,
  ) {
    Text(
      text = topSub,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(2.dp))
    Text(
      text = amountText,
      style = MaterialTheme.typography.titleSmall.copy(fontSize = amtSize, fontWeight = FontWeight.ExtraBold),
      color = amountColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
      color = amountColor.copy(alpha = 0.9f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun BudgetVsActualColumnChart(
  summary: BudgetVsActualSummary,
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
) {
  val items = summary.items
  val maxPaise = remember(items) {
    items.maxOfOrNull { maxOf(it.budgetPaise, it.actualPaise) }?.coerceAtLeast(1L) ?: 1L
  }
  var selectedCatId by remember(items) { mutableStateOf<Long?>(null) }
  val outlineColor = MaterialTheme.colorScheme.outline
  val barBaseColor = MaterialTheme.colorScheme.background
  val underCapColor = Color(0xFF00E676)
  val overCapColor = Color(0xFFFF1744)
  val chartBarHeight = 160.dp

  TrackerCard(modifier = modifier.testTag("budget_vs_actual_card")) {
    // Header: Budget Vs Actual + Under/Over budget summary
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Budget Vs Actual",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
      )
      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = "Under Budget : ${CurrencyFormatter.formatPercent(summary.underBudgetPct)} | ${summary.underBudgetCount} items",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
          color = IncomeGreen,
        )
        Text(
          text = "Over Budget : ${CurrencyFormatter.formatPercent(summary.overBudgetPct)} | ${summary.overBudgetCount} items",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
          color = ExpenseRed,
        )
      }
    }

    Spacer(Modifier.height(10.dp))

    if (items.isEmpty()) {
      Text(
        text = "No expense, investment, or loan categories yet.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      return@TrackerCard
    }

    val yTicks = remember(maxPaise) {
      listOf(
        maxPaise,
        (maxPaise * 3L) / 4L,
        maxPaise / 2L,
        maxPaise / 4L,
        0L,
      )
    }

    Row(modifier = Modifier.fillMaxWidth()) {
      // Sticky left Y-axis aligned with the bar area
      Column(
        modifier = Modifier.width(42.dp),
        horizontalAlignment = Alignment.End,
      ) {
        Column(
          modifier = Modifier.height(chartBarHeight).padding(end = 6.dp),
          verticalArrangement = Arrangement.SpaceBetween,
          horizontalAlignment = Alignment.End,
        ) {
          yTicks.forEach { tick ->
            Text(
              text = CurrencyFormatter.formatCompactPaise(tick, currency),
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
        }
      }

      // Vertical Y-axis divider line
      Box(
        modifier = Modifier
          .width(1.dp)
          .height(chartBarHeight)
          .background(outlineColor),
      )

      // Horizontally scrollable category columns
      Row(
        modifier = Modifier
          .weight(1f)
          .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.Top,
      ) {
        items.forEachIndexed { idx, item ->
          val isSel = selectedCatId == item.category.id
          val totalTopVal = maxOf(item.budgetPaise, item.actualPaise)
          val totalFrac = (totalTopVal.toFloat() / maxPaise.toFloat()).coerceIn(0f, 1f)
          val baseVal = minOf(item.budgetPaise, item.actualPaise)
          val baseFracOfTop = if (totalTopVal > 0L) (baseVal.toFloat() / totalTopVal.toFloat()).coerceIn(0f, 1f) else 0f
          val capColor = if (item.isOverBudget) overCapColor else underCapColor
          val pctTextColor = if (item.isOverBudget) ExpenseRed else IncomeGreen

          Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Column(
              modifier = Modifier
                .width(44.dp)
                .background(if (isSel) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                .clickable { selectedCatId = if (isSel) null else item.category.id },
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              // Bar zone
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(chartBarHeight),
                contentAlignment = Alignment.BottomCenter,
              ) {
                if (totalTopVal > 0L) {
                  val barTotalDp = (152f * totalFrac).dp.coerceAtLeast(6.dp)
                  Column(
                    modifier = Modifier
                      .width(26.dp)
                      .height(barTotalDp)
                      .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                      .background(capColor)
                      .border(1.dp, outlineColor.copy(alpha = 0.55f), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
                    verticalArrangement = Arrangement.Bottom,
                  ) {
                    if (baseVal > 0L) {
                      Box(
                        modifier = Modifier
                          .fillMaxWidth()
                          .fillMaxHeight(baseFracOfTop)
                          .background(barBaseColor),
                      )
                    }
                  }
                } else {
                  Box(
                    modifier = Modifier
                      .width(26.dp)
                      .height(3.dp)
                      .background(outlineColor.copy(alpha = 0.4f)),
                  )
                }
              }

              // Baseline at ₹0
              HorizontalDivider(color = outlineColor)

              // % label below baseline
              Spacer(Modifier.height(4.dp))
              Text(
                text = CurrencyFormatter.formatPercent(item.pctOfBudget),
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                ),
                color = pctTextColor,
                maxLines = 1,
              )

              // Vertical rotated category name + emoji icon
              Spacer(Modifier.height(4.dp))
              Box(
                modifier = Modifier.height(66.dp),
                contentAlignment = Alignment.Center,
              ) {
                VerticalRotatedText(
                  text = item.category.name,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
              Text(
                text = item.category.icon,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
              )
            }

            if (idx < items.lastIndex) {
              Box(
                modifier = Modifier
                  .width(1.dp)
                  .fillMaxHeight()
                  .background(outlineColor.copy(alpha = 0.45f)),
              )
            }
          }
        }
      }
    }

    val selItem = selectedCatId?.let { id -> items.firstOrNull { it.category.id == id } }
    if (selItem != null) {
      val variance = selItem.budgetPaise - selItem.actualPaise
      val status = if (variance >= 0L) {
        "Under by ${CurrencyFormatter.formatPaise(variance, currency)}"
      } else {
        "Over by ${CurrencyFormatter.formatPaise(-variance, currency)}"
      }
      Spacer(Modifier.height(8.dp))
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, (if (selItem.isOverBudget) ExpenseRed else IncomeGreen).copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "${selItem.category.icon} ${selItem.category.name} — Budget: ${CurrencyFormatter.formatPaise(selItem.budgetPaise, currency)} · Actual: ${CurrencyFormatter.formatPaise(selItem.actualPaise, currency)} ($status)",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
      }
    }
  }
}

@Composable
private fun VerticalRotatedText(
  text: String,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Layout(
    modifier = modifier,
    content = {
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
  ) { measurables, constraints ->
    val maxTextWidth = if (constraints.hasBoundedHeight) constraints.maxHeight else 200
    val placeable = measurables.first().measure(
      constraints.copy(
        minWidth = 0,
        maxWidth = maxTextWidth,
        minHeight = 0,
      ),
    )
    layout(placeable.height, placeable.width) {
      placeable.placeWithLayer(
        x = (placeable.height - placeable.width) / 2,
        y = (placeable.width - placeable.height) / 2,
      ) {
        rotationZ = -90f
      }
    }
  }
}
