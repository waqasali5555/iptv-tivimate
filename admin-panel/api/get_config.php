<?php
declare(strict_types=1);

require_once __DIR__ . '/../config/db.php';

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
    jsonResponse(['success' => true], 200);
}

// Accept GET query params, form POST, or JSON body
$rawInput = file_get_contents('php://input');
$jsonBody = [];
if ($rawInput !== false && trim($rawInput) !== '') {
    $decoded = json_decode($rawInput, true);
    if (is_array($decoded)) {
        $jsonBody = $decoded;
    }
}

$rawMac = (string)($_GET['mac'] ?? $_POST['mac'] ?? $jsonBody['mac'] ?? '');
$rawKey = trim((string)($_GET['key'] ?? $_POST['key'] ?? $jsonBody['key'] ?? ''));

$mac = normalizeMac($rawMac);
if (!isValidMac($mac) || $rawKey === '') {
    jsonResponse([
        'success' => false,
        'status' => 'invalid_request',
        'registered' => false,
        'mac_address' => $mac,
        'device_key' => $rawKey,
        'dns_servers' => [],
        'playlists' => [],
        'message' => 'Valid MAC address (XX:XX:XX:XX:XX:XX) and device key are required.',
    ], 400);
}

try {
    $pdo = getDb();

    // 1. Fetch active failover DNS servers ordered by priority
    $dnsStmt = $pdo->query(
        'SELECT dns_url FROM dns_servers WHERE is_active = 1 ORDER BY priority ASC, id ASC'
    );
    $dnsServers = [];
    foreach ($dnsStmt->fetchAll() as $row) {
        $url = normalizeUrl((string)$row['dns_url']);
        if ($url !== '') {
            $dnsServers[] = $url;
        }
    }

    // 2. Look up device by MAC
    $devStmt = $pdo->prepare('SELECT * FROM devices WHERE mac_address = ? LIMIT 1');
    $devStmt->execute([$mac]);
    $device = $devStmt->fetch();

    if (!$device) {
        // Auto-register unknown device as 'pending' so admin sees incoming request
        $insStmt = $pdo->prepare(
            'INSERT INTO devices (mac_address, device_key, customer_note, status, last_seen_at)
             VALUES (?, ?, ?, ?, NOW())'
        );
        $insStmt->execute([
            $mac,
            substr($rawKey, 0, 16),
            'Auto-registered from app',
            'pending',
        ]);

        jsonResponse([
            'success' => true,
            'status' => 'pending',
            'registered' => false,
            'mac_address' => $mac,
            'device_key' => $rawKey,
            'expiry_date' => null,
            'customer_note' => 'Auto-registered from app',
            'dns_servers' => $dnsServers,
            'playlists' => [],
            'message' => "Device $mac registered as pending activation. Ask your provider to activate this MAC & Key ($rawKey).",
        ], 200);
    }

    // 3. Verify Device Key
    if (strcasecmp(trim((string)$device['device_key']), $rawKey) !== 0) {
        jsonResponse([
            'success' => false,
            'status' => 'key_mismatch',
            'registered' => true,
            'mac_address' => $mac,
            'device_key' => $rawKey,
            'dns_servers' => [],
            'playlists' => [],
            'message' => 'Device Key mismatch for this MAC address.',
        ], 403);
    }

    // 4. Update last_seen_at & auto-check expiry
    $effectiveStatus = (string)$device['status'];
    $expiryDate = $device['expiry_date'] ?: null;
    if ($effectiveStatus === 'active' && $expiryDate !== null && $expiryDate < date('Y-m-d')) {
        $effectiveStatus = 'expired';
        $expUpd = $pdo->prepare('UPDATE devices SET status = ?, last_seen_at = NOW() WHERE id = ?');
        $expUpd->execute(['expired', $device['id']]);
    } else {
        $seenUpd = $pdo->prepare('UPDATE devices SET last_seen_at = NOW() WHERE id = ?');
        $seenUpd->execute([$device['id']]);
    }

    // 5. Return playlists only when device status is 'active'
    $playlists = [];
    if ($effectiveStatus === 'active') {
        $plStmt = $pdo->prepare(
            'SELECT slot_number, playlist_name, playlist_type, dns_url, username, password, m3u_url
             FROM device_playlists
             WHERE device_id = ?
             ORDER BY slot_number ASC'
        );
        $plStmt->execute([$device['id']]);
        foreach ($plStmt->fetchAll() as $row) {
            $playlists[] = [
                'slot_number' => (int)$row['slot_number'],
                'name' => (string)$row['playlist_name'],
                'type' => strtolower((string)$row['playlist_type']),
                'dns_url' => normalizeUrl((string)($row['dns_url'] ?? '')),
                'username' => (string)($row['username'] ?? ''),
                'password' => (string)($row['password'] ?? ''),
                'm3u_url' => trim((string)($row['m3u_url'] ?? '')),
            ];
        }
    }

    $message = match ($effectiveStatus) {
        'active' => sprintf(
            'Synced %d playlist(s) and %d DNS server(s) for %s.',
            count($playlists),
            count($dnsServers),
            $mac
        ),
        'expired' => "Subscription expired on {$expiryDate}. Please renew with your provider.",
        'blocked' => 'This device MAC has been blocked by the administrator.',
        default => "Device $mac is pending activation in the Admin Panel.",
    };

    jsonResponse([
        'success' => $effectiveStatus === 'active',
        'status' => $effectiveStatus,
        'registered' => true,
        'mac_address' => $mac,
        'device_key' => (string)$device['device_key'],
        'expiry_date' => $expiryDate,
        'customer_note' => (string)$device['customer_note'],
        'dns_servers' => $dnsServers,
        'playlists' => $playlists,
        'message' => $message,
    ], 200);
} catch (Throwable $e) {
    jsonResponse([
        'success' => false,
        'status' => 'server_error',
        'registered' => false,
        'mac_address' => $mac,
        'device_key' => $rawKey,
        'dns_servers' => [],
        'playlists' => [],
        'message' => 'Admin server database error. Check config/db.php.',
    ], 500);
}
