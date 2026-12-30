/**
 * Vault - Web App Entrypoint & RPC API (Code.gs)
 * Deploy as Web App: Execute as "Me", Who has access "Only myself".
 */

function doGet() {
  const tpl = HtmlService.createTemplateFromFile('Index');
  return tpl.evaluate()
    .setTitle('Vault · Personal Finance')
    .setXFrameOptionsMode(HtmlService.XFrameOptionsMode.DEFAULT)
    .addMetaTag('viewport', 'width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no');
}

function include(filename) {
  return HtmlService.createHtmlOutputFromFile(filename).getContent();
}

/* ---------- Settings & SHA-256 Salted PIN Auth ---------- */

function getSettings_() {
  const raw = PropertiesService.getUserProperties().getProperty('vault_settings');
  const defaults = {
    theme: 'dark',
    currencySymbol: '₹',
    savingsTargetPct: 20,
    wantsLimitPct: 30,
    emergencyMonths: 6,
    pinEnabled: false,
    lastAccountId: null
  };
  if (!raw) return defaults;
  try {
    return Object.assign({}, defaults, JSON.parse(raw), { theme: 'dark' });
  } catch (_) {
    return defaults;
  }
}

function saveSettings(patch) {
  const cur = getSettings_();
  const next = Object.assign({}, cur, {
    theme: 'dark', // Black mode is permanent
    savingsTargetPct: patch && patch.savingsTargetPct != null ? Math.max(0, Math.min(100, Number(patch.savingsTargetPct) || 0)) : cur.savingsTargetPct,
    wantsLimitPct: patch && patch.wantsLimitPct != null ? Math.max(0, Math.min(100, Number(patch.wantsLimitPct) || 0)) : cur.wantsLimitPct,
    emergencyMonths: patch && patch.emergencyMonths != null ? Math.max(0, Math.min(60, Number(patch.emergencyMonths) || 0)) : cur.emergencyMonths,
    lastAccountId: patch && patch.lastAccountId !== undefined ? patch.lastAccountId : cur.lastAccountId
  });
  PropertiesService.getUserProperties().setProperty('vault_settings', JSON.stringify(next));
  return next;
}

function computeSaltedSha256_(pin, salt) {
  const bytes = Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256, String(salt) + ':' + String(pin), Utilities.Charset.UTF_8);
  return bytes.map(function (b) { return ((b + 256) % 256).toString(16).padStart(2, '0'); }).join('');
}

function setAppPin(pin) {
  const clean = String(pin || '').trim();
  if (!/^\d{4,8}$/.test(clean)) throw new Error('PIN must be 4 to 8 digits.');
  const props = PropertiesService.getUserProperties();
  const salt = Utilities.getUuid();
  const hash = computeSaltedSha256_(clean, salt);
  props.setProperty('vault_pin_salt', salt);
  props.setProperty('vault_pin_hash', hash);
  const s = getSettings_();
  s.pinEnabled = true;
  props.setProperty('vault_settings', JSON.stringify(s));
  return { ok: true, pinEnabled: true };
}

function verifyAppPin(pin) {
  const props = PropertiesService.getUserProperties();
  const s = getSettings_();
  if (!s.pinEnabled) return { ok: true };
  const salt = props.getProperty('vault_pin_salt');
  const storedHash = props.getProperty('vault_pin_hash');
  if (!salt || !storedHash) return { ok: true };
  const computed = computeSaltedSha256_(String(pin || '').trim(), salt);
  return { ok: computed === storedHash };
}

function disableAppPin(currentPin) {
  const check = verifyAppPin(currentPin);
  if (!check.ok) throw new Error('Incorrect current PIN.');
  const props = PropertiesService.getUserProperties();
  props.deleteProperty('vault_pin_salt');
  props.deleteProperty('vault_pin_hash');
  const s = getSettings_();
  s.pinEnabled = false;
  props.setProperty('vault_settings', JSON.stringify(s));
  return { ok: true, pinEnabled: false };
}

/* ---------- Bootstrap ---------- */

function getBootstrapData() {
  const ss = getSpreadsheet_();
  if (!ss.getSheetByName('Entities')) {
    setupDatabase();
  }
  const snap = getSnapshot_();
  const settings = getSettings_();
  return {
    snapshot: snap,
    settings: settings,
    triggerActive: isDailyTriggerActive_()
  };
}

/* ---------- Transactions (Atomic Console Delta Updates) ---------- */

function saveTransaction(tx, splits) {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    const normalizedSplits = Array.isArray(splits) && splits.length
      ? splits.map(function (s) { return { personId: Number(s.personId), sharePaise: Math.round(Number(s.sharePaise) || 0) }; })
      : [];

    const err = LedgerEngine.validate(snap, tx, normalizedSplits);
    if (err) throw new Error(err);

    const prevTx = tx.id ? snap.Transactions.find(function (t) { return Number(t.id) === Number(tx.id); }) : null;
    const savedTx = upsertRow_(snap.Transactions, Object.assign({}, tx, {
      amountPaise: Math.round(Number(tx.amountPaise)),
      subCategoryId: Number(tx.subCategoryId),
      fromAccountId: tx.fromAccountId ? Number(tx.fromAccountId) : null,
      toAccountId: tx.toAccountId ? Number(tx.toAccountId) : null,
      personId: Number(tx.personId),
      loanPersonId: tx.loanPersonId ? Number(tx.loanPersonId) : null,
      linkedAssetId: tx.linkedAssetId ? Number(tx.linkedAssetId) : null,
      linkedLoanId: tx.linkedLoanId ? Number(tx.linkedLoanId) : null,
      linkedInsuranceId: tx.linkedInsuranceId ? Number(tx.linkedInsuranceId) : null
    }));

    // Replace splits for this transaction (normalized table)
    const remainingSplits = snap.TransactionSplits.filter(function (s) { return Number(s.transactionId) !== Number(savedTx.id); });
    normalizedSplits.forEach(function (sp) {
      remainingSplits.push({
        id: nextId_(remainingSplits),
        transactionId: savedTx.id,
        personId: sp.personId,
        sharePaise: sp.sharePaise
      });
    });

    // Atomic Console deltas: revert previous, apply next
    let assetsDirty = false, loansDirty = false, policiesDirty = false;
    if (prevTx) {
      if (prevTx.linkedAssetId) {
        const idx = snap.InvestmentAssets.findIndex(function (a) { return Number(a.id) === Number(prevTx.linkedAssetId); });
        if (idx >= 0) {
          snap.InvestmentAssets[idx] = ConsoleEngine.applyAssetDelta(snap.InvestmentAssets[idx], prevTx.transactionNature, prevTx.amountPaise, true);
          assetsDirty = true;
        }
      }
      if (prevTx.linkedLoanId) {
        const idx = snap.LoanAccounts.findIndex(function (l) { return Number(l.id) === Number(prevTx.linkedLoanId); });
        if (idx >= 0) {
          snap.LoanAccounts[idx] = ConsoleEngine.applyLoanDelta(snap.LoanAccounts[idx], prevTx.transactionNature, prevTx.amountPaise, true);
          loansDirty = true;
        }
      }
    }
    if (savedTx.linkedAssetId) {
      const idx = snap.InvestmentAssets.findIndex(function (a) { return Number(a.id) === Number(savedTx.linkedAssetId); });
      if (idx >= 0) {
        snap.InvestmentAssets[idx] = ConsoleEngine.applyAssetDelta(snap.InvestmentAssets[idx], savedTx.transactionNature, savedTx.amountPaise, false);
        assetsDirty = true;
      }
    }
    if (savedTx.linkedLoanId) {
      const idx = snap.LoanAccounts.findIndex(function (l) { return Number(l.id) === Number(savedTx.linkedLoanId); });
      if (idx >= 0) {
        snap.LoanAccounts[idx] = ConsoleEngine.applyLoanDelta(snap.LoanAccounts[idx], savedTx.transactionNature, savedTx.amountPaise, false);
        loansDirty = true;
      }
    }
    if (savedTx.linkedInsuranceId && (!prevTx || Number(prevTx.linkedInsuranceId) !== Number(savedTx.linkedInsuranceId))) {
      const idx = snap.InsurancePolicies.findIndex(function (p) { return Number(p.id) === Number(savedTx.linkedInsuranceId); });
      if (idx >= 0) {
        snap.InsurancePolicies[idx] = ConsoleEngine.applyInsurancePayment(snap.InsurancePolicies[idx], savedTx.timestamp);
        policiesDirty = true;
      }
    }

    writeTable_(ss, 'Transactions', snap.Transactions);
    writeTable_(ss, 'TransactionSplits', remainingSplits);
    if (assetsDirty) writeTable_(ss, 'InvestmentAssets', snap.InvestmentAssets);
    if (loansDirty) writeTable_(ss, 'LoanAccounts', snap.LoanAccounts);
    if (policiesDirty) writeTable_(ss, 'InsurancePolicies', snap.InsurancePolicies);

    const lastAcc = savedTx.fromAccountId || savedTx.toAccountId;
    if (lastAcc) saveSettings({ lastAccountId: lastAcc });

    snap.TransactionSplits = remainingSplits;
    invalidateCache_();
    putSnapshotCache_(snap);
    return { saved: savedTx, snapshot: snap };
  });
}

function deleteTransaction(txId) {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    const prevTx = snap.Transactions.find(function (t) { return Number(t.id) === Number(txId); });
    if (!prevTx) return { snapshot: snap };

    snap.Transactions = snap.Transactions.filter(function (t) { return Number(t.id) !== Number(txId); });
    snap.TransactionSplits = snap.TransactionSplits.filter(function (s) { return Number(s.transactionId) !== Number(txId); });

    if (prevTx.linkedAssetId) {
      const idx = snap.InvestmentAssets.findIndex(function (a) { return Number(a.id) === Number(prevTx.linkedAssetId); });
      if (idx >= 0) {
        snap.InvestmentAssets[idx] = ConsoleEngine.applyAssetDelta(snap.InvestmentAssets[idx], prevTx.transactionNature, prevTx.amountPaise, true);
        writeTable_(ss, 'InvestmentAssets', snap.InvestmentAssets);
      }
    }
    if (prevTx.linkedLoanId) {
      const idx = snap.LoanAccounts.findIndex(function (l) { return Number(l.id) === Number(prevTx.linkedLoanId); });
      if (idx >= 0) {
        snap.LoanAccounts[idx] = ConsoleEngine.applyLoanDelta(snap.LoanAccounts[idx], prevTx.transactionNature, prevTx.amountPaise, true);
        writeTable_(ss, 'LoanAccounts', snap.LoanAccounts);
      }
    }

    writeTable_(ss, 'Transactions', snap.Transactions);
    writeTable_(ss, 'TransactionSplits', snap.TransactionSplits);
    invalidateCache_();
    putSnapshotCache_(snap);
    return { snapshot: snap };
  });
}

function bulkAddTransactions(baseTx, fromIso, toIso, freq) {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    const dates = BulkEntryGenerator.occurrences(fromIso, toIso, freq);
    if (!dates.length) throw new Error('Select a valid date & time range.');
    const probe = Object.assign({}, baseTx, { timestamp: dates[0] });
    const err = LedgerEngine.validate(snap, probe, []);
    if (err) throw new Error(err);

    dates.forEach(function (ts) {
      upsertRow_(snap.Transactions, Object.assign({}, baseTx, { id: 0, timestamp: ts }));
    });
    writeTable_(ss, 'Transactions', snap.Transactions);
    invalidateCache_();
    putSnapshotCache_(snap);
    return { count: dates.length, snapshot: snap };
  });
}

function bulkUpdateTransactions(criteria, patch) {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    const plan = BulkUpdateEngine.plan(snap, criteria, patch);
    if (plan.error) throw new Error(plan.error);

    snap.Transactions = plan.nextTransactions;
    writeTable_(ss, 'Transactions', snap.Transactions);
    if (plan.assetsDirty) {
      snap.InvestmentAssets = plan.nextAssets;
      writeTable_(ss, 'InvestmentAssets', snap.InvestmentAssets);
    }
    if (plan.loansDirty) {
      snap.LoanAccounts = plan.nextLoans;
      writeTable_(ss, 'LoanAccounts', snap.LoanAccounts);
    }
    if (plan.policiesDirty) {
      snap.InsurancePolicies = plan.nextPolicies;
      writeTable_(ss, 'InsurancePolicies', snap.InsurancePolicies);
    }

    invalidateCache_();
    putSnapshotCache_(snap);
    return { count: plan.count, snapshot: snap };
  });
}

/* ---------- Generic Setup CRUD Helpers ---------- */

function saveRecord_(tableName, record) {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    const saved = upsertRow_(snap[tableName], record);
    writeTable_(ss, tableName, snap[tableName]);
    invalidateCache_();
    putSnapshotCache_(snap);
    return { saved: saved, snapshot: snap };
  });
}

function deleteRecord_(tableName, id, guardFn) {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    if (guardFn) {
      const msg = guardFn(snap, Number(id));
      if (msg) throw new Error(msg);
    }
    snap[tableName] = snap[tableName].filter(function (r) { return Number(r.id) !== Number(id); });
    writeTable_(ss, tableName, snap[tableName]);
    invalidateCache_();
    putSnapshotCache_(snap);
    return { snapshot: snap };
  });
}

function saveEntity(rec) { return saveRecord_('Entities', rec); }
function deleteEntity(id) {
  return deleteRecord_('Entities', id, function (snap, eid) {
    const ent = snap.Entities.find(function (e) { return Number(e.id) === eid; });
    if (ent && ent.isSelf) return 'Cannot delete your primary self entity.';
    const used = snap.Accounts.some(function (a) { return Number(a.ownerPersonId) === eid; }) ||
      snap.Transactions.some(function (t) { return Number(t.personId) === eid || Number(t.loanPersonId) === eid; }) ||
      snap.TransactionSplits.some(function (s) { return Number(s.personId) === eid; });
    return used ? 'Entity is used by accounts or entries.' : null;
  });
}

function saveAccount(rec) { return saveRecord_('Accounts', rec); }
function deleteAccount(id) {
  return deleteRecord_('Accounts', id, function (snap, aid) {
    const used = snap.Transactions.some(function (t) { return Number(t.fromAccountId) === aid || Number(t.toAccountId) === aid; });
    return used ? 'Account has entries. Archive it instead.' : null;
  });
}

function saveCategory(rec) { return saveRecord_('Categories', rec); }
function deleteCategory(id) {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    const cid = Number(id);
    const childIds = snap.SubCategories.filter(function (s) { return Number(s.categoryId) === cid; }).map(function (s) { return Number(s.id); });
    const used = snap.Transactions.some(function (t) { return childIds.indexOf(Number(t.subCategoryId)) !== -1; });
    if (used) throw new Error('Category has entries and cannot be deleted.');
    snap.Categories = snap.Categories.filter(function (c) { return Number(c.id) !== cid; });
    snap.SubCategories = snap.SubCategories.filter(function (s) { return Number(s.categoryId) !== cid; });
    writeTable_(ss, 'Categories', snap.Categories);
    writeTable_(ss, 'SubCategories', snap.SubCategories);
    invalidateCache_();
    putSnapshotCache_(snap);
    return { snapshot: snap };
  });
}

function reorderTable(tableName, orderedIds) {
  if (tableName !== 'Categories' && tableName !== 'SubCategories') throw new Error('Unsupported reorder table');
  if (!Array.isArray(orderedIds)) throw new Error('Invalid order list.');
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    const orderMap = {};
    orderedIds.forEach(function (id, idx) { orderMap[Number(id)] = idx; });
    snap[tableName].forEach(function (r) {
      if (orderMap[Number(r.id)] !== undefined) r.sortOrder = orderMap[Number(r.id)];
    });
    writeTable_(ss, tableName, snap[tableName]);
    invalidateCache_();
    putSnapshotCache_(snap);
    return { snapshot: snap };
  });
}

function saveSubCategory(rec) { return saveRecord_('SubCategories', rec); }
function deleteSubCategory(id) {
  return deleteRecord_('SubCategories', id, function (snap, sid) {
    const used = snap.Transactions.some(function (t) { return Number(t.subCategoryId) === sid; });
    return used ? 'Sub-category is used by entries.' : null;
  });
}

function saveBudgetAllocations(updates) {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    (updates || []).forEach(function (u) {
      const cat = snap.Categories.find(function (c) { return Number(c.id) === Number(u.id); });
      if (!cat) return;
      cat.allocationUsesPercent = !!u.allocationUsesPercent;
      cat.budgetPercent = Math.max(0, Math.min(100, Number(u.budgetPercent) || 0));
      cat.monthlyBudgetPaise = Math.max(0, Math.round(Number(u.monthlyBudgetPaise) || 0));
    });
    writeTable_(ss, 'Categories', snap.Categories);
    invalidateCache_();
    putSnapshotCache_(snap);
    return { snapshot: snap };
  });
}

function clearBudgetsByKind(isIncome) {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    const targetIds = {};
    snap.Categories.forEach(function (c) {
      const match = isIncome ? c.type === 'INCOME' : (c.type !== 'INCOME' && c.type !== 'TRANSFER');
      if (match) {
        c.monthlyBudgetPaise = 0;
        c.allocationUsesPercent = false;
        c.budgetPercent = 0;
        targetIds[c.id] = true;
      }
    });
    snap.SubCategories.forEach(function (s) {
      if (targetIds[s.categoryId]) s.monthlyBudgetPaise = 0;
    });
    writeTable_(ss, 'Categories', snap.Categories);
    writeTable_(ss, 'SubCategories', snap.SubCategories);
    invalidateCache_();
    putSnapshotCache_(snap);
    return { snapshot: snap };
  });
}

function saveAsset(rec) { return saveRecord_('InvestmentAssets', rec); }
function deleteAsset(id) {
  return deleteRecord_('InvestmentAssets', id, function (snap, aid) {
    const used = snap.Transactions.some(function (t) { return Number(t.linkedAssetId) === aid; });
    return used ? 'Asset has linked entries. Mark it inactive instead.' : null;
  });
}

function saveLoan(rec) { return saveRecord_('LoanAccounts', rec); }
function deleteLoan(id) {
  return deleteRecord_('LoanAccounts', id, function (snap, lid) {
    const used = snap.Transactions.some(function (t) { return Number(t.linkedLoanId) === lid; });
    return used ? 'Loan has linked entries. Mark it closed instead.' : null;
  });
}

function savePolicy(rec) { return saveRecord_('InsurancePolicies', rec); }
function deletePolicy(id) {
  return deleteRecord_('InsurancePolicies', id, function (snap, pid) {
    const used = snap.Transactions.some(function (t) { return Number(t.linkedInsuranceId) === pid; });
    return used ? 'Policy has linked entries. Mark it inactive instead.' : null;
  });
}

function saveRecurringRule(rec) { return saveRecord_('RecurringRules', rec); }
function deleteRecurringRule(id) { return deleteRecord_('RecurringRules', id, null); }

function runRecurringRuleNow(ruleId) {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    const rule = snap.RecurringRules.find(function (r) { return Number(r.id) === Number(ruleId); });
    if (!rule) throw new Error('Recurring rule not found.');
    if (rule.isReminderOnly) {
      return { reminder: rule.title + ' (' + MoneyUtil.formatPaise(rule.amountPaise) + ')', snapshot: snap };
    }
    const subExists = snap.SubCategories.some(function (s) { return Number(s.id) === Number(rule.subCategoryId); });
    if (!subExists) throw new Error('Recurring rule sub-category no longer exists.');
    const nowIso = MoneyUtil.nowIso();
    upsertRow_(snap.Transactions, {
      id: 0,
      timestamp: nowIso,
      amountPaise: rule.amountPaise,
      subCategoryId: rule.subCategoryId,
      fromAccountId: rule.fromAccountId || null,
      toAccountId: rule.toAccountId || null,
      personId: rule.personId,
      important: !!rule.important,
      note: rule.note || rule.title,
      recurringRuleId: rule.id
    });
    rule.lastRunTimestamp = nowIso;
    if (rule.nextDueTimestamp && rule.nextDueTimestamp <= nowIso) {
      rule.nextDueTimestamp = MoneyUtil.addStep(rule.nextDueTimestamp, rule.frequency || 'MONTHLY', 1);
      if (rule.endTimestamp && rule.nextDueTimestamp > rule.endTimestamp) rule.isActive = false;
    }
    writeTable_(ss, 'Transactions', snap.Transactions);
    writeTable_(ss, 'RecurringRules', snap.RecurringRules);
    invalidateCache_();
    putSnapshotCache_(snap);
    return { logged: true, snapshot: snap };
  });
}

function eraseEntriesOnly() {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    snap.Transactions = [];
    snap.TransactionSplits = [];
    writeTable_(ss, 'Transactions', []);
    writeTable_(ss, 'TransactionSplits', []);
    invalidateCache_();
    putSnapshotCache_(snap);
    return { snapshot: snap };
  });
}
