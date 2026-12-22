import json
from datetime import date, timedelta
from unittest.mock import patch
from uuid import uuid4

from asgiref.sync import async_to_sync
from channels.db import database_sync_to_async
from channels.testing import WebsocketCommunicator
from django.contrib.auth import get_user_model
from django.test import Client, TestCase, TransactionTestCase, override_settings
from django.urls import reverse
from django.utils import timezone

from .consumers import DashboardTelemetryConsumer
from .socketio_server import handle_location
from .models import (
    MobileDeviceCredential,
    MobileTelemetryPoint,
    OperatorRegistrationRecord,
    TelemetryDeviceState,
)
from .telemetry import (
    TelemetryInputError,
    authenticate_mobile_device_token,
    clear_live_telemetry,
    ingest_mobile_telemetry,
    issue_mobile_device_token,
)
from zrouter_project.asgi import application


def create_approved_operator(username="operator@example.test", password="secure-password"):
    user = get_user_model().objects.create_user(
        username=username,
        email=username,
        password=password,
        is_active=True,
    )
    registration = OperatorRegistrationRecord.objects.create(
        user=user,
        date_of_birth=date(1990, 1, 1),
        phone="+525512345678",
        role="trailer_operator",
        company="Zrouter",
        employee_number="OP-100",
        license_number="LIC-100",
        curp="ABCD900101HDFXXX01",
        rfc="ABC900101AA1",
        ine_identifier="INE-100",
        address="Av. Central 1",
        neighborhood="Centro",
        municipality="Ciudad de México",
        state="Ciudad de México",
        postal_code="06000",
        ine_document="ine.pdf",
        license_document="license.pdf",
        photo="photo.png",
        privacy_consent=True,
        status=OperatorRegistrationRecord.STATUS_APPROVED,
    )
    return user, registration


def location_payload(device_id, recorded_at, **overrides):
    payload = {
        "type": "location",
        "eventId": str(uuid4()),
        "operatorId": "OP-100",
        "deviceId": device_id,
        "latitude": 19.4326,
        "longitude": -99.1332,
        "accuracyMeters": 5,
        "speedMetersPerSecond": 10,
        "bearingDegrees": 90,
        "timestamp": int(recorded_at.timestamp() * 1000),
    }
    payload.update(overrides)
    return payload


class MobileTelemetryLiveStreamTests(TestCase):
    def setUp(self):
        clear_live_telemetry()

    def test_admin_created_active_account_can_receive_mobile_token(self):
        user = get_user_model().objects.create_user(
            username="admin-created@example.test",
            email="admin-created@example.test",
            password="secure-password",
            is_active=True,
        )

        token_data = issue_mobile_device_token(user, str(uuid4()))

        self.assertTrue(authenticate_mobile_device_token(token_data["token"]))
        self.assertEqual(token_data["operator_id"], "admin-created@example.test")
        self.assertEqual(
            token_data["operator_name"],
            "admin-created@example.test",
        )

    def test_account_without_operator_registration_can_stream_telemetry_without_sql_writes(self):
        user = get_user_model().objects.create_user(
            username="admin-created@example.test",
            email="admin-created@example.test",
            password="secure-password",
            is_active=True,
        )
        device_id = str(uuid4())
        credential = authenticate_mobile_device_token(
            issue_mobile_device_token(user, device_id)["token"]
        )

        result = ingest_mobile_telemetry(
            credential,
            location_payload(device_id, timezone.now()),
        )

        self.assertEqual(result["snapshot"]["operatorId"], user.get_username())
        self.assertEqual(TelemetryDeviceState.objects.count(), 0)
        self.assertEqual(MobileTelemetryPoint.objects.count(), 0)

    def test_only_approved_accounts_can_receive_device_tokens(self):
        user, registration = create_approved_operator()
        token_data = issue_mobile_device_token(user, str(uuid4()))

        self.assertEqual(token_data["operator_id"], registration.employee_number)
        self.assertEqual(token_data["operator_name"], user.get_username())
        credential = authenticate_mobile_device_token(token_data["token"])
        self.assertEqual(credential.user, user)
        self.assertNotEqual(
            MobileDeviceCredential.objects.get().token_digest,
            token_data["token"],
        )

        registration.status = OperatorRegistrationRecord.STATUS_PENDING
        registration.save(update_fields=("status",))
        with self.assertRaises(TelemetryInputError):
            issue_mobile_device_token(user, str(uuid4()))
        self.assertIsNone(authenticate_mobile_device_token(token_data["token"]))

    def test_mobile_token_endpoint_authenticates_django_account(self):
        user, _ = create_approved_operator()
        client = Client()
        response = client.post(
            reverse("dashboard:mobile_token"),
            data=json.dumps({
                "username": user.email,
                "password": "secure-password",
                "deviceId": str(uuid4()),
            }),
            content_type="application/json",
        )

        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["operator_id"], "OP-100")
        self.assertEqual(response.json()["operator_name"], user.get_username())
        self.assertTrue(authenticate_mobile_device_token(response.json()["token"]))
        self.assertIn("no-store", response["Cache-Control"])

    def test_telemetry_stream_is_idempotent_tracks_distance_and_does_not_write_sql(self):
        user, _ = create_approved_operator()
        device_id = str(uuid4())
        token_data = issue_mobile_device_token(user, device_id)
        credential = authenticate_mobile_device_token(token_data["token"])
        first_recorded_at = timezone.now() - timedelta(seconds=60)
        first_payload = location_payload(device_id, first_recorded_at)

        first_result = ingest_mobile_telemetry(credential, first_payload)
        second_payload = location_payload(
            device_id,
            first_recorded_at + timedelta(seconds=60),
            longitude=-99.1322,
            ambientTemperatureC=24.5,
            humidityPercent=62,
            phoneBatteryPercent=87,
        )
        second_result = ingest_mobile_telemetry(credential, second_payload)
        duplicate_result = ingest_mobile_telemetry(credential, second_payload)

        self.assertFalse(first_result["duplicate"])
        self.assertFalse(second_result["duplicate"])
        self.assertTrue(duplicate_result["duplicate"])
        self.assertEqual(MobileTelemetryPoint.objects.count(), 0)
        self.assertEqual(TelemetryDeviceState.objects.count(), 0)
        self.assertGreater(second_result["snapshot"]["gpsDistanceKm"], 0)
        self.assertEqual(second_result["snapshot"]["ambientTemperatureC"], 24.5)
        self.assertEqual(second_result["snapshot"]["humidityPercent"], 62)
        self.assertEqual(second_result["snapshot"]["phoneBatteryPercent"], 87)
        self.assertEqual(second_result["point"]["humidityPercent"], 62)
        self.assertEqual(second_result["point"]["phoneBatteryPercent"], 87)
        self.assertIsNone(second_result["snapshot"]["vehicleTemperatureC"])
        self.assertIsNone(second_result["snapshot"]["odometerKm"])

    def test_equal_location_timestamps_still_refresh_current_telemetry(self):
        user, _ = create_approved_operator()
        device_id = str(uuid4())
        credential = authenticate_mobile_device_token(
            issue_mobile_device_token(user, device_id)["token"]
        )
        recorded_at = timezone.now()
        first_payload = location_payload(
            device_id,
            recorded_at,
            speedMetersPerSecond=0,
        )
        second_payload = location_payload(
            device_id,
            recorded_at,
            longitude=-99.1322,
            speedMetersPerSecond=8,
        )

        ingest_mobile_telemetry(credential, first_payload)
        result = ingest_mobile_telemetry(credential, second_payload)

        self.assertEqual(result["snapshot"]["speedKmh"], 28.8)
        self.assertEqual(result["snapshot"]["gpsDistanceKm"], 0)
        self.assertEqual(result["point"]["speedKmh"], 28.8)

    def test_device_reconnect_after_signal_timeout_starts_fresh_live_state(self):
        user, _ = create_approved_operator()
        device_id = str(uuid4())
        credential = authenticate_mobile_device_token(
            issue_mobile_device_token(user, device_id)["token"]
        )
        first_received_at = timezone.now()
        first_payload = location_payload(
            device_id,
            first_received_at,
            speedMetersPerSecond=12,
            humidityPercent=58,
        )
        with patch("dashboard.telemetry.timezone.now", return_value=first_received_at):
            ingest_mobile_telemetry(credential, first_payload)

        reconnect_at = first_received_at + timedelta(seconds=16)
        reconnect_payload = location_payload(
            device_id,
            reconnect_at,
            longitude=-99.1322,
            speedMetersPerSecond=2,
            humidityPercent=40,
        )
        with patch("dashboard.telemetry.timezone.now", return_value=reconnect_at):
            result = ingest_mobile_telemetry(credential, reconnect_payload)

        self.assertEqual(result["snapshot"]["speedKmh"], 7.2)
        self.assertEqual(result["snapshot"]["gpsDistanceKm"], 0)
        self.assertEqual(result["snapshot"]["humidityPercent"], 40)
        self.assertEqual(TelemetryDeviceState.objects.count(), 0)
        self.assertEqual(MobileTelemetryPoint.objects.count(), 0)

    def test_mobile_telemetry_rejects_out_of_range_percentages(self):
        user, _ = create_approved_operator()
        device_id = str(uuid4())
        token = issue_mobile_device_token(user, device_id)["token"]
        credential = authenticate_mobile_device_token(token)

        for field, invalid_value in (
            ("humidityPercent", 101),
            ("phoneBatteryPercent", -1),
        ):
            with self.subTest(field=field):
                payload = location_payload(
                    device_id,
                    timezone.now(),
                    **{field: invalid_value},
                )
                with self.assertRaises(TelemetryInputError):
                    ingest_mobile_telemetry(credential, payload)

    def test_staff_websockets_panel_renders_new_telemetry_fields(self):
        user, _ = create_approved_operator()
        device_id = str(uuid4())
        credential = authenticate_mobile_device_token(
            issue_mobile_device_token(user, device_id)["token"]
        )
        payload = location_payload(
            device_id,
            timezone.now(),
            ambientTemperatureC=21.5,
            humidityPercent=58,
            phoneBatteryPercent=76,
        )
        ingest_mobile_telemetry(credential, payload)
        staff_user = get_user_model().objects.create_user(
            username="websockets-staff",
            password="secure-password",
            is_staff=True,
        )
        client = Client()
        client.force_login(staff_user)

        response = client.get(reverse("dashboard:websockets"))

        self.assertEqual(response.status_code, 200)
        self.assertContains(response, "Humedad ambiental")
        self.assertContains(response, "Batería del teléfono")
        self.assertContains(response, "Distancia GPS")
        self.assertContains(response, "Odómetro")
        self.assertContains(response, "Esperando telemetría en vivo")
        self.assertContains(response, 'id="telemetryDeviceCount" class="tc-kpi-value">0</div>')
        self.assertNotContains(response, "21.5 °C")
        self.assertNotContains(response, "58%")
        self.assertNotContains(response, "76%")

    def test_http_dashboard_snapshot_endpoint_is_removed(self):
        response = Client().get("/api/dashboard/telemetry/")

        self.assertEqual(response.status_code, 404)


@override_settings(ALLOWED_HOSTS=["testserver"])
class MobileTelemetryConsumerTests(TransactionTestCase):
    def setUp(self):
        clear_live_telemetry()

    def test_dashboard_socket_waits_for_live_event_instead_of_database_snapshot(self):
        dashboard_user = get_user_model().objects.create_user(
            username="snapshot-dashboard-staff",
            password="secure-password",
            is_staff=True,
        )
        dashboard_socket = WebsocketCommunicator(
            DashboardTelemetryConsumer.as_asgi(),
            "/ws/dashboard/telemetry/",
        )
        dashboard_socket.scope["user"] = dashboard_user

        async def receive_only_ready_event():
            connected, _ = await dashboard_socket.connect()
            self.assertTrue(connected)
            ready = await dashboard_socket.receive_json_from()
            no_snapshot = await dashboard_socket.receive_nothing(timeout=0.1)
            await dashboard_socket.disconnect()
            return ready, no_snapshot

        ready, no_snapshot = async_to_sync(receive_only_ready_event)()

        self.assertEqual(ready["type"], "ready")
        self.assertTrue(no_snapshot)

    def test_socketio_location_acknowledges_account_without_operator_registration(self):
        user = get_user_model().objects.create_user(
            username="socket-admin@example.test",
            email="socket-admin@example.test",
            password="secure-password",
            is_active=True,
        )
        device_id = str(uuid4())
        token = issue_mobile_device_token(user, device_id)["token"]
        payload = location_payload(device_id, timezone.now())

        acknowledgement = async_to_sync(handle_location)(token, payload)

        self.assertTrue(acknowledgement["ok"])
        self.assertEqual(acknowledgement["eventId"], payload["eventId"])
        self.assertEqual(TelemetryDeviceState.objects.count(), 0)
        self.assertEqual(MobileTelemetryPoint.objects.count(), 0)

    def test_socketio_location_streams_and_updates_dashboard_without_sql_writes(self):
        operator, _ = create_approved_operator("socket-operator@example.test")
        device_id = str(uuid4())
        token = issue_mobile_device_token(operator, device_id)["token"]
        dashboard_user = get_user_model().objects.create_user(
            username="socket-dashboard-staff",
            password="secure-password",
            is_staff=True,
        )
        dashboard_socket = WebsocketCommunicator(
            DashboardTelemetryConsumer.as_asgi(),
            "/ws/dashboard/telemetry/",
        )
        dashboard_socket.scope["user"] = dashboard_user
        payload = location_payload(
            device_id,
            timezone.now(),
            ambientTemperatureC=23.5,
            humidityPercent=61,
            phoneBatteryPercent=84,
        )

        async def send_socketio_location():
            connected, _ = await dashboard_socket.connect()
            self.assertTrue(connected)
            await dashboard_socket.receive_json_from()
            acknowledgement = await handle_location(token, payload)
            update = await dashboard_socket.receive_json_from()
            await dashboard_socket.disconnect()
            return acknowledgement, update

        acknowledgement, update = async_to_sync(send_socketio_location)()

        self.assertTrue(acknowledgement["ok"])
        self.assertEqual(acknowledgement["eventId"], payload["eventId"])
        self.assertEqual(update["type"], "telemetry_update")
        self.assertEqual(update["device"]["speedKmh"], 36.0)
        self.assertEqual(update["device"]["humidityPercent"], 61)
        self.assertEqual(update["device"]["phoneBatteryPercent"], 84)
        self.assertEqual(update["point"]["speedKmh"], 36.0)
        self.assertEqual(update["point"]["ambientTemperatureC"], 23.5)
        self.assertEqual(TelemetryDeviceState.objects.count(), 0)
        self.assertEqual(MobileTelemetryPoint.objects.count(), 0)

    def test_socketio_location_rejects_missing_mobile_token(self):
        payload = location_payload(str(uuid4()), timezone.now())

        acknowledgement = async_to_sync(handle_location)("", payload)

        self.assertFalse(acknowledgement["ok"])
        self.assertEqual(acknowledgement["status"], 403)
        self.assertEqual(TelemetryDeviceState.objects.count(), 0)

    def test_http_json_telemetry_updates_dashboard_websocket(self):
        operator, _ = create_approved_operator("http-operator@example.test")
        device_id = str(uuid4())
        token = issue_mobile_device_token(operator, device_id)["token"]
        dashboard_user = get_user_model().objects.create_user(
            username="http-dashboard-staff",
            password="secure-password",
            is_staff=True,
        )
        dashboard_socket = WebsocketCommunicator(
            DashboardTelemetryConsumer.as_asgi(),
            "/ws/dashboard/telemetry/",
        )
        dashboard_socket.scope["user"] = dashboard_user
        payload = location_payload(
            device_id,
            timezone.now(),
            ambientTemperatureC=23.5,
            humidityPercent=61,
            phoneBatteryPercent=84,
        )

        async def send_http_and_receive_dashboard_update():
            connected, _ = await dashboard_socket.connect()
            self.assertTrue(connected)
            ready = await dashboard_socket.receive_json_from()
            self.assertEqual(ready["type"], "ready")
            response = await database_sync_to_async(Client().post)(
                reverse("dashboard:mobile_telemetry_ingest"),
                data=json.dumps(payload),
                content_type="application/json",
                HTTP_AUTHORIZATION=f"Bearer {token}",
            )
            update = await dashboard_socket.receive_json_from()
            await dashboard_socket.disconnect()
            return response, update

        response, update = async_to_sync(send_http_and_receive_dashboard_update)()

        self.assertEqual(response.status_code, 201)
        self.assertTrue(response.json()["ok"])
        self.assertEqual(update["type"], "telemetry_update")
        self.assertEqual(update["device"]["humidityPercent"], 61)
        self.assertEqual(update["device"]["phoneBatteryPercent"], 84)
        self.assertEqual(update["point"]["ambientTemperatureC"], 23.5)
        self.assertEqual(TelemetryDeviceState.objects.count(), 0)
        self.assertEqual(MobileTelemetryPoint.objects.count(), 0)

    def test_device_connection_streams_without_persisting_or_broadcasting_to_other_devices(self):
        first_user, _ = create_approved_operator("first@example.test")
        second_user, _ = create_approved_operator("second@example.test")
        first_device_id = str(uuid4())
        second_device_id = str(uuid4())
        first_token = issue_mobile_device_token(first_user, first_device_id)["token"]
        second_token = issue_mobile_device_token(second_user, second_device_id)["token"]
        dashboard_user = get_user_model().objects.create_user(
            username="telemetry-dashboard",
            password="secure-password",
            is_staff=True,
        )
        headers = [(b"origin", b"http://testserver")]
        first_socket = WebsocketCommunicator(
            application,
            "/ws/mobile/telemetry/",
            headers=headers + [(b"authorization", f"Bearer {first_token}".encode())],
        )
        second_socket = WebsocketCommunicator(
            application,
            "/ws/mobile/telemetry/",
            headers=headers + [(b"authorization", f"Bearer {second_token}".encode())],
        )
        dashboard_socket = WebsocketCommunicator(
            DashboardTelemetryConsumer.as_asgi(),
            "/ws/dashboard/telemetry/",
        )
        dashboard_socket.scope["user"] = dashboard_user

        async def exchange_telemetry():
            first_connected, _ = await first_socket.connect()
            second_connected, _ = await second_socket.connect()
            dashboard_connected, _ = await dashboard_socket.connect()
            self.assertTrue(first_connected)
            self.assertTrue(second_connected)
            self.assertTrue(dashboard_connected)
            await first_socket.receive_json_from()
            await second_socket.receive_json_from()
            await dashboard_socket.receive_json_from()
            await first_socket.send_json_to(
                location_payload(
                    first_device_id,
                    timezone.now(),
                    ambientTemperatureC=22.5,
                    humidityPercent=64,
                    phoneBatteryPercent=91,
                )
            )
            acknowledgement = await first_socket.receive_json_from()
            dashboard_update = await dashboard_socket.receive_json_from()
            received_by_other_device = await second_socket.receive_nothing(timeout=0.1)
            await first_socket.disconnect()
            await second_socket.disconnect()
            await dashboard_socket.disconnect()
            return acknowledgement, dashboard_update, received_by_other_device

        acknowledgement, dashboard_update, received_by_other_device = async_to_sync(
            exchange_telemetry
        )()
        self.assertEqual(acknowledgement["type"], "ack")
        self.assertTrue(acknowledgement["ok"])
        self.assertEqual(dashboard_update["type"], "telemetry_update")
        self.assertEqual(dashboard_update["device"]["ambientTemperatureC"], 22.5)
        self.assertEqual(dashboard_update["device"]["humidityPercent"], 64)
        self.assertEqual(dashboard_update["device"]["phoneBatteryPercent"], 91)
        self.assertEqual(dashboard_update["point"]["humidityPercent"], 64)
        self.assertEqual(dashboard_update["point"]["phoneBatteryPercent"], 91)
        self.assertTrue(received_by_other_device)
        self.assertEqual(TelemetryDeviceState.objects.count(), 0)
        self.assertEqual(MobileTelemetryPoint.objects.count(), 0)

    def test_mobile_socket_rejects_missing_device_token(self):
        communicator = WebsocketCommunicator(
            application,
            "/ws/mobile/telemetry/",
            headers=[(b"origin", b"http://testserver")],
        )

        connected, close_code = async_to_sync(communicator.connect)()

        self.assertFalse(connected)
        self.assertEqual(close_code, 4401)

    def test_dashboard_socket_requires_staff_user(self):
        anonymous_socket = WebsocketCommunicator(
            DashboardTelemetryConsumer.as_asgi(),
            "/ws/dashboard/telemetry/",
        )
        connected, close_code = async_to_sync(anonymous_socket.connect)()
        self.assertFalse(connected)
        self.assertEqual(close_code, 4403)

        staff_user = get_user_model().objects.create_user(
            username="dashboard-staff",
            password="secure-password",
            is_staff=True,
        )
        staff_socket = WebsocketCommunicator(
            DashboardTelemetryConsumer.as_asgi(),
            "/ws/dashboard/telemetry/",
        )
        staff_socket.scope["user"] = staff_user

        async def connect_staff_dashboard():
            connected, close_code = await staff_socket.connect()
            message = await staff_socket.receive_json_from() if connected else None
            if connected:
                await staff_socket.disconnect()
            return connected, close_code, message

        connected, _, message = async_to_sync(connect_staff_dashboard)()
        self.assertTrue(connected)
        self.assertEqual(message["type"], "ready")
