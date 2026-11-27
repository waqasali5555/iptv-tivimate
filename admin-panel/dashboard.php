<?php
declare(strict_types=1);

require_once __DIR__ . '/config/db.php';
require_once __DIR__ . '/config/auth.php';

requireAdminAuth();

$pdo = getDb();
$csrf = csrfToken();
$flashSuccess = '';
$flashError = '';

// -----------------------------------------------------------------------------
// POST Action Handlers
// -----------------------------------------------------------------------------
if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    verifyCsrfToken($_POST['csrf_token'] ?? null);
    $action = (string)($_POST['action'] ?? '');

    try {
        switch ($action) {
            case 'add_dns': {
                $label = trim((string)($_POST['label'] ?? 'Portal DNS'));
                $dnsUrl = normalizeUrl((string)($_POST['dns_url'] ?? ''));
                $priority = max(1, (int)($_POST['priority'] ?? 1));
                $isActive = !empty($_POST['is_active']) ? 1 : 0;

                if ($dnsUrl === '' || !preg_match('#^https?://#i', $dnsUrl)) {
                    throw new RuntimeException('DNS URL must start with http:// or https://');
                }

                $stmt = $pdo->prepare(
                    'INSERT INTO dns_servers (label, dns_url, priority, is_active) VALUES (?, ?, ?, ?)'
                );
                $stmt->execute([$label !== '' ? $label : 'Portal DNS', $dnsUrl, $priority, $isActive]);
                $flashSuccess = "Added DNS server: $dnsUrl";
                break;
            }

            case 'edit_dns': {
                $id = (int)($_POST['dns_id'] ?? 0);
                $label = trim((string)($_POST['label'] ?? ''));
                $dnsUrl = normalizeUrl((string)($_POST['dns_url'] ?? ''));
                $priority = max(1, (int)($_POST['priority'] ?? 1));
                if ($id <= 0 || $dnsUrl === '' || !preg_match('#^https?://#i', $dnsUrl)) {
                    throw new RuntimeException('Invalid DNS parameters.');
                }
                $stmt = $pdo->prepare('UPDATE dns_servers SET label = ?, dns_url = ?, priority = ? WHERE id = ?');
                $stmt->execute([$label !== '' ? $label : 'Portal DNS', $dnsUrl, $priority, $id]);
                $flashSuccess = "Updated DNS server #$id.";
                break;
            }

            case 'toggle_dns': {
                $id = (int)($_POST['dns_id'] ?? 0);
                if ($id > 0) {
                    $stmt = $pdo->prepare('UPDATE dns_servers SET is_active = 1 - is_active WHERE id = ?');
                    $stmt->execute([$id]);
                    $flashSuccess = "Toggled DNS server #$id status.";
                }
                break;
            }

            case 'move_dns': {
                $id = (int)($_POST['dns_id'] ?? 0);
                $delta = ((string)($_POST['direction'] ?? 'up') === 'up') ? -1 : 1;
                $stmt = $pdo->prepare('UPDATE dns_servers SET priority = GREATEST(1, priority + ?) WHERE id = ?');
                $stmt->execute([$delta, $id]);
                $flashSuccess = "Updated DNS server priority.";
                break;
            }

            case 'delete_dns': {
                $id = (int)($_POST['dns_id'] ?? 0);
                if ($id > 0) {
                    $stmt = $pdo->prepare('DELETE FROM dns_servers WHERE id = ?');
                    $stmt->execute([$id]);
                    $flashSuccess = "Deleted DNS server #$id.";
                }
                break;
            }

            case 'save_device': {
                $deviceId = (int)($_POST['device_id'] ?? 0);
                $mac = normalizeMac((string)($_POST['mac_address'] ?? ''));
                $key = trim((string)($_POST['device_key'] ?? ''));
                $note = trim((string)($_POST['customer_note'] ?? ''));
                $status = (string)($_POST['status'] ?? 'active');
                $expiry = trim((string)($_POST['expiry_date'] ?? ''));

                if (!isValidMac($mac)) {
                    throw new RuntimeException('MAC address must match format XX:XX:XX:XX:XX:XX.');
                }
                if ($key === '') {
                    throw new RuntimeException('Device Key is required.');
                }
                if (!in_array($status, ['active', 'expired', 'blocked', 'pending'], true)) {
                    $status = 'active';
                }
                $expiryVal = ($expiry !== '') ? $expiry : null;

                if ($deviceId > 0) {
                    $stmt = $pdo->prepare(
                        'UPDATE devices SET mac_address = ?, device_key = ?, customer_note = ?, status = ?, expiry_date = ? WHERE id = ?'
                    );
                    $stmt->execute([$mac, $key, $note, $status, $expiryVal, $deviceId]);
                    $flashSuccess = "Updated device $mac.";
                } else {
                    $stmt = $pdo->prepare(
                        'INSERT INTO devices (mac_address, device_key, customer_note, status, expiry_date) VALUES (?, ?, ?, ?, ?)'
                    );
                    $stmt->execute([$mac, $key, $note, $status, $expiryVal]);
                    $flashSuccess = "Registered device $mac (Key: $key).";
                }
                break;
            }

            case 'set_device_status': {
                $deviceId = (int)($_POST['device_id'] ?? 0);
                $status = (string)($_POST['status'] ?? 'active');
                if ($deviceId > 0 && in_array($status, ['active', 'expired', 'blocked', 'pending'], true)) {
                    $stmt = $pdo->prepare('UPDATE devices SET status = ? WHERE id = ?');
                    $stmt->execute([$status, $deviceId]);
                    $flashSuccess = "Device status updated to '$status'.";
                }
                break;
            }

            case 'delete_device': {
                $deviceId = (int)($_POST['device_id'] ?? 0);
                if ($deviceId > 0) {
                    $stmt = $pdo->prepare('DELETE FROM devices WHERE id = ?');
                    $stmt->execute([$deviceId]);
                    $flashSuccess = "Deleted device #$deviceId and its assigned playlists.";
                }
                break;
            }

            case 'save_playlist_slot': {
                $deviceId = (int)($_POST['device_id'] ?? 0);
                $slot = (int)($_POST['slot_number'] ?? 1);
                $name = trim((string)($_POST['playlist_name'] ?? "Playlist $slot"));
                $type = ((string)($_POST['playlist_type'] ?? 'xtream') === 'm3u') ? 'm3u' : 'xtream';
                $dnsUrl = normalizeUrl((string)($_POST['dns_url'] ?? ''));
                $username = trim((string)($_POST['username'] ?? ''));
                $password = trim((string)($_POST['password'] ?? ''));
                $m3uUrl = trim((string)($_POST['m3u_url'] ?? ''));

                if ($deviceId <= 0 || $slot < 1 || $slot > MAX_PLAYLIST_SLOTS) {
                    throw new RuntimeException('Invalid device or slot number.');
                }
                if ($type === 'xtream' && ($username === '' || $password === '')) {
                    throw new RuntimeException('Xtream slot requires username and password.');
                }
                if ($type === 'm3u' && $m3uUrl === '') {
                    throw new RuntimeException('M3U slot requires M3U URL.');
                }

                $stmt = $pdo->prepare(
                    'INSERT INTO device_playlists
                        (device_id, slot_number, playlist_name, playlist_type, dns_url, username, password, m3u_url)
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                     ON DUPLICATE KEY UPDATE
                        playlist_name = VALUES(playlist_name),
                        playlist_type = VALUES(playlist_type),
                        dns_url = VALUES(dns_url),
                        username = VALUES(username),
                        password = VALUES(password),
                        m3u_url = VALUES(m3u_url)'
                );
                $stmt->execute([
                    $deviceId,
                    $slot,
                    $name !== '' ? $name : "Playlist $slot",
                    $type,
                    $dnsUrl,
                    $username,
                    $password,
                    $m3uUrl,
                ]);
                $flashSuccess = "Saved Playlist Slot #$slot.";
                break;
            }

            case 'clear_playlist_slot': {
                $deviceId = (int)($_POST['device_id'] ?? 0);
                $slot = (int)($_POST['slot_number'] ?? 0);
                if ($deviceId > 0 && $slot >= 1 && $slot <= MAX_PLAYLIST_SLOTS) {
                    $stmt = $pdo->prepare('DELETE FROM device_playlists WHERE device_id = ? AND slot_number = ?');
                    $stmt->execute([$deviceId, $slot]);
                    $flashSuccess = "Cleared Playlist Slot #$slot.";
                }
                break;
            }

            case 'change_admin_password': {
                $currentPass = (string)($_POST['current_password'] ?? '');
                $newPass = (string)($_POST['new_password'] ?? '');
                if (strlen($newPass) < 6) {
                    throw new RuntimeException('New password must be at least 6 characters.');
                }
                $stmt = $pdo->prepare('SELECT password_hash FROM admins WHERE id = ? LIMIT 1');
                $stmt->execute([$_SESSION['admin_id']]);
                $row = $stmt->fetch();
                if (!$row || !password_verify($currentPass, (string)$row['password_hash'])) {
                    throw new RuntimeException('Current password is incorrect.');
                }
                $newHash = password_hash($newPass, PASSWORD_BCRYPT);
                $upd = $pdo->prepare('UPDATE admins SET password_hash = ? WHERE id = ?');
                $upd->execute([$newHash, $_SESSION['admin_id']]);
                $flashSuccess = 'Admin password updated successfully.';
                break;
            }
        }
    } catch (Throwable $e) {
        $flashError = $e->getMessage();
    }
}

// -----------------------------------------------------------------------------
// Load Data for Dashboard View
// -----------------------------------------------------------------------------
$activeTab = (string)($_GET['tab'] ?? 'devices');
$statusFilter = (string)($_GET['status'] ?? 'all');
$searchQuery = trim((string)($_GET['q'] ?? ''));
$manageDeviceId = (int)($_GET['manage_device'] ?? 0);
$editDeviceId = (int)($_GET['edit_device'] ?? 0);

$dnsServers = $pdo->query('SELECT * FROM dns_servers ORDER BY priority ASC, id ASC')->fetchAll();

$where = [];
$params = [];
if (in_array($statusFilter, ['active', 'pending', 'expired', 'blocked'], true)) {
    $where[] = 'd.status = ?';
    $params[] = $statusFilter;
}
if ($searchQuery !== '') {
    $where[] = '(d.mac_address LIKE ? OR d.device_key LIKE ? OR d.customer_note LIKE ?)';
    $like = '%' . $searchQuery . '%';
    $params[] = $like;
    $params[] = $like;
    $params[] = $like;
}

$sqlDevices = 'SELECT d.*, COUNT(p.id) AS playlist_count
               FROM devices d
               LEFT JOIN device_playlists p ON p.device_id = d.id';
if (!empty($where)) {
    $sqlDevices .= ' WHERE ' . implode(' AND ', $where);
}
$sqlDevices .= ' GROUP BY d.id ORDER BY d.created_at DESC, d.id DESC';

$devStmt = $pdo->prepare($sqlDevices);
$devStmt->execute($params);
$devices = $devStmt->fetchAll();

$statsRow = $pdo->query(
    "SELECT
        COUNT(*) AS total_devices,
        SUM(status = 'active') AS active_devices,
        SUM(status = 'pending') AS pending_devices,
        SUM(status = 'blocked') AS blocked_devices
     FROM devices"
)->fetch() ?: ['total_devices' => 0, 'active_devices' => 0, 'pending_devices' => 0, 'blocked_devices' => 0];

$activeDnsCount = count(array_filter($dnsServers, static fn($r) => (int)$r['is_active'] === 1));

$managedDevice = null;
$managedSlots = [];
if ($manageDeviceId > 0) {
    $stmt = $pdo->prepare('SELECT * FROM devices WHERE id = ? LIMIT 1');
    $stmt->execute([$manageDeviceId]);
    $managedDevice = $stmt->fetch() ?: null;

    if ($managedDevice) {
        $plStmt = $pdo->prepare('SELECT * FROM device_playlists WHERE device_id = ? ORDER BY slot_number ASC');
        $plStmt->execute([$manageDeviceId]);
        foreach ($plStmt->fetchAll() as $slotRow) {
            $managedSlots[(int)$slotRow['slot_number']] = $slotRow;
        }
    }
}

$editingDevice = null;
if ($editDeviceId > 0) {
    $stmt = $pdo->prepare('SELECT * FROM devices WHERE id = ? LIMIT 1');
    $stmt->execute([$editDeviceId]);
    $editingDevice = $stmt->fetch() ?: null;
}

function statusBadgeClass(string $status): string
{
    return match ($status) {
        'active' => 'bg-emerald-500/15 text-emerald-300 border-emerald-500/40',
        'pending' => 'bg-amber-500/15 text-amber-300 border-amber-500/40',
        'expired' => 'bg-orange-500/15 text-orange-300 border-orange-500/40',
        'blocked' => 'bg-red-500/15 text-red-300 border-red-500/40',
        default => 'bg-slate-500/15 text-slate-300 border-slate-500/40',
    };
}
?>
<!DOCTYPE html>
<html lang="en" class="dark">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Plexo Admin Panel — Dashboard</title>
    <script src="https://cdn.tailwindcss.com"></script>
</head>
<body class="min-h-screen bg-[#0B0E14] text-[#F3F6FC]">

<!-- Top Navigation -->
<header class="bg-[#121722] border-b border-[#232D3F]">
    <div class="max-w-7xl mx-auto px-4 sm:px-6 py-4 flex flex-wrap items-center justify-between gap-4">
        <div class="flex items-center gap-3">
            <div class="w-9 h-9 rounded-xl bg-[#2D8CFF]/20 border border-[#2D8CFF]/50 flex items-center justify-center text-[#2D8CFF] font-bold">
                P
            </div>
            <div>
                <h1 class="font-bold text-lg leading-tight">Plexo IPTV Admin Panel</h1>
                <p class="text-xs text-[#9AA7BD]">Signed in as <span class="text-[#00C2A8]"><?= h($_SESSION['admin_username']) ?></span></p>
            </div>
        </div>

        <nav class="flex flex-wrap items-center gap-2">
            <a href="dashboard.php?tab=devices"
               class="px-3.5 py-2 rounded-xl text-xs font-semibold border transition <?= $activeTab === 'devices' ? 'bg-[#2D8CFF]/20 border-[#2D8CFF] text-white' : 'bg-[#1A2232] border-[#232D3F] text-[#9AA7BD] hover:text-white' ?>">
                Devices &amp; Playlists
            </a>
            <a href="dashboard.php?tab=dns"
               class="px-3.5 py-2 rounded-xl text-xs font-semibold border transition <?= $activeTab === 'dns' ? 'bg-[#2D8CFF]/20 border-[#2D8CFF] text-white' : 'bg-[#1A2232] border-[#232D3F] text-[#9AA7BD] hover:text-white' ?>">
                DNS Failover Pool (<?= $activeDnsCount ?>)
            </a>
            <a href="dashboard.php?tab=security"
               class="px-3.5 py-2 rounded-xl text-xs font-semibold border transition <?= $activeTab === 'security' ? 'bg-[#2D8CFF]/20 border-[#2D8CFF] text-white' : 'bg-[#1A2232] border-[#232D3F] text-[#9AA7BD] hover:text-white' ?>">
                Admin Security
            </a>
            <a href="logout.php"
               class="px-3.5 py-2 rounded-xl text-xs font-semibold bg-red-500/15 border border-red-500/40 text-red-300 hover:bg-red-500/25 transition">
                Sign Out
            </a>
        </nav>
    </div>
</header>

<main class="max-w-7xl mx-auto px-4 sm:px-6 py-6 space-y-6">

    <!-- Flash Banners -->
    <?php if ($flashSuccess !== ''): ?>
        <div class="rounded-xl bg-emerald-500/15 border border-emerald-500/40 px-4 py-3 text-sm text-emerald-300">
            <?= h($flashSuccess) ?>
        </div>
    <?php endif; ?>
    <?php if ($flashError !== ''): ?>
        <div class="rounded-xl bg-red-500/15 border border-red-500/40 px-4 py-3 text-sm text-red-300">
            <?= h($flashError) ?>
        </div>
    <?php endif; ?>

    <!-- KPI Overview Row -->
    <section class="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <div class="bg-[#121722] border border-[#232D3F] rounded-2xl p-4">
            <p class="text-xs text-[#9AA7BD] uppercase font-semibold">Active DNS Servers</p>
            <p class="text-2xl font-bold mt-1 text-[#00C2A8]"><?= $activeDnsCount ?> <span class="text-xs text-[#9AA7BD] font-normal">/ <?= count($dnsServers) ?> total</span></p>
        </div>
        <div class="bg-[#121722] border border-[#232D3F] rounded-2xl p-4">
            <p class="text-xs text-[#9AA7BD] uppercase font-semibold">Active Devices</p>
            <p class="text-2xl font-bold mt-1 text-emerald-400"><?= (int)$statsRow['active_devices'] ?></p>
        </div>
        <div class="bg-[#121722] border border-[#232D3F] rounded-2xl p-4">
            <p class="text-xs text-[#9AA7BD] uppercase font-semibold">Pending Requests</p>
            <p class="text-2xl font-bold mt-1 text-amber-400"><?= (int)$statsRow['pending_devices'] ?></p>
        </div>
        <div class="bg-[#121722] border border-[#232D3F] rounded-2xl p-4">
            <p class="text-xs text-[#9AA7BD] uppercase font-semibold">Blocked Devices</p>
            <p class="text-2xl font-bold mt-1 text-red-400"><?= (int)$statsRow['blocked_devices'] ?></p>
        </div>
    </section>

    <?php if ($activeTab === 'dns'): ?>
        <!-- =================================================================== -->
        <!-- TAB 2: 4+ DNS SERVERS FAILOVER POOL MANAGER                         -->
        <!-- =================================================================== -->
        <section class="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <!-- Add DNS Form -->
            <div class="bg-[#121722] border border-[#232D3F] rounded-2xl p-5 space-y-4">
                <h2 class="text-base font-bold">Add Failover DNS Server</h2>
                <p class="text-xs text-[#9AA7BD]">
                    The Android TV &amp; Mobile app tests active servers in priority order (1, 2, 3, 4...) whenever ISP blocking or downtime occurs.
                </p>
                <form method="post" action="dashboard.php?tab=dns" class="space-y-3">
                    <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                    <input type="hidden" name="action" value="add_dns">

                    <div>
                        <label class="block text-xs text-[#9AA7BD] mb-1">Server Label</label>
                        <input type="text" name="label" placeholder="e.g. Primary CDN DNS" required
                               class="w-full rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-2 text-sm text-white">
                    </div>
                    <div>
                        <label class="block text-xs text-[#9AA7BD] mb-1">Portal Base URL</label>
                        <input type="url" name="dns_url" placeholder="https://dns5.yourdomain.com" required
                               class="w-full rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-2 text-sm text-white">
                    </div>
                    <div>
                        <label class="block text-xs text-[#9AA7BD] mb-1">Priority (1 = Highest)</label>
                        <input type="number" name="priority" value="<?= count($dnsServers) + 1 ?>" min="1"
                               class="w-full rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-2 text-sm text-white">
                    </div>
                    <label class="flex items-center gap-2 text-xs text-[#9AA7BD]">
                        <input type="checkbox" name="is_active" value="1" checked class="rounded">
                        Active immediately
                    </label>
                    <button type="submit"
                            class="w-full rounded-xl bg-[#2D8CFF] hover:bg-[#4DA3FF] text-white text-sm font-semibold py-2.5">
                        Add DNS Endpoint
                    </button>
                </form>
            </div>

            <!-- DNS List Table -->
            <div class="lg:col-span-2 bg-[#121722] border border-[#232D3F] rounded-2xl p-5 space-y-4">
                <h2 class="text-base font-bold">Configured Failover DNS Servers</h2>
                <div class="space-y-3">
                    <?php foreach ($dnsServers as $dns): ?>
                        <div class="bg-[#0B0E14] border border-[#232D3F] rounded-xl p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                            <form method="post" action="dashboard.php?tab=dns" class="flex-1 grid grid-cols-1 sm:grid-cols-12 gap-2 items-center">
                                <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                                <input type="hidden" name="action" value="edit_dns">
                                <input type="hidden" name="dns_id" value="<?= (int)$dns['id'] ?>">

                                <div class="sm:col-span-2">
                                    <label class="block text-[10px] text-[#9AA7BD]">Priority</label>
                                    <input type="number" name="priority" value="<?= (int)$dns['priority'] ?>" min="1"
                                           class="w-full rounded-lg bg-[#121722] border border-[#232D3F] px-2 py-1.5 text-xs text-white">
                                </div>
                                <div class="sm:col-span-4">
                                    <label class="block text-[10px] text-[#9AA7BD]">Label</label>
                                    <input type="text" name="label" value="<?= h($dns['label']) ?>"
                                           class="w-full rounded-lg bg-[#121722] border border-[#232D3F] px-2 py-1.5 text-xs text-white">
                                </div>
                                <div class="sm:col-span-5">
                                    <label class="block text-[10px] text-[#9AA7BD]">DNS URL</label>
                                    <input type="url" name="dns_url" value="<?= h($dns['dns_url']) ?>"
                                           class="w-full rounded-lg bg-[#121722] border border-[#232D3F] px-2 py-1.5 text-xs font-mono text-white">
                                </div>
                                <div class="sm:col-span-1 flex justify-end pt-3 sm:pt-4">
                                    <button type="submit" class="px-2.5 py-1.5 rounded-lg bg-[#2D8CFF]/20 border border-[#2D8CFF]/50 text-[#2D8CFF] text-xs font-semibold">
                                        Save
                                    </button>
                                </div>
                            </form>

                            <div class="flex items-center gap-1.5 shrink-0">
                                <form method="post" action="dashboard.php?tab=dns">
                                    <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                                    <input type="hidden" name="action" value="move_dns">
                                    <input type="hidden" name="dns_id" value="<?= (int)$dns['id'] ?>">
                                    <input type="hidden" name="direction" value="up">
                                    <button type="submit" title="Higher priority"
                                            class="px-2 py-1.5 rounded-lg bg-[#1A2232] border border-[#232D3F] text-xs">↑</button>
                                </form>
                                <form method="post" action="dashboard.php?tab=dns">
                                    <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                                    <input type="hidden" name="action" value="move_dns">
                                    <input type="hidden" name="dns_id" value="<?= (int)$dns['id'] ?>">
                                    <input type="hidden" name="direction" value="down">
                                    <button type="submit" title="Lower priority"
                                            class="px-2 py-1.5 rounded-lg bg-[#1A2232] border border-[#232D3F] text-xs">↓</button>
                                </form>
                                <form method="post" action="dashboard.php?tab=dns">
                                    <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                                    <input type="hidden" name="action" value="toggle_dns">
                                    <input type="hidden" name="dns_id" value="<?= (int)$dns['id'] ?>">
                                    <button type="submit"
                                            class="px-2.5 py-1.5 rounded-lg text-xs font-semibold border <?= (int)$dns['is_active'] === 1 ? 'bg-emerald-500/15 border-emerald-500/40 text-emerald-300' : 'bg-slate-600/20 border-slate-600 text-slate-400' ?>">
                                        <?= (int)$dns['is_active'] === 1 ? 'Active' : 'Inactive' ?>
                                    </button>
                                </form>
                                <form method="post" action="dashboard.php?tab=dns" onsubmit="return confirm('Delete this DNS server?');">
                                    <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                                    <input type="hidden" name="action" value="delete_dns">
                                    <input type="hidden" name="dns_id" value="<?= (int)$dns['id'] ?>">
                                    <button type="submit"
                                            class="px-2.5 py-1.5 rounded-lg bg-red-500/15 border border-red-500/40 text-red-300 text-xs">
                                        Del
                                    </button>
                                </form>
                            </div>
                        </div>
                    <?php endforeach; ?>
                </div>
            </div>
        </section>

    <?php elseif ($activeTab === 'security'): ?>
        <!-- =================================================================== -->
        <!-- TAB 3: ADMIN PASSWORD & API ENDPOINT INFO                           -->
        <!-- =================================================================== -->
        <section class="grid grid-cols-1 md:grid-cols-2 gap-6">
            <div class="bg-[#121722] border border-[#232D3F] rounded-2xl p-6 space-y-4">
                <h2 class="text-base font-bold">Change Admin Password</h2>
                <form method="post" action="dashboard.php?tab=security" class="space-y-3">
                    <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                    <input type="hidden" name="action" value="change_admin_password">
                    <div>
                        <label class="block text-xs text-[#9AA7BD] mb-1">Current Password</label>
                        <input type="password" name="current_password" required
                               class="w-full rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-2 text-sm text-white">
                    </div>
                    <div>
                        <label class="block text-xs text-[#9AA7BD] mb-1">New Password (min 6 chars)</label>
                        <input type="password" name="new_password" required minlength="6"
                               class="w-full rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-2 text-sm text-white">
                    </div>
                    <button type="submit" class="rounded-xl bg-[#2D8CFF] hover:bg-[#4DA3FF] px-5 py-2.5 text-sm font-semibold text-white">
                        Update Password
                    </button>
                </form>
            </div>

            <div class="bg-[#121722] border border-[#232D3F] rounded-2xl p-6 space-y-3">
                <h2 class="text-base font-bold">Android App Sync API Endpoint</h2>
                <p class="text-xs text-[#9AA7BD]">
                    Configure <code class="text-[#00C2A8]">ADMIN_PANEL_URL</code> in <code class="text-[#00C2A8]">BrandConfig.kt</code> (or via <code class="text-[#00C2A8]">scripts/rebrand_client.sh --panel</code>) to your hosted base URL.
                </p>
                <div class="bg-[#0B0E14] border border-[#232D3F] rounded-xl p-3 font-mono text-xs text-[#00C2A8] break-all">
                    GET /api/get_config.php?mac=00:1A:79:XX:XX:XX&amp;key=123456
                </div>
                <p class="text-xs text-[#9AA7BD]">
                    Unknown MAC+Key requests automatically appear as <span class="text-amber-300 font-semibold">Pending</span> in the Devices tab so you can activate them and assign up to 3 playlists in one click.
                </p>
            </div>
        </section>

    <?php else: ?>
        <!-- =================================================================== -->
        <!-- TAB 1: DEVICES (MAC + KEY) & 3-PLAYLIST SLOTS MANAGER               -->
        <!-- =================================================================== -->

        <?php if ($managedDevice): ?>
            <!-- 3-Playlist Slot Editor Drawer for Selected Device -->
            <section class="bg-[#121722] border-2 border-[#2D8CFF]/60 rounded-2xl p-6 space-y-5">
                <div class="flex flex-wrap items-center justify-between gap-3">
                    <div>
                        <span class="text-xs font-bold uppercase tracking-wider text-[#00C2A8]">Managing 3 Playlist Slots</span>
                        <h2 class="text-lg font-bold mt-0.5">
                            MAC: <span class="font-mono text-[#2D8CFF]"><?= h($managedDevice['mac_address']) ?></span>
                            <span class="text-sm text-[#9AA7BD] font-normal ml-2">Key: <code class="text-white"><?= h($managedDevice['device_key']) ?></code></span>
                        </h2>
                    </div>
                    <div class="flex items-center gap-2">
                        <a target="_blank"
                           href="api/get_config.php?mac=<?= urlencode((string)$managedDevice['mac_address']) ?>&amp;key=<?= urlencode((string)$managedDevice['device_key']) ?>"
                           class="px-3 py-1.5 rounded-xl bg-[#1A2232] border border-[#232D3F] text-xs font-semibold text-[#00C2A8]">
                            Test JSON API
                        </a>
                        <a href="dashboard.php?tab=devices"
                           class="px-3 py-1.5 rounded-xl bg-[#1A2232] border border-[#232D3F] text-xs font-semibold text-[#9AA7BD] hover:text-white">
                            Close Slots Editor
                        </a>
                    </div>
                </div>

                <div class="grid grid-cols-1 lg:grid-cols-3 gap-4">
                    <?php for ($slot = 1; $slot <= MAX_PLAYLIST_SLOTS; $slot++):
                        $pl = $managedSlots[$slot] ?? null;
                        $plType = $pl['playlist_type'] ?? 'xtream';
                    ?>
                        <div class="bg-[#0B0E14] border border-[#232D3F] rounded-2xl p-4 space-y-3">
                            <div class="flex items-center justify-between">
                                <span class="text-sm font-bold text-white">Slot #<?= $slot ?></span>
                                <span class="text-[11px] px-2 py-0.5 rounded-md <?= $pl ? 'bg-[#00C2A8]/15 text-[#00C2A8]' : 'bg-slate-700/40 text-slate-400' ?>">
                                    <?= $pl ? strtoupper(h($plType)) : 'EMPTY' ?>
                                </span>
                            </div>

                            <form method="post" action="dashboard.php?tab=devices&amp;manage_device=<?= (int)$managedDevice['id'] ?>" class="space-y-2.5">
                                <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                                <input type="hidden" name="action" value="save_playlist_slot">
                                <input type="hidden" name="device_id" value="<?= (int)$managedDevice['id'] ?>">
                                <input type="hidden" name="slot_number" value="<?= $slot ?>">

                                <div>
                                    <label class="block text-[11px] text-[#9AA7BD] mb-1">Playlist Name</label>
                                    <input type="text" name="playlist_name"
                                           value="<?= h($pl['playlist_name'] ?? "Playlist $slot") ?>"
                                           class="w-full rounded-lg bg-[#121722] border border-[#232D3F] px-3 py-1.5 text-xs text-white">
                                </div>

                                <div>
                                    <label class="block text-[11px] text-[#9AA7BD] mb-1">Playlist Type</label>
                                    <select name="playlist_type"
                                            class="w-full rounded-lg bg-[#121722] border border-[#232D3F] px-3 py-1.5 text-xs text-white">
                                        <option value="xtream" <?= $plType === 'xtream' ? 'selected' : '' ?>>Xtream Codes API</option>
                                        <option value="m3u" <?= $plType === 'm3u' ? 'selected' : '' ?>>M3U / M3U8 URL</option>
                                    </select>
                                </div>

                                <div>
                                    <label class="block text-[11px] text-[#9AA7BD] mb-1">Username (Xtream)</label>
                                    <input type="text" name="username" value="<?= h($pl['username'] ?? '') ?>"
                                           placeholder="xtream_user"
                                           class="w-full rounded-lg bg-[#121722] border border-[#232D3F] px-3 py-1.5 text-xs text-white">
                                </div>

                                <div>
                                    <label class="block text-[11px] text-[#9AA7BD] mb-1">Password (Xtream)</label>
                                    <input type="text" name="password" value="<?= h($pl['password'] ?? '') ?>"
                                           placeholder="xtream_pass"
                                           class="w-full rounded-lg bg-[#121722] border border-[#232D3F] px-3 py-1.5 text-xs text-white">
                                </div>

                                <div>
                                    <label class="block text-[11px] text-[#9AA7BD] mb-1">Custom DNS Override (Optional)</label>
                                    <input type="text" name="dns_url" value="<?= h($pl['dns_url'] ?? '') ?>"
                                           placeholder="Leave blank for Auto Multi-DNS"
                                           class="w-full rounded-lg bg-[#121722] border border-[#232D3F] px-3 py-1.5 text-xs text-white">
                                </div>

                                <div>
                                    <label class="block text-[11px] text-[#9AA7BD] mb-1">M3U URL (if M3U mode)</label>
                                    <input type="text" name="m3u_url" value="<?= h($pl['m3u_url'] ?? '') ?>"
                                           placeholder="http://server/get.php?..."
                                           class="w-full rounded-lg bg-[#121722] border border-[#232D3F] px-3 py-1.5 text-xs text-white">
                                </div>

                                <div class="flex gap-2 pt-1">
                                    <button type="submit"
                                            class="flex-1 rounded-lg bg-[#2D8CFF] hover:bg-[#4DA3FF] py-2 text-xs font-semibold text-white">
                                        Save Slot <?= $slot ?>
                                    </button>
                                </div>
                            </form>

                            <?php if ($pl): ?>
                                <form method="post" action="dashboard.php?tab=devices&amp;manage_device=<?= (int)$managedDevice['id'] ?>"
                                      onsubmit="return confirm('Clear Slot #<?= $slot ?>?');">
                                    <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                                    <input type="hidden" name="action" value="clear_playlist_slot">
                                    <input type="hidden" name="device_id" value="<?= (int)$managedDevice['id'] ?>">
                                    <input type="hidden" name="slot_number" value="<?= $slot ?>">
                                    <button type="submit"
                                            class="w-full rounded-lg bg-red-500/15 border border-red-500/40 py-1.5 text-xs font-semibold text-red-300">
                                        Clear Slot <?= $slot ?>
                                    </button>
                                </form>
                            <?php endif; ?>
                        </div>
                    <?php endfor; ?>
                </div>
            </section>
        <?php endif; ?>

        <section class="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <!-- Register / Edit Device Form -->
            <div class="bg-[#121722] border border-[#232D3F] rounded-2xl p-5 space-y-4">
                <div class="flex items-center justify-between">
                    <h2 class="text-base font-bold"><?= $editingDevice ? 'Edit Device' : 'Register Device MAC' ?></h2>
                    <?php if ($editingDevice): ?>
                        <a href="dashboard.php?tab=devices" class="text-xs text-[#9AA7BD] hover:text-white">Cancel Edit</a>
                    <?php endif; ?>
                </div>

                <form method="post" action="dashboard.php?tab=devices" class="space-y-3">
                    <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                    <input type="hidden" name="action" value="save_device">
                    <input type="hidden" name="device_id" value="<?= (int)($editingDevice['id'] ?? 0) ?>">

                    <div>
                        <label class="block text-xs text-[#9AA7BD] mb-1">Device MAC Address</label>
                        <input type="text" name="mac_address" required
                               value="<?= h($editingDevice['mac_address'] ?? '') ?>"
                               placeholder="00:1A:79:AB:CD:EF"
                               class="w-full rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-2 text-sm font-mono uppercase text-white">
                    </div>

                    <div>
                        <label class="block text-xs text-[#9AA7BD] mb-1">6-Digit Device Key</label>
                        <div class="flex gap-2">
                            <input type="text" id="device_key_input" name="device_key" required
                                   value="<?= h($editingDevice['device_key'] ?? '') ?>"
                                   placeholder="123456"
                                   class="flex-1 rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-2 text-sm font-mono text-white">
                            <button type="button"
                                    onclick="document.getElementById('device_key_input').value = String(Math.floor(100000 + Math.random() * 900000));"
                                    class="px-3 py-2 rounded-xl bg-[#1A2232] border border-[#232D3F] text-xs font-semibold text-[#00C2A8]">
                                Gen
                            </button>
                        </div>
                    </div>

                    <div class="grid grid-cols-2 gap-2">
                        <div>
                            <label class="block text-xs text-[#9AA7BD] mb-1">Status</label>
                            <?php $curStatus = $editingDevice['status'] ?? 'active'; ?>
                            <select name="status" class="w-full rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-2 text-sm text-white">
                                <option value="active" <?= $curStatus === 'active' ? 'selected' : '' ?>>Active</option>
                                <option value="pending" <?= $curStatus === 'pending' ? 'selected' : '' ?>>Pending</option>
                                <option value="expired" <?= $curStatus === 'expired' ? 'selected' : '' ?>>Expired</option>
                                <option value="blocked" <?= $curStatus === 'blocked' ? 'selected' : '' ?>>Blocked</option>
                            </select>
                        </div>
                        <div>
                            <label class="block text-xs text-[#9AA7BD] mb-1">Expiry Date (Opt.)</label>
                            <input type="date" name="expiry_date" value="<?= h($editingDevice['expiry_date'] ?? '') ?>"
                                   class="w-full rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-2 text-sm text-white">
                        </div>
                    </div>

                    <div>
                        <label class="block text-xs text-[#9AA7BD] mb-1">Customer Note</label>
                        <input type="text" name="customer_note" value="<?= h($editingDevice['customer_note'] ?? '') ?>"
                               placeholder="e.g. John Doe — Living Room TV"
                               class="w-full rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-2 text-sm text-white">
                    </div>

                    <button type="submit"
                            class="w-full rounded-xl bg-[#2D8CFF] hover:bg-[#4DA3FF] text-white text-sm font-semibold py-2.5">
                        <?= $editingDevice ? 'Update Device' : 'Save Device' ?>
                    </button>
                </form>
            </div>

            <!-- Registered Devices Table -->
            <div class="lg:col-span-2 bg-[#121722] border border-[#232D3F] rounded-2xl p-5 space-y-4">
                <div class="flex flex-wrap items-center justify-between gap-3">
                    <h2 class="text-base font-bold">Registered Devices (<?= count($devices) ?>)</h2>

                    <form method="get" action="dashboard.php" class="flex flex-wrap gap-2">
                        <input type="hidden" name="tab" value="devices">
                        <select name="status" onchange="this.form.submit()"
                                class="rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-1.5 text-xs text-white">
                            <option value="all" <?= $statusFilter === 'all' ? 'selected' : '' ?>>All Statuses</option>
                            <option value="active" <?= $statusFilter === 'active' ? 'selected' : '' ?>>Active</option>
                            <option value="pending" <?= $statusFilter === 'pending' ? 'selected' : '' ?>>Pending</option>
                            <option value="expired" <?= $statusFilter === 'expired' ? 'selected' : '' ?>>Expired</option>
                            <option value="blocked" <?= $statusFilter === 'blocked' ? 'selected' : '' ?>>Blocked</option>
                        </select>
                        <input type="text" name="q" value="<?= h($searchQuery) ?>" placeholder="Search MAC / Key / Note..."
                               class="rounded-xl bg-[#0B0E14] border border-[#232D3F] px-3 py-1.5 text-xs text-white">
                        <button type="submit" class="px-3 py-1.5 rounded-xl bg-[#1A2232] border border-[#232D3F] text-xs font-semibold">
                            Filter
                        </button>
                    </form>
                </div>

                <?php if (empty($devices)): ?>
                    <div class="rounded-xl bg-[#0B0E14] border border-[#232D3F] p-8 text-center text-sm text-[#9AA7BD]">
                        No devices found. Register a MAC address on the left, or launch the app with <code class="text-[#00C2A8]">ADMIN_PANEL_URL</code> configured to auto-register incoming devices.
                    </div>
                <?php else: ?>
                    <div class="space-y-3">
                        <?php foreach ($devices as $dev): ?>
                            <div class="bg-[#0B0E14] border border-[#232D3F] rounded-xl p-4 flex flex-col md:flex-row md:items-center justify-between gap-3">
                                <div class="space-y-1">
                                    <div class="flex flex-wrap items-center gap-2">
                                        <span class="font-mono font-bold text-sm text-white"><?= h($dev['mac_address']) ?></span>
                                        <span class="font-mono text-xs px-2 py-0.5 rounded bg-[#1A2232] text-[#00C2A8]">
                                            Key: <?= h($dev['device_key']) ?>
                                        </span>
                                        <span class="text-[11px] font-semibold px-2 py-0.5 rounded border <?= statusBadgeClass((string)$dev['status']) ?>">
                                            <?= strtoupper(h($dev['status'])) ?>
                                        </span>
                                        <span class="text-xs text-[#9AA7BD]">
                                            Slots: <strong class="text-white"><?= (int)$dev['playlist_count'] ?>/<?= MAX_PLAYLIST_SLOTS ?></strong>
                                        </span>
                                    </div>
                                    <div class="text-xs text-[#9AA7BD] flex flex-wrap gap-3">
                                        <?php if (!empty($dev['customer_note'])): ?>
                                            <span><?= h($dev['customer_note']) ?></span>
                                        <?php endif; ?>
                                        <?php if (!empty($dev['expiry_date'])): ?>
                                            <span>Exp: <?= h($dev['expiry_date']) ?></span>
                                        <?php endif; ?>
                                        <?php if (!empty($dev['last_seen_at'])): ?>
                                            <span>Last seen: <?= h($dev['last_seen_at']) ?></span>
                                        <?php endif; ?>
                                    </div>
                                </div>

                                <div class="flex flex-wrap items-center gap-1.5">
                                    <a href="dashboard.php?tab=devices&amp;manage_device=<?= (int)$dev['id'] ?>"
                                       class="px-3 py-1.5 rounded-lg bg-[#2D8CFF]/20 border border-[#2D8CFF]/50 text-[#2D8CFF] text-xs font-semibold">
                                        3 Playlists
                                    </a>
                                    <a href="dashboard.php?tab=devices&amp;edit_device=<?= (int)$dev['id'] ?>"
                                       class="px-2.5 py-1.5 rounded-lg bg-[#1A2232] border border-[#232D3F] text-xs font-semibold text-white">
                                        Edit
                                    </a>
                                    <?php if ($dev['status'] !== 'active'): ?>
                                        <form method="post" action="dashboard.php?tab=devices">
                                            <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                                            <input type="hidden" name="action" value="set_device_status">
                                            <input type="hidden" name="device_id" value="<?= (int)$dev['id'] ?>">
                                            <input type="hidden" name="status" value="active">
                                            <button type="submit" class="px-2.5 py-1.5 rounded-lg bg-emerald-500/15 border border-emerald-500/40 text-emerald-300 text-xs font-semibold">
                                                Activate
                                            </button>
                                        </form>
                                    <?php else: ?>
                                        <form method="post" action="dashboard.php?tab=devices">
                                            <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                                            <input type="hidden" name="action" value="set_device_status">
                                            <input type="hidden" name="device_id" value="<?= (int)$dev['id'] ?>">
                                            <input type="hidden" name="status" value="blocked">
                                            <button type="submit" class="px-2.5 py-1.5 rounded-lg bg-amber-500/15 border border-amber-500/40 text-amber-300 text-xs font-semibold">
                                                Block
                                            </button>
                                        </form>
                                    <?php endif; ?>
                                    <form method="post" action="dashboard.php?tab=devices" onsubmit="return confirm('Delete this device and its playlists?');">
                                        <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">
                                        <input type="hidden" name="action" value="delete_device">
                                        <input type="hidden" name="device_id" value="<?= (int)$dev['id'] ?>">
                                        <button type="submit" class="px-2.5 py-1.5 rounded-lg bg-red-500/15 border border-red-500/40 text-red-300 text-xs">
                                            Del
                                        </button>
                                    </form>
                                </div>
                            </div>
                        <?php endforeach; ?>
                    </div>
                <?php endif; ?>
            </div>
        </section>
    <?php endif; ?>
</main>

</body>
</html>
