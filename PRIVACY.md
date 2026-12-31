# Privacy

Gimmy uses Android's music permission for device discovery. You can import from the file picker without granting device-wide music access. Import retains read grants and catalogues metadata. A document provider can expose cloud files and controls whether those files can be read offline.

The app stores playlists, favourites, play counts, recent tracks, playback position, appearance, storage preferences and compression records on the device. It includes no tracking or analytics. Media controls expose playback information to Android and its authorized media controllers.

## Your account

Builds that are connected to a Supabase project ask you to sign in, and use the Internet for that and for keeping your library on every phone. These details are sent to that project, which the person who distributes the app controls:

- your email address and name. Passwords go to Supabase Auth, which stores them hashed. With Google sign-in, Gimmy receives your email address, name and profile details from Google and never sees your Google password.
- your favourites, playlists, play counts and last played times.
- the title, artist, album, genre, length and file size of songs that are favourites, in a playlist or have been played. Other songs in your library are not sent.
- your phone's model, Android version and app version, and when it last synced.

Your music files, profile photo, folders and file locations stay on the phone. The connection is encrypted, and database rules limit each account to its own data. The project's owner can still see what is stored in it.

Signing out removes your favourites, playlists and history from the phone and keeps them in your account. Manage account can clear your listening history on all your phones, or delete your account with everything stored in it.

Builds without a project have no sign-in and never use the Internet for this. The name and photo on the Account screen then stay on the phone. Gimmy copies a smaller version of the photo you choose and does not ask for access to your other pictures.

## Files on your phone

Optimized copies and their artwork are kept in app-private storage and count against the app's configured quota. You can remove copies through the Storage screen. Clearing app data or uninstalling deletes the app's local records and copies. Source files remain with their original provider.
