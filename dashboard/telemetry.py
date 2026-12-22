import hashlib
import math
import secrets
import uuid
from collections import deque
from datetime import datetime, timedelta, timezone as datetime_timezone
from threading import RLock

from django.conf import settings
from django.db import transaction
from django.utils import timezone

from .models import (
    MobileDeviceCredential,
    OperatorRegistrationRecord,
)


MAX_TELEMETRY_SPEED_METERS_PER_SECOND = 100
EARTH_RADIUS_METERS = 6_371_008.8
TELEMETRY_DEVICE_ONLINE_TIMEOUT_SECONDS = 15
_LIVE_TELEMETRY_STATE_TTL_SECONDS = 60
_RECENT_EVENT_LIMIT = 256
_live_telemetry_lock = RLock()
_live_telemetry_states = {}


class TelemetryInputError(ValueError):
    pass


def issue_mobile_device_token(user, device_id):
    try:
        normalized_device_id = str(uuid.UUID(device_id))
    except (TypeError, ValueError, AttributeError) as error:
        raise TelemetryInputError("El identificador del dispositivo no es válido.") from error

    registration = OperatorRegistrationRecord.objects.filter(
        user=user,
    ).first()
    if not user.is_active:
        raise TelemetryInputError("La cuenta del operador no está aprobada.")
    if registration is not None and registration.status != OperatorRegistrationRecord.STATUS_APPROVED:
        raise TelemetryInputError("La cuenta del operador no está aprobada.")

    token = secrets.token_urlsafe(32)
    now = timezone.now()
    expires_at = now + timedelta(seconds=settings.MOBILE_DEVICE_TOKEN_TTL_SECONDS)
    digest = hashlib.sha256(token.encode("utf-8")).hexdigest()

    with transaction.atomic():
        MobileDeviceCredential.objects.filter(
            device_id=normalized_device_id,
            revoked_at__isnull=True,
        ).update(revoked_at=now)
        MobileDeviceCredential.objects.create(
            user=user,
            device_id=normalized_device_id,
            token_digest=digest,
            expires_at=expires_at,
        )

    return {
        "token": token,
        "device_id": normalized_device_id,
        "operator_id": registration.employee_number if registration is not None else user.username,
        "operator_name": user.get_full_name().strip() or user.get_username(),
        "expires_at": expires_at.isoformat(),
    }


def authenticate_mobile_device_token(token):
    if not isinstance(token, str) or not token or len(token) > 512:
        return None
    digest = hashlib.sha256(token.encode("utf-8")).hexdigest()
    now = timezone.now()
    credential = (
        MobileDeviceCredential.objects.select_related("user")
        .filter(
            token_digest=digest,
            revoked_at__isnull=True,
            expires_at__gt=now,
            user__is_active=True,
        )
        .first()
    )
    if credential is None:
        return None

    registration = OperatorRegistrationRecord.objects.filter(user=credential.user).first()
    if registration is not None and registration.status != OperatorRegistrationRecord.STATUS_APPROVED:
        return None

    return credential


def _number(payload, field, minimum, maximum, optional=False):
    value = payload.get(field)
    if value is None and optional:
        return None
    if isinstance(value, bool):
        raise TelemetryInputError(f"El campo {field} debe ser numérico.")
    try:
        number = float(value)
    except (TypeError, ValueError) as error:
        raise TelemetryInputError(f"El campo {field} debe ser numérico.") from error
    if not math.isfinite(number) or not minimum <= number <= maximum:
        raise TelemetryInputError(f"El campo {field} está fuera de rango.")
    return number


def _percentage(payload, field):
    value = _number(payload, field, 0, 100, optional=True)
    if value is None:
        return None
    if not value.is_integer():
        raise TelemetryInputError(f"El campo {field} debe ser un porcentaje entero.")
    return int(value)


def _parse_telemetry(payload, credential):
    if not isinstance(payload, dict) or payload.get("type") != "location":
        raise TelemetryInputError("Se esperaba un evento location.")

    if payload.get("deviceId") != credential.device_id:
        raise TelemetryInputError("El evento no pertenece al dispositivo autenticado.")

    try:
        event_id = str(uuid.UUID(str(payload.get("eventId", ""))))
    except (TypeError, ValueError, AttributeError) as error:
        raise TelemetryInputError("El identificador del evento no es válido.") from error

    raw_timestamp = payload.get("timestamp")
    if isinstance(raw_timestamp, bool):
        raise TelemetryInputError("La marca de tiempo no es válida.")
    try:
        timestamp_millis = int(raw_timestamp)
    except (TypeError, ValueError, OverflowError) as error:
        raise TelemetryInputError("La marca de tiempo no es válida.") from error
    if timestamp_millis <= 0 or timestamp_millis > int((timezone.now() + timedelta(minutes=5)).timestamp() * 1000):
        raise TelemetryInputError("La marca de tiempo está fuera de rango.")
    recorded_at = datetime.fromtimestamp(timestamp_millis / 1000, tz=datetime_timezone.utc)

    speed_meters_per_second = _number(
        payload,
        "speedMetersPerSecond",
        0,
        MAX_TELEMETRY_SPEED_METERS_PER_SECOND,
    )
    accuracy = _number(payload, "accuracyMeters", -1, 10000, optional=True)
    bearing = _number(payload, "bearingDegrees", 0, 360, optional=True)
    ambient_temperature = _number(payload, "ambientTemperatureC", -80, 80, optional=True)
    humidity_percent = _percentage(payload, "humidityPercent")
    phone_battery_percent = _percentage(payload, "phoneBatteryPercent")
    vehicle_temperature = _number(payload, "vehicleTemperatureC", -80, 250, optional=True)
    odometer_km = _number(payload, "odometerKm", 0, 10_000_000, optional=True)

    return {
        "event_id": event_id,
        "recorded_at": recorded_at,
        "latitude": _number(payload, "latitude", -90, 90),
        "longitude": _number(payload, "longitude", -180, 180),
        "accuracy_meters": None if accuracy is None or accuracy < 0 else accuracy,
        "speed_kmh": speed_meters_per_second * 3.6,
        "bearing_degrees": bearing,
        "ambient_temperature_c": ambient_temperature,
        "humidity_percent": humidity_percent,
        "phone_battery_percent": phone_battery_percent,
        "vehicle_temperature_c": vehicle_temperature,
        "odometer_km": odometer_km,
    }


def _distance_meters(latitude_one, longitude_one, latitude_two, longitude_two):
    lat_one = math.radians(latitude_one)
    lat_two = math.radians(latitude_two)
    delta_lat = lat_two - lat_one
    delta_lon = math.radians(longitude_two - longitude_one)
    haversine = (
        math.sin(delta_lat / 2) ** 2
        + math.cos(lat_one) * math.cos(lat_two) * math.sin(delta_lon / 2) ** 2
    )
    return 2 * EARTH_RADIUS_METERS * math.asin(min(1, math.sqrt(haversine)))


def _serialize_live_device(state, received_at):
    return {
        "deviceId": state["device_id"],
        "operatorId": state["operator_code"],
        "latitude": state["latitude"],
        "longitude": state["longitude"],
        "accuracyMeters": state["accuracy_meters"],
        "speedKmh": state["speed_kmh"],
        "bearingDegrees": state["bearing_degrees"],
        "gpsDistanceKm": round(state["gps_distance_km"], 3),
        "odometerKm": state["odometer_km"],
        "ambientTemperatureC": state["ambient_temperature_c"],
        "humidityPercent": state["humidity_percent"],
        "phoneBatteryPercent": state["phone_battery_percent"],
        "vehicleTemperatureC": state["vehicle_temperature_c"],
        "recordedAt": state["recorded_at"].isoformat() if state["recorded_at"] else None,
        "receivedAt": received_at.isoformat(),
        "online": True,
    }


def _serialize_live_point(sample, distance_increment_km, gps_distance_km):
    return {
        "eventId": sample["event_id"],
        "recordedAt": sample["recorded_at"].isoformat(),
        "latitude": sample["latitude"],
        "longitude": sample["longitude"],
        "accuracyMeters": sample["accuracy_meters"],
        "speedKmh": sample["speed_kmh"],
        "bearingDegrees": sample["bearing_degrees"],
        "distanceIncrementKm": round(distance_increment_km, 4),
        "gpsDistanceKm": round(gps_distance_km, 3),
        "ambientTemperatureC": sample["ambient_temperature_c"],
        "humidityPercent": sample["humidity_percent"],
        "phoneBatteryPercent": sample["phone_battery_percent"],
        "vehicleTemperatureC": sample["vehicle_temperature_c"],
        "odometerKm": sample["odometer_km"],
    }


def clear_live_telemetry():
    with _live_telemetry_lock:
        _live_telemetry_states.clear()


def ingest_mobile_telemetry(credential, payload):
    sample = _parse_telemetry(payload, credential)
    registration = OperatorRegistrationRecord.objects.filter(
        user=credential.user,
    ).first()
    if registration is not None and registration.status != OperatorRegistrationRecord.STATUS_APPROVED:
        raise TelemetryInputError("La cuenta del operador no está aprobada.")
    operator_code = (
        registration.employee_number
        if registration is not None
        else credential.user.get_username()
    )
    now = timezone.now()
    with _live_telemetry_lock:
        expired_device_ids = [
            device_id
            for device_id, current_state in _live_telemetry_states.items()
            if (now - current_state["last_seen_at"]).total_seconds()
            > _LIVE_TELEMETRY_STATE_TTL_SECONDS
        ]
        for expired_device_id in expired_device_ids:
            del _live_telemetry_states[expired_device_id]

        state = _live_telemetry_states.get(credential.device_id)
        if state is not None and (
            now - state["last_seen_at"]
        ).total_seconds() > TELEMETRY_DEVICE_ONLINE_TIMEOUT_SECONDS:
            state = None

        if state is not None and sample["event_id"] in state["recent_points"]:
            return {
                "duplicate": True,
                "point": state["recent_points"][sample["event_id"]],
                "snapshot": _serialize_live_device(state, now),
            }

        if state is None:
            state = {
                "device_id": credential.device_id,
                "operator_code": operator_code,
                "latitude": None,
                "longitude": None,
                "accuracy_meters": None,
                "speed_kmh": 0.0,
                "bearing_degrees": None,
                "gps_distance_km": 0.0,
                "odometer_km": None,
                "ambient_temperature_c": None,
                "humidity_percent": None,
                "phone_battery_percent": None,
                "vehicle_temperature_c": None,
                "recorded_at": None,
                "last_seen_at": now,
                "event_ids": deque(),
                "recent_points": {},
            }
            _live_telemetry_states[credential.device_id] = state

        distance_increment_km = 0.0
        is_latest = state["recorded_at"] is None or sample["recorded_at"] >= state["recorded_at"]
        if is_latest and state["recorded_at"] is not None:
            elapsed_seconds = (sample["recorded_at"] - state["recorded_at"]).total_seconds()
            if elapsed_seconds > 0:
                distance_meters = _distance_meters(
                    state["latitude"],
                    state["longitude"],
                    sample["latitude"],
                    sample["longitude"],
                )
                accuracy_threshold = max(
                    3.0,
                    ((state["accuracy_meters"] or 0) + (sample["accuracy_meters"] or 0)) * 0.5,
                )
                inferred_speed_kmh = distance_meters / elapsed_seconds * 3.6
                if distance_meters >= accuracy_threshold and inferred_speed_kmh <= 160:
                    distance_increment_km = distance_meters / 1000
                    state["gps_distance_km"] += distance_increment_km

        state["last_seen_at"] = now
        if is_latest:
            state["recorded_at"] = sample["recorded_at"]
            state["latitude"] = sample["latitude"]
            state["longitude"] = sample["longitude"]
            state["accuracy_meters"] = sample["accuracy_meters"]
            state["speed_kmh"] = sample["speed_kmh"]
            state["bearing_degrees"] = sample["bearing_degrees"]
            for sample_key, state_key in (
                ("ambient_temperature_c", "ambient_temperature_c"),
                ("humidity_percent", "humidity_percent"),
                ("phone_battery_percent", "phone_battery_percent"),
                ("vehicle_temperature_c", "vehicle_temperature_c"),
                ("odometer_km", "odometer_km"),
            ):
                if sample[sample_key] is not None:
                    state[state_key] = sample[sample_key]

        point = _serialize_live_point(
            sample,
            distance_increment_km,
            state["gps_distance_km"],
        )
        if len(state["event_ids"]) >= _RECENT_EVENT_LIMIT:
            expired_event_id = state["event_ids"].popleft()
            state["recent_points"].pop(expired_event_id, None)
        state["event_ids"].append(sample["event_id"])
        state["recent_points"][sample["event_id"]] = point
        return {
            "duplicate": False,
            "point": point,
            "snapshot": _serialize_live_device(state, now),
        }
