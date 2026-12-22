<?php
// Run offline, after backup. Never reclassify members on ordinary restarts.
declare(strict_types=1);

if (PHP_SAPI !== 'cli' || !is_file(__DIR__.'/config.php')) {
    exit(1);
}
chdir(__DIR__);
$config = require 'config.php';
$db = $config['database'];
if ($db['driver'] !== 'sqlite' || !is_file($db['database']) || !empty($db['prefix'])) {
    throw new RuntimeException('Expected an installed, unprefixed SQLite forum.');
}
$pdo = new PDO('sqlite:'.$db['database']);
$enabled = json_decode($pdo->query("SELECT value FROM settings WHERE key='extensions_enabled'")->fetchColumn(), true, 512, JSON_THROW_ON_ERROR);
foreach (['flarum-flags', 'flarum-approval', 'fof-first-post-approval'] as $id) {
    if (!in_array($id, $enabled, true)) {
        passthru(escapeshellarg(PHP_BINARY).' flarum extension:enable '.escapeshellarg($id), $status);
        if ($status !== 0) {
            exit($status);
        }
    }
}
$pdo->beginTransaction();
$pdo->exec(<<<'SQL'
    INSERT INTO settings (key, value) VALUES
      ('fof-first-post-approval.postCount', '1'),
      ('fof-first-post-approval.discussionCount', '0')
    ON CONFLICT(key) DO UPDATE SET value=excluded.value
    SQL);
$count = $pdo->exec(<<<'SQL'
    UPDATE users SET first_post_approval_count=1
    WHERE first_post_approval_count=0 AND first_discussion_approval_count=0
      AND id IN (
        SELECT p.user_id FROM posts p JOIN discussions d ON d.id=p.discussion_id
        WHERE p.type='comment' AND p.is_approved=1 AND p.hidden_at IS NULL AND p.is_private=0
          AND d.is_approved=1 AND d.hidden_at IS NULL AND d.is_private=0
      )
    SQL);
$pdo->commit();
echo "Recognized $count existing contributors.\n";
passthru(escapeshellarg(PHP_BINARY).' flarum cache:clear', $status);
exit($status);
