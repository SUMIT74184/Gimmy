# Security

Report vulnerabilities through the repository's private vulnerability reporting feature once the owner enables it. Include the app version, Android version and reproduction details. Keep personal audio, filenames, content URIs and credentials out of public issues.

Gimmy uses scoped storage and read-only document grants. The optimized-copy provider is private, and external media controllers need Android trust or a Media3 notification connection. The service accepts new audio sources only from the app process's UID. Release signing secrets belong in the release environment.

Sign-in and sync use HTTPS only, and unencrypted traffic is blocked. The session is encrypted with an Android Keystore key and is left out of backups. The Supabase publishable key inside the app is public by design: row level security in `supabase/migrations` protects the data, so every new table needs its own policy. Never put the project's secret key in the app or the repository. The build stops if it finds one in `supabase.key`. Run `supabase/tests/access_test.sql` after changing the database.
