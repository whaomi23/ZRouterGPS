from datetime import timedelta

from django.contrib.auth import authenticate, get_user_model
from django.utils import timezone
from rest_framework import serializers
from rest_framework.exceptions import AuthenticationFailed
from rest_framework_simplejwt.tokens import RefreshToken

from dashboard.models import ZRouterReport


class LoginSerializer(serializers.Serializer):
    username = serializers.CharField(max_length=254, trim_whitespace=True)
    password = serializers.CharField(
        max_length=128,
        trim_whitespace=False,
        write_only=True,
    )
    deviceId = serializers.UUIDField(
        required=False,
        write_only=True,
        source="device_id",
    )

    def validate(self, attrs):
        request = self.context.get("request")
        identifier = attrs["username"]
        user = authenticate(
            request=request,
            username=identifier,
            password=attrs["password"],
        )

        if user is None and "@" in identifier:
            user_model = get_user_model()
            matching_user = user_model.objects.filter(email__iexact=identifier).first()
            if matching_user is not None:
                user = authenticate(
                    request=request,
                    username=matching_user.get_username(),
                    password=attrs["password"],
                )

        if user is None or not user.is_active:
            raise AuthenticationFailed("Usuario o contraseña incorrectos.")

        refresh = RefreshToken.for_user(user)
        attrs["user"] = user
        attrs["refresh"] = str(refresh)
        attrs["access"] = str(refresh.access_token)
        return attrs


class ZRouterReportSerializer(serializers.ModelSerializer):
    class Meta:
        model = ZRouterReport
        fields = (
            "id",
            "device_id",
            "latitude",
            "longitude",
            "accuracy_meters",
            "speed_kmh",
            "status",
            "payload",
            "recorded_at",
            "received_at",
        )
        read_only_fields = ("id", "received_at")

    def validate_latitude(self, value):
        if value is not None and not -90 <= value <= 90:
            raise serializers.ValidationError("La latitud debe estar entre -90 y 90.")
        return value

    def validate_longitude(self, value):
        if value is not None and not -180 <= value <= 180:
            raise serializers.ValidationError("La longitud debe estar entre -180 y 180.")
        return value

    def validate_accuracy_meters(self, value):
        if value is not None and value < 0:
            raise serializers.ValidationError("La precisión no puede ser negativa.")
        return value

    def validate_speed_kmh(self, value):
        if value is not None and value < 0:
            raise serializers.ValidationError("La velocidad no puede ser negativa.")
        return value

    def validate_payload(self, value):
        if not isinstance(value, dict):
            raise serializers.ValidationError("El payload debe ser un objeto JSON.")
        return value

    def validate(self, attrs):
        if (
            attrs.get("recorded_at")
            and attrs["recorded_at"] > timezone.now() + timedelta(minutes=5)
        ):
            raise serializers.ValidationError(
                {"recorded_at": "La fecha del reporte no puede estar en el futuro."}
            )
        return attrs
