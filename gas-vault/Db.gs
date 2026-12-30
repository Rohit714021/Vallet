/**
 * Vault - Google Sheets Database & Atomic Lock Layer (Db.gs)
 * Uses batch getValues()/setValues(), LockService on every write, and CacheService for fast reads.
 */

const VAULT_SCHEMA_VERSION = 1;
const VAULT_CACHE_KEY = 'vault_snapshot_v1';
const VAULT_CACHE_TTL_SEC = 300; // 5 minutes
const VAULT_BACKUP_FOLDER = 'Vault Backups';

const TABLES = {
  Entities: {
    headers: ['id', 'name', 'icon', 'isSelf', 'openingDuePaise', 'isLoanEntity'],
    booleans: ['isSelf', 'isLoanEntity'],
    numbers: ['id', 'openingDuePaise']
  },
  Accounts: {
    headers: ['id', 'name', 'icon', 'kind', 'ownerPersonId', 'openingBalancePaise', 'isEmergencyFund', 'archived'],
    booleans: ['isEmergencyFund', 'archived'],
    numbers: ['id', 'ownerPersonId', 'openingBalancePaise']
  },
  Categories: {
    headers: ['id', 'name', 'icon', 'type', 'sortOrder', 'monthlyBudgetPaise', 'allocationUsesPercent', 'budgetPercent'],
    booleans: ['allocationUsesPercent'],
    numbers: ['id', 'sortOrder', 'monthlyBudgetPaise', 'budgetPercent']
  },
  SubCategories: {
    headers: ['id', 'categoryId', 'name', 'icon', 'monthlyBudgetPaise', 'needWant', 'paysLoan', 'sortOrder'],
    booleans: ['paysLoan'],
    numbers: ['id', 'categoryId', 'monthlyBudgetPaise', 'sortOrder']
  },
  Transactions: {
    headers: [
      'id', 'timestamp', 'amountPaise', 'subCategoryId', 'fromAccountId', 'toAccountId',
      'personId', 'important', 'note', 'loanDirection', 'loanPersonId', 'recurringRuleId',
      'linkedAssetId', 'linkedLoanId', 'linkedInsuranceId', 'transactionNature'
    ],
    booleans: ['important'],
    numbers: ['id', 'amountPaise', 'subCategoryId', 'fromAccountId', 'toAccountId', 'personId', 'loanPersonId', 'recurringRuleId', 'linkedAssetId', 'linkedLoanId', 'linkedInsuranceId']
  },
  TransactionSplits: {
    headers: ['id', 'transactionId', 'personId', 'sharePaise'],
    booleans: [],
    numbers: ['id', 'transactionId', 'personId', 'sharePaise']
  },
  InvestmentAssets: {
    headers: [
      'id', 'name', 'sectorType', 'subType', 'institution', 'identifier',
      'setupDate', 'initialPrincipalPaise', 'currentValuePaise', 'units', 'notes', 'isActive'
    ],
    booleans: ['isActive'],
    numbers: ['id', 'initialPrincipalPaise', 'currentValuePaise', 'units']
  },
  LoanAccounts: {
    headers: [
      'id', 'name', 'loanType', 'institution', 'accountNumber', 'totalSanctionedPaise',
      'currentOutstandingPaise', 'interestRate', 'tenureMonths', 'startDate', 'emiAmountPaise',
      'notes', 'isClosed'
    ],
    booleans: ['isClosed'],
    numbers: ['id', 'totalSanctionedPaise', 'currentOutstandingPaise', 'interestRate', 'tenureMonths', 'emiAmountPaise']
  },
  InsurancePolicies: {
    headers: [
      'id', 'policyName', 'insuranceType', 'provider', 'policyNumber', 'sumAssuredPaise',
      'premiumAmountPaise', 'premiumFrequency', 'startDate', 'dueDate', 'expiryDate',
      'lastPaidDate', 'notes', 'isActive'
    ],
    booleans: ['isActive'],
    numbers: ['id', 'sumAssuredPaise', 'premiumAmountPaise']
  },
  RecurringRules: {
    headers: [
      'id', 'title', 'amountPaise', 'subCategoryId', 'fromAccountId', 'toAccountId',
      'personId', 'important', 'note', 'frequency', 'nextDueTimestamp', 'lastRunTimestamp',
      'isActive', 'endTimestamp', 'isReminderOnly'
    ],
    booleans: ['important', 'isActive', 'isReminderOnly'],
    numbers: ['id', 'amountPaise', 'subCategoryId', 'fromAccountId', 'toAccountId', 'personId']
  }
};

const TABLE_NAMES = Object.keys(TABLES);

/**
 * Wraps write operations in a ScriptLock to prevent concurrent race conditions.
 */
function withLock_(fn) {
  const lock = LockService.getScriptLock();
  if (!lock.tryLock(25000)) {
    throw new Error('Database is busy. Please try again in a moment.');
  }
  try {
    return fn();
  } finally {
    try { SpreadsheetApp.flush(); } catch (_) {}
    lock.releaseLock();
  }
}

function getSpreadsheet_() {
  return SpreadsheetApp.getActiveSpreadsheet();
}

function getOrCreateSheet_(ss, name) {
  const def = TABLES[name];
  if (!def) throw new Error('Unknown table: ' + name);
  let sheet = ss.getSheetByName(name);
  if (!sheet) {
    sheet = ss.insertSheet(name);
    sheet.getRange(1, 1, 1, def.headers.length).setValues([def.headers]);
    sheet.setFrozenRows(1);
    sheet.getRange(1, 1, 1, def.headers.length).setFontWeight('bold');
  } else if (sheet.getLastRow() === 0) {
    sheet.getRange(1, 1, 1, def.headers.length).setValues([def.headers]);
    sheet.setFrozenRows(1);
    sheet.getRange(1, 1, 1, def.headers.length).setFontWeight('bold');
  } else {
    // Additive header migration if new columns were introduced.
    const existingWidth = sheet.getLastColumn();
    const existingHeaders = sheet.getRange(1, 1, 1, existingWidth).getValues()[0].map(String);
    const missing = def.headers.filter(h => existingHeaders.indexOf(h) === -1);
    if (missing.length) {
      sheet.getRange(1, existingWidth + 1, 1, missing.length).setValues([missing]).setFontWeight('bold');
    }
    if (sheet.getFrozenRows() < 1) sheet.setFrozenRows(1);
  }
  return sheet;
}

/**
 * Idempotent database initializer.
 * Creates all 10 tabs with frozen headers and seeds NO accounts.
 * Seeds only the "Me" entity and the 6 default categories/sub-categories.
 */
function setupDatabase() {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    TABLE_NAMES.forEach(function (name) {
      getOrCreateSheet_(ss, name);
    });

    const entities = readTableRaw_(ss, 'Entities');
    if (entities.length === 0) {
      writeTable_(ss, 'Entities', [{
        id: 1, name: 'Me', icon: '🙂', isSelf: true, openingDuePaise: 0, isLoanEntity: false
      }]);
    }

    const cats = readTableRaw_(ss, 'Categories');
    const subs = readTableRaw_(ss, 'SubCategories');
    if (cats.length === 0 && subs.length === 0) {
      const seedCats = [
        { id: 1, name: 'Transaction', icon: '🔁', type: 'TRANSFER', sortOrder: 0, monthlyBudgetPaise: 0, allocationUsesPercent: false, budgetPercent: 0 },
        { id: 2, name: 'Expense', icon: '💸', type: 'EXPENSE', sortOrder: 1, monthlyBudgetPaise: 0, allocationUsesPercent: false, budgetPercent: 0 },
        { id: 3, name: 'Salary', icon: '💼', type: 'INCOME', sortOrder: 2, monthlyBudgetPaise: 0, allocationUsesPercent: false, budgetPercent: 0 },
        { id: 4, name: 'Investment', icon: '📈', type: 'INVESTMENT', sortOrder: 3, monthlyBudgetPaise: 0, allocationUsesPercent: false, budgetPercent: 0 },
        { id: 5, name: 'Loans', icon: '🏦', type: 'LOAN', sortOrder: 4, monthlyBudgetPaise: 0, allocationUsesPercent: false, budgetPercent: 0 },
        { id: 6, name: 'Insurance', icon: '🛡️', type: 'INSURANCE', sortOrder: 5, monthlyBudgetPaise: 0, allocationUsesPercent: false, budgetPercent: 0 }
      ];
      const seedSubs = [
        { id: 1, categoryId: 1, name: 'Budget', icon: '🎯', monthlyBudgetPaise: 0, needWant: 'NEED', paysLoan: false, sortOrder: 0 },
        { id: 2, categoryId: 2, name: 'Food', icon: '🍽️', monthlyBudgetPaise: 0, needWant: 'NEED', paysLoan: false, sortOrder: 0 },
        { id: 3, categoryId: 3, name: 'Corporate', icon: '🏢', monthlyBudgetPaise: 0, needWant: 'NEED', paysLoan: false, sortOrder: 0 },
        { id: 4, categoryId: 4, name: 'Mutual Funds', icon: '💹', monthlyBudgetPaise: 0, needWant: 'NEED', paysLoan: false, sortOrder: 0 },
        { id: 5, categoryId: 5, name: 'Salary Loan', icon: '💳', monthlyBudgetPaise: 0, needWant: 'NEED', paysLoan: false, sortOrder: 0 },
        { id: 6, categoryId: 6, name: 'Term / Health Policy', icon: '📋', monthlyBudgetPaise: 0, needWant: 'NEED', paysLoan: false, sortOrder: 0 }
      ];
      writeTable_(ss, 'Categories', seedCats);
      writeTable_(ss, 'SubCategories', seedSubs);
    }

    const props = PropertiesService.getUserProperties();
    if (!props.getProperty('vault_schema_version')) {
      props.setProperty('vault_schema_version', String(VAULT_SCHEMA_VERSION));
    }
    if (!props.getProperty('vault_settings')) {
      props.setProperty('vault_settings', JSON.stringify({
        theme: 'dark',
        currencySymbol: '₹',
        savingsTargetPct: 20,
        wantsLimitPct: 30,
        emergencyMonths: 6,
        pinEnabled: false,
        lastAccountId: null
      }));
    }

    invalidateCache_();
    return { ok: true, schemaVersion: VAULT_SCHEMA_VERSION };
  });
}

function coerceCell_(tableName, key, val) {
  const def = TABLES[tableName];
  if (val === '' || val === null || val === undefined) {
    if (def.booleans.indexOf(key) !== -1) return false;
    return null;
  }
  if (def.booleans.indexOf(key) !== -1) {
    if (typeof val === 'boolean') return val;
    const s = String(val).toLowerCase().trim();
    return s === 'true' || s === '1' || s === 'yes';
  }
  if (def.numbers.indexOf(key) !== -1) {
    const n = Number(val);
    if (!isFinite(n)) return null;
    if (key.indexOf('Paise') !== -1 || key === 'id' || key.indexOf('Id') !== -1 || key === 'sortOrder' || key === 'tenureMonths') {
      return Math.round(n);
    }
    return n;
  }
  if (val instanceof Date) {
    return MoneyUtil.toIsoLocal(val);
  }
  return String(val);
}

function serializeCell_(val) {
  if (val === null || val === undefined) return '';
  if (typeof val === 'boolean') return val;
  if (typeof val === 'number') return isFinite(val) ? val : '';
  return String(val);
}

function readTableRaw_(ss, tableName) {
  const sheet = getOrCreateSheet_(ss, tableName);
  const lastRow = sheet.getLastRow();
  const lastCol = sheet.getLastColumn();
  if (lastRow < 2 || lastCol < 1) return [];
  const data = sheet.getRange(1, 1, lastRow, lastCol).getValues();
  const headers = data[0].map(String);
  const out = [];
  for (let r = 1; r < data.length; r++) {
    const row = data[r];
    const idIdx = headers.indexOf('id');
    if (idIdx >= 0 && (row[idIdx] === '' || row[idIdx] === null || row[idIdx] === undefined)) {
      continue;
    }
    const obj = {};
    for (let c = 0; c < headers.length; c++) {
      const k = headers[c];
      if (!k) continue;
      obj[k] = coerceCell_(tableName, k, row[c]);
    }
    out.push(obj);
  }
  return out;
}

function writeTable_(ss, tableName, rows) {
  const def = TABLES[tableName];
  const sheet = getOrCreateSheet_(ss, tableName);
  const width = def.headers.length;
  const lastRow = sheet.getLastRow();
  if (lastRow > 1) {
    sheet.getRange(2, 1, lastRow - 1, Math.max(sheet.getLastColumn(), width)).clearContent();
  }
  if (!rows || !rows.length) return;
  const matrix = rows.map(function (obj) {
    return def.headers.map(function (h) {
      return serializeCell_(obj[h]);
    });
  });
  sheet.getRange(2, 1, matrix.length, width).setValues(matrix);
}

function nextId_(rows) {
  let maxId = 0;
  for (let i = 0; i < rows.length; i++) {
    const id = Number(rows[i].id) || 0;
    if (id > maxId) maxId = id;
  }
  return maxId + 1;
}

function readSnapshotFresh_() {
  const ss = getSpreadsheet_();
  const snap = {};
  TABLE_NAMES.forEach(function (name) {
    snap[name] = readTableRaw_(ss, name);
  });
  return snap;
}

function getSnapshot_() {
  try {
    const cache = CacheService.getScriptCache();
    const meta = cache.get(VAULT_CACHE_KEY + '_meta');
    if (meta) {
      const parts = Number(meta);
      if (parts > 0) {
        const keys = [];
        for (let i = 0; i < parts; i++) keys.push(VAULT_CACHE_KEY + '_' + i);
        const chunks = cache.getAll(keys);
        let full = '';
        let ok = true;
        for (let i = 0; i < parts; i++) {
          const piece = chunks[VAULT_CACHE_KEY + '_' + i];
          if (piece === undefined) { ok = false; break; }
          full += piece;
        }
        if (ok && full) return JSON.parse(full);
      }
    }
  } catch (_) {}

  const snap = readSnapshotFresh_();
  putSnapshotCache_(snap);
  return snap;
}

function putSnapshotCache_(snap) {
  try {
    const cache = CacheService.getScriptCache();
    const raw = JSON.stringify(snap);
    const chunkSize = 85000; // safely below CacheService 100KB per-key limit
    if (raw.length > chunkSize * 8) return; // skip caching extremely large ledgers
    const pairs = {};
    const parts = Math.ceil(raw.length / chunkSize);
    for (let i = 0; i < parts; i++) {
      pairs[VAULT_CACHE_KEY + '_' + i] = raw.slice(i * chunkSize, (i + 1) * chunkSize);
    }
    pairs[VAULT_CACHE_KEY + '_meta'] = String(parts);
    cache.putAll(pairs, VAULT_CACHE_TTL_SEC);
  } catch (_) {}
}

function invalidateCache_() {
  try {
    const cache = CacheService.getScriptCache();
    const keys = [VAULT_CACHE_KEY + '_meta'];
    for (let i = 0; i < 8; i++) keys.push(VAULT_CACHE_KEY + '_' + i);
    cache.removeAll(keys);
  } catch (_) {}
}

function upsertRow_(rows, record) {
  const id = Number(record.id) || 0;
  if (id > 0) {
    const idx = rows.findIndex(function (r) { return Number(r.id) === id; });
    if (idx >= 0) {
      rows[idx] = Object.assign({}, rows[idx], record, { id: id });
      return rows[idx];
    }
  }
  const newId = id > 0 ? id : nextId_(rows);
  const created = Object.assign({}, record, { id: newId });
  rows.push(created);
  return created;
}

function getBackupFolder_() {
  const it = DriveApp.getFoldersByName(VAULT_BACKUP_FOLDER);
  if (it.hasNext()) return it.next();
  return DriveApp.createFolder(VAULT_BACKUP_FOLDER);
}
