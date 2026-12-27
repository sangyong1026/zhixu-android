#!/bin/zsh
set -euo pipefail

export PATH="/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin"
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"

REPO_DIR="${REPO_DIR:-/Users/sean/zhixu_android}"
DEVICE_UDID="${DEVICE_UDID:-00008140-001038541AE1801C}"
RENEW_AFTER_DAYS="${RENEW_AFTER_DAYS:-5}"
STATE_DIR="${STATE_DIR:-$HOME/.local/state/zhixu-ios-renew}"
LOG_FILE="$STATE_DIR/launchd.log"
EPOCH_FILE="$STATE_DIR/last_success_epoch"
TIME_FILE="$STATE_DIR/last_success_time"
LOCK_DIR="$STATE_DIR/lock"
DERIVED_DATA="$REPO_DIR/iosApp/build/DerivedData"
APP_PATH="$DERIVED_DATA/Build/Products/Debug-iphoneos/ZhixuIOS.app"
MAX_LOG_BYTES=524288
RENEW_INTERVAL_SEC=$(( RENEW_AFTER_DAYS * 86400 ))

MODE="auto"
case "${1:-}" in
  "") MODE="auto" ;;
  --status) MODE="status" ;;
  --force) MODE="force" ;;
  --mark-now) MODE="mark-now" ;;
  -h|--help)
    cat <<'EOF'
Usage: renew_ios_dev_app.sh [--status | --force | --mark-now]
  (no args)   Auto-renew only if >= RENEW_AFTER_DAYS since last success and iPhone is online & unlocked.
  --status    Show last renewal time, next due time, and live iPhone online/lock status.
  --force     Bypass interval check and attempt renewal now (requires iPhone online & unlocked).
  --mark-now  Record current timestamp as last successful install time.
EOF
    exit 0
    ;;
  *)
    print -u2 "Unknown option: $1"
    exit 2
    ;;
esac

mkdir -p "$STATE_DIR"

# Trim log file if it exceeds 512 KB
if [[ -f "$LOG_FILE" ]]; then
  LOG_SIZE=$(stat -f '%z' "$LOG_FILE" 2>/dev/null || echo 0)
  if (( LOG_SIZE > MAX_LOG_BYTES )); then
    tail -n 300 "$LOG_FILE" > "$LOG_FILE.tmp" && mv "$LOG_FILE.tmp" "$LOG_FILE"
  fi
fi

log() {
  print "[$(date '+%Y-%m-%d %H:%M:%S')] $*"
}

record_success() {
  local now_epoch now_iso
  now_epoch=$(date +%s)
  now_iso=$(date '+%Y-%m-%d %H:%M:%S %z')
  print "$now_epoch" > "$EPOCH_FILE"
  print "$now_iso" > "$TIME_FILE"
}

notify_mac() {
  local title="$1"
  local message="$2"
  osascript -e "display notification \"${message//\"/\\\"}\" with title \"${title//\"/\\\"}\"" >/dev/null 2>&1 || true
}

read_last_epoch() {
  if [[ -f "$EPOCH_FILE" ]]; then
    local v
    v=$(tr -d '[:space:]' < "$EPOCH_FILE" 2>/dev/null || echo 0)
    if [[ "$v" == <-> ]]; then
      print "$v"
      return
    fi
  fi
  print 0
}

format_epoch() {
  local ep="$1"
  if (( ep <= 0 )); then
    print "never"
  else
    date -r "$ep" '+%Y-%m-%d %H:%M:%S %z'
  fi
}

if [[ "$MODE" == "mark-now" ]]; then
  record_success
  log "Marked last successful install at $(cat "$TIME_FILE")"
  exit 0
fi

TMP_LIST=$(mktemp /tmp/zhixu_devicectl_list.XXXXXX.json)
TMP_LOCK=$(mktemp /tmp/zhixu_devicectl_lock.XXXXXX.json)
LOCK_HELD=0

cleanup() {
  rm -f "$TMP_LIST" "$TMP_LOCK"
  if (( LOCK_HELD == 1 )); then
    rm -rf "$LOCK_DIR"
  fi
}
trap cleanup EXIT INT TERM

check_device_status() {
  # Returns:
  #   "ready"   if paired & reachable & unlocked
  #   "locked"  if reachable but passcode required / not unlocked
  #   "offline" if not found or unreachable
  if ! xcrun devicectl list devices --timeout 8 --json-output "$TMP_LIST" >/dev/null 2>&1; then
    print "offline"
    return
  fi

  local present
  present=$(/usr/bin/python3 - "$TMP_LIST" "$DEVICE_UDID" <<'PY'
import json, sys
path, target = sys.argv[1], sys.argv[2]
try:
    with open(path, 'r', encoding='utf-8') as f:
        data = json.load(f)
except Exception:
    print("no")
    sys.exit(0)
devices = data.get("result", {}).get("devices", []) or []
for d in devices:
    hw = d.get("hardwareProperties", {}) or {}
    props = d.get("properties", {}) or {}
    conn = d.get("connectionProperties", {}) or {}
    udid = hw.get("udid") or props.get("udid") or ""
    if udid == target:
        pairing = conn.get("pairingState") or props.get("pairingState") or ""
        print("yes" if pairing == "paired" else "unpaired")
        sys.exit(0)
print("no")
PY
)
  if [[ "$present" != "yes" ]]; then
    print "offline"
    return
  fi

  if ! xcrun devicectl device info lockState --timeout 10 --device "$DEVICE_UDID" --json-output "$TMP_LOCK" >/dev/null 2>&1; then
    print "offline"
    return
  fi

  /usr/bin/python3 - "$TMP_LOCK" <<'PY'
import json, sys
try:
    with open(sys.argv[1], 'r', encoding='utf-8') as f:
        data = json.load(f)
except Exception:
    print("offline")
    sys.exit(0)
if data.get("info", {}).get("outcome") != "success":
    print("offline")
    sys.exit(0)
res = data.get("result", {}) or {}
if res.get("passcodeRequired") is False and res.get("unlockedSinceBoot") is True:
    print("ready")
else:
    print("locked")
PY
}

NOW=$(date +%s)
LAST_EPOCH=$(read_last_epoch)
ELAPSED=$(( NOW - LAST_EPOCH ))
NEXT_DUE=$(( LAST_EPOCH + RENEW_INTERVAL_SEC ))

if [[ "$MODE" == "status" ]]; then
  DEV_STATE=$(check_device_status)
  print "State dir:         $STATE_DIR"
  print "Device UDID:       $DEVICE_UDID"
  print "Renew interval:    ${RENEW_AFTER_DAYS} days"
  print "Last success:      $(format_epoch "$LAST_EPOCH")"
  if (( LAST_EPOCH > 0 )); then
    DAYS=$(( ELAPSED / 86400 ))
    HOURS=$(( (ELAPSED % 86400) / 3600 ))
    print "Elapsed:           ${DAYS}d ${HOURS}h"
    print "Next due:          $(format_epoch "$NEXT_DUE")"
    if (( ELAPSED >= RENEW_INTERVAL_SEC )); then
      print "Renewal due now:   YES"
    else
      REMAIN=$(( RENEW_INTERVAL_SEC - ELAPSED ))
      print "Renewal due now:   NO (in $(( REMAIN / 86400 ))d $(( (REMAIN % 86400) / 3600 ))h)"
    fi
  else
    print "Renewal due now:   YES (no record yet)"
  fi
  print "Live device state: $DEV_STATE"
  exit 0
fi

# Silent skip inside the 5-day window
if [[ "$MODE" == "auto" ]] && (( LAST_EPOCH > 0 && ELAPSED < RENEW_INTERVAL_SEC )); then
  exit 0
fi

# Prevent overlapping runs via atomic lock directory (with dead-PID recovery)
if ! mkdir "$LOCK_DIR" 2>/dev/null; then
  if [[ -f "$LOCK_DIR/pid" ]]; then
    OLD_PID=$(tr -d '[:space:]' < "$LOCK_DIR/pid" 2>/dev/null || echo "")
    if [[ "$OLD_PID" == <-> ]] && ! kill -0 "$OLD_PID" 2>/dev/null; then
      rm -rf "$LOCK_DIR"
      mkdir "$LOCK_DIR" 2>/dev/null || exit 0
    else
      exit 0
    fi
  else
    exit 0
  fi
fi
print "$$" > "$LOCK_DIR/pid"
LOCK_HELD=1

DEV_STATE=$(check_device_status)
if [[ "$DEV_STATE" != "ready" ]]; then
  log "Renewal due (mode=$MODE), skipping: iPhone is $DEV_STATE"
  exit 0
fi

log "iPhone is online & unlocked; starting incremental re-sign and wireless install..."
if ! xcodebuild \
  -project "$REPO_DIR/iosApp/ZhixuIOS.xcodeproj" \
  -scheme ZhixuIOS \
  -configuration Debug \
  -destination "id=$DEVICE_UDID" \
  -derivedDataPath "$DERIVED_DATA" \
  -allowProvisioningUpdates \
  build; then
  log "ERROR: xcodebuild failed"
  notify_mac "知序 iOS 自动续签失败" "编译或重签失败，请查看 launchd.log"
  exit 1
fi

if ! xcrun devicectl device install app --device "$DEVICE_UDID" "$APP_PATH"; then
  log "ERROR: devicectl install failed"
  notify_mac "知序 iOS 自动续签失败" "无线安装失败，请保持手机解锁并在同一 Wi-Fi 下重试"
  exit 1
fi

record_success
log "SUCCESS: renewed & installed ZhixuIOS.app; next check due in ${RENEW_AFTER_DAYS} days ($(format_epoch $(( $(date +%s) + RENEW_INTERVAL_SEC ))))"
notify_mac "知序 iOS 已自动续签" "已完成 7 天描述文件刷新并覆盖安装，下次续签将在 ${RENEW_AFTER_DAYS} 天后检测。"
