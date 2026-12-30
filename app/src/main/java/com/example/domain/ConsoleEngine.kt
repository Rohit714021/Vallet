package com.example.domain

import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InsuranceType
import com.example.data.local.InvestmentAssetEntity
import com.example.data.local.InvestmentSectorType
import com.example.data.local.LoanAccountEntity
import com.example.data.local.PremiumFrequency
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionNature
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class AssetAnalytics(
  val asset: InvestmentAssetEntity,
  val contributedPaise: Long,
  val redeemedPaise: Long,
  val yieldPaise: Long,
  val netInvestedPaise: Long,
  val absoluteGainPaise: Long,
  val roiPct: Double,
  val allocationPct: Double,
  val linkedTxCount: Int,
)

data class SectorAllocationSummary(
  val sector: InvestmentSectorType,
  val totalValuePaise: Long,
  val totalContributedPaise: Long,
  val totalGainPaise: Long,
  val roiPct: Double,
  val allocationPct: Double,
  val assets: List<AssetAnalytics>,
)

data class LoanAnalytics(
  val loan: LoanAccountEntity,
  val principalPaidFromTxPaise: Long,
  val interestPaidFromTxPaise: Long,
  val paidSoFarPaise: Long,
  val payoffProgressPct: Double,
  val nextEmiDueMillis: Long?,
  val daysUntilNextEmi: Int?,
  val linkedTxCount: Int,
)

data class InsuranceAnalytics(
  val policy: InsurancePolicyEntity,
  val totalPremiumsPaidPaise: Long,
  val daysUntilDue: Long,
  val isOverdue: Boolean,
  val isDueSoon: Boolean,
  val linkedTxCount: Int,
)

data class ConsolePortfolioSummary(
  val totalInvestmentValuePaise: Long,
  val totalInvestmentContributedPaise: Long,
  val totalInvestmentGainPaise: Long,
  val overallInvestmentRoiPct: Double,
  val sectorAllocations: List<SectorAllocationSummary>,
  val assets: List<AssetAnalytics>,
  val totalLoanSanctionedPaise: Long,
  val totalLoanOutstandingPaise: Long,
  val totalLoanPaidPaise: Long,
  val overallLoanPayoffPct: Double,
  val loans: List<LoanAnalytics>,
  val totalSumAssuredPaise: Long,
  val lifeCoverPaise: Long,
  val healthCoverPaise: Long,
  val otherCoverPaise: Long,
  val annualizedPremiumPaise: Long,
  val policies: List<InsuranceAnalytics>,
)

object ConsoleEngine {

  fun nextPremiumDueDate(
    currentDueMillis: Long,
    frequency: PremiumFrequency,
    zone: ZoneId = ZoneId.systemDefault(),
  ): Long {
    val ldt = Instant.ofEpochMilli(currentDueMillis).atZone(zone).toLocalDateTime()
    val shifted: LocalDateTime = when (frequency) {
      PremiumFrequency.MONTHLY -> ldt.plusMonths(1)
      PremiumFrequency.QUARTERLY -> ldt.plusMonths(3)
      PremiumFrequency.HALF_YEARLY -> ldt.plusMonths(6)
      PremiumFrequency.ANNUALLY -> ldt.plusYears(1)
      PremiumFrequency.ONE_TIME -> ldt
    }
    return shifted.atZone(zone).toInstant().toEpochMilli()
  }

  fun nextEmiDueDate(
    startDateMillis: Long,
    tenureMonths: Int,
    isClosed: Boolean,
    nowMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
  ): Long? {
    if (isClosed) return null
    val startZdt = Instant.ofEpochMilli(startDateMillis).atZone(zone)
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val startDate = startZdt.toLocalDate()
    val safeTenure = tenureMonths.coerceIn(1, 600)
    for (m in 0 until safeTenure) {
      val candidate = startDate.plusMonths(m.toLong())
      if (!candidate.isBefore(today)) {
        return candidate.atTime(startZdt.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
      }
    }
    val nextMonthFromToday = today.withDayOfMonth(startDate.dayOfMonth.coerceAtMost(today.lengthOfMonth()))
      .let { if (it.isBefore(today)) it.plusMonths(1) else it }
    return nextMonthFromToday.atTime(startZdt.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
  }

  fun annualizedPremiumPaise(policy: InsurancePolicyEntity): Long {
    if (!policy.isActive) return 0L
    return when (policy.premiumFrequency) {
      PremiumFrequency.MONTHLY -> policy.premiumAmountPaise * 12L
      PremiumFrequency.QUARTERLY -> policy.premiumAmountPaise * 4L
      PremiumFrequency.HALF_YEARLY -> policy.premiumAmountPaise * 2L
      PremiumFrequency.ANNUALLY -> policy.premiumAmountPaise
      PremiumFrequency.ONE_TIME -> 0L
    }
  }

  fun applyAssetDelta(
    asset: InvestmentAssetEntity,
    nature: TransactionNature?,
    amountPaise: Long,
    revert: Boolean = false,
  ): InvestmentAssetEntity {
    val safeAmt = amountPaise.coerceAtLeast(0L)
    val delta = when (nature) {
      TransactionNature.BUY, TransactionNature.CONTRIBUTION, null -> safeAmt
      TransactionNature.SELL, TransactionNature.REDEMPTION -> -safeAmt
      TransactionNature.DIVIDEND, TransactionNature.INTEREST, TransactionNature.VALUE_UPDATE,
      TransactionNature.EMI_PRINCIPAL, TransactionNature.EMI_INTEREST, TransactionNature.PREMIUM_PAYMENT, -> 0L
    }
    val appliedDelta = if (revert) -delta else delta
    return asset.copy(currentValuePaise = (asset.currentValuePaise + appliedDelta).coerceAtLeast(0L))
  }

  fun applyLoanDelta(
    loan: LoanAccountEntity,
    nature: TransactionNature?,
    amountPaise: Long,
    revert: Boolean = false,
  ): LoanAccountEntity {
    val safeAmt = amountPaise.coerceAtLeast(0L)
    val reducesPrincipal = nature == null || nature == TransactionNature.EMI_PRINCIPAL
    if (!reducesPrincipal) return loan
    val delta = if (revert) safeAmt else -safeAmt
    val nextOutstanding = (loan.currentOutstandingPaise + delta).coerceAtLeast(0L)
    return loan.copy(
      currentOutstandingPaise = nextOutstanding,
      isClosed = nextOutstanding <= 0L,
    )
  }

  fun applyInsurancePayment(
    policy: InsurancePolicyEntity,
    txTimestamp: Long,
    zone: ZoneId = ZoneId.systemDefault(),
  ): InsurancePolicyEntity {
    val nextDue = nextPremiumDueDate(policy.dueDate, policy.premiumFrequency, zone)
    val latestPaid = maxOf(policy.lastPaidDate ?: 0L, txTimestamp)
    return policy.copy(
      lastPaidDate = latestPaid,
      dueDate = nextDue,
    )
  }

  fun summarize(
    snapshot: VaultSnapshot,
    nowMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
  ): ConsolePortfolioSummary {
    val activeAssets = snapshot.investmentAssets.filter { it.isActive }
    val txByAsset = snapshot.transactions.filter { it.linkedAssetId != null }.groupBy { it.linkedAssetId!! }
    val totalActiveAssetVal = activeAssets.sumOf { it.currentValuePaise.coerceAtLeast(0L) }

    val assetAnalytics = snapshot.investmentAssets.map { asset ->
      val linked = txByAsset[asset.id].orEmpty()
      val contributedTx = linked
        .filter {
          it.transactionNature == null ||
            it.transactionNature == TransactionNature.BUY ||
            it.transactionNature == TransactionNature.CONTRIBUTION
        }
        .sumOf { it.amountPaise }
      val redeemedTx = linked
        .filter {
          it.transactionNature == TransactionNature.SELL ||
            it.transactionNature == TransactionNature.REDEMPTION
        }
        .sumOf { it.amountPaise }
      val yieldTx = linked
        .filter {
          it.transactionNature == TransactionNature.DIVIDEND ||
            it.transactionNature == TransactionNature.INTEREST
        }
        .sumOf { it.amountPaise }

      val totalContributed = asset.initialPrincipalPaise.coerceAtLeast(0L) + contributedTx
      val netInvested = (totalContributed - redeemedTx).coerceAtLeast(0L)
      val currentVal = asset.currentValuePaise.coerceAtLeast(0L)
      val absGain = (currentVal + redeemedTx + yieldTx) - totalContributed
      val roiPct = if (totalContributed > 0L) (absGain * 100.0) / totalContributed.toDouble() else 0.0
      val allocPct = if (asset.isActive && totalActiveAssetVal > 0L) {
        (currentVal * 100.0) / totalActiveAssetVal.toDouble()
      } else 0.0

      AssetAnalytics(
        asset = asset,
        contributedPaise = totalContributed,
        redeemedPaise = redeemedTx,
        yieldPaise = yieldTx,
        netInvestedPaise = netInvested,
        absoluteGainPaise = absGain,
        roiPct = roiPct,
        allocationPct = allocPct,
        linkedTxCount = linked.size,
      )
    }

    val sectorAllocations = InvestmentSectorType.entries.mapNotNull { sector ->
      val sectorAssets = assetAnalytics.filter { it.asset.sectorType == sector && it.asset.isActive }
      if (sectorAssets.isEmpty()) return@mapNotNull null
      val sectorValue = sectorAssets.sumOf { it.asset.currentValuePaise.coerceAtLeast(0L) }
      val sectorContributed = sectorAssets.sumOf { it.contributedPaise }
      val sectorGain = sectorAssets.sumOf { it.absoluteGainPaise }
      val roi = if (sectorContributed > 0L) (sectorGain * 100.0) / sectorContributed.toDouble() else 0.0
      val alloc = if (totalActiveAssetVal > 0L) (sectorValue * 100.0) / totalActiveAssetVal.toDouble() else 0.0
      SectorAllocationSummary(
        sector = sector,
        totalValuePaise = sectorValue,
        totalContributedPaise = sectorContributed,
        totalGainPaise = sectorGain,
        roiPct = roi,
        allocationPct = alloc,
        assets = sectorAssets,
      )
    }.sortedByDescending { it.totalValuePaise }

    val activeAnalytics = assetAnalytics.filter { it.asset.isActive }
    val totalContributedAll = activeAnalytics.sumOf { it.contributedPaise }
    val totalGainAll = activeAnalytics.sumOf { it.absoluteGainPaise }
    val overallRoi = if (totalContributedAll > 0L) (totalGainAll * 100.0) / totalContributedAll.toDouble() else 0.0

    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val txByLoan = snapshot.transactions.filter { it.linkedLoanId != null }.groupBy { it.linkedLoanId!! }
    val loanAnalytics = snapshot.loanAccounts.map { loan ->
      val linked = txByLoan[loan.id].orEmpty()
      val principalTx = linked
        .filter { it.transactionNature == null || it.transactionNature == TransactionNature.EMI_PRINCIPAL }
        .sumOf { it.amountPaise }
      val interestTx = linked
        .filter { it.transactionNature == TransactionNature.EMI_INTEREST }
        .sumOf { it.amountPaise }
      val sanctioned = loan.totalSanctionedPaise.coerceAtLeast(0L)
      val outstanding = if (loan.isClosed) 0L else loan.currentOutstandingPaise.coerceAtLeast(0L)
      val paidSoFar = (sanctioned - outstanding).coerceAtLeast(0L)
      val payoffPct = when {
        loan.isClosed -> 100.0
        sanctioned > 0L -> ((paidSoFar * 100.0) / sanctioned.toDouble()).coerceIn(0.0, 100.0)
        else -> 0.0
      }
      val nextDue = nextEmiDueDate(loan.startDate, loan.tenureMonths, loan.isClosed, nowMillis, zone)
      val daysUntil = nextDue?.let { dueMs ->
        val dueDate = Instant.ofEpochMilli(dueMs).atZone(zone).toLocalDate()
        ChronoUnit.DAYS.between(today, dueDate).toInt()
      }
      LoanAnalytics(
        loan = loan,
        principalPaidFromTxPaise = principalTx,
        interestPaidFromTxPaise = interestTx,
        paidSoFarPaise = paidSoFar,
        payoffProgressPct = payoffPct,
        nextEmiDueMillis = nextDue,
        daysUntilNextEmi = daysUntil,
        linkedTxCount = linked.size,
      )
    }

    val openLoans = loanAnalytics.filter { !it.loan.isClosed }
    val totalSanctioned = loanAnalytics.sumOf { it.loan.totalSanctionedPaise.coerceAtLeast(0L) }
    val totalOutstanding = openLoans.sumOf { it.loan.currentOutstandingPaise.coerceAtLeast(0L) }
    val totalLoanPaid = (totalSanctioned - totalOutstanding).coerceAtLeast(0L)
    val overallLoanPayoff = when {
      loanAnalytics.isNotEmpty() && openLoans.isEmpty() -> 100.0
      totalSanctioned > 0L -> ((totalLoanPaid * 100.0) / totalSanctioned.toDouble()).coerceIn(0.0, 100.0)
      else -> 0.0
    }

    val txByIns = snapshot.transactions.filter { it.linkedInsuranceId != null }.groupBy { it.linkedInsuranceId!! }
    val policyAnalytics = snapshot.insurancePolicies.map { policy ->
      val linked = txByIns[policy.id].orEmpty()
      val premiumsPaid = linked.sumOf { it.amountPaise }
      val dueDate = Instant.ofEpochMilli(policy.dueDate).atZone(zone).toLocalDate()
      val daysUntilDue = ChronoUnit.DAYS.between(today, dueDate)
      InsuranceAnalytics(
        policy = policy,
        totalPremiumsPaidPaise = premiumsPaid,
        daysUntilDue = daysUntilDue,
        isOverdue = policy.isActive && daysUntilDue < 0L,
        isDueSoon = policy.isActive && daysUntilDue in 0L..15L,
        linkedTxCount = linked.size,
      )
    }

    val activePolicies = snapshot.insurancePolicies.filter { it.isActive }
    val lifeCover = activePolicies
      .filter { it.insuranceType == InsuranceType.TERM_LIFE || it.insuranceType == InsuranceType.LIFE_ENDOWMENT }
      .sumOf { it.sumAssuredPaise.coerceAtLeast(0L) }
    val healthCover = activePolicies
      .filter { it.insuranceType == InsuranceType.HEALTH || it.insuranceType == InsuranceType.CRITICAL_ILLNESS }
      .sumOf { it.sumAssuredPaise.coerceAtLeast(0L) }
    val otherCover = activePolicies
      .filter { it.insuranceType == InsuranceType.MOTOR || it.insuranceType == InsuranceType.PROPERTY }
      .sumOf { it.sumAssuredPaise.coerceAtLeast(0L) }
    val totalSumAssured = activePolicies.sumOf { it.sumAssuredPaise.coerceAtLeast(0L) }
    val annualizedPrem = activePolicies.sumOf { annualizedPremiumPaise(it) }

    return ConsolePortfolioSummary(
      totalInvestmentValuePaise = totalActiveAssetVal,
      totalInvestmentContributedPaise = totalContributedAll,
      totalInvestmentGainPaise = totalGainAll,
      overallInvestmentRoiPct = overallRoi,
      sectorAllocations = sectorAllocations,
      assets = assetAnalytics,
      totalLoanSanctionedPaise = totalSanctioned,
      totalLoanOutstandingPaise = totalOutstanding,
      totalLoanPaidPaise = totalLoanPaid,
      overallLoanPayoffPct = overallLoanPayoff,
      loans = loanAnalytics,
      totalSumAssuredPaise = totalSumAssured,
      lifeCoverPaise = lifeCover,
      healthCoverPaise = healthCover,
      otherCoverPaise = otherCover,
      annualizedPremiumPaise = annualizedPrem,
      policies = policyAnalytics,
    )
  }
}
