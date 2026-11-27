# Plexo IPTV Web Admin Panel — Deployment Guide

Zero-dependency PHP 8+ (PDO MySQL) + Tailwind dark UI admin panel for managing **4+ failover DNS servers**, **Device MAC + 6-digit Key activations**, and **up to 3 IPTV playlists per MAC**.

---

## Option A: Deploy on cPanel / Shared Hosting (5 Steps)

1. **Create MySQL Database & User**
   - Open cPanel → **MySQL Databases**, create a database (e.g. `cpaneluser_plexo`), create a database user with a strong password, and grant **ALL PRIVILEGES**.
2. **Import Schema**
   - Open **phpMyAdmin**, select the new database, click **Import**, and upload `admin-panel/database.sql`.
3. **Upload Files**
   - Upload the contents of `admin-panel/` into your domain/subdomain folder (e.g., `public_html/admin/` or `public_html/`).
4. **Configure Database Credentials**
   - Edit `config/db.php` and set `DB_HOST` (`localhost` or `127.0.0.1`), `DB_NAME`, `DB_USER`, and `DB_PASS`.
5. **Sign In & Connect Your App**
   - Visit `https://admin.yourdomain.com/login.php`, sign in with **`admin` / `admin123`**, change your password under **Admin Security**, add your 4+ live DNS endpoints, and build your client APK using:
     ```bash
     ./scripts/rebrand_client.sh --name "Your Brand" --package "com.yourbrand.tv" --panel "https://admin.yourdomain.com"
     ```

---

## Option B: Deploy on Ubuntu VPS (Nginx + PHP-FPM + MySQL) (5 Steps)

1. **Install Stack & Upload Panel**
   ```bash
   sudo apt update && sudo apt install -y nginx mysql-server php-fpm php-mysql
   sudo mkdir -p /var/www/plexo-admin
   sudo cp -r admin-panel/* /var/www/plexo-admin/
   sudo chown -R www-data:www-data /var/www/plexo-admin
   ```
2. **Import MySQL Database**
   ```bash
   sudo mysql -e "CREATE DATABASE plexo_admin CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
   sudo mysql -e "CREATE USER 'plexo_user'@'127.0.0.1' IDENTIFIED BY 'STRONG_PASSWORD';"
   sudo mysql -e "GRANT ALL PRIVILEGES ON plexo_admin.* TO 'plexo_user'@'127.0.0.1'; FLUSH PRIVILEGES;"
   sudo mysql plexo_admin < /var/www/plexo-admin/database.sql
   ```
3. **Edit `config/db.php`**
   - Update `DB_NAME` (`plexo_admin`), `DB_USER` (`plexo_user`), and `DB_PASS` (`STRONG_PASSWORD`).
4. **Configure Nginx Virtual Host**
   ```nginx
   server {
       listen 80;
       server_name admin.yourdomain.com;
       root /var/www/plexo-admin;
       index index.php login.php;

       location / {
           try_files $uri $uri/ =404;
       }

       location ~ \.php$ {
           include snippets/fastcgi-php.conf;
           fastcgi_pass unix:/run/php/php8.3-fpm.sock; # adjust to installed PHP-FPM socket
       }

       location ~ /config/ {
           deny all;
       }
   }
   ```
   Reload Nginx (`sudo nginx -t && sudo systemctl reload nginx`) and enable HTTPS with Certbot (`sudo certbot --nginx -d admin.yourdomain.com`).
5. **Verify Live API & Sign In**
   - Test JSON API: `curl "https://admin.yourdomain.com/api/get_config.php?mac=00:1A:79:11:22:33&key=123456"`
   - Open `https://admin.yourdomain.com/login.php` (`admin` / `admin123`), change the admin password immediately, and activate the auto-registered device!
