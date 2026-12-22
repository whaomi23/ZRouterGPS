(() => {
  const chat = document.querySelector("[data-operator-chat-page]");
  if (!chat) return;

  const contacts = Array.from(chat.querySelectorAll("[data-chat-user]"));
  const messageList = chat.querySelector("[data-chat-messages]");
  const form = chat.querySelector("[data-chat-form]");
  const input = chat.querySelector("[data-chat-input]");
  const attachmentsInput = chat.querySelector("[data-chat-attachments]");
  const fileList = chat.querySelector("[data-chat-file-list]");
  const clearFilesButton = chat.querySelector("[data-chat-clear-files]");
  const sendButton = chat.querySelector("[data-chat-send]");
  const title = chat.querySelector("[data-chat-title]");
  const subtitle = chat.querySelector("[data-chat-subtitle]");
  const avatar = chat.querySelector("[data-chat-avatar]");
  const avatarInitial = chat.querySelector("[data-chat-avatar-initial]");
  const status = chat.querySelector("[data-chat-status]");
  const visibleStatus = chat.querySelector("[data-chat-status-visible]");
  const characterCount = chat.querySelector("[data-chat-character-count]");
  const contactFilter = chat.querySelector("[data-chat-filter]");
  const deleteConversationButton = chat.querySelector("[data-chat-delete-conversation]");
  const currentUserId = Number(chat.dataset.operatorId);
  const csrfToken = chat.dataset.chatCsrf;
  let activeContact = null;
  let messages = [];
  let requestVersion = 0;
  let loading = false;
  let loadPending = false;

  function formatTime(value) {
    const date = new Date(value);
    return Number.isNaN(date.getTime())
      ? ""
      : date.toLocaleString("es-MX", {
        day: "2-digit",
        month: "short",
        hour: "2-digit",
        minute: "2-digit",
      }).replace(/^(\d{2})\s+/, "$1-");
  }

  function setStatus(message) {
    status.textContent = message;
    if (visibleStatus) visibleStatus.textContent = message;
  }

  async function requestJson(url, options) {
    const response = await fetch(url, {
      credentials: "same-origin",
      headers: {
        Accept: "application/json",
        "X-CSRFToken": csrfToken,
        ...(options && options.headers),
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

  function appendChatBadge(messageAvatar) {
    const badge = document.createElement("span");
    badge.className = "chat-avatar-chat-badge";
    badge.setAttribute("aria-hidden", "true");
    const icon = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    icon.setAttribute("viewBox", "0 0 24 24");
    const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", "M20 11.5a7.5 7.5 0 0 1-7.5 7.5 7.7 7.7 0 0 1-3.4-.8L4 20l1.2-4.1a7.4 7.4 0 0 1-.7-3.2A7.5 7.5 0 0 1 12 5.2h.5a7.5 7.5 0 0 1 7.5 6.3Z");
    icon.appendChild(path);
    badge.appendChild(icon);
    messageAvatar.appendChild(badge);
  }

  function renderAttachments(container, message) {
    message.attachments.forEach((attachment) => {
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
    if (bubble.querySelector("[data-chat-edit-form]")) return;
    const editForm = document.createElement("form");
    editForm.className = "chat-inline-edit";
    editForm.dataset.chatEditForm = "";
    const editor = document.createElement("textarea");
    editor.maxLength = 2000;
    editor.value = message.text;
    editor.setAttribute("aria-label", "Editar mensaje");
    const actions = document.createElement("div");
    actions.className = "chat-inline-edit-actions";
    const cancelButton = createActionButton(
      "Cancelar",
      "",
    );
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
      const body = new FormData();
      body.set("message", editor.value);
      saveButton.disabled = true;
      try {
        await requestJson(message.edit_url, { method: "POST", body });
        editForm.remove();
        textElement.hidden = false;
        await loadMessages();
        setStatus("Mensaje actualizado.");
      } catch (error) {
        setStatus(error.message);
        saveButton.disabled = false;
      }
    });
  }

  function renderMessages() {
    const keepScroll = messageList.scrollHeight - messageList.scrollTop <= messageList.clientHeight + 80;
    messageList.replaceChildren();
    if (!messages.length) {
      const empty = document.createElement("p");
      empty.className = "chat-empty-state";
      empty.textContent = `Inicia una conversación con ${activeContact.name}.`;
      messageList.appendChild(empty);
      return;
    }

    messages.forEach((message) => {
      const ownMessage = message.sender_id === currentUserId;
      const row = document.createElement("article");
      row.className = `chat-message${ownMessage ? " chat-message-own" : ""}`;
      const bubble = document.createElement("div");
      bubble.className = "chat-message-bubble";

      if (ownMessage) {
        const senderLabel = document.createElement("p");
        senderLabel.className = "chat-message-sender chat-message-sender-own";
        senderLabel.textContent = "Tú";
        bubble.appendChild(senderLabel);
      }

      if (!ownMessage) {
        const messageAvatar = document.createElement("span");
        messageAvatar.className = "chat-message-avatar";
        messageAvatar.setAttribute("aria-hidden", "true");
        const initial = document.createElement("span");
        initial.className = "chat-avatar-initial";
        initial.textContent = message.sender_name.slice(0, 1).toUpperCase();
        messageAvatar.appendChild(initial);
        appendChatBadge(messageAvatar);
        row.appendChild(messageAvatar);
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
        const attachmentList = document.createElement("div");
        attachmentList.className = "mt-2 space-y-2";
        renderAttachments(attachmentList, message);
        bubble.appendChild(attachmentList);
      }

      const meta = document.createElement("div");
      meta.className = "chat-message-meta";
      const sender = document.createElement("span");
      sender.textContent = message.sender_name;
      const time = document.createElement("time");
      time.dateTime = message.sent_at;
      time.textContent = formatTime(message.sent_at);
      meta.append(time);
      if (!ownMessage) {
        sender.className = "sr-only";
        meta.prepend(sender);
      }
      bubble.appendChild(meta);

      if (ownMessage) {
        const actions = document.createElement("div");
        actions.className = "chat-message-actions";
        if (message.text) {
          const textElement = bubble.querySelector(".chat-message-text");
          const editButton = createActionButton(
            "Editar",
            "chat-message-action",
          );
          editButton.addEventListener("click", () => startEditing(message, bubble, textElement));
          actions.appendChild(editButton);
        }
        const deleteButton = createActionButton(
          "Eliminar",
          "chat-message-action chat-message-action-danger",
        );
        deleteButton.addEventListener("click", async () => {
          if (!window.confirm("¿Eliminar este mensaje para ambos participantes?")) return;
          deleteButton.disabled = true;
          try {
            await requestJson(message.delete_url, { method: "POST", body: new FormData() });
            await loadMessages();
            setStatus("Mensaje eliminado.");
          } catch (error) {
            setStatus(error.message);
            deleteButton.disabled = false;
          }
        });
        actions.appendChild(deleteButton);
        bubble.appendChild(actions);
      }

      row.appendChild(bubble);
      messageList.appendChild(row);
    });

    if (keepScroll) messageList.scrollTop = messageList.scrollHeight;
  }

  async function loadMessages() {
    if (!activeContact || chat.querySelector("[data-chat-edit-form]")) return;
    if (loading) {
      loadPending = true;
      return;
    }
    loading = true;
    const version = requestVersion;
    try {
      const result = await requestJson(activeContact.dataset.chatApiUrl);
      if (version !== requestVersion) return;
      messages = result.messages;
      renderMessages();
    } catch (error) {
      if (version === requestVersion) setStatus(error.message);
    } finally {
      loading = false;
      if (loadPending) {
        loadPending = false;
        loadMessages();
      }
    }
  }

  function selectContact(contactButton) {
    requestVersion += 1;
    activeContact = contactButton;
    messages = [];
    title.textContent = contactButton.dataset.chatName;
    subtitle.textContent = `${contactButton.dataset.chatRole} · Mensajes privados`;
    avatarInitial.textContent = contactButton.dataset.chatName.slice(0, 1).toUpperCase();
    contacts.forEach((button) => {
      button.setAttribute("aria-pressed", String(button === contactButton));
    });
    window.history.replaceState(null, "", contactButton.dataset.chatPageUrl);
    renderMessages();
    setStatus("");
    loadMessages();
  }

  contacts.forEach((button) => {
    button.addEventListener("click", () => selectContact(button));
  });

  contactFilter?.addEventListener("input", () => {
    const query = contactFilter.value.trim().toLocaleLowerCase();
    contacts.forEach((contact) => {
      const searchableText = `${contact.dataset.chatName} ${contact.dataset.chatRole}`.toLocaleLowerCase();
      contact.hidden = !searchableText.includes(query);
    });
  });

  const defaultFileLabel = "Adjunta imágenes o documentos · hasta 5 archivos, 10 MB c/u";
  function clearSelectedFiles() {
    attachmentsInput.value = "";
    fileList.textContent = defaultFileLabel;
    clearFilesButton.hidden = true;
  }

  attachmentsInput.addEventListener("change", () => {
    const files = Array.from(attachmentsInput.files);
    if (files.some((file) => file.size > 10 * 1024 * 1024)) {
      clearSelectedFiles();
      fileList.textContent = "Un archivo supera el límite de 10 MB.";
      setStatus("Cada archivo debe pesar como máximo 10 MB.");
      return;
    }
    if (files.length > 5) {
      clearSelectedFiles();
      fileList.textContent = "Puedes seleccionar hasta 5 archivos.";
      setStatus("Puedes adjuntar hasta 5 archivos por mensaje.");
      return;
    }
    clearFilesButton.hidden = files.length === 0;
    fileList.textContent = files.length
      ? files.map((file) => `${file.name} (${(file.size / 1024 / 1024).toFixed(1)} MB)`).join(", ")
      : defaultFileLabel;
  });
  clearFilesButton.addEventListener("click", clearSelectedFiles);

  input.addEventListener("input", () => {
    input.style.height = "auto";
    input.style.height = `${Math.min(input.scrollHeight, 128)}px`;
    if (characterCount) characterCount.textContent = String(input.value.length);
  });
  input.addEventListener("keydown", (event) => {
    if (event.key === "Enter" && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      form.requestSubmit();
    }
  });

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!activeContact) return;
    sendButton.disabled = true;
    setStatus("Enviando…");
    try {
      await requestJson(activeContact.dataset.chatSendUrl, {
        method: "POST",
        body: new FormData(form),
      });
      input.value = "";
      input.style.height = "auto";
      if (characterCount) characterCount.textContent = "0";
      clearSelectedFiles();
      await loadMessages();
      setStatus("Mensaje enviado.");
    } catch (error) {
      setStatus(error.message);
    } finally {
      sendButton.disabled = false;
      input.focus();
    }
  });

  deleteConversationButton.addEventListener("click", async () => {
    if (!activeContact) return;
    if (!window.confirm("La conversación se ocultará solo para ti. La otra persona conservará su historial.")) {
      return;
    }
    deleteConversationButton.disabled = true;
    try {
      await requestJson(activeContact.dataset.chatHideUrl, {
        method: "POST",
        body: new FormData(),
      });
      messages = [];
      renderMessages();
      setStatus("Conversación eliminada de tu vista.");
    } catch (error) {
      setStatus(error.message);
    } finally {
      deleteConversationButton.disabled = false;
    }
  });

  const initialContact = contacts.find(
    (button) => button.dataset.chatUser === chat.dataset.chatDefault,
  );
  if (initialContact) {
    selectContact(initialContact);
    window.setInterval(() => {
      if (document.visibilityState === "visible") loadMessages();
    }, 5000);
  }
})();
