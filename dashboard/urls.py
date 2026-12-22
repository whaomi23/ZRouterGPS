from django.urls import path

from . import chat
from . import controllers
from . import mobile_api


app_name = "dashboard"

urlpatterns = [
    path("", controllers.panel, {"panel_id": "inicio"}, name="inicio"),
    path("api/mobile/token/", mobile_api.issue_mobile_token, name="mobile_token"),
    path(
        "api/mobile/telemetry/",
        mobile_api.mobile_telemetry_ingest,
        name="mobile_telemetry_ingest",
    ),
    path(
        "api/mobile/chat/messages/",
        mobile_api.mobile_team_chat_messages,
        name="mobile_team_chat_messages",
    ),
    path(
        "api/mobile/chat/messages/send/",
        mobile_api.mobile_team_chat_send,
        name="mobile_team_chat_send",
    ),
    path("login/", controllers.login_view, name="login"),
    path("registro/", controllers.registration_view, name="registration"),
    path("usuarios/crear/", controllers.dashboard_user_create, name="dashboard_user_create"),
    path("usuarios/api/", controllers.dashboard_users_json, name="users_json"),
    path(
        "usuarios/<int:user_id>/editar/",
        controllers.dashboard_user_edit,
        name="dashboard_user_edit",
    ),
    path(
        "usuarios/<int:user_id>/estado/",
        controllers.dashboard_user_toggle_status,
        name="dashboard_user_toggle_status",
    ),
    path(
        "usuarios/<int:user_id>/eliminar/",
        controllers.dashboard_user_delete,
        name="dashboard_user_delete",
    ),
    path("registro/revision/", controllers.registration_review_list, name="registration_review_list"),
    path(
        "registro/revision/<int:registration_id>/",
        controllers.registration_review,
        name="registration_review",
    ),
    path(
        "registro/documento/<int:registration_id>/<str:kind>/<int:document_id>/",
        controllers.registration_document,
        name="registration_document",
    ),
    path("logout/", controllers.logout_view, name="logout"),
    path(
        "usuarios/asignar-viaje/<str:operator_code>/",
        controllers.panel,
        {"panel_id": "asignar_viaje"},
        name="asignar_viaje",
    ),
    path("usuarios/chat/", controllers.panel, {"panel_id": "chat_operador"}, name="chat_operador"),
    path(
        "usuarios/chat/equipo/",
        controllers.panel,
        {"panel_id": "chat_equipo"},
        name="chat_equipo",
    ),
    path(
        "usuarios/chat/<int:recipient_id>/",
        controllers.panel,
        {"panel_id": "chat_operador"},
        name="chat_contact",
    ),
    path(
        "usuarios/chat/equipo/api/",
        chat.operator_team_chat_messages,
        name="operator_team_chat_messages",
    ),
    path(
        "usuarios/chat/equipo/api/send/",
        chat.operator_team_chat_send,
        name="operator_team_chat_send",
    ),
    path(
        "usuarios/chat/equipo/messages/<int:message_id>/edit/",
        chat.operator_team_chat_edit_message,
        name="operator_team_chat_edit_message",
    ),
    path(
        "usuarios/chat/equipo/messages/<int:message_id>/delete/",
        chat.operator_team_chat_delete_message,
        name="operator_team_chat_delete_message",
    ),
    path(
        "usuarios/chat/equipo/attachments/<int:attachment_id>/",
        chat.operator_team_chat_attachment,
        name="operator_team_chat_attachment",
    ),
    path(
        "usuarios/chat/api/<int:recipient_id>/",
        chat.operator_chat_messages,
        name="operator_chat_messages",
    ),
    path(
        "usuarios/chat/api/<int:recipient_id>/send/",
        chat.operator_chat_send,
        name="operator_chat_send",
    ),
    path(
        "usuarios/chat/api/<int:recipient_id>/delete/",
        chat.operator_chat_hide_conversation,
        name="operator_chat_hide_conversation",
    ),
    path(
        "usuarios/chat/messages/<int:message_id>/edit/",
        chat.operator_chat_edit_message,
        name="operator_chat_edit_message",
    ),
    path(
        "usuarios/chat/messages/<int:message_id>/delete/",
        chat.operator_chat_delete_message,
        name="operator_chat_delete_message",
    ),
    path(
        "usuarios/chat/attachments/<int:attachment_id>/",
        chat.operator_chat_attachment,
        name="operator_chat_attachment",
    ),
    path(
        "usuarios/asignar-viaje/<str:operator_code>/",
        controllers.panel,
        {"panel_id": "asignar_viaje"},
        name="asignar_viaje",
    ),
    path("usuarios/", controllers.panel, {"panel_id": "usuarios"}, name="usuarios"),
    path("sesiones/", controllers.panel, {"panel_id": "sesiones"}, name="sesiones"),
    path("websockets/", controllers.panel, {"panel_id": "websockets"}, name="websockets"),
    path("soporte/", controllers.panel, {"panel_id": "soporte"}, name="soporte"),
    path("organizacion/", controllers.panel, {"panel_id": "organizacion"}, name="organizacion"),
    path("programacion/", controllers.panel, {"panel_id": "programacion"}, name="programacion"),
    path("seguridad/", controllers.panel, {"panel_id": "seguridad"}, name="seguridad"),
    path("configuracion/", controllers.panel, {"panel_id": "configuracion"}, name="configuracion"),
]
