    window.addEventListener('resize', () => {
      if (window.innerWidth >= 1024 && state.sidebarOpen) {
        state.sidebarOpen = false;
        document.getElementById('mainSidebar')?.classList.add('-translate-x-full');
        document.getElementById('sidebarBackdrop')?.classList.add('hidden');
        document.body.classList.remove('overflow-hidden');
      }
      syncSidebarAria();
    });

    window.addEventListener('DOMContentLoaded', () => {
      try { state.highContrast = localStorage.getItem('zrouter-neon') === '1'; } catch (err) {}
      document.body.classList.toggle('neon-boost-mode', state.highContrast);
      try {
        if (localStorage.getItem('zrouter-sidebar-collapsed') === '1') {
          document.getElementById('mainSidebar')?.classList.add('sidebar-collapsed');
        }
      } catch (err) {}
      syncSidebarAria();
      document.querySelectorAll('#mainSidebar .sidebar-nav-btn[href], #mobileDock a[href]').forEach((link) => {
        link.addEventListener('click', () => {
          if (window.innerWidth < 1024) toggleSidebar(false);
        });
      });
      bind3DTiltCards();
      const operatorCarousel = document.querySelector("[data-home-operator-carousel]");
      if (operatorCarousel) {
        const operatorSlides = Array.from(
          operatorCarousel.querySelectorAll("[data-home-operator-slide]"),
        );
        const operatorToolbar = document.querySelector("[data-home-operator-toolbar]");
        const operatorCount = document.querySelector("[data-home-operator-count]");
        const previousOperator = document.querySelector("[data-home-operator-prev]");
        const nextOperator = document.querySelector("[data-home-operator-next]");
        let currentOperatorIndex = 0;

        const getLastScrollableOperatorIndex = () => {
          const maxScrollLeft = operatorCarousel.scrollWidth - operatorCarousel.clientWidth;
          return operatorSlides.reduce(
            (lastIndex, slide, index) => slide.offsetLeft <= maxScrollLeft + 1 ? index : lastIndex,
            0,
          );
        };

        const updateOperatorCarousel = () => {
          const canScroll = operatorCarousel.scrollWidth > operatorCarousel.clientWidth + 1;
          if (operatorToolbar) operatorToolbar.hidden = !canScroll;
          if (!canScroll || operatorSlides.length === 0) {
            currentOperatorIndex = 0;
            return;
          }

          let closestDistance = Number.POSITIVE_INFINITY;
          operatorSlides.forEach((slide, index) => {
            const distance = Math.abs(
              slide.getBoundingClientRect().left - operatorCarousel.getBoundingClientRect().left,
            );
            if (distance < closestDistance) {
              closestDistance = distance;
              currentOperatorIndex = index;
            }
          });
          if (operatorCount) {
            operatorCount.textContent = `${currentOperatorIndex + 1} / ${operatorSlides.length}`;
          }
          if (previousOperator) previousOperator.disabled = currentOperatorIndex === 0;
          if (nextOperator) {
            nextOperator.disabled = currentOperatorIndex >= getLastScrollableOperatorIndex();
          }
        };

        const showOperator = (index) => {
          const boundedIndex = Math.min(index, getLastScrollableOperatorIndex());
          const slide = operatorSlides[boundedIndex];
          if (slide) operatorCarousel.scrollTo({ left: slide.offsetLeft, behavior: "smooth" });
        };

        previousOperator?.addEventListener("click", () => {
          showOperator(Math.max(0, currentOperatorIndex - 1));
        });
        nextOperator?.addEventListener("click", () => {
          showOperator(Math.min(operatorSlides.length - 1, currentOperatorIndex + 1));
        });
        operatorCarousel.addEventListener("scroll", updateOperatorCarousel, { passive: true });
        window.addEventListener("resize", updateOperatorCarousel);
        updateOperatorCarousel();
      }
      document.querySelectorAll('[data-nav-icon]').forEach((icon) => {
        icon.innerHTML = icon3D(icon.dataset.navIcon, 'w-5 h-5');
      });
      document.querySelectorAll('[data-inline-icon]').forEach((icon) => {
        icon.innerHTML = icon3D(
          icon.dataset.inlineIcon,
          icon.dataset.inlineIconSize || 'w-5 h-5'
        );
      });
      if (state.activeView === 'inicio') {
        renderOperationsMap();
        renderActivityChart();
        renderKpiCharts();
      }

      document.querySelectorAll('[data-module-filter]').forEach((filter) => {
        const panel = filter.closest('section');
        const rows = panel ? Array.from(panel.querySelectorAll('[data-filter-row]')) : [];
        const emptyState = panel && panel.querySelector('[data-filter-empty]');
        filter.addEventListener('input', () => {
          const query = filter.value.trim().toLocaleLowerCase();
          let visibleRows = 0;
          rows.forEach((row) => {
            const matches = row.textContent.toLocaleLowerCase().includes(query);
            row.hidden = !matches;
            if (matches) visibleRows += 1;
          });
          if (emptyState) emptyState.classList.toggle('hidden', visibleRows > 0);
        });
      });

      const reconnectToggle = document.querySelector('[data-setting-toggle]');
      if (reconnectToggle) {
        reconnectToggle.addEventListener('click', () => {
          state.configSettings.autoReconnectWs = !state.configSettings.autoReconnectWs;
          reconnectToggle.setAttribute('aria-pressed', String(state.configSettings.autoReconnectWs));
          reconnectToggle.textContent = state.configSettings.autoReconnectWs ? 'ON' : 'OFF';
          showToast('Configuración actualizada', 'Reconexión WebSocket modificada', 'violet');
        });
      }

      setInterval(() => {
        state.systemHealth.secondsSinceUpdate += 1;
        updateLastSeenLabel();
      }, 1000);

      setInterval(() => {
        if (state.realTimeGps && state.activeView === 'inicio') {
          state.operation.progress = state.operation.progress >= 0.94 ? 0.16 : Number((state.operation.progress + 0.008).toFixed(3));
          state.operation.speedKmh = Math.floor(81 + Math.random() * 12);
          renderOperationsMap();
        }
      }, 4500);
    });
