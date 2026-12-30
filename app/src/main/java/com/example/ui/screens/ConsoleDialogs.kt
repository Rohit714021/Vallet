package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InsuranceType
import com.example.data.local.InvestmentAssetEntity
import com.example.data.local.InvestmentSectorType
import com.example.data.local.LoanAccountEntity
import com.example.data.local.LoanType
import com.example.data.local.PremiumFrequency
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricMint
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvestmentAssetEditorDialog(
  initial: InvestmentAssetEntity?,
  currency: VaultCurrency,
  onDismiss: () -> Unit,
  onSave: (InvestmentAssetEntity) -> Unit,
  onDelete: (() -> Unit)? = null,
) {
  var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
  var sectorType by remember(initial?.id) { mutableStateOf(initial?.sectorType ?: InvestmentSectorType.EQUITIES) }
  var subType by remember(initial?.id) { mutableStateOf(initial?.subType ?: "Mutual Fund") }
  var institution by remember(initial?.id) { mutableStateOf(initial?.institution ?: "") }
  var identifier by remember(initial?.id) { mutableStateOf(initial?.identifier ?: "") }
  var principalText by remember(initial?.id) {
    mutableStateOf(
      if (initial != null && initial.initialPrincipalPaise > 0L) {
        CurrencyFormatter.paiseToInputString(initial.initialPrincipalPaise)
      } else "",
    )
  }
  var currentValueText by remember(initial?.id) {
    mutableStateOf(
      if (initial != null && initial.currentValuePaise > 0L) {
        CurrencyFormatter.paiseToInputString(initial.currentValuePaise)
      } else "",
    )
  }
  var currentEdited by remember(initial?.id) { mutableStateOf(initial != null) }
  var unitsText by remember(initial?.id) {
    mutableStateOf(initial?.units?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "")
  }
  var notes by remember(initial?.id) { mutableStateOf(initial?.notes ?: "") }
  var isActive by remember(initial?.id) { mutableStateOf(initial?.isActive ?: true) }
  var setupDate by remember(initial?.id) { mutableLongStateOf(initial?.setupDate ?: System.currentTimeMillis()) }

  var sectorExpanded by remember { mutableStateOf(false) }
  var showDatePicker by remember { mutableStateOf(false) }
  val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

  val principalPaise = if (principalText.isBlank()) 0L else CurrencyFormatter.parseToPaise(principalText)
  val currentPaise = if (currentValueText.isBlank()) 0L else CurrencyFormatter.parseToPaise(currentValueText)
  val unitsVal = if (unitsText.isBlank()) null else unitsText.trim().toDoubleOrNull()
  val principalErr = principalText.isNotBlank() && (principalPaise == null || principalPaise < 0L)
  val currentErr = currentValueText.isNotBlank() && (currentPaise == null || currentPaise < 0L)
  val unitsErr = unitsText.isNotBlank() && unitsVal == null

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial != null) "Edit investment asset" else "New investment asset") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Asset name") },
          placeholder = { Text("e.g. HDFC Top 100 MF, EPF, Gold") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("asset_name_input"),
        )

        ExposedDropdownMenuBox(expanded = sectorExpanded, onExpandedChange = { sectorExpanded = !sectorExpanded }) {
          OutlinedTextField(
            value = "${sectorType.icon} ${sectorType.label}",
            onValueChange = {},
            readOnly = true,
            label = { Text("Sector") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sectorExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth().testTag("asset_sector_dropdown"),
          )
          ExposedDropdownMenu(expanded = sectorExpanded, onDismissRequest = { sectorExpanded = false }) {
            InvestmentSectorType.entries.forEach { s ->
              DropdownMenuItem(
                text = { Text("${s.icon} ${s.label}") },
                onClick = {
                  sectorType = s
                  sectorExpanded = false
                },
              )
            }
          }
        }

        OutlinedTextField(
          value = subType,
          onValueChange = { subType = it },
          label = { Text("Sub-type") },
          placeholder = { Text("Mutual Fund, Stock, PPF, Gold, Land") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = institution,
          onValueChange = { institution = it },
          label = { Text("Institution / Broker") },
          placeholder = { Text("Zerodha, Groww, EPFO, SBI") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = identifier,
          onValueChange = { identifier = it },
          label = { Text("Folio / Ticker / Plot ID (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = principalText,
          onValueChange = { next ->
            principalText = next
            if (!currentEdited) currentValueText = next
          },
          label = { Text("Initial Principal (${currency.symbol})") },
          placeholder = { Text("0") },
          isError = principalErr,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("asset_principal_input"),
        )

        OutlinedTextField(
          value = currentValueText,
          onValueChange = {
            currentValueText = it
            currentEdited = true
          },
          label = { Text("Current Market Value (${currency.symbol})") },
          placeholder = { Text("0") },
          isError = currentErr,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("asset_value_input"),
        )

        OutlinedTextField(
          value = unitsText,
          onValueChange = { unitsText = it },
          label = { Text("Units / Grams / Shares (optional)") },
          isError = unitsErr,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedButton(
          onClick = { showDatePicker = true },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
          Text("Setup date: ${dateFmt.format(Date(setupDate))}")
        }

        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it.take(250) },
          label = { Text("Notes (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Row(
          modifier = Modifier.fillMaxWidth().clickable { isActive = !isActive },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = isActive, onCheckedChange = { isActive = it })
          Text("Active (include in Net Worth)", style = MaterialTheme.typography.bodyMedium)
        }
      }
    },
    confirmButton = {
      val valid = name.isNotBlank() && !principalErr && !currentErr && !unitsErr &&
        principalPaise != null && currentPaise != null
      Button(
        onClick = {
          if (valid) {
            onSave(
              InvestmentAssetEntity(
                id = initial?.id ?: 0L,
                name = name.trim(),
                sectorType = sectorType,
                subType = subType.trim().ifBlank { sectorType.label },
                institution = institution.trim(),
                identifier = identifier.trim().ifBlank { null },
                setupDate = setupDate,
                initialPrincipalPaise = principalPaise!!,
                currentValuePaise = currentPaise!!,
                units = unitsVal,
                notes = notes.trim().ifBlank { null },
                isActive = isActive,
              ),
            )
          }
        },
        enabled = valid,
        modifier = Modifier.testTag("save_asset_button"),
      ) { Text("Save") }
    },
    dismissButton = {
      Row {
        if (initial != null && onDelete != null) {
          TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = CoralCrimson),
          ) { Text("Delete") }
        }
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )

  if (showDatePicker) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = setupDate)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(onClick = {
          pickerState.selectedDateMillis?.let { picked ->
            val zone = ZoneId.systemDefault()
            val d = Instant.ofEpochMilli(picked).atZone(ZoneId.of("UTC")).toLocalDate()
            setupDate = LocalDateTime.of(d, LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
          }
          showDatePicker = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
    ) { DatePicker(state = pickerState) }
  }
}

@Composable
fun AssetValuationUpdateDialog(
  asset: InvestmentAssetEntity,
  currency: VaultCurrency,
  onDismiss: () -> Unit,
  onSave: (Long) -> Unit,
) {
  var valueText by remember(asset.id) {
    mutableStateOf(CurrencyFormatter.paiseToInputString(asset.currentValuePaise))
  }
  val newPaise = CurrencyFormatter.parseToPaise(valueText)
  val valid = newPaise != null && newPaise >= 0L
  val deltaPaise = (newPaise ?: asset.currentValuePaise) - asset.currentValuePaise

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Update market value") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "${asset.sectorType.icon} ${asset.name}",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
        Text(
          text = "Previous value: ${CurrencyFormatter.formatPaise(asset.currentValuePaise, currency, forceDecimals = true)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = valueText,
          onValueChange = { valueText = it },
          label = { Text("New Value (${currency.symbol})") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("asset_valuation_input"),
        )
        if (valid && deltaPaise != 0L) {
          val sign = if (deltaPaise > 0L) "+" else "−"
          Text(
            text = "Change: $sign${CurrencyFormatter.formatPaise(abs(deltaPaise), currency, forceDecimals = true)}",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (deltaPaise >= 0L) ElectricMint else CoralCrimson,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { if (valid) onSave(newPaise!!) },
        enabled = valid,
        modifier = Modifier.testTag("save_asset_valuation_button"),
      ) { Text("Update") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanAccountEditorDialog(
  initial: LoanAccountEntity?,
  currency: VaultCurrency,
  onDismiss: () -> Unit,
  onSave: (LoanAccountEntity) -> Unit,
  onDelete: (() -> Unit)? = null,
) {
  var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
  var loanType by remember(initial?.id) { mutableStateOf(initial?.loanType ?: LoanType.PERSONAL_LOAN) }
  var institution by remember(initial?.id) { mutableStateOf(initial?.institution ?: "") }
  var accountNumber by remember(initial?.id) { mutableStateOf(initial?.accountNumber ?: "") }
  var sanctionedText by remember(initial?.id) {
    mutableStateOf(
      if (initial != null && initial.totalSanctionedPaise > 0L) {
        CurrencyFormatter.paiseToInputString(initial.totalSanctionedPaise)
      } else "",
    )
  }
  var outstandingText by remember(initial?.id) {
    mutableStateOf(
      if (initial != null) CurrencyFormatter.paiseToInputString(initial.currentOutstandingPaise) else "",
    )
  }
  var outstandingEdited by remember(initial?.id) { mutableStateOf(initial != null) }
  var rateText by remember(initial?.id) {
    mutableStateOf(
      if (initial != null && initial.interestRate > 0.0) initial.interestRate.toString() else "",
    )
  }
  var tenureText by remember(initial?.id) {
    mutableStateOf(initial?.tenureMonths?.toString() ?: "12")
  }
  var emiText by remember(initial?.id) {
    mutableStateOf(
      if (initial != null && initial.emiAmountPaise > 0L) {
        CurrencyFormatter.paiseToInputString(initial.emiAmountPaise)
      } else "",
    )
  }
  var startDate by remember(initial?.id) { mutableLongStateOf(initial?.startDate ?: System.currentTimeMillis()) }
  var notes by remember(initial?.id) { mutableStateOf(initial?.notes ?: "") }
  var isClosed by remember(initial?.id) { mutableStateOf(initial?.isClosed ?: false) }

  var typeExpanded by remember { mutableStateOf(false) }
  var showStartPicker by remember { mutableStateOf(false) }
  val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

  val sanctionedPaise = if (sanctionedText.isBlank()) 0L else CurrencyFormatter.parseToPaise(sanctionedText)
  val outstandingPaise = if (outstandingText.isBlank()) 0L else CurrencyFormatter.parseToPaise(outstandingText)
  val emiPaise = if (emiText.isBlank()) 0L else CurrencyFormatter.parseToPaise(emiText)
  val rateVal = if (rateText.isBlank()) 0.0 else rateText.trim().toDoubleOrNull()
  val tenureVal = tenureText.trim().toIntOrNull()

  val sanctionedErr = sanctionedText.isNotBlank() && (sanctionedPaise == null || sanctionedPaise < 0L)
  val outstandingErr = outstandingText.isNotBlank() && (outstandingPaise == null || outstandingPaise < 0L)
  val emiErr = emiText.isNotBlank() && (emiPaise == null || emiPaise < 0L)
  val rateErr = rateText.isNotBlank() && (rateVal == null || rateVal < 0.0)
  val tenureErr = tenureVal == null || tenureVal <= 0

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial != null) "Edit loan account" else "New loan account") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Loan name") },
          placeholder = { Text("e.g. HDFC Home Loan, Car Loan") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("loan_name_input"),
        )

        ExposedDropdownMenuBox(expanded = typeExpanded, onExpandedChange = { typeExpanded = !typeExpanded }) {
          OutlinedTextField(
            value = "${loanType.icon} ${loanType.label}",
            onValueChange = {},
            readOnly = true,
            label = { Text("Loan type") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth().testTag("loan_type_dropdown"),
          )
          ExposedDropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
            LoanType.entries.forEach { t ->
              DropdownMenuItem(
                text = { Text("${t.icon} ${t.label}") },
                onClick = {
                  loanType = t
                  typeExpanded = false
                },
              )
            }
          }
        }

        OutlinedTextField(
          value = institution,
          onValueChange = { institution = it },
          label = { Text("Lender / Institution") },
          placeholder = { Text("HDFC Bank, SBI, Axis") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = accountNumber,
          onValueChange = { accountNumber = it },
          label = { Text("Loan Account # (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = sanctionedText,
          onValueChange = { next ->
            sanctionedText = next
            if (!outstandingEdited) outstandingText = next
          },
          label = { Text("Sanctioned Principal (${currency.symbol})") },
          placeholder = { Text("0") },
          isError = sanctionedErr,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("loan_sanctioned_input"),
        )

        OutlinedTextField(
          value = outstandingText,
          onValueChange = {
            outstandingText = it
            outstandingEdited = true
          },
          label = { Text("Current Outstanding (${currency.symbol})") },
          placeholder = { Text("0") },
          isError = outstandingErr,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("loan_outstanding_input"),
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = rateText,
            onValueChange = { rateText = it },
            label = { Text("Rate (% p.a.)") },
            placeholder = { Text("8.5") },
            isError = rateErr,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = tenureText,
            onValueChange = { tenureText = it },
            label = { Text("Tenure (mo)") },
            isError = tenureErr,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
        }

        OutlinedTextField(
          value = emiText,
          onValueChange = { emiText = it },
          label = { Text("Monthly EMI (${currency.symbol})") },
          placeholder = { Text("0") },
          isError = emiErr,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedButton(
          onClick = { showStartPicker = true },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
          Text("Start date: ${dateFmt.format(Date(startDate))}")
        }

        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it.take(250) },
          label = { Text("Notes (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Row(
          modifier = Modifier.fillMaxWidth().clickable { isClosed = !isClosed },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = isClosed, onCheckedChange = { isClosed = it })
          Text("Mark loan as closed / settled", style = MaterialTheme.typography.bodyMedium)
        }
      }
    },
    confirmButton = {
      val valid = name.isNotBlank() && !sanctionedErr && !outstandingErr && !emiErr && !rateErr && !tenureErr &&
        sanctionedPaise != null && outstandingPaise != null && emiPaise != null && rateVal != null && tenureVal != null
      Button(
        onClick = {
          if (valid) {
            val resolvedOut = if (isClosed) 0L else outstandingPaise!!
            onSave(
              LoanAccountEntity(
                id = initial?.id ?: 0L,
                name = name.trim(),
                loanType = loanType,
                institution = institution.trim(),
                accountNumber = accountNumber.trim().ifBlank { null },
                totalSanctionedPaise = sanctionedPaise!!,
                currentOutstandingPaise = resolvedOut,
                interestRate = rateVal!!,
                tenureMonths = tenureVal!!,
                startDate = startDate,
                emiAmountPaise = emiPaise!!,
                notes = notes.trim().ifBlank { null },
                isClosed = isClosed || resolvedOut <= 0L && sanctionedPaise > 0L,
              ),
            )
          }
        },
        enabled = valid,
        modifier = Modifier.testTag("save_loan_button"),
      ) { Text("Save") }
    },
    dismissButton = {
      Row {
        if (initial != null && onDelete != null) {
          TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = CoralCrimson),
          ) { Text("Delete") }
        }
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )

  if (showStartPicker) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = startDate)
    DatePickerDialog(
      onDismissRequest = { showStartPicker = false },
      confirmButton = {
        TextButton(onClick = {
          pickerState.selectedDateMillis?.let { picked ->
            val zone = ZoneId.systemDefault()
            val d = Instant.ofEpochMilli(picked).atZone(ZoneId.of("UTC")).toLocalDate()
            startDate = LocalDateTime.of(d, LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
          }
          showStartPicker = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showStartPicker = false }) { Text("Cancel") } },
    ) { DatePicker(state = pickerState) }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsurancePolicyEditorDialog(
  initial: InsurancePolicyEntity?,
  currency: VaultCurrency,
  onDismiss: () -> Unit,
  onSave: (InsurancePolicyEntity) -> Unit,
  onDelete: (() -> Unit)? = null,
) {
  val now = remember { System.currentTimeMillis() }
  val oneYearLater = remember(now) {
    val zone = ZoneId.systemDefault()
    Instant.ofEpochMilli(now).atZone(zone).plusYears(1).toInstant().toEpochMilli()
  }

  var policyName by remember(initial?.id) { mutableStateOf(initial?.policyName ?: "") }
  var insuranceType by remember(initial?.id) { mutableStateOf(initial?.insuranceType ?: InsuranceType.HEALTH) }
  var provider by remember(initial?.id) { mutableStateOf(initial?.provider ?: "") }
  var policyNumber by remember(initial?.id) { mutableStateOf(initial?.policyNumber ?: "") }
  var sumAssuredText by remember(initial?.id) {
    mutableStateOf(
      if (initial != null && initial.sumAssuredPaise > 0L) {
        CurrencyFormatter.paiseToInputString(initial.sumAssuredPaise)
      } else "",
    )
  }
  var premiumText by remember(initial?.id) {
    mutableStateOf(
      if (initial != null && initial.premiumAmountPaise > 0L) {
        CurrencyFormatter.paiseToInputString(initial.premiumAmountPaise)
      } else "",
    )
  }
  var frequency by remember(initial?.id) { mutableStateOf(initial?.premiumFrequency ?: PremiumFrequency.ANNUALLY) }
  var startDate by remember(initial?.id) { mutableLongStateOf(initial?.startDate ?: now) }
  var dueDate by remember(initial?.id) { mutableLongStateOf(initial?.dueDate ?: now) }
  var expiryDate by remember(initial?.id) { mutableLongStateOf(initial?.expiryDate ?: oneYearLater) }
  var notes by remember(initial?.id) { mutableStateOf(initial?.notes ?: "") }
  var isActive by remember(initial?.id) { mutableStateOf(initial?.isActive ?: true) }

  var typeExpanded by remember { mutableStateOf(false) }
  var freqExpanded by remember { mutableStateOf(false) }
  var pickingDateTarget by remember { mutableStateOf<String?>(null) } // "start" | "due" | "expiry"
  val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

  val sumAssuredPaise = if (sumAssuredText.isBlank()) 0L else CurrencyFormatter.parseToPaise(sumAssuredText)
  val premiumPaise = if (premiumText.isBlank()) 0L else CurrencyFormatter.parseToPaise(premiumText)
  val sumErr = sumAssuredText.isNotBlank() && (sumAssuredPaise == null || sumAssuredPaise < 0L)
  val premErr = premiumText.isNotBlank() && (premiumPaise == null || premiumPaise < 0L)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial != null) "Edit insurance policy" else "New insurance policy") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = policyName,
          onValueChange = { policyName = it },
          label = { Text("Policy name") },
          placeholder = { Text("e.g. HDFC Ergo Optima, LIC Term") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("policy_name_input"),
        )

        ExposedDropdownMenuBox(expanded = typeExpanded, onExpandedChange = { typeExpanded = !typeExpanded }) {
          OutlinedTextField(
            value = "${insuranceType.icon} ${insuranceType.label}",
            onValueChange = {},
            readOnly = true,
            label = { Text("Policy type") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth().testTag("policy_type_dropdown"),
          )
          ExposedDropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
            InsuranceType.entries.forEach { t ->
              DropdownMenuItem(
                text = { Text("${t.icon} ${t.label}") },
                onClick = {
                  insuranceType = t
                  typeExpanded = false
                },
              )
            }
          }
        }

        OutlinedTextField(
          value = provider,
          onValueChange = { provider = it },
          label = { Text("Insurer / Provider") },
          placeholder = { Text("HDFC Ergo, Max Life, Star Health") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = policyNumber,
          onValueChange = { policyNumber = it },
          label = { Text("Policy number") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = sumAssuredText,
          onValueChange = { sumAssuredText = it },
          label = { Text("Sum Assured / Cover (${currency.symbol})") },
          placeholder = { Text("0") },
          isError = sumErr,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("policy_sum_assured_input"),
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = premiumText,
            onValueChange = { premiumText = it },
            label = { Text("Premium (${currency.symbol})") },
            placeholder = { Text("0") },
            isError = premErr,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f).testTag("policy_premium_input"),
          )
          ExposedDropdownMenuBox(
            expanded = freqExpanded,
            onExpandedChange = { freqExpanded = !freqExpanded },
            modifier = Modifier.weight(1f),
          ) {
            OutlinedTextField(
              value = frequency.label,
              onValueChange = {},
              readOnly = true,
              label = { Text("Frequency") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = freqExpanded) },
              modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = freqExpanded, onDismissRequest = { freqExpanded = false }) {
              PremiumFrequency.entries.forEach { f ->
                DropdownMenuItem(
                  text = { Text(f.label) },
                  onClick = {
                    frequency = f
                    freqExpanded = false
                  },
                )
              }
            }
          }
        }

        OutlinedButton(onClick = { pickingDateTarget = "due" }, modifier = Modifier.fillMaxWidth()) {
          Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
          Text("Next premium due: ${dateFmt.format(Date(dueDate))}")
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = { pickingDateTarget = "start" }, modifier = Modifier.weight(1f)) {
            Text("Start: ${dateFmt.format(Date(startDate))}", maxLines = 1)
          }
          OutlinedButton(onClick = { pickingDateTarget = "expiry" }, modifier = Modifier.weight(1f)) {
            Text("Expiry: ${dateFmt.format(Date(expiryDate))}", maxLines = 1)
          }
        }

        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it.take(250) },
          label = { Text("Notes (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Row(
          modifier = Modifier.fillMaxWidth().clickable { isActive = !isActive },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = isActive, onCheckedChange = { isActive = it })
          Text("Active policy", style = MaterialTheme.typography.bodyMedium)
        }
      }
    },
    confirmButton = {
      val valid = policyName.isNotBlank() && !sumErr && !premErr && sumAssuredPaise != null && premiumPaise != null
      Button(
        onClick = {
          if (valid) {
            onSave(
              InsurancePolicyEntity(
                id = initial?.id ?: 0L,
                policyName = policyName.trim(),
                insuranceType = insuranceType,
                provider = provider.trim(),
                policyNumber = policyNumber.trim(),
                sumAssuredPaise = sumAssuredPaise!!,
                premiumAmountPaise = premiumPaise!!,
                premiumFrequency = frequency,
                startDate = startDate,
                dueDate = dueDate,
                expiryDate = expiryDate,
                lastPaidDate = initial?.lastPaidDate,
                notes = notes.trim().ifBlank { null },
                isActive = isActive,
              ),
            )
          }
        },
        enabled = valid,
        modifier = Modifier.testTag("save_policy_button"),
      ) { Text("Save") }
    },
    dismissButton = {
      Row {
        if (initial != null && onDelete != null) {
          TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = CoralCrimson),
          ) { Text("Delete") }
        }
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )

  pickingDateTarget?.let { target ->
    val currentMs = when (target) {
      "start" -> startDate
      "due" -> dueDate
      else -> expiryDate
    }
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = currentMs)
    DatePickerDialog(
      onDismissRequest = { pickingDateTarget = null },
      confirmButton = {
        TextButton(onClick = {
          pickerState.selectedDateMillis?.let { picked ->
            val zone = ZoneId.systemDefault()
            val d = Instant.ofEpochMilli(picked).atZone(ZoneId.of("UTC")).toLocalDate()
            val ms = LocalDateTime.of(d, LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
            when (target) {
              "start" -> startDate = ms
              "due" -> dueDate = ms
              "expiry" -> expiryDate = ms
            }
          }
          pickingDateTarget = null
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { pickingDateTarget = null }) { Text("Cancel") } },
    ) { DatePicker(state = pickerState) }
  }
}
