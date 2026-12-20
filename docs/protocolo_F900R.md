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

| 0x61 Cuadro de instrumentos (KOMBI) | sí | 0F9095 | 0000D0 | 2025-09-13 | `6125020921` | — |

Orden de escaneo de MotoScan Lite: 12 → 72 → 15 → 20 → 39 → 40. MotoScan completo prueba además 5C, 22, 29, 2C y 61; solo responde 0x61.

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

Ejemplo: `62 6400 | 0137 0C07 0137 0F2D 7FFE 1386 0140 0488 0078 7FFE`
Valores de 16 bits que cambian: 0137/0136, 0C04–0C07, 0F2C–0F2E, 0140/0154. `7FFE` = sin dato.
MotoScan mostraba 15,55 °C en aire de admisión y en refrigerante a la vez:
- **bytes 0-1 y 4-5** (`0137` = 311): **temperatura = valor × 0,05 °C** → 15,55 °C (aire de admisión y refrigerante; falta saber cuál es cuál, lo dirá el motor en marcha)
- bytes 2-3 (`0C07` = 3079): probablemente tensión de batería = valor / 256 → 12,03 V (ATRV marcaba 12,0 V)
- `0F2D`, `1386`, `0140`/`0154`, `0488`, `0078`: por identificar (aceite, presión, etc.)

En el log **no hay escrituras de codificación** (servicio `2E`): el cambio "3 → 5 Steps" del Body-Controller no llegó a enviarse.
