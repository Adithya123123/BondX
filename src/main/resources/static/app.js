(() => {
  'use strict';

  const state = {
    bonds: [],
    sensitivityChart: null,
    elasticityChart: null
  };

  const els = {
    statusBanner: document.getElementById('global-status'),
    bondSelect: document.getElementById('bond-select'),
    bondMetaHint: document.getElementById('bond-meta-hint'),
    settlementDate: document.getElementById('settlement-date'),
    solveMode: document.getElementById('solve-mode'),
    yieldField: document.getElementById('yield-field'),
    cleanPriceField: document.getElementById('clean-price-field'),
    inputYield: document.getElementById('input-yield'),
    inputCleanPrice: document.getElementById('input-clean-price'),
    persistResult: document.getElementById('persist-result'),
    allowStaleMkt: document.getElementById('allow-stale-mkt'),
    pricingSourceBadge: document.getElementById('pricing-source-badge'),
    solverMeta: document.getElementById('solver-meta')
  };

  function showStatus(message, type = 'info') {
    els.statusBanner.textContent = message;
    els.statusBanner.className = `status-banner ${type}`;
    els.statusBanner.hidden = false;
  }

  function clearStatus() {
    els.statusBanner.hidden = true;
    els.statusBanner.textContent = '';
  }

  async function apiFetch(url, options = {}) {
    const resp = await fetch(url, {
      headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
      ...options
    });
    const text = await resp.text();
    const body = text ? JSON.parse(text) : null;
    if (!resp.ok) {
      const msg = body?.message || `HTTP ${resp.status}`;
      const details = body?.details?.length ? ` (${body.details.join('; ')})` : '';
      throw new Error(`${msg}${details}`);
    }
    return body;
  }

  function fmt(num, digits = 4) {
    if (num === null || num === undefined || Number.isNaN(Number(num))) return '--';
    return Number(num).toLocaleString('en-US', {
      minimumFractionDigits: digits,
      maximumFractionDigits: digits
    });
  }

  function fmtPct(decimalVal) {
    if (decimalVal === null || decimalVal === undefined) return '--';
    return `${fmt(Number(decimalVal) * 100, 4)}%`;
  }

  // Accessible tab controller (supports click + Left/Right arrow keys)
  function initTabs() {
    const tabs = [...document.querySelectorAll('[role="tab"]')];
    const panels = [...document.querySelectorAll('[role="tabpanel"]')];

    function activate(tab) {
      tabs.forEach((t, idx) => {
        const selected = t === tab;
        t.setAttribute('aria-selected', String(selected));
        t.tabIndex = selected ? 0 : -1;
        panels[idx].hidden = !selected;
      });
    }

    tabs.forEach((tab, idx) => {
      tab.addEventListener('click', () => activate(tab));
      tab.addEventListener('keydown', (e) => {
        if (e.key === 'ArrowRight') {
          const next = tabs[(idx + 1) % tabs.length];
          next.focus();
          activate(next);
        } else if (e.key === 'ArrowLeft') {
          const prev = tabs[(idx - 1 + tabs.length) % tabs.length];
          prev.focus();
          activate(prev);
        }
      });
    });
  }

  function syncModeInputs() {
    const mode = els.solveMode.value;
    els.yieldField.hidden = mode !== 'PRICE_FROM_YIELD';
    els.cleanPriceField.hidden = mode !== 'SOLVE_YTM_FROM_CLEAN';
  }

  function selectedBond() {
    const id = Number(els.bondSelect.value);
    return state.bonds.find((b) => b.id === id) || null;
  }

  function updateBondHint() {
    const bond = selectedBond();
    if (!bond) {
      els.bondMetaHint.textContent = 'No persisted bonds found. Create one in Bond Master.';
      return;
    }
    els.bondMetaHint.textContent =
      `${bond.bondType} | Face ${bond.currency} ${fmt(bond.faceValue, 2)} | ` +
      `Coupon ${fmtPct(bond.couponRate)} ${bond.couponFrequency} | ` +
      `DCC: ${bond.conventions.dayCountConvention} | Maturity: ${bond.maturityDate}`;

    // Pick a sensible default settlement date between issueDate and maturityDate
    if (!els.settlementDate.value || els.settlementDate.value < bond.issueDate || els.settlementDate.value >= bond.maturityDate) {
      const today = new Date().toISOString().slice(0, 10);
      if (today >= bond.issueDate && today < bond.maturityDate) {
        els.settlementDate.value = today;
      } else {
        els.settlementDate.value = bond.issueDate;
      }
    }
  }

  async function loadBonds() {
    const bonds = await apiFetch('/api/v1/bonds');
    state.bonds = bonds;
    els.bondSelect.innerHTML = '';
    for (const b of bonds) {
      const opt = document.createElement('option');
      opt.value = String(b.id);
      opt.textContent = `${b.isin} — ${b.bondName}`;
      els.bondSelect.appendChild(opt);
    }
    updateBondHint();
    if (bonds.length > 0) {
      await loadSchedule(bonds[0].id);
    }
  }

  async function loadSchedule(bondId) {
    const rows = await apiFetch(`/api/v1/bonds/${bondId}/cash-flows`);
    document.getElementById('schedule-summary').textContent = `${rows.length} Periods`;
    const tbody = document.getElementById('schedule-table-body');
    tbody.innerHTML = rows.map((r) => `
      <tr>
        <td>${r.sequenceNumber}</td>
        <td>${r.accrualStartDate}</td>
        <td>${r.accrualEndDate}</td>
        <td>${r.paymentDate}</td>
        <td>${fmt(r.dayCountFraction, 6)}</td>
        <td>${fmt(r.couponAmount, 4)}</td>
        <td>${fmt(r.principalAmount, 4)}</td>
        <td><strong>${fmt(r.totalAmount, 4)}</strong></td>
        <td>${r.stub ? '<span class="badge badge-warn">STUB</span>' : 'Regular'}</td>
      </tr>
    `).join('');
  }

  async function loadMarketData() {
    const quotes = await apiFetch('/api/v1/market-data');
    const tbody = document.getElementById('market-table-body');
    tbody.innerHTML = quotes.map((q) => `
      <tr>
        <td><strong>${q.instrumentCode}</strong></td>
        <td>${q.quoteType}</td>
        <td>${fmt(q.quoteValue, 6)}</td>
        <td>${q.ageMinutes}</td>
        <td>${q.stale ? '<span class="badge badge-danger">STALE</span>' : '<span class="badge badge-success">FRESH</span>'}</td>
        <td>${q.sourceName}</td>
        <td>${q.simulated ? '<span class="badge badge-warn">SIMULATED</span>' : 'OBSERVED'}</td>
      </tr>
    `).join('');
  }

  async function loadHistory() {
    const history = await apiFetch('/api/v1/pricing/history?limit=25');
    const tbody = document.getElementById('history-table-body');
    tbody.innerHTML = history.map((h) => `
      <tr>
        <td><strong>${h.isin}</strong></td>
        <td>${h.settlementDate}</td>
        <td>${fmtPct(h.ytm)}</td>
        <td>${fmt(h.cleanPrice, 4)}</td>
        <td>${fmt(h.dirtyPrice, 4)}</td>
        <td>${fmt(h.accruedInterest, 4)}</td>
        <td>${fmt(h.modifiedDuration, 4)}</td>
        <td>${fmt(h.convexity, 4)}</td>
      </tr>
    `).join('');
  }

  function renderSensitivity(sensitivity) {
    const tbody = document.getElementById('sensitivity-table-body');
    tbody.innerHTML = sensitivity.scenarios.map((s) => `
      <tr>
        <td>${s.shiftBps > 0 ? '+' : ''}${s.shiftBps}</td>
        <td>${fmtPct(s.shiftedYield)}</td>
        <td><strong>${fmt(s.exactCleanPrice, 4)}</strong></td>
        <td>${fmt(s.exactDirtyPrice, 4)}</td>
        <td>${fmt(s.durationApproxCleanPrice, 4)}</td>
        <td>${fmt(s.durationConvexityApproxCleanPrice, 4)}</td>
        <td>${fmt(s.exactPriceChange, 4)}</td>
        <td>${fmt(s.percentageChange, 2)}%</td>
      </tr>
    `).join('');

    if (!window.Chart) return;
    const ctx = document.getElementById('sensitivity-chart');
    if (state.sensitivityChart) state.sensitivityChart.destroy();
    state.sensitivityChart = new Chart(ctx, {
      type: 'line',
      data: {
        labels: sensitivity.scenarios.map((s) => `${s.shiftBps > 0 ? '+' : ''}${s.shiftBps} bps`),
        datasets: [
          {
            label: 'Exact Clean Price',
            data: sensitivity.scenarios.map((s) => Number(s.exactCleanPrice)),
            borderColor: '#38bdf8',
            backgroundColor: 'rgba(56, 189, 248, 0.15)',
            tension: 0.25,
            borderWidth: 2.5
          },
          {
            label: 'Duration+Convexity Taylor Approx',
            data: sensitivity.scenarios.map((s) => Number(s.durationConvexityApproxCleanPrice)),
            borderColor: '#22c55e',
            borderDash: [5, 5],
            tension: 0.25,
            borderWidth: 2
          },
          {
            label: 'Linear Duration Approx',
            data: sensitivity.scenarios.map((s) => Number(s.durationApproxCleanPrice)),
            borderColor: '#f59e0b',
            borderDash: [2, 4],
            tension: 0,
            borderWidth: 1.8
          }
        ]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { labels: { color: '#e8eef7' } } },
        scales: {
          x: { ticks: { color: '#93a4bd' }, grid: { color: 'rgba(37,50,74,0.6)' } },
          y: { ticks: { color: '#93a4bd' }, grid: { color: 'rgba(37,50,74,0.6)' } }
        }
      }
    });
  }

  function renderPricingOutputs(pricing, solverMetaText = '') {
    document.getElementById('kpi-clean').textContent = fmt(pricing.cleanPrice, 6);
    document.getElementById('kpi-dirty').textContent = fmt(pricing.dirtyPrice, 6);
    document.getElementById('kpi-accrued').textContent = fmt(pricing.accruedInterest, 6);
    document.getElementById('kpi-ytm').textContent = fmtPct(pricing.yieldUsed);
    document.getElementById('kpi-mac-dur').textContent = `${fmt(pricing.riskMetrics.macaulayDuration, 4)} yrs`;
    document.getElementById('kpi-mod-dur').textContent = `${fmt(pricing.riskMetrics.modifiedDuration, 4)} yrs`;
    document.getElementById('kpi-convexity').textContent = fmt(pricing.riskMetrics.convexity, 4);
    document.getElementById('kpi-dv01').textContent = fmt(pricing.riskMetrics.dv01, 4);
    els.solverMeta.textContent = solverMetaText;

    if (pricing.marketDataUsed) {
      els.pricingSourceBadge.textContent = pricing.marketDataUsed.simulated
        ? 'Market Quote (SIMULATED)'
        : 'Market Quote';
      els.pricingSourceBadge.className = pricing.marketDataUsed.stale
        ? 'badge badge-danger'
        : 'badge badge-warn';
    } else {
      els.pricingSourceBadge.textContent = 'Direct Yield Input';
      els.pricingSourceBadge.className = 'badge badge-success';
    }

    renderSensitivity(pricing.riskMetrics);
    // Sync elasticity default P0 with latest clean price
    document.getElementById('el-base-price').value = Number(pricing.cleanPrice).toFixed(4);
  }

  async function runPricing(e) {
    if (e) e.preventDefault();
    clearStatus();
    const bond = selectedBond();
    if (!bond) {
      showStatus('Please create or select a bond first.', 'error');
      return;
    }

    const btn = document.getElementById('run-pricing-btn');
    btn.disabled = true;
    try {
      const mode = els.solveMode.value;
      const settlementDate = els.settlementDate.value;
      let pricing;
      let solverNote = '';

      if (mode === 'SOLVE_YTM_FROM_CLEAN') {
        const ytmRes = await apiFetch('/api/v1/pricing/yield', {
          method: 'POST',
          body: JSON.stringify({
            bondId: bond.id,
            settlementDate,
            cleanPrice: Number(els.inputCleanPrice.value)
          })
        });
        solverNote = `YTM solved via ${ytmRes.methodUsed} in ${ytmRes.iterations} iterations (residual error: ${ytmRes.residualPriceError}).`;
        pricing = await apiFetch('/api/v1/pricing/calculate', {
          method: 'POST',
          body: JSON.stringify({
            bondId: bond.id,
            settlementDate,
            annualYield: ytmRes.ytm,
            useMarketData: false,
            persistResult: els.persistResult.checked
          })
        });
      } else {
        pricing = await apiFetch('/api/v1/pricing/calculate', {
          method: 'POST',
          body: JSON.stringify({
            bondId: bond.id,
            settlementDate,
            annualYield: mode === 'PRICE_FROM_YIELD' ? Number(els.inputYield.value) : null,
            useMarketData: mode === 'PRICE_FROM_MARKET',
            allowStaleMarketData: els.allowStaleMkt.checked,
            persistResult: els.persistResult.checked
          })
        });
      }

      renderPricingOutputs(pricing, solverNote);
      await loadSchedule(bond.id);
      if (els.persistResult.checked) await loadHistory();
    } catch (err) {
      showStatus(err.message, 'error');
    } finally {
      btn.disabled = false;
    }
  }

  async function runAccruedOnly() {
    clearStatus();
    const bond = selectedBond();
    if (!bond) return;
    try {
      const res = await apiFetch('/api/v1/pricing/accrued-interest', {
        method: 'POST',
        body: JSON.stringify({ bondId: bond.id, settlementDate: els.settlementDate.value })
      });
      document.getElementById('kpi-accrued').textContent = fmt(res.accruedInterest, 6);
      showStatus(`Accrued interest (${res.dayCountConvention}): ${fmt(res.accruedInterest, 6)}`, 'success');
    } catch (err) {
      showStatus(err.message, 'error');
    }
  }

  async function runElasticity(e) {
    if (e) e.preventDefault();
    clearStatus();
    const bond = selectedBond();
    try {
      const res = await apiFetch('/api/v1/elasticity/analyze', {
        method: 'POST',
        body: JSON.stringify({
          bondId: bond ? bond.id : null,
          settlementDate: bond ? els.settlementDate.value : null,
          basePrice: Number(document.getElementById('el-base-price').value),
          baseDemandUnits: Number(document.getElementById('el-base-demand').value),
          elasticityCoefficient: Number(document.getElementById('el-coeff').value),
          modelType: document.getElementById('el-model').value,
          simulatedAssumption: true
        })
      });

      document.getElementById('el-regime-badge').textContent = `${res.elasticityRegime} (${res.dataClassification})`;
      document.getElementById('el-regime-badge').className = 'badge badge-warn';
      document.getElementById('elasticity-interpretation').textContent = res.interpretation;
      document.getElementById('elasticity-limitations').innerHTML = res.modelLimitations
        .map((l) => `<li>${l}</li>`)
        .join('');

      document.getElementById('elasticity-table-body').innerHTML = res.scenarios.map((s) => `
        <tr>
          <td>${Number(s.priceShockPct) > 0 ? '+' : ''}${fmt(s.priceShockPct, 2)}%</td>
          <td>${fmt(s.scenarioCleanPrice, 4)}</td>
          <td>${s.impliedYtm !== null ? fmtPct(s.impliedYtm) : '--'}</td>
          <td><strong>${fmt(s.estimatedDemandUnits, 2)}</strong></td>
          <td>${Number(s.demandChangePct) > 0 ? '+' : ''}${fmt(s.demandChangePct, 2)}%</td>
          <td>${fmt(s.projectedMarketValue, 2)}</td>
          <td>${Number(s.revenueChangePct) > 0 ? '+' : ''}${fmt(s.revenueChangePct, 2)}%</td>
        </tr>
      `).join('');

      if (window.Chart) {
        const ctx = document.getElementById('elasticity-chart');
        if (state.elasticityChart) state.elasticityChart.destroy();
        state.elasticityChart = new Chart(ctx, {
          type: 'bar',
          data: {
            labels: res.scenarios.map((s) => `${Number(s.priceShockPct) > 0 ? '+' : ''}${s.priceShockPct}%`),
            datasets: [
              {
                label: 'Estimated Demand (Units)',
                data: res.scenarios.map((s) => Number(s.estimatedDemandUnits)),
                backgroundColor: 'rgba(56, 189, 248, 0.55)',
                borderColor: '#38bdf8',
                borderWidth: 1.5
              }
            ]
          },
          options: {
            responsive: true,
            maintainAspectRatio: false,
            plugins: { legend: { labels: { color: '#e8eef7' } } },
            scales: {
              x: { ticks: { color: '#93a4bd' }, grid: { color: 'rgba(37,50,74,0.6)' } },
              y: { ticks: { color: '#93a4bd' }, grid: { color: 'rgba(37,50,74,0.6)' } }
            }
          }
        });
      }
    } catch (err) {
      showStatus(err.message, 'error');
    }
  }

  async function submitMarketObservation(e) {
    e.preventDefault();
    clearStatus();
    try {
      await apiFetch('/api/v1/market-data', {
        method: 'POST',
        body: JSON.stringify({
          instrumentCode: document.getElementById('mkt-instrument').value.trim(),
          quoteType: document.getElementById('mkt-quote-type').value,
          quoteValue: Number(document.getElementById('mkt-value').value),
          currency: document.getElementById('mkt-currency').value.trim().toUpperCase(),
          sourceName: document.getElementById('mkt-source').value.trim(),
          simulated: document.getElementById('mkt-simulated').checked
        })
      });
      await loadMarketData();
      showStatus('Market observation recorded successfully.', 'success');
    } catch (err) {
      showStatus(err.message, 'error');
    }
  }

  async function submitNewBond(e) {
    e.preventDefault();
    clearStatus();
    try {
      const firstCoupon = document.getElementById('cb-first-coupon').value || null;
      const created = await apiFetch('/api/v1/bonds', {
        method: 'POST',
        body: JSON.stringify({
          isin: document.getElementById('cb-isin').value.trim(),
          issuer: document.getElementById('cb-issuer').value.trim(),
          bondName: document.getElementById('cb-name').value.trim(),
          bondType: document.getElementById('cb-type').value,
          faceValue: Number(document.getElementById('cb-face').value),
          couponRate: Number(document.getElementById('cb-rate').value),
          couponFrequency: document.getElementById('cb-freq').value,
          issueDate: document.getElementById('cb-issue').value,
          firstCouponDate: firstCoupon,
          maturityDate: document.getElementById('cb-maturity').value,
          currency: document.getElementById('cb-currency').value.trim().toUpperCase(),
          conventions: {
            dayCountConvention: document.getElementById('cb-dcc').value,
            businessDayConvention: document.getElementById('cb-bdc').value,
            yieldCompounding: 'PERIODIC',
            roundingMode: 'HALF_EVEN',
            priceScale: 6,
            stubType: firstCoupon ? 'SHORT_FIRST' : 'NONE'
          }
        })
      });
      await loadBonds();
      els.bondSelect.value = String(created.id);
      updateBondHint();
      showStatus(`Created bond ${created.isin} successfully.`, 'success');
    } catch (err) {
      showStatus(err.message, 'error');
    }
  }

  async function bootstrap() {
    initTabs();
    syncModeInputs();

    els.solveMode.addEventListener('change', syncModeInputs);
    els.bondSelect.addEventListener('change', async () => {
      updateBondHint();
      const b = selectedBond();
      if (b) await loadSchedule(b.id);
    });

    document.getElementById('pricing-form').addEventListener('submit', runPricing);
    document.getElementById('run-accrued-btn').addEventListener('click', runAccruedOnly);
    document.getElementById('market-form').addEventListener('submit', submitMarketObservation);
    document.getElementById('elasticity-form').addEventListener('submit', runElasticity);
    document.getElementById('create-bond-form').addEventListener('submit', submitNewBond);
    document.getElementById('refresh-history-btn').addEventListener('click', loadHistory);
    document.getElementById('refresh-all-btn').addEventListener('click', async () => {
      clearStatus();
      await Promise.all([loadBonds(), loadMarketData(), loadHistory()]);
    });

    try {
      await Promise.all([loadBonds(), loadMarketData(), loadHistory()]);
      if (state.bonds.length > 0) {
        await runPricing();
        await runElasticity();
      }
    } catch (err) {
      showStatus(`Initial data load issue: ${err.message}`, 'error');
    }
  }

  document.addEventListener('DOMContentLoaded', bootstrap);
})();
