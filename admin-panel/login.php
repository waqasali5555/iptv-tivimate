<?php
declare(strict_types=1);

require_once __DIR__ . '/config/db.php';
require_once __DIR__ . '/config/auth.php';

startAdminSession();
if (isAdminLoggedIn()) {
    header('Location: dashboard.php');
    exit;
}

$error = '';
$username = '';

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    verifyCsrfToken($_POST['csrf_token'] ?? null);
    $username = trim((string)($_POST['username'] ?? ''));
    $password = (string)($_POST['password'] ?? '');

    if ($username === '' || $password === '') {
        $error = 'Please enter both username and password.';
    } else {
        try {
            $pdo = getDb();
            $stmt = $pdo->prepare('SELECT id, username, password_hash FROM admins WHERE username = ? LIMIT 1');
            $stmt->execute([$username]);
            $admin = $stmt->fetch();

            if ($admin && password_verify($password, (string)$admin['password_hash'])) {
                session_regenerate_id(true);
                $_SESSION['admin_id'] = (int)$admin['id'];
                $_SESSION['admin_username'] = (string)$admin['username'];
                header('Location: dashboard.php');
                exit;
            }
            $error = 'Invalid admin credentials.';
        } catch (Throwable $e) {
            $error = 'Database connection failed. Check config/db.php and database.sql.';
        }
    }
}

$csrf = csrfToken();
?>
<!DOCTYPE html>
<html lang="en" class="dark">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Plexo Admin Panel — Sign In</title>
    <script src="https://cdn.tailwindcss.com"></script>
</head>
<body class="min-h-screen bg-[#0B0E14] text-[#F3F6FC] flex items-center justify-center p-4">
    <div class="w-full max-w-md bg-[#121722] border border-[#232D3F] rounded-2xl p-8 shadow-2xl">
        <div class="flex items-center gap-3 mb-6">
            <div class="w-11 h-11 rounded-xl bg-[#2D8CFF]/20 border border-[#2D8CFF]/50 flex items-center justify-center text-[#2D8CFF] font-bold text-xl">
                P
            </div>
            <div>
                <h1 class="text-xl font-bold tracking-tight">Plexo Admin Panel</h1>
                <p class="text-xs text-[#9AA7BD]">Multi-DNS &amp; Device MAC Management</p>
            </div>
        </div>

        <?php if ($error !== ''): ?>
            <div class="mb-4 rounded-xl bg-red-500/15 border border-red-500/40 px-4 py-3 text-sm text-red-300">
                <?= h($error) ?>
            </div>
        <?php endif; ?>

        <form method="post" action="login.php" class="space-y-4">
            <input type="hidden" name="csrf_token" value="<?= h($csrf) ?>">

            <div>
                <label class="block text-xs font-semibold text-[#9AA7BD] uppercase mb-1.5">Username</label>
                <input
                    type="text"
                    name="username"
                    value="<?= h($username) ?>"
                    required
                    autofocus
                    placeholder="admin"
                    class="w-full rounded-xl bg-[#0B0E14] border border-[#232D3F] focus:border-[#2D8CFF] focus:outline-none px-4 py-2.5 text-sm text-white"
                >
            </div>

            <div>
                <label class="block text-xs font-semibold text-[#9AA7BD] uppercase mb-1.5">Password</label>
                <input
                    type="password"
                    name="password"
                    required
                    placeholder="••••••••"
                    class="w-full rounded-xl bg-[#0B0E14] border border-[#232D3F] focus:border-[#2D8CFF] focus:outline-none px-4 py-2.5 text-sm text-white"
                >
            </div>

            <button
                type="submit"
                class="w-full rounded-xl bg-[#2D8CFF] hover:bg-[#4DA3FF] transition font-semibold text-sm py-3 text-white shadow-lg shadow-[#2D8CFF]/20"
            >
                Sign In to Dashboard
            </button>
        </form>

        <p class="mt-6 text-center text-xs text-[#9AA7BD]">
            Default credentials: <code class="text-[#00C2A8]">admin / admin123</code> — change in Settings after login.
        </p>
    </div>
</body>
</html>
