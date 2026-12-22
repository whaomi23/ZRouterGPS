import json
import tempfile
from datetime import date
from uuid import uuid4

from django.contrib.auth import get_user_model
from django.core.files.uploadedfile import SimpleUploadedFile
from django.test import Client, TestCase, override_settings
from django.urls import reverse

from .models import (
    OperatorRegistrationRecord,
    TeamChatAttachment,
    TeamChatMessage,
)
from .telemetry import issue_mobile_device_token


def create_chat_operator(username, employee_number):
    user = get_user_model().objects.create_user(
        username=username,
        email=username,
        password="secure-password",
        is_active=True,
    )
    OperatorRegistrationRecord.objects.create(
        user=user,
        date_of_birth=date(1990, 1, 1),
        phone="+525512345678",
        role="trailer_operator",
        company="Zrouter",
        employee_number=employee_number,
        license_number=f"LIC-{employee_number}",
        curp="ABCD900101HDFXXX01",
        rfc="ABC900101AA1",
        ine_identifier=f"INE-{employee_number}",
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
    return user, issue_mobile_device_token(user, str(uuid4()))["token"]


class MobileTeamChatApiTests(TestCase):
    def setUp(self):
        self.alice, self.alice_token = create_chat_operator(
            "ana@example.test",
            "OP-101",
        )
        self.bob, self.bob_token = create_chat_operator(
            "bruno@example.test",
            "OP-102",
        )

    def test_mobile_team_messages_are_shared_and_idempotent(self):
        event_id = str(uuid4())
        response = self.client.post(
            reverse("dashboard:mobile_team_chat_send"),
            data=json.dumps({
                "clientEventId": event_id,
                "message": "Mensaje del equipo",
            }),
            content_type="application/json",
            HTTP_AUTHORIZATION=f"Bearer {self.alice_token}",
        )
        self.assertEqual(response.status_code, 201)
        self.assertTrue(response.json()["message"]["is_own"])

        duplicate = self.client.post(
            reverse("dashboard:mobile_team_chat_send"),
            data=json.dumps({
                "clientEventId": event_id,
                "message": "Mensaje duplicado",
            }),
            content_type="application/json",
            HTTP_AUTHORIZATION=f"Bearer {self.alice_token}",
        )
        self.assertEqual(duplicate.status_code, 200)
        self.assertTrue(duplicate.json()["duplicate"])
        self.assertEqual(TeamChatMessage.objects.count(), 1)

        history = self.client.get(
            reverse("dashboard:mobile_team_chat_messages"),
            HTTP_AUTHORIZATION=f"Bearer {self.bob_token}",
        )
        self.assertEqual(history.status_code, 200)
        self.assertEqual(history.json()["messages"][0]["text"], "Mensaje del equipo")
        self.assertFalse(history.json()["messages"][0]["is_own"])
        self.assertIn("no-store", history["Cache-Control"])

        incremental = self.client.get(
            reverse("dashboard:mobile_team_chat_messages"),
            {"after_id": history.json()["latest_id"]},
            HTTP_AUTHORIZATION=f"Bearer {self.bob_token}",
        )
        self.assertEqual(incremental.json()["messages"], [])

        web_client = Client()
        web_client.force_login(self.bob)
        team_page = web_client.get(reverse("dashboard:chat_equipo"))
        self.assertEqual(team_page.status_code, 200)
        self.assertContains(team_page, "Chat del equipo")
        self.assertContains(team_page, "js/team-chat.js")
        self.assertContains(team_page, "data-team-chat-form")
        self.assertContains(team_page, "data-team-chat-send-url")
        self.assertContains(team_page, "chat-avatar-chat-badge")
        self.assertContains(team_page, 'aria-label="Canal de chat del equipo activo"')
        self.assertContains(team_page, "chat-team-attach-button")
        self.assertContains(team_page, "Adjuntar")

        web_history = web_client.get(
            reverse("dashboard:operator_team_chat_messages"),
        )
        self.assertEqual(web_history.status_code, 200)
        self.assertEqual(web_history.json()["messages"][0]["text"], "Mensaje del equipo")
        self.assertFalse(web_history.json()["messages"][0]["is_own"])

        message_id = web_history.json()["messages"][0]["id"]
        alice_web_client = Client()
        alice_web_client.force_login(self.alice)
        edited = alice_web_client.post(
            reverse("dashboard:operator_team_chat_edit_message", args=(message_id,)),
            {"message": "Mensaje editado desde web"},
        )
        self.assertEqual(edited.status_code, 200)

        refreshed_mobile_history = self.client.get(
            reverse("dashboard:mobile_team_chat_messages"),
            {"after_id": 0},
            HTTP_AUTHORIZATION=f"Bearer {self.bob_token}",
        )
        self.assertEqual(refreshed_mobile_history.status_code, 200)
        self.assertEqual(
            refreshed_mobile_history.json()["messages"][0]["text"],
            "Mensaje editado desde web",
        )
        self.assertTrue(refreshed_mobile_history.json()["messages"][0]["edited"])

        admin = get_user_model().objects.create_user(
            username="admin-chat@example.test",
            password="secure-password",
            is_staff=True,
        )
        admin_client = Client()
        admin_client.force_login(admin)
        web_event_id = str(uuid4())
        web_send_url = reverse("dashboard:operator_team_chat_send")
        web_send_data = {
            "clientEventId": web_event_id,
            "message": "Mensaje del administrador desde el dashboard",
        }
        web_sent = admin_client.post(web_send_url, web_send_data)
        self.assertEqual(web_sent.status_code, 201)
        self.assertFalse(web_sent.json()["duplicate"])

        web_duplicate = admin_client.post(web_send_url, web_send_data)
        self.assertEqual(web_duplicate.status_code, 200)
        self.assertTrue(web_duplicate.json()["duplicate"])
        self.assertEqual(TeamChatMessage.objects.count(), 2)

        app_history = self.client.get(
            reverse("dashboard:mobile_team_chat_messages"),
            {"after_id": history.json()["latest_id"]},
            HTTP_AUTHORIZATION=f"Bearer {self.alice_token}",
        )
        self.assertEqual(app_history.status_code, 200)
        self.assertEqual(
            app_history.json()["messages"][0]["text"],
            "Mensaje del administrador desde el dashboard",
        )
        self.assertEqual(app_history.json()["messages"][0]["sender_id"], admin.pk)
        self.assertFalse(app_history.json()["messages"][0]["is_own"])

    def test_mobile_team_chat_requires_approved_device_token(self):
        endpoint = reverse("dashboard:mobile_team_chat_messages")
        self.assertEqual(self.client.get(endpoint).status_code, 403)

        self.alice.operator_registration.status = OperatorRegistrationRecord.STATUS_PENDING
        self.alice.operator_registration.save(update_fields=("status",))
        self.assertEqual(
            self.client.get(
                endpoint,
                HTTP_AUTHORIZATION=f"Bearer {self.alice_token}",
            ).status_code,
            403,
        )

    def test_mobile_team_chat_accepts_validated_attachments(self):
        with tempfile.TemporaryDirectory() as media_directory:
            with override_settings(MEDIA_ROOT=media_directory):
                response = self.client.post(
                    reverse("dashboard:mobile_team_chat_send"),
                    {
                        "clientEventId": str(uuid4()),
                        "message": "",
                        "attachments": SimpleUploadedFile(
                            "delivery.pdf",
                            b"%PDF-1.4 test document",
                            content_type="application/pdf",
                        ),
                    },
                    HTTP_AUTHORIZATION=f"Bearer {self.alice_token}",
                )
                attachment = TeamChatAttachment.objects.get()
                web_client = Client()
                web_client.force_login(self.bob)
                downloaded = web_client.get(
                    reverse(
                        "dashboard:operator_team_chat_attachment",
                        args=(attachment.pk,),
                    )
                )
                self.assertEqual(downloaded.status_code, 200)
                self.assertEqual(
                    b"".join(downloaded.streaming_content),
                    b"%PDF-1.4 test document",
                )

        self.assertEqual(response.status_code, 201)
        self.assertEqual(TeamChatAttachment.objects.count(), 1)
        self.assertEqual(
            response.json()["message"]["attachments"][0]["name"],
            "delivery.pdf",
        )

    def test_mobile_team_chat_rejects_empty_or_invalid_messages(self):
        endpoint = reverse("dashboard:mobile_team_chat_send")
        empty = self.client.post(
            endpoint,
            data=json.dumps({"clientEventId": str(uuid4()), "message": "  "}),
            content_type="application/json",
            HTTP_AUTHORIZATION=f"Bearer {self.alice_token}",
        )
        invalid_attachment = self.client.post(
            endpoint,
            {
                "clientEventId": str(uuid4()),
                "message": "",
                "attachments": SimpleUploadedFile(
                    "not-a-pdf.pdf",
                    b"not a PDF file",
                    content_type="application/pdf",
                ),
            },
            HTTP_AUTHORIZATION=f"Bearer {self.alice_token}",
        )

        self.assertEqual(empty.status_code, 400)
        self.assertEqual(invalid_attachment.status_code, 400)
        self.assertEqual(TeamChatMessage.objects.count(), 0)
