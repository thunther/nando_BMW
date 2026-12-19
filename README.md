# nando_BMW

App Android de diagnosis para motos BMW con interfaz OBD Bluetooth (vLinker, OBDLink, ELM327…): centralitas, valores en vivo, lectura y borrado de averías.

- **Autoactualizable**: al abrirse consulta la última *release* de este repositorio y, si hay una versión nueva, la descarga e instala.
- **Estadísticas anónimas**: uso de la app en Aptabase y registro de modelos de moto escaneados en un script PHP propio. El usuario las puede desactivar y nunca se envía el bastidor completo.

## Publicar una versión

```bash
git tag v0.1.0
git push origin v0.1.0
```

GitHub Actions compila el APK firmado y crea la *release* `v0.1.0` con `nando_BMW-0.1.0.apk`. Las apps instaladas la detectan al abrirse.

La versión sale de la etiqueta. Cada etiqueta nueva tiene que ser mayor que la anterior (0.1.0 → 0.1.1 → 0.2.0…).

## Secretos del repositorio

Ve a *Settings → Secrets and variables → Actions → New repository secret*:

| Secreto | Valor |
|---|---|
| `KEYSTORE_BASE64` | El keystore en base64 (ver abajo) |
| `KEYSTORE_PASSWORD` | Contraseña del keystore |
| `KEY_ALIAS` | Alias de la clave |
| `KEY_PASSWORD` | Contraseña de la clave |
| `APTABASE_KEY` | Opcional: ya viene puesta en `app/build.gradle.kts` |
| `STATS_URL` | URL de `registro.php` en tu web (opcional) |
| `STATS_TOKEN` | El mismo token que pongas en `config.php` |

### Crear el keystore (una sola vez, y guárdalo bien)

```powershell
keytool -genkeypair -v -keystore nando_bmw.jks -alias nando_bmw -keyalg RSA -keysize 4096 -validity 36500
[Convert]::ToBase64String([IO.File]::ReadAllBytes("nando_bmw.jks")) | Set-Clipboard
```

El segundo comando copia el base64 al portapapeles; pégalo en `KEYSTORE_BASE64`.
**Si pierdes este keystore, las apps instaladas no podrán actualizarse**: habría que desinstalar y volver a instalar.

## Registro de motos en tu web

1. Sube la carpeta `web/nando_bmw/` a tu hosting, por ejemplo a `https://tuweb.es/nando_bmw/`.
2. Edita `config.php` y cambia `NB_TOKEN` (un texto largo y aleatorio) y `NB_ADMIN_PASS`.
3. Asegúrate de que la carpeta `data/` tiene permisos de escritura para PHP.
4. Pon `STATS_URL = https://tuweb.es/nando_bmw/registro.php` y `STATS_TOKEN = <el mismo token>` en los secretos.
5. Consulta el panel en `https://tuweb.es/nando_bmw/ver.php`.

Necesita PHP 7.4+ con PDO SQLite, que viene en casi todos los hostings.

## Requisitos

- El repositorio debe ser **público**: la app consulta las *releases* sin autenticación.
- Las compilaciones locales usan la firma de depuración y versión 0.1.0. Solo el APK de GitHub sirve para actualizar a los usuarios.
