/**
 * Vault - Pure JS Domain Engines (Engines.gs)
 * Zero Google Apps Script globals inside pure functions so the same logic runs in V8 server,
 * HtmlService client, and Node.js unit tests.
 */

const ACCOUNT_KINDS = [
  ['BANK', 'Bank'],
  ['WALLET', 'Wallet'],
  ['CREDIT_CARD', 'Credit Card'],
  ['LOAN', 'Loan'],
  ['DEMAT', 'Demat'],
  ['OTHER', 'Other']
];

const SECTOR_TYPES = [
  ['EQUITIES', 'Equities', '#3987E5'],
  ['GOVT_DEPOSIT_EPF', 'Govt / EPF / PPF', '#00E676'],
  ['PRIVATE_DEPOSIT_FD', 'Private / FD / RD', '#FACC15'],
  ['REAL_ESTATE', 'Real Estate', '#A78BFA'],
  ['COMMODITIES_GOLD', 'Commodities / Gold', '#F59E0B'],
  ['ALTERNATIVES', 'Alternatives', '#00E5FF']
];

const LOAN_TYPES = [
  ['HOME_LOAN', 'Home Loan'],
  ['VEHICLE_LOAN', 'Vehicle Loan'],
  ['PERSONAL_LOAN', 'Personal Loan'],
  ['EDUCATION_LOAN', 'Education Loan'],
  ['CREDIT_CARD_EMI', 'Credit Card EMI'],
  ['OTHER', 'Other Loan']
];

const INSURANCE_TYPES = [
  ['HEALTH', 'Health'],
  ['TERM_LIFE', 'Term Life'],
  ['LIFE_ENDOWMENT', 'Life Endowment'],
  ['MOTOR', 'Motor'],
  ['PROPERTY', 'Property'],
  ['CRITICAL_ILLNESS', 'Critical Illness']
];

const PREMIUM_FREQS = [
  ['MONTHLY', 'Monthly'],
  ['QUARTERLY', 'Quarterly'],
  ['HALF_YEARLY', 'Half-Yearly'],
  ['ANNUALLY', 'Annually'],
  ['ONE_TIME', 'One-Time']
];

const CATEGORY_TYPES = ['EXPENSE', 'INCOME', 'INVESTMENT', 'LOAN', 'INSURANCE', 'TRANSFER'];

const MoneyUtil = {
  pad: function (n) { return String(n).padStart(2, '0'); },
  parsePaise: function (text) {
    if (typeof text === 'number' && isFinite(text)) return Math.round(text * 100);
    let t = String(text == null ? '' : text)
      .replace(/\u2212/g, '-')
      .replace(/[,₹$€£¥\s]/g, '')
      .replace(/^(Rs\.?|INR)/i, '');
    if (t.startsWith('+')) t = t.slice(1);
    if (!/^-?(\d+(\.\d{0,2})?|\.\d{1,2})$/.test(t)) return NaN;
    return Math.round(Number(t) * 100);
  },
  rupeesInput: function (paise) {
    if (!paise) return '';
    return (paise / 100).toFixed(2).replace(/\.00$/, '');
  },
  formatPaise: function (paise, symbol) {
    const sym = symbol || '₹';
    const val = Number(paise) || 0;
    const abs = Math.abs(val) / 100;
    const formatted = abs.toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    return (val < 0 ? '-' + sym : sym) + formatted;
  },
  // Budget utilization caps at >100% when over budget.
  formatBudgetPct: function (pct, decimals) {
    const d = decimals == null ? 0 : decimals;
    if (!isFinite(pct)) return '—';
    if (pct > 100) return '>100%';
    const f = Math.pow(10, d);
    const r = Math.round(pct * f) / f;
    if (r > 100) return '>100%';
    return (d > 0 ? r.toFixed(d) : String(Math.round(r))) + '%';
  },
  // ROI%, growth%, and savings-rate percentages are NEVER capped.
  formatPct: function (pct, decimals, showPlus) {
    const d = decimals == null ? 1 : decimals;
    if (!isFinite(pct)) return '—';
    const sign = showPlus && pct > 0 ? '+' : '';
    return sign + pct.toFixed(d) + '%';
  },
  toIsoLocal: function (date) {
    const d = date instanceof Date ? date : new Date(date);
    if (isNaN(d.getTime())) return '';
    return d.getFullYear() + '-' + MoneyUtil.pad(d.getMonth() + 1) + '-' + MoneyUtil.pad(d.getDate()) +
      'T' + MoneyUtil.pad(d.getHours()) + ':' + MoneyUtil.pad(d.getMinutes());
  },
  nowIso: function () { return MoneyUtil.toIsoLocal(new Date()); },
  monthKey: function (iso) { return String(iso || '').slice(0, 7); },
  yearKey: function (iso) { return String(iso || '').slice(0, 4); },
  daysInMonth: function (ym) {
    const parts = String(ym).split('-').map(Number);
    return new Date(parts[0], parts[1], 0).getDate();
  },
  addMonthsYm: function (ym, delta) {
    const parts = String(ym).split('-').map(Number);
    const d = new Date(parts[0], parts[1] - 1 + delta, 1);
    return d.getFullYear() + '-' + MoneyUtil.pad(d.getMonth() + 1);
  },
  addStep: function (baseIso, freq, steps) {
    const n = steps == null ? 1 : steps;
    const m = String(baseIso || '').match(/^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2}))?/);
    if (!m) return baseIso;
    const y = Number(m[1]), mo = Number(m[2]) - 1, day = Number(m[3]);
    const hh = Number(m[4] || 0), mm = Number(m[5] || 0);
    const f = String(freq || 'MONTHLY').toUpperCase();
    if (f === 'DAILY') {
      const d = new Date(y, mo, day + n, hh, mm);
      return MoneyUtil.toIsoLocal(d);
    }
    if (f === 'WEEKLY') {
      const d = new Date(y, mo, day + 7 * n, hh, mm);
      return MoneyUtil.toIsoLocal(d);
    }
    const addMo = f === 'MONTHLY' ? n : f === 'QUARTERLY' ? n * 3 : f === 'HALF_YEARLY' ? n * 6 : f === 'YEARLY' || f === 'ANNUALLY' ? n * 12 : n;
    const totalMo = y * 12 + mo + addMo;
    const targetY = Math.floor(totalMo / 12);
    const targetMo = ((totalMo % 12) + 12) % 12;
    const maxDay = new Date(targetY, targetMo + 1, 0).getDate();
    return MoneyUtil.toIsoLocal(new Date(targetY, targetMo, Math.min(day, maxDay), hh, mm));
  },
  daysBetween: function (fromIso, toIso) {
    const a = String(fromIso || '').slice(0, 10).split('-').map(Number);
    const b = String(toIso || '').slice(0, 10).split('-').map(Number);
    if (a.length < 3 || b.length < 3) return 0;
    const t1 = Date.UTC(a[0], a[1] - 1, a[2]);
    const t2 = Date.UTC(b[0], b[1] - 1, b[2]);
    return Math.round((t2 - t1) / 86400000);
  },
  sum: function (arr, fn) {
    let total = 0;
    for (let i = 0; i < arr.length; i++) total += Number(fn(arr[i])) || 0;
    return total;
  },
  byId: function (arr) {
    const map = {};
    for (let i = 0; i < (arr || []).length; i++) map[arr[i].id] = arr[i];
    return map;
  }
};

const LedgerEngine = {
  selfEntity: function (snap) {
    const list = snap.Entities || [];
    return list.find(function (e) { return e.isSelf; }) || list[0] || { id: 1, name: 'Me', isSelf: true };
  },
  isInvestmentAccount: function (acc) {
    return !!acc && acc.kind === 'DEMAT';
  },
  typeOf: function (snap, subCategoryId) {
    const sub = (snap.SubCategories || []).find(function (s) { return Number(s.id) === Number(subCategoryId); });
    if (!sub) return null;
    const cat = (snap.Categories || []).find(function (c) { return Number(c.id) === Number(sub.categoryId); });
    return cat ? cat.type : null;
  },
  splitsFor: function (snap, txId) {
    return (snap.TransactionSplits || []).filter(function (sp) { return Number(sp.transactionId) === Number(txId); });
  },
  isInvestmentWithdrawal: function (snap, tx) {
    if (LedgerEngine.typeOf(snap, tx.subCategoryId) !== 'INVESTMENT') return false;
    if (tx.transactionNature === 'SELL' || tx.transactionNature === 'REDEMPTION' || tx.transactionNature === 'DIVIDEND' || tx.transactionNature === 'INTEREST') {
      return true;
    }
    if (tx.loanDirection === 'GET') return true;
    if (tx.loanDirection === 'GIVE') return false;
    const accMap = MoneyUtil.byId(snap.Accounts);
    const fromInv = tx.fromAccountId && LedgerEngine.isInvestmentAccount(accMap[tx.fromAccountId]);
    const toInv = tx.toAccountId && LedgerEngine.isInvestmentAccount(accMap[tx.toAccountId]);
    return (!!fromInv && !toInv) || (!tx.toAccountId && !!tx.fromAccountId);
  },
  loanPartyId: function (snap, tx) {
    const accMap = MoneyUtil.byId(snap.Accounts);
    const acc = accMap[tx.loanDirection === 'GIVE' ? tx.fromAccountId : tx.toAccountId];
    return acc ? Number(acc.ownerPersonId) : Number(tx.personId);
  },
  upTo: function (snap, asOfIso) {
    const txns = snap.Transactions || [];
    if (!asOfIso) return txns;
    return txns.filter(function (t) { return String(t.timestamp || '') <= asOfIso; });
  },
  effect: function (snap, tx, overrideSplits) {
    const me = Number(LedgerEngine.selfEntity(snap).id);
    const accMap = MoneyUtil.byId(snap.Accounts);
    const subMap = MoneyUtil.byId(snap.SubCategories);
    const sub = subMap[tx.subCategoryId];
    const type = LedgerEngine.typeOf(snap, tx.subCategoryId);
    const amt = Math.round(Number(tx.amountPaise) || 0);
    const fromAcc = tx.fromAccountId ? accMap[tx.fromAccountId] : null;
    const toAcc = tx.toAccountId ? accMap[tx.toAccountId] : null;
    const moves = [];
    const debts = [];
    let myShare = 0;

    function owe(debtor, creditor, amount) {
      const d = Number(debtor), c = Number(creditor), a = Math.round(Number(amount) || 0);
      if (d && c && d !== c && a !== 0) debts.push({ debtorId: d, creditorId: c, amountPaise: a });
    }

    if (fromAcc) moves.push({ accountId: Number(fromAcc.id), deltaPaise: -amt });
    if (toAcc) moves.push({ accountId: Number(toAcc.id), deltaPaise: amt });

    if (type === 'TRANSFER') {
      if (fromAcc && toAcc) owe(toAcc.ownerPersonId, fromAcc.ownerPersonId, amt);
      myShare = amt;
    } else if (type === 'EXPENSE') {
      const payer = fromAcc ? Number(fromAcc.ownerPersonId) : Number(tx.personId);
      const splits = overrideSplits !== undefined ? overrideSplits : LedgerEngine.splitsFor(snap, tx.id);
      const shares = splits && splits.length
        ? splits
        : [{ personId: me, sharePaise: amt }];
      shares.forEach(function (sh) {
        owe(sh.personId, payer, sh.sharePaise);
        if (Number(sh.personId) === me) myShare += Number(sh.sharePaise);
      });
      if (sub && sub.paysLoan && tx.loanPersonId) {
        owe(tx.loanPersonId, payer, myShare);
      }
    } else if (type === 'INCOME') {
      if (toAcc) owe(toAcc.ownerPersonId, me, amt);
      myShare = amt;
    } else if (type === 'INVESTMENT') {
      if (fromAcc) owe(me, fromAcc.ownerPersonId, amt);
      if (toAcc) owe(toAcc.ownerPersonId, me, amt);
      myShare = amt;
    } else if (type === 'LOAN') {
      const party = LedgerEngine.loanPartyId(snap, tx);
      if (tx.loanPersonId) {
        if (tx.loanDirection === 'GIVE') owe(tx.loanPersonId, party, amt);
        else owe(party, tx.loanPersonId, amt);
      }
      myShare = party === me ? amt : 0;
    } else if (type === 'INSURANCE') {
      const payer = fromAcc ? Number(fromAcc.ownerPersonId) : Number(tx.personId);
      owe(me, payer, amt);
      myShare = amt;
    }

    return { type: type, moves: moves, debts: debts, mySharePaise: myShare };
  },
  balances: function (snap, asOfIso) {
    const out = {};
    (snap.Accounts || []).forEach(function (a) {
      out[a.id] = Math.round(Number(a.openingBalancePaise) || 0);
    });
    LedgerEngine.upTo(snap, asOfIso).forEach(function (tx) {
      LedgerEngine.effect(snap, tx).moves.forEach(function (m) {
        out[m.accountId] = (out[m.accountId] || 0) + m.deltaPaise;
      });
    });
    return out;
  },
  dues: function (snap, asOfIso) {
    const me = Number(LedgerEngine.selfEntity(snap).id);
    const net = {};
    function add(debtor, creditor, amount) {
      const d = Number(debtor), c = Number(creditor), a = Math.round(Number(amount) || 0);
      if (!d || !c || d === c || a === 0) return;
      const flip = d > c;
      const key = flip ? (c + '|' + d) : (d + '|' + c);
      net[key] = (net[key] || 0) + (flip ? -a : a);
    }
    (snap.Entities || []).forEach(function (e) {
      if (!e.isSelf && e.openingDuePaise) add(e.id, me, e.openingDuePaise);
    });
    LedgerEngine.upTo(snap, asOfIso).forEach(function (tx) {
      LedgerEngine.effect(snap, tx).debts.forEach(function (d) {
        add(d.debtorId, d.creditorId, d.amountPaise);
      });
    });
    const out = [];
    Object.keys(net).forEach(function (key) {
      const amt = net[key];
      if (!amt) return;
      const p = key.split('|').map(Number);
      if (amt > 0) out.push({ debtorId: p[0], creditorId: p[1], amountPaise: amt });
      else out.push({ debtorId: p[1], creditorId: p[0], amountPaise: -amt });
    });
    return out.sort(function (x, y) { return y.amountPaise - x.amountPaise; });
  },
  validate: function (snap, tx, splits) {
    const me = Number(LedgerEngine.selfEntity(snap).id);
    const type = LedgerEngine.typeOf(snap, tx.subCategoryId);
    if (!tx.timestamp) return 'Choose a date and time.';
    if (!type) return 'Choose a sub-category.';
    const amt = Number(tx.amountPaise);
    if (!Number.isInteger(amt) || amt <= 0) return 'Enter an amount above zero.';
    const entMap = MoneyUtil.byId(snap.Entities);
    const accMap = MoneyUtil.byId(snap.Accounts);
    if (!entMap[tx.personId]) return 'Choose the entity.';
    if (tx.fromAccountId && !accMap[tx.fromAccountId]) return 'Choose a valid source account.';
    if (tx.toAccountId && !accMap[tx.toAccountId]) return 'Choose a valid destination account.';
    if (tx.loanPersonId && !entMap[tx.loanPersonId]) return 'Choose who the loan is with.';

    if (type === 'TRANSFER') {
      if (!tx.fromAccountId || !tx.toAccountId) return 'Choose both accounts for a self transfer.';
      if (Number(tx.fromAccountId) === Number(tx.toAccountId)) return 'Source and destination accounts must differ.';
    } else if (type === 'EXPENSE' || type === 'INSURANCE') {
      if (!tx.fromAccountId && Number(tx.personId) === me) {
        return 'Choose the paying account or the other entity who paid.';
      }
    } else if (type === 'INCOME') {
      if (!tx.toAccountId) return 'Choose the receiving account.';
    } else if (type === 'INVESTMENT') {
      if (!tx.fromAccountId && !tx.toAccountId) return 'Choose at least one account.';
      if (!tx.linkedAssetId && (!tx.fromAccountId || !tx.toAccountId)) {
        return 'Choose both accounts, or link an Investment Asset.';
      }
      if (tx.fromAccountId && tx.toAccountId && Number(tx.fromAccountId) === Number(tx.toAccountId)) {
        return 'Source and destination accounts must differ.';
      }
    } else if (type === 'LOAN') {
      if (!tx.linkedLoanId) {
        if (!tx.loanPersonId) return 'Choose who the loan is with or link a Loan Account.';
        if (Number(tx.loanPersonId) === LedgerEngine.loanPartyId(snap, tx)) {
          return 'The loan must be between two different entities.';
        }
      }
    }

    if (splits && splits.length > 0) {
      if (splits.length < 2) return 'A split requires at least 2 entities.';
      const seen = {};
      let sum = 0;
      for (let i = 0; i < splits.length; i++) {
        const s = splits[i];
        if (!entMap[s.personId]) return 'Choose every entity in the split.';
        if (seen[s.personId]) return 'Each entity can appear only once in a split.';
        seen[s.personId] = true;
        if (!Number.isInteger(s.sharePaise) || s.sharePaise < 0) return 'Invalid split amount.';
        sum += s.sharePaise;
      }
      if (sum !== amt) return 'Split shares must sum exactly to the transaction total.';
    }
    return null;
  },
  equalShares: function (totalPaise, count) {
    const n = Math.max(1, count);
    const base = Math.floor(totalPaise / n);
    const rem = totalPaise - base * n;
    const out = [];
    for (let i = 0; i < n; i++) out.push(base + (i < rem ? 1 : 0));
    return out;
  }
};

const ConsoleEngine = {
  nextPremiumDueDate: function (currentDueIso, freq) {
    if (!currentDueIso) return MoneyUtil.nowIso();
    const f = String(freq || 'ANNUALLY').toUpperCase();
    if (f === 'ONE_TIME') return currentDueIso;
    return MoneyUtil.addStep(currentDueIso, f, 1);
  },
  annualizedPremiumPaise: function (policy) {
    if (!policy || !policy.isActive) return 0;
    const p = Math.max(0, Math.round(Number(policy.premiumAmountPaise) || 0));
    const f = String(policy.premiumFrequency || 'ANNUALLY').toUpperCase();
    if (f === 'MONTHLY') return p * 12;
    if (f === 'QUARTERLY') return p * 4;
    if (f === 'HALF_YEARLY') return p * 2;
    if (f === 'ANNUALLY') return p;
    return 0;
  },
  nextEmiDueDate: function (startIso, tenureMonths, isClosed, nowIso) {
    if (isClosed || !startIso) return null;
    const now = nowIso || MoneyUtil.nowIso();
    const todayStr = now.slice(0, 10);
    const tenure = Math.max(1, Math.min(600, parseInt(tenureMonths, 10) || 12));
    for (let m = 0; m < tenure; m++) {
      const cand = m === 0 ? startIso : MoneyUtil.addStep(startIso, 'MONTHLY', m);
      if (cand.slice(0, 10) >= todayStr) return cand;
    }
    const day = Number(startIso.slice(8, 10)) || 1;
    const timePart = startIso.slice(11, 16) || '09:00';
    const curY = Number(now.slice(0, 4));
    const curM = Number(now.slice(5, 7)) - 1;
    const maxDay = new Date(curY, curM + 1, 0).getDate();
    let cand = MoneyUtil.toIsoLocal(new Date(curY, curM, Math.min(day, maxDay)));
    if (cand.slice(0, 10) < todayStr) {
      const maxNext = new Date(curY, curM + 2, 0).getDate();
      cand = MoneyUtil.toIsoLocal(new Date(curY, curM + 1, Math.min(day, maxNext)));
    }
    return cand.slice(0, 10) + 'T' + timePart;
  },
  applyAssetDelta: function (asset, nature, amountPaise, revert) {
    const safe = Math.max(0, Math.round(Number(amountPaise) || 0));
    let delta = 0;
    if (!nature || nature === 'BUY' || nature === 'CONTRIBUTION') delta = safe;
    else if (nature === 'SELL' || nature === 'REDEMPTION') delta = -safe;
    const applied = revert ? -delta : delta;
    return Object.assign({}, asset, {
      currentValuePaise: Math.max(0, (Math.round(Number(asset.currentValuePaise) || 0)) + applied)
    });
  },
  applyLoanDelta: function (loan, nature, amountPaise, revert) {
    const safe = Math.max(0, Math.round(Number(amountPaise) || 0));
    const reduces = !nature || nature === 'EMI_PRINCIPAL';
    if (!reduces) return Object.assign({}, loan);
    const delta = revert ? safe : -safe;
    const nextOut = Math.max(0, (Math.round(Number(loan.currentOutstandingPaise) || 0)) + delta);
    return Object.assign({}, loan, {
      currentOutstandingPaise: nextOut,
      isClosed: nextOut <= 0
    });
  },
  applyInsurancePayment: function (policy, txIso) {
    const nextDue = ConsoleEngine.nextPremiumDueDate(policy.dueDate || txIso, policy.premiumFrequency);
    const lastPaid = (!policy.lastPaidDate || txIso > policy.lastPaidDate) ? txIso : policy.lastPaidDate;
    return Object.assign({}, policy, { lastPaidDate: lastPaid, dueDate: nextDue });
  },
  summarize: function (snap, nowIso) {
    const now = nowIso || MoneyUtil.nowIso();
    const txns = snap.Transactions || [];
    const rawAssets = snap.InvestmentAssets || [];
    const activeAssets = rawAssets.filter(function (a) { return a.isActive !== false; });
    const totalActiveVal = MoneyUtil.sum(activeAssets, function (a) { return Math.max(0, a.currentValuePaise || 0); });

    const assets = rawAssets.map(function (asset) {
      const linked = txns.filter(function (t) { return Number(t.linkedAssetId) === Number(asset.id); });
      const contribTx = MoneyUtil.sum(linked.filter(function (t) { return !t.transactionNature || t.transactionNature === 'BUY' || t.transactionNature === 'CONTRIBUTION'; }), function (t) { return t.amountPaise; });
      const redeemTx = MoneyUtil.sum(linked.filter(function (t) { return t.transactionNature === 'SELL' || t.transactionNature === 'REDEMPTION'; }), function (t) { return t.amountPaise; });
      const yieldTx = MoneyUtil.sum(linked.filter(function (t) { return t.transactionNature === 'DIVIDEND' || t.transactionNature === 'INTEREST'; }), function (t) { return t.amountPaise; });
      const contributed = Math.max(0, asset.initialPrincipalPaise || 0) + contribTx;
      const curVal = Math.max(0, asset.currentValuePaise || 0);
      const absGain = (curVal + redeemTx + yieldTx) - contributed;
      const roiPct = contributed > 0 ? (absGain * 100) / contributed : 0;
      const allocPct = (asset.isActive !== false && totalActiveVal > 0) ? (curVal * 100) / totalActiveVal : 0;
      return {
        asset: asset,
        contributedPaise: contributed,
        redeemedPaise: redeemTx,
        yieldPaise: yieldTx,
        netInvestedPaise: Math.max(0, contributed - redeemTx),
        absoluteGainPaise: absGain,
        roiPct: roiPct,
        allocationPct: allocPct,
        linkedTxCount: linked.length
      };
    });

    const sectorAllocations = SECTOR_TYPES.map(function (def) {
      const secAssets = assets.filter(function (x) { return x.asset.sectorType === def[0] && x.asset.isActive !== false; });
      if (!secAssets.length) return null;
      const val = MoneyUtil.sum(secAssets, function (x) { return Math.max(0, x.asset.currentValuePaise || 0); });
      const contrib = MoneyUtil.sum(secAssets, function (x) { return x.contributedPaise; });
      const gain = MoneyUtil.sum(secAssets, function (x) { return x.absoluteGainPaise; });
      return {
        sector: def[0], label: def[1], color: def[2],
        totalValuePaise: val, totalContributedPaise: contrib, totalGainPaise: gain,
        roiPct: contrib > 0 ? (gain * 100) / contrib : 0,
        allocationPct: totalActiveVal > 0 ? (val * 100) / totalActiveVal : 0,
        assets: secAssets
      };
    }).filter(Boolean).sort(function (a, b) { return b.totalValuePaise - a.totalValuePaise; });

    const activeAssetItems = assets.filter(function (x) { return x.asset.isActive !== false; });
    const totalContribAll = MoneyUtil.sum(activeAssetItems, function (x) { return x.contributedPaise; });
    const totalGainAll = MoneyUtil.sum(activeAssetItems, function (x) { return x.absoluteGainPaise; });

    const loans = (snap.LoanAccounts || []).map(function (loan) {
      const linked = txns.filter(function (t) { return Number(t.linkedLoanId) === Number(loan.id); });
      const principalTx = MoneyUtil.sum(linked.filter(function (t) { return !t.transactionNature || t.transactionNature === 'EMI_PRINCIPAL'; }), function (t) { return t.amountPaise; });
      const interestTx = MoneyUtil.sum(linked.filter(function (t) { return t.transactionNature === 'EMI_INTEREST'; }), function (t) { return t.amountPaise; });
      const sanctioned = Math.max(0, loan.totalSanctionedPaise || 0);
      const outstanding = loan.isClosed ? 0 : Math.max(0, loan.currentOutstandingPaise || 0);
      const paidSoFar = Math.max(0, sanctioned - outstanding);
      const payoffPct = loan.isClosed ? 100 : (sanctioned > 0 ? Math.min(100, (paidSoFar * 100) / sanctioned) : 0);
      const nextDue = ConsoleEngine.nextEmiDueDate(loan.startDate, loan.tenureMonths, loan.isClosed, now);
      return {
        loan: loan,
        principalPaidFromTxPaise: principalTx,
        interestPaidFromTxPaise: interestTx,
        paidSoFarPaise: paidSoFar,
        payoffProgressPct: payoffPct,
        nextEmiDueIso: nextDue,
        daysUntilNextEmi: nextDue ? MoneyUtil.daysBetween(now, nextDue) : null,
        linkedTxCount: linked.length
      };
    });

    const openLoans = loans.filter(function (x) { return !x.loan.isClosed; });
    const totalSanctioned = MoneyUtil.sum(loans, function (x) { return Math.max(0, x.loan.totalSanctionedPaise || 0); });
    const totalOutstanding = MoneyUtil.sum(openLoans, function (x) { return Math.max(0, x.loan.currentOutstandingPaise || 0); });
    const totalLoanPaid = Math.max(0, totalSanctioned - totalOutstanding);
    const overallPayoff = (loans.length && !openLoans.length) ? 100 : (totalSanctioned > 0 ? Math.min(100, (totalLoanPaid * 100) / totalSanctioned) : 0);

    const policies = (snap.InsurancePolicies || []).map(function (policy) {
      const linked = txns.filter(function (t) { return Number(t.linkedInsuranceId) === Number(policy.id); });
      const paid = MoneyUtil.sum(linked, function (t) { return t.amountPaise; });
      const daysUntilDue = policy.dueDate ? MoneyUtil.daysBetween(now, policy.dueDate) : 0;
      const isActive = policy.isActive !== false;
      return {
        policy: policy,
        totalPremiumsPaidPaise: paid,
        daysUntilDue: daysUntilDue,
        isOverdue: isActive && daysUntilDue < 0,
        isDueSoon: isActive && daysUntilDue >= 0 && daysUntilDue <= 15,
        linkedTxCount: linked.length
      };
    });

    const activePols = (snap.InsurancePolicies || []).filter(function (p) { return p.isActive !== false; });
    return {
      totalInvestmentValuePaise: totalActiveVal,
      totalInvestmentContributedPaise: totalContribAll,
      totalInvestmentGainPaise: totalGainAll,
      overallInvestmentRoiPct: totalContribAll > 0 ? (totalGainAll * 100) / totalContribAll : 0,
      sectorAllocations: sectorAllocations,
      assets: assets,
      totalLoanSanctionedPaise: totalSanctioned,
      totalLoanOutstandingPaise: totalOutstanding,
      totalLoanPaidPaise: totalLoanPaid,
      overallLoanPayoffPct: overallPayoff,
      loans: loans,
      totalSumAssuredPaise: MoneyUtil.sum(activePols, function (p) { return Math.max(0, p.sumAssuredPaise || 0); }),
      lifeCoverPaise: MoneyUtil.sum(activePols.filter(function (p) { return p.insuranceType === 'TERM_LIFE' || p.insuranceType === 'LIFE_ENDOWMENT'; }), function (p) { return Math.max(0, p.sumAssuredPaise || 0); }),
      healthCoverPaise: MoneyUtil.sum(activePols.filter(function (p) { return p.insuranceType === 'HEALTH' || p.insuranceType === 'CRITICAL_ILLNESS'; }), function (p) { return Math.max(0, p.sumAssuredPaise || 0); }),
      otherCoverPaise: MoneyUtil.sum(activePols.filter(function (p) { return p.insuranceType === 'MOTOR' || p.insuranceType === 'PROPERTY'; }), function (p) { return Math.max(0, p.sumAssuredPaise || 0); }),
      annualizedPremiumPaise: MoneyUtil.sum(activePols, function (p) { return ConsoleEngine.annualizedPremiumPaise(p); }),
      policies: policies
    };
  },
  bankSummary: function (snap) {
    const me = Number(LedgerEngine.selfEntity(snap).id);
    const bal = LedgerEngine.balances(snap);
    const txns = snap.Transactions || [];
    const myAccs = (snap.Accounts || []).filter(function (a) {
      return Number(a.ownerPersonId) === me && !a.archived;
    });
    const rows = myAccs.map(function (a) {
      const b = Math.round(Number(bal[a.id]) || 0);
      const count = txns.filter(function (t) {
        return Number(t.fromAccountId) === Number(a.id) || Number(t.toAccountId) === Number(a.id);
      }).length;
      return {
        account: a,
        balancePaise: b,
        positivePaise: Math.max(0, b),
        duePaise: b < 0 ? -b : 0,
        sharePct: 0,
        txCount: count
      };
    });
    const totalPositive = MoneyUtil.sum(rows, function (r) { return r.positivePaise; });
    const totalDue = MoneyUtil.sum(rows, function (r) { return r.duePaise; });
    const emergencyTotal = MoneyUtil.sum(rows.filter(function (r) { return r.account.isEmergencyFund; }), function (r) { return r.positivePaise; });
    const liquidRows = rows.filter(function (r) { return !LedgerEngine.isInvestmentAccount(r.account); });
    const totalLiquid = MoneyUtil.sum(liquidRows, function (r) { return r.positivePaise; });
    const totalAllBasis = MoneyUtil.sum(rows, function (r) { return Math.abs(r.balancePaise); });

    const withPct = rows.map(function (r) {
      let pct = 0;
      if (r.balancePaise > 0 && totalPositive > 0) pct = (r.balancePaise * 100) / totalPositive;
      else if (r.balancePaise < 0 && totalDue > 0) pct = (r.duePaise * 100) / totalDue;
      return Object.assign({}, r, { sharePct: pct });
    }).sort(function (a, b) { return b.balancePaise - a.balancePaise; });

    return {
      accounts: withPct,
      totalPositivePaise: totalPositive,
      totalLiquidPaise: totalLiquid,
      totalDuePaise: totalDue,
      netBankPaise: totalPositive - totalDue,
      emergencyFundPaise: emergencyTotal,
      totalAbsPaise: totalAllBasis
    };
  }
};

const BudgetEngine = {
  isBudgetSubName: function (name) {
    const n = String(name || '').trim().toLowerCase();
    return n === 'budget' || n === 'budget move';
  },
  counted: function (snap, tx, overrideSplits) {
    const eff = LedgerEngine.effect(snap, tx, overrideSplits);
    if (eff.type === 'INVESTMENT' && LedgerEngine.isInvestmentWithdrawal(snap, tx)) return 0;
    if (eff.type === 'LOAN' && tx.loanDirection !== 'GIVE') return 0;
    return eff.mySharePaise;
  },
  plannedBudgetForTxns: function (snap, txns) {
    const subMap = MoneyUtil.byId(snap.SubCategories);
    return MoneyUtil.sum(txns.filter(function (t) {
      const s = subMap[t.subCategoryId];
      return s && BudgetEngine.isBudgetSubName(s.name);
    }), function (t) { return t.amountPaise; });
  },
  resolveCategoryBudget: function (cat, subSum, plannedBasis, monthCount) {
    const factor = Math.max(1, monthCount || 1);
    if (cat.allocationUsesPercent && (cat.budgetPercent || 0) > 0) {
      return Math.max(0, Math.round(plannedBasis * (cat.budgetPercent / 100)));
    }
    if ((cat.monthlyBudgetPaise || 0) > 0) return Math.round(cat.monthlyBudgetPaise * factor);
    return Math.round((subSum || 0) * factor);
  },
  monthReport: function (snap, ym, settings) {
    const prevYm = MoneyUtil.addMonthsYm(ym, -1);
    const curTxns = (snap.Transactions || []).filter(function (t) { return MoneyUtil.monthKey(t.timestamp) === ym; });
    const prevTxns = (snap.Transactions || []).filter(function (t) { return MoneyUtil.monthKey(t.timestamp) === prevYm; });
    const prevIncome = MoneyUtil.sum(prevTxns.filter(function (t) { return LedgerEngine.typeOf(snap, t.subCategoryId) === 'INCOME'; }), function (t) { return BudgetEngine.counted(snap, t); });
    const curBudgetSub = BudgetEngine.plannedBudgetForTxns(snap, curTxns);
    const budgetPool = prevIncome > 0 ? prevIncome : curBudgetSub;
    const act = {};
    curTxns.forEach(function (t) {
      act[t.subCategoryId] = (act[t.subCategoryId] || 0) + BudgetEngine.counted(snap, t);
    });
    const cats = (snap.Categories || []).slice().sort(function (a, b) { return (a.sortOrder || 0) - (b.sortOrder || 0); });
    const subs = snap.SubCategories || [];
    const catRows = cats.map(function (c) {
      const sRows = subs.filter(function (s) { return Number(s.categoryId) === Number(c.id); })
        .sort(function (a, b) { return (a.sortOrder || 0) - (b.sortOrder || 0); })
        .map(function (s) {
          return { sub: s, budgetPaise: s.monthlyBudgetPaise || 0, actualPaise: act[s.id] || 0 };
        });
      const subSum = MoneyUtil.sum(sRows, function (r) { return r.budgetPaise; });
      return {
        category: c,
        type: c.type,
        subs: sRows,
        budgetPaise: BudgetEngine.resolveCategoryBudget(c, subSum, curBudgetSub > 0 ? curBudgetSub : budgetPool, 1),
        actualPaise: MoneyUtil.sum(sRows, function (r) { return r.actualPaise; })
      };
    });

    const totals = {};
    ['INCOME', 'EXPENSE', 'INVESTMENT', 'LOAN', 'INSURANCE', 'TRANSFER'].forEach(function (tp) {
      const rows = catRows.filter(function (r) { return r.type === tp; });
      totals[tp] = {
        actualPaise: MoneyUtil.sum(rows, function (r) { return r.actualPaise; }),
        budgetPaise: MoneyUtil.sum(rows, function (r) { return r.budgetPaise; })
      };
    });

    const outflowRows = catRows.filter(function (r) {
      return (r.type === 'EXPENSE' || r.type === 'INVESTMENT' || r.type === 'LOAN' || r.type === 'INSURANCE') &&
        (r.budgetPaise > 0 || r.actualPaise > 0);
    });
    let underCount = 0, overCount = 0;
    const bvaItems = outflowRows.map(function (r) {
      const isOver = r.budgetPaise > 0 ? r.actualPaise > r.budgetPaise : r.actualPaise > 0;
      if (isOver) overCount++; else underCount++;
      const pct = r.budgetPaise > 0 ? (r.actualPaise * 100) / r.budgetPaise : (r.actualPaise > 0 ? 101 : 0);
      return { category: r.category, budgetPaise: r.budgetPaise, actualPaise: r.actualPaise, pct: pct, isOver: isOver };
    });

    let needTotal = 0, wantTotal = 0;
    catRows.filter(function (r) { return r.type === 'EXPENSE' || r.type === 'INSURANCE'; }).forEach(function (r) {
      r.subs.forEach(function (sr) {
        if (sr.sub.needWant === 'WANT') wantTotal += sr.actualPaise;
        else needTotal += sr.actualPaise;
      });
    });
    const wnSum = needTotal + wantTotal;

    const currentIncome = totals.INCOME.actualPaise;
    const savingsBasis = budgetPool > 0 ? budgetPool : currentIncome;
    const totalOutflow = totals.EXPENSE.actualPaise + totals.INSURANCE.actualPaise;
    const actualSaved = savingsBasis - totalOutflow;
    const savingsRatePct = savingsBasis > 0 ? (actualSaved * 100) / savingsBasis : 0;

    return {
      ym: ym,
      prevYm: prevYm,
      currentIncomePaise: currentIncome,
      budgetPoolPaise: budgetPool,
      prevMonthIncomePaise: prevIncome,
      plannedBudgetSubPaise: curBudgetSub,
      totals: totals,
      catRows: catRows,
      actualSavedPaise: actualSaved,
      savingsRatePct: savingsRatePct,
      needPaise: needTotal,
      wantPaise: wantTotal,
      needPct: wnSum > 0 ? (needTotal * 100) / wnSum : 0,
      wantPct: wnSum > 0 ? (wantTotal * 100) / wnSum : 0,
      bva: {
        items: bvaItems,
        underCount: underCount,
        overCount: overCount,
        underPct: bvaItems.length ? (underCount * 100) / bvaItems.length : 0,
        overPct: bvaItems.length ? (overCount * 100) / bvaItems.length : 0
      },
      warnings: BudgetEngine.warnings(catRows)
    };
  },
  alertLevel: function (type, budgetPaise, actualPaise) {
    if ((type !== 'EXPENSE' && type !== 'LOAN' && type !== 'INSURANCE') || budgetPaise <= 0) return 'NONE';
    if (actualPaise > budgetPaise) return 'OVER';
    if (actualPaise * 100 >= budgetPaise * 80) return 'NEAR';
    return 'NONE';
  },
  warnings: function (catRows) {
    const out = [];
    catRows.forEach(function (r) {
      const subOver = r.subs.filter(function (s) {
        return BudgetEngine.alertLevel(r.type, s.budgetPaise, s.actualPaise) === 'OVER';
      });
      subOver.forEach(function (s) {
        out.push({ name: r.category.name + ' › ' + s.sub.name, overPaise: s.actualPaise - s.budgetPaise });
      });
      if (!subOver.length && BudgetEngine.alertLevel(r.type, r.budgetPaise, r.actualPaise) === 'OVER') {
        out.push({ name: r.category.name, overPaise: r.actualPaise - r.budgetPaise });
      }
    });
    return out.sort(function (a, b) { return b.overPaise - a.overPaise; });
  },
  categoryMatrix: function (snap, yearStr, mode) {
    const txns = snap.Transactions || [];
    const cats = (snap.Categories || []).filter(function (c) { return c.type !== 'TRANSFER'; })
      .slice().sort(function (a, b) { return (a.sortOrder || 0) - (b.sortOrder || 0); });
    const cols = [];
    if (mode === 'YEARLY') {
      const curY = new Date().getFullYear();
      const yrs = { '2022': true };
      for (let y = 2022; y <= Math.max(2022, curY); y++) yrs[String(y)] = true;
      txns.forEach(function (t) { const y = MoneyUtil.yearKey(t.timestamp); if (y) yrs[y] = true; });
      Object.keys(yrs).sort().forEach(function (y) { cols.push({ key: y, label: y }); });
    } else {
      const mNames = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
      for (let m = 0; m < 12; m++) {
        cols.push({ key: yearStr + '-' + MoneyUtil.pad(m + 1), label: mNames[m] });
      }
    }
    const subMap = MoneyUtil.byId(snap.SubCategories);
    const grid = {};
    cats.forEach(function (c) { grid[c.id] = {}; });
    const saveByCol = {};
    cols.forEach(function (c) { saveByCol[c.key] = 0; });

    txns.forEach(function (t) {
      const key = mode === 'YEARLY' ? MoneyUtil.yearKey(t.timestamp) : MoneyUtil.monthKey(t.timestamp);
      if (saveByCol[key] === undefined) return;
      const sub = subMap[t.subCategoryId];
      if (!sub) return;
      const tp = LedgerEngine.typeOf(snap, t.subCategoryId);
      const val = BudgetEngine.counted(snap, t);
      if (grid[sub.categoryId] !== undefined) {
        grid[sub.categoryId][key] = (grid[sub.categoryId][key] || 0) + val;
      }
      if (tp === 'INCOME') saveByCol[key] += val;
      else if (tp === 'EXPENSE' || tp === 'INSURANCE') saveByCol[key] -= val;
    });

    const rows = cats.map(function (c) {
      const vals = cols.map(function (col) { return grid[c.id][col.key] || 0; });
      return { category: c, totalPaise: MoneyUtil.sum(vals, function (v) { return v; }), values: vals };
    });
    const saveVals = cols.map(function (col) { return saveByCol[col.key] || 0; });
    return {
      columns: cols,
      totalSaveRow: { totalPaise: MoneyUtil.sum(saveVals, function (v) { return v; }), values: saveVals },
      rows: rows
    };
  },
  liveHud: function (snap, ym, subCategoryId, draftTx, draftAmtPaise, excludeTxId, settings) {
    const rep = BudgetEngine.monthReport(snap, ym, settings);
    const bal = LedgerEngine.balances(snap);
    const me = Number(LedgerEngine.selfEntity(snap).id);
    const myAccs = (snap.Accounts || []).filter(function (a) { return Number(a.ownerPersonId) === me && !a.archived; });
    const emergencyFund = MoneyUtil.sum(myAccs.filter(function (a) { return a.isEmergencyFund; }), function (a) { return Math.max(0, bal[a.id] || 0); });
    const cardDue = MoneyUtil.sum(myAccs.filter(function (a) { return a.kind === 'CREDIT_CARD' && (bal[a.id] || 0) < 0; }), function (a) { return -(bal[a.id] || 0); });
    const monthlyEmi = MoneyUtil.sum((snap.LoanAccounts || []).filter(function (l) { return !l.isClosed; }), function (l) { return Math.max(0, l.emiAmountPaise || 0); });
    const totalBudget = rep.plannedBudgetSubPaise > 0 ? rep.plannedBudgetSubPaise : (rep.budgetPoolPaise > 0 ? rep.budgetPoolPaise : (rep.totals.EXPENSE.budgetPaise + rep.totals.LOAN.budgetPaise + rep.totals.INSURANCE.budgetPaise));
    const draftAdd = isFinite(draftAmtPaise) && draftAmtPaise > 0 ? Math.round(draftAmtPaise) : 0;
    const prevSpent = rep.totals.EXPENSE.actualPaise + rep.totals.INSURANCE.actualPaise;
    let existingExclude = 0;
    if (excludeTxId) {
      const oldTx = (snap.Transactions || []).find(function (t) { return Number(t.id) === Number(excludeTxId); });
      if (oldTx && MoneyUtil.monthKey(oldTx.timestamp) === ym) {
        existingExclude = BudgetEngine.counted(snap, oldTx);
      }
    }
    const draftType = subCategoryId ? LedgerEngine.typeOf(snap, subCategoryId) : null;
    const draftCountsInSpend = !draftType || draftType === 'EXPENSE' || draftType === 'INSURANCE';
    const projectedSpend = prevSpent - (draftCountsInSpend ? existingExclude : 0) + (draftCountsInSpend ? draftAdd : 0);
    const monthlyLeft = totalBudget - projectedSpend;
    const days = MoneyUtil.daysInMonth(ym);
    const todayD = new Date();
    const curYm = MoneyUtil.monthKey(MoneyUtil.nowIso());
    const remDays = ym === curYm ? Math.max(1, days - todayD.getDate() + 1) : days;
    const perDay = Math.round(monthlyLeft / remDays);

    const sub = (snap.SubCategories || []).find(function (s) { return Number(s.id) === Number(subCategoryId); }) || null;
    let subBudget = 0, subActual = 0, subProjected = 0;
    if (sub) {
      subBudget = sub.monthlyBudgetPaise || 0;
      const catRow = rep.catRows.find(function (r) { return Number(r.category.id) === Number(sub.categoryId); });
      const sRow = catRow && catRow.subs.find(function (sr) { return Number(sr.sub.id) === Number(sub.id); });
      subActual = sRow ? sRow.actualPaise : 0;
      const oldSubAmt = (excludeTxId && (snap.Transactions || []).some(function (t) { return Number(t.id) === Number(excludeTxId) && Number(t.subCategoryId) === Number(sub.id) && MoneyUtil.monthKey(t.timestamp) === ym; })) ? existingExclude : 0;
      subProjected = subActual - oldSubAmt + draftAdd;
    }
    const subRemaining = subBudget - subProjected;
    const subPct = subBudget > 0 ? (subProjected * 100) / subBudget : 0;
    const alreadySpentPct = totalBudget > 0 ? (projectedSpend * 100) / totalBudget : 0;
    const targetSavePct = settings && settings.savingsTargetPct != null ? Number(settings.savingsTargetPct) : 20;
    const emergencyMonths = settings && settings.emergencyMonths != null ? Number(settings.emergencyMonths) : 6;
    const emergencyTarget = Math.max(0, Math.round(totalBudget * emergencyMonths));
    return {
      totalBudgetPaise: totalBudget,
      monthlyLeftPaise: monthlyLeft,
      perDayPaise: perDay,
      alreadySpentPct: alreadySpentPct,
      sub: sub,
      subBudgetPaise: subBudget,
      subProjectedPaise: subProjected,
      subRemainingPaise: subRemaining,
      subPct: subPct,
      level: sub ? BudgetEngine.alertLevel(draftType, subBudget, subProjected) : 'NONE',
      emergencyFundPaise: emergencyFund,
      emergencyPct: emergencyTarget > 0 ? (emergencyFund * 100) / emergencyTarget : 0,
      cardDuePaise: cardDue,
      cardDuePct: totalBudget > 0 ? (cardDue * 100) / totalBudget : 0,
      emiPaise: monthlyEmi,
      emiPct: totalBudget > 0 ? (monthlyEmi * 100) / totalBudget : 0,
      savingsRatePct: rep.savingsRatePct,
      targetSavePct: targetSavePct
    };
  },
  suggestions: function (snap, ym, settings) {
    const rep = BudgetEngine.monthReport(snap, ym, settings);
    const out = [];
    const targetSave = settings && settings.savingsTargetPct != null ? Number(settings.savingsTargetPct) : 20;
    const wantsLimit = settings && settings.wantsLimitPct != null ? Number(settings.wantsLimitPct) : 30;
    if (rep.budgetPoolPaise <= 0 && rep.currentIncomePaise <= 0) {
      out.push({ level: 'info', title: 'Add income or budget pool', text: 'Record income or a Budget transfer entry to unlock savings and spending alerts.' });
    }
    if (rep.warnings.length) {
      out.push({
        level: 'bad',
        title: rep.warnings.length + ' budget(s) exceeded',
        text: 'Top: ' + rep.warnings.slice(0, 3).map(function (w) { return w.name + ' (+' + MoneyUtil.formatPaise(w.overPaise) + ')'; }).join(', ')
      });
    }
    if (rep.budgetPoolPaise > 0) {
      if (rep.savingsRatePct < targetSave) {
        out.push({ level: 'warn', title: 'Savings below target', text: 'Current savings rate is ' + MoneyUtil.formatPct(rep.savingsRatePct, 1) + ' vs target ' + targetSave + '%.' });
      } else {
        out.push({ level: 'good', title: 'Savings on track', text: 'Keeping ' + MoneyUtil.formatPct(rep.savingsRatePct, 1) + ' of budget pool (target ' + targetSave + '%).' });
      }
      const wantsPctOfPool = (rep.wantPaise * 100) / rep.budgetPoolPaise;
      if (wantsPctOfPool > wantsLimit) {
        out.push({ level: 'warn', title: 'Wants above limit', text: 'Wants are ' + MoneyUtil.formatPct(wantsPctOfPool, 1) + ' of pool (limit ' + wantsLimit + '%).' });
      }
    }
    const consoleSum = ConsoleEngine.summarize(snap);
    const overdue = consoleSum.policies.filter(function (p) { return p.isOverdue; });
    const dueSoon = consoleSum.policies.filter(function (p) { return p.isDueSoon; });
    if (overdue.length) {
      out.push({ level: 'bad', title: overdue.length + ' insurance policy overdue', text: overdue.map(function (p) { return p.policy.policyName; }).join(', ') });
    } else if (dueSoon.length) {
      out.push({ level: 'warn', title: dueSoon.length + ' policy due within 15 days', text: dueSoon.map(function (p) { return p.policy.policyName + ' (' + p.daysUntilDue + 'd)'; }).join(', ') });
    }
    return out;
  }
};

const PortfolioEngine = {
  computeInvestmentReturn: function (investedPaise, withdrawnPaise) {
    if (withdrawnPaise <= 0 || investedPaise <= 0) {
      return { pnlPaise: 0, returnPct: null, isProfit: false, isLoss: false };
    }
    const pnl = withdrawnPaise - investedPaise;
    return {
      pnlPaise: pnl,
      returnPct: (pnl * 100) / investedPaise,
      isProfit: pnl > 0,
      isLoss: pnl < 0
    };
  },
  accountHoldings: function (snap, asOfIso) {
    const me = Number(LedgerEngine.selfEntity(snap).id);
    const txns = LedgerEngine.upTo(snap, asOfIso);
    const bal = LedgerEngine.balances(snap, asOfIso);
    const accMap = MoneyUtil.byId(snap.Accounts);
    const invIds = {};
    (snap.Accounts || []).forEach(function (a) {
      if (Number(a.ownerPersonId) === me && LedgerEngine.isInvestmentAccount(a)) invIds[a.id] = true;
    });
    txns.forEach(function (t) {
      if (t.linkedAssetId) return; // avoid double counting Console-linked assets
      if (LedgerEngine.typeOf(snap, t.subCategoryId) !== 'INVESTMENT') return;
      const w = LedgerEngine.isInvestmentWithdrawal(snap, t);
      if (!w && t.toAccountId && accMap[t.toAccountId] && Number(accMap[t.toAccountId].ownerPersonId) === me) invIds[t.toAccountId] = true;
      if (w && t.fromAccountId && accMap[t.fromAccountId] && Number(accMap[t.fromAccountId].ownerPersonId) === me) invIds[t.fromAccountId] = true;
    });
    const out = [];
    Object.keys(invIds).forEach(function (idStr) {
      const a = accMap[Number(idStr)];
      if (!a) return;
      let invested = Math.max(0, a.openingBalancePaise || 0), withdrawn = 0;
      txns.forEach(function (t) {
        if (t.linkedAssetId) return;
        const tp = LedgerEngine.typeOf(snap, t.subCategoryId);
        if (tp === 'INVESTMENT') {
          const w = LedgerEngine.isInvestmentWithdrawal(snap, t);
          if (!w && Number(t.toAccountId) === Number(a.id)) invested += t.amountPaise;
          else if (w && Number(t.fromAccountId) === Number(a.id)) withdrawn += t.amountPaise;
        } else if (tp === 'TRANSFER' && LedgerEngine.isInvestmentAccount(a)) {
          if (Number(t.toAccountId) === Number(a.id) && !LedgerEngine.isInvestmentAccount(accMap[t.fromAccountId])) invested += t.amountPaise;
          else if (Number(t.fromAccountId) === Number(a.id) && !LedgerEngine.isInvestmentAccount(accMap[t.toAccountId])) withdrawn += t.amountPaise;
        }
      });
      if (a.archived && !invested && !withdrawn) return;
      const ret = PortfolioEngine.computeInvestmentReturn(invested, withdrawn);
      out.push(Object.assign({
        account: a, investedPaise: invested, withdrawnPaise: withdrawn, balancePaise: Math.max(0, bal[a.id] || 0), holdingsPct: 0
      }, ret));
    });
    const totalW = MoneyUtil.sum(out, function (h) { return h.balancePaise > 0 ? h.balancePaise : Math.max(0, h.investedPaise - h.withdrawnPaise); });
    return out.map(function (h) {
      const w = h.balancePaise > 0 ? h.balancePaise : Math.max(0, h.investedPaise - h.withdrawnPaise);
      return Object.assign({}, h, { holdingsPct: totalW > 0 ? (w * 100) / totalW : 0 });
    });
  },
  isLoanEntity: function (snap, entity, asOfIso) {
    if (!entity || entity.isSelf) return false;
    if (entity.isLoanEntity) return true;
    if ((snap.Accounts || []).some(function (a) { return Number(a.ownerPersonId) === Number(entity.id) && a.kind === 'LOAN'; })) return true;
    return LedgerEngine.upTo(snap, asOfIso).some(function (t) {
      return Number(t.loanPersonId) === Number(entity.id) || (LedgerEngine.typeOf(snap, t.subCategoryId) === 'LOAN' && Number(t.personId) === Number(entity.id));
    });
  },
  entityInvestmentSummaries: function (snap, asOfIso) {
    const txns = LedgerEngine.upTo(snap, asOfIso);
    const bal = LedgerEngine.balances(snap, asOfIso);
    const nonLoans = (snap.Entities || []).filter(function (e) { return !e.isSelf && !PortfolioEngine.isLoanEntity(snap, e, asOfIso); });
    const draft = nonLoans.map(function (ent) {
      const owned = (snap.Accounts || []).filter(function (a) { return Number(a.ownerPersonId) === Number(ent.id) && !a.archived; });
      const ownedIds = {};
      owned.forEach(function (a) { ownedIds[a.id] = true; });
      const accRows = owned.map(function (a) {
        let putIn = Math.max(0, a.openingBalancePaise || 0), gotBack = 0;
        txns.forEach(function (t) {
          if (Number(t.toAccountId) === Number(a.id)) putIn += t.amountPaise;
          if (Number(t.fromAccountId) === Number(a.id)) gotBack += t.amountPaise;
        });
        const ret = PortfolioEngine.computeInvestmentReturn(putIn, gotBack);
        return Object.assign({ account: a, investedPaise: putIn, withdrawnPaise: gotBack, balancePaise: Math.max(0, bal[a.id] || 0), holdingsPct: 0 }, ret);
      });
      let putInTotal = MoneyUtil.sum(accRows, function (r) { return r.investedPaise; });
      let gotBackTotal = MoneyUtil.sum(accRows, function (r) { return r.withdrawnPaise; });
      txns.forEach(function (t) {
        const touches = (t.fromAccountId && ownedIds[t.fromAccountId]) || (t.toAccountId && ownedIds[t.toAccountId]);
        if (!touches && Number(t.personId) === Number(ent.id)) {
          const tp = LedgerEngine.typeOf(snap, t.subCategoryId);
          if (tp === 'INCOME') gotBackTotal += t.amountPaise;
          else if (tp === 'INVESTMENT') { if (LedgerEngine.isInvestmentWithdrawal(snap, t)) gotBackTotal += t.amountPaise; else putInTotal += t.amountPaise; }
          else if (tp === 'EXPENSE' || tp === 'INSURANCE') putInTotal += t.amountPaise;
        }
      });
      const netBal = MoneyUtil.sum(accRows, function (r) { return r.balancePaise; });
      const profit = Math.max(0, gotBackTotal - putInTotal);
      return { entity: ent, putInPaise: putInTotal, gotBackPaise: gotBackTotal, netBalancePaise: netBal, profitPaise: profit, holdingsPct: 0, accounts: accRows };
    });
    const selfBasis = MoneyUtil.sum(PortfolioEngine.accountHoldings(snap, asOfIso), function (h) { return h.balancePaise > 0 ? h.balancePaise : Math.max(0, h.investedPaise - h.withdrawnPaise); });
    const entBasis = MoneyUtil.sum(draft, function (s) { return s.netBalancePaise > 0 ? s.netBalancePaise : Math.max(0, s.putInPaise - s.gotBackPaise); });
    const totalBasis = selfBasis + entBasis;
    return draft.map(function (s) {
      const ew = s.netBalancePaise > 0 ? s.netBalancePaise : Math.max(0, s.putInPaise - s.gotBackPaise);
      return Object.assign({}, s, { holdingsPct: totalBasis > 0 ? (ew * 100) / totalBasis : 0 });
    });
  },
  entityLoanSummaries: function (snap, asOfIso) {
    const me = Number(LedgerEngine.selfEntity(snap).id);
    const txns = LedgerEngine.upTo(snap, asOfIso);
    const dues = LedgerEngine.dues(snap, asOfIso);
    return (snap.Entities || []).filter(function (e) { return !e.isSelf && PortfolioEngine.isLoanEntity(snap, e, asOfIso); }).map(function (ent) {
      const due = dues.find(function (d) { return (d.debtorId === Number(ent.id) && d.creditorId === me) || (d.creditorId === Number(ent.id) && d.debtorId === me); });
      const netOut = !due ? 0 : (due.debtorId === Number(ent.id) ? due.amountPaise : -due.amountPaise);
      let count = 0, gave = Math.max(0, ent.openingDuePaise || 0), got = Math.max(0, -(ent.openingDuePaise || 0));
      txns.forEach(function (t) {
        const eff = LedgerEngine.effect(snap, t);
        const touches = Number(t.loanPersonId) === Number(ent.id) || eff.debts.some(function (d) { return d.debtorId === Number(ent.id) || d.creditorId === Number(ent.id); });
        if (touches) count++;
        eff.debts.forEach(function (d) {
          if (d.debtorId === Number(ent.id) && d.creditorId === me) gave += d.amountPaise;
          else if (d.creditorId === Number(ent.id) && d.debtorId === me) got += d.amountPaise;
        });
      });
      const isLender = netOut >= 0 && gave >= got;
      const basis = isLender ? gave : got;
      const settled = isLender ? got : gave;
      const progress = basis > 0 ? Math.min(100, (settled * 100) / basis) : (count > 0 && netOut === 0 ? 100 : 0);
      return {
        entity: ent,
        principalLentPaise: gave,
        principalBorrowedPaise: got,
        netOutstandingPaise: netOut,
        interestOrExtraPaise: (basis > 0 && settled > basis) ? (settled - basis) : 0,
        repaymentProgressPct: progress,
        txCount: count
      };
    });
  },
  netWorth: function (snap, asOfIso) {
    const me = Number(LedgerEngine.selfEntity(snap).id);
    const bal = LedgerEngine.balances(snap, asOfIso);
    const txnsUpTo = LedgerEngine.upTo(snap, asOfIso);
    const myAccs = (snap.Accounts || []).filter(function (a) { return Number(a.ownerPersonId) === me; });
    const cashAccs = myAccs.filter(function (a) { return !LedgerEngine.isInvestmentAccount(a); });
    const invAccs = myAccs.filter(function (a) { return LedgerEngine.isInvestmentAccount(a); });

    const cash = MoneyUtil.sum(cashAccs.filter(function (a) { return (bal[a.id] || 0) > 0; }), function (a) { return bal[a.id]; });
    const cardOverdraft = -MoneyUtil.sum(cashAccs.filter(function (a) { return (bal[a.id] || 0) < 0; }), function (a) { return bal[a.id]; });
    const accountInvSum = MoneyUtil.sum(invAccs, function (a) { return Math.max(0, bal[a.id] || 0); });

    // Console Assets (live uses currentValuePaise; historical replays from initialPrincipalPaise + linked txns)
    const consoleAssets = !asOfIso
      ? MoneyUtil.sum((snap.InvestmentAssets || []).filter(function (a) { return a.isActive !== false; }), function (a) { return Math.max(0, a.currentValuePaise || 0); })
      : MoneyUtil.sum((snap.InvestmentAssets || []).filter(function (a) { return a.isActive !== false && (!a.setupDate || a.setupDate <= asOfIso); }), function (a) {
          let cur = Object.assign({}, a, { currentValuePaise: Math.max(0, a.initialPrincipalPaise || 0) });
          txnsUpTo.filter(function (t) { return Number(t.linkedAssetId) === Number(a.id); }).forEach(function (t) {
            cur = ConsoleEngine.applyAssetDelta(cur, t.transactionNature, t.amountPaise, false);
          });
          return Math.max(0, cur.currentValuePaise || 0);
        });

    // Console Loans (live uses currentOutstandingPaise; historical replays from totalSanctionedPaise - EMI_PRINCIPAL)
    const consoleLoanDebt = !asOfIso
      ? MoneyUtil.sum((snap.LoanAccounts || []).filter(function (l) { return !l.isClosed; }), function (l) { return Math.max(0, l.currentOutstandingPaise || 0); })
      : MoneyUtil.sum((snap.LoanAccounts || []).filter(function (l) { return !l.startDate || l.startDate <= asOfIso; }), function (l) {
          let cur = Object.assign({}, l, { currentOutstandingPaise: Math.max(0, l.totalSanctionedPaise || 0), isClosed: false });
          txnsUpTo.filter(function (t) { return Number(t.linkedLoanId) === Number(l.id); }).forEach(function (t) {
            cur = ConsoleEngine.applyLoanDelta(cur, t.transactionNature, t.amountPaise, false);
          });
          return Math.max(0, cur.currentOutstandingPaise || 0);
        });

    const dues = LedgerEngine.dues(snap, asOfIso);
    const receivable = MoneyUtil.sum(dues.filter(function (d) { return d.creditorId === me; }), function (d) { return d.amountPaise; });
    const payable = MoneyUtil.sum(dues.filter(function (d) { return d.debtorId === me; }), function (d) { return d.amountPaise; });

    const totalAssets = cash + consoleAssets + accountInvSum + receivable;
    const totalLiabilities = cardOverdraft + payable + consoleLoanDebt;
    return {
      cashPaise: cash,
      consoleAssetsPaise: consoleAssets,
      accountInvestmentsPaise: accountInvSum,
      investmentsPaise: consoleAssets + accountInvSum,
      receivablePaise: receivable,
      cardAndOverdraftPaise: cardOverdraft,
      consoleLoanDebtPaise: consoleLoanDebt,
      payablePaise: payable,
      assetsPaise: totalAssets,
      liabilitiesPaise: totalLiabilities,
      netWorthPaise: totalAssets - totalLiabilities,
      dues: dues
    };
  }
};

const RecurringScheduler = {
  dueOccurrences: function (rule, nowIso) {
    if (!rule || !rule.isActive || !rule.nextDueTimestamp) return { dates: [], nextDue: rule ? rule.nextDueTimestamp : null, stillActive: false };
    const cutoff = (rule.endTimestamp && rule.endTimestamp < nowIso) ? rule.endTimestamp : nowIso;
    let due = rule.nextDueTimestamp;
    const dates = [];
    let steps = 0;
    while (due <= cutoff && steps < 120) {
      dates.push(due);
      due = MoneyUtil.addStep(due, rule.frequency || 'MONTHLY', 1);
      steps++;
    }
    const stillActive = !rule.endTimestamp || due <= rule.endTimestamp;
    return { dates: dates, nextDue: due, stillActive: stillActive };
  }
};

const BulkEntryGenerator = {
  occurrences: function (fromIso, toIso, freq) {
    if (!fromIso || !toIso || fromIso > toIso) return [];
    const out = [];
    for (let step = 0; step < 500; step++) {
      const next = step === 0 ? fromIso : MoneyUtil.addStep(fromIso, freq || 'MONTHLY', step);
      if (!next || next > toIso) break;
      out.push(next);
    }
    return out;
  }
};

/**
 * Safe recursive-descent expression parser (NO eval()).
 * Supports + - * / × ÷ − % ( ) and decimals.
 */
const FinanceCalculators = {
  evaluateExpression: function (expr) {
    const raw = String(expr || '')
      .replace(/\s+/g, '')
      .replace(/×/g, '*')
      .replace(/÷/g, '/')
      .replace(/\u2212/g, '-');
    if (!raw) return { ok: false, value: 0, formatted: '0', error: 'Empty' };
    if (!/^[0-9+\-*/().%]+$/.test(raw)) return { ok: false, value: 0, formatted: 'Error', error: 'Invalid character' };

    let pos = 0;
    function peek() { return raw[pos]; }
    function consume() { return raw[pos++]; }

    function parseExpr() {
      let val = parseTerm();
      while (peek() === '+' || peek() === '-') {
        const op = consume();
        const rhs = parseTerm();
        val = op === '+' ? val + rhs : val - rhs;
      }
      return val;
    }
    function parseTerm() {
      let val = parseUnary();
      while (peek() === '*' || peek() === '/') {
        const op = consume();
        const rhs = parseUnary();
        if (op === '/') {
          if (rhs === 0) throw new Error('Division by zero');
          val = val / rhs;
        } else {
          val = val * rhs;
        }
      }
      return val;
    }
    function parseUnary() {
      if (peek() === '+') { consume(); return parseUnary(); }
      if (peek() === '-') { consume(); return -parseUnary(); }
      return parsePostfix();
    }
    function parsePostfix() {
      let val = parsePrimary();
      while (peek() === '%') {
        consume();
        val = val / 100;
      }
      return val;
    }
    function parsePrimary() {
      if (peek() === '(') {
        consume();
        const val = parseExpr();
        if (consume() !== ')') throw new Error('Mismatched parenthesis');
        return val;
      }
      let numStr = '';
      let dotCount = 0;
      while (pos < raw.length && ((raw[pos] >= '0' && raw[pos] <= '9') || raw[pos] === '.')) {
        if (raw[pos] === '.') dotCount++;
        if (dotCount > 1) throw new Error('Invalid number');
        numStr += consume();
      }
      if (!numStr || numStr === '.') throw new Error('Syntax error');
      return Number(numStr);
    }

    try {
      const result = parseExpr();
      if (pos !== raw.length || !isFinite(result)) {
        return { ok: false, value: 0, formatted: 'Error', error: 'Syntax error' };
      }
      const rounded = Math.round(result * 1000000) / 1000000;
      return { ok: true, value: rounded, formatted: String(rounded), error: null };
    } catch (err) {
      return { ok: false, value: 0, formatted: 'Error', error: err.message };
    }
  },
  sip: function (monthlyRupees, annualRatePct, years, annualStepUpPct) {
    const p = Math.max(0, Number(monthlyRupees) || 0);
    const r = Math.max(0, Number(annualRatePct) || 0) / 100 / 12;
    const yrs = Math.max(0, Math.min(80, parseInt(years, 10) || 0));
    const stepUp = Math.max(0, Number(annualStepUpPct) || 0) / 100;
    let invested = 0, maturity = 0, curMonthly = p;
    for (let y = 0; y < yrs; y++) {
      for (let m = 0; m < 12; m++) {
        invested += curMonthly;
        const rem = ((yrs - y) * 12) - m;
        maturity += r <= 0 ? curMonthly : curMonthly * Math.pow(1 + r, rem);
      }
      curMonthly *= (1 + stepUp);
    }
    const returns = Math.max(0, maturity - invested);
    return {
      investedPaise: Math.round(invested * 100),
      returnsPaise: Math.round(returns * 100),
      maturityPaise: Math.round(maturity * 100),
      gainPct: invested > 0 ? (returns * 100) / invested : 0
    };
  },
  loanEmi: function (principalRupees, annualRatePct, tenureMonths, extraMonthlyRupees) {
    const P = Math.max(0, Number(principalRupees) || 0);
    const R = Math.max(0, Number(annualRatePct) || 0) / 100 / 12;
    const N = Math.max(1, Math.min(600, parseInt(tenureMonths, 10) || 1));
    const extra = Math.max(0, Number(extraMonthlyRupees) || 0);
    const baseEmi = R > 0 ? (P * R * Math.pow(1 + R, N)) / (Math.pow(1 + R, N) - 1) : P / N;
    const effPay = baseEmi + extra;
    let bal = P, totalPaid = 0, months = 0;
    while (bal > 0.01 && months < 1200) {
      const interestM = bal * R;
      let prin = effPay - interestM;
      if (prin <= 0) break;
      if (prin > bal) prin = bal;
      totalPaid += interestM + prin;
      bal -= prin;
      months++;
    }
    const baseInterest = Math.max(0, baseEmi * N - P);
    const totalInterest = Math.max(0, totalPaid - P);
    return {
      baseEmiPaise: Math.round(baseEmi * 100),
      effectivePayPaise: Math.round(effPay * 100),
      totalInterestPaise: Math.round(totalInterest * 100),
      totalPayablePaise: Math.round(totalPaid * 100),
      payoffMonths: months,
      monthsSaved: extra > 0 ? Math.max(0, N - months) : 0,
      interestSavedPaise: extra > 0 ? Math.max(0, Math.round((baseInterest - totalInterest) * 100)) : 0
    };
  }
};

const BulkUpdateEngine = {
  normalizeBound: function (val, isEnd) {
    const s = String(val == null ? '' : val).trim();
    if (!s) return '';
    if (/^\d{4}-\d{2}-\d{2}$/.test(s)) return s + (isEnd ? 'T23:59' : 'T00:00');
    return s.slice(0, 16);
  },
  match: function (snap, criteria) {
    const desc = String(criteria && criteria.description || '').trim().toLowerCase();
    const fromAt = BulkUpdateEngine.normalizeBound(criteria && criteria.fromAt, false);
    const toAt = BulkUpdateEngine.normalizeBound(criteria && criteria.toAt, true);
    if (!desc) return { error: 'Enter a description to match.', rows: [], totalPaise: 0 };
    if (fromAt && toAt && fromAt > toAt) {
      return { error: 'From date & time must be before or equal to To date & time.', rows: [], totalPaise: 0 };
    }
    const rows = (snap.Transactions || []).filter(function (t) {
      if (String(t.note || '').trim().toLowerCase() !== desc) return false;
      const ts = String(t.timestamp || '').slice(0, 16);
      if (fromAt && ts < fromAt) return false;
      if (toAt && ts > toAt) return false;
      return true;
    }).sort(function (a, b) {
      return String(b.timestamp).localeCompare(String(a.timestamp)) || (Number(b.id) - Number(a.id));
    });
    return {
      error: null,
      rows: rows,
      totalPaise: MoneyUtil.sum(rows, function (t) { return t.amountPaise; })
    };
  },
  hasChanges: function (patch) {
    if (!patch) return false;
    return !!(
      String(patch.newNote || '').trim() !== '' ||
      patch.subCategoryId ||
      patch.fromAccountId ||
      patch.toAccountId ||
      patch.personId ||
      String(patch.amountText == null ? '' : patch.amountText).trim() !== '' ||
      (patch.amountPaise != null && patch.amountPaise !== '') ||
      patch.important === true || patch.important === false ||
      patch.important === 'true' || patch.important === 'false' ||
      patch.loanDirection ||
      patch.loanPersonId ||
      patch.linkedAssetId ||
      patch.linkedLoanId ||
      patch.linkedInsuranceId ||
      patch.transactionNature
    );
  },
  plan: function (snap, criteria, patch) {
    const matched = BulkUpdateEngine.match(snap, criteria);
    if (matched.error) return { error: matched.error };
    if (!matched.rows.length) return { error: 'No existing entries match that description and time range.' };
    if (!BulkUpdateEngine.hasChanges(patch)) return { error: 'Choose at least one field to update.' };

    const hasAmtText = String(patch.amountText == null ? '' : patch.amountText).trim() !== '';
    const hasAmtPaise = patch.amountPaise != null && patch.amountPaise !== '';
    const hasAmt = hasAmtText || hasAmtPaise;
    let nextAmt = null;
    if (hasAmt) {
      nextAmt = hasAmtPaise ? Math.round(Number(patch.amountPaise)) : MoneyUtil.parsePaise(patch.amountText);
      if (!isFinite(nextAmt) || nextAmt <= 0) return { error: 'Enter a valid amount above zero.' };
    }

    const newNote = String(patch.newNote == null ? '' : patch.newNote).trim();
    const nextSubId = patch.subCategoryId ? Number(patch.subCategoryId) : null;
    const subMap = MoneyUtil.byId(snap.SubCategories);
    const entMap = MoneyUtil.byId(snap.Entities);
    if (nextSubId && !subMap[nextSubId]) return { error: 'Choose a valid sub-category.' };
    const nextPersonId = patch.personId ? Number(patch.personId) : null;
    if (nextPersonId && !entMap[nextPersonId]) return { error: 'Choose a valid entity.' };

    const nextTransactions = (snap.Transactions || []).map(function (t) { return Object.assign({}, t); });
    const txIdxById = {};
    nextTransactions.forEach(function (t, i) { txIdxById[Number(t.id)] = i; });
    const nextAssets = (snap.InvestmentAssets || []).map(function (a) { return Object.assign({}, a); });
    const nextLoans = (snap.LoanAccounts || []).map(function (l) { return Object.assign({}, l); });
    const nextPolicies = (snap.InsurancePolicies || []).map(function (p) { return Object.assign({}, p); });
    let assetsDirty = false, loansDirty = false, policiesDirty = false;
    const policyLatestAt = {};
    let updatedCount = 0;

    for (let i = 0; i < matched.rows.length; i++) {
      const prevTx = matched.rows[i];
      const existingSplits = LedgerEngine.splitsFor(snap, prevTx.id);
      if (hasAmt && nextAmt !== Number(prevTx.amountPaise) && existingSplits.length) {
        return { error: 'Cannot bulk-change amount because entry on ' + prevTx.timestamp + ' has split shares.' };
      }
      const nextTx = Object.assign({}, prevTx);
      if (newNote !== '') nextTx.note = newNote;
      if (nextSubId) {
        nextTx.subCategoryId = nextSubId;
        const tp = LedgerEngine.typeOf(snap, nextSubId);
        if (tp === 'LOAN' && !nextTx.loanDirection) nextTx.loanDirection = 'GIVE';
        if (tp !== 'LOAN') { nextTx.loanPersonId = null; nextTx.loanDirection = ''; }
      }
      if (patch.loanDirection) nextTx.loanDirection = String(patch.loanDirection);
      if (patch.loanPersonId === '__NONE__') nextTx.loanPersonId = null;
      else if (patch.loanPersonId) nextTx.loanPersonId = Number(patch.loanPersonId);
      if (patch.fromAccountId === '__NONE__') nextTx.fromAccountId = null;
      else if (patch.fromAccountId) nextTx.fromAccountId = Number(patch.fromAccountId);
      if (patch.toAccountId === '__NONE__') nextTx.toAccountId = null;
      else if (patch.toAccountId) nextTx.toAccountId = Number(patch.toAccountId);
      if (nextPersonId) nextTx.personId = nextPersonId;
      if (hasAmt) nextTx.amountPaise = nextAmt;
      if (patch.important === true || patch.important === 'true') nextTx.important = true;
      else if (patch.important === false || patch.important === 'false') nextTx.important = false;
      if (patch.linkedAssetId === '__NONE__') nextTx.linkedAssetId = null;
      else if (patch.linkedAssetId) nextTx.linkedAssetId = Number(patch.linkedAssetId);
      if (patch.linkedLoanId === '__NONE__') nextTx.linkedLoanId = null;
      else if (patch.linkedLoanId) nextTx.linkedLoanId = Number(patch.linkedLoanId);
      if (patch.linkedInsuranceId === '__NONE__') nextTx.linkedInsuranceId = null;
      else if (patch.linkedInsuranceId) nextTx.linkedInsuranceId = Number(patch.linkedInsuranceId);
      if (patch.transactionNature === '__NONE__') nextTx.transactionNature = '';
      else if (patch.transactionNature) nextTx.transactionNature = String(patch.transactionNature);

      const vErr = LedgerEngine.validate(snap, nextTx, existingSplits);
      if (vErr) return { error: 'Entry on ' + prevTx.timestamp + ': ' + vErr };

      const assetChanged = (Number(prevTx.linkedAssetId) || 0) !== (Number(nextTx.linkedAssetId) || 0) ||
        String(prevTx.transactionNature || '') !== String(nextTx.transactionNature || '') ||
        Number(prevTx.amountPaise) !== Number(nextTx.amountPaise);
      const loanChanged = (Number(prevTx.linkedLoanId) || 0) !== (Number(nextTx.linkedLoanId) || 0) ||
        String(prevTx.transactionNature || '') !== String(nextTx.transactionNature || '') ||
        Number(prevTx.amountPaise) !== Number(nextTx.amountPaise);

      if (assetChanged) {
        if (prevTx.linkedAssetId) {
          const ai = nextAssets.findIndex(function (a) { return Number(a.id) === Number(prevTx.linkedAssetId); });
          if (ai >= 0) {
            nextAssets[ai] = ConsoleEngine.applyAssetDelta(nextAssets[ai], prevTx.transactionNature, prevTx.amountPaise, true);
            assetsDirty = true;
          }
        }
        if (nextTx.linkedAssetId) {
          const ai2 = nextAssets.findIndex(function (a) { return Number(a.id) === Number(nextTx.linkedAssetId); });
          if (ai2 >= 0) {
            nextAssets[ai2] = ConsoleEngine.applyAssetDelta(nextAssets[ai2], nextTx.transactionNature, nextTx.amountPaise, false);
            assetsDirty = true;
          }
        }
      }
      if (loanChanged) {
        if (prevTx.linkedLoanId) {
          const li = nextLoans.findIndex(function (l) { return Number(l.id) === Number(prevTx.linkedLoanId); });
          if (li >= 0) {
            nextLoans[li] = ConsoleEngine.applyLoanDelta(nextLoans[li], prevTx.transactionNature, prevTx.amountPaise, true);
            loansDirty = true;
          }
        }
        if (nextTx.linkedLoanId) {
          const li2 = nextLoans.findIndex(function (l) { return Number(l.id) === Number(nextTx.linkedLoanId); });
          if (li2 >= 0) {
            nextLoans[li2] = ConsoleEngine.applyLoanDelta(nextLoans[li2], nextTx.transactionNature, nextTx.amountPaise, false);
            loansDirty = true;
          }
        }
      }
      if (nextTx.linkedInsuranceId && Number(prevTx.linkedInsuranceId) !== Number(nextTx.linkedInsuranceId)) {
        const key = String(nextTx.linkedInsuranceId);
        if (!policyLatestAt[key] || String(nextTx.timestamp) > policyLatestAt[key]) {
          policyLatestAt[key] = String(nextTx.timestamp);
        }
      }
      const tidx = txIdxById[Number(nextTx.id)];
      if (tidx != null) {
        nextTransactions[tidx] = nextTx;
        updatedCount++;
      }
    }

    Object.keys(policyLatestAt).forEach(function (polKey) {
      const pi = nextPolicies.findIndex(function (p) { return Number(p.id) === Number(polKey); });
      if (pi >= 0) {
        nextPolicies[pi] = ConsoleEngine.applyInsurancePayment(nextPolicies[pi], policyLatestAt[polKey]);
        policiesDirty = true;
      }
    });

    return {
      error: null,
      count: updatedCount,
      nextTransactions: nextTransactions,
      nextAssets: nextAssets,
      nextLoans: nextLoans,
      nextPolicies: nextPolicies,
      assetsDirty: assetsDirty,
      loansDirty: loansDirty,
      policiesDirty: policiesDirty
    };
  }
};

