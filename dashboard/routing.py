from django.urls import path

from .consumers import DashboardTelemetryConsumer, MobileTelemetryConsumer


websocket_urlpatterns = [
    path("ws/mobile/telemetry/", MobileTelemetryConsumer.as_asgi()),
    path("ws/dashboard/telemetry/", DashboardTelemetryConsumer.as_asgi()),
]
