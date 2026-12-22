import logging

from channels.db import database_sync_to_async
from channels.layers import get_channel_layer
import socketio

from .consumers import telemetry_dashboard_event
from .telemetry import (
    TelemetryInputError,
    authenticate_mobile_device_token,
    ingest_mobile_telemetry,
)


logger = logging.getLogger("django.socketio")

socketio_server = socketio.AsyncServer(
    async_mode="asgi",
    cors_allowed_origins=[],
)


@socketio_server.event
async def connect(sid, environ, auth=None):
    token = auth.get("token", "") if isinstance(auth, dict) else ""
    if not token:
        scheme, separator, token = (
            environ.get("HTTP_AUTHORIZATION", "").strip().partition(" ")
        )
        if not separator or scheme.lower() != "bearer":
            token = ""
    await socketio_server.save_session(sid, {"mobile_token": token})
    logger.info("Socket.IO client connected (mobile token present: %s).", bool(token))
    return True


@socketio_server.on("location")
async def receive_location(sid, payload):
    session = await socketio_server.get_session(sid)
    return await handle_location(session.get("mobile_token", ""), payload)


async def handle_location(token, payload):
    credential = await database_sync_to_async(authenticate_mobile_device_token)(
        token
    )
    if credential is None:
        logger.warning("Rejected Socket.IO location event without valid device credentials.")
        return {
            "ok": False,
            "status": 403,
            "error": "Vincula una cuenta Django activa y aprobada.",
        }
    if not isinstance(payload, dict):
        logger.warning("Rejected Socket.IO location event with a non-object payload.")
        return {
            "ok": False,
            "status": 400,
            "error": "La telemetría debe ser un objeto JSON.",
        }
    try:
        result = await database_sync_to_async(ingest_mobile_telemetry)(
            credential,
            payload,
        )
    except TelemetryInputError as error:
        logger.warning("Rejected Socket.IO location event: %s", error)
        return {"ok": False, "status": 400, "error": str(error)}

    logger.info(
        "Accepted Socket.IO location event (duplicate=%s).",
        result["duplicate"],
    )
    channel_layer = get_channel_layer()
    if channel_layer is None:
        raise RuntimeError("The dashboard channel layer is unavailable.")
    await channel_layer.group_send(
        "dashboard_telemetry",
        telemetry_dashboard_event(result),
    )
    return {
        "ok": True,
        "duplicate": result["duplicate"],
        "eventId": result["point"]["eventId"],
        "gpsDistanceKm": result["snapshot"]["gpsDistanceKm"],
    }
