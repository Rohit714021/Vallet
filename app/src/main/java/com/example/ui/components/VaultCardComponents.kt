package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AdviceLevel
import com.example.domain.BudgetAlertLevel
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.CoralCrimsonDark
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ElectricMintDark
import com.example.ui.theme.VaultTrack
import com.example.ui.theme.VioletAccent
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberDark

val TRACKER_EMOJIS = listOf(
  "🍔", "🍽️", "☕", "🥤", "🛒", "🥦", "🥛", "🍪",
  "🛍️", "👕", "📱", "💻", "🏠", "🔑", "💡", "🚰",
  "📶", "🔔", "⛽", "🚗", "🛵", "🚌", "🚆", "✈️",
  "🌍", "💊", "🩺", "🏥", "💪", "🏸", "🎬", "🎉",
  "🎂", "🎁", "📚", "🎓", "💼", "💵", "💰", "💳",
  "🏦", "📈", "📊", "🔄", "🤝", "👪", "🙂", "👤",
  "🐶", "🛠️", "🧳", "📦", "✅", "⭐", "❗", "🔒",
)

@Composable
fun TrackerCard(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(modifier = Modifier.padding(12.dp), content = content)
  }
}

enum class BannerTone { INFO, GOOD, WARN, BAD }

@Composable
fun TrackerBanner(
  tone: BannerTone,
  title: String? = null,
  body: String,
  modifier: Modifier = Modifier,
) {
  val accentColor = when (tone) {
    BannerTone.INFO -> VioletAccent
    BannerTone.GOOD -> ElectricMint
    BannerTone.WARN -> WarmAmber
    BannerTone.BAD -> CoralCrimson
  }
  val bgColor = when (tone) {
    BannerTone.INFO -> MaterialTheme.colorScheme.surface
    BannerTone.GOOD -> ElectricMintDark.copy(alpha = 0.72f)
    BannerTone.WARN -> WarmAmberDark.copy(alpha = 0.75f)
    BannerTone.BAD -> CoralCrimsonDark.copy(alpha = 0.78f)
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .background(bgColor)
      .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
  ) {
    Box(
      modifier = Modifier
        .width(4.dp)
        .heightIn(min = 42.dp)
        .background(accentColor),
    )
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
      if (!title.isNullOrBlank()) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
        text = body,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

fun AdviceLevel.toBannerTone(): BannerTone = when (this) {
  AdviceLevel.BAD -> BannerTone.BAD
  AdviceLevel.WARN -> BannerTone.WARN
  AdviceLevel.GOOD -> BannerTone.GOOD
  AdviceLevel.INFO -> BannerTone.INFO
}

@Composable
fun KpiTile(
  label: String,
  value: String,
  subtitle: String,
  modifier: Modifier = Modifier,
  valueColor: Color = MaterialTheme.colorScheme.onSurface,
  accentColor: Color? = null,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    border = androidx.compose.foundation.BorderStroke(
      width = 1.dp,
      color = accentColor?.copy(alpha = 0.45f) ?: MaterialTheme.colorScheme.outline,
    ),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (accentColor != null) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(accentColor),
          )
        }
        Text(
          text = label,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(Modifier.height(2.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = valueColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (subtitle.isNotBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

data class SegmentedOption<T>(
  val value: T,
  val label: String,
  val subtitle: String? = null,
)

@Composable
fun <T> SegmentedToggle(
  options: List<SegmentedOption<T>>,
  selected: T,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .background(MaterialTheme.colorScheme.surface)
      .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
  ) {
    val compactMode = options.size >= 4
    options.forEachIndexed { idx, opt ->
      val isSelected = opt.value == selected
      Box(
        modifier = Modifier
          .weight(1f)
          .heightIn(min = 44.dp)
          .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
          .clickable { onSelect(opt.value) }
          .padding(horizontal = if (compactMode) 4.dp else 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = opt.label,
            style = (if (compactMode) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge).copy(
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!opt.subtitle.isNullOrBlank()) {
            Text(
              text = opt.subtitle,
              style = MaterialTheme.typography.labelSmall,
              color = if (isSelected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
      if (idx < options.lastIndex) {
        Box(
          modifier = Modifier
            .width(1.dp)
            .height(44.dp)
            .background(MaterialTheme.colorScheme.outline),
        )
      }
    }
  }
}

@Composable
fun BudgetProgressBar(
  progress: Float,
  alertLevel: BudgetAlertLevel,
  modifier: Modifier = Modifier,
) {
  val fillColor = when (alertLevel) {
    BudgetAlertLevel.OVER -> CoralCrimson
    BudgetAlertLevel.NEAR -> WarmAmber
    BudgetAlertLevel.NONE -> ElectricMint
  }
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(8.dp)
      .clip(RoundedCornerShape(4.dp))
      .background(VaultTrack),
  ) {
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .fillMaxWidth(progress.coerceIn(0f, 1f))
        .clip(RoundedCornerShape(4.dp))
        .background(fillColor),
    )
  }
}

@Composable
fun EmojiAvatar(
  emoji: String,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .size(38.dp)
      .clip(CircleShape)
      .background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = emoji.ifBlank { "•" },
      fontSize = 18.sp,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
fun EmojiStrip(
  priorityEmoji: String?,
  onSelectEmoji: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val list = buildList {
    if (!priorityEmoji.isNullOrBlank()) add(priorityEmoji)
    addAll(TRACKER_EMOJIS)
  }.distinct()

  Row(
    modifier = modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    list.forEach { emoji ->
      Box(
        modifier = Modifier
          .size(42.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(MaterialTheme.colorScheme.surface)
          .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
          .clickable { onSelectEmoji(emoji) },
        contentAlignment = Alignment.Center,
      ) {
        Text(text = emoji, fontSize = 19.sp)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmojiPickerGrid(
  onSelectEmoji: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    TRACKER_EMOJIS.take(32).forEach { emoji ->
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(MaterialTheme.colorScheme.background)
          .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
          .clickable { onSelectEmoji(emoji) },
        contentAlignment = Alignment.Center,
      ) {
        Text(text = emoji, fontSize = 18.sp)
      }
    }
  }
}

@Composable
fun EmptyTrackerState(
  icon: ImageVector,
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
) {
  TrackerCard(modifier = modifier) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(36.dp),
      )
      Spacer(Modifier.height(8.dp))
      Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
      Spacer(Modifier.height(4.dp))
      Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
fun BudgetProgressBar(
  label: String,
  spentPaise: Long,
  budgetPaise: Long,
  currency: com.example.data.prefs.VaultCurrency,
  modifier: Modifier = Modifier,
) {
  val pct = if (budgetPaise > 0L) (spentPaise.toDouble() / budgetPaise.toDouble()) * 100.0 else 0.0
  val color = when {
    pct >= 100.0 -> CoralCrimson
    pct >= 80.0 -> WarmAmber
    else -> ElectricMint
  }
  val fraction = (spentPaise.toFloat() / budgetPaise.toFloat()).coerceIn(0f, 1f)

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "${com.example.data.prefs.CurrencyFormatter.formatPaise(spentPaise, currency)} / ${com.example.data.prefs.CurrencyFormatter.formatPaise(budgetPaise, currency)} (${com.example.data.prefs.CurrencyFormatter.formatPercent(pct, decimals = 1)})",
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = color,
      )
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(8.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth(fraction)
          .fillMaxHeight()
          .clip(RoundedCornerShape(4.dp))
          .background(color),
      )
    }
  }
}
