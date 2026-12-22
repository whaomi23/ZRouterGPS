from uuid import uuid4

from django.contrib.auth import get_user_model
from rest_framework.test import APITestCase

from .models import MobileDeviceCredential, ZRouterReport


class ZRouterApiTests(APITestCase):
    def setUp(self):
        user_model = get_user_model()
        self.user = user_model.objects.create_user(
            username="mobile-operator",
            email="operator@example.test",
            password="secure-password",
            first_name="Mobile",
            last_name="Operator",
        )
        self.other_user = user_model.objects.create_user(
            username="other-operator",
            email="other@example.test",
            password="secure-password",
        )

    def login(self, username="operator@example.test", device_id=None):
        payload = {"username": username, "password": "secure-password"}
        if device_id is not None:
            payload["deviceId"] = str(device_id)
        return self.client.post("/api/login/", payload, format="json")

    def authenticate(self, user=None):
        response = self.login(
            username=(user or self.user).get_username(),
        )
        self.assertEqual(response.status_code, 200)
        self.client.credentials(
            HTTP_AUTHORIZATION=f"Bearer {response.data['access']}"
        )

    def test_login_accepts_email_and_returns_jwt_and_mobile_device_token(self):
        device_id = uuid4()

        response = self.login(device_id=device_id)

        self.assertEqual(response.status_code, 200)
        self.assertIn("access", response.data)
        self.assertIn("refresh", response.data)
        self.assertEqual(response.data["user"]["id"], self.user.pk)
        self.assertTrue(response.data["device_token"])
        self.assertTrue(
            MobileDeviceCredential.objects.filter(
                user=self.user,
                device_id=str(device_id),
            ).exists()
        )

    def test_username_login_and_protected_profile(self):
        response = self.login(username=self.user.get_username())
        self.assertEqual(response.status_code, 200)

        self.client.credentials(
            HTTP_AUTHORIZATION=f"Bearer {response.data['access']}"
        )
        profile_response = self.client.get("/api/perfil/")

        self.assertEqual(profile_response.status_code, 200)
        self.assertEqual(profile_response.data["user"]["email"], self.user.email)

    def test_profile_requires_access_token(self):
        self.assertEqual(self.client.get("/api/perfil/").status_code, 401)

    def test_report_create_and_list_are_scoped_to_authenticated_user(self):
        self.authenticate()
        payload = {
            "device_id": str(uuid4()),
            "latitude": 19.432608,
            "longitude": -99.133209,
            "accuracy_meters": 4.5,
            "speed_kmh": 36.0,
            "status": "tracking",
            "payload": {"provider": "gps"},
            "recorded_at": "2025-01-02T03:04:05Z",
        }

        create_response = self.client.post(
            "/api/zrouter/reporte/",
            payload,
            format="json",
        )

        self.assertEqual(create_response.status_code, 201)
        report = ZRouterReport.objects.get(pk=create_response.data["id"])
        self.assertEqual(report.user, self.user)

        self.authenticate(self.other_user)
        list_response = self.client.get("/api/zrouter/reportes/")

        self.assertEqual(list_response.status_code, 200)
        self.assertEqual(list_response.data["reports"], [])

    def test_report_rejects_out_of_range_coordinates(self):
        self.authenticate()

        response = self.client.post(
            "/api/zrouter/reporte/",
            {"latitude": 91, "longitude": -99},
            format="json",
        )

        self.assertEqual(response.status_code, 400)
        self.assertIn("latitude", response.data)

    def test_staff_websockets_panel_displays_api_reports(self):
        self.authenticate()
        create_response = self.client.post(
            "/api/zrouter/reporte/",
            {
                "latitude": 19.4,
                "longitude": -99.1,
                "status": "testing-panel",
            },
            format="json",
        )
        self.assertEqual(create_response.status_code, 201)

        staff_user = get_user_model().objects.create_user(
            username="dashboard-staff",
            password="secure-password",
            is_staff=True,
        )
        self.client.force_login(staff_user)
        panel_response = self.client.get("/websockets/")

        self.assertEqual(panel_response.status_code, 200)
        self.assertContains(panel_response, "Reportes enviados por la API Android")
        self.assertContains(panel_response, "testing-panel")
        self.assertContains(panel_response, "mobile-operator")
