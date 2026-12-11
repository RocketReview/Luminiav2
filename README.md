# Luminia

A customizable offline music player for Android (Kotlin + Jetpack Compose).

- Plays music files already on your phone, with background playback and lock-screen controls
- Custom background: photo, animated GIF, or looping video (Settings tab)
- Playlists: "Add playlist" reads a Spotify playlist link's name + cover and creates an empty playlist
- It never downloads any songs

Code map (app/src/main/java/com/luminia/app):
- MainActivity.kt   starts the app
- Screens.kt        every screen and the look of the app
- Player.kt         finds songs on the phone + controls playback
- PlaybackService.kt  keeps music playing with the screen off
- Spotify.kt        reads a playlist's name/cover from a link
- Store.kt          saves playlists and settings

Open this folder in Android Studio to build it (see the install guide in chat).
