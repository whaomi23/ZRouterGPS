    // =========================================================================
    // Flaticon solid rounded icons used inside the dashboard's colored tiles.
    // =========================================================================
    function icon3D(type, sizeClass = 'w-5 h-5') {
      const icons = {
        inicio: 'fi-sr-dashboard',
        usuarios: 'fi-sr-users-alt',
        sesiones: 'fi-sr-battery-full',
        websockets: 'fi-sr-cloud',
        soporte: 'fi-sr-headset',
        organizacion: 'fi-sr-users-alt',
        programacion: 'fi-sr-calendar',
        seguridad: 'fi-sr-clipboard-check',
        configuracion: 'fi-sr-settings',
        truck: 'fi-sr-car-side',
        ticket: 'fi-sr-ticket',
        shield3d: 'fi-sr-shield-check',
        mapPin: 'fi-sr-map-marker',
      };
      const iconClass = icons[type] || icons.inicio;
      return `<i class="fi ${iconClass} ${sizeClass} shrink-0" aria-hidden="true"></i>`;
    }

    // =========================================================================
    // APPLICATION STATE
    // =========================================================================
    const NAV_ITEMS = JSON.parse(document.getElementById('dashboardNavItems').textContent);

    const state = {
      activeView: 'inicio',
      sidebarOpen: false,
      highContrast: false,
      unreadNotifications: 3,
      moduleQuery: '',
      cmdIndex: 0,
      cmdEntries: [],
      realTimeGps: true,
      operator: {
        name: 'Carlos Méndez',
        role: 'Operador',
        unit: 'Trailer-001',
        code: 'OP-8847',
        status: 'Operador Activo',
        avatar: 'https://placehold.co/160x160/4c1d95/f5f3ff?text=CM',
      },
      operation: {
        folio: '#TRK-9824X',
        origin: 'CDMX',
        destination: 'Monterrey, N.L.',
        originShort: 'CDMX',
        destShort: 'MTY',
        status: 'En Curso',
        startDate: '26/11/2026 09:12 AM',
        eta: '21/11/2026 02:00 PM',
        distanceKm: 812,
        progress: 0.58,
        speedKmh: 86,
        headingDeg: 18,
        altitudeM: 1420,
        focusNode: 'truck',
        trailer: 'TR-8847',
        cargo: 'Electrónicos',
        client: 'TechLogistics SA',
        truckImg: 'https://placehold.co/320x210/3b0764/f3e8ff?text=TRAILER+TR-8847',
      },
      kpis: [
        {
          id: 'vehicles',
          label: 'Vehículos Activos',
          value: 12,
          delta: '+12%',
          accent: '#a855f7',
          iconType: 'truck',
          targetView: 'websockets',
        },
        {
          id: 'users',
          label: 'Usuarios Totales',
          value: 248,
          delta: '+4%',
          accent: '#22d3ee',
          iconType: 'usuarios',
          targetView: 'usuarios',
        },
        {
          id: 'tickets',
          label: 'Tickets de Soporte',
          value: 56,
          delta: '+15%',
          accent: '#10b981',
          iconType: 'ticket',
          targetView: 'soporte',
        },
        {
          id: 'tasks',
          label: 'Tareas Programadas',
          value: 7,
          delta: '+1%',
          accent: '#f59e0b',
          iconType: 'programacion',
          targetView: 'programacion',
        },
      ],
      systemHealth: {
        availability: 99.9,
        status: 'Online',
        secondsSinceUpdate: 1,
        services: [
          { name: 'Servidor Zrouter', meta: 'Activo • 14 ms' },
          { name: 'WebSockets', meta: '142 conex.' },
          { name: 'Base de Datos', meta: 'PostgreSQL 16' },
          { name: 'Servicios Activos', meta: '9/9 OK' },
        ],
      },
      activity24h: [],
      activityReportCount: 0,
      kpiSeries: {},
      recentEvents: [
        {
          id: 1,
          title: 'Conexión WebSocket establecida',
          time: 'Hace 1 min',
          color: '#10b981',
          view: 'websockets',
        },
        {
          id: 2,
          title: 'Nuevo ticket de soporte #4521',
          time: 'Hace 3 min',
          color: '#22d3ee',
          view: 'soporte',
        },
        {
          id: 3,
          title: 'Usuario Juan Pérez inició sesión',
          time: 'Hace 5 min',
          color: '#a855f7',
          view: 'sesiones',
        },
        {
          id: 4,
          title: 'Tarea programada ejecutada',
          time: 'Hace 7 min',
          color: '#f59e0b',
          view: 'programacion',
        },
      ],
      usersList: [
        { name: 'Carlos Méndez', code: 'OP-8847', role: 'Operador Senior', unit: 'Trailer-001', active: true },
        { name: 'Juan Pérez', code: 'OP-8912', role: 'Despachador GPS', unit: 'Ruta-Norte-02', active: true },
        { name: 'Valeria Soto', code: 'AD-4019', role: 'Ing. Seguridad', unit: 'NOC-Central', active: true },
      ],
      sessionsList: [
        { user: 'Carlos Méndez', ip: '187.189.44.102', client: 'Zrouter 3D Desktop • Chrome', latency: '18 ms', state: 'Activa' },
        { user: 'Juan Pérez', ip: '201.148.92.18', client: 'Telemetría Consola • Edge', latency: '24 ms', state: 'Activa' },
        { user: 'Valeria Soto', ip: '189.203.11.77', client: 'Auditoría WSS • Firefox', latency: '16 ms', state: 'Activa' },
      ],
      firewallRules: [
        { rule: 'WSS Telemetry Ingest TLS 1.3', port: '443 / WSS', hits: '48.9k/h', enabled: true },
        { rule: 'Geocerca Corredor CDMX–MTY', port: 'GEO-FENCE', hits: '1,204 checks', enabled: true },
        { rule: 'Bloqueo IP Anómalo / Rate-Limit', port: 'WAF-L7', hits: '19 bloqueos', enabled: true },
      ],
      configSettings: {
        telemetryRateSec: 3,
        geofenceAlerts: true,
        autoReconnectWs: true,
        auditVerbosity: 'Detallado (3D + WSS)',
      },
      tickets: [
        { id: '#4521', title: 'Sensor térmico unidad TR-8847', priority: 'Media', status: 'Abierto', time: 'Hace 3 min' },
        { id: '#4518', title: 'Enlace GPS tramo Matehuala - Saltillo', priority: 'Alta', status: 'En curso', time: 'Hace 18 min' },
        { id: '#4511', title: 'Reporte de geocercas TechLogistics SA', priority: 'Baja', status: 'Resuelto', time: 'Hace 1 h' },
      ],
      tasks: [
        { name: 'Snapshot PostgreSQL + índices GPS', cron: 'Cada 6h', next: 'En 01:42:10', status: 'Activa' },
        { name: 'Validación geocercas corredor Norte', cron: 'Cada 15m', next: 'En 00:08:45', status: 'Ejecutando' },
        { name: 'Rotación tokens sesión WebSocket', cron: 'Diario 00:00', next: 'En 01:31:00', status: 'Programada' },
      ],
    };

    Object.assign(state, JSON.parse(document.getElementById('dashboardInitialState').textContent));
    state.activeView = document.body.dataset.activeView || 'inicio';
