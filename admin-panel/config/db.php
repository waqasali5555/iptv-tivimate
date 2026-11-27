<?php
declare(strict_types=1);

/**
 * PDO Database Configuration & Shared Helpers for Plexo Admin Panel.
 * Update DB_HOST, DB_NAME, DB_USER, and DB_PASS for your hosting environment.
 */

define('DB_HOST', getenv('PLEXO_DB_HOST') ?: '127.0.0.1');
define('DB_PORT', getenv('PLEXO_DB_PORT') ?: '3306');
define('DB_NAME', getenv('PLEXO_DB_NAME') ?: 'plexo_admin');
define('DB_USER', getenv('PLEXO_DB_USER') ?: 'root');
define('DB_PASS', getenv('PLEXO_DB_PASS') ?: '');

function getDb(): PDO
{
    static $pdo = null;
    if ($pdo instanceof PDO) {
        return $pdo;
    }

    $dsn = sprintf(
        'mysql:host=%s;port=%s;dbname=%s;charset=utf8mb4',
        DB_HOST,
        DB_PORT,
        DB_NAME
    );

    $pdo = new PDO($dsn, DB_USER, DB_PASS, [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
        PDO::ATTR_EMULATE_PREPARES => false,
    ]);

    return $pdo;
}

function h(?string $value): string
{
    return htmlspecialchars((string)$value, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
}

function normalizeMac(string $mac): string
{
    $clean = strtoupper(trim($mac));
    $hexOnly = preg_replace('/[^A-F0-9]/', '', $clean) ?? '';
    if (strlen($hexOnly) === 12) {
        return implode(':', str_split($hexOnly, 2));
    }
    return $clean;
}

function isValidMac(string $mac): bool
{
    return (bool)preg_match('/^([0-9A-F]{2}:){5}[0-9A-F]{2}$/', $mac);
}

function normalizeUrl(string $url): string
{
    return rtrim(trim($url), '/');
}

function jsonResponse(array $payload, int $statusCode = 200): never
{
    http_response_code($statusCode);
    header('Content-Type: application/json; charset=utf-8');
    header('Access-Control-Allow-Origin: *');
    header('Access-Control-Allow-Methods: GET, POST, OPTIONS');
    header('Access-Control-Allow-Headers: Content-Type, Accept');
    echo json_encode($payload, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    exit;
}

if (!defined('MAX_PLAYLIST_SLOTS')) {
    define('MAX_PLAYLIST_SLOTS', 3);
}
