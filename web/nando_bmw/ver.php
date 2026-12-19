<?php
// Panel sencillo: motos escaneadas y centralitas vistas. Protegido con NB_ADMIN_PASS.
require __DIR__ . '/config.php';
session_start();
if (isset($_POST['pass']) && hash_equals(NB_ADMIN_PASS, $_POST['pass'])) $_SESSION['nb_ok'] = true;
if (isset($_GET['salir'])) { session_destroy(); header('Location: ver.php'); exit; }
$h = fn($s) => htmlspecialchars((string)$s, ENT_QUOTES, 'UTF-8');
?><!doctype html><html lang="es"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>nando_BMW · registro</title>
<style>
body{background:#0C0E11;color:#E8EAED;font:15px system-ui,sans-serif;margin:0;padding:20px}
h1{font-weight:900;margin:0 0 4px}h1 span{color:#FF8A00}h2{color:#FF8A00;font-size:17px;margin-top:28px}
table{border-collapse:collapse;width:100%;background:#1A1E23;border-radius:8px;overflow:hidden}
th,td{padding:8px 10px;border-bottom:1px solid #2E343C;text-align:left;font-size:14px;vertical-align:top}
th{color:#9AA3AD;font-weight:600}input,button{font:inherit;padding:8px;border-radius:6px;border:1px solid #2E343C;background:#1A1E23;color:#E8EAED}
button{background:#FF8A00;color:#000;border:0;font-weight:700}small,a{color:#9AA3AD}
</style>
<h1>nando<span>_BMW</span></h1><small>Registro de motos escaneadas</small>
<?php if (empty($_SESSION['nb_ok'])): ?>
<form method="post" style="margin-top:20px"><input type="password" name="pass" placeholder="Contraseña" autofocus> <button>Entrar</button></form>
<?php exit; endif;
$db = nb_db();
$total = $db->query('SELECT COUNT(*) FROM escaneos')->fetchColumn();
$inst  = $db->query('SELECT COUNT(DISTINCT install_id) FROM escaneos')->fetchColumn();
$modelos = $db->query('SELECT COALESCE(model,"?") m, COALESCE(year,"?") y, vin_model, COUNT(*) n, COUNT(DISTINCT install_id) u, MAX(fecha) f
                       FROM escaneos GROUP BY m, y, vin_model ORDER BY n DESC')->fetchAll(PDO::FETCH_ASSOC);
$ecus = [];
foreach ($db->query('SELECT model, ecus FROM escaneos') as $r) {
    foreach (json_decode($r['ecus'], true) ?: [] as $e) {
        $k = ($r['model'] ?? '?') . '|' . $e['addr'] . '|' . $e['name'] . '|' . ($e['sw'] ?? '');
        $ecus[$k] = ($ecus[$k] ?? 0) + 1;
    }
}
ksort($ecus);
$ultimos = $db->query('SELECT * FROM escaneos ORDER BY id DESC LIMIT 50')->fetchAll(PDO::FETCH_ASSOC);
?>
<p><?= $h($total) ?> escaneos · <?= $h($inst) ?> instalaciones · <a href="?salir">salir</a></p>
<h2>Modelos</h2>
<table><tr><th>Modelo</th><th>Año</th><th>VIN (4-8)</th><th>Escaneos</th><th>Usuarios</th><th>Último</th></tr>
<?php foreach ($modelos as $m): ?><tr><td><?= $h($m['m']) ?></td><td><?= $h($m['y']) ?></td><td><?= $h($m['vin_model']) ?></td><td><?= $h($m['n']) ?></td><td><?= $h($m['u']) ?></td><td><?= $h(substr($m['f'],0,10)) ?></td></tr><?php endforeach ?>
</table>
<h2>Centralitas vistas</h2>
<table><tr><th>Modelo</th><th>Dir.</th><th>Centralita</th><th>Software</th><th>Veces</th></tr>
<?php foreach ($ecus as $k => $n): [$mo,$ad,$na,$sw] = explode('|', $k); ?><tr><td><?= $h($mo) ?></td><td>0x<?= $h($ad) ?></td><td><?= $h($na) ?></td><td><?= $h($sw) ?></td><td><?= $h($n) ?></td></tr><?php endforeach ?>
</table>
<h2>Últimos 50</h2>
<table><tr><th>Fecha (UTC)</th><th>Modelo</th><th>App</th><th>Móvil</th><th>Centralitas</th></tr>
<?php foreach ($ultimos as $u): ?><tr><td><?= $h(substr($u['fecha'],0,16)) ?></td><td><?= $h($u['model']) ?> <?= $h($u['year']) ?></td><td><?= $h($u['app_version']) ?></td><td><?= $h($u['device']) ?> · Android <?= $h($u['android']) ?></td><td><?= $h($u['n_ecus']) ?></td></tr><?php endforeach ?>
</table>
