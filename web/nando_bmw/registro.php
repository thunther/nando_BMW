<?php
// Recibe los escaneos que envía la app (POST JSON con cabecera X-Token)
require __DIR__ . '/config.php';
header('Content-Type: application/json; charset=utf-8');

function salir(int $code, string $msg) { http_response_code($code); echo json_encode(['ok' => $code === 200, 'msg' => $msg]); exit; }

if ($_SERVER['REQUEST_METHOD'] !== 'POST') salir(405, 'Solo POST');
if (!hash_equals(NB_TOKEN, $_SERVER['HTTP_X_TOKEN'] ?? '')) salir(403, 'Token no válido');

$raw = file_get_contents('php://input', false, null, 0, 64 * 1024);
$d = json_decode($raw, true);
if (!is_array($d)) salir(400, 'JSON no válido');

$txt = fn($v, $max = 64) => is_scalar($v) ? mb_substr(trim((string)$v), 0, $max) : null;

$ecus = [];
foreach (array_slice(is_array($d['ecus'] ?? null) ? $d['ecus'] : [], 0, 64) as $e) {
    if (!is_array($e)) continue;
    $ecus[] = [
        'addr' => strtoupper($txt($e['addr'] ?? '', 4)),
        'name' => $txt($e['name'] ?? '', 64),
        'sw'   => $txt($e['sw'] ?? null, 64),
        'hw'   => $txt($e['hw'] ?? null, 64),
        'dtc'  => is_numeric($e['dtc'] ?? null) ? (int)$e['dtc'] : null,
    ];
}

try {
    $db = nb_db();
    // Límite por IP (se guarda solo un hash de la IP)
    $ipHash = hash('sha256', ($_SERVER['REMOTE_ADDR'] ?? '') . NB_TOKEN);
    $hora = gmdate('Y-m-d H');
    $db->prepare('INSERT INTO limites (ip_hash, hora, n) VALUES (?, ?, 1)
                  ON CONFLICT(ip_hash, hora) DO UPDATE SET n = n + 1')->execute([$ipHash, $hora]);
    $n = $db->prepare('SELECT n FROM limites WHERE ip_hash = ? AND hora = ?');
    $n->execute([$ipHash, $hora]);
    if ((int)$n->fetchColumn() > NB_MAX_POR_HORA) salir(429, 'Demasiados envíos');
    $db->prepare('DELETE FROM limites WHERE hora < ?')->execute([gmdate('Y-m-d H', time() - 86400)]);

    $db->prepare('INSERT INTO escaneos (fecha, install_id, app_version, android, device, vin_model, model, year, n_ecus, ecus)
                  VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)')
       ->execute([
           gmdate('c'),
           $txt($d['install_id'] ?? null, 40),
           $txt($d['app_version'] ?? null, 20),
           $txt($d['android'] ?? null, 20),
           $txt($d['device'] ?? null, 64),
           strtoupper((string)$txt($d['vin_model'] ?? null, 8)),
           $txt($d['model'] ?? null, 64),
           $txt($d['year'] ?? null, 8),
           count($ecus),
           json_encode($ecus, JSON_UNESCAPED_UNICODE),
       ]);
    salir(200, 'Registrado');
} catch (Throwable $e) {
    error_log('nando_bmw registro: ' . $e->getMessage());
    salir(500, 'Error interno');
}
