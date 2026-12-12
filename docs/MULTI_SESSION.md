# Several Freebuff sessions on this project

This app is one codebase, one Gradle build and one working copy. Two sessions that edit the same
file will overwrite each other, and two sessions that build at the same time will fight over
`build/` (a lesson learned: a Gradle daemon holding a file in `wholphin-mpv-stub/build` makes the
next build fail with `Unable to delete directory`). Work in parts, not in parallel on one file.

## How to set it up

1. **One folder per session.** Give each session its own clone, next to the first one:

   ```bash
   cd ~/Documents
   git clone https://github.com/FrenchToast-i/BetterWholphin.git BetterWholphin-b
   ```

   Each clone has its own `build/` and its own Gradle daemon, so two sessions can build at once.
   Do not open the same folder in two sessions.

2. **One branch per session.** In a clone:

   ```bash
   git checkout -b focus/search   # a name for the part you own
   ```

   The session commits there and pushes that branch. The owner of `main` merges the branches.

3. **A `local.properties` per clone.** Copy it from the first clone (`sdk.dir=...`).

4. **Run the app from one clone only.** A TV emulator has one screen; two sessions installing APKs
   on it will replace each other's build.

## What to tell each session

Give each session a short brief. It must say which files it owns and which it must not open.
The map is in `app/src/main/java/com/github/damontecres/wholphin/ui/router/route.kt` and is checked
by `RouteTableTest`.

| Session | Owns | Must not touch |
|---|---|---|
| Music | `ui/detail/music/*` (page, deck, scaffold, lyrics, `WordHighlight`, `LyricScroller`) | home, search, top bar, theme |
| Home | `ui/main/HomePage.kt` | everything else |
| Search | `ui/search/*` | everything else |
| Stream | `services/StreamServerService.kt`, `services/StreamSourcePolicy.kt`, their tests | UI |
| Season | `ui/theme/Snowfall.kt`, `ui/theme/ChristmasLights.kt`, `ui/theme/ChristmasMode.kt` | pages that use them (ask the owner) |
| Top bar | `ui/nav/GlassTopBar.kt`, `ui/nav/FocusPaths.kt` | everything else |
| Stream | `services/StreamServerService.kt`, `services/StreamSourcePolicy.kt`, their tests | UI |

A brief for a session, in full:

> You work in `~/Documents/BetterWholphin-b` on branch `focus/music`. You own only the files under
> `app/src/main/java/com/github/damontecres/wholphin/ui/detail/music/`. Do not edit any other file;
> if a change needs one, report it instead. Build with
> `export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"; ./gradlew :app:assembleDefaultDebug`.
> Commit on your branch. Do not push to `main` and do not make tags. Report what you changed, what
> you checked, and what you could not see on a device.

## Rules that keep sessions apart

- One file has one owner. A session that needs a change in another owner's file reports it.
- Do not commit or tag `main` from a session branch. The owner of `main` merges and tags.
- Do not run `git add -A`: the work tree holds untracked folders (`movies/`, `.emu-test/`) that are
  not part of the app.
- Run builds one per clone. If a build fails with `Unable to delete directory`, run
  `./gradlew --stop`, then delete that module's `build/` folder and build again.
