from django import forms
from django.contrib.auth import get_user_model, password_validation
from django.core.exceptions import ValidationError
from django.utils import timezone

from .models import AdditionalRegistrationDocument, OperatorRegistrationRecord
from .validators import validate_registration_file, validate_registration_image


class MultipleFileInput(forms.ClearableFileInput):
    allow_multiple_selected = True


class MultipleFileField(forms.FileField):
    widget = MultipleFileInput

    def clean(self, data, initial=None):
        if not data:
            return []
        files = data if isinstance(data, (list, tuple)) else [data]
        return [super(MultipleFileField, self).clean(file, initial) for file in files]


class DashboardUserCreationForm(forms.Form):
    email = forms.EmailField(label="Correo electrónico", max_length=150)
    password1 = forms.CharField(label="Contraseña", widget=forms.PasswordInput, strip=False)
    password2 = forms.CharField(
        label="Confirmar contraseña",
        widget=forms.PasswordInput,
        strip=False,
    )

    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        input_class = (
            "w-full rounded-xl border border-violet-400/25 bg-slate-950/70 "
            "px-3 py-2.5 text-sm text-white placeholder:text-slate-500 "
            "focus:border-violet-300 focus:outline-none focus:ring-2 "
            "focus:ring-violet-500/25"
        )
        for field_name, field in self.fields.items():
            field.widget.attrs["class"] = input_class
            field.widget.attrs["autocomplete"] = (
                "email" if field_name == "email" else "new-password"
            )

    def clean_email(self):
        email = self.cleaned_data["email"].strip().lower()
        user_model = get_user_model()
        if user_model.objects.filter(email__iexact=email).exists() or user_model.objects.filter(
            username__iexact=email
        ).exists():
            raise ValidationError("Ya existe una cuenta con ese correo.")
        return email

    def clean(self):
        cleaned_data = super().clean()
        email = cleaned_data.get("email")
        password1 = cleaned_data.get("password1")
        password2 = cleaned_data.get("password2")
        if password1 and password2 and password1 != password2:
            self.add_error("password2", "Las contraseñas no coinciden.")
        elif email and password1:
            candidate = get_user_model()(username=email, email=email)
            try:
                password_validation.validate_password(password1, candidate)
            except ValidationError as error:
                self.add_error("password1", error)
        return cleaned_data

    def save(self):
        if not self.is_valid():
            raise ValueError("No se puede guardar una cuenta inválida.")
        email = self.cleaned_data["email"]
        return get_user_model().objects.create_user(
            username=email,
            email=email,
            password=self.cleaned_data["password1"],
            is_active=True,
        )


class DashboardUserUpdateForm(forms.ModelForm):
    email = forms.EmailField(label="Correo electrónico", max_length=150)

    class Meta:
        model = get_user_model()
        fields = ("email", "first_name", "last_name", "is_active", "is_staff")
        labels = {
            "first_name": "Nombre",
            "last_name": "Apellidos",
            "is_active": "Cuenta activa",
            "is_staff": "Personal autorizado",
        }

    def __init__(
        self,
        *args,
        allow_staff_change=False,
        allow_status_change=True,
        **kwargs,
    ):
        super().__init__(*args, **kwargs)
        if not allow_staff_change:
            self.fields.pop("is_staff")
        if not allow_status_change:
            self.fields.pop("is_active")
        for field in self.fields.values():
            if isinstance(field.widget, forms.CheckboxInput):
                field.widget.attrs["class"] = (
                    "h-4 w-4 rounded border-violet-400/40 bg-slate-950 "
                    "text-violet-500 focus:ring-violet-400"
                )
            else:
                field.widget.attrs["class"] = (
                    "w-full rounded-xl border border-violet-400/25 "
                    "bg-slate-950/70 px-3 py-2.5 text-sm text-white "
                    "focus:border-violet-300 focus:outline-none "
                    "focus:ring-2 focus:ring-violet-500/25"
                )
            field.widget.attrs["autocomplete"] = "off"

    def clean_email(self):
        email = self.cleaned_data["email"].strip().lower()
        user_model = get_user_model()
        conflicting_email = user_model.objects.filter(email__iexact=email).exclude(
            pk=self.instance.pk
        )
        conflicting_username = user_model.objects.filter(username__iexact=email).exclude(
            pk=self.instance.pk
        )
        if conflicting_email.exists() or conflicting_username.exists():
            raise ValidationError("Ya existe una cuenta con ese correo o nombre de usuario.")
        return email

    def save(self, commit=True):
        user = super().save(commit=False)
        user.email = self.cleaned_data["email"]
        user.username = self.cleaned_data["email"]
        if commit:
            user.save()
            self.save_m2m()
        return user


class OperatorRegistrationForm(forms.Form):
    first_name = forms.CharField(label="Nombres", max_length=150)
    last_name = forms.CharField(label="Apellidos", max_length=150)
    date_of_birth = forms.DateField(
        label="Fecha de nacimiento",
        widget=forms.DateInput(attrs={"type": "date"}),
    )
    phone = forms.RegexField(
        label="Teléfono",
        regex=r"^[0-9+()\-\s]{8,20}$",
        error_messages={"invalid": "Ingresa un número telefónico válido."},
    )
    email = forms.EmailField(label="Correo electrónico", max_length=150)
    password1 = forms.CharField(
        label="Contraseña",
        widget=forms.PasswordInput,
        strip=False,
    )
    password2 = forms.CharField(
        label="Confirmar contraseña",
        widget=forms.PasswordInput,
        strip=False,
    )

    role = forms.ChoiceField(
        label="Función operativa",
        choices=OperatorRegistrationRecord.ROLE_CHOICES,
    )
    company = forms.CharField(label="Empresa", max_length=150)
    employee_number = forms.CharField(label="Número de empleado", max_length=50)
    license_number = forms.CharField(label="Número de licencia", max_length=50)

    curp = forms.CharField(label="CURP", min_length=18, max_length=18)
    rfc = forms.CharField(label="RFC", min_length=12, max_length=13)
    ine_identifier = forms.CharField(label="Identificador INE", max_length=30)
    address = forms.CharField(label="Domicilio", max_length=200)
    neighborhood = forms.CharField(label="Colonia", max_length=100)
    municipality = forms.CharField(label="Municipio", max_length=100)
    state = forms.CharField(label="Estado", max_length=100)
    postal_code = forms.RegexField(
        label="Código postal",
        regex=r"^\d{5}$",
        error_messages={"invalid": "Ingresa un código postal de 5 dígitos."},
    )

    ine_document = forms.FileField(
        label="INE (PDF, JPG o PNG)",
        validators=[validate_registration_file],
    )
    license_document = forms.FileField(
        label="Licencia (PDF, JPG o PNG)",
        validators=[validate_registration_file],
    )
    photo = forms.FileField(
        label="Fotografía (JPG o PNG)",
        validators=[validate_registration_image],
    )
    additional_documents = MultipleFileField(
        label="Documentos adicionales (opcional)",
        required=False,
        validators=[validate_registration_file],
    )
    privacy_consent = forms.BooleanField(
        label="Acepto el aviso de privacidad y el uso de mis datos para validar mi registro."
    )

    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        for field in self.fields.values():
            field.widget.attrs["class"] = (
                "w-full rounded-xl border border-violet-400/25 bg-slate-950/70 "
                "px-3 py-2.5 text-sm text-white placeholder:text-slate-500 "
                "focus:border-violet-300 focus:outline-none focus:ring-2 "
                "focus:ring-violet-500/25"
            )
        self.fields["additional_documents"].widget.attrs["accept"] = ".pdf,.jpg,.jpeg,.png"
        self.fields["additional_documents"].widget.attrs["multiple"] = True
        self.fields["ine_document"].widget.attrs["accept"] = ".pdf,.jpg,.jpeg,.png"
        self.fields["license_document"].widget.attrs["accept"] = ".pdf,.jpg,.jpeg,.png"
        self.fields["photo"].widget.attrs["accept"] = ".jpg,.jpeg,.png"
        for field_name in ("ine_document", "license_document", "photo", "additional_documents"):
            self.fields[field_name].widget.attrs["class"] += " z-registration-file"
        self.fields["date_of_birth"].widget.attrs["class"] += " z-registration-date"
        self.fields["role"].widget.attrs["class"] += " z-registration-select pr-10"
        self.fields["curp"].widget.attrs["maxlength"] = "18"
        self.fields["rfc"].widget.attrs["maxlength"] = "13"
        self.fields["postal_code"].widget.attrs["inputmode"] = "numeric"
        self.fields["privacy_consent"].widget.attrs["class"] = (
            "mt-1 h-4 w-4 rounded border-violet-400 bg-slate-950 text-violet-500 "
            "focus:ring-violet-400"
        )

    def clean_email(self):
        email = self.cleaned_data["email"].strip().lower()
        user_model = get_user_model()
        if user_model.objects.filter(email__iexact=email).exists() or user_model.objects.filter(
            username__iexact=email
        ).exists():
            raise ValidationError("Ya existe una cuenta o solicitud con ese correo.")
        return email

    def clean_curp(self):
        value = self.cleaned_data["curp"].strip().upper()
        if not value.isalnum():
            raise ValidationError("La CURP debe contener 18 letras o números.")
        return value

    def clean_date_of_birth(self):
        date_of_birth = self.cleaned_data["date_of_birth"]
        if date_of_birth > timezone.localdate():
            raise ValidationError("La fecha de nacimiento no puede ser futura.")
        return date_of_birth

    def clean_rfc(self):
        value = self.cleaned_data["rfc"].strip().upper()
        if not value.replace("&", "").isalnum():
            raise ValidationError("El RFC contiene caracteres no válidos.")
        return value

    def clean(self):
        cleaned_data = super().clean()
        extra_documents = cleaned_data.get("additional_documents", [])
        if len(extra_documents) > 5:
            self.add_error("additional_documents", "Puedes adjuntar hasta 5 documentos adicionales.")
        elif sum(upload.size for upload in extra_documents) > 20 * 1024 * 1024:
            self.add_error("additional_documents", "Los documentos adicionales no pueden superar 20 MB en total.")

        password1 = cleaned_data.get("password1")
        password2 = cleaned_data.get("password2")
        if password1 and password2 and password1 != password2:
            self.add_error("password2", "Las contraseñas no coinciden.")
        elif password1 and cleaned_data.get("email"):
            if len(password1) < 12:
                self.add_error("password1", "La contraseña debe tener al menos 12 caracteres.")
            else:
                candidate = get_user_model()(
                    username=cleaned_data["email"],
                    email=cleaned_data["email"],
                    first_name=cleaned_data.get("first_name", ""),
                    last_name=cleaned_data.get("last_name", ""),
                )
                try:
                    password_validation.validate_password(password1, candidate)
                except ValidationError as error:
                    self.add_error("password1", error)
        return cleaned_data

    def save(self):
        if not self.is_valid():
            raise ValueError("No se puede guardar un registro inválido.")

        data = self.cleaned_data
        user_model = get_user_model()
        user = user_model.objects.create_user(
            username=data["email"],
            email=data["email"],
            first_name=data["first_name"].strip(),
            last_name=data["last_name"].strip(),
            password=data["password1"],
            is_active=False,
        )
        registration = OperatorRegistrationRecord.objects.create(
            user=user,
            date_of_birth=data["date_of_birth"],
            phone=data["phone"].strip(),
            role=data["role"],
            company=data["company"].strip(),
            employee_number=data["employee_number"].strip(),
            license_number=data["license_number"].strip(),
            curp=data["curp"],
            rfc=data["rfc"],
            ine_identifier=data["ine_identifier"].strip(),
            address=data["address"].strip(),
            neighborhood=data["neighborhood"].strip(),
            municipality=data["municipality"].strip(),
            state=data["state"].strip(),
            postal_code=data["postal_code"],
            privacy_consent=data["privacy_consent"],
        )
        registration.ine_document = data["ine_document"]
        registration.license_document = data["license_document"]
        registration.photo = data["photo"]
        registration.save(update_fields=("ine_document", "license_document", "photo"))

        for upload in data["additional_documents"]:
            AdditionalRegistrationDocument.objects.create(
                registration=registration,
                file=upload,
            )
        return registration
