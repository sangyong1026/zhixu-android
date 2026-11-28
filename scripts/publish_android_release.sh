#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
WEB_DEPLOY_DIR="/Users/sean/Documents/论文整理/个人学习网站/.deploy"
SSH_KEY="${ZHIXU_SSH_KEY:-$WEB_DEPLOY_DIR/id_ed25519}"
KNOWN_HOSTS="${ZHIXU_KNOWN_HOSTS:-$WEB_DEPLOY_DIR/known_hosts}"
REMOTE_HOST="${ZHIXU_REMOTE_HOST:-root@118.89.124.124}"
REMOTE_DIR="/var/lib/zhixu/android-releases"

NO_BUILD=0
NOTES=""
for arg in "$@"; do
  if [ "$arg" = "--no-build" ]; then
    NO_BUILD=1
  elif [ -z "$NOTES" ]; then
    NOTES="$arg"
  fi
done
if [ -z "$NOTES" ]; then
  NOTES="${ZHIXU_RELEASE_NOTES:-正式签名版本：支持登录后首页网页安装、App 内检查更新，包含 PDF 左右与上下连贯翻页、放大划词批注及讲稿同步。}"
fi

if [ ! -f "$SSH_KEY" ] || [ ! -f "$KNOWN_HOSTS" ]; then
  echo "Missing SSH deployment credentials under $WEB_DEPLOY_DIR" >&2
  exit 1
fi

cd "$ROOT_DIR"
if [ -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
fi

if [ "$NO_BUILD" -eq 0 ]; then
  ./gradlew assembleRelease --console=plain
fi

APK_PATH="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
if [ ! -f "$APK_PATH" ]; then
  echo "Release APK not found at $APK_PATH" >&2
  exit 1
fi

META_JSON="$(python3 - "$ROOT_DIR/app/build.gradle.kts" "$APK_PATH" "$NOTES" <<'PY'
import hashlib, json, re, sys
from datetime import datetime, timezone, timedelta
from pathlib import Path

gradle_text = Path(sys.argv[1]).read_text(encoding="utf-8")
vc_m = re.search(r"versionCode\s*=\s*(\d+)", gradle_text)
vn_m = re.search(r'versionName\s*=\s*"([^"]+)"', gradle_text)
if not vc_m or not vn_m:
    raise SystemExit("Cannot parse versionCode / versionName from app/build.gradle.kts")

vc = int(vc_m.group(1))
vn = vn_m.group(1)
apk_path = Path(sys.argv[2])
notes = sys.argv[3]

h = hashlib.sha256()
with apk_path.open("rb") as f:
    for chunk in iter(lambda: f.read(65536), b""):
        h.update(chunk)

safe_vn = re.sub(r"[^A-Za-z0-9._-]", "-", vn)
filename = f"zhixu-{safe_vn}-vc{vc}.apk"
published_at = datetime.now(timezone(timedelta(hours=8))).strftime("%Y-%m-%d %H:%M")

print(json.dumps({
    "versionCode": vc,
    "versionName": vn,
    "filename": filename,
    "sha256": h.hexdigest(),
    "sizeBytes": apk_path.stat().st_size,
    "notes": notes,
    "publishedAt": published_at,
}, ensure_ascii=False, indent=2))
PY
)"

FILENAME="$(python3 -c 'import json, sys; print(json.loads(sys.stdin.read())["filename"])' <<<"$META_JSON")"
TMP_META="$(mktemp)"
trap 'rm -f "$TMP_META"' EXIT
printf '%s\n' "$META_JSON" > "$TMP_META"

SSH_OPTS=(-i "$SSH_KEY" -o "UserKnownHostsFile=$KNOWN_HOSTS" -o StrictHostKeyChecking=yes -o IdentitiesOnly=yes -o ConnectTimeout=15)

ssh "${SSH_OPTS[@]}" "$REMOTE_HOST" "install -d -m 700 -o zhixu -g zhixu '$REMOTE_DIR'"
scp "${SSH_OPTS[@]}" "$APK_PATH" "$REMOTE_HOST:$REMOTE_DIR/${FILENAME}.part"
scp "${SSH_OPTS[@]}" "$TMP_META" "$REMOTE_HOST:$REMOTE_DIR/latest.json.part"
ssh "${SSH_OPTS[@]}" "$REMOTE_HOST" bash -s -- "$REMOTE_DIR" "$FILENAME" <<'REMOTE_SH'
set -euo pipefail
dir="$1"
fname="$2"
mv -f "$dir/${fname}.part" "$dir/$fname"
mv -f "$dir/latest.json.part" "$dir/latest.json"
python3 - "$dir/latest.json" "$dir/releases.json" <<'PY'
import json, sys
from pathlib import Path

latest_path = Path(sys.argv[1])
releases_path = Path(sys.argv[2])
latest = json.loads(latest_path.read_text(encoding="utf-8"))
entry = {
    "versionCode": int(latest.get("versionCode") or 0),
    "versionName": str(latest.get("versionName") or ""),
    "filename": str(latest.get("filename") or ""),
    "sizeBytes": int(latest.get("sizeBytes") or 0),
    "notes": str(latest.get("notes") or ""),
    "publishedAt": str(latest.get("publishedAt") or ""),
}
existing = []
if releases_path.is_file():
    try:
        loaded = json.loads(releases_path.read_text(encoding="utf-8"))
        if isinstance(loaded, list):
            existing = [x for x in loaded if isinstance(x, dict)]
    except Exception:
        existing = []
filtered = [x for x in existing if int(x.get("versionCode") or 0) != entry["versionCode"]]
updated = sorted([entry] + filtered, key=lambda x: (int(x.get("versionCode") or 0), str(x.get("publishedAt") or "")), reverse=True)[:20]
part = releases_path.with_name("releases.json.part")
part.write_text(json.dumps(updated, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
part.replace(releases_path)
PY
chown -R zhixu:zhixu "$dir"
chmod 700 "$dir"
chmod 640 "$dir/$fname" "$dir/latest.json" "$dir/releases.json"
ls -1t "$dir"/zhixu-*.apk 2>/dev/null | tail -n +4 | xargs -r rm -f
ls -lh "$dir"
REMOTE_SH

echo "Published $FILENAME successfully:"
printf '%s\n' "$META_JSON"
