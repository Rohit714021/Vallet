/**
 * Vault - Daily Time-Driven Triggers & Email Reminders (Triggers.gs)
 * Automatically processes due RecurringRules and emails budget/insurance/reminder digests via MailApp.
 */

const DAILY_TRIGGER_HANDLER = 'runDailyJobs';

function isDailyTriggerActive_() {
  try {
    return ScriptApp.getProjectTriggers().some(function (t) {
      return t.getHandlerFunction() === DAILY_TRIGGER_HANDLER;
    });
  } catch (_) {
    return false;
  }
}

function installDailyTrigger() {
  removeDailyTrigger();
  ScriptApp.newTrigger(DAILY_TRIGGER_HANDLER)
    .timeBased()
    .everyDays(1)
    .atHour(8)
    .create();
  return { active: true };
}

function removeDailyTrigger() {
  ScriptApp.getProjectTriggers().forEach(function (t) {
    if (t.getHandlerFunction() === DAILY_TRIGGER_HANDLER) {
      ScriptApp.deleteTrigger(t);
    }
  });
  return { active: false };
}

function runDailyJobs() {
  const nowIso = MoneyUtil.nowIso();
  const reminders = [];
  let autoLogged = 0;

  const snap = withLock_(function () {
    const ss = getSpreadsheet_();
    const s = readSnapshotFresh_();
    let txDirty = false, recDirty = false;

    s.RecurringRules.forEach(function (rule) {
      if (!rule.isActive) return;
      const due = RecurringScheduler.dueOccurrences(rule, nowIso);
      if (!due.dates.length) return;
      due.dates.forEach(function (ts) {
        if (rule.isReminderOnly) {
          reminders.push('Recurring reminder: ' + rule.title + ' (' + MoneyUtil.formatPaise(rule.amountPaise) + ') due ' + ts.replace('T', ' '));
        } else if (s.SubCategories.some(function (sc) { return Number(sc.id) === Number(rule.subCategoryId); })) {
          upsertRow_(s.Transactions, {
            id: 0,
            timestamp: ts,
            amountPaise: rule.amountPaise,
            subCategoryId: rule.subCategoryId,
            fromAccountId: rule.fromAccountId || null,
            toAccountId: rule.toAccountId || null,
            personId: rule.personId,
            important: !!rule.important,
            note: rule.note || rule.title,
            recurringRuleId: rule.id
          });
          autoLogged++;
          txDirty = true;
        } else {
          reminders.push('Skipped recurring rule "' + rule.title + '": sub-category no longer exists.');
        }
      });
      rule.nextDueTimestamp = due.nextDue;
      rule.lastRunTimestamp = nowIso;
      rule.isActive = due.stillActive;
      recDirty = true;
    });

    if (txDirty) writeTable_(ss, 'Transactions', s.Transactions);
    if (recDirty) writeTable_(ss, 'RecurringRules', s.RecurringRules);
    if (txDirty || recDirty) {
      invalidateCache_();
      putSnapshotCache_(s);
    }
    return s;
  });

  // Collect insurance & budget alerts
  const settings = getSettings_();
  const consoleSum = ConsoleEngine.summarize(snap, nowIso);
  consoleSum.policies.forEach(function (p) {
    if (p.isOverdue) {
      reminders.push('OVERDUE Insurance: ' + p.policy.policyName + ' (' + MoneyUtil.formatPaise(p.policy.premiumAmountPaise) + ') overdue by ' + Math.abs(p.daysUntilDue) + ' day(s).');
    } else if (p.isDueSoon) {
      reminders.push('Upcoming Insurance: ' + p.policy.policyName + ' (' + MoneyUtil.formatPaise(p.policy.premiumAmountPaise) + ') due in ' + p.daysUntilDue + ' day(s).');
    }
  });

  const rep = BudgetEngine.monthReport(snap, MoneyUtil.monthKey(nowIso), settings);
  rep.warnings.forEach(function (w) {
    reminders.push('Over budget: ' + w.name + ' exceeded by ' + MoneyUtil.formatPaise(w.overPaise));
  });

  if (autoLogged > 0 || reminders.length > 0) {
    const email = Session.getActiveUser().getEmail();
    if (email) {
      const lines = [];
      if (autoLogged > 0) lines.push('Auto-logged ' + autoLogged + ' recurring transaction(s).');
      if (reminders.length) {
        lines.push('');
        lines.push('Alerts & Reminders:');
        reminders.forEach(function (r) { lines.push('• ' + r); });
      }
      MailApp.sendEmail({
        to: email,
        subject: 'Vault Daily Digest (' + nowIso.slice(0, 10) + ')',
        body: lines.join('\n')
      });
    }
  }
  return { autoLogged: autoLogged, reminders: reminders.length };
}
