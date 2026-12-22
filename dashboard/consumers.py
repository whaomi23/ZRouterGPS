from channels.db import database_sync_to_async
from channels.generic.websocket import AsyncJsonWebsocketConsumer

from .telemetry import (
    TelemetryInputError,
    authenticate_mobile_device_token,
    ingest_mobile_telemetry,
)


def _authorization_token(scope):
    headers = dict(scope.get("headers", ()))
    raw_header = headers.get(b"authorization", b"").decode("latin-1").strip()
    scheme, separator, token = raw_header.partition(" ")
    if separator != " " or scheme.lower() != "bearer":
        return ""
    return token.strip()


def telemetry_dashboard_event(result):
    return {
        "type": "telemetry.update",
        "payload": {
            "type": "telemetry_update",
            "device": result["snapshot"],
            "point": result["point"],
        },
    }


class MobileTelemetryConsumer(AsyncJsonWebsocketConsumer):
    async def connect(self):
        token = _authorization_token(self.scope)
        self.credential = await database_sync_to_async(
            authenticate_mobile_device_token
        )(token)
        if self.credential is None:
            await self.close(code=4401)
            return

        await self.accept()
        await self.send_json({"type": "ready", "deviceId": self.credential.device_id})

    async def receive_json(self, content, **kwargs):
        event_id = content.get("eventId") if isinstance(content, dict) else None
        try:
            result = await database_sync_to_async(ingest_mobile_telemetry)(
                self.credential,
                content,
            )
        except TelemetryInputError as error:
            await self.send_json({
                "type": "error",
                "eventId": event_id,
                "message": str(error),
            })
            return

        await self.send_json({
            "type": "ack",
            "eventId": result["point"]["eventId"],
            "ok": True,
            "duplicate": result["duplicate"],
            "gpsDistanceKm": result["snapshot"]["gpsDistanceKm"],
        })
        if not result["duplicate"]:
            await self.channel_layer.group_send(
                "dashboard_telemetry",
                telemetry_dashboard_event(result),
            )

    async def telemetry_update(self, event):
        await self.send_json(event["payload"])


class DashboardTelemetryConsumer(AsyncJsonWebsocketConsumer):
    async def connect(self):
        user = self.scope.get("user")
        if not user or not user.is_authenticated or not user.is_active or not user.is_staff:
            await self.close(code=4403)
            return
        await self.channel_layer.group_add("dashboard_telemetry", self.channel_name)
        await self.accept()
        await self.send_json({"type": "ready"})

    async def disconnect(self, close_code):
        await self.channel_layer.group_discard("dashboard_telemetry", self.channel_name)

    async def receive_json(self, content, **kwargs):
        await self.send_json({"type": "error", "message": "El panel solo recibe telemetría."})

    async def telemetry_update(self, event):
        await self.send_json(event["payload"])
