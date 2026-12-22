from rest_framework import status
from rest_framework.permissions import AllowAny, IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from dashboard.models import OperatorRegistrationRecord, ZRouterReport
from dashboard.telemetry import TelemetryInputError, issue_mobile_device_token

from .serializers import LoginSerializer, ZRouterReportSerializer


def _serialize_user(user):
    registration = OperatorRegistrationRecord.objects.filter(user=user).first()
    return {
        "id": user.pk,
        "username": user.get_username(),
        "email": user.email,
        "first_name": user.first_name,
        "last_name": user.last_name,
        "full_name": user.get_full_name().strip() or user.get_username(),
        "is_staff": user.is_staff,
        "operator_code": registration.employee_number if registration else "",
    }


class LoginView(APIView):
    permission_classes = (AllowAny,)
    authentication_classes = ()

    def post(self, request):
        serializer = LoginSerializer(data=request.data, context={"request": request})
        serializer.is_valid(raise_exception=True)
        validated = serializer.validated_data
        user = validated["user"]
        response_data = {
            "access": validated["access"],
            "refresh": validated["refresh"],
            "user": _serialize_user(user),
        }

        device_id = validated.get("device_id")
        if device_id is not None:
            try:
                mobile_token = issue_mobile_device_token(user, str(device_id))
            except TelemetryInputError as error:
                response_data["device_token_error"] = str(error)
            else:
                response_data["device_token"] = mobile_token["token"]
                response_data["device_id"] = mobile_token["device_id"]

        response = Response(response_data, status=status.HTTP_200_OK)
        response["Cache-Control"] = "no-store"
        return response


class ProfileView(APIView):
    permission_classes = (IsAuthenticated,)

    def get(self, request):
        return Response({"user": _serialize_user(request.user)})


class ZRouterReportListCreateView(APIView):
    permission_classes = (IsAuthenticated,)

    def get(self, request):
        reports = (
            ZRouterReport.objects.filter(user=request.user)
            .order_by("-recorded_at", "-pk")[:100]
        )
        serializer = ZRouterReportSerializer(reports, many=True)
        response = Response({"reports": serializer.data})
        response["Cache-Control"] = "no-store"
        return response

    def post(self, request):
        serializer = ZRouterReportSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        report = serializer.save(user=request.user)
        return Response(
            ZRouterReportSerializer(report).data,
            status=status.HTTP_201_CREATED,
        )


