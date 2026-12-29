# Wholphin Mobile changelog

## 1.26.2
- In-app updates now work in the phone app: the profile picker and Settings check the latest GitHub release for `Wholphin-Mobile-debug.apk` and offer Download & Update with the Android install permission flow.
- The phone version code now grows with each app release tag, so Android accepts the update over the installed app.
- Liquid Glass controls on the phone: glass sliders, the playback seek bar, progress bars on cards and the home hero, the Look picker segmented control and the iOS-style glass toggle.
- Phone polish pass (player controls and immersive playback, Discover rows, tab strip, libraries sheet, Seerr series title) and small TV fixes: transcoding audio channel cap, end-time guard, playlist play all, collection and favorite TV seasons, music Play action, DOVIInvalid option, slideshow fill and descending letter position.

## 1.26.1
- Fixed account switching: the profile picker no longer signs straight back into the last profile when someone is already signed in.
- Auto-tested service addresses saved per profile (Seerr 5055 first, then Streamystats 3000, Stream server 8080, Jellysports 8101); manual choices stay.
- Liquid Glass is the default look for new and upgraded stores with no saved choice.
- The profile picker shows an update check with Check for updates, Download & Update, Allow app installs and an Open download page fallback.

## 1.26.0
- Seerr series pages show seasons and an episode list with compact stills and episode playback/request.
- Faster live sports loading and smoother multiview, matching the TV app.
- Automatic local setup: finds the Jellyfin and Seerr servers on the local network and signs in with the local account where possible, with a status line while searching.
- Settings export/import, end-of-video picks, radio lyrics and the other v1.25.3/v1.25.4 changes from the TV app.

## 1.25.3
- Own phone identity: "Wholphin Mobile" launcher label and a phone-badged version of the TV
  launcher icon.
- Touch works on the shared TV screens: cards, episode lists, settings rows and recent-search
  chips.
- Phone shell fits 360 dp portrait and landscape, respects system bars, and keeps a single back
  step per level.
- Play on TV and the remote are reachable from detail pages, the shell and the player.
- Emulator playback transcodes to H.264 instead of the broken software HEVC/H.264 decoders.
