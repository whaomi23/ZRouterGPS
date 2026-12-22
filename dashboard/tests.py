import io
import os
import tempfile
import zipfile
from datetime import timedelta
from uuid import uuid4

from django.contrib.auth import get_user_model
from django.core.files.base import ContentFile
from django.core.files.uploadedfile import SimpleUploadedFile
from django.test import Client, TestCase, override_settings
from django.urls import reverse
from django.utils import timezone

from .models import (
    OperatorChatAttachment,
    OperatorChatConversation,
    OperatorChatMessage,
    OperatorRegistrationRecord,
    TeamChatAttachment,
    TeamChatMessage,
    ZRouterReport,
)
from .repositories import get_dashboard


class OperatorRegistrationTests(TestCase):
    def setUp(self):
        media_directory = tempfile.TemporaryDirectory()
        self.addCleanup(media_directory.cleanup)
        self.enterContext(override_settings(MEDIA_ROOT=media_directory.name))

    def test_registration_form_includes_mobile_layout_and_file_upload_styles(self):
        response = self.client.get(reverse("dashboard:registration"))

        self.assertContains(response, "sm:px-6 sm:py-8")
        self.assertContains(response, "z-registration-file")
        self.assertContains(response, "z-registration-date")
        self.assertContains(response, "z-registration-select")
        self.assertContains(response, "login.css?v=calendar-1")

    def test_registration_form_has_progressive_steps_and_navigation(self):
        response = self.client.get(reverse("dashboard:registration"))

        self.assertContains(response, "data-registration-wizard")
        self.assertEqual(response.content.count(b"data-registration-step>"), 4)
        self.assertContains(response, "data-registration-progressbar")
        self.assertContains(response, "data-registration-previous")
        self.assertContains(response, "data-registration-next")
        self.assertContains(response, "Enviar solicitud")
        self.assertContains(response, "registration-wizard.js?v=phases-1")

    def registration_data(self, email="operator@example.com"):
        return {
            "first_name": "Ana",
            "last_name": "López",
            "date_of_birth": "1990-04-12",
            "phone": "+52 55 1234 5678",
            "email": email,
            "password1": "Strong-Password-2026!",
            "password2": "Strong-Password-2026!",
            "role": "trailer_operator",
            "company": "Logística MX",
            "employee_number": "EMP-100",
            "license_number": "LIC-2026",
            "curp": "ABCD010101HDFXXX09",
            "rfc": "ABC010101AA1",
            "ine_identifier": "INE123456789012",
            "address": "Av. Central 123",
            "neighborhood": "Centro",
            "municipality": "Ciudad de México",
            "state": "Ciudad de México",
            "postal_code": "06000",
            "privacy_consent": "on",
        }

    def registration_files(self):
        return {
            "ine_document": SimpleUploadedFile("ine.pdf", b"%PDF-1.4 INE", content_type="application/pdf"),
            "license_document": SimpleUploadedFile("license.pdf", b"%PDF-1.4 license", content_type="application/pdf"),
            "photo": SimpleUploadedFile("photo.png", b"\x89PNG\r\n\x1a\nphoto", content_type="image/png"),
            "additional_documents": [
                SimpleUploadedFile("extra.pdf", b"%PDF-1.4 extra", content_type="application/pdf"),
                SimpleUploadedFile("extra-2.png", b"\x89PNG\r\n\x1a\nextra", content_type="image/png"),
            ],
        }

    def create_registration(self, email="operator@example.com"):
        data = self.registration_data(email)
        data.update(self.registration_files())
        return self.client.post(
            reverse("dashboard:registration"),
            data,
        )

    def create_reviewer(self):
        reviewer, created = get_user_model().objects.get_or_create(
            username="reviewer",
            defaults={"is_staff": True},
        )
        if created:
            reviewer.set_password("reviewer-password")
            reviewer.save(update_fields=("password",))
        self.client.force_login(reviewer)
        return reviewer

    def test_registration_creates_pending_inactive_account_and_private_documents(self):
        response = self.create_registration()

        self.assertEqual(response.status_code, 200)
        self.assertTemplateUsed(response, "dashboard/registration_submitted.html")
        registration = OperatorRegistrationRecord.objects.get(user__email="operator@example.com")
        self.assertEqual(registration.status, OperatorRegistrationRecord.STATUS_PENDING)
        self.assertFalse(registration.user.is_active)
        self.assertEqual(registration.additional_documents.count(), 2)
        self.assertTrue(registration.privacy_consent)
        login = self.client.post(
            reverse("dashboard:login"),
            {"identifier": "operator@example.com", "password": "Strong-Password-2026!"},
        )
        self.assertEqual(login.status_code, 400)

    def test_registration_rejects_mismatched_password_and_invalid_file_signature(self):
        data = self.registration_data()
        data["password2"] = "a-different-password"
        files = self.registration_files()
        files["photo"] = SimpleUploadedFile("photo.png", b"not a PNG")
        data.update(files)

        response = self.client.post(reverse("dashboard:registration"), data)

        self.assertEqual(response.status_code, 400)
        self.assertContains(response, "Las contraseñas no coinciden", status_code=400)
        self.assertContains(response, "El contenido del archivo no coincide", status_code=400)
        self.assertFalse(get_user_model().objects.filter(email="operator@example.com").exists())

    def test_registration_requires_privacy_consent_and_unique_email(self):
        first_response = self.create_registration()
        self.assertEqual(first_response.status_code, 200)
        duplicate_response = self.create_registration()
        self.assertEqual(duplicate_response.status_code, 400)
        self.assertContains(duplicate_response, "Ya existe una cuenta o solicitud", status_code=400)
        self.assertEqual(OperatorRegistrationRecord.objects.count(), 1)

        data = self.registration_data(email="no-consent@example.com")
        data.pop("privacy_consent")
        data.update(self.registration_files())
        response = self.client.post(
            reverse("dashboard:registration"),
            data,
        )
        self.assertEqual(response.status_code, 400)
        self.assertFalse(get_user_model().objects.filter(email="no-consent@example.com").exists())

    def test_only_staff_can_review_or_download_registration_documents(self):
        self.create_registration()
        registration = OperatorRegistrationRecord.objects.get(user__email="operator@example.com")

        response = self.client.get(reverse("dashboard:registration_review_list"))
        self.assertRedirects(
            response,
            f"{reverse('dashboard:login')}?next={reverse('dashboard:registration_review_list')}",
            fetch_redirect_response=False,
        )
        response = self.client.get(
            reverse(
                "dashboard:registration_document",
                args=(registration.pk, "ine_document", 0),
            )
        )
        self.assertEqual(response.status_code, 302)

        self.create_reviewer()
        response = self.client.get(reverse("dashboard:registration_review", args=(registration.pk,)))
        self.assertEqual(response.status_code, 200)
        self.assertContains(response, "CURP")
        self.assertContains(response, "descarga protegida")
        download = self.client.get(
            reverse(
                "dashboard:registration_document",
                args=(registration.pk, "ine_document", 0),
            )
        )
        self.assertEqual(download.status_code, 200)
        self.assertTrue(download["Content-Disposition"].startswith("attachment;"))
        list(download.streaming_content)
        download.close()

    def test_staff_approval_enables_login_but_rejection_keeps_account_inactive(self):
        self.create_registration()
        approved = OperatorRegistrationRecord.objects.get(user__email="operator@example.com")
        self.create_reviewer()
        response = self.client.post(
            reverse("dashboard:registration_review", args=(approved.pk,)),
            {"action": "approved"},
        )
        self.assertRedirects(response, reverse("dashboard:registration_review_list"))
        approved.refresh_from_db()
        self.assertEqual(approved.status, OperatorRegistrationRecord.STATUS_APPROVED)
        self.assertTrue(approved.user.is_active)

        self.client.logout()
        login = self.client.post(
            reverse("dashboard:login"),
            {"identifier": "operator@example.com", "password": "Strong-Password-2026!"},
        )
        self.assertRedirects(login, reverse("dashboard:inicio"))

        self.client.logout()
        self.create_registration(email="rejected@example.com")
        rejected = OperatorRegistrationRecord.objects.get(user__email="rejected@example.com")
        self.create_reviewer()
        response = self.client.post(
            reverse("dashboard:registration_review", args=(rejected.pk,)),
            {"action": "rejected", "review_notes": "No coincide la documentación."},
        )
        self.assertRedirects(response, reverse("dashboard:registration_review_list"))
        rejected.refresh_from_db()
        self.assertEqual(rejected.status, OperatorRegistrationRecord.STATUS_REJECTED)
        self.assertFalse(rejected.user.is_active)


class DashboardPanelTests(TestCase):
    def test_each_panel_has_its_own_page(self):
        panels = {
            "inicio": ("dashboard:inicio", "Inicio"),
            "usuarios": ("dashboard:usuarios", "Usuarios"),
            "sesiones": ("dashboard:sesiones", "Sesiones"),
            "websockets": ("dashboard:websockets", "WebSockets"),
            "soporte": ("dashboard:soporte", "Soporte"),
            "organizacion": ("dashboard:organizacion", "Organización"),
            "programacion": ("dashboard:programacion", "Programación"),
            "seguridad": ("dashboard:seguridad", "Seguridad"),
            "configuracion": ("dashboard:configuracion", "Configuración"),
        }

        for panel_id, (route_name, title) in panels.items():
            with self.subTest(panel=panel_id):
                if panel_id == "websockets":
                    reviewer = get_user_model().objects.create_user(
                        username="telemetry-reviewer",
                        password="reviewer-password",
                        is_staff=True,
                    )
                    self.client.force_login(reviewer)
                response = self.client.get(reverse(route_name))
                self.assertEqual(response.status_code, 200)
                self.assertTemplateUsed(response, "dashboard/command_center.html")
                self.assertEqual(
                    response.context["panel_template"],
                    f"dashboard/panels/{panel_id}.html",
                )
                self.assertEqual(response.context["active_panel"], panel_id)
                self.assertEqual(response.context["panel_title"], title)
                self.assertContains(response, title)
                if panel_id not in ("inicio", "usuarios", "websockets"):
                    self.assertContains(response, f'data-inline-icon="{panel_id}"')
                if panel_id == "websockets":
                    self.assertContains(response, "data-telemetry-dashboard")
                    for expected in (
                        "cdn.jsdelivr.net/npm/@thesvg/ui/dist/svg/server/depth.svg",
                        "cdn.jsdelivr.net/npm/@thesvg/ui/dist/svg/cloud/glass-outline.svg",
                        "cdn.jsdelivr.net/npm/@thesvg/ui/dist/svg/battery/glass-outline.svg",
                        "cdn.jsdelivr.net/npm/@thesvg/ui/dist/svg/thermometer/depth.svg",
                        "cdn.jsdelivr.net/npm/@thesvg/ui/dist/svg/gauge/depth.svg",
                        "cdn.jsdelivr.net/npm/@thesvg/ui/dist/svg/map-pin/depth.svg",
                        "cdn.jsdelivr.net/npm/@thesvg/ui/dist/svg/wheel-odometry/depth.svg",
                        "cdn.jsdelivr.net/npm/@thesvg/ui/dist/svg/droplets/depth.svg",
                        "cdn.jsdelivr.net/npm/@thesvg/ui/dist/svg/sensor-node/depth.svg",
                        "cdn.jsdelivr.net/npm/@thesvg/ui/dist/svg/event-stream/depth.svg",
                        "Telemetría en vivo",
                        "Android envía por Socket.IO cada 5 s · ubicación, velocidad, distancia GPS, clima, humedad y batería",
                        "Dispositivos recibidos",
                        "Última velocidad",
                        "0.00 km",
                        "Esperando telemetría en vivo de un dispositivo.",
                        "Distribución",
                    ):
                        self.assertContains(response, expected)
                    self.client.logout()

    def test_websockets_panel_requires_staff_access(self):
        response = self.client.get(reverse("dashboard:websockets"))

        self.assertRedirects(
            response,
            reverse("dashboard:login"),
            fetch_redirect_response=False,
        )

    def test_command_center_includes_original_design_and_model_data(self):
        response = self.client.get(reverse("dashboard:inicio"))

        self.assertContains(response, "dashboard/commandcenter/css/components.css")
        self.assertContains(response, "dashboard/commandcenter/js/map.js")
        self.assertContains(response, "Estado del Sistema")
        self.assertContains(response, "Mapa de Operaciones")
        self.assertContains(response, 'id="operationsMapGlobe"')
        self.assertContains(response, "https://cdn.amcharts.com/lib/5/map.js")
        self.assertContains(response, "https://cdn.amcharts.com/lib/5/themes/ResponsiveMax.js")
        self.assertNotContains(response, "operationsMapSvg")
        self.assertNotContains(response, "<style")
        self.assertNotContains(response, "function renderView()")
        self.assertContains(response, "dashboardInitialState")
        self.assertContains(response, "data-kpi-chart=\"vehicles\"")
        self.assertContains(response, "dashboard/commandcenter/js/charts.js")
        self.assertContains(response, "POSTGRESQL · 24 H")
        self.assertNotContains(response, "LIVE · DEMO")
        self.assertNotContains(response, "Datos de demostración")
        self.assertNotContains(response, "data-chat-open")
        self.assertNotContains(response, "Chat del equipo")
        self.assertContains(response, "data-nav-icon=\"inicio\"")
        self.assertContains(response, "data-nav-icon=\"websockets\"")
        self.assertContains(response, "dashboard/commandcenter/js/core.js")
        self.assertEqual(
            response.context["initial_state"]["operation"]["folio"],
            "#TRK-9824X",
        )

    def test_home_activity_chart_uses_persisted_reports_and_respects_user_scope(self):
        user_model = get_user_model()
        operator = user_model.objects.create_user(
            username="chart-operator",
            password="operator-password",
        )
        other_operator = user_model.objects.create_user(
            username="chart-other-operator",
            password="operator-password",
        )
        admin = user_model.objects.create_user(
            username="chart-admin",
            password="admin-password",
            is_staff=True,
        )
        now = timezone.now()
        ZRouterReport.objects.create(
            user=operator,
            device_id="operator-device",
            recorded_at=now - timedelta(minutes=10),
        )
        ZRouterReport.objects.create(
            user=other_operator,
            device_id="other-device",
            recorded_at=now - timedelta(minutes=10),
        )
        ZRouterReport.objects.create(
            user=operator,
            device_id="old-device",
            recorded_at=now - timedelta(hours=25),
        )

        self.client.force_login(operator)
        operator_response = self.client.get(reverse("dashboard:inicio"))
        operator_state = operator_response.context["initial_state"]
        self.assertEqual(operator_state["activityReportCount"], 1)
        self.assertEqual(sum(point["value"] for point in operator_state["activity24h"]), 1)
        self.assertEqual(sum(operator_state["kpiSeries"]["vehicles"]), 1)
        self.assertEqual(operator_state["kpiSeries"]["users"], [])

        self.client.force_login(admin)
        admin_response = self.client.get(reverse("dashboard:inicio"))
        admin_state = admin_response.context["initial_state"]
        self.assertEqual(admin_state["activityReportCount"], 2)
        self.assertEqual(sum(point["value"] for point in admin_state["activity24h"]), 2)
        self.assertEqual(sum(admin_state["kpiSeries"]["vehicles"]), 2)

        anonymous_response = Client().get(reverse("dashboard:inicio"))
        anonymous_state = anonymous_response.context["initial_state"]
        self.assertEqual(anonymous_state["activity24h"], [])
        self.assertEqual(anonymous_state["activityReportCount"], 0)

    def test_command_center_shows_real_database_users_only_to_staff(self):
        admin_user = get_user_model().objects.create_user(
            username="home-admin",
            password="admin-password",
            is_staff=True,
        )
        real_user = get_user_model().objects.create_user(
            username="real-user@example.com",
            email="real-user@example.com",
            password="strong-user-password",
        )
        self.client.force_login(admin_user)

        response = self.client.get(reverse("dashboard:inicio"))

        self.assertContains(response, "Usuarios registrados")
        self.assertContains(response, real_user.email)
        self.assertEqual(response.context["database_user_count"], 2)
        user_kpi = next(card for card in response.context["kpi_cards"] if card["id"] == "users")
        self.assertEqual(user_kpi["value"], 2)
        self.assertEqual(response.context["operator"]["name"], "home-admin")

        anonymous_response = Client().get(reverse("dashboard:inicio"))
        self.assertNotContains(anonymous_response, real_user.email)
        self.assertContains(anonymous_response, "Iniciar sesión de administrador")
        anonymous_user_kpi = next(
            card
            for card in anonymous_response.context["kpi_cards"]
            if card["id"] == "users"
        )
        self.assertEqual(anonymous_user_kpi["value"], "—")

    def test_users_panel_contains_operator_chat(self):
        response = self.client.get(reverse("dashboard:usuarios"))

        self.assertContains(response, "Crear usuario")
        self.assertContains(response, "datos de demostración")
        self.assertContains(response, "bi-people-fill")
        self.assertContains(response, "bi-person-vcard-fill")
        self.assertContains(response, "bi-person-check-fill")
        self.assertContains(response, "Abrir chat")
        self.assertContains(response, "icon-3d")
        self.assertContains(response, "tone-lime")
        self.assertContains(response, "tone-signal")
        self.assertContains(
            response,
            f'href="{reverse("dashboard:chat_operador")}"',
        )
        self.assertNotContains(response, "data-chat-contact-code")
        self.assertNotContains(response, "data-operator-chat-page")
        self.assertNotContains(response, "operator-chat.js")

    def test_staff_can_create_user_from_the_users_panel(self):
        admin_user = get_user_model().objects.create_user(
            username="staff-admin",
            password="admin-password",
            is_staff=True,
        )
        self.client.force_login(admin_user)

        panel_response = self.client.get(reverse("dashboard:usuarios"))
        self.assertContains(panel_response, "Crear usuario")
        self.assertContains(panel_response, "Total usuarios")
        self.assertContains(panel_response, "Usuarios activos")
        self.assertContains(panel_response, "Superusuarios")
        self.assertContains(panel_response, "Último registro")
        self.assertContains(panel_response, "data-user-table")
        self.assertContains(
            panel_response,
            "dashboard/commandcenter/icons/user-silhouette-glassmorphic.svg",
        )

        response = self.client.post(
            reverse("dashboard:dashboard_user_create"),
            {
                "email": "new-operator@example.com",
                "password1": "Strong-Password-2026!",
                "password2": "Strong-Password-2026!",
            },
        )

        self.assertRedirects(response, reverse("dashboard:usuarios"))
        created_user = get_user_model().objects.get(email="new-operator@example.com")
        self.assertEqual(created_user.username, "new-operator@example.com")
        self.assertTrue(created_user.is_active)
        self.assertTrue(created_user.check_password("Strong-Password-2026!"))
        self.assertNotEqual(created_user.password, "Strong-Password-2026!")
        self.assertContains(
            self.client.get(reverse("dashboard:usuarios")),
            "new-operator@example.com",
        )

    def test_staff_can_edit_user_but_cannot_grant_staff_access(self):
        admin_user = get_user_model().objects.create_user(
            username="staff-admin",
            password="admin-password",
            is_staff=True,
        )
        target = get_user_model().objects.create_user(
            username="old-operator@example.com",
            email="old-operator@example.com",
            password="operator-password",
        )
        self.client.force_login(admin_user)
        edit_url = reverse("dashboard:dashboard_user_edit", args=(target.pk,))

        edit_response = self.client.get(edit_url)

        self.assertEqual(edit_response.status_code, 200)
        self.assertNotIn("is_staff", edit_response.context["form"].fields)

        response = self.client.post(
            edit_url,
            {
                "email": "new-operator@example.com",
                "first_name": "Operador",
                "last_name": "Nuevo",
                "is_active": "on",
                "is_staff": "on",
            },
        )

        self.assertRedirects(response, reverse("dashboard:usuarios"))
        target.refresh_from_db()
        self.assertEqual(target.email, "new-operator@example.com")
        self.assertEqual(target.username, "new-operator@example.com")
        self.assertEqual(target.first_name, "Operador")
        self.assertTrue(target.is_active)
        self.assertFalse(target.is_staff)

    def test_staff_can_toggle_user_access_from_the_users_panel(self):
        admin_user = get_user_model().objects.create_user(
            username="staff-admin",
            password="admin-password",
            is_staff=True,
        )
        target = get_user_model().objects.create_user(
            username="paused-operator@example.com",
            email="paused-operator@example.com",
            password="operator-password",
            is_active=False,
        )
        self.client.force_login(admin_user)
        toggle_url = reverse("dashboard:dashboard_user_toggle_status", args=(target.pk,))

        panel_response = self.client.get(reverse("dashboard:usuarios"))
        self.assertContains(
            panel_response,
            "Total usuarios",
        )
        self.assertContains(panel_response, "Registro")
        self.assertContains(panel_response, "data-user-status-filter")
        self.assertContains(panel_response, "Activar")
        self.assertEqual(self.client.get(toggle_url).status_code, 405)

        activate_response = self.client.post(toggle_url)
        self.assertRedirects(activate_response, reverse("dashboard:usuarios"))
        target.refresh_from_db()
        self.assertTrue(target.is_active)

        deactivate_response = self.client.post(toggle_url)
        self.assertRedirects(deactivate_response, reverse("dashboard:usuarios"))
        target.refresh_from_db()
        self.assertFalse(target.is_active)

    def test_dashboard_users_json_requires_staff_and_returns_refresh_data(self):
        endpoint = reverse("dashboard:users_json")
        anonymous_response = Client().get(endpoint)
        self.assertRedirects(
            anonymous_response,
            f"{reverse('dashboard:login')}?next={endpoint}",
            fetch_redirect_response=False,
        )

        admin_user = get_user_model().objects.create_user(
            username="users-api-admin",
            password="admin-password",
            is_staff=True,
        )
        target = get_user_model().objects.create_user(
            username="json-operator@example.com",
            email="json-operator@example.com",
            password="operator-password",
        )
        self.client.force_login(admin_user)

        response = self.client.get(endpoint)

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response["Content-Type"], "application/json")
        payload = response.json()
        self.assertEqual(payload["metrics"]["total"], 2)
        self.assertEqual(payload["metrics"]["active"], 2)
        account = next(user for user in payload["users"] if user["id"] == target.pk)
        self.assertEqual(account["role_label"], "Usuario")
        self.assertEqual(
            account["edit_url"],
            reverse("dashboard:dashboard_user_edit", args=(target.pk,)),
        )
        self.assertTrue(account["can_toggle_status"])
        users_page = self.client.get(reverse("dashboard:usuarios"))
        self.assertContains(users_page, 'id="app-dashboard"')
        self.assertContains(users_page, 'id="dashboardUsers"')
        self.assertContains(users_page, "vue@3.5.13/dist/vue.global.prod.js")
        self.assertContains(users_page, 'name="csrfmiddlewaretoken"')
        self.assertEqual(
            self.client.post(endpoint).status_code,
            405,
        )

    def test_staff_cannot_deactivate_self(self):
        operator_admin = get_user_model().objects.create_superuser(
            username="active-admin",
            password="admin-password",
        )
        self.client.force_login(operator_admin)

        self_response = self.client.post(
            reverse(
                "dashboard:dashboard_user_toggle_status",
                args=(operator_admin.pk,),
            )
        )
        self.assertRedirects(self_response, reverse("dashboard:usuarios"))
        operator_admin.refresh_from_db()
        self.assertTrue(operator_admin.is_active)

    def test_superuser_can_delete_user_and_related_reports_from_users_panel(self):
        media_directory = tempfile.TemporaryDirectory()
        self.addCleanup(media_directory.cleanup)
        self.enterContext(override_settings(MEDIA_ROOT=media_directory.name))
        admin_user = get_user_model().objects.create_superuser(
            username="superuser@example.com",
            email="superuser@example.com",
            password="admin-password",
        )
        target = get_user_model().objects.create_user(
            username="delete-operator@example.com",
            email="delete-operator@example.com",
            password="operator-password",
        )
        report = ZRouterReport.objects.create(
            user=target,
            latitude=19.4,
            longitude=-99.1,
        )
        conversation = OperatorChatConversation.objects.create(
            participant_one=admin_user,
            participant_two=target,
        )
        operator_message = OperatorChatMessage.objects.create(
            conversation=conversation,
            sender=target,
            text="Adjunto de prueba",
        )
        operator_attachment = OperatorChatAttachment.objects.create(
            message=operator_message,
            original_name="operator.png",
            content_type="image/png",
            size=4,
        )
        operator_attachment.file.save(
            "operator.png",
            ContentFile(b"test"),
            save=True,
        )
        operator_attachment_path = operator_attachment.file.path
        team_message = TeamChatMessage.objects.create(
            sender=target,
            client_event_id=uuid4(),
            text="Adjunto de equipo",
        )
        team_attachment = TeamChatAttachment.objects.create(
            message=team_message,
            original_name="team.png",
            content_type="image/png",
            size=4,
        )
        team_attachment.file.save("team.png", ContentFile(b"test"), save=True)
        team_attachment_path = team_attachment.file.path
        self.client.force_login(admin_user)
        delete_url = reverse("dashboard:dashboard_user_delete", args=(target.pk,))

        panel_response = self.client.get(reverse("dashboard:usuarios"))

        self.assertContains(
            panel_response,
            reverse("dashboard:dashboard_user_edit", args=(target.pk,)),
        )
        self.assertContains(panel_response, delete_url)
        self.assertContains(panel_response, "z-user-icon-action is-edit")
        self.assertContains(panel_response, "z-user-icon-action is-delete")
        self.assertEqual(self.client.get(delete_url).status_code, 405)

        with self.captureOnCommitCallbacks(execute=True):
            response = self.client.post(delete_url)

        self.assertRedirects(response, reverse("dashboard:usuarios"))
        self.assertFalse(get_user_model().objects.filter(pk=target.pk).exists())
        self.assertFalse(ZRouterReport.objects.filter(pk=report.pk).exists())
        self.assertFalse(os.path.exists(operator_attachment_path))
        self.assertFalse(os.path.exists(team_attachment_path))

        self.client.post(
            reverse("dashboard:dashboard_user_delete", args=(admin_user.pk,))
        )
        self.assertTrue(get_user_model().objects.filter(pk=admin_user.pk).exists())

    def test_non_staff_cannot_create_dashboard_users(self):
        response = self.client.post(
            reverse("dashboard:dashboard_user_create"),
            {
                "email": "blocked@example.com",
                "password1": "Strong-Password-2026!",
                "password2": "Strong-Password-2026!",
            },
        )

        self.assertRedirects(
            response,
            f"{reverse('dashboard:login')}?next={reverse('dashboard:dashboard_user_create')}",
            fetch_redirect_response=False,
        )
        self.assertFalse(get_user_model().objects.filter(email="blocked@example.com").exists())

        regular_user = get_user_model().objects.create_user(
            username="regular@example.com",
            email="regular@example.com",
            password="regular-password",
        )
        self.client.force_login(regular_user)
        forbidden_response = self.client.get(reverse("dashboard:dashboard_user_create"))
        self.assertEqual(forbidden_response.status_code, 403)

    def test_users_panel_contains_trip_assignment_form(self):
        response = self.client.get(reverse("dashboard:usuarios"))
        assignment_url = reverse("dashboard:asignar_viaje", args=("OP-8912",))

        self.assertContains(response, "Asignar viaje")
        self.assertContains(response, f'href="{assignment_url}"')
        self.assertContains(response, "data-trip-assignment-user-code=\"OP-8912\"")
        self.assertNotContains(response, "data-trip-assignment-dialog")
        self.assertNotContains(response, "name=\"departure_at\"")
        self.assertContains(response, "trip-assignment.js")

    def test_trip_assignment_has_a_dedicated_page_for_the_selected_operator(self):
        response = self.client.get(
            reverse("dashboard:asignar_viaje", args=("OP-8912",))
        )

        self.assertEqual(response.status_code, 200)
        self.assertTemplateUsed(response, "dashboard/command_center.html")
        self.assertEqual(response.context["active_panel"], "usuarios")
        self.assertEqual(
            response.context["panel_template"],
            "dashboard/panels/asignar_viaje.html",
        )
        self.assertEqual(response.context["assignment_user"]["name"], "Juan Pérez")
        self.assertContains(response, "data-trip-assignment-form")
        self.assertContains(response, "name=\"origin\"")
        self.assertContains(response, "name=\"destination\"")
        self.assertContains(response, "name=\"departure_at\"")
        self.assertContains(response, "name=\"arrival_at\"")
        self.assertContains(response, "name=\"phone\"")
        self.assertContains(response, "name=\"health_status\"")
        self.assertNotContains(response, "data-trip-assignment-dialog")
        self.assertContains(response, "Volver a usuarios")

        missing_operator = self.client.get(
            reverse("dashboard:asignar_viaje", args=("OP-0000",))
        )
        self.assertEqual(missing_operator.status_code, 404)

    def test_operator_chat_page_requires_an_approved_account(self):
        response = self.client.get(reverse("dashboard:chat_operador"))

        self.assertEqual(response.status_code, 403)
        self.assertContains(response, "cuenta autorizada", status_code=403)
        self.assertNotContains(response, "data-operator-chat-page", status_code=403)
        self.assertNotContains(response, "operator-chat.js", status_code=403)

    def test_non_chat_panels_do_not_render_chat_interface(self):
        response = self.client.get(reverse("dashboard:sesiones"))

        self.assertNotContains(response, "operator-chat.js")
        self.assertNotContains(response, "data-operator-chat-page")

    def test_unknown_panel_returns_not_found(self):
        response = self.client.get("/panel-inexistente/")
        self.assertEqual(response.status_code, 404)

    def test_demo_data_is_isolated_between_requests(self):
        first_dashboard = get_dashboard()
        second_dashboard = get_dashboard()

        self.assertIsNot(first_dashboard, second_dashboard)
        self.assertEqual(second_dashboard.operation.folio, "#TRK-9824X")

    def test_login_page_renders_3d_zrouter_screen(self):
        response = self.client.get(reverse("dashboard:login"))
        self.assertEqual(response.status_code, 200)
        self.assertTemplateUsed(response, "dashboard/login.html")
        self.assertContains(response, "Zrouter GPS")
        self.assertContains(response, "Iniciar Sesión")
        self.assertContains(response, "Entrar al Sistema")
        self.assertContains(response, "dashboard/img/login-bg.jpg")
        self.assertContains(response, "dashboard/img/zrouter-logo.png")
        self.assertContains(response, "dashboard/login/css/login.css")
        self.assertContains(response, "dashboard/login/js/login.js")
        self.assertNotContains(response, "<style")
        self.assertNotContains(response, "function togglePasswordVisibility")
        self.assertContains(response, "Nodos y Conexiones GPS")

    def test_login_post_redirects_to_dashboard_and_remembers_operator(self):
        get_user_model().objects.create_user(
            username="carlos.mendez@zrouter.com",
            email="carlos.mendez@zrouter.com",
            password="zrouter2026",
            is_active=True,
        )
        response = self.client.post(
            reverse("dashboard:login"),
            {
                "identifier": "carlos.mendez@zrouter.com",
                "password": "zrouter2026",
                "remember": "1",
            },
        )
        self.assertRedirects(response, reverse("dashboard:inicio"))
        self.assertEqual(
            response.cookies["zrouter_remember_id"].value,
            "carlos.mendez@zrouter.com",
        )

    def test_login_post_rejects_empty_or_short_credentials(self):
        response = self.client.post(
            reverse("dashboard:login"),
            {"identifier": "", "password": ""},
        )
        self.assertEqual(response.status_code, 400)
        self.assertContains(
            response,
            "Ingresa tu usuario o correo electrónico y tu contraseña.",
            status_code=400,
        )

    def test_logout_clears_session_and_redirects_to_login(self):
        get_user_model().objects.create_user(
            username="juan.perez@zrouter.com",
            email="juan.perez@zrouter.com",
            password="zrouter2026",
            is_active=True,
        )
        self.client.post(
            reverse("dashboard:login"),
            {"identifier": "juan.perez@zrouter.com", "password": "zrouter2026"},
        )
        response = self.client.get(reverse("dashboard:logout"))
        self.assertRedirects(response, reverse("dashboard:login"))
        self.assertNotIn("zrouter_operator", self.client.session)


class OperatorChatTests(TestCase):
    def setUp(self):
        media_directory = tempfile.TemporaryDirectory()
        self.addCleanup(media_directory.cleanup)
        self.enterContext(override_settings(MEDIA_ROOT=media_directory.name))

        user_model = get_user_model()
        self.alice = user_model.objects.create_user(
            username="ana@example.com",
            email="ana@example.com",
            first_name="Ana",
            last_name="López",
            password="test-password",
        )
        self.bob = user_model.objects.create_user(
            username="bruno@example.com",
            email="bruno@example.com",
            first_name="Bruno",
            last_name="Díaz",
            password="test-password",
        )
        self.charlie = user_model.objects.create_user(
            username="carlos@example.com",
            email="carlos@example.com",
            first_name="Carlos",
            last_name="Reyes",
            password="test-password",
            is_active=False,
        )
        self.diana = user_model.objects.create_user(
            username="diana@example.com",
            email="diana@example.com",
            first_name="Diana",
            last_name="Soto",
            password="test-password",
        )
        self._create_registration(self.alice, "EMP-101")
        self._create_registration(self.bob, "EMP-102")
        self._create_registration(
            self.charlie,
            "EMP-103",
            status=OperatorRegistrationRecord.STATUS_PENDING,
        )
        self._create_registration(self.diana, "EMP-104")
        self.client.force_login(self.alice)
        self.bob_client = Client()
        self.bob_client.force_login(self.bob)
        self.diana_client = Client()
        self.diana_client.force_login(self.diana)

    def _create_registration(self, user, employee_number, status=OperatorRegistrationRecord.STATUS_APPROVED):
        return OperatorRegistrationRecord.objects.create(
            user=user,
            date_of_birth="1990-01-01",
            phone="+525512345678",
            role="trailer_operator",
            company="Zrouter",
            employee_number=employee_number,
            license_number=f"LIC-{employee_number}",
            curp="ABCD010101HDFXXX09",
            rfc="ABC010101AA1",
            ine_identifier=f"INE-{employee_number}",
            address="Av. Central 1",
            neighborhood="Centro",
            municipality="Ciudad de México",
            state="Ciudad de México",
            postal_code="06000",
            privacy_consent=True,
            status=status,
        )

    def test_approved_users_can_open_chat_and_receive_server_messages(self):
        page = self.client.get(reverse("dashboard:chat_operador"))
        self.assertEqual(page.status_code, 200)
        self.assertEqual(page.context["chat_contact"]["name"], "Bruno Díaz")
        self.assertContains(page, "data-chat-send-url")
        self.assertContains(page, "data-chat-filter")
        self.assertContains(page, "data-chat-contact-list")
        self.assertContains(page, "data-chat-attachments")
        self.assertContains(page, "data-chat-character-count")
        self.assertContains(page, "chat-avatar-chat-badge")
        self.assertContains(page, "data-chat-avatar-initial")
        self.assertContains(page, 'aria-label="Ocultar conversación solo para ti"')
        self.assertNotContains(page, "<dialog")

        selected_chat_url = reverse("dashboard:chat_contact", args=(self.bob.pk,))
        selected_chat = self.client.get(selected_chat_url)
        self.assertEqual(selected_chat.status_code, 200)
        self.assertEqual(selected_chat.context["chat_contact"]["id"], self.bob.pk)
        self.assertContains(
            selected_chat,
            f'data-chat-api-url="{reverse("dashboard:operator_chat_messages", args=(self.bob.pk,))}"',
        )
        self.assertContains(selected_chat, f'data-chat-page-url="{selected_chat_url}"')
        self.assertEqual(
            self.client.get(
                reverse("dashboard:chat_contact", args=(self.charlie.pk,))
            ).status_code,
            404,
        )

        sent = self.client.post(
            reverse("dashboard:operator_chat_send", args=(self.bob.pk,)),
            {"message": "Mensaje desde el servidor"},
        )
        self.assertEqual(sent.status_code, 201)
        message_id = sent.json()["message"]["id"]
        received = self.bob_client.get(
            reverse("dashboard:operator_chat_messages", args=(self.alice.pk,))
        )
        self.assertEqual(received.status_code, 200)
        self.assertEqual(received.json()["messages"][0]["text"], "Mensaje desde el servidor")

        edited = self.client.post(
            reverse("dashboard:operator_chat_edit_message", args=(message_id,)),
            {"message": "Mensaje actualizado"},
        )
        self.assertEqual(edited.status_code, 200)
        self.assertEqual(edited.json()["message"]["text"], "Mensaje actualizado")
        self.assertEqual(
            self.bob_client.post(
                reverse("dashboard:operator_chat_edit_message", args=(message_id,)),
                {"message": "No autorizado"},
            ).status_code,
            404,
        )

        deleted = self.client.post(
            reverse("dashboard:operator_chat_delete_message", args=(message_id,))
        )
        self.assertEqual(deleted.status_code, 200)
        self.assertEqual(
            self.bob_client.get(
                reverse("dashboard:operator_chat_messages", args=(self.alice.pk,))
            ).json()["messages"],
            [],
        )

    def test_home_active_user_cards_open_the_shared_team_chat(self):
        response = self.client.get(reverse("dashboard:inicio"))

        self.assertEqual(response.status_code, 200)
        self.assertContains(response, 'aria-label="Accesos rápidos a chats de cuentas activas"')
        self.assertNotContains(response, "home-chat-available-badge")
        self.assertNotContains(response, "Operadores disponibles")
        self.assertContains(response, "home-chat-operator-card")
        self.assertContains(response, "home-chat-operator-avatar-frame")
        self.assertContains(response, "Disponible para chat")
        self.assertContains(response, "Desliza o usa las flechas")
        self.assertContains(response, "data-home-operator-prev")
        self.assertContains(response, "data-home-operator-next")
        self.assertEqual(response.content.count(b'class="home-chat-operator-card"'), 2)
        self.assertContains(response, "home-chat-story-comm")
        self.assertContains(response, "z-mosaic-panel")
        self.assertContains(
            response,
            f'href="{reverse("dashboard:chat_equipo")}"',
        )
        self.assertNotContains(
            response,
            f'href="{reverse("dashboard:chat_contact", args=(self.bob.pk,))}"',
        )
        self.assertContains(response, f'data-home-chat-user="{self.bob.pk}"')
        self.assertContains(response, 'aria-label="Abrir chat del equipo desde la tarjeta de Bruno Díaz"')
        self.assertNotContains(
            response,
            f'href="{reverse("dashboard:chat_contact", args=(self.charlie.pk,))}"',
        )

    def test_home_omits_carousel_controls_when_only_one_chat_operator_is_available(self):
        self.diana.is_active = False
        self.diana.save(update_fields=["is_active"])

        response = self.client.get(reverse("dashboard:inicio"))

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.content.count(b'class="home-chat-operator-card"'), 1)
        self.assertNotContains(response, "data-home-operator-toolbar")
        self.assertNotContains(response, "data-home-operator-prev")
        self.assertNotContains(response, "data-home-operator-next")

    def test_approved_accounts_have_chat_links_and_anonymous_users_do_not(self):
        target_url = reverse("dashboard:chat_contact", args=(self.bob.pk,))
        home = self.client.get(reverse("dashboard:inicio"))
        users = self.client.get(reverse("dashboard:usuarios"))
        self.assertContains(home, f'href="{target_url}"')
        self.assertContains(users, f'href="{target_url}"')

        anonymous = Client()
        self.assertNotContains(anonymous.get(reverse("dashboard:inicio")), "Chat del equipo")
        self.assertNotContains(anonymous.get(reverse("dashboard:usuarios")), "Chat compartido")

    def test_staff_users_page_shows_chat_buttons_for_all_active_contacts(self):
        admin = get_user_model().objects.create_user(
            username="chat-admin@example.com",
            password="admin-password",
            is_staff=True,
        )
        regular_user = get_user_model().objects.create_user(
            username="regular-chat-user@example.com",
            email="regular-chat-user@example.com",
            password="user-password",
        )
        self.client.force_login(admin)

        response = self.client.get(reverse("dashboard:usuarios"))

        regular_chat_url = reverse("dashboard:chat_contact", args=(regular_user.pk,))
        database_user_chat_urls = {
            account["id"]: account["chat_url"]
            for account in response.context["database_users"]
        }
        self.assertEqual(
            database_user_chat_urls[self.bob.pk],
            reverse("dashboard:chat_contact", args=(self.bob.pk,)),
        )
        self.assertEqual(database_user_chat_urls[regular_user.pk], regular_chat_url)
        self.assertContains(response, 'title="Abrir chat"')
        self.assertIsNone(database_user_chat_urls[self.charlie.pk])
        self.assertIsNone(database_user_chat_urls[admin.pk])
        regular_client = Client()
        regular_client.force_login(regular_user)
        regular_user_chat_url = reverse("dashboard:chat_contact", args=(admin.pk,))
        regular_user_chat = regular_client.get(regular_user_chat_url)
        self.assertEqual(regular_user_chat.status_code, 200)
        self.assertEqual(
            regular_user_chat.context["chat_contact"]["id"],
            admin.pk,
        )
        regular_messages_url = reverse(
            "dashboard:operator_chat_messages",
            args=(admin.pk,),
        )
        self.assertEqual(regular_client.get(regular_messages_url).status_code, 200)
        sent = regular_client.post(
            reverse("dashboard:operator_chat_send", args=(admin.pk,)),
            {"message": "Hola desde una cuenta activa"},
        )
        self.assertEqual(sent.status_code, 201)
        admin_client = Client()
        admin_client.force_login(admin)
        self.assertEqual(
            admin_client.get(
                reverse("dashboard:operator_chat_messages", args=(regular_user.pk,))
            ).json()["messages"][0]["text"],
            "Hola desde una cuenta activa",
        )

    def test_approved_account_can_sign_in_and_open_shared_chat(self):
        authenticated_client = Client()
        chat_url = reverse("dashboard:chat_equipo")
        login = authenticated_client.post(
            reverse("dashboard:login"),
            {
                "identifier": self.alice.get_username(),
                "password": "test-password",
                "next": chat_url,
            },
        )
        self.assertRedirects(login, chat_url)
        self.assertEqual(authenticated_client.get(chat_url).status_code, 200)

    def test_team_chat_history_filters_messages_by_selected_date_range(self):
        now = timezone.now()
        for label, days_ago in (
            ("Hoy", 0),
            ("Hace dos días", 2),
            ("Hace diez días", 10),
            ("Hace cuarenta días", 40),
        ):
            message = TeamChatMessage.objects.create(
                sender=self.alice,
                client_event_id=uuid4(),
                text=label,
            )
            TeamChatMessage.objects.filter(pk=message.pk).update(
                created_at=now - timedelta(days=days_ago)
            )

        history_url = reverse("dashboard:operator_team_chat_messages")
        for date_range, expected in (
            ("day", {"Hoy"}),
            ("week", {"Hoy", "Hace dos días"}),
            ("month", {"Hoy", "Hace dos días", "Hace diez días"}),
        ):
            with self.subTest(date_range=date_range):
                response = self.client.get(history_url, {"range": date_range})
                self.assertEqual(response.status_code, 200)
                self.assertSetEqual(
                    {item["text"] for item in response.json()["messages"]},
                    expected,
                )

        invalid_range = self.client.get(history_url, {"range": "forever"})
        self.assertEqual(invalid_range.status_code, 400)

    def test_team_chat_web_composer_supports_attachments_and_owned_message_edit_delete(self):
        page = self.client.get(reverse("dashboard:chat_equipo"))
        self.assertEqual(page.status_code, 200)
        self.assertContains(page, "data-team-chat-date-range")
        self.assertContains(page, "Últimos 7 días")
        self.assertContains(page, "data-team-chat-attachments")
        self.assertContains(page, "data-team-chat-clear-files")
        self.assertContains(page, "data-team-chat-character-count")

        sent = self.client.post(
            reverse("dashboard:operator_team_chat_send"),
            {
                "clientEventId": str(uuid4()),
                "message": "",
                "attachments": SimpleUploadedFile(
                    "evidencia.png",
                    b"\x89PNG\r\n\x1a\ncontenido",
                    content_type="image/png",
                ),
            },
        )
        self.assertEqual(sent.status_code, 201)
        message = sent.json()["message"]
        self.assertEqual(message["attachments"][0]["name"], "evidencia.png")
        self.assertFalse(message["edited"])

        edit_url = reverse(
            "dashboard:operator_team_chat_edit_message",
            args=(message["id"],),
        )
        edited = self.client.post(edit_url, {"message": "Actualización del equipo"})
        self.assertEqual(edited.status_code, 200)
        self.assertEqual(edited.json()["message"]["text"], "Actualización del equipo")
        self.assertTrue(edited.json()["message"]["edited"])
        self.assertEqual(
            self.diana_client.post(edit_url, {"message": "Edición no autorizada"}).status_code,
            404,
        )
        self.assertIn("delete_url", message)
        attachment = TeamChatAttachment.objects.get(message_id=message["id"])
        attachment_storage = attachment.file.storage
        attachment_name = attachment.file.name
        delete_url = reverse(
            "dashboard:operator_team_chat_delete_message",
            args=(message["id"],),
        )
        self.assertEqual(self.diana_client.post(delete_url).status_code, 404)

        deleted = self.client.post(delete_url)
        self.assertEqual(deleted.status_code, 200)
        self.assertFalse(TeamChatMessage.objects.filter(pk=message["id"]).exists())
        self.assertFalse(attachment_storage.exists(attachment_name))
        history = self.client.get(reverse("dashboard:operator_team_chat_messages"))
        self.assertEqual(history.json()["messages"], [])

    def test_images_and_documents_are_validated_and_downloaded_privately(self):
        sent = self.client.post(
            reverse("dashboard:operator_chat_send", args=(self.bob.pk,)),
            {
                "message": "Adjunto",
                "attachments": SimpleUploadedFile(
                    "evidencia.png",
                    b"\x89PNG\r\n\x1a\ncontenido",
                    content_type="image/png",
                ),
            },
        )
        self.assertEqual(sent.status_code, 201)
        attachment = sent.json()["message"]["attachments"][0]
        self.assertTrue(attachment["is_image"])

        received = self.bob_client.get(attachment["url"])
        self.assertEqual(received.status_code, 200)
        self.assertEqual(received["Content-Type"], "image/png")
        self.assertEqual(received["X-Content-Type-Options"], "nosniff")
        received.close()
        self.assertEqual(
            self.diana_client.get(attachment["url"]).status_code,
            404,
        )
        stored_attachment = OperatorChatAttachment.objects.get(pk=attachment["id"])
        message_id = sent.json()["message"]["id"]
        self.assertEqual(
            self.client.post(
                reverse("dashboard:operator_chat_delete_message", args=(message_id,))
            ).status_code,
            200,
        )
        self.assertFalse(stored_attachment.file.storage.exists(stored_attachment.file.name))

        invalid = self.client.post(
            reverse("dashboard:operator_chat_send", args=(self.bob.pk,)),
            {
                "attachments": SimpleUploadedFile(
                    "document.pdf",
                    b"not a pdf",
                    content_type="application/pdf",
                )
            },
        )
        self.assertEqual(invalid.status_code, 400)
        self.assertIn("no coincide", invalid.json()["error"])

        large_pdf = SimpleUploadedFile(
            "large.pdf",
            b"%PDF-" + b"x" * (10 * 1024 * 1024 - 4),
            content_type="application/pdf",
        )
        too_large = self.client.post(
            reverse("dashboard:operator_chat_send", args=(self.bob.pk,)),
            {"attachments": large_pdf},
        )
        self.assertEqual(too_large.status_code, 400)
        self.assertIn("10 MB", too_large.json()["error"])

        office_files = []
        for name, internal_file in (
            ("document.docx", "word/document.xml"),
            ("spreadsheet.xlsx", "xl/workbook.xml"),
        ):
            content = io.BytesIO()
            with zipfile.ZipFile(content, "w") as archive:
                archive.writestr(internal_file, b"test")
            office_files.append(
                SimpleUploadedFile(name, content.getvalue(), content_type="application/zip")
            )
        office_files.append(
            SimpleUploadedFile(
                "report.pdf",
                b"%PDF-1.7\ncontenido de prueba",
                content_type="application/pdf",
            )
        )
        office_upload = self.client.post(
            reverse("dashboard:operator_chat_send", args=(self.bob.pk,)),
            {"attachments": office_files},
        )
        self.assertEqual(office_upload.status_code, 201)
        self.assertEqual(
            {item["content_type"] for item in office_upload.json()["message"]["attachments"]},
            {
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/pdf",
            },
        )

    def test_conversation_delete_hides_history_only_for_requesting_user(self):
        self.client.post(
            reverse("dashboard:operator_chat_send", args=(self.bob.pk,)),
            {"message": "Historial anterior"},
        )
        hidden = self.client.post(
            reverse("dashboard:operator_chat_hide_conversation", args=(self.bob.pk,))
        )
        self.assertEqual(hidden.status_code, 200)
        self.assertEqual(
            self.client.get(
                reverse("dashboard:operator_chat_messages", args=(self.bob.pk,))
            ).json()["messages"],
            [],
        )
        self.assertEqual(
            self.bob_client.get(
                reverse("dashboard:operator_chat_messages", args=(self.alice.pk,))
            ).json()["messages"][0]["text"],
            "Historial anterior",
        )

    def test_inactive_accounts_cannot_access_chat_or_attachments(self):
        inactive_client = Client()
        inactive_client.force_login(self.charlie)
        self.assertEqual(
            inactive_client.get(reverse("dashboard:chat_operador")).status_code,
            403,
        )
        self.assertEqual(
            inactive_client.get(
                reverse("dashboard:operator_chat_messages", args=(self.alice.pk,))
            ).status_code,
            403,
        )
        self.assertEqual(
            inactive_client.get(
                reverse("dashboard:operator_team_chat_messages")
            ).status_code,
            403,
        )
        self.assertEqual(
            inactive_client.post(
                reverse("dashboard:operator_team_chat_send"),
                {"clientEventId": str(uuid4()), "message": "No autorizado"},
            ).status_code,
            403,
        )
        self.assertEqual(
            self.client.get(
                reverse("dashboard:operator_chat_messages", args=(self.charlie.pk,))
            ).status_code,
            404,
        )

        self.client.post(
            reverse("dashboard:operator_chat_send", args=(self.bob.pk,)),
            {
                "attachments": SimpleUploadedFile(
                    "image.png",
                    b"\x89PNG\r\n\x1a\nimg",
                    content_type="image/png",
                )
            },
        )
        attachment = OperatorChatAttachment.objects.get()
        unauthorized_path = reverse(
            "dashboard:operator_chat_attachment",
            args=(attachment.pk,),
        )
        self.assertEqual(inactive_client.get(unauthorized_path).status_code, 403)
