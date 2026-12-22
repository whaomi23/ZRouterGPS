import os

from django.core.asgi import get_asgi_application
import socketio


os.environ.setdefault("DJANGO_SETTINGS_MODULE", "zrouter_project.settings")

django_asgi_application = get_asgi_application()

from channels.auth import AuthMiddlewareStack
from channels.routing import ProtocolTypeRouter, URLRouter
from channels.security.websocket import AllowedHostsOriginValidator

from dashboard.routing import websocket_urlpatterns
from dashboard.socketio_server import socketio_server


django_application = ProtocolTypeRouter(
    {
        "http": django_asgi_application,
        "websocket": AllowedHostsOriginValidator(
            AuthMiddlewareStack(URLRouter(websocket_urlpatterns))
        ),
    }
)
application = socketio.ASGIApp(
    socketio_server,
    other_asgi_app=django_application,
    socketio_path="socket.io",
)
