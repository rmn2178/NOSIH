/* ============================================================================
   NOSIH — Archival SVG Visualization Suite (Non-AI Subtle Theme)
   Pure inline SVG, zero external dependencies, dual-theme CSS variables.
   1. OpenFund Sankey Revenue & Attribution Flow + Licence Boundary Proof Card
   2. CodeTrace File-Origin Provenance Treemap
   3. Succession Countdown & Challenge-Window Gantt Strip
   4. Maintainer Risk Radar 2x2 Bus-Factor & Blast-Radius Matrix
   ============================================================================ */
(function () {
  'use strict';

  function esc(str) {
    return String(str == null ? '' : str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function formatINR(num) {
    const n = Math.round(Number(num) || 0);
    return '₹' + n.toLocaleString('en-IN');
  }

  /* --------------------------------------------------------------------------
     1. OPENFUND SANKEY REVENUE & ATTRIBUTION FLOW + LICENCE BOUNDARY PROOF
     -------------------------------------------------------------------------- */
  function renderRevenueSankey(containerEl, opts) {
    if (!containerEl) return;
    const {
      projectLabel = 'NovaX',
      gross = 1000000,
      agreedShare = 100000,
      retained = 900000,
      bps = 1000,
      allocations = [
        { name: 'Alice', weightPct: 50, amount: 50000 },
        { name: 'Dev A', weightPct: 30, amount: 30000 },
        { name: 'Dev B', weightPct: 20, amount: 20000 }
      ],
      isIndependent = false
    } = opts || {};

    const sharePct = (bps / 100).toFixed(1);
    const retainedPct = (100 - bps / 100).toFixed(1);

    const W = 760;
    const H = 228;
    const col1X = 16;
    const col2X = 276;
    const col3X = 548;
    const nodeW = 14;

    const srcY = 34;
    const srcH = 160;

    let svgBody = '';

    if (isIndependent || agreedShare <= 0) {
      svgBody = `
        <rect x="${col1X}" y="${srcY}" width="${nodeW}" height="${srcH}" rx="2" fill="var(--slate)" />
        <text x="${col1X + 22}" y="${srcY + 20}" class="viz-title">${esc(projectLabel)} Eligible Revenue</text>
        <text x="${col1X + 22}" y="${srcY + 38}" class="viz-mono">${esc(formatINR(gross))}</text>

        <path d="M ${col1X + nodeW} ${srcY + 6} C 150 ${srcY + 6}, 160 ${srcY + 6}, ${col2X} ${srcY + 6}
                 L ${col2X} ${srcY + srcH - 6} C 160 ${srcY + srcH - 6}, 150 ${srcY + srcH - 6}, ${col1X + nodeW} ${srcY + srcH - 6} Z"
              fill="var(--slate)" fill-opacity="0.18" stroke="var(--slate)" stroke-width="1" stroke-dasharray="4 3" />

        <rect x="${col2X}" y="${srcY + 6}" width="${nodeW}" height="${srcH - 12}" rx="2" fill="var(--slate)" />
        <text x="${col2X + 22}" y="${srcY + 28}" class="viz-title">100% Retained by ${esc(projectLabel)}</text>
        <text x="${col2X + 22}" y="${srcY + 46}" class="viz-mono">${esc(formatINR(gross))} · Independent Fork</text>
        <text x="${col2X + 22}" y="${srcY + 72}" class="viz-muted">No EIP-712 revenue agreement signed.</text>
        <text x="${col2X + 22}" y="${srcY + 89}" class="viz-muted">RevenueVault reverts with NoAcceptedAgreement().</text>
        <text x="${col2X + 22}" y="${srcY + 114}" class="viz-mono" fill="var(--sage)">OSS Licence Rights: Unchanged (Apache-2.0 / MIT)</text>
      `;
    } else {
      const retH = Math.max(46, Math.round(srcH * 0.56));
      const shareH = Math.max(44, srcH - retH - 14);
      const retY = srcY;
      const shareY = srcY + retH + 14;

      // Left source bar
      svgBody += `
        <rect x="${col1X}" y="${srcY}" width="${nodeW}" height="${srcH}" rx="2" fill="var(--steel)" />
        <text x="${col1X + 22}" y="${srcY + 16}" class="viz-title">${esc(projectLabel)} Revenue</text>
        <text x="${col1X + 22}" y="${srcY + 34}" class="viz-mono">${esc(formatINR(gross))}</text>
        <text x="${col1X + 22}" y="${srcY + 50}" class="viz-muted">SIMULATED · EIP-712 Active</text>
      `;

      // Ribbon 1: Source -> Retained
      svgBody += `
        <path d="M ${col1X + nodeW} ${srcY}
                 C 155 ${srcY}, 165 ${retY}, ${col2X} ${retY}
                 L ${col2X} ${retY + retH}
                 C 165 ${retY + retH}, 155 ${srcY + retH}, ${col1X + nodeW} ${srcY + retH} Z"
              fill="var(--slate)" fill-opacity="0.16" stroke="var(--slate)" stroke-width="0.75" />
        <rect x="${col2X}" y="${retY}" width="${nodeW}" height="${retH}" rx="2" fill="var(--slate)" />
        <text x="${col2X + 22}" y="${retY + 18}" class="viz-title">Retained (${retainedPct}%)</text>
        <text x="${col2X + 22}" y="${retY + 36}" class="viz-mono">${esc(formatINR(retained))}</text>
      `;

      // Ribbon 2: Source -> Voluntary Share Pool
      svgBody += `
        <path d="M ${col1X + nodeW} ${srcY + retH}
                 C 155 ${srcY + retH}, 165 ${shareY}, ${col2X} ${shareY}
                 L ${col2X} ${shareY + shareH}
                 C 165 ${shareY + shareH}, 155 ${srcY + srcH}, ${col1X + nodeW} ${srcY + srcH} Z"
              fill="var(--sage)" fill-opacity="0.22" stroke="var(--sage)" stroke-width="1" />
        <rect x="${col2X}" y="${shareY}" width="${nodeW}" height="${shareH}" rx="2" fill="var(--sage)" />
        <text x="${col2X + 22}" y="${shareY + 18}" class="viz-title">Voluntary Pool (${sharePct}%)</text>
        <text x="${col2X + 22}" y="${shareY + 36}" class="viz-mono" fill="var(--sage)">${esc(formatINR(agreedShare))}</text>
      `;

      // Fan out Voluntary Share Pool -> Contributors (Column 3)
      const list = allocations.length ? allocations : [{ name: 'Alice', weightPct: 100, amount: agreedShare }];
      const totalGap = Math.max(0, (list.length - 1) * 10);
      const availH = 166 - totalGap;
      let curRightY = 30;
      let curSrcOffset = shareY;

      list.forEach((a, idx) => {
        const frac = agreedShare > 0 ? Math.max(0.12, a.amount / agreedShare) : 1 / list.length;
        const h = Math.max(24, Math.round(availH * frac));
        const srcSliceH = Math.max(8, (shareH * (a.amount / Math.max(1, agreedShare))));
        const y0 = curSrcOffset;
        const y1 = Math.min(shareY + shareH, curSrcOffset + srcSliceH);
        const targetY0 = curRightY;
        const targetY1 = curRightY + h;

        svgBody += `
          <path d="M ${col2X + nodeW} ${y0}
                   C 425 ${y0}, 435 ${targetY0}, ${col3X} ${targetY0}
                   L ${col3X} ${targetY1}
                   C 435 ${targetY1}, 425 ${y1}, ${col2X + nodeW} ${y1} Z"
                fill="var(--sage)" fill-opacity="${(0.24 - idx * 0.04).toFixed(2)}" stroke="var(--sage)" stroke-width="0.75" />
          <rect x="${col3X}" y="${targetY0}" width="${nodeW}" height="${h}" rx="2" fill="var(--sage)" />
          <text x="${col3X + 22}" y="${targetY0 + 13}" class="viz-title">${esc(a.name)} (${esc(a.weightPct)}%)</text>
          <text x="${col3X + 22}" y="${targetY0 + 27}" class="viz-mono">${esc(formatINR(a.amount))}</text>
        `;
        curSrcOffset = y1;
        curRightY = targetY1 + 10;
      });
    }

    const licenceCardHtml = `
      <div class="viz-boundary-grid">
        <div class="viz-boundary-col">
          <div class="viz-boundary-head">OSS Licence (Unconditional)</div>
          <div class="viz-boundary-body">
            Code copying, modification, and commercial redistribution remain <strong>100% permitted</strong> under Apache-2.0 / MIT. Declining funding never restricts licence rights.
          </div>
        </div>
        <div class="viz-boundary-col">
          <div class="viz-boundary-head">Nosih EIP-712 Consent (Voluntary)</div>
          <div class="viz-boundary-body">
            ${isIndependent
              ? `<strong>${esc(projectLabel)}</strong> declared independence. Smart contract enforces <code class="mono">NoAcceptedAgreement</code> — ₹0 obligated.`
              : `<strong>${esc(projectLabel)}</strong> explicitly co-signed <code class="mono">${sharePct}% (${bps} bps)</code>. Sub-forks never inherit this consent automatically.`
            }
          </div>
        </div>
      </div>
    `;

    containerEl.innerHTML = `
      <div class="card viz-card">
        <div class="section-mini-head">
          <span>Sankey Revenue &amp; Attribution Flow</span>
          <span class="mono muted">${isIndependent ? 'INDEPENDENT · ₹0 FLOW' : 'MERKLE PULL-CLAIM WATERFALL'}</span>
        </div>
        <div class="viz-svg-wrap">
          <svg viewBox="0 0 ${W} ${H}" width="100%" height="228" role="img" aria-label="Sankey Revenue Flow">
            <title>OpenFund Sankey Revenue and Attribution Flow for ${esc(projectLabel)}</title>
            ${svgBody}
          </svg>
        </div>
        ${licenceCardHtml}
      </div>
    `;
  }

  /* --------------------------------------------------------------------------
     2. CODETRACE FILE-ORIGIN PROVENANCE TREEMAP
     -------------------------------------------------------------------------- */
  function renderCodeTraceTreemap(containerEl, opts) {
    if (!containerEl) return;
    const {
      target = 'NovaW',
      containmentPct = 62,
      tier = 'Tier B',
      matchedFiles = 41,
      totalFiles = 66
    } = opts || {};

    const isControl = containmentPct < 5;
    const isVendored = String(target).toLowerCase().includes('novav');

    const blocks = isControl
      ? [
          { x: 8, y: 8, w: 360, h: 170, label: 'src/app/*', loc: '4,820 LOC', origin: 'fork', note: 'Original clean-room code' },
          { x: 374, y: 8, w: 230, h: 102, label: 'src/utils/*', loc: '1,940 LOC', origin: 'fork', note: 'Original code' },
          { x: 374, y: 116, w: 230, h: 62, label: 'tests/*', loc: '1,120 LOC', origin: 'fork', note: 'Original tests' },
          { x: 610, y: 8, w: 142, h: 170, label: 'config / lock', loc: '890 LOC', origin: 'excluded', note: 'Boilerplate excluded' }
        ]
      : isVendored
      ? [
          { x: 8, y: 8, w: 250, h: 170, label: 'vendor/nova/core/*', loc: '3,140 LOC · 98% match', origin: 'matched', note: 'Vendored from Nova v1.2' },
          { x: 264, y: 8, w: 340, h: 108, label: 'src/product/*', loc: '5,410 LOC', origin: 'fork', note: 'Host application code' },
          { x: 264, y: 122, w: 340, h: 56, label: 'src/api/*', loc: '1,820 LOC', origin: 'fork', note: 'Host endpoints' },
          { x: 610, y: 8, w: 142, h: 170, label: 'third_party / gen', loc: '1,050 LOC', origin: 'excluded', note: 'IDF boilerplate filter' }
        ]
      : [
          { x: 8, y: 8, w: 280, h: 112, label: 'src/core/scheduler.ts + 17', loc: '4,210 LOC · AST + Winnow', origin: 'matched', note: 'Renamed identifiers' },
          { x: 8, y: 126, w: 280, h: 52, label: 'src/dag/reducer.ts + 11', loc: '2,180 LOC · Token match', origin: 'matched', note: 'Stripped git history' },
          { x: 294, y: 8, w: 174, h: 170, label: 'src/crypto/ + 11', loc: '2,640 LOC · Exact SHA', origin: 'matched', note: '4 markers (NOVA_ERR)' },
          { x: 474, y: 8, w: 168, h: 116, label: 'src/billing/*', loc: '2,490 LOC', origin: 'fork', note: 'New commercial layer' },
          { x: 474, y: 130, w: 168, h: 48, label: 'src/ui/*', loc: '1,140 LOC', origin: 'fork', note: 'Custom UI' },
          { x: 648, y: 8, w: 104, h: 170, label: 'boilerplate', loc: '920 LOC', origin: 'excluded', note: 'Excluded (IDF)' }
        ];

    const fillMap = {
      matched: 'var(--ochre)',
      fork: 'var(--steel)',
      excluded: 'var(--slate)'
    };

    const rects = blocks.map((b) => {
      const color = fillMap[b.origin];
      return `
        <g>
          <rect x="${b.x}" y="${b.y}" width="${b.w}" height="${b.h}" rx="3"
                fill="${color}" fill-opacity="0.16" stroke="${color}" stroke-width="1" />
          <text x="${b.x + 10}" y="${b.y + 20}" class="viz-title">${esc(b.label)}</text>
          <text x="${b.x + 10}" y="${b.y + 36}" class="viz-mono">${esc(b.loc)}</text>
          ${b.h >= 60 ? `<text x="${b.x + 10}" y="${b.y + b.h - 10}" class="viz-muted">${esc(b.note)}</text>` : ''}
        </g>
      `;
    }).join('');

    containerEl.innerHTML = `
      <div class="card viz-card">
        <div class="section-mini-head">
          <span>File-Origin Provenance Treemap (${esc(target)})</span>
          <span class="mono muted">${esc(tier)} · ${containmentPct}% Weighted · ${matchedFiles}/${totalFiles} Files</span>
        </div>
        <div class="viz-svg-wrap">
          <svg viewBox="0 0 760 186" width="100%" height="186" role="img" aria-label="CodeTrace File-Origin Treemap">
            <title>CodeTrace File-Origin Provenance Treemap for ${esc(target)} (${containmentPct}% weighted containment)</title>
            ${rects}
          </svg>
        </div>
        <div class="viz-legend">
          <span><i class="viz-swatch" style="background:var(--ochre)"></i>Traced to Nova (Winnowing / AST)</span>
          <span><i class="viz-swatch" style="background:var(--steel)"></i>Fork-Authored Code</span>
          <span><i class="viz-swatch" style="background:var(--slate)"></i>Excluded Boilerplate / Third-Party</span>
        </div>
      </div>
    `;
  }

  /* --------------------------------------------------------------------------
     3. SUCCESSION COUNTDOWN & CHALLENGE-WINDOW GANTT STRIP
     -------------------------------------------------------------------------- */
  function renderSuccessionGantt(containerEl, opts) {
    if (!containerEl) return;
    const {
      elapsedDays = 14,
      thresholdDays = 90,
      challengeDays = 14,
      flagged = false,
      activated = false,
      attackerTested = false,
      currentLead = 'Alice',
      successor = 'Dev A'
    } = opts || {};

    const maxDay = 120;
    const xStart = 32;
    const xEnd = 728;
    const trackW = xEnd - xStart;
    const dayToX = (d) => xStart + Math.min(1, Math.max(0, d / maxDay)) * trackW;

    const x90 = dayToX(thresholdDays);
    const x104 = dayToX(thresholdDays + challengeDays);
    const xNow = dayToX(activated ? 112 : elapsedDays);

    const statusColor = activated
      ? 'var(--sage)'
      : flagged
      ? 'var(--ochre)'
      : elapsedDays >= thresholdDays
      ? 'var(--brass)'
      : 'var(--steel)';

    containerEl.innerHTML = `
      <div class="card viz-card">
        <div class="section-mini-head">
          <span>Succession Countdown &amp; Challenge-Window Timeline</span>
          <span class="mono muted">Day ${elapsedDays} / ${thresholdDays}d threshold + ${challengeDays}d challenge</span>
        </div>
        <div class="viz-svg-wrap">
          <svg viewBox="0 0 760 128" width="100%" height="128" role="img" aria-label="Succession Gantt Timeline">
            <title>Succession Countdown and Challenge-Window Gantt Timeline (Day ${elapsedDays} of ${thresholdDays}d threshold)</title>
            <!-- Phase 1: Active Heartbeat Window (0..90d) -->
            <rect x="${xStart}" y="42" width="${x90 - xStart}" height="24" rx="2"
                  fill="var(--steel)" fill-opacity="0.14" stroke="var(--steel)" stroke-width="1" />
            <text x="${xStart + 8}" y="58" class="viz-mono">ACTIVE WINDOW (0–90d)</text>

            <!-- Phase 2: Challenge Window (90..104d) -->
            <rect x="${x90}" y="42" width="${x104 - x90}" height="24" rx="2"
                  fill="var(--ochre)" fill-opacity="0.20" stroke="var(--ochre)" stroke-width="1" />
            <text x="${x90 + 6}" y="58" class="viz-mono">CHALLENGE</text>

            <!-- Phase 3: Claimable (104..120d) -->
            <rect x="${x104}" y="42" width="${xEnd - x104}" height="24" rx="2"
                  fill="var(--sage)" fill-opacity="0.18" stroke="var(--sage)" stroke-width="1" />
            <text x="${x104 + 6}" y="58" class="viz-mono">CLAIM</text>

            <!-- Gate Tick Labels -->
            <line x1="${xStart}" y1="36" x2="${xStart}" y2="74" stroke="var(--border-strong)" stroke-width="1" />
            <text x="${xStart}" y="88" class="viz-muted">Day 0 · Last Ping</text>

            <line x1="${x90}" y1="36" x2="${x90}" y2="74" stroke="var(--ochre)" stroke-width="1.5" stroke-dasharray="3 2" />
            <text x="${x90 - 28}" y="88" class="viz-muted">Day 90 · Flag Gate</text>

            <line x1="${x104}" y1="36" x2="${x104}" y2="74" stroke="var(--sage)" stroke-width="1.5" stroke-dasharray="3 2" />
            <text x="${x104 - 22}" y="88" class="viz-muted">Day 104 · Claimable</text>

            <!-- Current Playhead -->
            <line x1="${xNow}" y1="18" x2="${xNow}" y2="72" stroke="${statusColor}" stroke-width="2" />
            <circle cx="${xNow}" cy="18" r="4.5" fill="${statusColor}" />
            <text x="${Math.min(xEnd - 120, Math.max(xStart, xNow - 36))}" y="13" class="viz-mono" fill="${statusColor}">
              NOW · Day ${elapsedDays} (${esc(currentLead)})
            </text>

            <!-- Event Markers -->
            ${attackerTested ? `<text x="${x90 + 4}" y="112" class="viz-mono" fill="var(--crimson)">✕ Attacker claim reverted (NotDesignatedSuccessor)</text>` : ''}
            ${activated ? `<text x="${x104 - 60}" y="112" class="viz-mono" fill="var(--sage)">✓ ${esc(successor)} activated as Maintainer</text>` : ''}
            ${!attackerTested && !activated ? `<text x="${xStart}" y="112" class="viz-muted">Maintainer ping() resets playhead to Day 0; vacation mode pauses clock (max 60d).</text>` : ''}
          </svg>
        </div>
      </div>
    `;
  }

  /* --------------------------------------------------------------------------
     4. BUS-FACTOR & ECOSYSTEM BLAST-RADIUS 2x2 MATRIX (RISK RADAR)
     -------------------------------------------------------------------------- */
  function renderBusFactorMatrix(containerEl, opts) {
    if (!containerEl) return;
    const projects = (opts && opts.projects) || [
      { id: 'nova', name: 'Nova (Root)', silentDays: 14, descendants: 5, hasPolicy: true, risk: 'amber' },
      { id: 'novax', name: 'NovaX', silentDays: 9, descendants: 2, hasPolicy: true, risk: 'sage' },
      { id: 'novay', name: 'NovaY', silentDays: 42, descendants: 0, hasPolicy: false, risk: 'slate' },
      { id: 'novaw', name: 'NovaW (Detected)', silentDays: 68, descendants: 1, hasPolicy: false, risk: 'ochre' },
      { id: 'novaz', name: 'NovaZ', silentDays: 78, descendants: 3, hasPolicy: false, risk: 'crimson' }
    ];

    const W = 760;
    const H = 220;
    const padL = 56;
    const padR = 24;
    const padT = 22;
    const padB = 34;
    const plotW = W - padL - padR;
    const plotH = H - padT - padB;
    const midX = padL + plotW * 0.5;
    const midY = padT + plotH * 0.5;

    const colorOf = {
      sage: 'var(--sage)',
      amber: 'var(--brass)',
      ochre: 'var(--ochre)',
      crimson: 'var(--crimson)',
      slate: 'var(--slate)'
    };

    const dots = projects.map((p) => {
      const cx = padL + Math.min(0.96, Math.max(0.05, p.silentDays / 100)) * plotW;
      const cy = padT + plotH - Math.min(0.92, Math.max(0.08, p.descendants / 6)) * plotH;
      const c = colorOf[p.risk] || 'var(--steel)';
      const r = 8 + Math.min(8, p.descendants * 1.6);
      return `
        <g>
          <circle cx="${cx.toFixed(1)}" cy="${cy.toFixed(1)}" r="${r.toFixed(1)}"
                  fill="${c}" fill-opacity="0.22" stroke="${c}" stroke-width="1.5"
                  ${p.hasPolicy ? '' : 'stroke-dasharray="3 2"'} />
          <text x="${(cx + r + 6).toFixed(1)}" y="${(cy + 4).toFixed(1)}" class="viz-mono">${esc(p.name)}</text>
        </g>
      `;
    }).join('');

    containerEl.innerHTML = `
      <div class="card viz-card">
        <div class="section-mini-head">
          <span>Bus-Factor &amp; Ecosystem Blast-Radius Matrix</span>
          <span class="mono muted">Risk = 0.35·SingleMaintainer + 0.25·NoPolicy + 0.20·Descendants + 0.20·Silence</span>
        </div>
        <div class="viz-svg-wrap">
          <svg viewBox="0 0 ${W} ${H}" width="100%" height="${H}" role="img" aria-label="Bus-Factor Risk Matrix">
            <title>Bus-Factor and Ecosystem Blast-Radius 2x2 Risk Matrix</title>
            <!-- Quadrant backgrounds -->
            <rect x="${midX}" y="${padT}" width="${plotW * 0.5}" height="${plotH * 0.5}" fill="var(--crimson)" fill-opacity="0.06" />
            <rect x="${padL}" y="${padT}" width="${plotW}" height="${plotH}" fill="none" stroke="var(--border)" stroke-width="1" />
            <line x1="${midX}" y1="${padT}" x2="${midX}" y2="${padT + plotH}" stroke="var(--border)" stroke-dasharray="3 3" />
            <line x1="${padL}" y1="${midY}" x2="${padL + plotW}" y2="${midY}" stroke="var(--border)" stroke-dasharray="3 3" />

            <!-- Quadrant labels -->
            <text x="${padL + 8}" y="${padT + 14}" class="viz-muted">HIGH IMPACT · ACTIVE</text>
            <text x="${midX + 8}" y="${padT + 14}" class="viz-mono" fill="var(--crimson)">CRITICAL BOTTLENECK</text>
            <text x="${padL + 8}" y="${padT + plotH - 8}" class="viz-muted">STABLE LEAF</text>
            <text x="${midX + 8}" y="${padT + plotH - 8}" class="viz-muted">DORMANT LEAF</text>

            <!-- Axes labels -->
            <text x="${padL + plotW / 2 - 75}" y="${H - 8}" class="viz-muted">Days Since Last Maintainer Signal (0 → 100d)</text>
            <text x="14" y="${padT + plotH / 2 + 34}" transform="rotate(-90 14 ${padT + plotH / 2 + 34})" class="viz-muted">Descendants</text>

            ${dots}
          </svg>
        </div>
        <div class="viz-legend">
          <span><i class="viz-swatch-ring" style="border-color:var(--sage)"></i>Solid ring: Succession Policy Signed</span>
          <span><i class="viz-swatch-ring dashed" style="border-color:var(--crimson)"></i>Dashed ring: Missing Succession Policy</span>
        </div>
      </div>
    `;
  }


  /* --------------------------------------------------------------------------
     5. MULTI-GENERATION INHERITED CREDIT MATRIX (ORIGINTRACE)
     -------------------------------------------------------------------------- */
  function renderCreditMatrix(containerEl) {
    if (!containerEl) return;
    const rows = [
      { person: 'Alice', nova: 50, novax: 31, novaw: 31, role: 'Founder / Root Maintainer' },
      { person: 'Dev A', nova: 30, novax: 19, novaw: 19, role: 'Core + Successor #1' },
      { person: 'Dev B', nova: 20, novax: 12, novaw: 12, role: 'Core + Successor #2' },
      { person: 'NovaX Team', nova: 0, novax: 38, novaw: 0, role: 'Commercial Fork Maintainers' },
      { person: 'NovaW Team', nova: 0, novax: 0, novaw: 38, role: 'Detached Derivative Authors' }
    ];

    const cellBar = (pct, isDirect) => {
      if (!pct) return '<span class="muted mono">—</span>';
      const color = isDirect ? 'var(--steel)' : 'var(--sage)';
      return `
        <div class="viz-cell-bar">
          <div class="viz-cell-track"><div class="viz-cell-fill" style="width:${pct}%;background:${color}"></div></div>
          <span class="mono">${pct}%</span>
        </div>
      `;
    };

    const trs = rows.map((r) => `
      <tr>
        <td><strong>${esc(r.person)}</strong><div class="muted" style="font-size:11px">${esc(r.role)}</div></td>
        <td>${cellBar(r.nova, true)}</td>
        <td>${cellBar(r.novax, r.person === 'NovaX Team')}</td>
        <td>${cellBar(r.novaw, r.person === 'NovaW Team')}</td>
      </tr>
    `).join('');

    containerEl.innerHTML = `
      <div class="card viz-card">
        <div class="section-mini-head">
          <span>Multi-Generation Inherited Credit Matrix (OriginTrace)</span>
          <span class="mono muted">Nova (Gen 0) → NovaX (62% traced) → NovaW (62% detected)</span>
        </div>
        <div class="table-scroll">
          <table class="ledger-table">
            <thead>
              <tr>
                <th>Contributor</th>
                <th>Nova (Original)</th>
                <th>NovaX (Registered Fork)</th>
                <th>NovaW (Detected Derivative)</th>
              </tr>
            </thead>
            <tbody>${trs}</tbody>
          </table>
        </div>
        <div class="viz-legend">
          <span><i class="viz-swatch" style="background:var(--steel)"></i>Direct Attribution</span>
          <span><i class="viz-swatch" style="background:var(--sage)"></i>Inherited Attribution (Upstream Weight × Traced Code Share)</span>
        </div>
      </div>
    `;
  }


  /* --------------------------------------------------------------------------
     6. TRANSACTION ARCHAEOLOGY FLOW SVG (PS-BLK-03: MONEY -> CODE -> DEPS)
     -------------------------------------------------------------------------- */
  function renderArchaeologyFlow(containerEl) {
    if (!containerEl) return;
    containerEl.innerHTML = `
      <div class="card viz-card">
        <div class="section-mini-head">
          <span>Transaction Archaeology Graph — Money → People → Code → Dependencies</span>
          <span class="mono muted">SOLID = VERIFIED · DASHED = INFERRED</span>
        </div>
        <div class="viz-svg-wrap">
          <svg viewBox="0 0 760 218" width="100%" height="218" role="img" aria-label="Transaction Archaeology Flow">
            <title>Transaction Archaeology Flow: Grants to Treasury, Contributors, and Critical Dependencies</title>
            <!-- Column 1: Grants -->
            <rect x="12" y="20" width="154" height="54" rx="3" fill="var(--sage)" fill-opacity="0.14" stroke="var(--sage)" stroke-width="1.2" />
            <text x="20" y="39" class="viz-title">Open Infra Foundation</text>
            <text x="20" y="54" class="viz-mono">₹42L / ₹50L promised</text>
            <text x="20" y="67" class="viz-muted">Gap: ₹8L pending</text>

            <rect x="12" y="90" width="154" height="44" rx="3" fill="var(--sage)" fill-opacity="0.12" stroke="var(--sage)" stroke-width="1" />
            <text x="20" y="109" class="viz-title">Ecosystem Retro Pool</text>
            <text x="20" y="124" class="viz-mono">₹20L executed (100%)</text>

            <rect x="12" y="150" width="154" height="44" rx="3" fill="var(--sage)" fill-opacity="0.10" stroke="var(--sage)" stroke-width="1" />
            <text x="20" y="169" class="viz-title">Core Treasury Alloc.</text>
            <text x="20" y="184" class="viz-mono">₹10L executed (100%)</text>

            <!-- Edges Col 1 -> Col 2 (On-chain verified) -->
            <path d="M 166 47 C 190 47, 190 95, 212 95" fill="none" stroke="var(--sage)" stroke-width="2" />
            <path d="M 166 112 L 212 112" fill="none" stroke="var(--sage)" stroke-width="1.5" />
            <path d="M 166 172 C 190 172, 190 128, 212 128" fill="none" stroke="var(--sage)" stroke-width="1.5" />

            <!-- Column 2: Treasury Multisig -->
            <rect x="212" y="68" width="144" height="84" rx="3" fill="var(--steel)" fill-opacity="0.16" stroke="var(--steel)" stroke-width="1.4" />
            <text x="220" y="90" class="viz-title">Nova Treasury</text>
            <text x="220" y="106" class="viz-mono">0x7rea...5000</text>
            <text x="220" y="122" class="viz-mono" fill="var(--sage)">₹72L On-chain In</text>
            <text x="220" y="138" class="viz-muted">₹44L Devs · ₹28L Ops</text>

            <!-- Edges Col 2 -> Col 3 -->
            <path d="M 356 90 C 378 90, 382 46, 404 46" fill="none" stroke="var(--sage)" stroke-width="1.8" />
            <path d="M 356 110 L 404 110" fill="none" stroke="var(--sage)" stroke-width="1.6" />
            <path d="M 356 134 C 378 134, 382 172, 404 172" fill="none" stroke="var(--steel)" stroke-width="1.4" />

            <!-- Column 3: Contributors & Ops -->
            <rect x="404" y="20" width="144" height="50" rx="3" fill="var(--steel)" fill-opacity="0.12" stroke="var(--steel)" stroke-width="1" />
            <text x="412" y="39" class="viz-title">Alice (@alice)</text>
            <text x="412" y="54" class="viz-mono">₹26L · On-chain ✓</text>

            <rect x="404" y="84" width="144" height="50" rx="3" fill="var(--steel)" fill-opacity="0.12" stroke="var(--steel)" stroke-width="1" />
            <text x="412" y="103" class="viz-title">Dev A (47 PRs)</text>
            <text x="412" y="118" class="viz-mono">₹18L · Work Inferred</text>

            <rect x="404" y="148" width="144" height="46" rx="3" fill="var(--slate)" fill-opacity="0.14" stroke="var(--slate)" stroke-width="1" />
            <text x="412" y="167" class="viz-title">Infra &amp; Audits</text>
            <text x="412" y="182" class="viz-mono">₹28L · Source Verified</text>

            <!-- Edges Col 3 -> Col 4 (Inferred work link + Source verified deps) -->
            <path d="M 548 45 C 572 45, 574 48, 596 48" fill="none" stroke="var(--ochre)" stroke-width="1.4" stroke-dasharray="4 3" />
            <path d="M 548 109 C 572 109, 574 114, 596 114" fill="none" stroke="var(--ochre)" stroke-width="1.4" stroke-dasharray="4 3" />
            <path d="M 548 118 C 574 118, 574 172, 596 172" fill="none" stroke="var(--steel)" stroke-width="1.2" />

            <!-- Column 4: Critical Dependencies -->
            <rect x="596" y="20" width="152" height="56" rx="3" fill="var(--crimson)" fill-opacity="0.14" stroke="var(--crimson)" stroke-width="1.3" stroke-dasharray="4 2" />
            <text x="604" y="38" class="viz-title">keccak-tiny-wasm</text>
            <text x="604" y="53" class="viz-mono" fill="var(--crimson)">₹0 Funded · 1 Maint.</text>
            <text x="604" y="67" class="viz-muted">418 dependents · 214d</text>

            <rect x="596" y="88" width="152" height="54" rx="3" fill="var(--ochre)" fill-opacity="0.14" stroke="var(--ochre)" stroke-width="1.2" stroke-dasharray="4 2" />
            <text x="604" y="106" class="viz-title">evm-abi-fastcodec</text>
            <text x="604" y="121" class="viz-mono" fill="var(--ochre)">₹45k/yr · 1 Maint.</text>
            <text x="604" y="135" class="viz-muted">276 dependents · 162d</text>

            <rect x="596" y="154" width="152" height="42" rx="3" fill="var(--sage)" fill-opacity="0.10" stroke="var(--sage)" stroke-width="1" />
            <text x="604" y="172" class="viz-title">ethers-provider-core</text>
            <text x="604" y="187" class="viz-mono">₹35L/yr · 7 Maint. ✓</text>
          </svg>
        </div>
        <div class="viz-legend">
          <span><i class="viz-swatch" style="background:var(--sage)"></i>On-chain verified (EVM tx)</span>
          <span><i class="viz-swatch" style="background:var(--steel)"></i>Source verified (GitHub / NPM / IPFS)</span>
          <span><i class="viz-swatch" style="background:var(--ochre)"></i>Inferred (dashed — logical link, not payment proof)</span>
          <span><i class="viz-swatch" style="background:var(--crimson)"></i>Underfunded Critical Dependency</span>
        </div>
      </div>
    `;
  }

  window.NosihViz = {
    renderArchaeologyFlow,
    renderCreditMatrix,
    renderRevenueSankey,
    renderCodeTraceTreemap,
    renderSuccessionGantt,
    renderBusFactorMatrix
  };
})();
