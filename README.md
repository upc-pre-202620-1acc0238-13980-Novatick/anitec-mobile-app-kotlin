# ANITEC · NOVATICK

ANITEC es una aplicación Android del equipo NOVATICK para gestionar fincas, animales y atención veterinaria. **Kotlin v1.0.3** se conecta al **backend académico v1.0.1**, desarrollado en Spring Boot y desplegado en Render. Los datos persisten en PostgreSQL alojado en Neon. Resend entrega los correos personalizados de verificación OTP e invitación de vinculación en español e inglés.

La versión permite capturas y grabaciones de pantalla con los controles de Android. Conserva la barra de estado verde, los formularios adaptables y la presentación unificada de los estados de visita. Las operaciones privadas requieren una cuenta verificada y autorización del servidor.

## Probar la APK oficial

1. Solicita a NOVATICK el archivo firmado **`ANITEC-v1.0.3.apk`** del paquete de entrega universitaria. El equipo mantiene el archivo en `Entregables/TF/`. La etiqueta [v1.0.3](https://github.com/upc-pre-202620-1acc0238-13980-Novatick/anitec-mobile-app-kotlin/tree/v1.0.3) identifica el código fuente publicado.
2. En un teléfono con **Android 7.0 o superior**, abre el archivo descargado e instálalo. Si Android lo solicita, concede al gestor de archivos permiso para instalar esa APK. Una instalación oficial anterior puede actualizarse con el mismo certificado y conservar sus datos.
3. Abre **ANITEC** y usa una cuenta del entorno académico. Para crear una cuenta durante una demostración, utiliza un correo bajo tu control y completa la verificación.

Los probadores invitados también pueden aceptar el correo de Firebase App Distribution y descargar la versión **1.0.3 (5)** desde el canal interno de ANITEC. Después pueden instalarla siguiendo los pasos anteriores.

La APK distribuida tiene identificador `pe.novatick.anitec.tf`, versión `1.0.3` y código `5`. Para comprobar su integridad, ejecuta uno de estos comandos desde la carpeta que contiene la APK:

| Sistema | Comando |
| --- | --- |
| Windows PowerShell | `Get-FileHash .\ANITEC-v1.0.3.apk -Algorithm SHA256` |
| Linux | `sha256sum ANITEC-v1.0.3.apk` |
| macOS | `shasum -a 256 ANITEC-v1.0.3.apk` |

La huella esperada es `2DCB0D14973CA5E0B9EAF347F84D02E065C4C6BBE5B7C85051FD1D6617CB1690`.

## Backend académico y contratos

El host `anitec-staging.onrender.com` conserva su nombre histórico y sirve el backend académico actual. Kotlin y Flutter consumen la misma API REST versionada.

| Recurso | Uso |
| --- | --- |
| [API v1](https://anitec-staging.onrender.com/api/v1/) | URL base para los clientes móviles. La raíz devuelve `401` sin autenticación. |
| [Swagger](https://anitec-staging.onrender.com/api-docs/) | Exploración interactiva de operaciones, parámetros y respuestas. |
| [OpenAPI JSON](https://anitec-staging.onrender.com/v3/api-docs) | Contrato para consultar DTO, permisos y códigos de estado al integrar Flutter. |
| [Health](https://anitec-staging.onrender.com/actuator/health) | Comprobación pública de disponibilidad del servicio. |

El valor `info.version` de OpenAPI conserva el identificador histórico `1.0.0-mvp-candidate`, que también figura en el código del backend etiquetado como `v1.0.1`.

Tras **15 minutos sin tráfico entrante**, Render Free puede suspender el servicio. La siguiente solicitud lo reactiva y puede tardar alrededor de un minuto. Antes de una exposición, abre Health y espera el estado `UP`. Si una escritura pierde la respuesta, comprueba primero el resultado en la app. [Documentación de Render Free](https://render.com/docs/free#spinning-down-on-idle)

## Compilar y ejecutar desde el repositorio

```sh
git clone --branch main https://github.com/upc-pre-202620-1acc0238-13980-Novatick/anitec-mobile-app-kotlin.git
cd anitec-mobile-app-kotlin
```

1. Abre la carpeta raíz en Android Studio con soporte para AGP 9.4.1. Configura JDK 21 para Gradle e instala Android SDK Platform 37 (`platforms;android-37.0`), Build Tools 36.0.0 y Platform Tools. Android Studio mantiene la ubicación del SDK en la configuración local.
2. Selecciona el módulo `app` y la variante `alpha` en **Build Variants**. Gradle la marca como predeterminada para importaciones nuevas. Android Studio puede recordar una selección previa por equipo.
3. Enciende el emulador o conecta un dispositivo Android con API 24 o superior. Pulsa **Run**. ANITEC abre su entrada pública o restaura una sesión válida. Para usar datos privados, inicia sesión o verifica el registro con un correo bajo tu control.

## Variantes y APK

| Variante | Aplicación e identificador | Uso |
| --- | --- | --- |
| `alpha` | ANITEC · `pe.novatick.anitec.alpha.linking` | API pública HTTPS y Run predeterminado. Firma local de desarrollo. El identificador histórico conserva las instalaciones Alpha. |
| `release` | ANITEC · `pe.novatick.anitec.tf` | Distribución pública. Requiere firma de distribución. El identificador permite coexistir con ANITEC Dev sin borrar sus datos. |
| `labAlpha` | ANITEC Lab · `pe.novatick.anitec.alpha.lab` | API local V20 · `http://10.0.2.2:18080/api/v1/`. Utiliza los datos controlados del laboratorio real y muestra su entorno en la pantalla. |
| `debug` | ANITEC Dev · `pe.novatick.anitec` | Misma API local y pantallas de QA con repositorios controlados, exclusivas de desarrollo. |

```powershell
.\gradlew.bat :app:assembleAlpha :app:assembleLabAlpha
.\gradlew.bat :app:assembleRelease
adb install -r app/build/outputs/apk/alpha/app-alpha.apk
adb shell am start -n pe.novatick.anitec.alpha.linking/pe.novatick.anitec.MainActivity
```

En macOS o Linux, reemplaza `.\gradlew.bat` por `./gradlew` en los comandos Gradle anteriores. Gradle genera `app/build/outputs/apk/release/app-release-unsigned.apk`. El responsable de distribución firma el APK con la clave aprobada y comprueba el resultado con `apksigner verify --print-certs` y SHA-256. Los binarios de entrega, credenciales y claves se gestionan fuera de Git.

Para el laboratorio, solicita al responsable acceso al backend V20 y sus cuentas ficticias. Comprueba `http://127.0.0.1:18080/actuator/health` desde el host. `10.0.2.2` alcanza el host desde el emulador. El laboratorio y sus secretos se gestionan fuera de este repositorio. Las pruebas instrumentadas que escriben en el laboratorio se activan explícitamente, con datos autorizados.

## Funciones

| Rol | Operaciones |
| --- | --- |
| Ambos | Registro, OTP por correo, reenvío sujeto a cuota, login, restauración, revocación y logout. Recursos ES/EN según el idioma de Android. |
| GANADERO | Fincas, especies, inventario y filtros, registro, ficha, edición y baja lógica de animales. Observaciones, invitaciones y vínculos. Próximas visitas, historial clínico e indicaciones recientes en lectura. |
| VETERINARIO | Invitaciones y animales de ganaderos vinculados. Agenda histórica o actual, programación y reprogramación de visitas elegibles. Registro de atenciones desde Inicio, ficha o visita, tratamientos, vacunas, indicaciones e historial. Edición versionada por el autor autorizado y acceso a la atención asociada desde una cita completada. |

La agenda traduce horas locales a instantes UTC. Los estados oficiales son `PROGRAMADA`, `COMPLETADA` y `CANCELADA`. Pendiente y Atrasada se derivan de la fecha de una cita programada. La reprogramación actualiza el mismo UUID mediante `PATCH /api/v1/visits/{visitId}/schedule`. Si se pierde la respuesta de una escritura, consulta la agenda o el historial antes de decidir si procede otro intento.

Una sesión invalidada vuelve a la entrada pública. Para preparar evidencias académicas, utiliza campos vacíos o datos de prueba. Quedan fuera del alcance pagos, suscripciones, recuperación de contraseña y carga de imágenes clínicas. Las observaciones ganaderas admiten registro y consulta.

## Arquitectura DDD del cliente Kotlin

```text
app/src/main/java/pe/novatick/anitec/
  MainActivity.kt         Arranque, tema y composición de dependencias
  navigation/            Entrada pública y rutas por identidad y rol
  core/                  DI, HTTP, solicitudes autorizadas y almacenamiento de sesión
  features/auth/         Registro, OTP, identidad y sesión
  features/livestock/    Fincas, especies, inventario, animales y observaciones
  features/linking/      Vínculos, agenda y coordinación de atención veterinaria
  features/account/      Pantalla de cuenta compartida
  ui/                    Tema Poppins y componentes de diseño y navegación
app/src/main/res/         Recursos, vectores y traducciones ES/EN
app/src/debug/            Desarrollo y escenarios de QA
app/src/labAlpha/         Nombre y política de red del laboratorio
app/src/test/             Pruebas JVM
app/src/androidTest/      Pruebas Compose e integración optativa
```

`domain` define modelos, reglas y puertos. `infrastructure` contiene DTO, Retrofit y repositorios concretos. `application` agrupa casos de uso donde aporta separación. `presentation` incluye pantallas, estados y ViewModels. La navegación mantiene un árbol privado por identidad y elimina las pantallas de la sesión anterior al salir. El servidor aplica los permisos de GANADERO y VETERINARIO.

Para ubicar una funcionalidad, empieza por su contexto en `features/`. La agenda, el historial y las atenciones viven en `features/linking`. La ficha ganadera se compone desde `features/livestock` y reutiliza la presentación clínica en modo lectura. Los puntos de entrada Compose y los recursos ES/EN permiten contrastar navegación, textos y estados entre roles. Las actividades de revisión con fixtures se empaquetan únicamente en `debug`. Los controles de revisión OTP forman parte del APK instrumentado de `androidTest`.

Las pantallas de acceso permiten desplazamiento vertical con teclado y respetan los márgenes del sistema. Las ilustraciones conservan sus proporciones. El OTP usa un único editor nativo con seis casillas visuales para escribir, borrar y pegar. Los formularios y menús de navegación admiten crecimiento con la escala tipográfica. Ambos roles comparten los indicadores de visita y conservan sus acciones por permisos.

Kotlin 2.2.10, Jetpack Compose con Material3, Navigation Compose, Retrofit, OkHttp, Gson, coroutines y StateFlow. Gradle Wrapper 9.6.0, AGP 9.4.1, Android API 37 y minSdk 24. Las versiones de compilación figuran en el catálogo Gradle y el wrapper.

## Verificación y problemas frecuentes

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
```

- **La primera consulta tarda.** Comprueba el arranque en frío con Health y vuelve a intentar la consulta cuando el backend esté disponible.
- **401 o 403.** Revalida la sesión si expiró. Una denegación por rol, vínculo o propiedad requiere revisar la autorización de la cuenta.
- **El código OTP no llega.** Comprueba el correo, spam y la disponibilidad del reenvío. Evita agotar la cuota compartida.
- **Se intenta conectar a 10.0.2.2.** Para Render, selecciona `alpha` o instala la distribución firmada. Para esa URL local, comprueba el laboratorio y usa el emulador.
- **Gradle no sincroniza.** Comprueba el JDK, el SDK y las licencias. Conserva las versiones del proyecto. Si Android rechaza una actualización por firma, conserva la instalación y coordina la firma correcta.


La versión 1.0.3 incorpora las correcciones QA-001 a QA-008 para dispositivos físicos, entre ellas ajustes de navegación, del selector de hora de visitas y de la pantalla de conexión inicial.
