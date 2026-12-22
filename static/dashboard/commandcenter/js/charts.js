    // =========================================================================
    // SPARKLINE & 24H INTERACTIVE 3D ACTIVITY CHART
    // =========================================================================
    let sparklineGradientId = 0;

    function renderSparkline(series, accent) {
      const w = 90;
      const h = 36;
      const max = Math.max(...series);
      const min = Math.min(...series);
      const span = max - min || 1;
      const coords = series.map((v, idx) => {
        const x = (idx / (series.length - 1)) * w;
        const y = h - 6 - ((v - min) / span) * (h - 12);
        return { x, y };
      });
      const pts = coords.map((p) => `${p.x.toFixed(1)},${p.y.toFixed(1)}`);
      const last = coords[coords.length - 1];
      const uid = `sp_${accent.replace('#', '')}_${sparklineGradientId++}`;
      return `
        <svg viewBox="0 0 ${w} ${h}" class="w-20 sm:w-24 h-9 overflow-visible shrink-0 z-3d-lift-sm" filter="url(#f3dShadow)">
          <defs>
            <linearGradient id="${uid}" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="${accent}" stop-opacity="0.45" />
              <stop offset="100%" stop-color="${accent}" stop-opacity="0.0" />
            </linearGradient>
          </defs>
          <path d="M0,${h} L${pts.join(' L')} L${w},${h} Z" fill="url(#${uid})" />
          <polyline fill="none" stroke="rgba(0,0,0,0.55)" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round" transform="translate(0, 2.5)" points="${pts.join(' ')}" />
          <polyline fill="none" stroke="${accent}" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" points="${pts.join(' ')}" />
          <circle cx="${last.x.toFixed(1)}" cy="${last.y.toFixed(1)}" r="5" fill="${accent}" fill-opacity="0.24" />
          <circle cx="${last.x.toFixed(1)}" cy="${last.y.toFixed(1)}" r="2.6" fill="#ffffff" stroke="${accent}" stroke-width="1.5" />
        </svg>
      `;
    }

    function renderKpiCharts() {
      state.kpis.forEach((kpi) => {
        const icon = document.querySelector(`[data-kpi-icon="${kpi.iconType}"]`);
        const chart = document.querySelector(`[data-kpi-chart="${kpi.id}"]`);
        if (icon) {
          const iconSrc = icon.dataset.kpiIconSrc;
          if (iconSrc) {
            const image = document.createElement('img');
            image.src = iconSrc;
            image.className = 'kpi-icon-art';
            image.alt = '';
            image.setAttribute('aria-hidden', 'true');
            icon.replaceChildren(image);
          } else {
            icon.innerHTML = icon3D(kpi.iconType, 'w-9 h-9');
          }
        }
        if (chart) {
          const series = state.kpiSeries[kpi.id];
          chart.innerHTML = Array.isArray(series) && series.length > 1
            ? renderSparkline(series, kpi.accent)
            : 'Sin histórico';
        }
      });
    }

    function renderActivityChart() {
      const svg = document.getElementById('activityChartSvg');
      const tip = document.getElementById('activityHoverTooltip');
      if (!svg) return;

      const W = 460;
      const H = 168;
      const padL = 34;
      const padR = 14;
      const padT = 14;
      const padB = 26;
      const plotW = W - padL - padR;
      const plotH = H - padT - padB;
      const baseLineY = padT + plotH;
      const activity = Array.isArray(state.activity24h) ? state.activity24h : [];
      if (activity.length < 2) {
        svg.setAttribute('viewBox', `0 0 ${W} ${H}`);
        svg.innerHTML = `
          <text x="${W / 2}" y="${H / 2}" text-anchor="middle" fill="#64748b" font-size="11" font-family="JetBrains Mono, monospace">
            Sin reportes guardados en las últimas 24 horas
          </text>
        `;
        tip?.classList.add('hidden');
        return;
      }

      const maxValue = Math.max(...activity.map((item) => item.value));
      const tickStep = Math.max(1, Math.ceil(maxValue / 4));
      const maxY = tickStep * 4;

      const coords = activity.map((item, i) => {
        const x = padL + (i / (activity.length - 1)) * plotW;
        const y = padT + plotH - (item.value / maxY) * plotH;
        return { x, y, ...item };
      });

      const pathD = coords.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ');
      const areaD = `${pathD} L${coords[coords.length - 1].x.toFixed(1)},${baseLineY.toFixed(1)} L${coords[0].x.toFixed(1)},${baseLineY.toFixed(1)} Z`;

      const yGrid = [0, 1, 2, 3, 4]
        .map((index) => {
          const tick = index * tickStep;
          const y = padT + plotH - (tick / maxY) * plotH;
          return `
            <line x1="${padL}" y1="${y}" x2="${W - padR}" y2="${y}" stroke="rgba(148,163,184,0.12)" stroke-dasharray="3 3" />
            <text x="${padL - 8}" y="${y + 3.5}" text-anchor="end" fill="#64748b" font-size="9.5" font-family="JetBrains Mono, monospace">${tick}</text>
          `;
        })
        .join('');

      const xAxis = [0, 6, 12, 18, activity.length - 1]
        .map((pointIndex) => {
          const point = coords[pointIndex];
          return `<text x="${point.x}" y="${H - 6}" text-anchor="middle" fill="#64748b" font-size="9.5" font-family="JetBrains Mono, monospace">${point.time}</text>`;
        })
        .join('');

      // 3D Extruded Translucent Glass Pillars behind each data point
      const pillars = coords
        .map((p) => {
          if (p.value === 0) return '';
          const barH = Math.max(6, baseLineY - p.y);
          return `
            <g opacity="0.72">
              <rect x="${(p.x - 6).toFixed(1)}" y="${p.y.toFixed(1)}" width="12" height="${barH.toFixed(1)}" rx="3" fill="url(#act3dPillar)" stroke="rgba(192,132,252,0.22)" stroke-width="0.7" />
              <polygon points="${(p.x - 6).toFixed(1)},${p.y.toFixed(1)} ${(p.x - 2).toFixed(1)},${(p.y - 3).toFixed(1)} ${(p.x + 10).toFixed(1)},${(p.y - 3).toFixed(1)} ${(p.x + 6).toFixed(1)},${p.y.toFixed(1)}" fill="rgba(233,213,255,0.28)" />
            </g>
          `;
        })
        .join('');

      const nodes = coords
        .map(
          (p, i) => `
          <g class="cursor-pointer" data-node="${i}">
            <circle cx="${p.x}" cy="${p.y}" r="10" fill="rgba(34,211,238,0.16)" />
            <circle cx="${p.x}" cy="${p.y}" r="4.5" fill="url(#act3dOrb)" stroke="#67e8f9" stroke-width="1.4" />
          </g>
        `
        )
        .join('');

      svg.setAttribute('viewBox', `0 0 ${W} ${H}`);
      svg.innerHTML = `
        <defs>
          <linearGradient id="act3dFill" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stop-color="#a855f7" stop-opacity="0.46" />
            <stop offset="55%" stop-color="#22d3ee" stop-opacity="0.16" />
            <stop offset="100%" stop-color="#6366f1" stop-opacity="0.0" />
          </linearGradient>
          <linearGradient id="act3dPillar" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stop-color="#a855f7" stop-opacity="0.32" />
            <stop offset="100%" stop-color="#312e81" stop-opacity="0.03" />
          </linearGradient>
          <radialGradient id="act3dOrb" cx="35%" cy="30%" r="65%">
            <stop offset="0%" stop-color="#ffffff" />
            <stop offset="45%" stop-color="#c084fc" />
            <stop offset="100%" stop-color="#4c1d95" />
          </radialGradient>
        </defs>
        ${yGrid}
        ${pillars}
        <line id="activityCrosshairX" x1="${padL}" y1="${padT}" x2="${padL}" y2="${baseLineY}" stroke="rgba(34,211,238,0.55)" stroke-width="1.2" stroke-dasharray="2 2" opacity="0" />
        <path d="${areaD}" fill="url(#act3dFill)" />
        <path d="${pathD}" fill="none" stroke="rgba(0,0,0,0.5)" stroke-width="4" stroke-linecap="round" stroke-linejoin="round" transform="translate(0, 3)" />
        <path d="${pathD}" fill="none" stroke="url(#g3dViolet)" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round" filter="url(#f3dShadow)" />
        ${nodes}
        ${xAxis}
      `;

      const crosshair = svg.querySelector('#activityCrosshairX');
      svg.querySelectorAll('[data-node]').forEach((g) => {
        g.addEventListener('mouseenter', () => {
          const pt = coords[Number(g.getAttribute('data-node'))];
          if (pt && tip) {
            tip.textContent = `${pt.time} • ${pt.value} reportes`;
            tip.classList.remove('hidden');
          }
          if (pt && crosshair) {
            crosshair.setAttribute('x1', pt.x);
            crosshair.setAttribute('x2', pt.x);
            crosshair.setAttribute('opacity', '1');
          }
        });
        g.addEventListener('mouseleave', () => {
          tip?.classList.add('hidden');
          crosshair?.setAttribute('opacity', '0');
        });
      });
    }
