(() => {
  const storageKey = "zrouter-trip-assignments-v1";
  const form = document.querySelector("[data-trip-assignment-form]");
  let assignments = Object.create(null);
  let storageAvailable = true;

  function isAssignment(value) {
    return (
      value &&
      typeof value === "object" &&
      ["id", "folio", "unit", "origin", "destination", "departureAt"].every(
        (key) => typeof value[key] === "string"
      )
    );
  }

  function loadAssignments() {
    const saved = window.localStorage.getItem(storageKey);
    if (!saved) return;

    const parsed = JSON.parse(saved);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      throw new TypeError("El formato de las asignaciones guardadas no es válido.");
    }

    Object.entries(parsed).forEach(([code, records]) => {
      if (!Array.isArray(records)) {
        throw new TypeError("Hay asignaciones guardadas con un formato no válido.");
      }
      if (records.some((record) => !isAssignment(record))) {
        throw new TypeError("Hay viajes guardados con datos incompletos.");
      }
      assignments[code] = records.map((record) => ({
        ...record,
        arrivalAt: typeof record.arrivalAt === "string" ? record.arrivalAt : "",
        phone: typeof record.phone === "string" ? record.phone : "",
        healthStatus: typeof record.healthStatus === "string" ? record.healthStatus : "",
      }));
    });
  }

  function saveAssignments(nextAssignments) {
    window.localStorage.setItem(storageKey, JSON.stringify(nextAssignments));
    assignments = nextAssignments;
  }

  function formatDateTime(value) {
    const date = new Date(value);
    return Number.isNaN(date.getTime())
      ? value
      : date.toLocaleString("es-MX", { dateStyle: "short", timeStyle: "short" });
  }

  function renderAssignments() {
    document.querySelectorAll("[data-trip-assignment-list]").forEach((list) => {
      const code = list.dataset.tripAssignmentList;
      const records = assignments[code] || [];
      list.replaceChildren();
      list.classList.toggle("hidden", records.length === 0);

      records.forEach((trip) => {
        const chip = document.createElement("span");
        chip.className = "z-chip z-chip-info inline-flex max-w-full items-center gap-1.5";

        const summary = document.createElement("span");
        summary.className = "truncate";
        const schedule = [
          trip.departureAt && `Salida ${formatDateTime(trip.departureAt)}`,
          trip.arrivalAt && `Llegada ${formatDateTime(trip.arrivalAt)}`,
        ]
          .filter(Boolean)
          .join(" · ");
        summary.textContent = `${trip.folio} · ${trip.origin} → ${trip.destination} · ${trip.unit}${schedule ? ` · ${schedule}` : ""}`;

        const removeButton = document.createElement("button");
        removeButton.type = "button";
        removeButton.className = "font-bold hover:text-white";
        removeButton.textContent = "×";
        removeButton.setAttribute(
          "aria-label",
          `Quitar viaje ${trip.folio} de ${list.dataset.tripAssignmentUserName || code}`
        );
        removeButton.dataset.tripAssignmentRemove = code;
        removeButton.dataset.tripAssignmentId = trip.id;

        chip.append(summary, removeButton);
        list.appendChild(chip);
      });
    });
  }

  try {
    loadAssignments();
  } catch (error) {
    storageAvailable = false;
    showToast("Asignaciones no disponibles", error.message, "amber");
  }
  renderAssignments();

  if (form) {
    const submitButton = form.querySelector('button[type="submit"]');
    const operatorCodeInput = form.querySelector('[name="operator_code"]');
    const departureInput = form.querySelector('[name="departure_at"]');
    const arrivalInput = form.querySelector('[name="arrival_at"]');

    if (!storageAvailable) submitButton.disabled = true;

    function syncArrivalMinimum() {
      if (departureInput.value) {
        arrivalInput.min = departureInput.value;
      } else {
        arrivalInput.removeAttribute("min");
      }
    }

    departureInput.addEventListener("input", syncArrivalMinimum);
    departureInput.addEventListener("change", syncArrivalMinimum);

    form.addEventListener("submit", (event) => {
      event.preventDefault();
      if (!storageAvailable) {
        showToast("Asignación no disponible", "No se pueden leer los datos guardados en este navegador.", "amber");
        return;
      }

      const data = new FormData(form);
      const code = String(data.get("operator_code") || "");
      if (!code || code !== form.dataset.operatorCode || !form.dataset.returnUrl) {
        showToast("Operador no válido", "Vuelve al directorio y selecciona un operador.", "amber");
        return;
      }

      const trip = {
        id: `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`,
        folio: String(data.get("folio")).trim(),
        unit: String(data.get("unit")).trim(),
        origin: String(data.get("origin")).trim(),
        destination: String(data.get("destination")).trim(),
        departureAt: String(data.get("departure_at")),
        arrivalAt: String(data.get("arrival_at")),
        phone: String(data.get("phone")).trim(),
        healthStatus: String(data.get("health_status")),
      };
      const nextAssignments = { ...assignments };
      nextAssignments[code] = [...(nextAssignments[code] || []), trip];

      try {
        saveAssignments(nextAssignments);
      } catch (error) {
        showToast("No se pudo guardar", "El navegador no permitió guardar esta asignación.", "amber");
        return;
      }

      window.location.assign(form.dataset.returnUrl);
    });
  }

  document.addEventListener("click", (event) => {
    const removeButton = event.target.closest("[data-trip-assignment-remove]");
    if (!removeButton) return;

    const code = removeButton.dataset.tripAssignmentRemove;
    const nextAssignments = { ...assignments };
    nextAssignments[code] = (nextAssignments[code] || []).filter(
      (trip) => trip.id !== removeButton.dataset.tripAssignmentId
    );
    if (!nextAssignments[code].length) delete nextAssignments[code];

    try {
      saveAssignments(nextAssignments);
      renderAssignments();
      showToast("Viaje retirado", "Se eliminó la asignación guardada en este navegador.", "violet");
    } catch (error) {
      showToast("No se pudo retirar", "El navegador no permitió guardar el cambio.", "amber");
    }
  });
})();
