package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

sealed class CalcEvaluationResult {
  data class Value(val number: Double, val formatted: String) : CalcEvaluationResult()
  data class Error(val message: String) : CalcEvaluationResult()
}

object NormalCalcEngine {
  private val displayFormat = DecimalFormat("#,##0.########", DecimalFormatSymbols(Locale.US))

  fun formatNumber(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return "Error"
    val clean = if (abs(value) < 1e-12) 0.0 else value
    return displayFormat.format(clean)
  }

  fun evaluate(rawExpression: String): CalcEvaluationResult {
    val expr = rawExpression
      .replace("×", "*")
      .replace("÷", "/")
      .replace("−", "-")
      .replace(",", "")
      .replace(" ", "")
    if (expr.isEmpty()) return CalcEvaluationResult.Value(0.0, "0")

    return try {
      val parser = ExprParser(expr)
      val result = parser.parseExpression()
      if (!parser.isAtEnd()) {
        return CalcEvaluationResult.Error("Syntax error")
      }
      if (result.isNaN() || result.isInfinite()) {
        CalcEvaluationResult.Error("Cannot divide by 0")
      } else {
        CalcEvaluationResult.Value(result, formatNumber(result))
      }
    } catch (e: ArithmeticException) {
      CalcEvaluationResult.Error(e.message ?: "Math error")
    } catch (_: Exception) {
      CalcEvaluationResult.Error("Invalid expression")
    }
  }

  private class ExprParser(private val s: String) {
    private var pos = 0

    fun isAtEnd(): Boolean = pos >= s.length

    fun parseExpression(): Double {
      var x = parseTerm()
      while (pos < s.length) {
        when (s[pos]) {
          '+' -> {
            pos++
            x += parseTerm()
          }
          '-' -> {
            pos++
            x -= parseTerm()
          }
          else -> return x
        }
      }
      return x
    }

    private fun parseTerm(): Double {
      var x = parseFactor()
      while (pos < s.length) {
        when (s[pos]) {
          '*' -> {
            pos++
            x *= parseFactor()
          }
          '/' -> {
            pos++
            val divisor = parseFactor()
            if (divisor == 0.0) throw ArithmeticException("Cannot divide by 0")
            x /= divisor
          }
          else -> return x
        }
      }
      return x
    }

    private fun parseFactor(): Double {
      if (pos < s.length) {
        if (s[pos] == '+') {
          pos++
          return parseFactor()
        }
        if (s[pos] == '-') {
          pos++
          return -parseFactor()
        }
      }
      var x = parsePrimary()
      while (pos < s.length && s[pos] == '%') {
        pos++
        x /= 100.0
      }
      return x
    }

    private fun parsePrimary(): Double {
      if (pos < s.length && s[pos] == '(') {
        pos++
        val x = parseExpression()
        if (pos < s.length && s[pos] == ')') pos++
        return x
      }
      val start = pos
      while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
        pos++
      }
      if (start == pos) throw IllegalArgumentException("Expected number")
      return s.substring(start, pos).toDouble()
    }
  }
}

data class SipCalculationResult(
  val investedPaise: Long,
  val estimatedReturnsPaise: Long,
  val totalValuePaise: Long,
  val wealthGainPct: Double,
)

object SipCalculator {
  fun calculate(
    monthlyInvestmentAmount: Double,
    annualReturnPct: Double,
    years: Int,
    annualStepUpPct: Double = 0.0,
  ): SipCalculationResult {
    val monthly = monthlyInvestmentAmount.coerceAtLeast(0.0)
    val safeYears = years.coerceIn(0, 80)
    val stepUp = annualStepUpPct.coerceAtLeast(0.0) / 100.0
    val monthlyRate = annualReturnPct.coerceAtLeast(0.0) / 12.0 / 100.0

    if (monthly <= 0.0 || safeYears <= 0) {
      return SipCalculationResult(0L, 0L, 0L, 0.0)
    }

    var totalInvested = 0.0
    var totalValue = 0.0
    var currentMonthly = monthly

    for (y in 0 until safeYears) {
      for (m in 0 until 12) {
        totalInvested += currentMonthly
        val remainingMonths = ((safeYears - y) * 12) - m
        val fvMonth = if (monthlyRate <= 0.0) {
          currentMonthly
        } else {
          currentMonthly * (1.0 + monthlyRate).pow(remainingMonths.toDouble())
        }
        totalValue += fvMonth
      }
      currentMonthly *= (1.0 + stepUp)
    }

    val investedPaise = (totalInvested * 100.0).roundToLong()
    val totalPaise = (totalValue * 100.0).roundToLong().coerceAtLeast(investedPaise)
    val returnsPaise = (totalPaise - investedPaise).coerceAtLeast(0L)
    val gainPct = if (investedPaise > 0L) (returnsPaise * 100.0) / investedPaise.toDouble() else 0.0

    return SipCalculationResult(
      investedPaise = investedPaise,
      estimatedReturnsPaise = returnsPaise,
      totalValuePaise = totalPaise,
      wealthGainPct = gainPct,
    )
  }
}

data class LoanCalculationResult(
  val monthlyEmiPaise: Long,
  val principalPaise: Long,
  val totalInterestPaise: Long,
  val totalPaymentPaise: Long,
  val interestSharePct: Double,
  val actualMonths: Int = 0,
  val monthsSaved: Int = 0,
  val interestSavedPaise: Long = 0L,
  val effectiveMonthlyPayPaise: Long = 0L,
)

object LoanCalculator {
  fun calculate(
    principalAmount: Double,
    annualInterestRatePct: Double,
    tenureMonths: Int,
    extraMonthlyPrincipal: Double = 0.0,
  ): LoanCalculationResult {
    val principal = principalAmount.coerceAtLeast(0.0)
    val months = tenureMonths.coerceIn(0, 600)
    val extra = extraMonthlyPrincipal.coerceAtLeast(0.0)
    if (principal <= 0.0 || months <= 0) {
      return LoanCalculationResult(0L, 0L, 0L, 0L, 0.0)
    }
    val r = annualInterestRatePct.coerceAtLeast(0.0) / 12.0 / 100.0
    val baseEmi = if (r <= 0.0) {
      principal / months.toDouble()
    } else {
      val factor = (1.0 + r).pow(months.toDouble())
      (principal * r * factor) / (factor - 1.0)
    }
    val effectiveMonthlyPayment = baseEmi + extra

    var balance = principal
    var actualMonths = 0
    var totalPaid = 0.0

    while (balance > 1.0 && actualMonths < 1200) {
      val interestForMonth = balance * r
      var principalForMonth = effectiveMonthlyPayment - interestForMonth
      if (principalForMonth > balance) {
        principalForMonth = balance
      }
      if (principalForMonth < 0.0) principalForMonth = 0.0

      val paymentThisMonth = interestForMonth + principalForMonth
      totalPaid += paymentThisMonth
      balance -= principalForMonth
      actualMonths++
      if (paymentThisMonth <= interestForMonth && r > 0.0) break
    }

    val principalPaise = (principal * 100.0).roundToLong()
    val emiPaise = (baseEmi * 100.0).roundToLong()
    val effectivePayPaise = (effectiveMonthlyPayment * 100.0).roundToLong()
    val totalPaise = (totalPaid * 100.0).roundToLong().coerceAtLeast(principalPaise)
    val interestPaise = (totalPaise - principalPaise).coerceAtLeast(0L)
    val interestShare = if (totalPaise > 0L) (interestPaise * 100.0) / totalPaise.toDouble() else 0.0

    val baselineTotalPaise = ((baseEmi * months) * 100.0).roundToLong().coerceAtLeast(principalPaise)
    val baselineInterestPaise = (baselineTotalPaise - principalPaise).coerceAtLeast(0L)
    val interestSaved = if (extra > 0.0) (baselineInterestPaise - interestPaise).coerceAtLeast(0L) else 0L
    val monthsSaved = if (extra > 0.0) (months - actualMonths).coerceAtLeast(0) else 0

    return LoanCalculationResult(
      monthlyEmiPaise = emiPaise,
      principalPaise = principalPaise,
      totalInterestPaise = interestPaise,
      totalPaymentPaise = totalPaise,
      interestSharePct = interestShare,
      actualMonths = actualMonths,
      monthsSaved = monthsSaved,
      interestSavedPaise = interestSaved,
      effectiveMonthlyPayPaise = effectivePayPaise,
    )
  }
}
