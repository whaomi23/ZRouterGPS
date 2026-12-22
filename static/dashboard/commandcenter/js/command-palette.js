    // =========================================================================
    // CTRL + K SEARCH MODAL
    // =========================================================================
    function openCmdModal(initialQuery = '') {
      const modal = document.getElementById('cmdModal');
      const input = document.getElementById('cmdModalInput');
      const iconBox = document.getElementById('cmdSearchIcon');
      if (!modal || !input) return;
      if (iconBox) {
        iconBox.innerHTML = `<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" class="text-violet-300"><path d="m21 21-4.34-4.34"></path><circle cx="11" cy="11" r="8"></circle></svg>`;
      }
      state.cmdIndex = 0;
      modal.classList.remove('hidden');
      modal.classList.add('flex');
      if (typeof initialQuery === 'string' && initialQuery !== input.value) {
        input.value = initialQuery;
      }
      input.focus();
      renderCmdResults(input.value);
    }

    function closeCmdModal() {
      const modal = document.getElementById('cmdModal');
      if (!modal) return;
      modal.classList.add('hidden');
      modal.classList.remove('flex');
    }

    function renderCmdResults(q = '') {
      const list = document.getElementById('cmdResultsList');
      if (!list) return;
      const query = q.trim().toLowerCase();

      const entries = [
        ...NAV_ITEMS.map((n) => ({
          title: `Ir a ${n.label}`,
          meta: 'Módulo del panel Zrouter',
          icon: n.id,
          run: () => switchView(n.id),
        })),
        {
          title: `${state.operation.folio} • ${state.operation.origin} → ${state.operation.destination}`,
          meta: `Tráiler ${state.operation.trailer} • ${state.operator.name} (${state.operation.distanceKm} km)`,
          icon: 'truck',
          run: () => switchView('inicio'),
        },
        ...state.tickets.map((t) => ({
          title: `Ticket ${t.id}: ${t.title}`,
          meta: `Prioridad ${t.priority} • ${t.status}`,
          icon: 'ticket',
          run: () => switchView('soporte'),
        })),
      ].filter((item) => !query || item.title.toLowerCase().includes(query) || item.meta.toLowerCase().includes(query));

      state.cmdEntries = entries.slice(0, 8);
      if (state.cmdIndex >= state.cmdEntries.length) state.cmdIndex = 0;

      if (!state.cmdEntries.length) {
        list.innerHTML = `<div class="py-8 text-center text-xs text-slate-400">No hay resultados para “<span class="text-white">${escapeHtml(q)}</span>”. Prueba con un módulo, folio o ticket.</div>`;
        return;
      }

      list.innerHTML = state.cmdEntries
        .map(
          (e, idx) => `
          <button
            type="button"
            role="option"
            aria-selected="${idx === state.cmdIndex}"
            data-cmd-idx="${idx}"
            class="w-full flex items-center gap-3 px-3 py-2.5 rounded-xl border transition text-left ${
              idx === state.cmdIndex ? 'cmd-active' : 'border-transparent hover:bg-violet-500/15 hover:border-violet-400/30'
            }"
          >
            ${icon3D(e.icon, 'w-5 h-5')}
            <div class="min-w-0 flex-1">
              <div class="text-xs font-bold text-white truncate">${escapeHtml(e.title)}</div>
              <div class="text-[11px] text-slate-400 truncate">${escapeHtml(e.meta)}</div>
            </div>
            <span class="text-[10px] font-mono text-violet-300">ENTRAR</span>
          </button>
        `
        )
        .join('');

      list.querySelectorAll('button[data-cmd-idx]').forEach((btn) => {
        btn.addEventListener('click', () => runCmdIndex(Number(btn.getAttribute('data-cmd-idx'))));
        btn.addEventListener('mouseenter', () => {
          state.cmdIndex = Number(btn.getAttribute('data-cmd-idx'));
          list.querySelectorAll('button[data-cmd-idx]').forEach((el, i) => {
            el.classList.toggle('cmd-active', i === state.cmdIndex);
            el.setAttribute('aria-selected', i === state.cmdIndex ? 'true' : 'false');
          });
        });
      });
    }

    function runCmdIndex(idx) {
      const entry = state.cmdEntries[idx];
      if (!entry) return;
      entry.run();
      closeCmdModal();
    }

    function escapeHtml(value) {
      return String(value)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;');
    }

    function statusChip(label) {
      const key = String(label).toLowerCase();
      let cls = 'z-chip-muted';
      if (['activo', 'activa', 'abierto', 'online', 'en curso', 'ejecutando', 'habilitada'].some((w) => key.includes(w))) cls = 'z-chip-ok';
      if (['media', 'programada', 'paus'].some((w) => key.includes(w))) cls = 'z-chip-warn';
      if (['alta', 'bloque', 'crít'].some((w) => key.includes(w))) cls = 'z-chip-danger';
      if (['resuelto', 'baja'].some((w) => key.includes(w))) cls = 'z-chip-info';
      return `<span class="z-chip ${cls}">${escapeHtml(label)}</span>`;
    }

    document.addEventListener('keydown', (e) => {
      const modalOpen = !document.getElementById('cmdModal')?.classList.contains('hidden');
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        openCmdModal(document.getElementById('topbarSearchInput')?.value || '');
      } else if (e.key === 'Escape') {
        closeCmdModal();
        document.getElementById('notificationsDropdown')?.classList.add('hidden');
      } else if (modalOpen && (e.key === 'ArrowDown' || e.key === 'ArrowUp')) {
        e.preventDefault();
        const len = state.cmdEntries.length;
        if (!len) return;
        state.cmdIndex = e.key === 'ArrowDown' ? (state.cmdIndex + 1) % len : (state.cmdIndex - 1 + len) % len;
        renderCmdResults(document.getElementById('cmdModalInput')?.value || '');
      } else if (modalOpen && e.key === 'Enter') {
        e.preventDefault();
        runCmdIndex(state.cmdIndex);
      }
    });

    document.addEventListener('click', (e) => {
      const wrap = e.target.closest('.relative');
      const menu = document.getElementById('notificationsDropdown');
      if (menu && !menu.classList.contains('hidden') && !wrap?.contains(menu) && !wrap?.querySelector('[aria-label="Notificaciones"]')) {
        menu.classList.add('hidden');
      }
    });
