# ZRouter GPS Android

Aplicación nativa Java para Android 14+ (API 34+, `targetSdk` 36). Integra
operación logística, mapa, seguimiento GPS y comunicación con el servidor Django
del proyecto. Esta guía describe lo implementado en el código; diferencia las
funciones locales, la telemetría en vivo y los datos que sí quedan persistidos
en el servidor.

## Video e imágenes

### Video de presentación

[![ZRouter — abrir video en YouTube](https://img.youtube.com/vi/DAllSQPCgIY/hqdefault.jpg)](https://youtu.be/DAllSQPCgIY)

El enlace abre el video original **ZRouter** en YouTube. También está el Short:

[![Short de ZRouter — abrir en YouTube](https://img.youtube.com/vi/_7oe2vZugIk/hq2.jpg)](https://youtube.com/shorts/_7oe2vZugIk)

Se enlazan los videos originales; no se copian ni reproducen sus transcripciones
dentro de este README.

### Capturas compartidas del panel web

Estas cuatro capturas son del **panel web Django en escritorio**, no capturas de
ejecución de la app Android. Se incluyen como referencia visual del servidor al
que se integra el móvil.

<details>
<summary>Inicio y mapa de operaciones</summary>

![Panel web: inicio y mapa de operaciones](docs/screenshots/panel-inicio.png)

</details>

<details>
<summary>Administración de usuarios</summary>

![Panel web: administración de usuarios](docs/screenshots/panel-usuarios.png)

</details>

<details>
<summary>Panel WebSockets</summary>

![Panel web: estado de telemetría WebSockets](docs/screenshots/panel-websockets.png)

</details>

<details>
<summary>Inicio de sesión web</summary>

![Panel web: inicio de sesión](docs/screenshots/panel-login.png)

</details>

### Recursos gráficos compartidos

Las imágenes siguientes son ilustraciones e iconos, no capturas de pantallas
Android. Se conservan en la carpeta `icons/` del proyecto.

<p>
  <img src="../../icons/descarga.png" alt="Logotipo ZRouter GPS" width="180">
  <img src="../../icons/c4f2fff7-53d1-43aa-b929-15c0585bcef5.png" alt="Ilustración de ZRouter GPS y transporte" width="180">
</p>
<p>
  <img src="../../icons/Home.png" alt="Ilustración de inicio" width="110">
  <img src="../../icons/Loc.png" alt="Ilustración de ubicación" width="110">
  <img src="../../icons/Status.png" alt="Ilustración de estado" width="110">
  <img src="../../icons/Config.png" alt="Ilustración de configuración" width="110">
</p>

## Funciones y pantallas

- **Inicio:** resumen del operador, viaje activo, estado y batería. La velocidad
  estimada mediante acelerómetro representa movimiento del teléfono; no es una
  medición fiable de la velocidad del vehículo.
- **Mapa:** mapa base OpenStreetMap con ubicación y capas de recorrido/radar.
  El radar consulta mosaicos RainViewer; el clima ambiental usa Open-Meteo.
- **Operaciones:** paradas, geocercas, checklist, incidencias, eventos de viaje
  e historial local.
- **Chat de equipo:** historial compartido con el panel web, mensajes y archivos.
- **Perfil:** vinculación de cuenta Django, URL del servidor, permisos, estado de
  seguimiento y opciones de segundo plano.
- **Servicio de seguimiento:** ubicación en primer plano, notificación visible,
  cola sin conexión, reintentos y reconexión.

La ETA y los desvíos de las paradas son aproximaciones por distancia en línea
recta; no hay integración con un proveedor de rutas viales. El historial de
viajes aún no guarda un recorrido GPS completo para reproducirlo en el mapa.

## Permisos de Android

Los permisos declarados están en
[`AndroidManifest.xml`](app/src/main/AndroidManifest.xml). Android solicita los
permisos de ejecución cuando se necesitan; ubicación en segundo plano,
accesibilidad, superposición y administración se habilitan desde sus ajustes
correspondientes.

| Permiso o capacidad | Para qué se usa | Cuándo hace falta |
| --- | --- | --- |
| `INTERNET` | Django, Socket.IO, mapa, radar y clima. | Requerido para funciones de red. |
| `ACCESS_NETWORK_STATE` | Consultar el estado de conectividad. | Requerido por funciones de red. |
| `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION` | Obtener posición y actualizar el mapa/seguimiento. | Permiso de ubicación al iniciar seguimiento. |
| `ACCESS_BACKGROUND_LOCATION` | Permitir ubicación fuera de la pantalla y reanudación configurada tras reinicio. | Opcional; se concede en Ajustes. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `FOREGROUND_SERVICE_DATA_SYNC` | Ejecutar el servicio declarado como `location|dataSync`. | Necesarios para el seguimiento persistente compatible con Android moderno. |
| `POST_NOTIFICATIONS` | Mostrar el aviso permanente del servicio y avisos de viaje/chat. | En Android 13+, se solicita al usuario. |
| `RECEIVE_BOOT_COMPLETED` | Restaurar recordatorios y, si se configuró, intentar reanudar seguimiento. | Solo si la preferencia está activa y Android concede las condiciones necesarias. |
| `WAKE_LOCK` | Mantener el procesador activo mientras el seguimiento lo requiere. | Lo gestiona el servicio de seguimiento. |
| `SYSTEM_ALERT_WINDOW` | Mostrar la burbuja flotante opcional de la app. | Opcional; requiere autorización manual en Ajustes. |
| Servicio de accesibilidad | Recibir eventos limitados a la propia app. | Opcional; el usuario debe habilitarlo manualmente. No lee contenido de ventanas (`canRetrieveWindowContent=false`). |
| Receiver de administración | Política de administración si Android ya aprovisionó la app como Device Owner. | No se activa ni aprovisiona automáticamente. La política disponible puede bloquear la desinstalación solo con ese aprovisionamiento. |

El servicio de accesibilidad está restringido al paquete `com.zrouter.gps` y a
cambios de ventana/clics; no observa otras apps. La función flotante necesita
permiso de superposición, pero no es necesaria para el GPS. La app no declara
permiso de cámara ni acceso general al almacenamiento; sus selectores de
archivos/fotos usan las interfaces de Android.

## Arquitectura

```mermaid
flowchart LR
  UI[MainActivity<br/>pantallas y permisos] --> S[TrackingForegroundService<br/>servicio location + dataSync]
  OS[LocationManager / sensores] --> S
  S --> DB[SQLite local<br/>ubicaciones, paradas, checklist, incidencias]
  UI -->|REST: login JWT + deviceId| API[Django / DRF]
  API -->|JWT y token de dispositivo| K[Android Keystore<br/>tokens cifrados]
  S -->|Socket.IO polling<br/>evento location| C[Caddy HTTPS / Daphne ASGI]
  K -->|token en handshake| C
  C --> SV[Socket.IO: validar y procesar ubicación]
  SV -->|ACK eventId| S
  SV -->|Channels group_send| R[Redis en producción<br/>capa en memoria en desarrollo]
  R --> WC[DashboardTelemetryConsumer<br/>personal activo]
  WC -->|WebSocket /ws/dashboard/telemetry/| WEB[Panel web en vivo]
  UI -->|REST autenticado| CHAT[API de chat y reportes Django]
  CHAT --> PG[(PostgreSQL)]
  CHAT --> FILES[private_uploads]
```

### Inicio de sesión y vínculo con Django

La app envía `username`, `password` y `deviceId` a `POST /api/login/`. Django
valida la cuenta activa y devuelve JWT de acceso/renovación más el token de
dispositivo. La app guarda los tokens cifrados con AES-GCM y una clave de
Android Keystore; el servidor almacena el hash del token de dispositivo. El APK
no se conecta directamente a PostgreSQL ni contiene su contraseña.

La pantalla **Perfil → Servidor en tiempo real** permite vincular o cambiar la
cuenta. Los builds `debug` pueden usar HTTP para una IP privada de desarrollo;
los builds `release` requieren HTTPS. No uses HTTP en redes públicas.

### Telemetría: flujo exacto

1. El usuario inicia el seguimiento y concede ubicación precisa/aproximada y
   notificaciones. El servicio pide ubicación al sistema cada **5 segundos** y
   programa el envío de telemetría cada **5 segundos**.
2. Cada evento `location` contiene `eventId`, `deviceId`, hora, coordenadas,
   precisión, velocidad y rumbo; temperatura ambiental, humedad y batería del
   teléfono se incluyen cuando están disponibles. Temperatura del vehículo y
   odómetro permanecen opcionales.
3. Android guarda primero el evento en `zrouter_logistics.db`. La cola conserva
   el punto si no hay conexión y lo reintenta al reconectar. Cada envío espera
   un ACK; el timeout configurado es de 15 segundos.
4. La app usa Socket.IO en `/socket.io/`, autenticado con el token de
   dispositivo. El cliente fuerza **HTTP long-polling** y deshabilita el upgrade
   a WebSocket.
5. Django valida credencial, dispositivo, UUID, hora y rangos de coordenadas y
   sensores. Para una ubicación aceptada responde con ACK, incluye el `eventId`
   y la distancia GPS acumulada, y publica `telemetry_update` en el grupo
   `dashboard_telemetry`.
6. El navegador del panel abre una conexión WebSocket independiente a
   `/ws/dashboard/telemetry/`. Solo usuarios autenticados, activos y de personal
   autorizado pueden conectarse. Caddy/Daphne deben reenviar las conexiones
   persistentes; Redis distribuye los mensajes entre procesos ASGI en producción.

**Importante sobre almacenamiento:** la cola de Android es durable hasta el ACK,
pero el flujo actual del servidor mantiene el estado de telemetría continua en
memoria del proceso; no inserta esos puntos en `MobileTelemetryPoint` ni
`TelemetryDeviceState`. Un reinicio del proceso pierde ese estado y no hay
historial de telemetría continua persistido. Redis distribuye eventos, no es una
base histórica. Los reportes puntuales de la API REST sí se guardan aparte como
`ZRouterReport`.

El backend declara también `/ws/mobile/telemetry/`, pero el cliente Android
actual utiliza Socket.IO en `/socket.io/`; no son el mismo protocolo.

### Chats, reportes y eventos de operación

- **Chat de equipo:** usa HTTP autenticado, no WebSocket. La app consulta
  `GET /api/mobile/chat/messages/` periódicamente (cada 5 segundos) y envía a
  `POST /api/mobile/chat/messages/send/`; admite mensajes y adjuntos mediante
  multipart. El servidor guarda mensajes/archivos y el panel web comparte el
  historial.
- **Reportes puntuales:** usa JWT Bearer en `POST /api/zrouter/reporte/` y
  `GET /api/zrouter/reportes/`; la API devuelve hasta 100 reportes propios.
- **Eventos operativos:** la app los guarda localmente e intenta emitir
  `operation_event` por Socket.IO. El servidor actual solo implementa el evento
  `location`, no un handler/ACK para `operation_event`; por tanto, esos eventos
  permanecen pendientes y no se sincronizan con el backend.
- El evento Socket.IO `chat` no es el transporte del chat de equipo actual.

## Datos locales, seguridad y segundo plano

- `zrouter_logistics.db` contiene cola de ubicaciones, paradas, checklist,
  incidencias, eventos de operación y estado de ruta. Se excluye de las copias
  Android definidas en `res/xml/data_extraction_rules.xml`.
- JWT y token de dispositivo se cifran con Android Keystore. La cuenta del panel
  usa HTTPS en release; el token de dispositivo se autentica en el handshake de
  Socket.IO.
- El seguimiento requiere una notificación visible y lo inicia el usuario.
  Android o algunos fabricantes pueden limitar el trabajo en segundo plano.
- El reinicio automático es opcional: solo se intenta si se activó, el usuario
  inició seguimiento previamente y se concedió ubicación todo el tiempo.
- La accesibilidad y la burbuja flotante son opciones independientes; no son
  necesarias para telemetría ni chat.
- La base logística y datos de ubicación son sensibles: define retención,
  acceso de operadores y aviso de privacidad para el entorno donde se despliegue.

## Compilar y probar

Abre `Apk/ZRG` en Android Studio con Android SDK 36 y un JDK compatible, o usa
PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

El plugin Google Services requiere `app/google-services.json`, que no se incluye
en el repositorio público. Descarga la configuración de tu propio proyecto
Firebase y colócala en esa ruta antes de compilar; no compartas claves privadas
ni cuentas de servicio.

El build debug usa por defecto `http://192.168.1.106:8080/`. Para un teléfono
físico en la misma LAN:

```powershell
.\gradlew.bat :app:assembleDebug -PzrouterDjangoBaseUrl=http://IP-DE-LA-PC:8080/
```

Para emulador Android, normalmente se usa `http://10.0.2.2:8080/`. Inicia Django
escuchando en la LAN y permite la dirección del servidor mediante
`DJANGO_ALLOWED_HOSTS`; no publiques esa conexión HTTP.

El dominio release predeterminado es un placeholder. Sustitúyelo por el dominio
HTTPS real y configura firma de release antes de distribuir el APK:

```powershell
.\gradlew.bat :app:assembleRelease -PzrouterDjangoReleaseBaseUrl=https://gps.tudominio.com/
```

No guardes credenciales de producción, claves de firma ni contraseñas en el
repositorio o en el APK. Para el despliegue Django, PostgreSQL, Redis, Daphne y
Caddy consulta la [guía principal del proyecto](../../README.md).
