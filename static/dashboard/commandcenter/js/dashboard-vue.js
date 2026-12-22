(() => {
  const root = document.getElementById("app-dashboard");
  if (!root) return;
  if (!window.Vue) {
    const fallback = document.getElementById("dashboardVueFallback");
    if (fallback) {
      fallback.textContent = "No se pudo cargar Vue 3 desde el CDN. Revisa la conexión y vuelve a cargar la página.";
      fallback.classList.add("is-error");
    }
    return;
  }

  const usersNode = document.getElementById("dashboardUsers");
  const metricsNode = document.getElementById("dashboardUserMetrics");
  if (!usersNode || !metricsNode) {
    const fallback = document.getElementById("dashboardVueFallback");
    if (fallback) {
      fallback.textContent = "No se pudo cargar la información del directorio. Vuelve a cargar la página.";
      fallback.classList.add("is-error");
    }
    return;
  }

  const initialUsers = JSON.parse(usersNode.textContent);
  const initialMetrics = JSON.parse(metricsNode.textContent);
  const csrfToken = root.querySelector("[name=csrfmiddlewaretoken]")?.value || "";
  const { createApp } = window.Vue;

  const app = createApp({
    data() {
      return {
        users: initialUsers,
        metrics: initialMetrics,
        searchOpen: false,
        search: "",
        selectedStatuses: ["active", "inactive"],
        selectedRoles: ["user", "staff", "superuser"],
        sortKey: "joined",
        sortDirection: "desc",
        currentPage: 1,
        pageSize: 10,
        loading: false,
        loadError: "",
        refreshedAt: "",
        csrfToken,
      };
    },
    computed: {
      filteredUsers() {
        const query = this.search.trim().toLocaleLowerCase();
        return this.users
          .filter((account) => {
            const searchText = [
              account.email,
              account.username,
              account.first_name,
              account.last_name,
            ].filter(Boolean).join(" ").toLocaleLowerCase();
            const status = account.is_active ? "active" : "inactive";
            return searchText.includes(query) &&
              this.selectedStatuses.includes(status) &&
              this.selectedRoles.includes(this.roleKey(account));
          })
          .slice()
          .sort((left, right) => {
            const result = this.sortKey === "email"
              ? (left.email || left.username).localeCompare(
                right.email || right.username,
                undefined,
                { sensitivity: "base" },
              )
              : new Date(left.date_joined).getTime() - new Date(right.date_joined).getTime();
            return this.sortDirection === "asc" ? result : -result;
          });
      },
      pageCount() {
        return Math.max(1, Math.ceil(this.filteredUsers.length / this.pageSize));
      },
      paginatedUsers() {
        const start = (this.currentPage - 1) * this.pageSize;
        return this.filteredUsers.slice(start, start + this.pageSize);
      },
      firstVisible() {
        return this.filteredUsers.length ? (this.currentPage - 1) * this.pageSize + 1 : 0;
      },
      lastVisible() {
        return Math.min(this.currentPage * this.pageSize, this.filteredUsers.length);
      },
    },
    watch: {
      search() {
        this.currentPage = 1;
      },
      selectedStatuses() {
        this.currentPage = 1;
      },
      selectedRoles() {
        this.currentPage = 1;
      },
      users() {
        this.currentPage = 1;
      },
    },
    methods: {
      roleKey(account) {
        if (account.is_superuser) return "superuser";
        return account.is_staff ? "staff" : "user";
      },
      sortBy(key) {
        if (this.sortKey === key) {
          this.sortDirection = this.sortDirection === "asc" ? "desc" : "asc";
        } else {
          this.sortKey = key;
          this.sortDirection = key === "joined" ? "desc" : "asc";
        }
        this.currentPage = 1;
      },
      sortOrder(key) {
        if (this.sortKey !== key) return "none";
        return this.sortDirection === "asc" ? "ascending" : "descending";
      },
      sortIndicator(key) {
        if (this.sortKey !== key) return "↕";
        return this.sortDirection === "asc" ? "↑" : "↓";
      },
      openSearch() {
        this.searchOpen = true;
        this.$nextTick(() => this.$refs.userSearch?.focus());
      },
      closeSearch() {
        this.search = "";
        this.searchOpen = false;
        this.$nextTick(() => this.$refs.searchToggle?.focus());
      },
      tiltUserCard(event) {
        const prefersReducedMotion = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
        const hasCoarsePointer = window.matchMedia?.("(pointer: coarse)").matches;
        if (prefersReducedMotion || hasCoarsePointer) return;

        const card = event.currentTarget;
        const bounds = card.getBoundingClientRect();
        if (!bounds.width || !bounds.height) return;
        const pointerX = (event.clientX - bounds.left) / bounds.width;
        const pointerY = (event.clientY - bounds.top) / bounds.height;
        card.style.setProperty("--rx", `${((0.5 - pointerY) * 13).toFixed(2)}deg`);
        const rotationY = (pointerX - 0.5) * 16;
        card.style.setProperty("--ry", `${rotationY.toFixed(2)}deg`);
        card.style.setProperty("--icon-counter-ry", `${(-rotationY).toFixed(2)}deg`);
        card.style.setProperty("--tz", "10px");
        card.style.setProperty("--gx", `${(pointerX * 100).toFixed(1)}%`);
        card.style.setProperty("--gy", `${(pointerY * 100).toFixed(1)}%`);
        card.style.setProperty("--icon-shift-x", `${((pointerX - 0.5) * 12).toFixed(1)}px`);
        card.style.setProperty("--icon-shift-y", `${((pointerY - 0.5) * 10).toFixed(1)}px`);
        card.style.setProperty("--icon-rx", `${((0.5 - pointerY) * 18).toFixed(2)}deg`);
      },
      resetUserCardTilt(event) {
        const card = event.currentTarget;
        card.style.setProperty("--rx", "0deg");
        card.style.setProperty("--ry", "0deg");
        card.style.setProperty("--icon-counter-ry", "0deg");
        card.style.setProperty("--tz", "0px");
        card.style.setProperty("--gx", "50%");
        card.style.setProperty("--gy", "20%");
        card.style.setProperty("--icon-shift-x", "0px");
        card.style.setProperty("--icon-shift-y", "0px");
        card.style.setProperty("--icon-rx", "0deg");
      },
      resetFilters() {
        this.search = "";
        this.selectedStatuses = ["active", "inactive"];
        this.selectedRoles = ["user", "staff", "superuser"];
        this.currentPage = 1;
      },
      formatDate(value) {
        if (!value) return "Sin registros";
        const date = new Date(value);
        if (Number.isNaN(date.getTime())) return "Fecha no disponible";
        return new Intl.DateTimeFormat("es-MX", {
          dateStyle: "medium",
          timeStyle: "short",
        }).format(date);
      },
      async refreshUsers() {
        this.loading = true;
        this.loadError = "";
        try {
          const response = await fetch(root.dataset.usersEndpoint, {
            credentials: "same-origin",
            headers: { Accept: "application/json" },
          });
          if (!response.ok) {
            throw new Error(`El servidor respondió ${response.status}.`);
          }
          const payload = await response.json();
          if (!Array.isArray(payload.users) || !payload.metrics) {
            throw new Error("La respuesta del servidor no tiene el formato esperado.");
          }
          this.users = payload.users;
          this.metrics = payload.metrics;
          this.refreshedAt = new Intl.DateTimeFormat("es-MX", {
            timeStyle: "short",
          }).format(new Date());
        } catch (error) {
          console.error("No se pudo actualizar el directorio de usuarios.", error);
          this.loadError = `No se pudo actualizar el directorio. ${error.message}`;
        } finally {
          this.loading = false;
        }
      },
      confirmDelete(event) {
        if (!window.confirm("La cuenta y sus datos relacionados se eliminarán permanentemente. ¿Deseas continuar?")) {
          event.preventDefault();
        }
      },
    },
    mounted() {
      document.getElementById("dashboardVueFallback")?.remove();
      this.refreshUsers();
    },
  });

  app.config.compilerOptions.delimiters = ["[[", "]]"];
  app.mount(root);
})();
