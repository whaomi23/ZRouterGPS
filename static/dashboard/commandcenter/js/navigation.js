    function syncSidebarAria() {
      const sidebar = document.getElementById('mainSidebar');
      const toggleBtn = document.getElementById('sidebarToggleBtn');
      if (!sidebar || !toggleBtn) return;
      const expanded = window.innerWidth >= 1024 ? !sidebar.classList.contains('sidebar-collapsed') : state.sidebarOpen;
      toggleBtn.setAttribute('aria-expanded', expanded ? 'true' : 'false');
    }

    function toggleSidebar(force) {
      const sidebar = document.getElementById('mainSidebar');
      const backdrop = document.getElementById('sidebarBackdrop');
      if (!sidebar || !backdrop) return;
      if (window.innerWidth >= 1024) {
        const collapsed = typeof force === 'boolean' ? !force : !sidebar.classList.contains('sidebar-collapsed');
        sidebar.classList.toggle('sidebar-collapsed', collapsed);
        try { localStorage.setItem('zrouter-sidebar-collapsed', collapsed ? '1' : '0'); } catch (err) {}
        syncSidebarAria();
        return;
      }
      const next = typeof force === 'boolean' ? force : !state.sidebarOpen;
      state.sidebarOpen = next;
      sidebar.classList.toggle('-translate-x-full', !next);
      backdrop.classList.toggle('hidden', !next);
      document.body.classList.toggle('overflow-hidden', next);
      syncSidebarAria();
    }

    function switchView(viewId) {
      if (!NAV_ITEMS.some((item) => item.id === viewId)) return;
      const targetPath = viewId === 'inicio' ? '/' : `/${viewId}/`;
      if (window.location.pathname !== targetPath) window.location.assign(targetPath);
    }

    function toggleNotifications() {
      const menu = document.getElementById('notificationsDropdown');
      if (!menu) return;
      menu.classList.toggle('hidden');
    }

    function markNotificationsRead() {
      state.unreadNotifications = 0;
      const badge = document.getElementById('notifBadge');
      if (badge) badge.classList.add('hidden');
      showToast('Alertas marcadas como leídas', 'Sin pendientes en centro de notificaciones', 'emerald');
    }

    function toggleHighContrast() {
      state.highContrast = !state.highContrast;
      document.body.classList.toggle('neon-boost-mode', state.highContrast);
      try { localStorage.setItem('zrouter-neon', state.highContrast ? '1' : '0'); } catch (err) {}
      showToast(
        state.highContrast ? 'Modo neón 3D intensificado' : 'Modo oscuro estándar activo',
        'Brillo y borde neón ajustados',
        'violet'
      );
    }

    function bind3DTiltCards() {
      const reducedMotion = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
      const coarsePointer = window.matchMedia && window.matchMedia('(pointer: coarse)').matches;
      if (reducedMotion || coarsePointer) return;

      document.querySelectorAll('.z-3d-interactive').forEach((card) => {
        if (card.dataset.tiltBound === '1') return;
        card.dataset.tiltBound = '1';
        card.addEventListener('mousemove', (e) => {
          const rect = card.getBoundingClientRect();
          if (!rect.width || !rect.height) return;
          const px = (e.clientX - rect.left) / rect.width;
          const py = (e.clientY - rect.top) / rect.height;
          const ry = ((px - 0.5) * 10.5).toFixed(2);
          const rx = ((0.5 - py) * 8.5).toFixed(2);
          card.style.setProperty('--rx', `${rx}deg`);
          card.style.setProperty('--ry', `${ry}deg`);
          card.style.setProperty('--tz', '8px');
          card.style.setProperty('--gx', `${(px * 100).toFixed(1)}%`);
          card.style.setProperty('--gy', `${(py * 100).toFixed(1)}%`);
        });
        card.addEventListener('mouseleave', () => {
          card.style.setProperty('--rx', '0deg');
          card.style.setProperty('--ry', '0deg');
          card.style.setProperty('--tz', '0px');
          card.style.setProperty('--gx', '50%');
          card.style.setProperty('--gy', '20%');
        });
      });
    }

    function updateLastSeenLabel() {
      const el = document.getElementById('lastUpdateCounter');
      if (!el) return;
      const s = state.systemHealth.secondsSinceUpdate;
      el.textContent = s <= 1 ? 'Hace 1 seg' : `Hace ${s} seg`;
    }
