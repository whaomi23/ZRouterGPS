    // =========================================================================
    // TOAST NOTIFICATION SYSTEM
    // =========================================================================
    function showToast(title, detail = '', accent = 'violet') {
      const container = document.getElementById('toastContainer');
      if (!container) return;
      const ringMap = {
        violet: 'border-violet-400/45',
        emerald: 'border-emerald-400/45',
        sky: 'border-sky-400/45',
        amber: 'border-amber-400/45',
        cyan: 'border-cyan-400/45',
      };
      const dotMap = {
        violet: 'bg-violet-400',
        emerald: 'bg-emerald-400',
        sky: 'bg-sky-400',
        amber: 'bg-amber-400',
        cyan: 'bg-cyan-400',
      };
      const el = document.createElement('div');
      el.className = `pointer-events-auto z-3d-card rounded-2xl px-4 py-3 border ${ringMap[accent] || ringMap.violet} flex items-start gap-3 transition-all duration-300`;
      el.innerHTML = `
        <span class="mt-1.5 w-2.5 h-2.5 rounded-full shrink-0 ${dotMap[accent] || dotMap.violet}"></span>
        <div class="min-w-0 flex-1">
          <div class="text-xs font-bold text-white truncate">${title}</div>
          ${detail ? `<div class="text-[11px] text-slate-300/85 mt-0.5">${detail}</div>` : ''}
        </div>
      `;
      container.appendChild(el);
      setTimeout(() => {
        el.style.opacity = '0';
        el.style.transform = 'translateY(10px)';
        setTimeout(() => el.remove(), 260);
      }, 3200);
    }
