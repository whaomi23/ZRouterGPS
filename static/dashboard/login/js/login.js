function togglePasswordVisibility() {
      const input = document.getElementById('passwordInput');
      const btn = document.getElementById('togglePasswordBtn');
      const openIcon = document.getElementById('eyeIconOpen');
      const closedIcon = document.getElementById('eyeIconClosed');
      if (!input || !btn) return;
      const show = input.type === 'password';
      input.type = show ? 'text' : 'password';
      btn.setAttribute('aria-pressed', show ? 'true' : 'false');
      btn.setAttribute('aria-label', show ? 'Ocultar contraseña' : 'Mostrar contraseña');
      openIcon?.classList.toggle('hidden', show);
      closedIcon?.classList.toggle('hidden', !show);
    }

    function fillDemoCredentials() {
      const idInput = document.getElementById('identifierInput');
      const pwInput = document.getElementById('passwordInput');
      if (idInput) idInput.value = 'carlos.mendez@zrouter.com';
      if (pwInput) pwInput.value = 'zrouter2026';
      closeHelpModal();
      showLoginToast('Credenciales demo cargadas', 'Presiona "Entrar al Sistema" para acceder');
    }

    function openHelpModal(mode) {
      const modal = document.getElementById('helpModal');
      const title = document.getElementById('helpModalTitle');
      const sub = document.getElementById('helpModalSubtitle');
      const body = document.getElementById('helpModalBody');
      if (!modal || !body) return;

      if (mode === 'recovery') {
        title.textContent = 'Recuperar Contraseña';
        sub.textContent = 'Restablecimiento de credenciales de operador';
        body.innerHTML = `
          <p class="leading-relaxed">Para restablecer tu clave de consola, solicita un token temporal al NOC Central o utiliza el acceso de demostración del operador <strong class="text-white">Carlos Méndez (OP-8847)</strong>.</p>
          <div class="p-3 rounded-xl bg-white/[0.04] border border-violet-400/25 font-mono text-[11px] space-y-1">
            <div><span class="text-slate-400">Usuario:</span> <span class="text-violet-200">carlos.mendez@zrouter.com</span></div>
            <div><span class="text-slate-400">Clave demo:</span> <span class="text-cyan-200">zrouter2026</span></div>
          </div>
          <button type="button" onclick="fillDemoCredentials()" class="z-login-btn w-full py-2.5 rounded-xl text-xs font-bold text-white">Usar acceso demo</button>
        `;
      } else if (mode === 'support') {
        title.textContent = 'Soporte Técnico NOC';
        sub.textContent = 'Mesa de ayuda 24/7 • Corredor CDMX–MTY';
        body.innerHTML = `
          <div class="p-3 rounded-xl bg-white/[0.04] border border-white/10 space-y-1.5">
            <div class="font-bold text-white">Centro de Operaciones Zrouter</div>
            <div class="text-slate-300">Canal prioritario: <span class="font-mono text-cyan-300">noc@zrouter.com</span></div>
            <div class="text-slate-300">Extensión satelital: <span class="font-mono text-violet-300">#4521</span></div>
          </div>
          <button type="button" onclick="closeHelpModal()" class="w-full py-2 rounded-xl bg-white/10 hover:bg-white/15 text-white font-semibold transition">Entendido</button>
        `;
      } else {
        title.textContent = '¿Necesitas ayuda para entrar?';
        sub.textContent = 'Acceso rápido de demostración Zrouter v3.0.0';
        body.innerHTML = `
          <p class="leading-relaxed">Ingresa con tu usuario de operador o carga las credenciales de demostración para entrar al panel de control GPS:</p>
          <div class="p-3 rounded-xl bg-white/[0.04] border border-violet-400/25 font-mono text-[11px] space-y-1">
            <div><span class="text-slate-400">Correo / ID:</span> <span class="text-violet-200">carlos.mendez@zrouter.com</span></div>
            <div><span class="text-slate-400">Contraseña:</span> <span class="text-cyan-200">zrouter2026</span></div>
          </div>
          <button type="button" onclick="fillDemoCredentials()" class="z-login-btn w-full py-2.5 rounded-xl text-xs font-bold text-white">Autocompletar acceso demo</button>
        `;
      }

      modal.classList.remove('hidden');
      modal.classList.add('flex');
    }

    function closeHelpModal() {
      const modal = document.getElementById('helpModal');
      if (!modal) return;
      modal.classList.add('hidden');
      modal.classList.remove('flex');
    }

    function showLoginToast(title, detail) {
      const box = document.getElementById('loginToastContainer');
      if (!box) return;
      const el = document.createElement('div');
      el.className = 'pointer-events-auto z-login-card rounded-2xl px-4 py-3 border border-violet-400/45 flex items-start gap-2.5 transition-all duration-300';
      el.innerHTML = `
        <span class="mt-1 w-2 h-2 rounded-full bg-emerald-400 shrink-0 shadow-[0_0_8px_#34d399]"></span>
        <div class="min-w-0">
          <div class="text-xs font-bold text-white">${title}</div>
          <div class="text-[11px] text-slate-300 mt-0.5">${detail}</div>
        </div>
      `;
      box.appendChild(el);
      setTimeout(() => {
        el.style.opacity = '0';
        el.style.transform = 'translateY(8px)';
        setTimeout(() => el.remove(), 250);
      }, 3000);
    }

    // Subtle specular follow on the login card
    const card = document.getElementById('loginCard');
    if (card && !window.matchMedia('(pointer: coarse)').matches) {
      card.addEventListener('mousemove', (e) => {
        const rect = card.getBoundingClientRect();
        const gx = (((e.clientX - rect.left) / rect.width) * 100).toFixed(1);
        const gy = (((e.clientY - rect.top) / rect.height) * 100).toFixed(1);
        card.style.setProperty('--gx', `${gx}%`);
        card.style.setProperty('--gy', `${gy}%`);
      });
    }

    const GPS_NODES = {
      cdmx: {
        code: 'CDMX-01',
        coords: '19.4326°N, -99.1332°W',
        meta: 'Origen Despacho · 14 ms · Señal 99.8%',
        color: 'text-violet-300',
      },
      qro: {
        code: 'QRO-04',
        coords: '20.5888°N, -100.3899°W',
        meta: 'Repetidor Bajío · 18 ms · Señal 99.5%',
        color: 'text-purple-300',
      },
      slp: {
        code: 'SLP-07',
        coords: '22.1565°N, -100.9855°W',
        meta: 'Señal 99.4% · Corredor #TRK-9824X',
        color: 'text-cyan-300',
      },
      mty: {
        code: 'MTY-02',
        coords: '25.6866°N, -100.3161°W',
        meta: 'Centro Monterrey · ETA 14:00 · 99.9%',
        color: 'text-emerald-300',
      },
    };

    let activeNodeKey = 'slp';

    function selectGpsNode(nodeKey) {
      const info = GPS_NODES[nodeKey];
      if (!info) return;
      activeNodeKey = nodeKey;
      document.querySelectorAll('[data-gps-node]').forEach((el) => {
        el.classList.toggle('node-active', el.getAttribute('data-gps-node') === nodeKey);
      });
      Object.keys(GPS_NODES).forEach((key) => {
        const marker = document.getElementById(`mapNode-${key}`);
        if (marker) {
          marker.style.opacity = key === nodeKey ? '1' : '0.45';
        }
      });
      const bar = document.getElementById('gpsNodeTelemetryBar');
      if (bar) {
        bar.innerHTML = `
          <span class="text-slate-300">Nodo <strong class="${info.color}">${info.code}</strong> · ${info.coords}</span>
          <span class="text-emerald-300">${info.meta}</span>
        `;
      }
    }

    const nodeOrder = ['cdmx', 'qro', 'slp', 'mty'];
    setInterval(() => {
      if (document.hidden) return;
      const nextIdx = (nodeOrder.indexOf(activeNodeKey) + 1) % nodeOrder.length;
      selectGpsNode(nodeOrder[nextIdx]);
    }, 4200);

    document.addEventListener('keydown', (e) => {
      if (e.key === 'Escape') closeHelpModal();
    });
