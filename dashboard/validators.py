from pathlib import Path

from django.core.exceptions import ValidationError


MAX_REGISTRATION_FILE_SIZE = 10 * 1024 * 1024
FILE_SIGNATURES = {
    ".pdf": (b"%PDF-",),
    ".jpg": (b"\xff\xd8\xff",),
    ".jpeg": (b"\xff\xd8\xff",),
    ".png": (b"\x89PNG\r\n\x1a\n",),
}


def validate_registration_file(upload, image_only=False):
    extension = Path(upload.name).suffix.lower()
    allowed_extensions = {".jpg", ".jpeg", ".png"} if image_only else set(FILE_SIGNATURES)
    if extension not in allowed_extensions:
        raise ValidationError("Usa un archivo PDF, JPG o PNG válido.")
    if upload.size > MAX_REGISTRATION_FILE_SIZE:
        raise ValidationError("Cada archivo debe pesar como máximo 10 MB.")

    signature = upload.read(8)
    upload.seek(0)
    if not any(signature.startswith(value) for value in FILE_SIGNATURES[extension]):
        raise ValidationError("El contenido del archivo no coincide con su formato.")


def validate_registration_image(upload):
    validate_registration_file(upload, image_only=True)
