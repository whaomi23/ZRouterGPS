from django.contrib import admin
from django.contrib.auth import get_user_model
from django.contrib.auth.admin import UserAdmin

from .models import (
    MobileDeviceCredential,
    TeamChatAttachment,
    TeamChatMessage,
    ZRouterReport,
)


user_model = get_user_model()


if admin.site.is_registered(user_model):
    admin.site.unregister(user_model)


@admin.register(user_model)
class ZrouterUserAdmin(UserAdmin):
    list_display = (
        "email",
        "username",
        "first_name",
        "last_name",
        "is_active",
        "is_staff",
        "is_superuser",
        "last_login",
    )
    list_filter = ("is_active", "is_staff", "is_superuser")
    search_fields = ("email", "username", "first_name", "last_name")
    ordering = ("email",)


@admin.register(MobileDeviceCredential)
class MobileDeviceCredentialAdmin(admin.ModelAdmin):
    list_display = ("user", "device_id", "created_at", "expires_at", "last_used_at", "revoked_at")
    list_filter = ("revoked_at", "expires_at")
    search_fields = ("user__username", "user__email", "device_id")
    readonly_fields = ("token_digest", "created_at", "last_used_at")


@admin.register(TeamChatMessage)
class TeamChatMessageAdmin(admin.ModelAdmin):
    list_display = ("sender", "created_at", "client_event_id")
    search_fields = ("sender__username", "sender__email", "text")
    readonly_fields = ("sender", "client_event_id", "text", "created_at")


@admin.register(TeamChatAttachment)
class TeamChatAttachmentAdmin(admin.ModelAdmin):
    list_display = ("original_name", "message", "content_type", "size", "created_at")
    search_fields = ("original_name", "message__sender__username")
    readonly_fields = ("message", "file", "original_name", "content_type", "size", "created_at")


@admin.register(ZRouterReport)
class ZRouterReportAdmin(admin.ModelAdmin):
    list_display = (
        "id",
        "user",
        "device_id",
        "latitude",
        "longitude",
        "speed_kmh",
        "status",
        "recorded_at",
    )
    list_filter = ("status", "recorded_at")
    search_fields = ("user__username", "user__email", "device_id")
    readonly_fields = ("user", "received_at")
