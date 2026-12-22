# ZRouter GPS — plataforma web y móvil

Panel de control organizado como aplicación Django, con una plantilla base y
una plantilla independiente para cada módulo.

<p align="center">
  <a href="https://github.com/whaomi23">
    <img alt="GitHub: whaomi23" src="https://img.shields.io/badge/GitHub-whaomi23-181717?style=for-the-badge&amp;logo=github&amp;logoColor=white">
  </a>
  <img alt="Visitas" src="https://komarev.com/ghpvc/?username=whaomi23&amp;label=Visitas&amp;style=for-the-badge&amp;color=7B61FF">
  <img alt="Ingeniería de software" src="https://img.shields.io/badge/Software-Engineering-7B61FF?style=for-the-badge">
</p>

<p align="center">
  <img alt="Python 3" src="https://img.shields.io/badge/Python-3-3776AB?style=for-the-badge&amp;logo=python&amp;logoColor=white">
  <img alt="Django 5.2" src="https://img.shields.io/badge/Django-5.2-092E20?style=for-the-badge&amp;logo=django&amp;logoColor=white">
  <img alt="Java 11" src="https://img.shields.io/badge/Java-11-ED8B00?style=for-the-badge&amp;logo=openjdk&amp;logoColor=white">
  <img alt="Android API 34+" src="https://img.shields.io/badge/Android-API%2034%2B-3DDC84?style=for-the-badge&amp;logo=android&amp;logoColor=white">
  <img alt="PostgreSQL" src="https://img.shields.io/badge/PostgreSQL-Database-4169E1?style=for-the-badge&amp;logo=postgresql&amp;logoColor=white">
  <img alt="Redis" src="https://img.shields.io/badge/Redis-Channel%20layer-DC382D?style=for-the-badge&amp;logo=redis&amp;logoColor=white">
  <img alt="Socket.IO" src="https://img.shields.io/badge/Socket.IO-Mobile%20telemetry-010101?style=for-the-badge&amp;logo=socketdotio&amp;logoColor=white">
</p>

[![Short de ZRouter — abrir en YouTube](https://img.youtube.com/vi/_7oe2vZugIk/hq2.jpg)](https://youtube.com/shorts/_7oe2vZugIk)

## Capturas del panel web

Estas imágenes muestran las pantallas web compartidas del proyecto.

<table>
  <tr>
    <td><img src="Apk/ZRG/docs/screenshots/panel-inicio.png" alt="Panel web: inicio y mapa de operaciones" width="480"></td>
    <td><img src="Apk/ZRG/docs/screenshots/panel-usuarios.png" alt="Panel web: administración de usuarios" width="480"></td>
  </tr>
  <tr>
    <td><img src="Apk/ZRG/docs/screenshots/panel-websockets.png" alt="Panel web: telemetría WebSockets" width="480"></td>
    <td><img src="Apk/ZRG/docs/screenshots/panel-login.png" alt="Panel web: inicio de sesión" width="480"></td>
  </tr>
</table>

## Arquitectura global: clientes y servidor

ZRouter GPS se compone de un **panel web**, una **app Android** y un backend
Django/ASGI. Caddy termina HTTPS y reenvía las solicitudes al servidor Daphne;
el backend atiende páginas y API REST, el transporte Socket.IO del móvil y los
WebSockets del panel.

```mermaid
flowchart LR
  subgraph Clientes
    B[Browser<br/>panel web]
    A[Android app<br/>Java]
    SQ[SQLite local<br/>cola y logística]
    KS[Android Keystore<br/>JWT y token cifrados]
    A --> SQ
    A --> KS
    KS -->|tokens para solicitudes| A
  end

  B -->|HTTPS: HTML y API| C[Caddy<br/>TLS / ACME]
  B -->|WSS /ws/dashboard/telemetry/| C
  A -->|HTTPS REST: login, reportes y chat| C
  A -->|Socket.IO polling /socket.io/<br/>evento location| C
  C -->|/static/*| SF[staticfiles]
  C -->|reverse proxy 127.0.0.1:8000| D[Daphne / ASGI]

  subgraph Backend
    D --> H[Django: páginas y API REST]
    D --> S[Socket.IO ASGI]
    D --> W[Channels WebSocket]
    S --> T[Validación y estado de telemetría<br/>en memoria del proceso]
    T -->|ACK eventId| A
    T -->|group_send dashboard_telemetry| CL[Channel layer]
    W -->|eventos por conexión WSS existente<br/>personal activo| B
  end

  H --> PG[(PostgreSQL)]
  H --> UP[private_uploads<br/>documentos y adjuntos privados]
  CL --> R[Redis producción<br/>InMemory desarrollo]
  R --> W

  A -->|mapa, radar y clima| EXT[OpenStreetMap<br/>RainViewer / Open-Meteo]
  B -->|UI y globo| CDN[Tailwind / amCharts CDN]
```

### Tecnologías por componente

| Componente | Tecnologías |
| --- | --- |
| Panel web | <img alt="Python 3" src="https://img.shields.io/badge/Python-3-3776AB?style=flat-square&amp;logo=python&amp;logoColor=white"> <img alt="Django 5.2" src="https://img.shields.io/badge/Django-5.2-092E20?style=flat-square&amp;logo=django&amp;logoColor=white"> <img alt="HTML5" src="https://img.shields.io/badge/HTML5-HTML-E34F26?style=flat-square&amp;logo=html5&amp;logoColor=white"> <img alt="CSS3" src="https://img.shields.io/badge/CSS3-CSS-1572B6?style=flat-square&amp;logo=css3&amp;logoColor=white"> <img alt="JavaScript" src="https://img.shields.io/badge/JavaScript-JS-F7DF1E?style=flat-square&amp;logo=javascript&amp;logoColor=black"> <img alt="Tailwind CSS" src="https://img.shields.io/badge/Tailwind-CSS-06B6D4?style=flat-square&amp;logo=tailwindcss&amp;logoColor=white"> <img alt="Vue 3" src="https://img.shields.io/badge/Vue-3-4FC08D?style=flat-square&amp;logo=vuedotjs&amp;logoColor=white"> <img alt="amCharts 5" src="https://img.shields.io/badge/amCharts-5-5B3CC4?style=flat-square"> <img alt="SVG y Flaticon" src="https://img.shields.io/badge/SVG-Flaticon-FFB13B?style=flat-square"><br>Plantillas Django/MVT; Tailwind CSS por CDN; amCharts 5 para el globo; Vue 3 para la vista de usuarios; iconos SVG/Flaticon. |
| API y autenticación | <img alt="Django REST Framework" src="https://img.shields.io/badge/Django-REST%20Framework-092E20?style=flat-square&amp;logo=django&amp;logoColor=white"> <img alt="SimpleJWT" src="https://img.shields.io/badge/SimpleJWT-JWT-8247E5?style=flat-square"> <img alt="JSON" src="https://img.shields.io/badge/JSON-API-000000?style=flat-square&amp;logo=json&amp;logoColor=white"> <img alt="Bearer" src="https://img.shields.io/badge/Bearer-Auth-4B5563?style=flat-square"><br>Endpoints autenticados con `Bearer`. |
| Tiempo real | <img alt="Daphne ASGI" src="https://img.shields.io/badge/Daphne-ASGI-092E20?style=flat-square&amp;logo=django&amp;logoColor=white"> <img alt="Django Channels" src="https://img.shields.io/badge/Django-Channels-092E20?style=flat-square&amp;logo=django&amp;logoColor=white"> <img alt="Socket.IO" src="https://img.shields.io/badge/Socket.IO-Long%20polling-010101?style=flat-square&amp;logo=socketdotio&amp;logoColor=white"> <img alt="Redis" src="https://img.shields.io/badge/Redis-Channel%20layer-DC382D?style=flat-square&amp;logo=redis&amp;logoColor=white"> <img alt="WebSocket" src="https://img.shields.io/badge/WebSocket-Dashboard-6A5ACD?style=flat-square"><br>Android usa Socket.IO con HTTP long-polling para ubicación; el navegador usa WebSocket para recibir eventos del panel. |
| App móvil | <img alt="Java 11" src="https://img.shields.io/badge/Java-11-ED8B00?style=flat-square&amp;logo=openjdk&amp;logoColor=white"> <img alt="Android API 34 a 36" src="https://img.shields.io/badge/Android-API%2034%E2%80%9336-3DDC84?style=flat-square&amp;logo=android&amp;logoColor=white"> <img alt="Material Design" src="https://img.shields.io/badge/Material-Design-757575?style=flat-square&amp;logo=materialdesign&amp;logoColor=white"> <img alt="Retrofit" src="https://img.shields.io/badge/Retrofit-HTTP-48B983?style=flat-square"> <img alt="OkHttp" src="https://img.shields.io/badge/OkHttp-HTTP-3C3C3D?style=flat-square"> <img alt="Gson" src="https://img.shields.io/badge/Gson-JSON-4285F4?style=flat-square&amp;logo=json&amp;logoColor=white"> <img alt="Socket.IO client" src="https://img.shields.io/badge/Socket.IO-Android-010101?style=flat-square&amp;logo=socketdotio&amp;logoColor=white"> <img alt="osmdroid" src="https://img.shields.io/badge/osmdroid-OpenStreetMap-7EBC6F?style=flat-square&amp;logo=openstreetmap&amp;logoColor=white"> <img alt="Firebase Analytics" src="https://img.shields.io/badge/Firebase-Analytics-FFCA28?style=flat-square&amp;logo=firebase&amp;logoColor=black"> |
| Persistencia y archivos | <img alt="PostgreSQL" src="https://img.shields.io/badge/PostgreSQL-Server-4169E1?style=flat-square&amp;logo=postgresql&amp;logoColor=white"> <img alt="SQLite" src="https://img.shields.io/badge/SQLite-Android%20local-003B57?style=flat-square&amp;logo=sqlite&amp;logoColor=white"> <img alt="Archivos protegidos" src="https://img.shields.io/badge/Private-Uploads-6B7280?style=flat-square"><br>`private_uploads/` almacena adjuntos y documentos protegidos. |
| Frontera pública | <img alt="Caddy" src="https://img.shields.io/badge/Caddy-HTTPS-1F88C0?style=flat-square&amp;logo=caddy&amp;logoColor=white"> <img alt="ACME TLS" src="https://img.shields.io/badge/ACME-TLS-4B5563?style=flat-square"> <img alt="Daphne ASGI" src="https://img.shields.io/badge/Daphne-ASGI-092E20?style=flat-square&amp;logo=django&amp;logoColor=white"><br>Certificados, archivos estáticos y proxy inverso hacia Daphne. |
| Servicios cartográficos/clima | <img alt="OpenStreetMap" src="https://img.shields.io/badge/OpenStreetMap-Maps-7EBC6F?style=flat-square&amp;logo=openstreetmap&amp;logoColor=white"> <img alt="RainViewer" src="https://img.shields.io/badge/RainViewer-Radar-4A90E2?style=flat-square"> <img alt="Open-Meteo" src="https://img.shields.io/badge/Open--Meteo-Weather-2F80ED?style=flat-square"> <img alt="amCharts 5" src="https://img.shields.io/badge/amCharts-Globe-5B3CC4?style=flat-square"><br>Android usa OpenStreetMap, mosaicos RainViewer y Open-Meteo; el globo web usa amCharts y una imagen satelital externa. |

### Flujo principal de comunicación

1. El navegador obtiene HTML del servidor Django detrás de Caddy. Cuando un
   usuario autorizado abre `/websockets/`, su navegador inicia
   `/ws/dashboard/telemetry/` y recibe eventos `telemetry_update`.
2. Android inicia sesión en `POST /api/login/`; Django entrega JWT y un token de
   dispositivo. El móvil conserva esos tokens cifrados y la contraseña de
   PostgreSQL nunca llega al APK.
3. El servicio de seguimiento toma ubicación cada 5 segundos, la guarda primero
   en SQLite y la emite por Socket.IO con un `eventId`. Django valida el token y
   el evento; el ACK permite quitarlo de la cola y Channels publica la
   actualización al panel.
4. El chat de equipo y los reportes puntuales usan API HTTP autenticada. El chat
   sincroniza periódicamente; los reportes REST quedan almacenados en PostgreSQL.
5. Redis comunica los eventos de Channels entre procesos ASGI en producción.
   Redis **no** vuelve persistente la telemetría.

### Límites importantes del estado actual

- La telemetría continua se conserva en memoria del proceso Django, no en
  `MobileTelemetryPoint` ni `TelemetryDeviceState`; se pierde al reiniciar el
  proceso. Solo los reportes puntuales `ZRouterReport` tienen persistencia en
  PostgreSQL.
- El backend declara `/ws/mobile/telemetry/`, pero el cliente Android actual
  envía ubicación por Socket.IO `/socket.io/`; son transportes distintos.
- Android emite eventos operativos `operation_event`, pero el servidor actual
  no implementa su handler/ACK; permanecen pendientes en el dispositivo.
- El mapa/globo del inicio web contiene datos de demostración. La telemetría en
  vivo se ve en el módulo `/websockets/`.
- Para permisos, pantallas, detalles móviles y compilación, consulta la
  [guía Android](./Apk/ZRG/README.md).

## Ejecutar en Windows

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
python manage.py migrate
python manage.py runserver
```

Las variables de conexión local se cargan desde `.env` automáticamente.
Completa ese archivo con los valores de `.env.example`; `.env` está excluido
del repositorio y no debe compartirse ni subirse.

### Crear usuarios para el panel y Android

Inicia sesión en `http://127.0.0.1:8000/admin/` con una cuenta de
administrador y abre **Usuarios**. Crea la cuenta con el correo electrónico
también en el campo **Nombre de usuario** y define la contraseña.

Para crear la cuenta inicial desde PowerShell puedes usar:

```powershell
python manage.py createsuperuser --username usuario@empresa.com --email usuario@empresa.com
```

Las cuentas normales creadas desde el administrador están activas y pueden
iniciar sesión en Django y vincular el dispositivo Android contra
`POSTGRES_DB=ZRG`. El APK usa `POSTGRES_DB=ZRG` a través del servidor Django;
no se conecta directamente a PostgreSQL ni necesita almacenar la contraseña
de PostgreSQL.

En **Usuarios**, el personal autorizado puede editar correo, nombre y estado de
las cuentas; solo un superusuario puede cambiar el rol de personal autorizado.
La acción **Eliminar** borra permanentemente la cuenta y los datos relacionados,
no permite eliminar la cuenta activa ni al último superusuario activo, y muestra
un aviso si una solicitud o dispositivo protegido impide el borrado.

### Acceso desde la red local

Para acceder desde otros equipos de la misma red LAN, inicia el servidor con
`python manage.py runserver 0.0.0.0:8080` y permite el nombre de equipo o la IP
mediante `DJANGO_ALLOWED_HOSTS`. La configuración local predeterminada ya
incluye `192.168.1.106`; para otro entorno puedes establecer, por ejemplo,
`$env:DJANGO_ALLOWED_HOSTS = "localhost,127.0.0.1,192.168.1.50"` antes de iniciar.

Para usar Android sin ngrok, conecta el teléfono y la PC a la misma red Wi-Fi.
Inicia Django escuchando en la red local:

```powershell
python manage.py runserver 0.0.0.0:8080
```

El APK de desarrollo apunta por defecto a `http://192.168.1.106:8080/`. Si la IP
de la PC cambia, compílalo con
`-PzrouterDjangoBaseUrl=http://IP-DE-LA-PC:8080` y agrega esa IP a
`DJANGO_ALLOWED_HOSTS`. HTTP se permite solo para IP privadas en el APK debug;
no uses esta conexión en redes públicas.

### Registro de cuentas y documentos

Para revisar solicitudes de registro, crea una cuenta de personal autorizado
con `python manage.py createsuperuser`, inicia sesión y abre
`/registro/revision/` (también aparece un acceso en el directorio de Usuarios).
Las cuentas nuevas permanecen desactivadas hasta su aprobación. Los documentos
se guardan en `private_uploads/` y solo el personal autenticado puede descargarlos
desde la revisión; mantén esa carpeta fuera de cualquier servidor de archivos
públicos y haz cumplir el aviso de privacidad y los plazos de retención aplicables.

El formulario de alta está disponible en `/registro/` y desde la pantalla de
inicio de sesión. Acepta PDF/JPG/PNG de hasta 10 MB por archivo; las fotos deben
ser JPG/PNG.

### Rutas y estructura del panel

Abre `http://127.0.0.1:8000/`. Las rutas de cada panel también están disponibles
en `/usuarios/`, `/sesiones/`, `/websockets/`, `/soporte/`, `/organizacion/`,
`/programacion/`, `/seguridad/` y `/configuracion/`.

La app separa sus responsabilidades siguiendo el patrón MVC/MVT de Django: los
modelos y datos están en `dashboard/models.py` y `dashboard/repositories.py`,
el controlador HTTP en `dashboard/controllers.py`, y la estructura compartida
en `dashboard/templates/dashboard/command_center.html`. Cada panel se renderiza
como HTML desde `dashboard/templates/dashboard/panels/`; JavaScript queda para
interacciones y elementos visuales dinámicos como el mapa. Los estilos externos
están agrupados por base, componentes y layout en
`static/dashboard/commandcenter/css/`. `dashboard/urls.py` conecta las rutas
con sus controladores. El login mantiene sus estilos y scripts en
`static/dashboard/login/`.

### Chats y archivos

Solo las cuentas activas aprobadas (y el personal autorizado) pueden usar los
chats; las sesiones de demostración no habilitan mensajes. El chat privado 1:1
permite adjuntar imágenes, PDF, DOCX y XLSX de hasta 10 MB por archivo, editar
y eliminar mensajes propios, y ocultar la conversación solo para quien la
elimina. El chat del equipo comparte su historial con la app móvil, permite
adjuntar los mismos tipos de archivo y editar mensajes propios desde la web;
las ediciones se sincronizan en el historial web y móvil. Los adjuntos
permanecen en `private_uploads/` y solo las cuentas autorizadas pueden
descargarlos.

## Telemetría móvil en tiempo real

### Configuración del servidor

En producción, configura `DJANGO_DEBUG=false`, `DJANGO_SECRET_KEY`,
`DJANGO_ALLOWED_HOSTS` y `REDIS_URL`. PostgreSQL se configura mediante
`DATABASE_URL` o las variables `POSTGRES_DB`, `POSTGRES_USER`,
`POSTGRES_PASSWORD`, `POSTGRES_HOST` y `POSTGRES_PORT`. Para la instalación
local indicada, usa la base `ZRG`, el usuario `postgres`, host `127.0.0.1` y
puerto `5432`; introduce la contraseña solo en el entorno privado del servidor,
nunca en el APK ni en el repositorio. Ejecuta las migraciones y sirve la
aplicación ASGI con Daphne detrás de HTTPS:

```powershell
$credential = Get-Credential -UserName postgres -Message "Credenciales de PostgreSQL"
$env:POSTGRES_DB = "ZRG"
$env:POSTGRES_USER = $credential.UserName
$env:POSTGRES_PASSWORD = $credential.GetNetworkCredential().Password
$env:POSTGRES_HOST = "127.0.0.1"
$env:POSTGRES_PORT = "5432"
python manage.py migrate
daphne -b 127.0.0.1 -p 8000 zrouter_project.asgi:application
```

### Servicio y comunicaciones

Ejecuta Daphne como servicio detrás de Caddy en el mismo servidor, por eso
escucha solo en `127.0.0.1`; para pruebas de desarrollo en LAN se documenta
aparte el uso de `runserver 0.0.0.0`. Mantén las variables en el entorno del
servicio, no en el APK ni en el repositorio. Al vincular Android, Django valida
la cuenta y emite JWT más un token de dispositivo para Socket.IO; el dispositivo
nunca recibe la contraseña de PostgreSQL.

El [`Caddyfile`](./Caddyfile) usa `api.example.com` como dominio de ejemplo:
sustitúyelo por un dominio propio antes de desplegar y configura ese mismo
dominio en Django y en el build release de Android.

La app conserva cada punto en su cola SQLite hasta recibir el ACK del evento
Socket.IO `location`; los reintentos usan el mismo `eventId`. Android conecta
por Socket.IO en `/socket.io/` mediante HTTP long-polling. El panel de navegador
usa un WebSocket independiente en `/ws/dashboard/telemetry/`; su conexión está
limitada a personal activo.

### Persistencia y límites de telemetría

La ingesta de telemetría continua actualmente mantiene el estado en memoria del
proceso Django y no escribe puntos en `MobileTelemetryPoint` ni
`TelemetryDeviceState`. Por tanto, reiniciar el proceso pierde ese estado;
Redis distribuye actualizaciones entre instancias ASGI, pero no las conserva
como historial. Los reportes puntuales de la API REST se almacenan aparte como
`ZRouterReport`.

El chat de equipo Android usa la API HTTP autenticada de Django, persiste
mensajes y adjuntos, y sincroniza el historial reciente periódicamente. Este
chat grupal es independiente del chat web 1:1. Temperatura ambiental llega
desde Open-Meteo; temperatura del vehículo y odómetro permanecen opcionales
hasta conectar sensores.

La guía ampliada de pantallas, permisos, almacenamiento y comunicaciones de
Android está en [`Apk/ZRG/README.md`](./Apk/ZRG/README.md).

## API REST Android con JWT

### Inicio de sesión y endpoints

La app Android usa la misma cuenta Django y la misma base PostgreSQL del panel;
no se conecta directamente a PostgreSQL. Instala las dependencias de
`requirements.txt` y crea la tabla de reportes con `python manage.py migrate`.
La pantalla **Perfil → Servidor en tiempo real** autentica el usuario contra
Django y guarda JWT de acceso/renovación y el token de dispositivo cifrados con
Android Keystore. El token de dispositivo autentica Socket.IO en
`/socket.io/`; el panel web usa aparte el WebSocket
`/ws/dashboard/telemetry/`.

Endpoints disponibles:

| Método | Endpoint | Acceso |
| --- | --- | --- |
| `POST` | `/api/login/` | Público; acepta `username` o correo y `password`. Android también envía `deviceId` para obtener JWT y token de dispositivo Socket.IO. |
| `POST` | `/api/token/refresh/` | Público; recibe `refresh` y devuelve un `access` nuevo. |
| `GET` | `/api/perfil/` | JWT Bearer; devuelve los datos básicos del usuario autenticado. |
| `POST` | `/api/zrouter/reporte/` | JWT Bearer; valida y guarda un reporte atribuido al usuario autenticado. |
| `GET` | `/api/zrouter/reportes/` | JWT Bearer; devuelve hasta 100 reportes del usuario autenticado. |

### Reportes y almacenamiento

Para las rutas protegidas, envía `Authorization: Bearer <access>`. El campo
`payload` de un reporte debe ser un objeto JSON; la latitud y longitud se
validan en sus rangos geográficos. El botón **Enviar reporte GPS ahora** crea
un reporte puntual y **Consultar mis reportes** muestra los guardados por la
cuenta. El panel de personal `/websockets/` presenta los últimos reportes de la
API; se pueden administrar en `/admin/dashboard/zrouterreport/`. Los puntos
automáticos enviados por Socket.IO se muestran en vivo, pero el flujo actual
no los persiste en `MobileTelemetryPoint` ni `TelemetryDeviceState`; el estado
se mantiene en memoria del proceso y se pierde al reiniciarlo. Redis distribuye
eventos entre procesos, no actúa como histórico. Consulta la guía Android para
el flujo completo y las limitaciones conocidas.

### Configurar Android para desarrollo o producción

En un emulador Android, configura la URL de desarrollo con
`-PzrouterDjangoBaseUrl=http://10.0.2.2:8080/`. En un teléfono físico usa la IP
LAN de la PC, por ejemplo
`-PzrouterDjangoBaseUrl=http://192.168.1.106:8080/`, y permite esa IP en
`DJANGO_ALLOWED_HOSTS`. Ejecuta Django en `0.0.0.0:8080`; `usesCleartextTraffic`
solo está habilitado en el build `debug`, mientras que `release` requiere
HTTPS. También se puede guardar otra URL del servidor desde el perfil Android.

El APK incluye Retrofit, Gson y OkHttp. Sobrescribe el host para compilar desde
PowerShell así:

```powershell
.\gradlew.bat assembleDebug -PzrouterDjangoBaseUrl=http://10.0.2.2:8080/
```

Para un APK de producción, establece el dominio HTTPS con
`-PzrouterDjangoReleaseBaseUrl=https://api.tu-dominio.com/`.

### Prueba de integración

Prueba el flujo con `python manage.py test dashboard.test_api`; inicia sesión
con una cuenta activa del panel, envía un reporte desde la app y confirma que
aparece en `/websockets/` y en Django Admin.

### Elementos visuales del panel

Las minigráficas KPI y la gráfica de actividad se actualizan visualmente con
datos simulados; no representan una conexión a telemetría en vivo.
Los marcadores y el control para centrar el mapa usan SVG de Bootstrap Icons
(colección Geo); el directorio de Usuarios también usa SVG de la misma
biblioteca: https://icons.getbootstrap.com/.

## Comprobar

```powershell
python manage.py check
python manage.py test dashboard
```
