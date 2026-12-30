/**
 * Vault - CSV Import/Export & Drive JSON Backup (Backup.gs)
 * Includes formula-injection escaping, "E:" prefix -> important flag, and Update/Replace modes.
 */

const CSV_HEADERS = [
  'Date', 'Amount', 'Entity', 'From', 'To', 'Category', 'Sub category', 'Type',
  'Description', 'Important', 'Split', 'Loan with', 'Loan direction'
];

function csvEscapeCell_(val) {
  let s = String(val == null ? '' : val);
  if (/^[=+\-@\t\r]/.test(s)) s = "'" + s;
  return '"' + s.replace(/"/g, '""') + '"';
}

function csvStripGuard_(s) {
  return String(s || '').trim().replace(/^'(?=[=+\-@\t\r])/, '');
}

function parseCsvRows_(text) {
  const clean = String(text || '').replace(/^\uFEFF/, '');
  const rows = [];
  let row = [], field = '', inQ = false;
  for (let i = 0; i < clean.length; i++) {
    const ch = clean[i];
    if (inQ) {
      if (ch === '"') {
        if (clean[i + 1] === '"') { field += '"'; i++; }
        else inQ = false;
      } else {
        field += ch;
      }
    } else {
      if (ch === '"') inQ = true;
      else if (ch === ',') { row.push(field); field = ''; }
      else if (ch === '\r' || ch === '\n') {
        if (ch === '\r' && clean[i + 1] === '\n') i++;
        row.push(field); field = '';
        if (row.some(function (x) { return String(x).trim() !== ''; })) rows.push(row);
        row = [];
      } else {
        field += ch;
      }
    }
  }
  if (field || row.length) {
    row.push(field);
    if (row.some(function (x) { return String(x).trim() !== ''; })) rows.push(row);
  }
  return rows;
}

function buildCsvFromSnapshot_(snap, fromIso, toIso) {
  const entMap = MoneyUtil.byId(snap.Entities);
  const accMap = MoneyUtil.byId(snap.Accounts);
  const subMap = MoneyUtil.byId(snap.SubCategories);
  const catMap = MoneyUtil.byId(snap.Categories);
  const rows = (snap.Transactions || [])
    .filter(function (t) {
      return (!fromIso || t.timestamp >= fromIso) && (!toIso || t.timestamp <= toIso);
    })
    .sort(function (a, b) { return String(a.timestamp).localeCompare(String(b.timestamp)); })
    .map(function (t) {
      const s = subMap[t.subCategoryId];
      const c = s ? catMap[s.categoryId] : null;
      const tp = c ? c.type : 'EXPENSE';
      const splits = LedgerEngine.splitsFor(snap, t.id);
      const splitStr = splits.map(function (sp) {
        return (entMap[sp.personId] ? entMap[sp.personId].name : 'Entity') + ': ' + (sp.sharePaise / 100).toFixed(2);
      }).join('; ');
      const dir = tp === 'LOAN' ? (t.loanDirection === 'GET' ? 'I got' : 'I gave')
        : tp === 'INVESTMENT' ? (LedgerEngine.isInvestmentWithdrawal(snap, t) ? 'Take out' : 'Invest') : '';
      return [
        String(t.timestamp || '').replace('T', ' '),
        (t.amountPaise / 100).toFixed(2),
        entMap[t.personId] ? entMap[t.personId].name : 'Me',
        t.fromAccountId && accMap[t.fromAccountId] ? accMap[t.fromAccountId].name : '',
        t.toAccountId && accMap[t.toAccountId] ? accMap[t.toAccountId].name : '',
        c ? c.name : 'Expense',
        s ? s.name : 'General',
        tp,
        t.note || '',
        t.important ? 'Yes' : 'No',
        splitStr,
        t.loanPersonId && entMap[t.loanPersonId] ? entMap[t.loanPersonId].name : '',
        dir
      ];
    });
  return '\uFEFF' + [CSV_HEADERS].concat(rows).map(function (r) {
    return r.map(csvEscapeCell_).join(',');
  }).join('\r\n');
}

function exportCsv(fromIso, toIso) {
  return buildCsvFromSnapshot_(getSnapshot_(), fromIso, toIso);
}

function getSampleCsv() {
  const snap = getSnapshot_();
  const me = LedgerEngine.selfEntity(snap);
  const now = MoneyUtil.nowIso();
  const sampleRows = [
    [now.replace('T', ' '), '1200.00', me.name, 'HDFC Bank', '', 'Expense', 'Food', 'EXPENSE', 'E: Emergency lunch test', 'No', '', '', ''],
    [now.replace('T', ' '), '50000.00', me.name, '', 'HDFC Bank', 'Salary', 'Corporate', 'INCOME', 'Monthly salary', 'No', '', '', ''],
    [now.replace('T', ' '), '5000.00', me.name, 'HDFC Bank', 'Zerodha', 'Investment', 'Mutual Funds', 'INVESTMENT', 'Index SIP', 'No', '', '', 'Invest'],
    [now.replace('T', ' '), '1500.00', me.name, 'HDFC Bank', '', 'Insurance', 'Term / Health Policy', 'INSURANCE', 'Annual health premium', 'Yes', '', '', '']
  ];
  return '\uFEFF' + [CSV_HEADERS].concat(sampleRows).map(function (r) {
    return r.map(csvEscapeCell_).join(',');
  }).join('\r\n');
}

function applyCsvImportToSnapshot_(snap, csvText, mode) {
  const rows = parseCsvRows_(csvText);
  if (rows.length < 2) throw new Error('CSV contains no transaction rows.');
  const hdr = rows[0].map(function (h) { return String(h).trim().toLowerCase(); });
  function col(names) {
    for (let i = 0; i < names.length; i++) {
      const idx = hdr.indexOf(names[i]);
      if (idx >= 0) return idx;
    }
    return -1;
  }
  const iDate = col(['date', 'timestamp', 'datetime']);
  const iAmt = col(['amount', 'value']);
  if (iDate < 0 || iAmt < 0) throw new Error('CSV must include Date and Amount columns.');

  const iEnt = col(['entity', 'person', 'paid by']);
  const iFrom = col(['from', 'from account', 'account']);
  const iTo = col(['to', 'to account']);
  const iCat = col(['category']);
  const iSub = col(['sub category', 'subcategory']);
  const iType = col(['type']);
  const iDesc = col(['description', 'note', 'notes']);
  const iImp = col(['important']);
  const iLoan = col(['loan with']);
  const iDir = col(['loan direction', 'direction']);

  if (mode === 'replace') {
    snap.Transactions = [];
    snap.TransactionSplits = [];
  }

  const me = LedgerEngine.selfEntity(snap);
  function ensureEntity(name) {
    const key = String(name).toLowerCase();
    const found = snap.Entities.find(function (e) { return e.name.toLowerCase() === key; });
    if (found) return found.id;
    const created = upsertRow_(snap.Entities, { id: 0, name: name, icon: '👤', isSelf: false, openingDuePaise: 0, isLoanEntity: false });
    return created.id;
  }
  function ensureAccount(name, kind) {
    const key = String(name).toLowerCase();
    const found = snap.Accounts.find(function (a) { return a.name.toLowerCase() === key; });
    if (found) return found.id;
    const created = upsertRow_(snap.Accounts, {
      id: 0, name: name, icon: kind === 'DEMAT' ? '📈' : '🏦',
      kind: kind || 'BANK', ownerPersonId: me.id, openingBalancePaise: 0, isEmergencyFund: false, archived: false
    });
    return created.id;
  }
  function ensureCategory(name, type) {
    const key = String(name).toLowerCase() + '|' + type;
    const found = snap.Categories.find(function (c) { return c.name.toLowerCase() + '|' + c.type === key; });
    if (found) return found.id;
    const created = upsertRow_(snap.Categories, {
      id: 0, name: name, icon: '📁', type: type, sortOrder: snap.Categories.length,
      monthlyBudgetPaise: 0, allocationUsesPercent: false, budgetPercent: 0
    });
    return created.id;
  }
  function ensureSub(catId, name) {
    const key = catId + '|' + String(name).toLowerCase();
    const found = snap.SubCategories.find(function (s) { return s.categoryId + '|' + s.name.toLowerCase() === key; });
    if (found) return found.id;
    const created = upsertRow_(snap.SubCategories, {
      id: 0, categoryId: catId, name: name, icon: '•', monthlyBudgetPaise: 0, needWant: 'NEED', paysLoan: false, sortOrder: 0
    });
    return created.id;
  }

  let imported = 0;
  for (let rIdx = 1; rIdx < rows.length; rIdx++) {
    const r = rows[rIdx];
    const cell = function (i) { return i >= 0 ? csvStripGuard_(r[i]) : ''; };
    const rawDate = cell(iDate);
    let parsedD = null;
    const dm = rawDate.match(/^(\d{4})-(\d{1,2})-(\d{1,2})(?:[T ](\d{1,2}):(\d{1,2}))?/);
    if (dm) {
      parsedD = new Date(Number(dm[1]), Number(dm[2]) - 1, Number(dm[3]), Number(dm[4] || 0), Number(dm[5] || 0));
    } else {
      parsedD = new Date(rawDate.replace(' ', 'T'));
    }
    const amt = Math.abs(MoneyUtil.parsePaise(cell(iAmt)));
    if (!parsedD || isNaN(parsedD.getTime()) || !Number.isInteger(amt) || amt <= 0) continue;

    const typeRaw = cell(iType).toLowerCase();
    const type = typeRaw.indexOf('income') >= 0 ? 'INCOME'
      : typeRaw.indexOf('insur') >= 0 ? 'INSURANCE'
      : typeRaw.indexOf('invest') >= 0 ? 'INVESTMENT'
      : typeRaw.indexOf('loan') >= 0 ? 'LOAN'
      : typeRaw.indexOf('transfer') >= 0 ? 'TRANSFER' : 'EXPENSE';

    const catName = cell(iCat) || (type === 'INCOME' ? 'Salary' : type === 'INSURANCE' ? 'Insurance' : type === 'INVESTMENT' ? 'Investment' : type === 'LOAN' ? 'Loans' : 'Expense');
    const catId = ensureCategory(catName, type);
    const subId = ensureSub(catId, cell(iSub) || 'General');

    const fromName = cell(iFrom), toName = cell(iTo), dirRaw = cell(iDir).toLowerCase();
    let fromId = null, toId = null, direction = '';
    if (type === 'INVESTMENT') {
      const isTakeOut = dirRaw.indexOf('take') >= 0 || dirRaw.indexOf('out') >= 0 || dirRaw.indexOf('got') >= 0 || (!fromName && !!toName);
      direction = isTakeOut ? 'GET' : 'GIVE';
      fromId = fromName ? ensureAccount(fromName, isTakeOut ? 'DEMAT' : 'BANK') : null;
      toId = toName ? ensureAccount(toName, isTakeOut ? 'BANK' : 'DEMAT') : null;
    } else if (type === 'TRANSFER') {
      fromId = fromName ? ensureAccount(fromName, 'BANK') : null;
      toId = toName ? ensureAccount(toName, 'BANK') : null;
      if (!fromId || !toId || fromId === toId) continue;
    } else {
      const defaultAcc = snap.Accounts[0] ? snap.Accounts[0].id : ensureAccount('Bank', 'BANK');
      fromId = type === 'INCOME' ? null : (fromName ? ensureAccount(fromName, 'BANK') : ((type === 'EXPENSE' || type === 'INSURANCE') ? defaultAcc : null));
      toId = (type === 'EXPENSE' || type === 'INSURANCE') ? null : (toName ? ensureAccount(toName, 'BANK') : (type === 'INCOME' ? defaultAcc : null));
    }

    const personId = cell(iEnt) ? ensureEntity(cell(iEnt)) : me.id;
    const loanName = cell(iLoan);
    const loanPersonId = type === 'LOAN' && loanName ? ensureEntity(loanName) : null;
    if (type === 'LOAN') {
      direction = dirRaw.indexOf('got') >= 0 ? 'GET' : 'GIVE';
      if (!loanPersonId) continue;
    }

    // "E:" prefix marks entry as important and strips the prefix.
    let desc = cell(iDesc);
    let important = /^(yes|true|1)$/i.test(cell(iImp));
    if (/^E:\s*/i.test(desc)) {
      important = true;
      desc = desc.replace(/^E:\s*/i, '');
    }

    upsertRow_(snap.Transactions, {
      id: 0,
      timestamp: MoneyUtil.toIsoLocal(parsedD),
      amountPaise: amt,
      subCategoryId: subId,
      fromAccountId: fromId,
      toAccountId: toId,
      personId: personId,
      important: important,
      note: desc,
      loanDirection: direction,
      loanPersonId: loanPersonId
    });
    imported++;
  }
  return imported;
}

function importCsv(csvText, mode) {
  return withLock_(function () {
    const ss = getSpreadsheet_();
    const snap = readSnapshotFresh_();
    const count = applyCsvImportToSnapshot_(snap, csvText, mode === 'replace' ? 'replace' : 'update');
    if (count === 0) throw new Error('No valid transaction rows found in CSV.');
    TABLE_NAMES.forEach(function (name) {
      writeTable_(ss, name, snap[name]);
    });
    invalidateCache_();
    putSnapshotCache_(snap);
    return { count: count, snapshot: snap };
  });
}

/* ---------- Drive JSON Full Backup & Restore ---------- */

function buildBackupPayload_() {
  return {
    app: 'Vault',
    schemaVersion: VAULT_SCHEMA_VERSION,
    exportedAt: MoneyUtil.nowIso(),
    settings: getSettings_(),
    tables: getSnapshot_()
  };
}

function exportBackupJson() {
  return JSON.stringify(buildBackupPayload_(), null, 2);
}

function backupToDrive() {
  const folder = getBackupFolder_();
  const name = 'vault-backup-' + MoneyUtil.nowIso().replace(/[:T]/g, '-') + '.json';
  const json = JSON.stringify(buildBackupPayload_(), null, 2);
  const file = folder.createFile(name, json, MimeType.PLAIN_TEXT);
  return { id: file.getId(), name: name, url: file.getUrl() };
}

function listDriveBackups() {
  const folder = getBackupFolder_();
  const it = folder.getFiles();
  const out = [];
  while (it.hasNext()) {
    const f = it.next();
    if (!/\.json$/i.test(f.getName())) continue;
    out.push({ id: f.getId(), name: f.getName(), updated: MoneyUtil.toIsoLocal(f.getLastUpdated()), size: f.getSize() });
  }
  return out.sort(function (a, b) { return b.updated.localeCompare(a.updated); });
}

function importBackupJson(jsonText) {
  return withLock_(function () {
    const parsed = JSON.parse(String(jsonText || '{}'));
    const tables = parsed.tables || parsed;
    if (!tables || typeof tables !== 'object') throw new Error('Invalid Vault backup JSON.');
    const ss = getSpreadsheet_();
    const snap = {};
    TABLE_NAMES.forEach(function (name) {
      const def = TABLES[name];
      const rawRows = Array.isArray(tables[name]) ? tables[name] : [];
      const rows = rawRows.filter(function (r) { return r && typeof r === 'object'; }).map(function (r) {
        const clean = {};
        def.headers.forEach(function (h) {
          clean[h] = coerceCell_(name, h, r[h]);
        });
        return clean;
      });
      snap[name] = rows;
      writeTable_(ss, name, rows);
    });
    if (parsed.settings) saveSettings(Object.assign({}, parsed.settings, { theme: 'dark' }));
    invalidateCache_();
    putSnapshotCache_(snap);
    return { ok: true, snapshot: snap };
  });
}

function restoreFromDrive(fileId) {
  const file = DriveApp.getFileById(String(fileId));
  return importBackupJson(file.getBlob().getDataAsString('UTF-8'));
}
