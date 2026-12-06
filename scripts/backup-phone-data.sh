#!/usr/bin/env bash
# Back up all DayTiles app data (databases, sticker files, preferences, and installed APK)
# from a connected physical Android device before installing or testing anything on it.
set -euo pipefail

SERIAL="${1:-}"
ADB=(adb)
if [[ -n "$SERIAL" ]]; then
    ADB+=( -s "$SERIAL" )
else
    # Prefer the first physical USB device (non-emulator) when multiple devices are attached.
    SERIAL=$(adb devices | awk 'NR>1 && $2=="device" && $1 !~ /^emulator-/ {print $1; exit}')
    if [[ -z "$SERIAL" ]]; then
        echo "No connected physical Android device found." >&2
        exit 1
    fi
    ADB+=( -s "$SERIAL" )
fi

STAMP=$(date +%Y%m%d-%H%M%S)
ROOT="${DAYTILES_BACKUP_DIR:-$HOME/.local/share/daytiles-backups}/$SERIAL-$STAMP"
mkdir -p "$ROOT"

backed_up=0
for pkg in com.december172.daytiles com.december172.daytiles.debug; do
    if ! "${ADB[@]}" shell pm path "$pkg" >/dev/null 2>&1; then
        continue
    fi
    echo "Backing up $pkg from $SERIAL -> $ROOT/$pkg ..."
    mkdir -p "$ROOT/$pkg"

    apk_path=$("${ADB[@]}" shell pm path "$pkg" | head -n1 | sed 's/^package://;s/\r$//')
    if [[ -n "$apk_path" ]]; then
        "${ADB[@]}" pull "$apk_path" "$ROOT/$pkg/installed.apk" >/dev/null
    fi

    # Debuggable builds allow direct tar streaming via run-as (databases + WAL, stickers, shared_prefs).
    if "${ADB[@]}" exec-out run-as "$pkg" tar -cf - databases files shared_prefs >"$ROOT/$pkg/appdata.tar" 2>/dev/null && [[ -s "$ROOT/$pkg/appdata.tar" ]]; then
        echo "  Saved app data archive ($ROOT/$pkg/appdata.tar)"
    else
        rm -f "$ROOT/$pkg/appdata.tar"
        echo "  Note: $pkg is a non-debuggable release build; export a SQLite backup via Settings -> Export database backup before replacing signatures." >&2
    fi
    backed_up=$((backed_up + 1))
done

echo "Backup complete ($backed_up package(s)) at: $ROOT"
