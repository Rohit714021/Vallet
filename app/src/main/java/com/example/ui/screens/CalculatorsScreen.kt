package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.CalcEvaluationResult
import com.example.domain.LoanCalculator
import com.example.domain.NormalCalcEngine
import com.example.domain.SipCalculator
import com.example.ui.components.DonutSliceItem
import com.example.ui.components.SegmentedOption
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.TrackerCard
import com.example.ui.components.TrackerDonutChart
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.InvestmentYellow
import com.example.ui.theme.LoanBlue
import kotlin.math.roundToLong

enum class CalculatorTab(val label: String) {
  NORMAL("Normal"),
  SIP("SIP"),
  LOAN("Loan Interest"),
}

@Composable
fun CalculatorsScreen(
  currency: VaultCurrency,
  modifier: Modifier = Modifier,
) {
  var selectedTab by rememberSaveable { mutableStateOf(CalculatorTab.NORMAL) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .widthIn(max = 600.dp)
        .fillMaxSize(),
      contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 36.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        SegmentedToggle(
          options = CalculatorTab.entries.map { SegmentedOption(it, it.label) },
          selected = selectedTab,
          onSelect = { selectedTab = it },
        )
      }

      when (selectedTab) {
        CalculatorTab.NORMAL -> {
          item { NormalCalculatorPanel() }
        }
        CalculatorTab.SIP -> {
          item { SipCalculatorPanel(currency = currency) }
        }
        CalculatorTab.LOAN -> {
          item { LoanInterestCalculatorPanel(currency = currency) }
        }
      }
    }
  }
}

@Composable
private fun NormalCalculatorPanel() {
  var expression by rememberSaveable { mutableStateOf("") }
  var resultBanner by rememberSaveable { mutableStateOf<String?>(null) }

  val livePreview = remember(expression) {
    if (expression.isBlank()) "0"
    else when (val res = NormalCalcEngine.evaluate(expression)) {
      is CalcEvaluationResult.Value -> res.formatted
      is CalcEvaluationResult.Error -> ""
    }
  }

  fun appendToken(token: String) {
    resultBanner = null
    val ops = setOf("+", "−", "×", "÷")
    if (token in ops) {
      if (expression.isEmpty()) {
        if (token == "−") expression = "−"
        return
      }
      val last = expression.last().toString()
      expression = if (last in ops) expression.dropLast(1) + token else expression + token
      return
    }
    if (token == ".") {
      val tail = expression.takeLastWhile { it.isDigit() || it == '.' }
      if (tail.contains(".")) return
      expression += if (tail.isEmpty()) "0." else "."
      return
    }
    expression += token
  }

  fun handleEquals() {
    if (expression.isBlank()) return
    when (val res = NormalCalcEngine.evaluate(expression)) {
      is CalcEvaluationResult.Value -> {
        val plain = res.formatted.replace(",", "")
        resultBanner = "$expression = ${res.formatted}"
        expression = plain
      }
      is CalcEvaluationResult.Error -> {
        resultBanner = "Error: ${res.message}"
      }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    TrackerCard {
      Text(
        text = resultBanner ?: "Expression",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = expression.ifBlank { "0" },
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("calc_expression_display"),
      )
      Spacer(Modifier.height(6.dp))
      Text(
        text = if (livePreview.isNotBlank() && expression.isNotBlank()) "= $livePreview" else " ",
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        color = IncomeGreen,
        maxLines = 1,
        modifier = Modifier.testTag("calc_preview_display"),
      )
    }

    val rows = listOf(
      listOf("C", "⌫", "%", "÷"),
      listOf("7", "8", "9", "×"),
      listOf("4", "5", "6", "−"),
      listOf("1", "2", "3", "+"),
      listOf("(", ")", "0", "."),
    )

    rows.forEach { keys ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        keys.forEach { key ->
          val bg = when (key) {
            "C" -> ExpenseRed.copy(alpha = 0.16f)
            "÷", "×", "−", "+", "%" -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surface
          }
          val fg = when (key) {
            "C" -> ExpenseRed
            "÷", "×", "−", "+", "%" -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurface
          }
          CalcKeyButton(
            label = key,
            containerColor = bg,
            contentColor = fg,
            onClick = {
              when (key) {
                "C" -> {
                  expression = ""
                  resultBanner = null
                }
                "⌫" -> {
                  if (expression.isNotEmpty()) expression = expression.dropLast(1)
                  resultBanner = null
                }
                else -> appendToken(key)
              }
            },
            modifier = Modifier
              .weight(1f)
              .testTag("calc_key_$key"),
          )
        }
      }
    }

    CalcKeyButton(
      label = "=",
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = Color.White,
      onClick = ::handleEquals,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("calc_key_equals"),
    )
  }
}

@Composable
private fun CalcKeyButton(
  label: String,
  containerColor: Color,
  contentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = containerColor,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = modifier
      .height(56.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable { onClick() },
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = contentColor,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SipCalculatorPanel(currency: VaultCurrency) {
  var monthlyText by rememberSaveable { mutableStateOf("5000") }
  var rateText by rememberSaveable { mutableStateOf("12") }
  var yearsText by rememberSaveable { mutableStateOf("10") }
  var stepUpText by rememberSaveable { mutableStateOf("0") }

  val monthly = monthlyText.replace(",", "").toDoubleOrNull() ?: 0.0
  val rate = rateText.toDoubleOrNull() ?: 0.0
  val years = yearsText.toIntOrNull() ?: 0
  val stepUp = stepUpText.toDoubleOrNull() ?: 0.0
  val result = remember(monthly, rate, years, stepUp) {
    SipCalculator.calculate(monthly, rate, years, stepUp)
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    TrackerCard {
      Text("SIP Calculator (Normal & Step-up)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(
        value = monthlyText,
        onValueChange = { monthlyText = it },
        label = { Text("Monthly SIP investment (${currency.symbol})") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.background,
          unfocusedContainerColor = MaterialTheme.colorScheme.background,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("sip_monthly_input"),
      )
      Spacer(Modifier.height(6.dp))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf("2000", "5000", "10000", "25000").forEach { preset ->
          FilterChip(
            selected = monthlyText == preset,
            onClick = { monthlyText = preset },
            label = { Text("${currency.symbol}$preset") },
          )
        }
      }
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = rateText,
          onValueChange = { rateText = it },
          label = { Text("Expected return (% p.a.)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier
            .weight(1f)
            .testTag("sip_rate_input"),
        )
        OutlinedTextField(
          value = yearsText,
          onValueChange = { yearsText = it.filter(Char::isDigit).take(2) },
          label = { Text("Time period (Years)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier
            .weight(1f)
            .testTag("sip_years_input"),
        )
      }
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(
        value = stepUpText,
        onValueChange = { stepUpText = it },
        label = { Text("Annual Step-up (%) [0 for normal SIP]") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("sip_stepup_input"),
      )
    }

    TrackerCard {
      Text("Projected Maturity", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
      Spacer(Modifier.height(8.dp))
      CalcMetricRow(
        label = "Total maturity value",
        value = CurrencyFormatter.formatPaise(result.totalValuePaise, currency),
        valueColor = InvestmentYellow,
        bold = true,
      )
      HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outline)
      CalcMetricRow(
        label = "Invested amount",
        value = CurrencyFormatter.formatPaise(result.investedPaise, currency),
        valueColor = LoanBlue,
      )
      CalcMetricRow(
        label = "Estimated returns (${CurrencyFormatter.formatPercent(result.wealthGainPct, showPlus = true)})",
        value = CurrencyFormatter.formatPaise(result.estimatedReturnsPaise, currency),
        valueColor = IncomeGreen,
      )
      if (result.totalValuePaise > 0L) {
        Spacer(Modifier.height(10.dp))
        TrackerDonutChart(
          items = listOf(
            DonutSliceItem("Invested", result.investedPaise, LoanBlue),
            DonutSliceItem("Returns", result.estimatedReturnsPaise, IncomeGreen),
          ),
          currency = currency,
          centerLabel = "SIP Value",
        )
      }
    }
  }
}

@Composable
private fun LoanInterestCalculatorPanel(currency: VaultCurrency) {
  var principalText by rememberSaveable { mutableStateOf("500000") }
  var rateText by rememberSaveable { mutableStateOf("9.5") }
  var tenureText by rememberSaveable { mutableStateOf("5") }
  var tenureInYears by rememberSaveable { mutableStateOf(true) }
  var extraPrepaymentText by rememberSaveable { mutableStateOf("0") }

  val principal = principalText.replace(",", "").toDoubleOrNull() ?: 0.0
  val rate = rateText.toDoubleOrNull() ?: 0.0
  val rawTenure = tenureText.toIntOrNull() ?: 0
  val tenureMonths = if (tenureInYears) rawTenure * 12 else rawTenure
  val extraPrepayment = extraPrepaymentText.replace(",", "").toDoubleOrNull() ?: 0.0

  val result = remember(principal, rate, tenureMonths, extraPrepayment) {
    LoanCalculator.calculate(principal, rate, tenureMonths, extraPrepayment)
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    TrackerCard {
      Text("Loan Interest / EMI Calculator (with Extra Prepayment)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(
        value = principalText,
        onValueChange = { principalText = it },
        label = { Text("Loan principal (${currency.symbol})") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("loan_principal_input"),
      )
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = rateText,
          onValueChange = { rateText = it },
          label = { Text("Interest rate (% p.a.)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier
            .weight(1f)
            .testTag("loan_rate_input"),
        )
        OutlinedTextField(
          value = tenureText,
          onValueChange = { tenureText = it.filter(Char::isDigit).take(3) },
          label = { Text(if (tenureInYears) "Tenure (Years)" else "Tenure (Months)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier
            .weight(1f)
            .testTag("loan_tenure_input"),
        )
      }
      Spacer(Modifier.height(8.dp))
      SegmentedToggle(
        options = listOf(
          SegmentedOption(true, "Years"),
          SegmentedOption(false, "Months"),
        ),
        selected = tenureInYears,
        onSelect = { yearsMode ->
          if (yearsMode != tenureInYears) {
            val cur = tenureText.toIntOrNull() ?: 0
            tenureText = if (yearsMode) {
              (cur / 12).coerceAtLeast(1).toString()
            } else {
              (cur * 12).coerceAtLeast(1).toString()
            }
            tenureInYears = yearsMode
          }
        },
      )
      Spacer(Modifier.height(8.dp))
      OutlinedTextField(
        value = extraPrepaymentText,
        onValueChange = { extraPrepaymentText = it },
        label = { Text("Extra monthly principal prepayment (${currency.symbol}) [0 if none]") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("loan_extra_input"),
      )
    }

    TrackerCard {
      Text("Repayment Summary", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
      Spacer(Modifier.height(8.dp))
      CalcMetricRow(
        label = "Monthly EMI ($tenureMonths months)",
        value = CurrencyFormatter.formatPaise(result.monthlyEmiPaise, currency),
        valueColor = LoanBlue,
        bold = true,
      )
      if (extraPrepayment > 0.0) {
        CalcMetricRow(
          label = "Effective payment (EMI + extra)",
          value = CurrencyFormatter.formatPaise(result.effectiveMonthlyPayPaise, currency),
          valueColor = InvestmentYellow,
        )
        CalcMetricRow(
          label = "New payoff duration",
          value = "${result.actualMonths} months" + if (result.monthsSaved > 0) " (${result.monthsSaved} saved)" else "",
          valueColor = IncomeGreen,
        )
        if (result.interestSavedPaise > 0L) {
          CalcMetricRow(
            label = "Interest saved by prepayment",
            value = CurrencyFormatter.formatPaise(result.interestSavedPaise, currency),
            valueColor = IncomeGreen,
            bold = true,
          )
        }
      }
      HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outline)
      CalcMetricRow(
        label = "Principal amount",
        value = CurrencyFormatter.formatPaise(result.principalPaise, currency),
        valueColor = LoanBlue,
      )
      CalcMetricRow(
        label = "Total interest payable (${CurrencyFormatter.formatPercent(result.interestSharePct)})",
        value = CurrencyFormatter.formatPaise(result.totalInterestPaise, currency),
        valueColor = ExpenseRed,
      )
      CalcMetricRow(
        label = "Total payment",
        value = CurrencyFormatter.formatPaise(result.totalPaymentPaise, currency),
        valueColor = MaterialTheme.colorScheme.onSurface,
      )
      if (result.totalPaymentPaise > 0L) {
        Spacer(Modifier.height(10.dp))
        TrackerDonutChart(
          items = listOf(
            DonutSliceItem("Principal", result.principalPaise, LoanBlue),
            DonutSliceItem("Interest", result.totalInterestPaise, ExpenseRed),
          ),
          currency = currency,
          centerLabel = "Total Paid",
        )
      }
    }
  }
}

@Composable
private fun CalcMetricRow(
  label: String,
  value: String,
  valueColor: Color,
  bold: Boolean = false,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = value,
      style = if (bold) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
      color = valueColor,
    )
  }
}
