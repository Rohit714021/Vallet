/**
 * Vault - Pure JS Unit Test Suite (Tests.gs)
 * Run `runUnitTests()` in Apps Script editor or via Node.js.
 */

function assertEq_(actual, expected, label) {
  if (actual !== expected) {
    throw new Error('FAIL [' + label + ']: expected ' + JSON.stringify(expected) + ', got ' + JSON.stringify(actual));
  }
}

function assertClose_(actual, expected, tol, label) {
  if (Math.abs(actual - expected) > tol) {
    throw new Error('FAIL [' + label + ']: expected ~' + expected + ', got ' + actual);
  }
}

function assertTrue_(cond, label) {
  if (!cond) throw new Error('FAIL [' + label + ']: expected truthy');
}

function runUnitTests() {
  const results = [];
  function test(name, fn) {
    fn();
    results.push('PASS: ' + name);
  }

  test('Money formatting: 2 decimals, >100% budget cap, uncapped ROI', function () {
    assertEq_(MoneyUtil.parsePaise('₹1,234.50'), 123450, 'parsePaise');
    assertEq_(MoneyUtil.formatBudgetPct(125.4, 0), '>100%', 'budget cap');
    assertEq_(MoneyUtil.formatBudgetPct(80, 0), '80%', 'budget ok');
    assertEq_(MoneyUtil.formatPct(142.36, 1, true), '+142.4%', 'uncapped ROI');
  });

  test('LedgerEngine: balances, normalized splits, pairwise dues', function () {
    const snap = {
      Entities: [
        { id: 1, name: 'Me', isSelf: true, openingDuePaise: 0 },
        { id: 2, name: 'Alex', isSelf: false, openingDuePaise: 0 }
      ],
      Accounts: [{ id: 10, name: 'HDFC', kind: 'BANK', ownerPersonId: 1, openingBalancePaise: 500000, isEmergencyFund: true }],
      Categories: [{ id: 1, name: 'Expense', type: 'EXPENSE' }],
      SubCategories: [{ id: 1, categoryId: 1, name: 'Food', needWant: 'NEED' }],
      Transactions: [{ id: 1, timestamp: '2026-05-01T12:00', amountPaise: 100000, subCategoryId: 1, fromAccountId: 10, personId: 1 }],
      TransactionSplits: [
        { id: 1, transactionId: 1, personId: 1, sharePaise: 40000 },
        { id: 2, transactionId: 1, personId: 2, sharePaise: 60000 }
      ]
    };
    const bal = LedgerEngine.balances(snap);
    assertEq_(bal[10], 400000, 'balance after split expense');
    const dues = LedgerEngine.dues(snap);
    assertEq_(dues.length, 1, 'one net due');
    assertEq_(dues[0].debtorId, 2, 'Alex owes');
    assertEq_(dues[0].amountPaise, 60000, 'due amount');
    assertEq_(BudgetEngine.counted(snap, snap.Transactions[0]), 40000, 'my share counted');
  });

  test('ConsoleEngine: asset deltas, loan auto-close, insurance rollover', function () {
    const asset = { id: 1, name: 'Index Fund', sectorType: 'EQUITIES', initialPrincipalPaise: 5000000, currentValuePaise: 5000000, isActive: true };
    const bought = ConsoleEngine.applyAssetDelta(asset, 'BUY', 1000000, false);
    assertEq_(bought.currentValuePaise, 6000000, 'asset BUY');
    const div = ConsoleEngine.applyAssetDelta(bought, 'DIVIDEND', 200000, false);
    assertEq_(div.currentValuePaise, 6000000, 'DIVIDEND preserves valuation');
    const sold = ConsoleEngine.applyAssetDelta(div, 'SELL', 1500000, false);
    assertEq_(sold.currentValuePaise, 4500000, 'asset SELL');
    const reverted = ConsoleEngine.applyAssetDelta(sold, 'SELL', 1500000, true);
    assertEq_(reverted.currentValuePaise, 6000000, 'asset revert');

    const loan = { id: 1, name: 'Car Loan', totalSanctionedPaise: 1000000, currentOutstandingPaise: 200000, isClosed: false };
    const afterInt = ConsoleEngine.applyLoanDelta(loan, 'EMI_INTEREST', 50000, false);
    assertEq_(afterInt.currentOutstandingPaise, 200000, 'interest keeps principal');
    const closed = ConsoleEngine.applyLoanDelta(afterInt, 'EMI_PRINCIPAL', 200000, false);
    assertEq_(closed.currentOutstandingPaise, 0, 'principal zero');
    assertTrue_(closed.isClosed, 'loan auto-closes');
    const reopened = ConsoleEngine.applyLoanDelta(closed, 'EMI_PRINCIPAL', 200000, true);
    assertEq_(reopened.isClosed, false, 'revert reopens');

    assertEq_(ConsoleEngine.nextPremiumDueDate('2026-01-31T09:00', 'MONTHLY'), '2026-02-28T09:00', 'month-end rollover');
    assertEq_(ConsoleEngine.nextPremiumDueDate('2026-01-31T09:00', 'QUARTERLY'), '2026-04-30T09:00', 'quarterly rollover');
    const pol = { premiumAmountPaise: 500000, premiumFrequency: 'QUARTERLY', isActive: true, dueDate: '2026-01-31T09:00' };
    assertEq_(ConsoleEngine.annualizedPremiumPaise(pol), 2000000, 'annualized quarterly');
  });

  test('PortfolioEngine: Net Worth live & historical replay without double counting', function () {
    const snap = {
      Entities: [{ id: 1, name: 'Me', isSelf: true, openingDuePaise: 0 }],
      Accounts: [{ id: 10, name: 'Bank', kind: 'BANK', ownerPersonId: 1, openingBalancePaise: 10000000, isEmergencyFund: true }],
      Categories: [
        { id: 1, name: 'Investment', type: 'INVESTMENT' },
        { id: 2, name: 'Loans', type: 'LOAN' }
      ],
      SubCategories: [
        { id: 1, categoryId: 1, name: 'Mutual Funds' },
        { id: 2, categoryId: 2, name: 'EMI' }
      ],
      InvestmentAssets: [{ id: 1, name: 'Nifty 50', sectorType: 'EQUITIES', setupDate: '2026-01-01T00:00', initialPrincipalPaise: 2000000, currentValuePaise: 4200000, isActive: true }],
      LoanAccounts: [{ id: 2, name: 'Home Loan', startDate: '2026-01-01T00:00', totalSanctionedPaise: 5000000, currentOutstandingPaise: 3500000, isClosed: false }],
      InsurancePolicies: [],
      Transactions: [
        { id: 1, timestamp: '2026-02-01T10:00', amountPaise: 1000000, subCategoryId: 1, fromAccountId: 10, personId: 1, linkedAssetId: 1, transactionNature: 'BUY' },
        { id: 2, timestamp: '2026-03-01T10:00', amountPaise: 1500000, subCategoryId: 2, fromAccountId: 10, personId: 1, linkedLoanId: 2, transactionNature: 'EMI_PRINCIPAL' }
      ],
      TransactionSplits: []
    };
    const live = PortfolioEngine.netWorth(snap, null);
    assertEq_(live.cashPaise, 7500000, 'live cash');
    assertEq_(live.consoleAssetsPaise, 4200000, 'live console assets');
    assertEq_(live.consoleLoanDebtPaise, 3500000, 'live console debt');
    assertEq_(live.netWorthPaise, 8200000, 'live net worth');

    const mid = PortfolioEngine.netWorth(snap, '2026-02-15T23:59');
    assertEq_(mid.cashPaise, 9000000, 'historical cash');
    assertEq_(mid.consoleAssetsPaise, 3000000, 'historical asset replay');
    assertEq_(mid.consoleLoanDebtPaise, 5000000, 'historical debt replay');
    assertEq_(mid.netWorthPaise, 7000000, 'historical net worth');
  });

  test('BudgetEngine: Current Income separate from Budget Pool (prev month)', function () {
    const snap = {
      Entities: [{ id: 1, name: 'Me', isSelf: true }],
      Accounts: [{ id: 10, name: 'Bank', kind: 'BANK', ownerPersonId: 1, openingBalancePaise: 0, isEmergencyFund: true }],
      Categories: [
        { id: 1, name: 'Salary', type: 'INCOME', sortOrder: 0 },
        { id: 2, name: 'Expense', type: 'EXPENSE', sortOrder: 1 }
      ],
      SubCategories: [
        { id: 1, categoryId: 1, name: 'Corporate', needWant: 'NEED' },
        { id: 2, categoryId: 2, name: 'Food', needWant: 'NEED', monthlyBudgetPaise: 200000 }
      ],
      Transactions: [
        { id: 1, timestamp: '2026-04-28T09:00', amountPaise: 5000000, subCategoryId: 1, toAccountId: 10, personId: 1 },
        { id: 2, timestamp: '2026-05-05T09:00', amountPaise: 6000000, subCategoryId: 1, toAccountId: 10, personId: 1 },
        { id: 3, timestamp: '2026-05-10T13:00', amountPaise: 250000, subCategoryId: 2, fromAccountId: 10, personId: 1 }
      ],
      TransactionSplits: [],
      LoanAccounts: [],
      InvestmentAssets: [],
      InsurancePolicies: []
    };
    const rep = BudgetEngine.monthReport(snap, '2026-05', { savingsTargetPct: 20 });
    assertEq_(rep.currentIncomePaise, 6000000, 'current month income');
    assertEq_(rep.budgetPoolPaise, 5000000, 'budget pool = prev month income');
    assertEq_(rep.warnings.length, 1, 'Food overspent alert');
  });

  test('CSV: formula escaping, E: prefix -> important, insurance round-trip', function () {
    assertEq_(csvEscapeCell_('=SUM(A1)'), '"\'=SUM(A1)"', 'formula escape');
    const snap = {
      Entities: [{ id: 1, name: 'Me', isSelf: true, openingDuePaise: 0 }],
      Accounts: [{ id: 1, name: 'HDFC', kind: 'BANK', ownerPersonId: 1, openingBalancePaise: 0 }],
      Categories: [{ id: 1, name: 'Insurance', type: 'INSURANCE', sortOrder: 0 }],
      SubCategories: [{ id: 1, categoryId: 1, name: 'Health', needWant: 'NEED' }],
      Transactions: [],
      TransactionSplits: []
    };
    const csv = 'Date,Amount,Entity,From,To,Category,Sub category,Type,Description,Important\n' +
      '2026-05-01 10:00,1500.50,Me,HDFC,,Insurance,Health,INSURANCE,E: Hospital premium,No';
    const imported = applyCsvImportToSnapshot_(snap, csv, 'update');
    assertEq_(imported, 1, 'imported count');
    assertTrue_(snap.Transactions[0].important, 'E: prefix marks important');
    assertEq_(snap.Transactions[0].note, 'Hospital premium', 'E: prefix stripped');
    const exported = buildCsvFromSnapshot_(snap, '', '');
    assertTrue_(exported.indexOf('INSURANCE') >= 0, 'exports INSURANCE');
  });

  test('FinanceCalculators: safe parser (no eval), SIP step-up, Loan prepayment', function () {
    assertEq_(FinanceCalculators.evaluateExpression('(100+200)*10%').formatted, '30', 'percent expr');
    assertEq_(FinanceCalculators.evaluateExpression('10/0').ok, false, 'div by zero');
    assertEq_(FinanceCalculators.evaluateExpression('12+').ok, false, 'syntax error');
    const sip = FinanceCalculators.sip(5000, 12, 10, 0);
    assertTrue_(sip.maturityPaise > sip.investedPaise, 'SIP grows');
    const loan = FinanceCalculators.loanEmi(500000, 9.5, 60, 2000);
    assertTrue_(loan.interestSavedPaise > 0 && loan.monthsSaved > 0, 'prepayment saves interest & time');
  });

  test('ConsoleEngine.bankSummary: liquid, due, emergency fund & % share', function () {
    const snap = {
      Entities: [{ id: 1, name: 'Me', isSelf: true }],
      Accounts: [
        { id: 1, name: 'HDFC', kind: 'BANK', ownerPersonId: 1, openingBalancePaise: 750000, isEmergencyFund: true },
        { id: 2, name: 'SBI', kind: 'BANK', ownerPersonId: 1, openingBalancePaise: 250000, isEmergencyFund: false },
        { id: 3, name: 'Card', kind: 'CREDIT_CARD', ownerPersonId: 1, openingBalancePaise: -100000, isEmergencyFund: false }
      ],
      Transactions: [],
      TransactionSplits: []
    };
    const bs = ConsoleEngine.bankSummary(snap);
    assertEq_(bs.totalPositivePaise, 1000000, 'total positive');
    assertEq_(bs.totalDuePaise, 100000, 'total card due');
    assertEq_(bs.emergencyFundPaise, 750000, 'emergency fund');
    assertEq_(bs.accounts[0].account.name, 'HDFC', 'top account sorted');
    assertClose_(bs.accounts[0].sharePct, 75, 0.01, 'HDFC 75% share');
    assertClose_(bs.accounts[1].sharePct, 25, 0.01, 'SBI 25% share');
    assertClose_(bs.accounts[2].sharePct, 100, 0.01, 'Card 100% of due');
  });

  test('BulkUpdateEngine: exact description + time range match, patch, split guard & asset delta', function () {
    const snap = {
      Entities: [{ id: 1, name: 'Me', isSelf: true }, { id: 2, name: 'Vendor', isSelf: false }],
      Accounts: [
        { id: 1, name: 'HDFC', kind: 'BANK', ownerPersonId: 1, openingBalancePaise: 1000000 },
        { id: 2, name: 'ICICI', kind: 'BANK', ownerPersonId: 1, openingBalancePaise: 500000 }
      ],
      Categories: [
        { id: 1, name: 'Food', type: 'EXPENSE' },
        { id: 2, name: 'Investment', type: 'INVESTMENT' }
      ],
      SubCategories: [
        { id: 10, categoryId: 1, name: 'Coffee' },
        { id: 11, categoryId: 1, name: 'Dining' },
        { id: 20, categoryId: 2, name: 'SIP' }
      ],
      InvestmentAssets: [{ id: 100, name: 'Nifty 50', currentValuePaise: 500000 }],
      LoanAccounts: [],
      InsurancePolicies: [],
      Transactions: [
        { id: 1, timestamp: '2026-01-10T09:00', amountPaise: 25000, subCategoryId: 10, fromAccountId: 1, toAccountId: null, personId: 1, important: false, note: 'Starbucks' },
        { id: 2, timestamp: '2026-01-15T18:30', amountPaise: 30000, subCategoryId: 10, fromAccountId: 1, toAccountId: null, personId: 1, important: false, note: '  starbucks ' },
        { id: 3, timestamp: '2026-02-01T09:00', amountPaise: 40000, subCategoryId: 10, fromAccountId: 1, toAccountId: null, personId: 1, important: false, note: 'Starbucks' },
        { id: 4, timestamp: '2026-01-12T10:00', amountPaise: 100000, subCategoryId: 20, fromAccountId: 1, toAccountId: null, personId: 1, important: false, note: 'Monthly SIP', linkedAssetId: 100, transactionNature: 'BUY' },
        { id: 5, timestamp: '2026-01-20T10:00', amountPaise: 100000, subCategoryId: 20, fromAccountId: 1, toAccountId: null, personId: 1, important: false, note: 'Monthly SIP', linkedAssetId: 100, transactionNature: 'BUY' }
      ],
      TransactionSplits: [
        { id: 1, transactionId: 3, personId: 1, sharePaise: 20000 },
        { id: 2, transactionId: 3, personId: 2, sharePaise: 20000 }
      ]
    };
    const m = BulkUpdateEngine.match(snap, { description: 'STARBUCKS', fromAt: '2026-01-01', toAt: '2026-01-31' });
    assertEq_(m.error, null, 'no match error');
    assertEq_(m.rows.length, 2, 'matches 2 trimmed case-insensitive rows in range');
    assertEq_(m.totalPaise, 55000, 'matched total');

    const bad = BulkUpdateEngine.plan(snap, { description: 'Starbucks', fromAt: '2026-02-01', toAt: '2026-02-28' }, { amountText: '500' });
    assertTrue_(!!bad.error && bad.error.indexOf('split') >= 0, 'guards split amount update');

    const plan = BulkUpdateEngine.plan(snap, { description: 'starbucks', fromAt: '2026-01-01T00:00', toAt: '2026-01-31T23:59' }, {
      newNote: 'Cafe Coffee', subCategoryId: '11', fromAccountId: '2', amountText: '350.00', important: 'true'
    });
    assertEq_(plan.error, null, 'plan succeeds');
    assertEq_(plan.count, 2, 'updated 2 rows');
    const u1 = plan.nextTransactions.find(function (t) { return t.id === 1; });
    assertEq_(u1.note, 'Cafe Coffee', 'note updated');
    assertEq_(u1.subCategoryId, 11, 'subCategory updated');
    assertEq_(u1.fromAccountId, 2, 'fromAccount updated');
    assertEq_(u1.amountPaise, 35000, 'amount updated');
    assertTrue_(u1.important, 'important marked');
    const untouched = plan.nextTransactions.find(function (t) { return t.id === 3; });
    assertEq_(untouched.note, 'Starbucks', 'out-of-range row untouched');

    const assetPlan = BulkUpdateEngine.plan(snap, { description: 'Monthly SIP', fromAt: '2026-01-01', toAt: '2026-01-31' }, { amountText: '1500' });
    assertEq_(assetPlan.error, null, 'asset plan ok');
    assertTrue_(assetPlan.assetsDirty, 'assets marked dirty');
    assertEq_(assetPlan.nextAssets[0].currentValuePaise, 600000, 'asset delta accumulated (+500 * 2)');

    // Linking existing Investment/Loan/Insurance entries without changing amount
    const linkSnap = {
      Entities: [{ id: 1, name: 'Me', isSelf: true }],
      Accounts: [{ id: 1, name: 'HDFC', kind: 'BANK', ownerPersonId: 1, openingBalancePaise: 1000000 }],
      Categories: [
        { id: 1, name: 'Inv', type: 'INVESTMENT' },
        { id: 2, name: 'Loan', type: 'LOAN' },
        { id: 3, name: 'Insurance', type: 'INSURANCE' }
      ],
      SubCategories: [
        { id: 10, categoryId: 1, name: 'SIP' },
        { id: 20, categoryId: 2, name: 'Home EMI' },
        { id: 30, categoryId: 3, name: 'Term' }
      ],
      InvestmentAssets: [{ id: 10, name: 'PPF', currentValuePaise: 200000 }],
      LoanAccounts: [{ id: 20, name: 'Home Loan', currentOutstandingPaise: 500000, isClosed: false }],
      InsurancePolicies: [{ id: 30, policyName: 'Term Life', premiumFrequency: 'ANNUALLY', dueDate: '2026-03-01T09:00', lastPaidDate: '' }],
      Transactions: [
        { id: 1, timestamp: '2026-01-05T10:00', amountPaise: 50000, subCategoryId: 10, fromAccountId: 1, toAccountId: null, personId: 1, note: 'PPF Deposit' },
        { id: 2, timestamp: '2026-02-05T10:00', amountPaise: 50000, subCategoryId: 10, fromAccountId: 1, toAccountId: null, personId: 1, note: 'PPF Deposit' },
        { id: 3, timestamp: '2026-01-10T10:00', amountPaise: 100000, subCategoryId: 20, fromAccountId: 1, toAccountId: null, personId: 1, note: 'EMI Pay', loanDirection: 'GIVE' },
        { id: 4, timestamp: '2026-02-10T10:00', amountPaise: 100000, subCategoryId: 20, fromAccountId: 1, toAccountId: null, personId: 1, note: 'EMI Pay', loanDirection: 'GIVE' },
        { id: 5, timestamp: '2025-03-01T09:00', amountPaise: 150000, subCategoryId: 30, fromAccountId: 1, toAccountId: null, personId: 1, note: 'Term Premium' },
        { id: 6, timestamp: '2026-03-01T09:00', amountPaise: 150000, subCategoryId: 30, fromAccountId: 1, toAccountId: null, personId: 1, note: 'Term Premium' }
      ],
      TransactionSplits: []
    };
    const invLink = BulkUpdateEngine.plan(linkSnap, { description: 'PPF Deposit', fromAt: '2026-01-01', toAt: '2026-02-28' }, { linkedAssetId: '10', transactionNature: 'CONTRIBUTION' });
    assertEq_(invLink.error, null, 'inv link ok');
    assertTrue_(invLink.assetsDirty, 'inv link updates asset');
    assertEq_(invLink.nextAssets[0].currentValuePaise, 300000, 'asset increased by 2 linked contributions');

    const loanLink = BulkUpdateEngine.plan(linkSnap, { description: 'EMI Pay', fromAt: '2026-01-01', toAt: '2026-02-28' }, { linkedLoanId: '20', transactionNature: 'EMI_PRINCIPAL' });
    assertEq_(loanLink.error, null, 'loan link ok');
    assertTrue_(loanLink.loansDirty, 'loan link updates loan');
    assertEq_(loanLink.nextLoans[0].currentOutstandingPaise, 300000, 'loan reduced by 2 linked EMI principals');

    const polLink = BulkUpdateEngine.plan(linkSnap, { description: 'Term Premium', fromAt: '2025-01-01', toAt: '2026-12-31' }, { linkedInsuranceId: '30', transactionNature: 'PREMIUM_PAYMENT' });
    assertEq_(polLink.error, null, 'policy link ok');
    assertTrue_(polLink.policiesDirty, 'policy link updates policy');
    assertEq_(polLink.nextPolicies[0].lastPaidDate, '2026-03-01T09:00', 'policy uses latest paid date');
    assertEq_(polLink.nextPolicies[0].dueDate, '2027-03-01T09:00', 'policy dueDate rolls once instead of twice');
  });

  const summary = 'All ' + results.length + ' tests passed:\n' + results.join('\n');
  if (typeof Logger !== 'undefined') Logger.log(summary);
  return summary;
}
