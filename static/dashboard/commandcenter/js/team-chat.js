(() => {
  const chat = document.querySelector("[data-team-chat-page]");
  if (!chat) return;

  const messageList = chat.querySelector("[data-team-chat-messages]");
  const dateRangeFilter = chat.querySelector("[data-team-chat-date-range]");
  const status = chat.querySelector("[data-team-chat-status]");
  const form = chat.querySelector("[data-team-chat-form]");
  const input = chat.querySelector("[data-team-chat-input]");
  const attachmentsInput = chat.querySelector("[data-team-chat-attachments]");
  const fileList = chat.querySelector("[data-team-chat-file-list]");
  const clearFilesButton = chat.querySelector("[data-team-chat-clear-files]");
  const characterCount = chat.querySelector("[data-team-chat-character-count]");
  const sendButton = chat.querySelector("[data-team-chat-send]");
  const apiUrl = chat.dataset.teamChatApiUrl;
  const sendUrl = chat.dataset.teamChatSendUrl;
  const currentUserId = Number(chat.dataset.teamChatCurrentUser);
  const csrfToken = form.querySelector("[name=csrfmiddlewaretoken]").value;
  const defaultFileLabel = "Adjunta imágenes o documentos · hasta 5 archivos, 10 MB c/u";
  let latestId = 0;
  let lastSnapshot = "";
  let loading = false;
  let loadPending = false;
  let pollTimer = null;

  function formatTime(value) {
    const date = new Date(value);
    return Number.isNaN(date.getTime())
      ? ""
      : date.toLocaleString("es-MX", {
        day: "2-digit",
        month: "short",
        hour: "2-digit",
        minute: "2-digit",
      });
  }

  function setStatus(message) {
    status.textContent = message;
  }

  async function requestJson(url, options = {}) {
    const response = await fetch(url, {
      credentials: "same-origin",
      headers: {
        Accept: "application/json",
        "X-CSRFToken": csrfToken,
        ...options.headers,
      },
      ...options,
    });
    const result = await response.json().catch(() => ({}));
    if (!response.ok) {
      throw new Error(result.error || "No se pudo completar la operación del chat.");
    }
    return result;
  }

  function createActionButton(label, className) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = className;
    button.textContent = label;
    return button;
  }

  function addEditIcon(button) {
    const icon = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    icon.setAttribute("viewBox", "0 0 24 24");
    icon.setAttribute("aria-hidden", "true");
    const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", "M12 20h9M16.5 3.5a2.12 2.12 0 0 1 3 3L8 18l-4 1 1-4Z");
    icon.appendChild(path);
    button.prepend(icon);
    button.setAttribute("aria-label", "Editar tu mensaje");
    button.title = "Editar mensaje";
  }

  function addDeleteIcon(button) {
    const icon = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    icon.setAttribute("viewBox", "0 0 24 24");
    icon.setAttribute("aria-hidden", "true");
    const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", "M3 6h18M8 6V4h8v2m3 0-1 14H6L5 6m4 4v6m6-6v6");
    icon.appendChild(path);
    button.prepend(icon);
    button.setAttribute("aria-label", "Eliminar tu mensaje del equipo");
    button.title = "Eliminar mensaje";
  }

  function addMoreIcon(button) {
    const icon = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    icon.setAttribute("viewBox", "0 0 24 24");
    icon.setAttribute("aria-hidden", "true");
    [5, 12, 19].forEach((position) => {
      const dot = document.createElementNS("http://www.w3.org/2000/svg", "circle");
      dot.setAttribute("cx", "12");
      dot.setAttribute("cy", String(position));
      dot.setAttribute("r", "1.5");
      icon.appendChild(dot);
    });
    button.appendChild(icon);
    button.setAttribute("aria-label", "Más opciones del mensaje");
    button.setAttribute("aria-expanded", "false");
    button.title = "Más opciones";
  }

  function closeMessageMenu(actions) {
    const trigger = actions.querySelector("[data-team-chat-menu-trigger]");
    const menu = actions.querySelector("[data-team-chat-menu]");
    if (!trigger || !menu) return;
    menu.hidden = true;
    trigger.setAttribute("aria-expanded", "false");
  }

  function appendChatBadge(avatar) {
    const badge = document.createElement("span");
    badge.className = "chat-avatar-chat-badge";
    badge.setAttribute("aria-hidden", "true");
    const icon = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    icon.setAttribute("viewBox", "0 0 24 24");
    const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", "M20 11.5a7.5 7.5 0 0 1-7.5 7.5 7.7 7.7 0 0 1-3.4-.8L4 20l1.2-4.1a7.4 7.4 0 0 1-.7-3.2A7.5 7.5 0 0 1 12 5.2h.5a7.5 7.5 0 0 1 7.5 6.3Z");
    icon.appendChild(path);
    badge.appendChild(icon);
    avatar.appendChild(badge);
  }

  function createMessageAvatar(senderName) {
    const avatar = document.createElement("span");
    avatar.className = "chat-message-avatar";
    avatar.setAttribute("aria-hidden", "true");
    const initial = document.createElement("span");
    initial.className = "chat-avatar-initial";
    initial.textContent = senderName.slice(0, 1).toUpperCase();
    avatar.appendChild(initial);
    appendChatBadge(avatar);
    return avatar;
  }

  function renderAttachments(container, attachments) {
    attachments.forEach((attachment) => {
      if (attachment.is_image) {
        const link = document.createElement("a");
        link.href = attachment.url;
        link.target = "_blank";
        link.rel = "noopener noreferrer";
        link.className = "block max-w-full";
        const image = document.createElement("img");
        image.src = attachment.url;
        image.alt = attachment.name;
        image.loading = "lazy";
        image.className = "chat-image-attachment";
        link.appendChild(image);
        container.appendChild(link);
        return;
      }

      const link = document.createElement("a");
      link.href = attachment.url;
      link.className = "chat-attachment-link";
      link.textContent = `${attachment.name} · ${(attachment.size / 1024 / 1024).toFixed(2)} MB`;
      link.setAttribute("download", attachment.name);
      container.appendChild(link);
    });
  }

  function startEditing(message, bubble, textElement) {
    if (bubble.querySelector("[data-team-chat-edit-form]")) return;
    const editForm = document.createElement("form");
    editForm.className = "chat-inline-edit";
    editForm.dataset.teamChatEditForm = "";
    const editor = document.createElement("textarea");
    editor.maxLength = 2000;
    editor.value = message.text;
    editor.setAttribute("aria-label", "Editar mensaje del equipo");
    const actions = document.createElement("div");
    actions.className = "chat-inline-edit-actions";
    const cancelButton = createActionButton("Cancelar", "");
    const saveButton = document.createElement("button");
    saveButton.type = "submit";
    saveButton.textContent = "Guardar";
    actions.append(cancelButton, saveButton);
    editForm.append(editor, actions);
    textElement.hidden = true;
    bubble.appendChild(editForm);
    editor.focus();

    cancelButton.addEventListener("click", () => {
      editForm.remove();
      textElement.hidden = false;
      loadMessages();
    });
    editForm.addEventListener("submit", async (event) => {
      event.preventDefault();
      saveButton.disabled = true;
      try {
        await requestJson(message.edit_url, {
          method: "POST",
          body: new FormData(editForm),
        });
        editForm.remove();
        textElement.hidden = false;
        lastSnapshot = "";
        await loadMessages();
        setStatus("Mensaje actualizado.");
      } catch (error) {
        setStatus(error.message);
        saveButton.disabled = false;
      }
    });
  }

  function renderMessage(message) {
    const ownMessage = Number(message.sender_id) === currentUserId;
    const row = document.createElement("article");
    row.className = `chat-message${ownMessage ? " chat-message-own" : ""}`;
    row.dataset.teamChatMessage = String(message.id);
    const avatar = createMessageAvatar(message.sender_name);

    if (!ownMessage) row.appendChild(avatar);

    const bubble = document.createElement("div");
    bubble.className = "chat-message-bubble";
    const sender = document.createElement("p");
    sender.className = "chat-message-sender";
    sender.textContent = ownMessage ? "Tú" : message.sender_name;
    const header = ownMessage ? document.createElement("div") : null;
    if (header) {
      header.className = "chat-message-header";
      header.appendChild(sender);
      bubble.appendChild(header);
    } else {
      bubble.appendChild(sender);
    }

    if (message.text) {
      const text = document.createElement("p");
      text.className = "chat-message-text";
      text.textContent = message.text;
      bubble.appendChild(text);
      if (message.edited) {
        const edited = document.createElement("span");
        edited.className = "chat-message-edited";
        edited.textContent = "editado";
        bubble.appendChild(edited);
      }
    }

    if (message.attachments.length) {
      const attachments = document.createElement("div");
      attachments.className = "mt-2 grid gap-2";
      renderAttachments(attachments, message.attachments);
      bubble.appendChild(attachments);
    }

    const time = document.createElement("time");
    time.className = "chat-message-meta";
    time.dateTime = message.sent_at;
    time.textContent = formatTime(message.sent_at);
    bubble.appendChild(time);

    if (ownMessage) {
      const actions = document.createElement("div");
      actions.className = "chat-message-actions";
      actions.dataset.teamChatActions = "";
      const menuTrigger = createActionButton("", "chat-message-menu-trigger");
      menuTrigger.dataset.teamChatMenuTrigger = "";
      const menuId = `team-chat-message-menu-${message.id}`;
      menuTrigger.setAttribute("aria-controls", menuId);
      addMoreIcon(menuTrigger);
      const menu = document.createElement("div");
      menu.className = "chat-message-menu";
      menu.id = menuId;
      menu.dataset.teamChatMenu = "";
      menu.hidden = true;

      if (message.text) {
        const editButton = createActionButton("", "chat-message-action");
        addEditIcon(editButton);
        editButton.addEventListener("click", () => {
          closeMessageMenu(actions);
          startEditing(message, bubble, bubble.querySelector(".chat-message-text"));
        });
        menu.appendChild(editButton);
      }

      const deleteButton = createActionButton(
        "",
        "chat-message-action chat-message-action-danger",
      );
      addDeleteIcon(deleteButton);
      deleteButton.addEventListener("click", async () => {
        if (!window.confirm("¿Eliminar este mensaje para todo el equipo?")) return;
        closeMessageMenu(actions);
        deleteButton.disabled = true;
        try {
          await requestJson(message.delete_url, {
            method: "POST",
            body: new FormData(),
          });
          lastSnapshot = "";
          await loadMessages();
          setStatus("Mensaje eliminado del equipo.");
        } catch (error) {
          setStatus(error.message);
          deleteButton.disabled = false;
        }
      });
      menu.appendChild(deleteButton);
      menuTrigger.addEventListener("click", () => {
        const shouldOpen = menu.hidden;
        messageList.querySelectorAll("[data-team-chat-actions]").forEach((otherActions) => {
          if (otherActions !== actions) closeMessageMenu(otherActions);
        });
        if (shouldOpen) {
          menu.hidden = false;
        } else {
          closeMessageMenu(actions);
        }
        menuTrigger.setAttribute("aria-expanded", String(shouldOpen));
      });
      actions.append(menuTrigger, menu);
      header.appendChild(actions);
    }

    row.appendChild(bubble);
    if (ownMessage) row.appendChild(avatar);
    messageList.appendChild(row);
  }

  function showEmptyState() {
    const empty = document.createElement("p");
    empty.className = "chat-empty-state";
    empty.textContent = "No hay mensajes dentro del período seleccionado.";
    messageList.replaceChildren(empty);
  }

  function showLoadError(message) {
    const errorState = document.createElement("div");
    errorState.className = "chat-empty-state chat-load-error";
    const errorText = document.createElement("p");
    errorText.textContent = message;
    const retryButton = createActionButton("Reintentar", "chat-load-retry");
    retryButton.addEventListener("click", () => {
      if (pollTimer) window.clearTimeout(pollTimer);
      pollTimer = null;
      loadMessages();
    });
    errorState.append(errorText, retryButton);
    messageList.replaceChildren(errorState);
  }

  function clearSelectedFiles() {
    attachmentsInput.value = "";
    fileList.textContent = defaultFileLabel;
    clearFilesButton.hidden = true;
  }

  function updateFileSummary() {
    const files = Array.from(attachmentsInput.files);
    if (files.some((file) => file.size > 10 * 1024 * 1024)) {
      clearSelectedFiles();
      fileList.textContent = "Un archivo supera el límite de 10 MB.";
      setStatus("Cada archivo debe pesar como máximo 10 MB.");
      return false;
    }
    if (files.length > 5) {
      clearSelectedFiles();
      fileList.textContent = "Puedes seleccionar hasta 5 archivos.";
      setStatus("Puedes adjuntar hasta 5 archivos por mensaje.");
      return false;
    }
    clearFilesButton.hidden = files.length === 0;
    fileList.textContent = files.length
      ? files.map((file) => `${file.name} (${(file.size / 1024 / 1024).toFixed(1)} MB)`).join(", ")
      : defaultFileLabel;
    return true;
  }

  attachmentsInput.addEventListener("change", updateFileSummary);
  clearFilesButton.addEventListener("click", clearSelectedFiles);
  dateRangeFilter.addEventListener("change", () => {
    lastSnapshot = "";
    loadMessages();
  });

  input.addEventListener("input", () => {
    input.style.height = "auto";
    input.style.height = `${Math.min(input.scrollHeight, 128)}px`;
    characterCount.textContent = String(input.value.length);
  });
  input.addEventListener("keydown", (event) => {
    if (event.key === "Enter" && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      form.requestSubmit();
    }
  });

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const text = input.value.trim();
    if (!text && attachmentsInput.files.length === 0) {
      setStatus("Escribe un mensaje o adjunta un archivo.");
      input.focus();
      return;
    }
    if (!updateFileSummary()) return;

    sendButton.disabled = true;
    setStatus("Enviando al equipo…");
    const body = new FormData(form);
    body.set("message", text);
    body.set("clientEventId", window.crypto?.randomUUID?.() || createFallbackEventId());
    try {
      const result = await requestJson(sendUrl, { method: "POST", body });
      if (!result.message) {
        throw new Error("El servidor no devolvió el mensaje guardado.");
      }
      form.reset();
      input.style.height = "auto";
      characterCount.textContent = "0";
      clearSelectedFiles();
      latestId = Math.max(latestId, Number(result.message.id));
      lastSnapshot = "";
      await loadMessages();
      setStatus("Mensaje enviado al equipo.");
      input.focus();
    } catch (error) {
      setStatus(error.message);
    } finally {
      sendButton.disabled = false;
    }
  });

  function createFallbackEventId() {
    return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (character) => {
      const random = Math.random() * 16 | 0;
      const value = character === "x" ? random : (random & 0x3) | 0x8;
      return value.toString(16);
    });
  }

  async function loadMessages() {
    if (document.hidden || chat.querySelector("[data-team-chat-edit-form]")) return;
    if (loading) {
      loadPending = true;
      return;
    }
    loading = true;
    const url = new URL(apiUrl, window.location.origin);
    url.searchParams.set("after_id", "0");
    url.searchParams.set("range", dateRangeFilter.value);
    const controller = new AbortController();
    const timeoutId = window.setTimeout(() => controller.abort(), 15000);
    try {
      const response = await fetch(url, {
        credentials: "same-origin",
        headers: { Accept: "application/json" },
        signal: controller.signal,
      });
      const result = await response.json().catch(() => ({}));
      if (!response.ok) {
        throw new Error(result.error || "No se pudo cargar el chat del equipo.");
      }
      if (!Array.isArray(result.messages)) {
        throw new Error("El servidor devolvió una respuesta inválida al cargar el chat.");
      }

      const snapshot = JSON.stringify(result.messages);
      if (snapshot !== lastSnapshot) {
        const keepScroll = messageList.scrollHeight - messageList.scrollTop
          <= messageList.clientHeight + 80;
        messageList.replaceChildren();
        result.messages.forEach(renderMessage);
        if (result.messages.length === 0) showEmptyState();
        latestId = Number(result.latest_id) || 0;
        lastSnapshot = snapshot;
        if (keepScroll) messageList.scrollTop = messageList.scrollHeight;
      }
      if (status.textContent.startsWith("No se pudo")) {
        setStatus("Sincronizado con la app móvil.");
      }
    } catch (error) {
      const message = error.name === "AbortError"
        ? "El servidor tardó demasiado en responder. Reintentando…"
        : error.message || "No se pudo cargar el chat del equipo. Reintentando…";
      lastSnapshot = "";
      setStatus(message);
      showLoadError(message);
    } finally {
      window.clearTimeout(timeoutId);
      loading = false;
      if (loadPending) {
        loadPending = false;
        loadMessages();
        return;
      }
      if (!document.hidden) {
        if (pollTimer) window.clearTimeout(pollTimer);
        pollTimer = window.setTimeout(loadMessages, 5000);
      }
    }
  }

  document.addEventListener("visibilitychange", () => {
    if (document.hidden) {
      if (pollTimer) window.clearTimeout(pollTimer);
      pollTimer = null;
      return;
    }
    if (pollTimer) window.clearTimeout(pollTimer);
    pollTimer = null;
    loadMessages();
  });

  document.addEventListener("click", (event) => {
    messageList.querySelectorAll("[data-team-chat-actions]").forEach((actions) => {
      if (!actions.contains(event.target)) closeMessageMenu(actions);
    });
  });
  document.addEventListener("keydown", (event) => {
    if (event.key !== "Escape") return;
    messageList.querySelectorAll("[data-team-chat-actions]").forEach((actions) => {
      const trigger = actions.querySelector("[data-team-chat-menu-trigger]");
      if (trigger?.getAttribute("aria-expanded") !== "true") return;
      closeMessageMenu(actions);
      trigger.focus();
    });
  });

  loadMessages();
})();
