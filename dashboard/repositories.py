"""Repositorio de demostración; sustituir por consultas ORM al conectar la BD."""

from .models import (
    CoreSettings,
    Dashboard,
    Event,
    FirewallRule,
    KPI,
    NavigationItem,
    Operation,
    Operator,
    ScheduledTask,
    Service,
    Session,
    Ticket,
    User,
)


NAV_ITEMS = (
    NavigationItem("inicio", "Inicio"),
    NavigationItem("usuarios", "Usuarios", "248"),
    NavigationItem("sesiones", "Sesiones", "18"),
    NavigationItem("websockets", "WebSockets", "LIVE"),
    NavigationItem("soporte", "Soporte", "56"),
    NavigationItem("organizacion", "Organización"),
    NavigationItem("programacion", "Programación", "7"),
    NavigationItem("seguridad", "Seguridad"),
    NavigationItem("configuracion", "Configuración"),
)

PANEL_TITLES = {item.id: item.label for item in NAV_ITEMS}


def get_dashboard():
    """Return a fresh dashboard model populated with demonstration data."""
    return Dashboard(
        operator=Operator(
            name="Carlos Méndez",
            role="Operador",
            unit="Trailer-001",
            code="OP-8847",
            avatar="https://placehold.co/160x160/4c1d95/f5f3ff?text=CM",
        ),
        operation=Operation(
            folio="#TRK-9824X",
            origin="CDMX",
            destination="Monterrey, N.L.",
            status="En curso",
            trailer="TR-8847",
            cargo="Electrónicos",
            client="TechLogistics SA",
            distance_km=812,
            progress=58,
            speed_kmh=86,
        ),
        kpis=(
            KPI("Vehículos activos", 12, "+12%", "violet"),
            KPI("Usuarios totales", 248, "+4%", "cyan"),
            KPI("Tickets de soporte", 56, "+15%", "emerald"),
            KPI("Tareas programadas", 7, "+1%", "amber"),
        ),
        services=(
            Service("Servidor Zrouter", "Activo · 14 ms"),
            Service("WebSockets", "142 conexiones"),
            Service("Base de datos", "PostgreSQL 16"),
            Service("Servicios activos", "9/9 OK"),
        ),
        activity_values=(26, 21, 39, 54, 47, 65, 59, 79, 73),
        users=(
            User("Carlos Méndez", "OP-8847", "Operador senior", "Trailer-001"),
            User("Juan Pérez", "OP-8912", "Despachador GPS", "Ruta-Norte-02"),
            User("Valeria Soto", "AD-4019", "Ing. Seguridad", "NOC-Central"),
        ),
        sessions=(
            Session("Carlos Méndez", "187.189.44.102", "Zrouter 3D Desktop · Chrome", "18 ms"),
            Session("Juan Pérez", "201.148.92.18", "Telemetría Consola · Edge", "24 ms"),
            Session("Valeria Soto", "189.203.11.77", "Auditoría WSS · Firefox", "16 ms"),
        ),
        events=(
            Event("Conexión WebSocket establecida", "Hace 1 min", "emerald"),
            Event("Nuevo ticket de soporte #4521", "Hace 3 min", "cyan"),
            Event("Usuario Juan Pérez inició sesión", "Hace 5 min", "violet"),
            Event("Tarea programada ejecutada", "Hace 7 min", "amber"),
        ),
        tickets=(
            Ticket("#4521", "Sensor térmico unidad TR-8847", "Media", "Abierto", "Hace 3 min"),
            Ticket("#4518", "Enlace GPS tramo Matehuala - Saltillo", "Alta", "En curso", "Hace 18 min"),
            Ticket("#4511", "Reporte de geocercas TechLogistics SA", "Baja", "Resuelto", "Hace 1 h"),
        ),
        tasks=(
            ScheduledTask("Snapshot PostgreSQL + índices GPS", "Cada 6 h", "En 01:42:10", "Activa"),
            ScheduledTask("Validación geocercas corredor Norte", "Cada 15 min", "En 00:08:45", "Ejecutando"),
            ScheduledTask("Rotación tokens sesión WebSocket", "Diario 00:00", "En 01:31:00", "Programada"),
        ),
        firewall_rules=(
            FirewallRule("WSS Telemetry Ingest TLS 1.3", "443 / WSS", "48.9k/h"),
            FirewallRule("Geocerca Corredor CDMX–MTY", "GEO-FENCE", "1,204 checks"),
            FirewallRule("Bloqueo IP Anómalo / Rate-Limit", "WAF-L7", "19 bloqueos"),
        ),
        settings=CoreSettings(
            telemetry_rate=3,
            auto_reconnect=True,
            geofence_alerts=True,
            audit_verbosity="Detallado (3D + WSS)",
        ),
    )
