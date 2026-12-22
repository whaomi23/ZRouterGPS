from django.urls import path

from rest_framework_simplejwt.views import TokenRefreshView as SimpleJWTTokenRefreshView

from .views import LoginView, ProfileView, ZRouterReportListCreateView


app_name = "zrouter_api"

urlpatterns = [
    path("login/", LoginView.as_view(), name="login"),
    path("perfil/", ProfileView.as_view(), name="perfil"),
    path("zrouter/reporte/", ZRouterReportListCreateView.as_view(), name="reporte"),
    path("zrouter/reportes/", ZRouterReportListCreateView.as_view(), name="reportes"),
    path("token/refresh/", SimpleJWTTokenRefreshView.as_view(), name="token_refresh"),
]
