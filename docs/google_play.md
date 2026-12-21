# Publicación en Google Play

## 1. Qué cambia respecto a la versión de GitHub

| | GitHub (APK) | Google Play (AAB) |
|---|---|---|
| Variante de compilación | `githubRelease` | `playRelease` |
| Autoactualización propia | sí | **no** (Play la prohíbe; actualiza la tienda) |
| Permiso `REQUEST_INSTALL_PACKAGES` | sí | **no** (permiso restringido en Play) |
| Firma | keystore `nando_bmw.jks` | keystore `nando_bmw.jks` como **clave de subida**; Google firma con su clave (Play App Signing) |
| Dónde sale | Release pública del repositorio | Artefacto `nando_BMW-x.y.z-play` de la ejecución en Actions |

Paquetes distintos: GitHub `com.nando.bmw`, Play `com.nando.motodiag`. Se pueden tener las dos instaladas a la vez.

## 2. Ficha de la tienda

**Nombre** (máx. 30): **nando_Moto Diag**

**Correo de contacto**: nando_moto@carballino.tv

**Política de privacidad**: https://thunther.github.io/nando_BMW/privacidad.html

**Descripción breve** (máx. 80):
> Diagnosis para motos BMW con interfaz OBD Bluetooth: averías, centralitas y datos

**Descripción completa** (máx. 4000):
> Diagnosis para motos BMW Motorrad con una interfaz OBD Bluetooth (vLinker, OBDLink, ELM327 y compatibles).
>
> Funciones:
> • Detecta automáticamente el modelo de la moto (serie, tipo y fecha de fabricación).
> • Escanea las centralitas: motor, ABS, suspensión ESA, keyless, cuadro de instrumentos, módulo telemático y body-controller, con su identificación, fabricante, fecha y número de serie.
> • Lee las averías de cada centralita y muestra su descripción.
> • Borra la memoria de averías, con confirmación previa y nueva lectura para comprobar el resultado.
> • Datos en vivo del motor: temperatura del refrigerante, del aire de admisión y del aceite.
>
> Modelos: perfil completo para la F 900 R (K83). El resto de modelos BMW con diagnosis CAN se detectan y escanean con un perfil genérico; se irán añadiendo perfiles completos.
>
> Necesitas una interfaz OBD Bluetooth emparejada con el móvil y el cable adaptador al conector de diagnosis de la moto.
>
> Estadísticas anónimas opcionales: la app puede enviar datos de uso y el modelo de moto escaneado (nunca el número de bastidor completo) para mejorar la compatibilidad. Se pueden desactivar en la propia app.
>
> Aplicación independiente, sin relación con BMW AG ni BMW Motorrad.

**Categoría**: Vehículos y motor · **Etiquetas**: diagnosis, OBD, moto

**Gráficos** (en `docs/`):
- Icono 512×512: `icono_play_512.png`
- Gráfico destacado 1024×500: `feature_graphic_play_1024x500.png`
- Capturas de pantalla del móvil: mínimo 2 (conexión + escaneo, averías, datos en vivo)

## 3. Seguridad de los datos (formulario de Play Console)

- ¿Recoge o comparte datos? **Sí, recoge**. No comparte con terceros (Aptabase y tu web actúan como proveedores de servicio).
- Cifrado en tránsito: **sí** (HTTPS).
- El usuario puede pedir que se eliminen: **sí** (contacto en la política de privacidad).
- Tipos de datos recogidos:
  - **Actividad en la app → Interacciones con la app**: eventos de uso (app abierta, conexión, escaneo, borrado). Opcional. Analítica.
  - **Identificadores del dispositivo u otros**: identificador aleatorio de instalación (no ligado a la persona). Opcional. Analítica.
  - Modelo de moto y centralitas escaneadas: no es dato personal del usuario; se declara dentro de "Interacciones con la app".
- Ubicación: **no se recoge**. El permiso de ubicación solo existe en Android 11 o anterior porque el sistema lo exige para usar Bluetooth.

## 4. Resto de cuestionarios

- **Acceso a la app**: toda la funcionalidad sin inicio de sesión (indicar que necesita una moto BMW y una interfaz OBD para probar la diagnosis).
- **Anuncios**: no contiene anuncios.
- **Clasificación de contenido**: categoría "Utilidades / Productividad"; sin violencia, sin contenido sexual, sin compras, sin interacción entre usuarios → PEGI 3.
- **Público objetivo**: 18 años o más (herramienta de taller; evita los requisitos de apps para menores).
- **App de noticias / gobierno / salud / financiera**: no.
- **Política de privacidad**: URL pública (ver `privacidad.html`).

## 5. Estado en Play Console (21/12/2026)

Hecho (guardado, sin enviar a revisión): app creada (`com.nando.motodiag`), política de privacidad, anuncios (no), acceso (sin login; requiere moto e interfaz OBD), ID de publicidad (no), app gubernamental (no), funciones financieras (no), salud (no), público objetivo (18+), seguridad de los datos (interacciones + ID de instalación, opcionales, análisis, cifrado), categoría Coches y vehículos, contacto, textos de la ficha.

Pendiente: cuestionario de clasificación de contenido (acepta los términos de IARC), icono, gráfico destacado y capturas, AAB `com.nando.motodiag` (v0.1.6 o posterior), pista de prueba cerrada con 12 testers y países.

## 6. Pasos en Play Console

1. Crear la app: nombre, idioma predeterminado español (España), tipo **Aplicación**, **Gratuita**.
2. Completar "Configura tu aplicación" con las respuestas de arriba.
3. Ficha principal de Play Store: textos y gráficos.
4. Tu cuenta es **personal y reciente**: Google exige una **prueba cerrada con al menos 12 testers durante 14 días seguidos** antes de poder publicar en producción. El grupo de WhatsApp de testers puede servir.
5. Subir el AAB (`nando_BMW-x.y.z-play.aab`) a la pista de prueba cerrada, aceptar Play App Signing, añadir testers y enviar a revisión.
6. Tras los 14 días: solicitar acceso a producción y publicar.

## 7. Nota sobre la marca BMW

Las políticas de Google Play sobre suplantación y propiedad intelectual no permiten usar marcas ajenas en el nombre o el icono de forma que parezca una app oficial. "nando_BMW" tiene muchas papeletas de ser rechazado. Opciones habituales:
- Nombre sin la marca (p. ej. "nando_Moto Diag") y mencionar "para motos BMW" solo en la descripción, como dato de compatibilidad.
- Mantener "nando_BMW" solo en la versión de GitHub.
