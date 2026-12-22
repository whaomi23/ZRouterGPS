from dataclasses import asdict
from datetime import timedelta
from mimetypes import guess_type
from pathlib import Path

from django.contrib.auth import authenticate, get_user_model, login as auth_login, logout as auth_logout
from django.contrib.auth.decorators import login_required
from django.contrib import messages
from django.contrib.admin.views.decorators import staff_member_required
from django.db import IntegrityError, transaction
from django.db.models import Count, Q
from django.db.models.deletion import ProtectedError
from django.db.models.functions import TruncHour
from django.http import FileResponse, Http404, HttpResponseForbidden, JsonResponse
from django.shortcuts import get_object_or_404, redirect, render
from django.urls import reverse
from django.utils import timezone
from django.utils.http import url_has_allowed_host_and_scheme
from django.views.decorators.http import require_GET, require_POST

from .chat import can_use_operator_chat, get_operator_chat_contacts
from .forms import (
    DashboardUserCreationForm,
    DashboardUserUpdateForm,
    OperatorRegistrationForm,
)
from .models import (
    AdditionalRegistrationDocument,
    OperatorChatAttachment,
    OperatorRegistrationRecord,
    TeamChatAttachment,
    ZRouterReport,
)
from .repositories import NAV_ITEMS, PANEL_TITLES, get_dashboard


DEMO_OPERATORS = {
    "carlos.mendez@zrouter.com": {"name": "Carlos Méndez", "role": "Operador", "code": "OP-8847"},
    "carlos": {"name": "Carlos Méndez", "role": "Operador", "code": "OP-8847"},
    "op-8847": {"name": "Carlos Méndez", "role": "Operador", "code": "OP-8847"},
    "juan.perez@zrouter.com": {"name": "Juan Pérez", "role": "Despachador GPS", "code": "OP-8912"},
    "op-8912": {"name": "Juan Pérez", "role": "Despachador GPS", "code": "OP-8912"},
    "valeria.soto@zrouter.com": {"name": "Valeria Soto", "role": "Ing. Seguridad", "code": "AD-4019"},
    "ad-4019": {"name": "Valeria Soto", "role": "Ing. Seguridad", "code": "AD-4019"},
}

REGISTRATION_FIELD_GROUPS = (
    ("Datos personales", ("first_name", "last_name", "date_of_birth", "phone", "email", "password1", "password2")),
    ("Datos operativos", ("role", "company", "employee_number", "license_number")),
    ("Identificación y domicilio", ("curp", "rfc", "ine_identifier", "address", "neighborhood", "municipality", "state", "postal_code")),
    ("Documentación y consentimiento", ("ine_document", "license_document", "photo", "additional_documents", "privacy_consent")),
)


def _dashboard_chart_data(user):
    empty_data = {
        "activity24h": [],
        "activityReportCount": 0,
        "kpiSeries": {},
    }
    if not user.is_authenticated:
        return empty_data

    now = timezone.localtime()
    current_hour = now.replace(minute=0, second=0, microsecond=0)
    first_hour = current_hour - timedelta(hours=23)
    cutoff = now - timedelta(hours=24)
    hours = [first_hour + timedelta(hours=index) for index in range(24)]

    reports = ZRouterReport.objects.filter(
        recorded_at__gte=cutoff,
        recorded_at__lt=now,
    )
    if not user.is_staff:
        reports = reports.filter(user=user)

    report_rows = reports.annotate(
        hour=TruncHour("recorded_at", tzinfo=timezone.get_current_timezone())
    ).values("hour").annotate(
        total=Count("pk"),
        devices=Count("device_id", distinct=True, filter=~Q(device_id="")),
    )
    report_stats = {
        hour: {"total": 0, "devices": 0}
        for hour in hours
    }
    for row in report_rows:
        hour = row["hour"]
        if timezone.is_aware(hour):
            hour = timezone.localtime(hour)
        hour = hour.replace(minute=0, second=0, microsecond=0)
        if hour in report_stats:
            report_stats[hour] = {
                "total": row["total"],
                "devices": row["devices"],
            }

    report_count = sum(item["total"] for item in report_stats.values())
    activity24h = (
        [
            {"time": hour.strftime("%H:%M"), "value": report_stats[hour]["total"]}
            for hour in hours
        ]
        if report_count
        else []
    )
    kpi_series = {
        "vehicles": (
            [report_stats[hour]["devices"] for hour in hours[-8:]]
            if report_count
            else []
        ),
        "users": [],
        "tickets": [],
        "tasks": [],
    }

    if user.is_staff:
        user_model = get_user_model()
        user_rows = user_model.objects.filter(
            date_joined__gte=cutoff,
            date_joined__lt=now,
        ).annotate(
            hour=TruncHour("date_joined", tzinfo=timezone.get_current_timezone())
        ).values("hour").annotate(total=Count("pk"))
        user_counts = {hour: 0 for hour in hours}
        for row in user_rows:
            hour = row["hour"]
            if timezone.is_aware(hour):
                hour = timezone.localtime(hour)
            hour = hour.replace(minute=0, second=0, microsecond=0)
            if hour in user_counts:
                user_counts[hour] = row["total"]
        kpi_series["users"] = [user_counts[hour] for hour in hours[-8:]]

    return {
        "activity24h": activity24h,
        "activityReportCount": report_count,
        "kpiSeries": kpi_series,
    }


def _safe_next_url(request):
    candidate = request.POST.get("next") or request.GET.get("next") or reverse("dashboard:inicio")
    if url_has_allowed_host_and_scheme(
        url=candidate,
        allowed_hosts={request.get_host()},
        require_https=request.is_secure(),
    ):
        return candidate
    return reverse("dashboard:inicio")


def registration_view(request):
    form = OperatorRegistrationForm(request.POST or None, request.FILES or None)
    if request.method == "POST" and form.is_valid():
        try:
            with transaction.atomic():
                registration = form.save()
        except IntegrityError:
            user_model = get_user_model()
            email = form.cleaned_data["email"]
            if (
                user_model.objects.filter(email__iexact=email).exists()
                or user_model.objects.filter(username__iexact=email).exists()
            ):
                form.add_error("email", "Ya existe una cuenta con ese correo. Intenta iniciar sesión.")
            else:
                raise
        else:
            return render(
                request,
                "dashboard/registration_submitted.html",
                {"registration": registration},
            )

    return render(
        request,
        "dashboard/registration.html",
        {
            "form": form,
            "field_groups": [
                (title, [form[field_name] for field_name in field_names])
                for title, field_names in REGISTRATION_FIELD_GROUPS
            ],
        },
        status=400 if request.method == "POST" else 200,
    )


@login_required(login_url="dashboard:login")
def dashboard_user_create(request):
    if not request.user.is_staff:
        return HttpResponseForbidden("Solo el personal autorizado puede crear usuarios.")

    form = DashboardUserCreationForm(request.POST or None)
    if request.method == "POST" and form.is_valid():
        try:
            with transaction.atomic():
                user = form.save()
        except IntegrityError:
            form.add_error("email", "Ya existe una cuenta con ese correo.")
        else:
            messages.success(request, f"Se creó la cuenta de {user.email}.")
            return redirect("dashboard:usuarios")

    return render(request, "dashboard/user_create.html", {"form": form})


@staff_member_required(login_url="dashboard:login")
def dashboard_user_edit(request, user_id):
    user_model = get_user_model()
    account = get_object_or_404(user_model, pk=user_id)
    if account.is_superuser and not request.user.is_superuser:
        return HttpResponseForbidden("Solo un superusuario puede editar otra cuenta superusuario.")

    form = DashboardUserUpdateForm(
        request.POST or None,
        instance=account,
        allow_staff_change=request.user.is_superuser and not account.is_superuser,
        allow_status_change=(
            account.pk != request.user.pk
            and not (
                account.is_superuser
                and account.is_active
                and not user_model.objects.filter(
                    is_superuser=True,
                    is_active=True,
                    is_staff=True,
                ).exclude(pk=account.pk).exists()
            )
        ),
    )
    if request.method == "POST" and form.is_valid():
        try:
            with transaction.atomic():
                form.save()
        except IntegrityError:
            form.add_error("email", "Ya existe una cuenta con ese correo o nombre de usuario.")
        else:
            messages.success(request, f"Se actualizaron los datos de {account.email}.")
            return redirect("dashboard:usuarios")

    return render(
        request,
        "dashboard/user_edit.html",
        {"form": form, "account": account},
    )


@staff_member_required(login_url="dashboard:login")
@require_POST
def dashboard_user_toggle_status(request, user_id):
    user_model = get_user_model()
    account = get_object_or_404(user_model, pk=user_id)
    if account.pk == request.user.pk:
        messages.error(request, "No puedes cambiar el estado de la cuenta que estás usando.")
        return redirect("dashboard:usuarios")
    if account.is_superuser and not request.user.is_superuser:
        return HttpResponseForbidden("Solo un superusuario puede cambiar el estado de otra cuenta superusuario.")
    if account.is_superuser and account.is_active and not user_model.objects.filter(
        is_superuser=True,
        is_active=True,
        is_staff=True,
    ).exclude(pk=account.pk).exists():
        messages.error(request, "No se puede desactivar al último superusuario activo.")
        return redirect("dashboard:usuarios")

    account.is_active = not account.is_active
    account.save(update_fields=("is_active",))
    messages.success(
        request,
        f"Se {'activó' if account.is_active else 'desactivó'} la cuenta de "
        f"{account.email or account.get_username()}.",
    )
    return redirect("dashboard:usuarios")


@staff_member_required(login_url="dashboard:login")
@require_POST
def dashboard_user_delete(request, user_id):
    user_model = get_user_model()
    account = get_object_or_404(user_model, pk=user_id)
    if account.pk == request.user.pk:
        messages.error(request, "No puedes eliminar la cuenta con la que tienes esta sesión.")
        return redirect("dashboard:usuarios")
    if account.is_superuser and not request.user.is_superuser:
        return HttpResponseForbidden("Solo un superusuario puede eliminar otra cuenta superusuario.")
    if account.is_superuser and account.is_active and not user_model.objects.filter(
        is_superuser=True,
        is_active=True,
        is_staff=True,
    ).exclude(pk=account.pk).exists():
        messages.error(request, "No se puede eliminar al último superusuario activo.")
        return redirect("dashboard:usuarios")

    email = account.email or account.get_username()
    attachments = list(
        OperatorChatAttachment.objects.filter(
            Q(message__conversation__participant_one=account)
            | Q(message__conversation__participant_two=account)
        ).only("file")
    )
    attachments.extend(
        TeamChatAttachment.objects.filter(message__sender=account).only("file")
    )
    files_to_delete = [
        (attachment.file.storage, attachment.file.name)
        for attachment in attachments
        if attachment.file
    ]
    try:
        with transaction.atomic():
            account.delete()
            for storage, filename in files_to_delete:
                transaction.on_commit(
                    lambda storage=storage, filename=filename: storage.delete(filename)
                )
    except ProtectedError:
        messages.error(
            request,
            "No se puede eliminar esta cuenta porque tiene registros protegidos, como una "
            "solicitud de operador o un dispositivo vinculado. Resuelve o reasigna esos registros "
            "desde Django Admin antes de intentarlo de nuevo.",
        )
    else:
        messages.success(
            request,
            f"Se eliminó permanentemente la cuenta {email} y sus registros relacionados.",
        )
    return redirect("dashboard:usuarios")


@staff_member_required(login_url="dashboard:login")
def registration_review_list(request):
    registrations = (
        OperatorRegistrationRecord.objects.filter(status=OperatorRegistrationRecord.STATUS_PENDING)
        .select_related("user")
        .prefetch_related("additional_documents")
    )
    return render(
        request,
        "dashboard/registration_review_list.html",
        {"registrations": registrations},
    )


@staff_member_required(login_url="dashboard:login")
def registration_review(request, registration_id):
    registration = get_object_or_404(
        OperatorRegistrationRecord.objects.select_related("user"),
        pk=registration_id,
        status=OperatorRegistrationRecord.STATUS_PENDING,
    )
    if request.method == "POST":
        action = request.POST.get("action")
        notes = request.POST.get("review_notes", "").strip()
        if action not in (OperatorRegistrationRecord.STATUS_APPROVED, OperatorRegistrationRecord.STATUS_REJECTED):
            messages.error(request, "Selecciona aprobar o rechazar la solicitud.")
            return redirect("dashboard:registration_review", registration_id=registration.pk)
        if action == OperatorRegistrationRecord.STATUS_REJECTED and not notes:
            messages.error(request, "Agrega el motivo del rechazo para dejarlo en el expediente.")
            return redirect("dashboard:registration_review", registration_id=registration.pk)

        with transaction.atomic():
            registration = get_object_or_404(
                OperatorRegistrationRecord.objects.select_for_update().select_related("user"),
                pk=registration_id,
                status=OperatorRegistrationRecord.STATUS_PENDING,
            )
            registration.status = action
            registration.reviewed_by = request.user
            registration.reviewed_at = timezone.now()
            registration.review_notes = notes[:1000]
            registration.save(
                update_fields=("status", "reviewed_by", "reviewed_at", "review_notes")
            )
            if action == OperatorRegistrationRecord.STATUS_APPROVED:
                registration.user.is_active = True
                registration.user.save(update_fields=("is_active",))

        messages.success(
            request,
            "Solicitud aprobada; la cuenta ya puede iniciar sesión."
            if action == OperatorRegistrationRecord.STATUS_APPROVED
            else "Solicitud rechazada; la cuenta permanece desactivada.",
        )
        return redirect("dashboard:registration_review_list")

    document_links = [
        ("INE", reverse("dashboard:registration_document", args=(registration.pk, "ine_document", 0))),
        ("Licencia", reverse("dashboard:registration_document", args=(registration.pk, "license_document", 0))),
        ("Fotografía", reverse("dashboard:registration_document", args=(registration.pk, "photo", 0))),
    ]
    document_links.extend(
        (
            f"Documento adicional {index}",
            reverse(
                "dashboard:registration_document",
                args=(registration.pk, "additional", document.pk),
            ),
        )
        for index, document in enumerate(registration.additional_documents.all(), start=1)
    )
    return render(
        request,
        "dashboard/registration_review.html",
        {"registration": registration, "document_links": document_links},
    )


@staff_member_required(login_url="dashboard:login")
def registration_document(request, registration_id, kind, document_id):
    registration = get_object_or_404(OperatorRegistrationRecord, pk=registration_id)
    if kind == "additional":
        document = get_object_or_404(
            AdditionalRegistrationDocument,
            pk=document_id,
            registration=registration,
        ).file
    elif kind in ("ine_document", "license_document", "photo") and document_id == 0:
        document = getattr(registration, kind)
    else:
        raise Http404("Documento no encontrado.")

    if not document:
        raise Http404("Documento no encontrado.")
    content_type = guess_type(Path(document.name).name)[0] or "application/octet-stream"
    return FileResponse(
        document.open("rb"),
        as_attachment=True,
        filename=Path(document.name).name,
        content_type=content_type,
    )


def _authenticate_identifier(request, identifier, password):
    user = authenticate(request, username=identifier, password=password)
    if user is not None:
        return user, True

    user_model = get_user_model()
    matched = (
        user_model.objects.filter(username__iexact=identifier).first()
        or user_model.objects.filter(email__iexact=identifier).first()
    )
    if matched is not None:
        user = authenticate(request, username=matched.get_username(), password=password)
        return user, True
    return None, False


def login_view(request):
    """Render and process the Zrouter GPS 3D login screen."""
    next_url = _safe_next_url(request)

    if request.method == "POST":
        identifier = request.POST.get("identifier", "").strip()
        password = request.POST.get("password", "")
        remember = request.POST.get("remember") == "1"

        error_message = ""
        if not identifier or not password:
            error_message = "Ingresa tu usuario o correo electrónico y tu contraseña."
        elif len(password) < 4:
            error_message = "La contraseña debe tener al menos 4 caracteres."
        else:
            user, db_user_exists = _authenticate_identifier(request, identifier, password)
            if user is not None:
                auth_login(request, user)
                full_name = user.get_full_name().strip() or user.get_username()
                request.session["zrouter_operator"] = {
                    "name": full_name,
                    "role": "Operador",
                    "code": "OP-8847",
                }
            elif db_user_exists:
                error_message = "Credenciales inválidas. Verifica tu usuario o contraseña."
            else:
                error_message = "La cuenta no existe o el correo y la contraseña no son válidos."

            if not error_message:
                request.session.set_expiry(1209600 if remember else 0)
                response = redirect(next_url)
                if remember:
                    response.set_cookie("zrouter_remember_id", identifier, max_age=1209600, samesite="Lax")
                else:
                    response.delete_cookie("zrouter_remember_id")
                return response

        return render(
            request,
            "dashboard/login.html",
            {
                "identifier": identifier,
                "remember": remember,
                "next_url": next_url,
                "error_message": error_message,
            },
            status=400,
        )

    remembered = request.COOKIES.get("zrouter_remember_id", "")
    return render(
        request,
        "dashboard/login.html",
        {
            "identifier": remembered,
            "remember": bool(remembered),
            "next_url": next_url,
            "error_message": "",
        },
    )


def logout_view(request):
    """Clear the active operator session and return to the login screen."""
    request.session.pop("zrouter_operator", None)
    auth_logout(request)
    return redirect("dashboard:login")


def _prepare_dashboard_user(request, account, active_superuser_count):
    account["role_label"] = (
        "Superusuario"
        if account["is_superuser"]
        else "Personal autorizado"
        if account["is_staff"]
        else "Usuario"
    )
    account["can_toggle_status"] = (
        account["id"] != request.user.pk
        and (not account["is_superuser"] or request.user.is_superuser)
        and not (
            account["is_superuser"]
            and account["is_active"]
            and active_superuser_count <= 1
        )
    )
    account["can_edit"] = not account["is_superuser"] or request.user.is_superuser
    account["can_delete"] = (
        account["id"] != request.user.pk
        and (not account["is_superuser"] or request.user.is_superuser)
    )
    account["edit_url"] = reverse(
        "dashboard:dashboard_user_edit",
        args=(account["id"],),
    )
    account["toggle_url"] = reverse(
        "dashboard:dashboard_user_toggle_status",
        args=(account["id"],),
    )
    account["delete_url"] = reverse(
        "dashboard:dashboard_user_delete",
        args=(account["id"],),
    )
    return account


@staff_member_required(login_url="dashboard:login")
@require_GET
def dashboard_users_json(request):
    user_model = get_user_model()
    active_superuser_count = user_model.objects.filter(
        is_superuser=True,
        is_active=True,
        is_staff=True,
    ).count()
    accounts = list(
        user_model.objects.order_by("-date_joined").values(
            "id",
            "email",
            "username",
            "first_name",
            "last_name",
            "date_joined",
            "is_active",
            "is_staff",
            "is_superuser",
        )[:100]
    )
    for account in accounts:
        _prepare_dashboard_user(request, account, active_superuser_count)

    chat_urls_by_user_id = {}
    if can_use_operator_chat(request.user):
        chat_urls_by_user_id = {
            user["id"]: reverse("dashboard:chat_contact", args=(user["id"],))
            for user in get_operator_chat_contacts(request.user)
        }
    for account in accounts:
        account["chat_url"] = chat_urls_by_user_id.get(account["id"])
        account["date_joined"] = account["date_joined"].isoformat()

    latest_registration = accounts[0]["date_joined"] if accounts else None
    return JsonResponse(
        {
            "users": accounts,
            "metrics": {
                "total": user_model.objects.count(),
                "active": user_model.objects.filter(is_active=True).count(),
                "superusers": user_model.objects.filter(is_superuser=True).count(),
                "latestRegistration": latest_registration,
            },
        }
    )


def panel(request, panel_id, operator_code=None, recipient_id=None):
    """Controller: prepare the domain model and select its presentation."""
    is_trip_assignment = panel_id == "asignar_viaje"
    is_operator_chat_page = panel_id == "chat_operador"
    is_team_chat_page = panel_id == "chat_equipo"
    panel_title = PANEL_TITLES.get(panel_id)
    if is_trip_assignment:
        panel_title = "Asignar viaje"
    elif is_operator_chat_page:
        panel_title = "Chat de operadores"
    elif is_team_chat_page:
        panel_title = "Chat del equipo"
    if panel_title is None:
        raise Http404("Panel no encontrado")
    if panel_id == "websockets" and not (
        request.user.is_authenticated and request.user.is_active and request.user.is_staff
    ):
        return redirect("dashboard:login")

    dashboard = get_dashboard()
    operation = asdict(dashboard.operation)
    operation.update(
        originShort=dashboard.operation.origin,
        destShort="MTY",
        startDate="26/11/2026 09:12 AM",
        eta="21/11/2026 02:00 PM",
        distanceKm=dashboard.operation.distance_km,
        progress=dashboard.operation.progress / 100,
        speedKmh=dashboard.operation.speed_kmh,
        headingDeg=18,
        altitudeM=1420,
        focusNode="truck",
        truckImg="https://placehold.co/320x210/3b0764/f3e8ff?text=TRAILER+TR-8847",
    )
    operator = asdict(dashboard.operator)
    session_operator = request.session.get("zrouter_operator")
    if isinstance(session_operator, dict):
        operator.update({k: v for k, v in session_operator.items() if v})
    if panel_id == "inicio" and request.user.is_authenticated and request.user.is_staff:
        operator.update(
            name=request.user.get_full_name().strip() or request.user.get_username(),
            role="Administrador",
            unit="Zrouter",
            code=f"ADM-{request.user.pk}",
            avatar="",
        )
    operator["status"] = (
        "Administrador activo"
        if panel_id == "inicio" and request.user.is_authenticated and request.user.is_staff
        else "Operador Activo"
    )
    dashboard_data = asdict(dashboard)
    database_users = []
    database_user_count = 0
    active_database_user_count = 0
    active_superuser_count = 0
    superuser_database_user_count = 0
    latest_user_registration = None
    pending_registration_count = 0
    if panel_id in ("inicio", "usuarios") and request.user.is_authenticated and request.user.is_staff:
        user_model = get_user_model()
        database_user_count = user_model.objects.count()
        active_database_user_count = user_model.objects.filter(is_active=True).count()
        active_superuser_count = user_model.objects.filter(
            is_superuser=True,
            is_active=True,
            is_staff=True,
        ).count()
        superuser_database_user_count = user_model.objects.filter(
            is_superuser=True,
        ).count()
        database_users = list(
            user_model.objects.order_by("-date_joined").values(
                "id",
                "email",
                "username",
                "first_name",
                "last_name",
                "date_joined",
                "is_active",
                "is_staff",
                "is_superuser",
            )[:100]
        )
        for account in database_users:
            _prepare_dashboard_user(request, account, active_superuser_count)
        if database_users:
            latest_user_registration = database_users[0]["date_joined"]
        if panel_id == "usuarios":
            pending_registration_count = OperatorRegistrationRecord.objects.filter(
                status=OperatorRegistrationRecord.STATUS_PENDING
            ).count()
    telemetry_devices = []
    telemetry_points = []
    telemetry_online_count = 0
    telemetry_latest_speed = None
    telemetry_latest_distance = None
    zrouter_reports = []
    if panel_id == "websockets":
        telemetry_latest_speed = 0.0
        telemetry_latest_distance = 0.0
        zrouter_reports = list(
            ZRouterReport.objects.select_related("user")
            .order_by("-recorded_at", "-pk")[:20]
        )
    assignment_user = None
    chat_contact = None
    can_use_shared_chat = can_use_operator_chat(request.user)
    chat_users = (
        get_operator_chat_contacts(request.user)
        if can_use_shared_chat and panel_id in ("inicio", "usuarios", "chat_operador")
        else []
    )
    if is_trip_assignment:
        assignment_user = next(
            (user for user in dashboard_data["users"] if user["code"] == operator_code),
            None,
        )
        if assignment_user is None:
            raise Http404("Operador no encontrado")
    chat_default_user = chat_users[0] if chat_users else None
    if can_use_shared_chat and panel_id == "usuarios":
        chat_urls_by_user_id = {
            user["id"]: reverse("dashboard:chat_contact", args=(user["id"],))
            for user in chat_users
        }
        for account in database_users:
            account["chat_url"] = chat_urls_by_user_id.get(account["id"])

        for directory_user in dashboard_data["users"]:
            contact = next(
                (user for user in chat_users if user["name"].casefold() == directory_user["name"].casefold()),
                None,
            )
            if contact:
                directory_user["chat_url"] = reverse(
                    "dashboard:chat_contact",
                    args=(contact["id"],),
                )
    if is_operator_chat_page and can_use_shared_chat:
        if recipient_id is not None:
            chat_contact = next(
                (user for user in chat_users if user["id"] == recipient_id),
                None,
            )
            if chat_contact is None:
                raise Http404("Contacto de chat no encontrado")
        else:
            chat_contact = chat_default_user
        registration = getattr(request.user, "operator_registration", None)
        operator.update(
            name=request.user.get_full_name().strip() or request.user.get_username(),
            role=registration.get_role_display() if registration else "Administración",
            code=f"USR-{request.user.pk}",
        )

    kpi_cards = []
    kpi_ids = ("vehicles", "users", "tickets", "tasks")
    kpi_modules = ("websockets", "usuarios", "soporte", "programacion")
    kpi_icons = ("truck", "usuarios", "ticket", "programacion")
    kpi_accents = ("#a855f7", "#22d3ee", "#10b981", "#f59e0b")
    for item, kpi_id, module, icon, accent in zip(
        dashboard.kpis,
        kpi_ids,
        kpi_modules,
        kpi_icons,
        kpi_accents,
    ):
        card = {
            **asdict(item),
            "id": kpi_id,
            "module_url": reverse(f"dashboard:{module}"),
            "icon": icon,
            "accent": accent,
        }
        if kpi_id == "users":
            card["label"] = "Usuarios en PostgreSQL"
            card["value"] = database_user_count if request.user.is_staff else "—"
            card["delta"] = "Real" if request.user.is_staff else "Solo admin"
        card["chart_label"] = {
            "vehicles": "Dispositivos que reportaron al servidor por hora.",
            "users": (
                "Nuevas cuentas registradas por hora."
                if request.user.is_staff
                else "Solo administradores."
            ),
            "tickets": "Sin histórico persistido en el servidor.",
            "tasks": "Sin histórico persistido en el servidor.",
        }[kpi_id]
        kpi_cards.append(card)

    return render(
        request,
        "dashboard/command_center.html",
        {
            "active_panel": (
                "usuarios"
                if is_trip_assignment or is_operator_chat_page or is_team_chat_page
                else panel_id
            ),
            "enable_vue_users": panel_id == "usuarios" and request.user.is_staff,
            "panel_title": panel_title,
            "nav_items": [
                {
                    **asdict(item),
                    "url": reverse(f"dashboard:{item.id}"),
                    "badge": (
                        str(database_user_count)
                        if item.id == "usuarios" and request.user.is_staff
                        else "" if item.id == "usuarios" else item.badge
                    ),
                }
                for item in NAV_ITEMS
            ],
            "panel_descriptions": {
                "usuarios": "Directorio con roles, unidades y estado de acceso.",
                "asignar_viaje": "Programa la ruta, horarios y datos operativos del operador.",
                "chat_operador": "Mensajes y archivos compartidos con otros usuarios activos.",
                "chat_equipo": "Mensajes grupales compartidos con la aplicación móvil.",
                "sesiones": "Consolas conectadas, IP y latencia de cada operador.",
                "websockets": "Stream GPS en vivo y salud del broker WSS.",
                "soporte": "Mesa de ayuda para sensores, enlace GPS y geocercas.",
                "organizacion": "Cliente, corredor y unidad asignada a la operación.",
                "programacion": "Automatizaciones de respaldo, geocercas y tokens.",
                "seguridad": "Perímetro, WAF y reglas de telemetría TLS.",
                "configuracion": "Parámetros del núcleo: GPS, reconexión y auditoría.",
            },
            "panel_description": {
                "usuarios": "Directorio con roles, unidades y estado de acceso.",
                "asignar_viaje": "Programa la ruta, horarios y datos operativos del operador.",
                "chat_operador": "Mensajes y archivos compartidos con otros usuarios activos.",
                "chat_equipo": "Mensajes grupales compartidos con la aplicación móvil.",
                "sesiones": "Consolas conectadas, IP y latencia de cada operador.",
                "websockets": "Stream GPS en vivo y salud del broker WSS.",
                "soporte": "Mesa de ayuda para sensores, enlace GPS y geocercas.",
                "organizacion": "Cliente, corredor y unidad asignada a la operación.",
                "programacion": "Automatizaciones de respaldo, geocercas y tokens.",
                "seguridad": "Perímetro, WAF y reglas de telemetría TLS.",
                "configuracion": "Parámetros del núcleo: GPS, reconexión y auditoría.",
            }.get(panel_id, "Centro de control de operación GPS."),
            "panel_template": f"dashboard/panels/{panel_id}.html",
            "assignment_user": assignment_user,
            "chat_contact": chat_contact,
            "chat_users": chat_users,
            "chat_default_user": chat_default_user,
            "can_use_shared_chat": can_use_shared_chat,
            "is_trip_assignment": is_trip_assignment,
            "is_operator_chat_page": is_operator_chat_page,
            "is_team_chat_page": is_team_chat_page,
            "show_operation_folio": not (
                is_trip_assignment or is_operator_chat_page or is_team_chat_page
            ),
            "dashboard_data": dashboard_data,
            "database_users": database_users,
            "database_user_count": database_user_count,
            "active_database_user_count": active_database_user_count,
            "superuser_database_user_count": superuser_database_user_count,
            "latest_user_registration": latest_user_registration,
            "pending_registration_count": pending_registration_count,
            "dashboard_user_metrics": {
                "total": database_user_count,
                "active": active_database_user_count,
                "superusers": superuser_database_user_count,
                "latestRegistration": (
                    latest_user_registration.isoformat()
                    if latest_user_registration
                    else None
                ),
            },
            "telemetry_devices": telemetry_devices,
            "telemetry_points": telemetry_points,
            "telemetry_online_count": telemetry_online_count,
            "telemetry_latest_speed": telemetry_latest_speed,
            "telemetry_latest_distance": telemetry_latest_distance,
            "zrouter_reports": zrouter_reports,
            "operator": operator,
            "operation": operation,
            "kpi_cards": kpi_cards,
            "initial_state": {
                "operator": operator,
                "operation": operation,
                **(
                    _dashboard_chart_data(request.user)
                    if panel_id == "inicio"
                    else {}
                ),
            },
        },
        status=403
        if (is_operator_chat_page or is_team_chat_page) and not can_use_shared_chat
        else 200,
    )
