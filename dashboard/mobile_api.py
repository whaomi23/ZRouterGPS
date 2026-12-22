import json
import uuid

from asgiref.sync import async_to_sync
from channels.layers import get_channel_layer
from django.contrib.auth import authenticate, get_user_model
from django.db import IntegrityError, transaction
from django.http import JsonResponse
from django.views.decorators.cache import never_cache
from django.views.decorators.csrf import csrf_exempt
from django.views.decorators.http import require_GET, require_POST

from .chat import (
    MAX_ATTACHMENTS_PER_MESSAGE,
    MAX_MESSAGE_LENGTH,
    _safe_original_name,
    _validate_chat_upload,
)
from .consumers import telemetry_dashboard_event
from .models import TeamChatAttachment, TeamChatMessage
from .telemetry import (
    TelemetryInputError,
    authenticate_mobile_device_token,
    issue_mobile_device_token,
    ingest_mobile_telemetry,
)


MAX_TOKEN_REQUEST_BYTES = 4096
MAX_MOBILE_CHAT_REQUEST_BYTES = 52 * 1024 * 1024
MAX_MOBILE_CHAT_MESSAGES = 100
MAX_MOBILE_TELEMETRY_REQUEST_BYTES = 16 * 1024


def _json_error(message, status):
    return JsonResponse({"error": message}, status=status)


def _mobile_credential(request):
    authorization = request.headers.get("Authorization", "").strip()
    scheme, separator, token = authorization.partition(" ")
    if not separator or scheme.lower() != "bearer":
        return None
    return authenticate_mobile_device_token(token.strip())


def _serialize_team_message(message, current_user_id):
    return {
        "id": message.pk,
        "sender_id": message.sender_id,
        "sender_name": message.sender.get_full_name().strip() or message.sender.get_username(),
        "is_own": message.sender_id == current_user_id,
        "text": message.text,
        "sent_at": message.created_at.isoformat(),
        "edited": message.edited_at is not None,
        "attachments": [
            {
                "name": attachment.original_name,
                "size": attachment.size,
                "content_type": attachment.content_type,
            }
            for attachment in message.attachments.all()
        ],
    }


@require_GET
@never_cache
def mobile_team_chat_messages(request):
    credential = _mobile_credential(request)
    if credential is None:
        return _json_error("Vincula una cuenta Django activa y aprobada.", 403)

    after_id = request.GET.get("after_id")
    cursor = 0
    if after_id:
        try:
            cursor = int(after_id)
        except (TypeError, ValueError):
            return _json_error("El identificador del último mensaje no es válido.", 400)
        if cursor < 0:
            return _json_error("El identificador del último mensaje no es válido.", 400)
    if cursor > 0:
        messages = list(
            TeamChatMessage.objects.select_related("sender")
            .prefetch_related("attachments")
            .filter(pk__gt=cursor)
            .order_by("pk")[:MAX_MOBILE_CHAT_MESSAGES]
        )
    else:
        messages = list(
            TeamChatMessage.objects.select_related("sender")
            .prefetch_related("attachments")
            .order_by("-pk")[:MAX_MOBILE_CHAT_MESSAGES]
        )
        messages.reverse()
    response = JsonResponse({
        "messages": [
            _serialize_team_message(message, credential.user_id)
            for message in messages
        ],
        "latest_id": messages[-1].pk if messages else cursor,
    })
    response["Cache-Control"] = "no-store"
    return response


@csrf_exempt
@require_POST
@never_cache
def mobile_team_chat_send(request):
    credential = _mobile_credential(request)
    if credential is None:
        return _json_error("Vincula una cuenta Django activa y aprobada.", 403)
    if request.content_type not in ("application/json", "multipart/form-data"):
        return _json_error("Envía texto JSON o un formulario multipart.", 415)
    try:
        content_length = int(request.META.get("CONTENT_LENGTH", "0") or "0")
    except (TypeError, ValueError):
        return _json_error("El tamaño del mensaje no es válido.", 400)
    if content_length > MAX_MOBILE_CHAT_REQUEST_BYTES:
        return _json_error("El mensaje supera el límite de tamaño.", 413)

    if request.content_type == "application/json":
        try:
            payload = json.loads(request.body)
        except (json.JSONDecodeError, UnicodeDecodeError):
            return _json_error("El JSON del mensaje no es válido.", 400)
        if not isinstance(payload, dict):
            return _json_error("El mensaje debe ser un objeto JSON.", 400)
        text = payload.get("message", "")
        client_event_id = payload.get("clientEventId")
        uploads = []
    else:
        text = request.POST.get("message", "")
        client_event_id = request.POST.get("clientEventId")
        uploads = request.FILES.getlist("attachments")

    if not isinstance(text, str):
        return _json_error("El mensaje debe ser texto.", 400)
    text = text.strip()
    if len(text) > MAX_MESSAGE_LENGTH:
        return _json_error("El mensaje no puede superar los 2000 caracteres.", 400)
    try:
        client_event_id = uuid.UUID(str(client_event_id))
    except (TypeError, ValueError, AttributeError):
        return _json_error("El identificador del mensaje no es válido.", 400)
    if len(uploads) > MAX_ATTACHMENTS_PER_MESSAGE:
        return _json_error("Puedes adjuntar hasta 5 archivos por mensaje.", 400)
    if not text and not uploads:
        return _json_error("Escribe un mensaje o adjunta un archivo.", 400)

    try:
        validated_uploads = [(upload, *_validate_chat_upload(upload)) for upload in uploads]
    except ValueError as error:
        return _json_error(str(error), 400)

    existing = (
        TeamChatMessage.objects.select_related("sender")
        .prefetch_related("attachments")
        .filter(sender=credential.user, client_event_id=client_event_id)
        .first()
    )
    if existing is not None:
        return JsonResponse({
            "message": _serialize_team_message(existing, credential.user_id),
            "duplicate": True,
        })

    try:
        with transaction.atomic():
            message = TeamChatMessage.objects.create(
                sender=credential.user,
                client_event_id=client_event_id,
                text=text,
            )
            for upload, _, content_type in validated_uploads:
                TeamChatAttachment.objects.create(
                    message=message,
                    file=upload,
                    original_name=_safe_original_name(upload.name),
                    content_type=content_type,
                    size=upload.size,
                )
    except IntegrityError:
        message = (
            TeamChatMessage.objects.select_related("sender")
            .prefetch_related("attachments")
            .filter(sender=credential.user, client_event_id=client_event_id)
            .first()
        )
        if message is None:
            raise
        response_status = 200
        duplicate = True
    else:
        response_status = 201
        duplicate = False

    response = JsonResponse({
        "message": _serialize_team_message(message, credential.user_id),
        "duplicate": duplicate,
    }, status=response_status)
    response["Cache-Control"] = "no-store"
    return response


@csrf_exempt
@require_POST
@never_cache
def mobile_telemetry_ingest(request):
    credential = _mobile_credential(request)
    if credential is None:
        return _json_error("Vincula una cuenta Django activa y aprobada.", 403)
    if request.content_type != "application/json":
        return _json_error("Envía la telemetría como application/json.", 415)
    try:
        content_length = int(request.META.get("CONTENT_LENGTH", "0") or "0")
    except (TypeError, ValueError):
        return _json_error("El tamaño de la solicitud no es válido.", 400)
    if content_length > MAX_MOBILE_TELEMETRY_REQUEST_BYTES:
        return _json_error("La solicitud de telemetría es demasiado grande.", 413)
    if len(request.body) > MAX_MOBILE_TELEMETRY_REQUEST_BYTES:
        return _json_error("La solicitud de telemetría es demasiado grande.", 413)

    try:
        payload = json.loads(request.body)
    except (json.JSONDecodeError, UnicodeDecodeError):
        return _json_error("El JSON de telemetría no es válido.", 400)
    if not isinstance(payload, dict):
        return _json_error("La telemetría debe ser un objeto JSON.", 400)
    try:
        result = ingest_mobile_telemetry(credential, payload)
    except TelemetryInputError as error:
        return _json_error(str(error), 400)

    async_to_sync(get_channel_layer().group_send)(
        "dashboard_telemetry",
        telemetry_dashboard_event(result),
    )
    response = JsonResponse({
        "ok": True,
        "duplicate": result["duplicate"],
        "eventId": result["point"]["eventId"],
        "device": result["snapshot"],
    }, status=200 if result["duplicate"] else 201)
    response["Cache-Control"] = "no-store"
    return response


@csrf_exempt
@require_POST
@never_cache
def issue_mobile_token(request):
    if request.content_type != "application/json":
        return _json_error("Envía la solicitud como application/json.", 415)
    if len(request.body) > MAX_TOKEN_REQUEST_BYTES:
        return _json_error("La solicitud es demasiado grande.", 413)

    try:
        payload = json.loads(request.body)
    except (json.JSONDecodeError, UnicodeDecodeError):
        return _json_error("El JSON de autenticación no es válido.", 400)
    if not isinstance(payload, dict):
        return _json_error("El cuerpo de autenticación debe ser un objeto JSON.", 400)

    identifier = payload.get("username")
    password = payload.get("password")
    device_id = payload.get("deviceId")
    if not isinstance(identifier, str) or not identifier.strip():
        return _json_error("Ingresa el usuario o correo de Django.", 400)
    if not isinstance(password, str) or not password:
        return _json_error("Ingresa la contraseña de Django.", 400)
    if not isinstance(device_id, str):
        return _json_error("El identificador del dispositivo no es válido.", 400)

    user = authenticate(request, username=identifier.strip(), password=password)
    if user is None:
        matched_user = get_user_model().objects.filter(email__iexact=identifier.strip()).first()
        if matched_user is not None:
            user = authenticate(
                request,
                username=matched_user.get_username(),
                password=password,
            )
    if user is None:
        return _json_error("Credenciales no válidas.", 401)

    try:
        token_data = issue_mobile_device_token(user, device_id)
    except TelemetryInputError as error:
        return _json_error(str(error), 403)

    response = JsonResponse(token_data)
    response["Cache-Control"] = "no-store"
    return response
