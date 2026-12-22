(() => {
  const panel = document.querySelector("[data-telemetry-panel]");
  if (!panel) return;

  const status = document.getElementById("telemetryConnectionStatus");
  const deviceList = document.getElementById("telemetryDeviceList");
  const feed = document.getElementById("recentFeedList");
  const seenFeedEvents = new Set(
    Array.from(feed?.querySelectorAll("[data-telemetry-event-id]") || [])
      .map((item) => item.dataset.telemetryEventId)
      .filter(Boolean)
  );
  const snapshotPointsByDevice = new Map();
  const rootUrl = `${window.location.protocol === "https:" ? "wss:" : "ws:"}//${window.location.host}/ws/dashboard/telemetry/`;
  let reconnectTimer = null;
  let socket = null;

  function setStatus(message, online) {
    if (!status) return;
    status.textContent = message;
    status.classList.toggle("z-chip-ok", online);
    status.classList.toggle("text-slate-300", !online);
  }

  function value(value, digits = 1) {
    if (value == null || value === "") return "—";
    const number = Number(value);
    return Number.isFinite(number) ? number.toFixed(digits) : "—";
  }

  function setText(card, selector, text) {
    const node = card.querySelector(selector);
    if (node) node.textContent = text;
  }

  function createDeviceCard(device) {
    const card = document.createElement("article");
    card.dataset.telemetryDeviceId = device.deviceId;
    card.className = "p-4 rounded-xl z-3d-input-well space-y-3";
    card.innerHTML = `
      <div class="flex items-center justify-between gap-2">
        <div class="min-w-0">
          <div data-device-operator class="font-bold text-white"></div>
          <div data-device-id class="mt-0.5 truncate font-mono text-[10px] text-slate-500"></div>
        </div>
        <span data-device-online class="z-chip"></span>
      </div>
      <div class="grid grid-cols-2 gap-2 text-xs">
        <div><div class="text-slate-400">Velocidad</div><div data-device-speed class="mt-1 text-cyan-200"></div></div>
        <div><div class="text-slate-400">Distancia GPS</div><div data-device-distance class="mt-1 text-violet-200"></div></div>
        <div><div class="text-slate-400">Temperatura ambiental</div><div data-device-ambient class="mt-1 text-white"></div></div>
        <div><div class="text-slate-400">Humedad ambiental</div><div data-device-humidity class="mt-1 text-white"></div></div>
        <div><div class="text-slate-400">Batería del teléfono</div><div data-device-battery class="mt-1 text-emerald-200"></div></div>
        <div><div class="text-slate-400">Odómetro</div><div data-device-odometer class="mt-1 text-white"></div></div>
      </div>
      <div class="text-[11px] text-slate-400" data-device-position>
        <span data-device-coordinates></span> · <span data-device-updated></span>
      </div>`;
    return card;
  }

  function updateDevice(device) {
    if (!device || !device.deviceId || !deviceList) return;
    let card = Array.from(deviceList.querySelectorAll("[data-telemetry-device-id]"))
      .find((item) => item.dataset.telemetryDeviceId === device.deviceId);
    if (!card) {
      document.getElementById("telemetryEmptyState")?.remove();
      card = createDeviceCard(device);
      deviceList.prepend(card);
    }

    setText(card, "[data-device-operator]", device.operatorId || device.deviceId);
    setText(card, "[data-device-id]", `Dispositivo · ${device.deviceId}`);
    setText(card, "[data-device-speed]", `${value(device.speedKmh)} km/h`);
    setText(card, "[data-device-distance]", `${value(device.gpsDistanceKm, 2)} km`);
    setText(card, "[data-device-ambient]", device.ambientTemperatureC == null
      ? "Sin dato"
      : `${value(device.ambientTemperatureC)} °C`);
    setText(card, "[data-device-humidity]", device.humidityPercent == null
      ? "Sin dato"
      : `${value(device.humidityPercent, 0)}%`);
    setText(card, "[data-device-battery]", device.phoneBatteryPercent == null
      ? "Sin dato"
      : `${value(device.phoneBatteryPercent, 0)}%`);
    const odometer = device.odometerKm == null
      ? "Sin odómetro"
      : `${value(device.odometerKm, 1)} km`;
    setText(card, "[data-device-odometer]", odometer);
    setText(card, "[data-device-coordinates]", device.latitude != null && Number.isFinite(Number(device.latitude))
      ? `${value(device.latitude, 5)}, ${value(device.longitude, 5)}`
      : "Esperando ubicación");
    const receivedAt = device.receivedAt ? new Date(device.receivedAt) : null;
    const updatedNode = card.querySelector("[data-device-updated]");
    if (updatedNode) updatedNode.dataset.receivedAt = device.receivedAt || "";
    setText(card, "[data-device-updated]", receivedAt && !Number.isNaN(receivedAt.getTime())
      ? receivedAt.toLocaleString()
      : "Sin datos");

    refreshOnlineStatus();
    const latestSpeed = document.getElementById("telemetryLatestSpeed");
    const latestDistance = document.getElementById("telemetryLatestDistance");
    if (latestSpeed) latestSpeed.textContent = `${value(device.speedKmh)} km/h`;
    if (latestDistance) latestDistance.textContent = `${value(device.gpsDistanceKm, 2)} km`;
  }

  function refreshOnlineStatus() {
    if (!deviceList) return;
    const cards = Array.from(deviceList.querySelectorAll("[data-telemetry-device-id]"));
    let onlineCount = 0;
    cards.forEach((card) => {
      const timestamp = Date.parse(card.querySelector("[data-device-updated]")?.dataset.receivedAt || "");
      const age = Date.now() - timestamp;
      const online = Number.isFinite(timestamp) && age >= 0 && age < 120000;
      const badge = card.querySelector("[data-device-online]");
      if (badge) {
        badge.textContent = online ? "EN LÍNEA" : "SIN SEÑAL";
        badge.classList.toggle("z-chip-ok", online);
        badge.classList.toggle("text-slate-400", !online);
      }
      if (online) onlineCount += 1;
    });
    const onlineCountNode = document.getElementById("telemetryOnlineCount");
    const deviceCountNode = document.getElementById("telemetryDeviceCount");
    if (onlineCountNode) onlineCountNode.textContent = String(onlineCount);
    if (deviceCountNode) deviceCountNode.textContent = String(cards.length);
  }

  function addFeedItem(point, device) {
    if (!feed || !point || !device) return;
    if (point.eventId && seenFeedEvents.has(point.eventId)) return;
    if (point.eventId) {
      seenFeedEvents.add(point.eventId);
      if (seenFeedEvents.size > 200) {
        const recentEvents = Array.from(seenFeedEvents).slice(-100);
        seenFeedEvents.clear();
        recentEvents.forEach((eventId) => seenFeedEvents.add(eventId));
      }
    }
    document.getElementById("telemetryFeedEmptyState")?.remove();
    const row = document.createElement("div");
    row.className = "z-row text-xs";
    if (point.eventId) row.dataset.telemetryEventId = point.eventId;
    const details = document.createElement("div");
    const title = document.createElement("div");
    title.className = "font-semibold text-white";
    title.textContent = `${device.operatorId || device.deviceId} · ${value(point.speedKmh)} km/h`;
    const subtitle = document.createElement("div");
    subtitle.className = "text-slate-400 mt-0.5";
    const recordedAt = new Date(point.recordedAt);
    subtitle.textContent = `${value(point.latitude, 5)}, ${value(point.longitude, 5)} · ${Number.isNaN(recordedAt.getTime()) ? "Fecha desconocida" : recordedAt.toLocaleString()}`;
    details.append(title, subtitle);
    const distance = document.createElement("span");
    distance.className = "font-mono text-violet-200";
    distance.textContent = `${value(point.gpsDistanceKm, 2)} km`;
    row.append(details, distance);
    feed.prepend(row);
    while (feed.children.length > 20) feed.lastElementChild.remove();
  }

  function connect() {
    if (!panel.isConnected) return;
    setStatus("Conectando WSS…", false);
    socket = new WebSocket(rootUrl);
    socket.onopen = () => setStatus("WSS conectado", true);
    socket.onmessage = (event) => {
      let payload;
      try {
        payload = JSON.parse(event.data);
      } catch {
        return;
      }
      if (payload.type === "ready") {
        setStatus("WSS conectado", true);
      } else if (payload.type === "telemetry_update") {
        updateDevice(payload.device);
        addFeedItem(payload.point, payload.device);
      } else if (payload.type === "telemetry_snapshot" && Array.isArray(payload.devices)) {
        payload.devices.forEach(({ device, point }) => {
          updateDevice(device);
          if (!device || !point || snapshotPointsByDevice.get(device.deviceId) === point.eventId) {
            return;
          }
          addFeedItem(point, device);
          snapshotPointsByDevice.set(device.deviceId, point.eventId);
        });
      }
    };
    socket.onerror = () => setStatus("Error en WSS", false);
    socket.onclose = () => {
      setStatus("Desconectado · reconectando", false);
      if (panel.isConnected) {
        reconnectTimer = window.setTimeout(connect, 3000);
      }
    };
  }

  refreshOnlineStatus();
  const onlineRefreshTimer = window.setInterval(refreshOnlineStatus, 15000);
  window.addEventListener("pagehide", () => {
    window.clearInterval(onlineRefreshTimer);
    if (reconnectTimer) window.clearTimeout(reconnectTimer);
    socket?.close();
  }, { once: true });

  connect();
})();
