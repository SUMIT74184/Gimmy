# Accounts and sync

Gimmy uses [Supabase](https://supabase.com) for sign-in and for keeping favourites, playlists and listening history on every phone. Without a project, the app builds and works as before, with everything on the device and no sign-in screen.

Music files are never uploaded.

## Set up your project

You need a Supabase account and a Google Cloud account. Both have free plans that are enough to start.

### 1. Create the database

1. Create a project at [supabase.com/dashboard](https://supabase.com/dashboard). Keep the database password somewhere safe. The app does not need it.
2. Open **SQL Editor**, paste all of [`migrations/20261231120000_gimmy.sql`](migrations/20261231120000_gimmy.sql) and run it once.
3. Open **Authentication → URL Configuration** and add this redirect URL: `com.gimmy.player://auth/*`

### 2. Connect the app

1. In the dashboard, open **Project Settings → API Keys** and copy the **publishable** key. It starts with `sb_publishable_`.
2. Copy the project URL, which looks like `https://your-project.supabase.co`.
3. Add both to `local.properties` in the project folder. Git ignores this file.

```properties
supabase.url=https://your-project.supabase.co
supabase.key=sb_publishable_your_key
```

The publishable key is made to be shipped in apps. The secret key is not: it opens every account. The build stops if you use it by mistake.

### 3. Turn on Google

1. In [Google Cloud](https://console.cloud.google.com), create a project and open **Google Auth Platform**. Fill in the app name and your email under **Branding**.
2. Under **Clients**, create a client of type **Web application**. The web type is correct, because Gimmy signs in through the browser.
3. Under **Authorized redirect URIs**, add `https://your-project.supabase.co/auth/v1/callback`, with your own project address.
4. In Supabase, open **Authentication → Sign In / Providers → Google**, turn it on, and paste the client ID and client secret. The secret stays there and never goes into the app.
5. Under **Audience** in Google Cloud, publish the app when friends start using it.

### 4. Set up email

Supabase's built-in email only reaches members of your Supabase team, and only a couple of messages an hour. Before friends sign up with an email address, do one of these:

- **Recommended:** connect an email service under **Authentication → Emails → SMTP Settings**. Confirmation and password reset emails then reach everyone.
- **For a quick trial:** turn off **Confirm email** under **Authentication → Sign In / Providers → Email**. Anyone can then sign up with an address that is not theirs, and password reset still does not reach them.

Google sign-in does not need this step.

### 5. Release builds

Add `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY` as repository variables on GitHub, under **Settings → Secrets and variables → Actions → Variables**. The signed release workflow uses them. The test workflow leaves them out, so its APK has no sign-in.

## What is stored

| Table | Contents |
| --- | --- |
| `users` | Email and name. Passwords are kept, hashed, by Supabase Auth and are not in this table. |
| `artists`, `albums`, `songs` | Titles, artist, album, genre, length and file size of songs that are favourites, in a playlist or have been played. The rest of the library is not sent. |
| `playlists`, `playlist_songs` | Playlists and the songs in them |
| `favorites` | Favourite songs |
| `listening_history` | Number of plays and last played time for each song on each device |
| `devices` | Phone model, Android version, app version and last sync time |

`songs.storage_path` is there for a future upload feature. The app leaves it empty.

Row level security limits every account to its own rows, and visitors who are not signed in can read nothing. Deleting an account in the app removes all of its rows and its sign-in.

## Test the database

[`tests/access_test.sql`](tests/access_test.sql) checks sync and that accounts cannot reach each other. It undoes everything it does, so it is safe to run in a real project.

```shell
psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f supabase/tests/access_test.sql
```

## Free plan limits

Supabase pauses a free project after about a week with little activity. People who are signed in can still play music and edit playlists, and the changes sync after you restore the project from the dashboard. New sign-ins fail until then.
