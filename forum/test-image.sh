#!/bin/sh
# Build first: docker build -t bokfri-forum:test forum
# Then: forum/test-image.sh bokfri-forum:test
set -eu
image=${1:-bokfri-forum:test}
name="bokfri-forum-test-$$"
volume="$name-data"
work=$(mktemp -d)
cleanup() {
    docker rm -f "$name" >/dev/null 2>&1 || true
    docker volume rm "$volume" >/dev/null 2>&1 || true
    rm -rf "$work"
}
trap 'status=$?; if [ "$status" -ne 0 ]; then docker logs "$name" 2>/dev/null || true; fi; cleanup' EXIT
trap 'exit 1' HUP INT TERM
docker volume create "$volume" >/dev/null
# Public installation must fail closed, not expose the web installer.
if docker run --rm -v "$volume:/data" "$image" >"$work/uninstalled.log" 2>&1; then
    echo 'ERROR: uninstalled forum started' >&2
    exit 1
fi
grep -q 'Forum is not installed' "$work/uninstalled.log"
printf '%s\n' testadmin admin@example.com 'test-password-for-ci-only' 'test-password-for-ci-only' |
    docker run --rm -i -v "$volume:/data" \
        -e FLARUM_BASE_URL=https://forum.bokfri.viblo.se \
        "$image" php install-forum.php
# Exercise activation/migrations in the disposable forum only. Production
# activation and notification permissions/preferences remain administrator choices.
docker run --rm -v "$volume:/data" "$image" php flarum extension:enable fof-subscribed
# Installer must not overwrite an existing installation.
if docker run --rm -v "$volume:/data" "$image" php install-forum.php; then
    echo 'ERROR: installer accepted an existing installation' >&2
    exit 1
fi
docker run -d --name "$name" -p 127.0.0.1::80 -v "$volume:/data" "$image" >/dev/null
port=$(docker port "$name" 80/tcp | sed 's/.*://')
url="http://127.0.0.1:$port"
fetch() {
    curl --fail --silent --show-error \
        --header 'Host: forum.bokfri.viblo.se' --header 'X-Forwarded-Proto: https' "$@"
}
wait_for_http() {
    i=0
    until fetch "$url/" >"$work/home.html"; do
        i=$((i + 1))
        if [ "$i" -ge 30 ]; then docker logs "$name"; exit 1; fi
        sleep 2
    done
}
wait_for_http
grep -q 'Bokfri forum' "$work/home.html"
grep -q 'lang="sv"' "$work/home.html"
asset=$(grep -oE 'https://forum\.bokfri\.viblo\.se/assets/[^" ]+\.css[^" ]*' "$work/home.html" | head -1)
test -n "$asset"
fetch "$url${asset#https://forum.bokfri.viblo.se}" >"$work/asset.css"
test -s "$work/asset.css"
# Exercise the real admin logo-upload route: Flarum encodes PNG logos as WebP.
docker exec "$name" php -r '
if (!gd_info()["WebP Support"]) exit(1);
$i = imagecreatetruecolor(256, 96);
imagefill($i, 0, 0, imagecolorallocate($i, 22, 53, 59));
imagepng($i, "/tmp/test-logo.png");
'
docker cp "$name:/tmp/test-logo.png" "$work/logo.png"
fetch --header 'Content-Type: application/json' \
    --data '{"identification":"testadmin","password":"test-password-for-ci-only","lifetime":3600}' \
    "$url/api/token" >"$work/token.json"
token=$(docker exec -i "$name" php -r '
$j = json_decode(stream_get_contents(STDIN), true, 512, JSON_THROW_ON_ERROR);
if (empty($j["token"])) exit(1);
echo $j["token"];
' <"$work/token.json")
fetch --header "Authorization: Token $token" \
    --form "logo=@$work/logo.png;type=image/png" "$url/api/logo" >"$work/upload.json"
logo=$(docker exec "$name" php -r '
$d = new PDO("sqlite:/data/forum.sqlite");
$logo = $d->query("SELECT value FROM settings WHERE key = '\''logo_path'\''")->fetchColumn();
if (!$logo || pathinfo($logo, PATHINFO_EXTENSION) !== "webp") exit(1);
$info = getimagesize("/data/assets/" . $logo);
if ($info === false || $info[1] !== 90 || $info["mime"] !== "image/webp") exit(2);
echo $logo;
')
fetch "$url/assets/$logo" >"$work/logo.webp"
test -s "$work/logo.webp"
# Database/configuration must never be reachable through Apache.
for path in /config.php /forum.sqlite /storage/logs/flarum.log /vendor/autoload.php /install-forum.php /enable-first-post.php; do
    code=$(curl -s -o "$work/private" -w '%{http_code}' "$url$path")
    test "$code" = 404 || { echo "Unexpected status $code for $path" >&2; exit 1; }
done
docker exec "$name" php -r '
require "/opt/flarum/vendor/autoload.php";
if (Composer\InstalledVersions::getPrettyVersion("flarum/core") !== "v2.1.0") exit(4);
if (Composer\InstalledVersions::getPrettyVersion("flarum-lang/swedish") !== "2.0.4") exit(5);
if (Composer\InstalledVersions::getPrettyVersion("fof/subscribed") !== "2.x-dev") exit(6);
if (Composer\InstalledVersions::getReference("fof/subscribed") !== "cf7e7a3ec26423067e29dc1680a5e2b49e9b4cea") exit(7);
$c = require "/data/config.php";
if ($c["database"]["driver"] !== "sqlite" || $c["debug"]) exit(1);
$d = new PDO("sqlite:/data/forum.sqlite");
if ($d->query("SELECT COUNT(*) FROM users")->fetchColumn() != 1) exit(2);
if ($d->query("SELECT value FROM settings WHERE key = '\''default_locale'\''")->fetchColumn() !== "sv") exit(3);
$d->exec("INSERT INTO settings (key,value) VALUES ('\''smoke_persistence'\'','\''ok'\'')");
'
# A confirmed ordinary member needs one approval, not one per content type.
docker exec -i "$name" php <<'PHP'
<?php
require 'vendor/autoload.php';
if (Composer\InstalledVersions::getPrettyVersion('fof/first-post-approval') !== '2.1.1') exit(1);
$d = new PDO('sqlite:/data/forum.sqlite');
$d->prepare('INSERT INTO users (username,email,password,is_email_confirmed,joined_at) VALUES (?,?,?,1,CURRENT_TIMESTAMP)')
    ->execute(['newmember','member@example.com',password_hash('test-password-for-ci-only', PASSWORD_BCRYPT)]);
foreach (['bypassTagCounts','postWithoutThrottle'] as $permission) {
    $d->prepare('INSERT OR IGNORE INTO group_permission (group_id,permission,created_at) VALUES (3,?,CURRENT_TIMESTAMP)')->execute([$permission]);
}
PHP
member=$(fetch --header 'Content-Type: application/json' \
    --data '{"identification":"newmember","password":"test-password-for-ci-only"}' "$url/api/token" |
    docker exec -i "$name" php -r 'echo json_decode(stream_get_contents(STDIN), true, 512, JSON_THROW_ON_ERROR)["token"];')
test -n "$member"
start_topic() {
    fetch --header "Authorization: Token $member" --header 'Content-Type: application/json' \
        --data "{\"data\":{\"attributes\":{\"title\":\"$1\",\"content\":\"First post moderation test\"}}}" \
        "$url/api/discussions" >"$work/discussion.json"
}
start_topic 'Pending discussion'
post=$(docker exec "$name" php -r '
$d = new PDO("sqlite:/data/forum.sqlite");
echo $d->query("SELECT p.id FROM posts p JOIN flags f ON f.post_id=p.id JOIN discussions d ON d.id=p.discussion_id WHERE p.is_approved=0 AND d.is_approved=0 AND f.type=\x27approval\x27")->fetchColumn();')
test -n "$post"
fetch --request PATCH --header "Authorization: Token $token" --header 'Content-Type: application/json' \
    --data '{"data":{"attributes":{"isApproved":true}}}' "$url/api/posts/$post" >"$work/approved.json"
start_topic 'Published discussion'
docker exec "$name" php -r '
$d = new PDO("sqlite:/data/forum.sqlite");
if ($d->query("SELECT COUNT(*) FROM discussions WHERE is_approved=1")->fetchColumn() != 2) exit(1);
if ($d->query("SELECT value FROM settings WHERE key=\x27fof-first-post-approval.discussionCount\x27")->fetchColumn() !== "0") exit(2);
'
docker restart "$name" >/dev/null
# Docker may allocate a different ephemeral host port on restart.
port=$(docker port "$name" 80/tcp | sed 's/.*://')
url="http://127.0.0.1:$port"
wait_for_http
docker exec "$name" php -r '
$d = new PDO("sqlite:/data/forum.sqlite");
if ($d->query("SELECT value FROM settings WHERE key = '\''smoke_persistence'\''")->fetchColumn() !== "ok") exit(1);
if ($d->query("PRAGMA integrity_check")->fetchColumn() !== "ok") exit(2);
'
# Verify an offline snapshot can restore into a fresh volume/container.
docker stop "$name" >/dev/null
docker run --rm -v "$volume:/data" -v "$work:/backup" --entrypoint tar "$image" \
    -C /data -czf /backup/forum.tar.gz .
docker rm "$name" >/dev/null
docker volume rm "$volume" >/dev/null
docker volume create "$volume" >/dev/null
docker run --rm -v "$volume:/data" -v "$work:/backup" --entrypoint tar "$image" \
    -C /data -xzf /backup/forum.tar.gz
docker run -d --name "$name" -p "127.0.0.1:$port:80" -v "$volume:/data" "$image" >/dev/null
wait_for_http
docker exec "$name" php -r '
$d = new PDO("sqlite:/data/forum.sqlite");
if ($d->query("PRAGMA integrity_check")->fetchColumn() !== "ok") exit(1);
if ($d->query("SELECT value FROM settings WHERE key = '\''smoke_persistence'\''")->fetchColumn() !== "ok") exit(2);
'
echo 'PASS: official archive versions, closed installer, SQLite install, Swedish homepage, moderation, CSS, admin logo upload/WebP, private paths, restart, offline backup/restore'
