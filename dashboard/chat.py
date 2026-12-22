import zipfile
from datetime import datetime, time, timedelta
from pathlib import PurePosixPath
from uuid import UUID

from django.contrib.auth import get_user_model
from django.db import IntegrityError, transaction
from django.http import FileResponse, Http404, JsonResponse
from django.shortcuts import get_object_or_404
from django.urls import reverse
from django.utils import timezone
from django.views.decorators.cache import never_cache
from django.views.decorators.http import require_GET, require_POST

from .models import (
    OperatorChatAttachment,
    OperatorChatConversation,
    OperatorChatConversationParticipant,
    OperatorChatMessage,
    TeamChatAttachment,
    TeamChatMessage,
)


MAX_ATTACHMENT_SIZE = 10 * 1024 * 1024
MAX_ATTACHMENTS_PER_MESSAGE = 5
MAX_MESSAGE_LENGTH = 2000
TEAM_CHAT_MESSAGE_PAGE_SIZE = 100
TEAM_CHAT_DATE_RANGE_DAYS = {"day": 2, "week": 7, "month": 30}
ALLOWED_CHAT_FILES = {
    ".jpg": ("image/jpeg", "jpeg"),
    ".jpeg": ("image/jpeg", "jpeg"),
    ".png": ("image/png", "png"),
    ".webp": ("image/webp", "webp"),
    ".gif": ("image/gif", "gif"),
    ".pdf": ("application/pdf", "pdf"),
    ".docx": ("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    ".xlsx": ("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"),
}


def can_use_operator_chat(user):
    return user.is_authenticated and user.is_active


def _chat_user_data(user):
    registration = getattr(user, "operator_registration", None)
    if registration:
        role = registration.get_role_display()
        code = registration.employee_number
    elif user.is_staff:
        role = "Administración"
        code = f"STAFF-{user.pk}"
    else:
        role = "Usuario"
        code = f"USR-{user.pk}"
    return {
        "id": user.pk,
        "name": user.get_full_name().strip() or user.get_username(),
        "role": role,
        "code": code,
    }


def get_operator_chat_contacts(user):
    user_model = get_user_model()
    return [
        _chat_user_data(contact)
        for contact in user_model.objects.filter(is_active=True)
        .exclude(pk=user.pk)
        .select_related("operator_registration")
        .order_by("first_name", "last_name", "username")
    ]


def _get_recipient(user, recipient_id):
    user_model = get_user_model()
    recipient = get_object_or_404(
        user_model.objects.filter(is_active=True).exclude(pk=user.pk),
        pk=recipient_id,
    )
    return recipient


def _get_or_create_conversation(first_user, second_user):
    participant_one, participant_two = sorted((first_user, second_user), key=lambda user: user.pk)
    with transaction.atomic():
        conversation, _ = OperatorChatConversation.objects.get_or_create(
            participant_one=participant_one,
            participant_two=participant_two,
        )
        for user in (participant_one, participant_two):
            OperatorChatConversationParticipant.objects.get_or_create(
                conversation=conversation,
                user=user,
            )
    return conversation


def _membership_for(user, conversation):
    return get_object_or_404(
        OperatorChatConversationParticipant,
        conversation=conversation,
        user=user,
    )


def _visible_messages(membership):
    messages = membership.conversation.messages.select_related("sender").prefetch_related(
        "attachments"
    )
    if membership.hidden_at:
        messages = messages.filter(created_at__gt=membership.hidden_at)
    return messages


def _serialize_message(message):
    return {
        "id": message.pk,
        "sender_id": message.sender_id,
        "sender_name": message.sender.get_full_name().strip() or message.sender.get_username(),
        "text": message.text,
        "sent_at": message.created_at.isoformat(),
        "edited": message.updated_at > message.created_at,
        "edit_url": reverse("dashboard:operator_chat_edit_message", args=(message.pk,)),
        "delete_url": reverse("dashboard:operator_chat_delete_message", args=(message.pk,)),
        "attachments": [
            {
                "id": attachment.pk,
                "name": attachment.original_name,
                "size": attachment.size,
                "content_type": attachment.content_type,
                "is_image": attachment.content_type.startswith("image/"),
                "url": reverse(
                    "dashboard:operator_chat_attachment",
                    args=(attachment.pk,),
                ),
            }
            for attachment in message.attachments.all()
        ],
    }


def _json_error(message, status):
    return JsonResponse({"error": message}, status=status)


def _validate_chat_upload(upload):
    suffix = PurePosixPath(upload.name.replace("\\", "/")).suffix.lower()
    format_info = ALLOWED_CHAT_FILES.get(suffix)
    if format_info is None:
        raise ValueError("Solo se permiten imágenes, PDF, DOCX y XLSX.")
    if upload.size > MAX_ATTACHMENT_SIZE:
        raise ValueError("Cada archivo debe pesar como máximo 10 MB.")

    content_type, file_kind = format_info
    signature = upload.read(12)
    upload.seek(0)
    valid_signature = {
        "jpeg": signature.startswith(b"\xff\xd8\xff"),
        "png": signature.startswith(b"\x89PNG\r\n\x1a\n"),
        "webp": signature.startswith(b"RIFF") and signature[8:12] == b"WEBP",
        "gif": signature[:6] in (b"GIF87a", b"GIF89a"),
        "pdf": signature.startswith(b"%PDF-"),
    }.get(file_kind)

    if valid_signature is None:
        expected_member = {
            "docx": "word/document.xml",
            "xlsx": "xl/workbook.xml",
        }[file_kind]
        try:
            with zipfile.ZipFile(upload) as archive:
                valid_signature = expected_member in archive.namelist()
        except (OSError, zipfile.BadZipFile):
            valid_signature = False
        finally:
            upload.seek(0)

    if not valid_signature:
        raise ValueError("El contenido del archivo no coincide con su formato.")
    upload.seek(0)
    return suffix, content_type


def _safe_original_name(name):
    safe_name = name.replace("\\", "/").rsplit("/", 1)[-1].strip()
    safe_name = "".join(character for character in safe_name if character.isprintable())
    return safe_name[:255] or "archivo"


@require_GET
def operator_chat_messages(request, recipient_id):
    if not can_use_operator_chat(request.user):
        return _json_error("El chat requiere una cuenta activa.", 403)
    recipient = _get_recipient(request.user, recipient_id)
    conversation = _get_or_create_conversation(request.user, recipient)
    membership = _membership_for(request.user, conversation)
    return JsonResponse(
        {"messages": [_serialize_message(message) for message in _visible_messages(membership)]}
    )


@require_POST
def operator_chat_send(request, recipient_id):
    if not can_use_operator_chat(request.user):
        return _json_error("El chat requiere una cuenta activa.", 403)
    recipient = _get_recipient(request.user, recipient_id)
    text = request.POST.get("message", "").strip()
    uploads = request.FILES.getlist("attachments")

    if len(uploads) > MAX_ATTACHMENTS_PER_MESSAGE:
        return _json_error("Puedes adjuntar hasta 5 archivos por mensaje.", 400)
    if len(text) > MAX_MESSAGE_LENGTH:
        return _json_error("El mensaje no puede superar los 2000 caracteres.", 400)
    if not text and not uploads:
        return _json_error("Escribe un mensaje o adjunta un archivo.", 400)

    try:
        validated_uploads = [(upload, *_validate_chat_upload(upload)) for upload in uploads]
    except ValueError as error:
        return _json_error(str(error), 400)

    conversation = _get_or_create_conversation(request.user, recipient)
    with transaction.atomic():
        message = OperatorChatMessage.objects.create(
            conversation=conversation,
            sender=request.user,
            text=text,
        )
        for upload, _, content_type in validated_uploads:
            OperatorChatAttachment.objects.create(
                message=message,
                file=upload,
                original_name=_safe_original_name(upload.name),
                content_type=content_type,
                size=upload.size,
            )
    return JsonResponse({"message": _serialize_message(message)}, status=201)


@require_POST
def operator_chat_edit_message(request, message_id):
    if not can_use_operator_chat(request.user):
        return _json_error("El chat requiere una cuenta activa.", 403)
    message = get_object_or_404(
        OperatorChatMessage.objects.filter(sender=request.user).select_related("conversation"),
        pk=message_id,
    )
    membership = _membership_for(request.user, message.conversation)
    if membership.hidden_at and message.created_at <= membership.hidden_at:
        raise Http404

    text = request.POST.get("message", "").strip()
    if len(text) > MAX_MESSAGE_LENGTH:
        return _json_error("El mensaje no puede superar los 2000 caracteres.", 400)
    if not text and not message.attachments.exists():
        return _json_error("El mensaje no puede quedar vacío.", 400)
    message.text = text
    message.save(update_fields=("text", "updated_at"))
    return JsonResponse({"message": _serialize_message(message)})


@require_POST
def operator_chat_delete_message(request, message_id):
    if not can_use_operator_chat(request.user):
        return _json_error("El chat requiere una cuenta activa.", 403)
    message = get_object_or_404(
        OperatorChatMessage.objects.filter(sender=request.user).select_related("conversation"),
        pk=message_id,
    )
    membership = _membership_for(request.user, message.conversation)
    if membership.hidden_at and message.created_at <= membership.hidden_at:
        raise Http404

    for attachment in message.attachments.all():
        attachment.file.delete(save=False)
    message.delete()
    return JsonResponse({"ok": True})


@require_POST
def operator_chat_hide_conversation(request, recipient_id):
    if not can_use_operator_chat(request.user):
        return _json_error("El chat requiere una cuenta activa.", 403)
    recipient = _get_recipient(request.user, recipient_id)
    conversation = _get_or_create_conversation(request.user, recipient)
    membership = _membership_for(request.user, conversation)
    membership.hidden_at = timezone.now()
    membership.save(update_fields=("hidden_at",))
    return JsonResponse({"ok": True})


@require_GET
def operator_chat_attachment(request, attachment_id):
    if not can_use_operator_chat(request.user):
        return _json_error("El chat requiere una cuenta activa.", 403)
    attachment = get_object_or_404(
        OperatorChatAttachment.objects.select_related("message__conversation"),
        pk=attachment_id,
    )
    membership = _membership_for(request.user, attachment.message.conversation)
    if membership.hidden_at and attachment.message.created_at <= membership.hidden_at:
        raise Http404

    try:
        file_handle = attachment.file.open("rb")
    except FileNotFoundError as error:
        raise Http404("El archivo ya no está disponible.") from error
    response = FileResponse(
        file_handle,
        as_attachment=not attachment.content_type.startswith("image/"),
        filename=attachment.original_name,
        content_type=attachment.content_type,
    )
    response["X-Content-Type-Options"] = "nosniff"
    return response


def _serialize_team_chat_message(message, current_user_id):
    return {
        "id": message.pk,
        "sender_id": message.sender_id,
        "sender_name": message.sender.get_full_name().strip() or message.sender.get_username(),
        "is_own": message.sender_id == current_user_id,
        "text": message.text,
        "sent_at": message.created_at.isoformat(),
        "edited": message.edited_at is not None,
        "edit_url": reverse("dashboard:operator_team_chat_edit_message", args=(message.pk,)),
        "delete_url": reverse("dashboard:operator_team_chat_delete_message", args=(message.pk,)),
        "attachments": [
            {
                "name": attachment.original_name,
                "size": attachment.size,
                "content_type": attachment.content_type,
                "is_image": attachment.content_type.startswith("image/"),
                "url": reverse(
                    "dashboard:operator_team_chat_attachment",
                    args=(attachment.pk,),
                ),
            }
            for attachment in message.attachments.all()
        ],
    }


@require_GET
@never_cache
def operator_team_chat_messages(request):
    if not can_use_operator_chat(request.user):
        return _json_error("El chat requiere una cuenta activa.", 403)

    date_range = request.GET.get("range", "all")
    if date_range != "all" and date_range not in TEAM_CHAT_DATE_RANGE_DAYS:
        return _json_error("El período seleccionado no es válido.", 400)

    after_id = request.GET.get("after_id")
    cursor = 0
    if after_id:
        try:
            cursor = int(after_id)
        except (TypeError, ValueError):
            return _json_error("El identificador del último mensaje no es válido.", 400)
        if cursor < 0:
            return _json_error("El identificador del último mensaje no es válido.", 400)

    messages = TeamChatMessage.objects.select_related("sender").prefetch_related("attachments")
    if date_range in TEAM_CHAT_DATE_RANGE_DAYS:
        days = TEAM_CHAT_DATE_RANGE_DAYS[date_range]
        start_date = timezone.localdate() - timedelta(days=days - 1)
        start_time = timezone.make_aware(datetime.combine(start_date, time.min))
        messages = messages.filter(created_at__gte=start_time)
    if cursor:
        messages = list(
            messages.filter(pk__gt=cursor).order_by("pk")[:TEAM_CHAT_MESSAGE_PAGE_SIZE]
        )
    else:
        messages = list(messages.order_by("-pk")[:TEAM_CHAT_MESSAGE_PAGE_SIZE])
        messages.reverse()
    response = JsonResponse({
        "messages": [
            _serialize_team_chat_message(message, request.user.pk)
            for message in messages
        ],
        "latest_id": messages[-1].pk if messages else cursor,
    })
    response["Cache-Control"] = "no-store"
    return response


@require_POST
@never_cache
def operator_team_chat_send(request):
    if not can_use_operator_chat(request.user):
        return _json_error("El chat requiere una cuenta activa.", 403)

    text = request.POST.get("message", "").strip()
    uploads = request.FILES.getlist("attachments")
    if len(uploads) > MAX_ATTACHMENTS_PER_MESSAGE:
        return _json_error("Puedes adjuntar hasta 5 archivos por mensaje.", 400)
    if len(text) > MAX_MESSAGE_LENGTH:
        return _json_error("El mensaje no puede superar los 2000 caracteres.", 400)
    if not text and not uploads:
        return _json_error("Escribe un mensaje o adjunta un archivo.", 400)
    try:
        validated_uploads = [(upload, *_validate_chat_upload(upload)) for upload in uploads]
    except ValueError as error:
        return _json_error(str(error), 400)
    try:
        client_event_id = UUID(request.POST.get("clientEventId", ""))
    except (TypeError, ValueError, AttributeError):
        return _json_error("El identificador del mensaje no es válido.", 400)

    message = (
        TeamChatMessage.objects.select_related("sender")
        .prefetch_related("attachments")
        .filter(sender=request.user, client_event_id=client_event_id)
        .first()
    )
    if message is not None:
        return JsonResponse({
            "message": _serialize_team_chat_message(message, request.user.pk),
            "duplicate": True,
        })

    try:
        with transaction.atomic():
            message = TeamChatMessage.objects.create(
                sender=request.user,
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
            .filter(sender=request.user, client_event_id=client_event_id)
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
        "message": _serialize_team_chat_message(message, request.user.pk),
        "duplicate": duplicate,
    }, status=response_status)
    response["Cache-Control"] = "no-store"
    return response


@require_POST
@never_cache
def operator_team_chat_edit_message(request, message_id):
    if not can_use_operator_chat(request.user):
        return _json_error("El chat requiere una cuenta activa.", 403)
    message = get_object_or_404(
        TeamChatMessage.objects.filter(sender=request.user)
        .select_related("sender")
        .prefetch_related("attachments"),
        pk=message_id,
    )
    text = request.POST.get("message", "").strip()
    if len(text) > MAX_MESSAGE_LENGTH:
        return _json_error("El mensaje no puede superar los 2000 caracteres.", 400)
    if not text and not message.attachments.exists():
        return _json_error("El mensaje no puede quedar vacío.", 400)
    message.text = text
    message.edited_at = timezone.now()
    message.save(update_fields=("text", "edited_at"))
    response = JsonResponse({"message": _serialize_team_chat_message(message, request.user.pk)})
    response["Cache-Control"] = "no-store"
    return response


@require_POST
@never_cache
def operator_team_chat_delete_message(request, message_id):
    if not can_use_operator_chat(request.user):
        return _json_error("El chat requiere una cuenta activa.", 403)
    message = get_object_or_404(
        TeamChatMessage.objects.filter(sender=request.user).prefetch_related("attachments"),
        pk=message_id,
    )
    for attachment in message.attachments.all():
        attachment.file.delete(save=False)
    message.delete()
    response = JsonResponse({"ok": True})
    response["Cache-Control"] = "no-store"
    return response


@require_GET
@never_cache
def operator_team_chat_attachment(request, attachment_id):
    if not can_use_operator_chat(request.user):
        return _json_error("El chat requiere una cuenta activa.", 403)
    attachment = get_object_or_404(TeamChatAttachment, pk=attachment_id)
    try:
        file_handle = attachment.file.open("rb")
    except FileNotFoundError as error:
        raise Http404("El archivo ya no está disponible.") from error
    response = FileResponse(
        file_handle,
        as_attachment=not attachment.content_type.startswith("image/"),
        filename=attachment.original_name,
        content_type=attachment.content_type,
    )
    response["X-Content-Type-Options"] = "nosniff"
    return response
