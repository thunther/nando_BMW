<?php
// ── Configuración del registro de motos de nando_BMW ──
// Cambia estos dos valores. El token debe ser el mismo que el secreto STATS_TOKEN de GitHub.
const NB_TOKEN      = 'LHKVcQnuoJt5xhFi8CRkDzmGs4U2Zd9fgjr3P7b0';
const NB_ADMIN_PASS = 'P9885100obd';

const NB_DB_PATH    = __DIR__ . '/data/registro.sqlite';
const NB_MAX_POR_HORA = 30;   // envíos máximos por IP y hora

function nb_db(): PDO {
    $db = new PDO('sqlite:' . NB_DB_PATH);
    $db->setAttribute(PDO::ATTR_ERRMODE, PDO::ERRMODE_EXCEPTION);
    $db->exec('CREATE TABLE IF NOT EXISTS escaneos (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        fecha TEXT NOT NULL,
        install_id TEXT, app_version TEXT, android TEXT, device TEXT,
        vin_model TEXT, model TEXT, year TEXT,
        n_ecus INTEGER, ecus TEXT
    )');
    $db->exec('CREATE TABLE IF NOT EXISTS limites (ip_hash TEXT, hora TEXT, n INTEGER, PRIMARY KEY(ip_hash, hora))');
    return $db;
}
