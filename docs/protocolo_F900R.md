# Protocolo BMW F900R (2025): lo que sale del log de MotoScan

Log: `btsnoop_hci.log` del 19/12/2026, interfaz **vLinker MC r2** (chip STN1151 v4.3.2, Bluetooth clásico SPP).

## 1. Inicialización de la interfaz

```
ATI / ATWS / ATL0 / ATSP0 / ATH1 / ATE0 / ATS0
STDI          → "vLinker MC r2"   (comando STN: solo responde en chips STN)
STI           → "STN1151 v4.3.2"
ATRV          → tensión de batería (MotoScan lo consulta cada 2,5 s)
```

Antes de pasar a CAN, MotoScan intenta K-line (`ATSH8112F1`, `ATWM8112F13E`, `ATSP5`), pero en la F900R no hace falta.

## 2. Configuración CAN (por centralita, XX = dirección)

```
ATSPB                 protocolo B = CAN definido por el usuario
ATPBC101              C1 = ID 11 bits, DLC fijo de 8 bytes, formato ISO 15765 · 01 = 500 kbit/s
ATSH6F1               cabecera de envío 0x6F1 (equipo de diagnosis F1)
ATFCSH6F1             cabecera del control de flujo
ATFCSDXX300008        control de flujo: dirección XX, CTS, bloque 0, STmin 8 ms
ATFCSM1               control de flujo definido por el usuario
ATCEAXX               direccionamiento extendido: primer byte = centralita XX
ATCM7FF / ATCF6XX     filtro: solo respuestas con ID 0x6XX
ATST90                timeout ≈ 576 ms
ATBI                  saltar la inicialización OBD
STCSEGT1              STN: activa la segmentación ISO-TP al transmitir
STCFCPC               STN: borra pares de control de flujo
STCFCPA 6F1XX,6XXF1   STN: par petición/respuesta para el control de flujo
```

Las respuestas llegan como `6XX F1 <PCI> <datos>`; por ejemplo `612 F1 06 62F150 0F8B50`.
Los comandos `STxxx` son exclusivos de los chips STN (vLinker, OBDLink). Para interfaces ELM327 puras basta con los `AT`.

## 3. Centralitas sondeadas

| Dir. | Responde | F150 | F18A (proveedor) | F18B (fecha fab.) | F18C (nº serie) | Averías (19 02 0C) |
|---|---|---|---|---|---|---|
| 0x12 MOT · DME Bosch ME17.2.42 BMS-O | sí | 0F8B50 | 000008 | 2025-11-28 | `0170762759` | ninguna |
| 0x72 Body-Controller Light (BCO) | sí | 0F8A10 | (no soportado) | 2025-11-04 | `4486469963` | ninguna |
| 0x15 | NO DATA | | | | | |
| 0x20 | NO DATA | | | | | |
| 0x39 Semiaktives Fahrwerk (ESA) · Temic | sí | 0F8500 | 000024 | 2025-11-07 | `0001366790` | ninguna |
| 0x40 Keyless (Schlüsselloses Zugangssystem 3) · Huf | sí | 0F8650 | 000087 | 2025-11-07 | binario 0306000004030104 0506 | **1: 80402B "Bloqueo eléctrico del manillar", estado 6C** |

| 0x61 Módulo telemático 4G (TPM) | sí | 0F9095 | 0000D0 | 2025-09-13 | `6125020921` | — |
| 0x60 Cuadro de instrumentos (Instrumentenkombi B 2) | sí | 0F9082 | 000008 Bosch | — | `303030` | — |
| 0x29 ABS integral (ABS Vollintegral) | sí | 0F8350 | 000008 Bosch | 2025-10-01 | `2510010806` | — |

Orden de escaneo de MotoScan Lite: 12 → 72 → 15 → 20 → 39 → 40. MotoScan completo prueba 39, 20, 15, 12, 60, 0E, 38, 41, 72, 5C, 29, 2C y 61. Responden: 12, 29, 39, 60, 61, 72 (y 0x40 en el escaneo de la Lite).

## Borrado de averías (confirmado con nando_BMW, 20/12/2026)

`14FFFFFF` en 0x40 → `7F 14 78` (pendiente) → `54` (OK). Después `19020C` → `59027F` sin averías: 80402B borrada.
Nombres confirmados con las capturas de MotoScan (modelo K83, tipo 0K81, fecha 07/2025).
Proveedores F18A: 000008 = Bosch, 000024 = Temic, 000087 = Huf.

## 4. Servicios UDS vistos

| Petición | Uso | Respuesta |
|---|---|---|
| `22F150` | identificación y mantenimiento de la sesión (cada ~5 s) | `62F150…` |
| `22F18A`, `22F18B`, `22F18C` | proveedor, fecha de fabricación, nº de serie | |
| `22F190` (0x72) | VIN: devuelve ceros, esta centralita no lo guarda | |
| `22F101` (0x72) | SVK (versiones de software) | |
| `19020C` | leer averías (máscara 0C = pendientes + confirmadas) | `5902FF` = sin averías; `59027F` + 4 bytes por avería (DTC 3 bytes + estado) |
| `226400` (0x12) | bloque de valores en vivo del motor (19 bytes, cada ~150 ms) | ver punto 5 |
| `2264D1`, `226411`, `226431`, `226430`, `226494`, `22100B`, `223F06` (0x12) | otros bloques e información | |
| `1003` / `1041` (0x72) | sesión extendida / sesión 0x41 de BMW | `5003…` / `5041…` |
| `2237FE`, `223000`–`223007` (0x72) | lectura de codificación (bloques grandes) | |
| `2F6450 03 0064 0001C0` (0x12) | prueba de actuador: **válvula de inyección 1** durante 10 s → `6F645003` | |
| `2F6452 03 0064 1EC0` (0x12) | prueba de actuador: **válvula de ventilación del depósito** durante 10 s → `6F645203` | |
| `2F6450 00` / `2F6452 00` | devolver el control; responde `7F2F22` (ya había terminado sola) | |

En este log **no hay borrado de averías** (servicio `14`).

## 5. Bloque 226400 (motor, en vivo)

Diez palabras de 16 bits. Descifrado con el log del 20/12/2026 (arranque en frío y motor calentando):

| Palabra (offset) | Significado | Fórmula | Ejemplo |
|---|---|---|---|
| 0 (0) | Temperatura aire de admisión | × 0,05 °C | 310 → 15,5 °C; sube despacio |
| 1 (2) | Aire de admisión, lectura en bruto del sensor | — | baja cuando sube la temperatura |
| 2 (4) | Temperatura refrigerante (**confirmada**: 51,35 °C = 51 °C en el cuadro) | × 0,05 °C | 312 → 15,6 °C; 1054 → 52,7 °C en 3 min |
| 3 (6) | Refrigerante, lectura en bruto del sensor | — | 3881 → 2113 |
| 4 (8) | sin dato (`7FFE`) | | |
| 5 (10) | constante 4998 (¿presión ambiente ×0,2 hPa = 999,6?) | | |
| 6 (12) | probablemente temperatura de aceite | × 0,05 °C | 340 → 420 (17 → 21 °C, a escalones) |
| 7 (14) | constante 1160 | | |
| 8 (16) | constante 120 | | |
| 9 (18) | sin dato (`7FFE`) | | |

En el log **no hay escrituras de codificación** (servicio `2E`): el cambio "3 → 5 Steps" del Body-Controller no llegó a enviarse.

## 6. Log de BimmerCode (28/12/2026, solo lectura)

BimmerCode usa comandos propios del vLinker (`VT SET_HD 6F1-XX,6XX-F1,FF`, `VT SET_CAN B,E1,01,HS_CAN`…), pero los servicios UDS son los mismos.

- **VIN**: `22F190` en el **motor (0x12)** devuelve el bastidor completo (17 caracteres; posiciones 4-7 = `0K81`, código de tipo). La app ya lo busca primero ahí.
- `223F06` (motor): orden de fabricación (igual que en MotoScan). `22100B`: `K001-25-7-505`.
- `22F101` en 0x60 (cuadro) y 0x72 (Body-Controller): SVK, versiones de software.
- `2240C6`, `22402B` (motor) → `7F2231`: no soportados en la F900R.
- **Codificación del Body-Controller (0x72)**: bloques `223000`–`223007` (252, 252, 226, 243, 226, 135, 8 y 132 bytes). No hubo escrituras (`2E`).

### Bloque 223001: puños calefactables (CONFIRMADO)

Comparando el log del 19/12 (3 niveles) con el del 28/12 (5 niveles), solo cambian estos bytes (offset sobre los datos, sin `62 30 01`):

| Offset | 19/12 (3 niveles) | 28/12 (5 niveles) | Significado |
|---|---|---|---|
| 69 | `03` | `05` | Número de niveles de los puños |
| 70–71 | `23 23` | `23 23` | Nivel 1, izquierdo/derecho: 35 % |
| 72–73 | `37 37` | `28 28` | Nivel 2: 55 % → 40 % |
| 74–75 | `64 64` | `32 32` | Nivel 3: 100 % → 50 % |
| 76–77 | `41 41` | `41 41` | Nivel 4: 65 % |
| 78–79 | `50 50` | `55 55` | Nivel 5: 80 % → 85 % |

Otros valores probables, sin confirmar: `01 2C` (300) en los offsets 14 y 42 → "Turn Signal Reset Distance" = 300 m.

**El bloque `223007` cambia entero (128 bytes) al codificar**: es una firma de la codificación. Escribir codificación exige generar esa firma; mientras no se sepa cómo, la app solo lee.

## 7. Log del 31/12/2026: codificación real con BimmerCode y datos de EOBD Facile

### Escritura de codificación en el Body-Controller (0x72), puño nivel 1: 35 % → 30 %

Secuencia completa que usa BimmerCode:

| Paso | Petición | Respuesta | Qué hace |
|---|---|---|---|
| 1 | `1003` | `5003…` | Sesión extendida |
| 2 | `1041` | `5041…` | Sesión de codificación de BMW |
| 3 | `2701FFFFFFFF` | `6701` + semilla | Pide semilla de seguridad |
| 4 | `2702` + 128 bytes | `6702` | Clave firmada (asimétrica, 128 bytes) |
| 5 | `2E3000` … `2E3006` | `6E30xx` | Escribe los bloques de codificación |
| 6 | `2E3007` + 128 bytes | `6E3007` | Firma de la codificación |
| 7 | `31010F01` | `7F3178` → `71010F0100` | Rutina de comprobación y activación |
| 8 | `2E37FE` + `6M60705` (ASCII) | `6E37FE` | Marca de la codificación |
| 9 | `1101` | `5101` | Reinicio de la centralita |
| 10 | `14FFFFFF` a la dirección funcional `0xDF` | `54` | Borra las averías que deja el reinicio |

Tras la escritura, en `2E3001` el offset 69 sigue en `05` y los offsets 70–71 pasan a `1E 1E` (30 %). La tabla de la sección 6 queda confirmada también al escribir.

**Conclusión:** tanto la clave de seguridad (paso 4) como la firma (paso 6) son de 128 bytes y salen de una clave privada que tiene BimmerCode. Sin ella, la centralita rechaza la escritura. nando_BMW sigue siendo de **solo lectura** para la codificación.

### Identificación (MotoScan)

| Dir. | Nombre MotoScan | F150 | Fabricante | Fecha |
|---|---|---|---|---|
| 0x12 | DME Bosch ME17.2.42 BMS-O | 0F8B50 | Bosch | 28.11.2025 |
| 0x39 | Semiaktives Fahrwerk | 0F8500 | Temic | 07.11.2025 |
| 0x40 | Schlüsselloses Zugangssystem 3 | 0F8650 | Huf | 07.11.2025 |
| 0x60 | KOMBI | 0F9082 | — | — |
| 0x72 | Body-Controller | 0F8A10 | — | — |

MotoScan también prueba 0x0E, 0x15, 0x20 y 0x63; ninguna responde. Su lista incluye AUDIO, OBC, DWA, RDC y FSA, pero en esta moto no están.

### Datos en vivo del motor (0x12), comparados con EOBD Facile

| DID | Offset | Dato | Conversión | Comprobación |
|---|---|---|---|---|
| 6400 | 0 / 4 | Aire de admisión / refrigerante | ×0,05 °C | 25,65 / 45,65 °C ✔ |
| 6402 | 0 | Presión ambiente | ÷25,6 mbar | `61FB` → 979,8 ✔ (979,99) |
| 6404 | 0, 2, 4 | Batería, grupo 1, grupo 2 | mV | 11,9 V ✔ |
| 6404 | 8 | Bomba de combustible | mV | `076D` = 1,901 V ✔ exacto |
| 6404 | 32 | Sonda lambda 1 | mV | 3,38 V (EOBD 3,362) ✔ |
| 6410 | 0 / 6 | Mariposa sensor 1 / 2 | ×0,01 % | `09B2` = 24,82 % / `0EED` = 38,21 % ✔ |
| 64D1 | 0 / 2 | Adaptación acelerador sup. / inf. | ×0,01 % | 80,18 / 18,57 % ✔ exacto |
| 6431 | 0 / 2 | Adaptación mariposa sup. / inf. | ×0,01 % | 88,66 / 11,33 % ✔ exacto |

Sin identificar todavía: presión de combustible (4327,4 mbar, probablemente en `6402`), inclinación (0,57°, probablemente en `6412`) y tamaño de neumático (−1,6 mm, `6494`?). Con el motor parado no se pueden comprobar las rpm, el encendido ni la inyección. También responden `6403`, `6428`, `6492` y `6493` (todo ceros con el motor parado); `6411`, `6426` y `641D` dan `7F2231`.
