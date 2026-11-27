#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# Plexo 1-Click White-Label Client Rebrand & APK Builder
#
# Updates BrandConfig.kt, strings.xml, app/build.gradle.kts (applicationId),
# and optional drawable/ic_client_logo.png, builds the APK into dist/<slug>.apk,
# and automatically restores the master Plexo template on exit.
# ==============================================================================

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BRAND_CONFIG="$ROOT_DIR/app/src/main/java/com/plextech/tvplayer/config/BrandConfig.kt"
STRINGS_XML="$ROOT_DIR/app/src/main/res/values/strings.xml"
APP_GRADLE="$ROOT_DIR/app/build.gradle.kts"
MANIFEST_XML="$ROOT_DIR/app/src/main/AndroidManifest.xml"
CLIENT_LOGO_DEST="$ROOT_DIR/app/src/main/res/drawable/ic_client_logo.png"
DIST_DIR="$ROOT_DIR/dist"

CLIENT_NAME=""
CLIENT_PACKAGE=""
DNS1=""
DNS2=""
DNS3=""
DNS4=""
ADMIN_PANEL=""
LOGO_PATH=""
BUILD_TYPE="release"

usage() {
    cat <<EOF
Usage: $(basename "$0") [OPTIONS]

Options:
  --name <AppName>         Client application display name (e.g. "StreamNova TV")
  --package <PkgId>        Android applicationId (e.g. "com.streamnova.iptv")
  --dns1 <Url>             Primary DNS / portal URL
  --dns2 <Url>             Secondary failover DNS URL
  --dns3 <Url>             Tertiary failover DNS URL
  --dns4 <Url>             Quaternary failover DNS URL
  --panel <Url>            External PHP/MySQL Admin Panel base URL
  --logo <Path>            Optional path to client PNG logo (copied to drawable/ic_client_logo.png)
  --build-type <Type>      "release" (default, falls back to debug if keystore absent) or "debug"
  -h, --help               Show this help message

If --name or --package are omitted, the script prompts interactively.
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --name) CLIENT_NAME="${2:-}"; shift 2 ;;
        --package) CLIENT_PACKAGE="${2:-}"; shift 2 ;;
        --dns1) DNS1="${2:-}"; shift 2 ;;
        --dns2) DNS2="${2:-}"; shift 2 ;;
        --dns3) DNS3="${2:-}"; shift 2 ;;
        --dns4) DNS4="${2:-}"; shift 2 ;;
        --panel) ADMIN_PANEL="${2:-}"; shift 2 ;;
        --logo) LOGO_PATH="${2:-}"; shift 2 ;;
        --build-type) BUILD_TYPE="${2:-debug}"; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) echo "Error: Unknown option '$1'" >&2; usage; exit 1 ;;
    esac
done

# Interactive prompts for missing options when running in a terminal
if [[ -t 0 ]]; then
    if [[ -z "$CLIENT_NAME" ]]; then
        read -r -p "Client App Name (e.g. Nova TV): " CLIENT_NAME
    fi
    if [[ -z "$CLIENT_PACKAGE" ]]; then
        read -r -p "Client Package / applicationId (e.g. com.novatv.iptv): " CLIENT_PACKAGE
    fi
    if [[ -z "$DNS1" ]]; then
        read -r -p "DNS 1 URL (leave blank to keep default): " DNS1
    fi
    if [[ -z "$DNS2" ]]; then
        read -r -p "DNS 2 URL (leave blank to keep default): " DNS2
    fi
    if [[ -z "$DNS3" ]]; then
        read -r -p "DNS 3 URL (leave blank to keep default): " DNS3
    fi
    if [[ -z "$DNS4" ]]; then
        read -r -p "DNS 4 URL (leave blank to keep default): " DNS4
    fi
    if [[ -z "$ADMIN_PANEL" ]]; then
        read -r -p "Admin Panel URL (optional, press Enter for none): " ADMIN_PANEL
    fi
    if [[ -z "$LOGO_PATH" ]]; then
        read -r -p "Path to Client PNG Logo (optional, press Enter to skip): " LOGO_PATH
    fi
fi

if [[ -z "$CLIENT_NAME" || -z "$CLIENT_PACKAGE" ]]; then
    echo "Error: Both --name and --package are required." >&2
    exit 1
fi

if [[ ! "$CLIENT_PACKAGE" =~ ^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$ ]]; then
    echo "Error: Invalid Android applicationId '$CLIENT_PACKAGE' (example: com.clientbrand.iptv)." >&2
    exit 1
fi

if [[ "$BUILD_TYPE" != "debug" && "$BUILD_TYPE" != "release" ]]; then
    echo "Error: --build-type must be 'debug' or 'release'." >&2
    exit 1
fi

if [[ -n "$LOGO_PATH" && ! -f "$LOGO_PATH" ]]; then
    echo "Error: Logo file not found at '$LOGO_PATH'." >&2
    exit 1
fi

if ! command -v python3 >/dev/null 2>&1; then
    echo "Error: python3 is required by this script." >&2
    exit 1
fi

# Resolve JDK 21/17 if installed so Gradle + AGP run cleanly
if [[ -z "${JAVA_HOME:-}" ]]; then
    if [[ -d "/usr/lib/jvm/java-21-openjdk-amd64" ]]; then
        export JAVA_HOME="/usr/lib/jvm/java-21-openjdk-amd64"
    elif [[ -d "/usr/lib/jvm/java-17-openjdk-amd64" ]]; then
        export JAVA_HOME="/usr/lib/jvm/java-17-openjdk-amd64"
    fi
fi

# Slug for output APK filename
CLIENT_SLUG="$(printf '%s' "$CLIENT_NAME" | tr '[:upper:]' '[:lower:]' | sed -E 's/[^a-z0-9]+/_/g; s/^_+|_+$//g')"
[[ -z "$CLIENT_SLUG" ]] && CLIENT_SLUG="client_build"

BACKUP_DIR="$(mktemp -d)"
LOGO_CREATED=0

restore_template() {
    local exit_code=$?
    echo "[Rebrand] Restoring master Plexo template files..."
    cp "$BACKUP_DIR/BrandConfig.kt" "$BRAND_CONFIG"
    cp "$BACKUP_DIR/strings.xml" "$STRINGS_XML"
    cp "$BACKUP_DIR/build.gradle.kts" "$APP_GRADLE"
    cp "$BACKUP_DIR/AndroidManifest.xml" "$MANIFEST_XML"
    if [[ "$LOGO_CREATED" -eq 1 && -f "$CLIENT_LOGO_DEST" ]]; then
        rm -f "$CLIENT_LOGO_DEST"
    elif [[ -f "$BACKUP_DIR/ic_client_logo.png" ]]; then
        cp "$BACKUP_DIR/ic_client_logo.png" "$CLIENT_LOGO_DEST"
    fi
    rm -rf "$BACKUP_DIR"
    exit "$exit_code"
}
trap restore_template EXIT

# Back up master template files
cp "$BRAND_CONFIG" "$BACKUP_DIR/BrandConfig.kt"
cp "$STRINGS_XML" "$BACKUP_DIR/strings.xml"
cp "$APP_GRADLE" "$BACKUP_DIR/build.gradle.kts"
cp "$MANIFEST_XML" "$BACKUP_DIR/AndroidManifest.xml"
if [[ -f "$CLIENT_LOGO_DEST" ]]; then
    cp "$CLIENT_LOGO_DEST" "$BACKUP_DIR/ic_client_logo.png"
fi

echo "[Rebrand] Applying white-label configuration for '$CLIENT_NAME' ($CLIENT_PACKAGE)..."

if [[ -n "$LOGO_PATH" ]]; then
    if [[ ! -f "$CLIENT_LOGO_DEST" ]]; then
        LOGO_CREATED=1
    fi
    cp "$LOGO_PATH" "$CLIENT_LOGO_DEST"
fi

# Safely patch BrandConfig.kt, strings.xml, app/build.gradle.kts, and AndroidManifest.xml
CLIENT_NAME="$CLIENT_NAME" \
CLIENT_PACKAGE="$CLIENT_PACKAGE" \
DNS1="$DNS1" \
DNS2="$DNS2" \
DNS3="$DNS3" \
DNS4="$DNS4" \
ADMIN_PANEL="$ADMIN_PANEL" \
HAS_LOGO="$([[ -n "$LOGO_PATH" ]] && echo 1 || echo 0)" \
BRAND_CONFIG="$BRAND_CONFIG" \
STRINGS_XML="$STRINGS_XML" \
APP_GRADLE="$APP_GRADLE" \
MANIFEST_XML="$MANIFEST_XML" \
python3 - <<'PY'
import os
import re
from xml.sax.saxutils import escape

def kt_escape(s: str) -> str:
    return s.replace("\\", "\\\\").replace('"', '\\"')

client_name = os.environ["CLIENT_NAME"]
client_pkg = os.environ["CLIENT_PACKAGE"]
admin_panel = os.environ["ADMIN_PANEL"]
has_logo = os.environ["HAS_LOGO"] == "1"
dns_overrides = [os.environ["DNS1"], os.environ["DNS2"], os.environ["DNS3"], os.environ["DNS4"]]

# 1. Update BrandConfig.kt
with open(os.environ["BRAND_CONFIG"], "r", encoding="utf-8") as f:
    brand = f.read()

brand = re.sub(
    r'const val APP_NAME: String = ".*?"',
    f'const val APP_NAME: String = "{kt_escape(client_name)}"',
    brand,
    count=1,
)
brand = re.sub(
    r'const val PACKAGE_NAME: String = ".*?"',
    f'const val PACKAGE_NAME: String = "{kt_escape(client_pkg)}"',
    brand,
    count=1,
)
brand = re.sub(
    r'const val ADMIN_PANEL_URL: String = ".*?"',
    f'const val ADMIN_PANEL_URL: String = "{kt_escape(admin_panel)}"',
    brand,
    count=1,
)

dns_block_match = re.search(r'(val DNS_SERVERS: List<String> = listOf\()([\s\S]*?)(\))', brand)
if dns_block_match:
    existing_urls = re.findall(r'"([^"]*)"', dns_block_match.group(2))
    merged = []
    for idx in range(4):
        override = dns_overrides[idx].strip()
        if override:
            merged.append(override)
        elif idx < len(existing_urls):
            merged.append(existing_urls[idx])
        else:
            merged.append(f"https://dns{idx + 1}.example.com")
    formatted_items = ",\n".join(f'        "{kt_escape(u)}"' for u in merged)
    replacement = f"{dns_block_match.group(1)}\n{formatted_items}\n    {dns_block_match.group(3)}"
    brand = brand[:dns_block_match.start()] + replacement + brand[dns_block_match.end():]

with open(os.environ["BRAND_CONFIG"], "w", encoding="utf-8") as f:
    f.write(brand)

# 2. Update strings.xml
with open(os.environ["STRINGS_XML"], "r", encoding="utf-8") as f:
    strings_content = f.read()

strings_content = re.sub(
    r'<string name="app_name">.*?</string>',
    f'<string name="app_name">{escape(client_name)}</string>',
    strings_content,
    count=1,
)
with open(os.environ["STRINGS_XML"], "w", encoding="utf-8") as f:
    f.write(strings_content)

# 3. Update app/build.gradle.kts applicationId
with open(os.environ["APP_GRADLE"], "r", encoding="utf-8") as f:
    gradle_content = f.read()

gradle_content = re.sub(
    r'applicationId = ".*?"',
    f'applicationId = "{kt_escape(client_pkg)}"',
    gradle_content,
    count=1,
)
with open(os.environ["APP_GRADLE"], "w", encoding="utf-8") as f:
    f.write(gradle_content)

# 4. Update AndroidManifest.xml icon if a custom PNG logo was provided
if has_logo:
    with open(os.environ["MANIFEST_XML"], "r", encoding="utf-8") as f:
        manifest = f.read()
    manifest = manifest.replace(
        'android:icon="@drawable/ic_app_logo"',
        'android:icon="@drawable/ic_client_logo"',
        1,
    )
    with open(os.environ["MANIFEST_XML"], "w", encoding="utf-8") as f:
        f.write(manifest)
PY

has_release_keystore() {
    local props_file="$ROOT_DIR/keystore.properties"
    [[ -f "$props_file" ]] || return 1
    local store_rel
    store_rel="$(grep -E '^storeFile=' "$props_file" | head -n1 | cut -d'=' -f2- | tr -d '\r')"
    [[ -n "$store_rel" ]] || return 1
    [[ -f "$ROOT_DIR/$store_rel" || -f "$store_rel" ]]
}

EFFECTIVE_BUILD="$BUILD_TYPE"
if [[ "$EFFECTIVE_BUILD" == "release" ]] && ! has_release_keystore; then
    echo "[Rebrand] Warning: Release keystore not found (keystore.properties / storeFile). Falling back to debug build."
    EFFECTIVE_BUILD="debug"
fi

echo "[Rebrand] Building $EFFECTIVE_BUILD APK via Gradle..."
cd "$ROOT_DIR"
if [[ "$EFFECTIVE_BUILD" == "release" ]]; then
    ./gradlew assembleRelease --no-daemon
    SOURCE_APK="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
    if [[ ! -f "$SOURCE_APK" ]]; then
        SOURCE_APK="$ROOT_DIR/app/build/outputs/apk/release/app-release-unsigned.apk"
    fi
    OUT_APK="$DIST_DIR/${CLIENT_SLUG}-release.apk"
else
    ./gradlew assembleDebug --no-daemon
    SOURCE_APK="$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"
    OUT_APK="$DIST_DIR/${CLIENT_SLUG}-debug.apk"
fi

if [[ ! -f "$SOURCE_APK" ]]; then
    echo "Error: Expected APK not found at '$SOURCE_APK'." >&2
    exit 1
fi

mkdir -p "$DIST_DIR"
cp "$SOURCE_APK" "$OUT_APK"

echo "[Rebrand] SUCCESS! Output APK ready at: $OUT_APK"
ls -lh "$OUT_APK"
