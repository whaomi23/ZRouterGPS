"""Modelos de dominio usados por los paneles de Zrouter."""

from dataclasses import dataclass
from uuid import uuid4

from django.conf import settings
from django.core.validators import MaxValueValidator, MinValueValidator
from django.core.validators import FileExtensionValidator
from django.db import models
from django.utils import timezone


@dataclass(frozen=True)
class NavigationItem:
    id: str
    label: str
    badge: str = ""


@dataclass(frozen=True)
class Operator:
    name: str
    role: str
    unit: str
    code: str
    avatar: str


@dataclass(frozen=True)
class Operation:
    folio: str
    origin: str
    destination: str
    status: str
    trailer: str
    cargo: str
    client: str
    distance_km: int
    progress: int
    speed_kmh: int


@dataclass(frozen=True)
class KPI:
    label: str
    value: int
    delta: str
    tone: str


@dataclass(frozen=True)
class Service:
    name: str
    meta: str


@dataclass(frozen=True)
class User:
    name: str
    code: str
    role: str
    unit: str


@dataclass(frozen=True)
class Session:
    user: str
    ip: str
    client: str
    latency: str


@dataclass(frozen=True)
class Event:
    title: str
    time: str
    tone: str


@dataclass(frozen=True)
class Ticket:
    id: str
    title: str
    priority: str
    status: str
    time: str


@dataclass(frozen=True)
class ScheduledTask:
    name: str
    cron: str
    next: str
    status: str


@dataclass(frozen=True)
class FirewallRule:
    rule: str
    port: str
    hits: str


@dataclass(frozen=True)
class CoreSettings:
    telemetry_rate: int
    auto_reconnect: bool
    geofence_alerts: bool
    audit_verbosity: str


@dataclass(frozen=True)
class Dashboard:
    operator: Operator
    operation: Operation
    kpis: tuple[KPI, ...]
    services: tuple[Service, ...]
    activity_values: tuple[int, ...]
    users: tuple[User, ...]
    sessions: tuple[Session, ...]
    events: tuple[Event, ...]
    tickets: tuple[Ticket, ...]
    tasks: tuple[ScheduledTask, ...]
    firewall_rules: tuple[FirewallRule, ...]
    settings: CoreSettings


def registration_document_path(instance, filename):
    registration_id = getattr(instance, "registration_id", None) or instance.pk or "pending"
    return f"operator-registrations/{registration_id}/{filename}"


class OperatorRegistrationRecord(models.Model):
    ROLE_CHOICES = (
        ("trailer_operator", "Operador de tráiler"),
        ("tractor_truck", "Tractocamión"),
        ("escort", "Escolta"),
        ("custody_police", "Policía de custodia"),
    )
    STATUS_PENDING = "pending"
    STATUS_APPROVED = "approved"
    STATUS_REJECTED = "rejected"
    STATUS_CHOICES = (
        (STATUS_PENDING, "Pendiente"),
        (STATUS_APPROVED, "Aprobado"),
        (STATUS_REJECTED, "Rechazado"),
    )

    user = models.OneToOneField(
        settings.AUTH_USER_MODEL,
        on_delete=models.PROTECT,
        related_name="operator_registration",
    )
    date_of_birth = models.DateField()
    phone = models.CharField(max_length=20)
    role = models.CharField(max_length=24, choices=ROLE_CHOICES)
    company = models.CharField(max_length=150)
    employee_number = models.CharField(max_length=50)
    license_number = models.CharField(max_length=50)
    curp = models.CharField(max_length=18)
    rfc = models.CharField(max_length=13)
    ine_identifier = models.CharField(max_length=30)
    address = models.CharField(max_length=200)
    neighborhood = models.CharField(max_length=100)
    municipality = models.CharField(max_length=100)
    state = models.CharField(max_length=100)
    postal_code = models.CharField(max_length=5)
    ine_document = models.FileField(
        upload_to=registration_document_path,
        validators=[FileExtensionValidator(("pdf", "jpg", "jpeg", "png"))],
    )
    license_document = models.FileField(
        upload_to=registration_document_path,
        validators=[FileExtensionValidator(("pdf", "jpg", "jpeg", "png"))],
    )
    photo = models.FileField(
        upload_to=registration_document_path,
        validators=[FileExtensionValidator(("jpg", "jpeg", "png"))],
    )
    privacy_consent = models.BooleanField(default=False)
    status = models.CharField(
        max_length=10,
        choices=STATUS_CHOICES,
        default=STATUS_PENDING,
        db_index=True,
    )
    created_at = models.DateTimeField(auto_now_add=True)
    reviewed_at = models.DateTimeField(null=True, blank=True)
    reviewed_by = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="reviewed_operator_registrations",
    )
    review_notes = models.CharField(max_length=1000, blank=True)

    class Meta:
        ordering = ("created_at",)

    def __str__(self):
        return f"{self.user.get_full_name()} ({self.get_status_display()})"


class AdditionalRegistrationDocument(models.Model):
    registration = models.ForeignKey(
        OperatorRegistrationRecord,
        on_delete=models.CASCADE,
        related_name="additional_documents",
    )
    file = models.FileField(
        upload_to=registration_document_path,
        validators=[FileExtensionValidator(("pdf", "jpg", "jpeg", "png"))],
    )

    def __str__(self):
        return self.file.name


def operator_chat_attachment_path(instance, filename):
    basename = filename.replace("\\", "/").rsplit("/", 1)[-1]
    extension = basename.rsplit(".", 1)
    suffix = f".{extension[-1].lower()}" if len(extension) > 1 else ""
    if suffix not in {".jpg", ".jpeg", ".png", ".webp", ".gif", ".pdf", ".docx", ".xlsx"}:
        suffix = ""
    return f"operator-chat/{uuid4().hex}{suffix}"


class OperatorChatConversation(models.Model):
    participant_one = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="operator_chat_conversations_as_one",
    )
    participant_two = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="operator_chat_conversations_as_two",
    )
    created_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        ordering = ("created_at",)
        constraints = [
            models.UniqueConstraint(
                fields=("participant_one", "participant_two"),
                name="unique_operator_chat_pair",
            ),
            models.CheckConstraint(
                condition=~models.Q(participant_one=models.F("participant_two")),
                name="operator_chat_distinct_users",
            ),
        ]


class OperatorChatConversationParticipant(models.Model):
    conversation = models.ForeignKey(
        OperatorChatConversation,
        on_delete=models.CASCADE,
        related_name="participants",
    )
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="operator_chat_memberships",
    )
    hidden_at = models.DateTimeField(null=True, blank=True)

    class Meta:
        constraints = [
            models.UniqueConstraint(
                fields=("conversation", "user"),
                name="unique_operator_chat_membership",
            )
        ]


class OperatorChatMessage(models.Model):
    conversation = models.ForeignKey(
        OperatorChatConversation,
        on_delete=models.CASCADE,
        related_name="messages",
    )
    sender = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="operator_chat_messages",
    )
    text = models.TextField(max_length=2000, blank=True)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        ordering = ("created_at", "pk")


class OperatorChatAttachment(models.Model):
    message = models.ForeignKey(
        OperatorChatMessage,
        on_delete=models.CASCADE,
        related_name="attachments",
    )
    file = models.FileField(upload_to=operator_chat_attachment_path)
    original_name = models.CharField(max_length=255)
    content_type = models.CharField(max_length=100)
    size = models.PositiveBigIntegerField()
    created_at = models.DateTimeField(auto_now_add=True)


class MobileDeviceCredential(models.Model):
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="mobile_device_credentials",
    )
    device_id = models.CharField(max_length=64, db_index=True)
    token_digest = models.CharField(max_length=64, unique=True)
    created_at = models.DateTimeField(auto_now_add=True)
    expires_at = models.DateTimeField()
    last_used_at = models.DateTimeField(null=True, blank=True)
    revoked_at = models.DateTimeField(null=True, blank=True)

    class Meta:
        indexes = [
            models.Index(fields=("device_id", "revoked_at")),
        ]


class TelemetryDeviceState(models.Model):
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.PROTECT,
        related_name="telemetry_devices",
    )
    device_id = models.CharField(max_length=64, unique=True)
    operator_code = models.CharField(max_length=50)
    last_seen_at = models.DateTimeField(null=True, blank=True, db_index=True)
    last_recorded_at = models.DateTimeField(null=True, blank=True)
    latitude = models.FloatField(null=True, blank=True)
    longitude = models.FloatField(null=True, blank=True)
    accuracy_meters = models.FloatField(null=True, blank=True)
    speed_kmh = models.FloatField(null=True, blank=True)
    bearing_degrees = models.FloatField(null=True, blank=True)
    gps_distance_km = models.FloatField(default=0)
    ambient_temperature_c = models.FloatField(null=True, blank=True)
    humidity_percent = models.PositiveSmallIntegerField(null=True, blank=True)
    phone_battery_percent = models.PositiveSmallIntegerField(null=True, blank=True)
    vehicle_temperature_c = models.FloatField(null=True, blank=True)
    odometer_km = models.FloatField(null=True, blank=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        ordering = ("-last_seen_at", "device_id")


class MobileTelemetryPoint(models.Model):
    device = models.ForeignKey(
        TelemetryDeviceState,
        on_delete=models.CASCADE,
        related_name="points",
    )
    event_id = models.CharField(max_length=36)
    recorded_at = models.DateTimeField(db_index=True)
    received_at = models.DateTimeField(auto_now_add=True)
    latitude = models.FloatField()
    longitude = models.FloatField()
    accuracy_meters = models.FloatField(null=True, blank=True)
    speed_kmh = models.FloatField()
    bearing_degrees = models.FloatField(null=True, blank=True)
    ambient_temperature_c = models.FloatField(null=True, blank=True)
    humidity_percent = models.PositiveSmallIntegerField(null=True, blank=True)
    phone_battery_percent = models.PositiveSmallIntegerField(null=True, blank=True)
    vehicle_temperature_c = models.FloatField(null=True, blank=True)
    odometer_km = models.FloatField(null=True, blank=True)
    distance_increment_km = models.FloatField(default=0)
    gps_distance_km = models.FloatField(default=0)

    class Meta:
        ordering = ("-recorded_at", "-pk")
        constraints = [
            models.UniqueConstraint(
                fields=("device", "event_id"),
                name="unique_mobile_telemetry_event",
            )
        ]
        indexes = [
            models.Index(fields=("device", "-recorded_at")),
        ]


class TeamChatMessage(models.Model):
    sender = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="team_chat_messages",
    )
    client_event_id = models.UUIDField()
    text = models.TextField(max_length=2000, blank=True)
    created_at = models.DateTimeField(auto_now_add=True, db_index=True)
    edited_at = models.DateTimeField(null=True, blank=True)

    class Meta:
        ordering = ("created_at", "pk")
        constraints = [
            models.UniqueConstraint(
                fields=("sender", "client_event_id"),
                name="unique_team_chat_client_event",
            )
        ]


class TeamChatAttachment(models.Model):
    message = models.ForeignKey(
        TeamChatMessage,
        on_delete=models.CASCADE,
        related_name="attachments",
    )
    file = models.FileField(upload_to=operator_chat_attachment_path)
    original_name = models.CharField(max_length=255)
    content_type = models.CharField(max_length=100)
    size = models.PositiveBigIntegerField()
    created_at = models.DateTimeField(auto_now_add=True)


class ZRouterReport(models.Model):
    user = models.ForeignKey(
        settings.AUTH_USER_MODEL,
        on_delete=models.CASCADE,
        related_name="zrouter_reports",
    )
    device_id = models.CharField(max_length=64, blank=True, db_index=True)
    latitude = models.FloatField(
        null=True,
        blank=True,
        validators=[
            MinValueValidator(-90),
            MaxValueValidator(90),
        ],
    )
    longitude = models.FloatField(
        null=True,
        blank=True,
        validators=[
            MinValueValidator(-180),
            MaxValueValidator(180),
        ],
    )
    accuracy_meters = models.FloatField(null=True, blank=True)
    speed_kmh = models.FloatField(null=True, blank=True)
    status = models.CharField(max_length=80, blank=True)
    payload = models.JSONField(default=dict, blank=True)
    recorded_at = models.DateTimeField(default=timezone.now, db_index=True)
    received_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        ordering = ("-recorded_at", "-pk")
        indexes = [
            models.Index(fields=("user", "-recorded_at")),
        ]

    def __str__(self):
        return f"Reporte #{self.pk} · {self.user} · {self.recorded_at:%Y-%m-%d %H:%M}"
