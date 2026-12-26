# Agent notes

## What this app is for

**This app is for, at least for the time being, almost exclusively watching films and series the
household already owns on Jellyfin, and watching live sport. Anything past that is excessive.**
Discovery rails, requests, social features and new surfaces can be nice, and they may stay, but
they are backburner work: they must never take space, focus or development effort away from
playing the library and the tuner. A new feature that does not make "press play on something I
already have" or "find the game that is on" faster or calmer is not a priority for this UI.

Concretely, when weighing a layout: the watch rows and the sports board outrank every discovery
shelf, the library grid outranks the request queue, and a setting the household changes outranks
a setting it never opens.

## Build environment

- A full JDK is required (21 works). With a JRE-only install Gradle fails with
  `No Java compiler found` while compiling the version catalog, which does not mention Java.
- `compileSdk`/`targetSdk` are 37: install `platforms;android-37.0` (the 37 platform is published
  with a minor version, so plain `android-37` does not exist) plus `build-tools;37.0.0`.
  Building against 36 fails in `DebugPage.kt` (`HDR_TYPE_HLG_PLUS`) and `SwitchServerViewModel.kt`
  (`CINNAMON_BUN`, `ACCESS_LOCAL_NETWORK`).
- `local.properties` needs `sdk.dir=...`. Version name/code come from `git describe`/tags, so a
  shallow clone reports a suffix like `1.0.9-31-g38bd690`.
- Useful commands: `./gradlew :app:assembleDefaultDebug`,
  `:app:testDefaultDebugUnitTest` (Robolectric/MockK suite), and
  `:app:dependencies --configuration defaultDebugRuntimeClasspath`.
  There is **no** spotless/ktlint Gradle task even though DEVELOPMENT.md mentions it.
- TV emulator: `system-images;android-34;android-tv;x86` with device `tv_1080p`. That image is
  32-bit x86 + armeabi-v7a, so install the *universal* debug APK; the ABI splits only cover
  arm64-v8a, armeabi-v7a and x86_64.

## Emulator testing

- Do not treat builds and unit tests as proof for UI work. Before reporting a UI change done or
  cutting a release, run the changed screens on the TV emulator, look at screenshots, and record
  what was checked in `docs/REQUESTS.md` and the release notes.
- Emulator: AVD `wholphin_tv` (1920×1080, density 320). Launch headless:
  `"$LOCALAPPDATA/Android/Sdk/emulator/emulator.exe" -avd wholphin_tv -no-window -no-audio -no-boot-anim -gpu host -no-snapshot-load -no-snapshot-save`.
  Install the *universal* debug APK from `app/build/outputs/apk/default/debug/` (32-bit x86 image).
- The emulator has no LAN route; the app's saved links use `adb reverse` plus host relays (run from
  the repo root and leave running):
  - Jellyfin (`http://127.0.0.1:18096` on the device): `python .emu-test/hostrelay.py`
    (18096 → 192.168.1.88:8096) and `adb reverse tcp:18096 tcp:18096`.
  - Seerr (`http://127.0.0.1:15055/`): `python .emu-test/tunnel.py 15055 192.168.1.88 5055` and
    `adb reverse tcp:15055 tcp:15055`.
  - Personal stream server (`http://127.0.0.1:18080` on the device): `python .emu-test/tunnel.py 18080 192.168.1.88 8080`
    and `adb reverse tcp:18080 tcp:18080`. The household URL is `http://192.168.1.88:8080`
    (Jellyfin Companion); the emulator's saved stream URL is the relay `http://127.0.0.1:18080`.
- Keys and accounts: `LOCAL-CREDENTIALS.md` (ignored) exists in the working folder since
  23 December 2026 and holds the household TMDB v3 key and v4 read token, Seerr server and Admin
  account, Jellyfin server/profile names and the relay table. The emulator has the `Main` Jellyfin
  profile on `sullivan-server`, the Seerr server/login, the TMDB v3 key saved for profile `Main`
  (Settings → Discovery → TMDB API key; stored in `AccountPreferences.tmdbApiKey`) and the three
  relay URLs saved. Never echo, log or commit a key. Adding or changing the key: enter it in
  Settings → Discovery on the emulator; no rebuild is needed.
- Helpers: `python .emu-test/shot.py <name> [delay]` saves `.emu-test/<name>.png` and a 1200px
  `<name>s.jpg`; `adb shell input keyevent KEYCODE_DPAD_*` drives the D-pad; read saved device prefs
  with `adb exec-out run-as com.github.damontecres.wholphin.debug cat files/datastore/app_preferences.pb`
  and inspect them with `.emu-test/inspect_prefs.py` (the TMDB key field is masked; do not paste
  raw output that contains account data).
- Second slim emulator `wholphin_tv_b` for a parallel UI check without touching `wholphin_tv`
  or its lock. Create it once (same Android TV 34 x86 image, 1920x1080 density 320, but 1536 MB
  RAM and 2 cores):
  `export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"; echo no | "$LOCALAPPDATA/Android/Sdk/cmdline-tools/latest/bin/avdmanager.bat" create avd -n wholphin_tv_b -k "system-images;android-34;android-tv;x86" -d tv_1080p --force`,
  then set `hw.ramSize=1536` and `hw.cpu.ncore=2` in
  `~/.android/avd/wholphin_tv_b.avd/config.ini`.
  Launch it on its own ports (console 5556, adb serial `emulator-5556`):
  `"$LOCALAPPDATA/Android/Sdk/emulator/emulator.exe" -avd wholphin_tv_b -no-window -no-audio -no-boot-anim -no-snapshot -memory 1536 -cores 2 -gpu swiftshader_indirect -port 5556`.
  Use lock `.emu-test/emulator-lock-b`, never `emulator-lock`. Point your serial at the shared
  relays with `adb -s emulator-5556 reverse tcp:<port> tcp:<port>` for 18096, 15055, 18080 and
  8101; the four host relay processes are shared and only need one set running.
  On a fresh `wholphin_tv_b`, add server `http://127.0.0.1:18096`, pick profile `Main` (approve
  its Quick Connect code with the Jellyfin Admin login through `/QuickConnect/Authorize`, using
  the local credentials file without echoing secrets). New installs already default to Liquid
  Glass; choose the Christmas theme in Look & Feel if it is not already selected. The slim AVD
  fits beside the main one on a 14 GB / 12-core machine (about 0.4-2.5 GB host memory free), but
  software GPU rendering is slow and screenshot capture takes about a second. Stop only your own
  emulator (`adb -s emulator-5556 emu kill`) and remove `.emu-test/emulator-lock-b`; leave the
  shared relays running only while the main chat is still using them.
- Phone emulator `wholphin_phone` for the `:mobile` app (separate from the TV AVDs). Create it
  once from the newest installed phone image (Android 17, API 37, `google_apis_playstore_ps16k`
  x86_64), 720×1280 at 320 dpi, 1536 MB RAM, 2 cores, 4 GB data:
  `export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"; echo no | "$LOCALAPPDATA/Android/Sdk/cmdline-tools/latest/bin/avdmanager.bat" create avd -n wholphin_phone -k "system-images;android-37.0;google_apis_playstore_ps16k;x86_64" -d medium_phone --force`,
  then set `hw.ramSize=1536M`, `hw.cpu.ncore=2`, `hw.lcd.width=720`, `hw.lcd.height=1280`,
  `hw.lcd.density=320`, `hw.keyboard=yes`, `disk.dataPartition.size=4G` in
  `~/.android/avd/wholphin_phone.avd/config.ini`.
  Start it headless on port 5560 (serial `emulator-5560`) with:
  `"$LOCALAPPDATA/Android/Sdk/emulator/emulator.exe" -avd wholphin_phone -no-window -no-audio -no-boot-anim -no-snapshot -memory 1536 -cores 2 -gpu host -port 5560`.
  Use lock `.emu-test/emulator-lock-phone` and stop only this emulator
  (`adb -s emulator-5560 emu kill`); remove the lock afterwards. The phone APK is
  `mobile/build/outputs/apk/debug/mobile-debug.apk`, package
  `com.github.damontecres.wholphin.mobile.debug`, launcher
  `com.github.damontecres.wholphin.MainActivity`.
  Give the emulator the Jellyfin host relay with
  `adb -s emulator-5560 reverse tcp:18096 tcp:18096` (use server `http://127.0.0.1:18096`, or
  `http://10.0.2.2:18096` directly since the relay listens on 0.0.0.0) and grant local-network
  access with `adb -s emulator-5560 shell pm grant com.github.damontecres.wholphin.mobile.debug android.permission.ACCESS_LOCAL_NETWORK`.
  Disable the soft keyboard with `adb -s emulator-5560 shell settings put secure show_ime_with_hard_keyboard 0`
  when driving the UI with `adb shell input text/keyevent`; screenshots are 720×1280 (resize a
  copy before viewing). The phone app shares the TV app's source and data layer, so the TV app's
  debug data (`databases/wholphin*`, `files/datastore/*`, `shared_prefs/<pkg>_server.xml` renamed
  to the mobile package) can be copied into it to sign in without a password.
- `.emu-test/` and `movies/` are local-only and excluded through `.git/info/exclude`. `.emu-test/`
  holds helper scripts that may contain household credentials (`seerr_request.py`) and database
  copies. Never stage, commit, screenshot or paste them, and do not run `git add -A` in this repo.

## Liquid Glass mode

- **The full design-language manifest is [`docs/liquid-glass.md`](docs/liquid-glass.md).** Read it
  before adding or changing any glass surface, component, motion, backdrop effect, or
  performance behaviour; it is the primary reference for future agents. The bullets below are the
  condensed operating notes.
- Preference is `InterfacePreferences.liquid_glass` (proto field 16), surfaced as
  `AppPreference.LiquidGlass` in the Interface group and read anywhere via `LocalLiquidGlass`.
  New installs default to glass (`AppPreference.LiquidGlass.defaultValue = true`, and
  `AppPreferencesSerializer.defaultValue` copies it); existing installs keep their saved value.
- Toggles go through `GlassToggle` (`ui/components/GlassToggle.kt`): LiquidKit's iOS-style
  `LiquidToggle` (`io.github.androidpoet:liquidkit:0.1.0`) in glass mode and the tv-material
  `Switch` in classic/Expressive. Do not call `Switch` directly in a new preference row, and keep
  the toggle unfocusable (`canFocus = false`) so the enclosing row stays the D-pad target.
- The material library is KMPLiquidGlass, published as `io.github.kashif-mehmood-km:backdrop`
  (`0.0.1-alpha02`); there is no `kmpliquidglass` artifact. It ships Modifier extensions
  (`drawBackdrop`, `layerBackdrop`, `rememberLayerBackdrop`), not a composable wrapper.
  `lens()` rejects a zero or negative `refractionAmount` (it returns early, silently drawing no
  bend): pass a **positive** magnitude — the library negates it for the shader itself. The old
  negative tokens meant `glassSurface` panes had blur and a rim but no refraction at all.
- The top bar samples the **page content**, not just the art layer: `GlassTopBarScaffold` records
  `DestinationContent` into its own `rememberLayerBackdrop()` and provides
  `rememberCombinedBackdrop(artLayer, pageLayer)` to `GlassTopBar` only (the bar is outside the
  recorded node, so nothing samples itself). Without the page in the layer the capsules sit over
  a smooth gradient and the lens has nothing to enlarge. ArchiveTune's nav bar does the same.
- `ApplicationContent` wraps the whole background stack (artwork + palette wash) in
  `Modifier.layerBackdrop` and provides `LocalGlassBackdrop`; `Modifier.glassSurface` samples it.
  Content rendered outside that provider (dialogs, screensaver) gets the tint fallback.
- One material everywhere: `glassSurface` panes and `liquidGlassMaterial` chrome share the same
  chain — `vibrancy()` → `blur` → `lens` (`refractionAmount` is **positive**; the library
  negates it for the shader, so the pane samples inward and the art reads magnified; every lens
  runs with `depthEffect = true` and `chromaticAberration = true`, which adds the prism fringe
  like the reference video) — decorated by the same `rememberSukisuSpecularHighlight` rim
  (`SPECULAR_ALPHA` 0.75; focus may swap in `GlassTokens.focusHighlight`) and the library's
  `Shadow` (lift). No `colorControls` grade, no luminance-adaptive blur, no gloss ramp, no
  inner shade. `liquidGlassMaterial` must end with `then(material)`: the adapter only appends
  the optics, and returning `material` alone drops the caller's `size`/`weight`/`height`
  modifiers (this stretched the profile capsule across the whole bar once).
- Do **not** hand-paint a bevel, specular line, gradient outline, gloss ramp or focus glint into
  glass: the whole point of glass mode is that every surface is the same material under the same
  lighting model. The old `gloss` diagonal white ramp in `drawGlassFill` and the `glassInteractive`
  radial glint/white washes were removed as artificial mask shine; `glassInteractive` now only
  springs the scale and paints the dark press inner shade. Light comes from the specular rim.
- The glass is clear on purpose: `panelBlur` 2dp for the whole app (matching the 2dp blur in
  `liquidGlassMaterial`), frost 2% white in panes, and the chrome tint is `surfaceContainer` at
  24%. A heavier blur hides the refraction; the lens carries the material. Panels use
  `refractionHeight` 28dp / `refractionAmount` 60dp. Chrome (`liquidGlassMaterial`):
  NavigationBar lens uses `barLensHeight` 20dp (clamped to half the short side) and amount
  `BAR_LENS_AMOUNT` 0.48 × short side, so the top bar visibly magnifies; SelectionLens always
  has a base lens (`selectionLensHeight` 14dp / `selectionLensAmount` 20dp) that deepens with
  press progress. `glassSurface`/`GlassPanel` no longer take `blur`, `refraction`,
  `refractionHeight`, `refractionAmount`, `chromaticAberration`, `depthEffect` or `enter`:
  nobody overrode them and they only let panes drift apart. The unused ArchiveTune roles
  (`Surface`, `Card`, `ActionMenu`), wrappers and the pointer spotlight are removed.
- Shape: the bar is a **rounded square**, not a pill (`GlassTokens.barCorner` 16dp,
  `barShape`), and pills/chips inside it use the tighter `barItemCorner` 12dp (`barItemShape`).
  A full pill turns a 50dp capsule into a lens cap whose two half-round ends meet in the middle;
  the rounded square gives the lens flat faces and corners. `Modifier.glassCapsule()` defaults
  to `barShape`, `glassSelectionLens()` to `barItemShape`; the top bar, sub-tab strip, search
  field, search icon capsules, recent-search chips, alphabet rail and glass buttons (`Button`'s
  glass default, `glassProminent`, `glassInteractive` overrides; 32dp icon buttons clamp to a
  circle because 16dp is their half) all share them. A new capsule must not repeat the token
  block or invent its own radius.
- The resting rim is SukiSU's specular highlight (`rememberSukisuSpecularHighlight`, white 32%
  with `BlendMode.Plus`, 1.5dp wide, `SPECULAR_ALPHA` 0.75, tokens `rimWidth`/`rimAlpha`) on
  both `glassSurface` and `liquidGlassMaterial`. `GlassTokens.focusHighlight` is the hotter
  library `Highlight` used only for focused inputs/chips.
- The alphabet rail is **two columns**, split A–M / N–Z. One column of 27 cells at a legible
  12sp is 444dp, taller than a television's grid area, so it used to end at T and scroll — which
  reads as a clipping fault rather than as a control. Two columns of 14 × 18dp fit with air to
  spare, every letter is always on screen, and the rail needs no scroll state at all. Each
  column is measured explicitly (`(railWidth - 8dp) / 2`): `fillMaxWidth` inside a Column takes
  the *row's* whole constraint, so two such columns each claimed the full rail and the second
  hung off the right edge of the television. The rail still measures its height
  (`BoxWithConstraints`) and shrinks the cells on a short window instead of running off the
  bottom.
- `InnerShadow`'s offset is **negative**: the library clears the shape shifted by the offset and
  keeps the remainder, so `DpOffset(0, -2dp)` leaves the dark band at the bottom inside edge
  (the thickness of the slab where the light does not reach). It is used only for the selection
  lens's press shade in `TabRow`; panes and capsules carry no inner shade.
- A text shadow must not be added to glass labels; the material supplies the contrast. Text
  shadows were the "Windows Vista" look the user rejected.
- `androidx.tv.material3.Surface` does **not** centre its slot: content is measured at natural
  size and pinned top-left. Every fixed-size pill/icon/button must put its content in a
  `Box(Modifier.fillMaxSize()/fillMaxHeight(), contentAlignment = Center)` — this was the
  long-standing "labels and icons look offset" bug in the bar and hero buttons.
- Do not append a custom `effect(RenderEffect.createRuntimeShaderEffect(...))` with its own
  `padding` to the backdrop chain: it crashes with `IllegalStateException: LayoutNode should be
  attached to an owner` during measure. Use the library's `lens` for magnification.
- Real blur needs API 31+ (`GlassTokens.canBlur`); AGSL refraction and the lit rim need
  API 33+, and the backdrop library skips `lens()`/highlight by itself below that. Below API 31
  the same modifier degrades to a translucent, shape-clipped pane instead of a clear window;
  on API 31–32 `vibrancy`/`lens` are silent no-ops, so panes still draw, just plainer.
- `GlassTokens.heroTint` (30% black) is the one content pane that is not clear, because the hero
  carries the title *logo* as well as copy: a logo is drawn in its own colours, so over artwork
  of the same hue (a Halloween special is orange on orange) clear glass makes it vanish. It stays
  below `copyTintOnLight`, so pale art still smokes harder through the copy rule. The hero's
  metadata line is `QuickDetails(oneLine = true)`: as a Row of separate texts each measured to
  its own width, "… · Ends at 11:20" ran under the pane's rounded corner and lost its minutes.
  Logo boxes are larger than they look like they need to be (44dp here) because a logo image
  carries its own transparent margin, and a three-line logo's first line thins out below that.
- `MaterialTheme.colorScheme.onSurface`/`onBackground` are dark inks in the glass scheme. Any
  page-level copy drawn straight onto the artwork (empty grids, placeholders) has to switch to
  white in glass mode, or it reads as a rendering fault — see the empty state in `CardGrid`.
- Type lives in `GlassType` (`ui/theme/Type.kt`) and spacing in `GlassTokens`. Material's default
  scale is sized for a phone; glass mode steps roles up and tightens tracking, and its numbers are
  all relative to a 960×540dp television, so a 4dp change is visible from the sofa.
- `OverviewText`'s default `textBoxHeight` is `maxLines * 20dp`, the classic line height. Glass
  type is taller, so a glass header must pass `Dp.Unspecified` (as the detail and episode headers
  do) or the last line is clipped. It also collapses paragraph breaks before drawing the preview:
  Jellyfin descriptions often contain blank lines, those count against `maxLines`, and Compose
  then paints the ellipsis alone on a line of its own.
- `WatchedIcon` fills its disc from the glass theme's white `border` and ticks it white in every
  classic theme; on glass that drew a white tick on a white dot, so a watched poster grew a blank
  badge. The glass branch is a white disc with a **black** tick and the existing hairline ring —
  the same white-fill/dark-glyph signal as a focused bar pill.
- Media cards use `glassCardShape/Border/Glow/Scale` rather than sampling the backdrop: one blur
  pass per card is too expensive on TV hardware.
- Motion lives in `ui/theme/GlassMotion.kt`: `GlassSprings` (press/scale/enter/slide/glide/
  settle springs, damping 0.6–1, stiffness 250–1000; the under-damped family follows
  Kyant0/AndroidLiquidGlass, Apache-2.0) drives `glassEnter`, `glassInteractive` (scale spring +
  press inner shade), `glassAnimateItem` (lazy `animateItem`: fade in on `GlassTiming.ItemFadeIn`,
  `GlassSprings.Slide` placement, fade out on `GlassTiming.ItemFadeOut`) and the page/tab
  transitions. `GlassTiming` holds the tween lengths that sit beside the springs. The nav and tab
  code must use `GlassSprings.Glide`/`GlassSprings.Settle`, not new inline `spring(...)` calls:
  one set of physics owns every glass move. `glassInteractive` is the only scale a glass control
  gets: `glassCardScale()` returns 1f in glass mode and `glassCardMotion(interactionSource,
  radius, focusScale, pressScale)` supplies the spring instead, so a card is never scaled twice
  and the `ClickableSurfaceDefaults.scale` passed beside it must be neutral. Every glass card
  (GridCard, BannerCard, ViewMoreCard, PersonCard, GenreCard, StudioCard, SeasonCard, ChapterCard,
  DiscoverItemCard, TmdbPosterCard and the live/sports/DVR/multi-view card callsites) and
  `GlassActionButton` use `glassCardMotion`/`glassInteractive`. A glass card's inner content clip
  must match `glassCardShape()` (16dp): a circle portrait or 8dp tile inside a 16dp card leaves
  transparent corners under the focused rim. Reduced motion (`LocalReduceMotion`) turns all of it
  off, and is honoured in every look: the pause indicator, skip-segment pulse, screensaver zoom,
  voice-search pulse, focused-label marquee, snow and lights all hold still when the device asks
  for it (stock finite transitions still follow the system animator scale).
- Navigation motion: `ApplicationContent`'s `NavDisplay` uses `transitionSpec`/`popTransitionSpec`
  to swap the stock 700ms crossfade in glass mode for a 240ms fade + 1/26-width glide on
  `GlassSprings.Glide` + 0.985→1 settle on `GlassSprings.Settle` (the fade-and-scale container
  pattern of skydoves/compose-animations, Apache-2.0); `TabbedPage`'s `AnimatedContent` does the
  same fade + 0.985 settle for sub-tabs. Classic and Expressive keep
  `defaultTransitionSpec`/`defaultPopTransitionSpec` and their own specs; in glass mode reduced
  motion uses `EnterTransition.None` togetherWith `ExitTransition.None` (classic/expressive
  reduced motion is left to the system animator scale, as before).
- The glass home lead is a clear `GlassPanel` (`scrim = 1f`, 62% width, 196dp — the detail pane's
  recipe, not a painted banner): the full-bleed art shows through the lens behind the kicker,
  title (32sp, 2 lines), meta, progress rule and `GlassActionButton` pair (40dp).
  `GlassHomeLeadPane` and `GlassWaitingLeadPane` share `GlassLeadPaneFrame`, and
  `HomeLeadSkeleton` draws a matching pane. Small New posters are wordless in glass mode (the
  featured card keeps its caption). Live dots pulse only where there is one of them per page —
  the ON NOW heading and a live lead; the per-card LIVE badges stay static
  dots, because six pulsing badges in a row is noise. Home shelves enter and reorder through
  `homeItemMotion()` (`glassAnimateItem`; Expressive keeps its own `animateItem` springs, classic
  and reduced motion stay still). The home initial-focus effect resets `listState` to item 0
  unconditionally (before the focus retries and again after a successful focus), because a page
  restored after a round trip can keep an old scroll offset that tucked the pane's headline under
  the floating bar.
- Glass mode keeps the top bar on `Destination.Settings`, which is `fullScreen` in the classic UI.
- `onDrawSurface` **does not composite above a layer backdrop** in `0.0.1-alpha02`: panes kept
  their rim, lens and blur while every tint, frost and scrim given to that callback silently went
  missing. `glassSurface` therefore paints its fill in `drawWithContent` (fill, then frost, then
  the copy scrim, then `drawContent()`), which is why pane tints actually work. That block paints
  *under* the children, so it must never move after `drawContent()` — anything drawn after it
  dims every label in the pane.
- A pane is only ever a tint, a frost and a copy scrim. Edges and light are decoration and
  belong to the shared specular rim (`rememberSukisuSpecularHighlight`) and the library's
  `Shadow`, plus the hotter `focusHighlight` on focused inputs/chips — not to hand-painted draw
  calls. The face paint is drawn by one `DrawScope.drawGlassFill`, shared by the sampled path
  and the no-backdrop fallback, so the fallback is the same substance without a blur — clipped
  to the pane's shape, because a rectangular fill behind a 30dp corner gives it away.
- Copy panes adapt to the artwork through `LocalBackdropLuminance` (a 0–1 mean published by
  `BackdropService` via `LocalBackdropLight`'s provider). A clear pane over a white frame is a
  white pane, and white labels on it cannot be read from a sofa. The smoke is a **ramp**, not a
  threshold: `GlassTokens.copySmoke(luminance)` goes from nothing at 0.30 to
  `copyTintOnLight` (52% black) at 0.72. The old boolean jumped from clear to 52% at 0.55, which
  left every busy mid-tone television still in the legibility gap the material exists to close.
  Panes opt in by passing `scrim > 0`, and a pane already tinted harder than the ramp (a dialog)
  keeps its own tint rather than being thinned. The luminance is measured whenever glass mode is
  on, even if the dynamic colour wash is disabled, because the smoke depends on the artwork
  rather than on the palette.
- Copy that is not inside a pane still has to be legible. A grid's "nothing here" line used to be
  white type straight on the artwork; over a pale cartoon frame it vanished, which reads as a page
  that failed to draw rather than one that is deliberately empty. `EmptyGridMessage` in `CardGrid`
  is a `glassSurface(scrim = 1f)` card, so the same copy-smoke ramp that protects detail sheets
  protects it: clear over dark art, smoked over light, always with an edge. `LoadingRowPlaceholder`
  takes the equivalent branch in ink (white title, 66% white message), because a row that is still
  loading is exactly the moment a dark-on-dark placeholder is unreadable.
- The library header's controls are all one material: `SortByButton`, the filter disc and the
  view-options disc render through `Button(glassFilled = true)` (`TextButton` forwards the flag),
  the smoked capsule that floats on artwork. Two of the three were left on the classic opaque
  `surfaceVariant` chip and the row read as two greys and a glass disc three across.
- Every control whose focus fill is `colorScheme.border` becomes a **white** disc on glass, so
  its glyph must flip to black on focus. The playback transport, the music-player transport and
  the watched badge all drew white-on-white and read as empty circles; they now share the bar's
  white-fill/dark-glyph signal. `PlaybackButton`/`PlaybackFaButton` track focus locally for this
  (they take an optional `interactionSource`, but the focused color is what has to change).
- Detail headers pass `oneLine = true` to `QuickDetails` in glass mode: the pane is 60% of the
  page, so the Row variant measures its last piece past the rounded corner and clips it —
  an unplayed movie's "Ends at 3:44 PM" was rendering as a lone `•` at the end of the line. The
  one-line form ellipsizes the sentence instead.
- Chrome does not use the pane smoke ramp: `glassCapsule` delegates to ArchiveTune's
  `liquidGlassMaterial` (NavigationBar role), whose tint is the theme's `surfaceContainer` at
  24% over a `surfaceContainerHigh` base and whose lens, blur, dispersion and specular rim are
  the shared tokens. Panes and chrome therefore share the optics; only the role tint differs,
  because a pane is clear over artwork while the bar has to hold white labels over the
  brightest band.
- Dialogs must pass `backdrop = null` (`glassDialogSurface` does). A `Dialog` is its own window,
  so it inherits `LocalGlassBackdrop` but cannot sample the shell's layer: the library draws
  nothing and the pane comes out as a pale milky wash over the whole screen. The fallback tint is
  the correct material there, and the OS blurs the app behind the window anyway. The player's
  bottom menus go through the same modifier.
- Playback is the other place with nothing to sample: the video is a platform surface, not part of
  the Compose layer, so a pane over it would refract the page artwork hidden behind the player.
  `Modifier.glassPlayerDeck()` is therefore the tint fallback — a floating slab holding the seek
  bar and transport, inset 24dp so the picture keeps its frame. It is in `PlaybackControls` only;
  chapter and queue rows stay bare over the scrim.
- Emulator screenshots opened downscaled in the preview acquire a hard white 1px rim by
  resampling. Judge the edge on a 2–3× crop of the PNG, not on the preview image: the rim should
  ramp over a few pixels instead of spiking to 255 at the boundary.
- The emulator is 1920x1080 at density 2.0, so 1dp = 2px.
- Glass mode calls `Backdrop(fullBleed = true)` and then `GlassBackdropWash`. The stock backdrop
  is a 70% corner image, which leaves most panes refracting nothing; full-bleed art gives the
  material texture, and the wash keeps the stock behaviour of the frame taking its palette from
  the focused item. Both still follow focus — do not replace the artwork with a static gradient.
  The wash's three colour pools drift slowly and crossfade to a new palette on the shared
  `BackdropFrameClock`; it has no specular sweep bands.
- **The user likes animation; only the large screen-crossing shine was removed.**
  `FocusSheenOverlay` (the focus light sweep) stays deleted, and `GlassBackdropWash` has no
  specular bands (`glassWashSweep` removed). Keep the gentle motion: `GlassBackdropWash` drift
  and palette crossfade, `ExpressiveAmbientBackground` drifting glows/shapes,
  `HomeAuroraBackdrop` aurora drift, the Expressive Home marquee loops (decor shape turn, record
  spin, aperture Ken Burns, live slate, portal art, live arcs), `LoadingRowSkeleton` shimmer and
  the Expressive `MarqueeSkeleton` pulse. All respect reduced motion.
- The full-bleed scrims are deliberately light (30% left, 55% bottom). They exist for text and
  shelf contrast; darkening them further removes the very thing the glass is refracting.
- Navigation is a tvOS-style top bar (`GlassTopBar`): separate capsules for identity, all
  destinations, the clock, and settings. `GlassTokens.contentTop` is the padding pages leave for
  it; the classic drawer path is untouched.
- Every control on the bar can be switched off under Interface preferences (glass only): Home,
  Now Playing, Search, Settings, and the profile capsule; the clock uses the
  existing `Show Clock` setting. They are stored as `hide_*` flags in `TopBarPreferences` so that
  an absent message means "visible" rather than an empty bar.
- The home page draws **as each row arrives**, not when the last one does. A cold start that
  included a slow live-TV query used to hold the whole screen behind a spinner for the better
  part of a minute; the rows are independent requests, so each shelf now draws its real heading
  and fills in, and `loadingState` is `Success` from the first frame. The initial focus waits for
  a row that actually has cards (a placeholder leaves the composition when the real row lands,
  and a request into one is a request into nothing), anchors the list at item 0 first, and is
  given the *default* bring-into-view spec: the custom one exists to keep a heading visible while
  the viewer moves between shelves, but on first focus it slid the first row's heading off the
  top of the page.
- Preferences reach pages through `LocalUserPreferences`, provided above the navigation host. A
  page is composed inside a `NavEntry` that is built once per destination, so a `preferences`
  value captured in the entry lambda goes stale: reading it inside the entry (or taking it as a
  composable parameter from `ApplicationContent`) is what makes a setting apply without
  navigating away and back.
- Bar pills are text-only on purpose: glyphs add ~25dp each, which pushes the last destination
  off the screen and clips it at the capsule edge.
- **Play something, the live game capsule and On air were removed** (December 2026): the bar's
  shuffle disc (`hide_shuffle`, proto field 6, now reserved), its live-game capsule, the live-game
  rows in the classic drawer and the Expressive spine, the virtual channels (`OnAir*`,
  `Destination.Nightly`), the finish-line bedtime pill, the bedtime preference (proto field 21,
  reserved) and the "At bedtime" sleep-timer option. For You and `TasteProfileService` stay; the
  pure genre-weighting maths moved into `TasteProfileService`. `ScreensaverSettings` moved into
  the Playback (classic) and Watch (Expressive) settings groups.
- **The clock never yields to the libraries.** On a full bar it shrinks to a **watch face** disc —
  the time over its meridiem — instead of disappearing. Hiding the readout whenever the viewer
  owned six libraries traded a feature for a layout, and a television without a clock is worse
  than a smaller one. The split is found by shape (`splitClockFace`, unit tested), not by the
  last space: a locale can put the day period first ("PM 4:16") or run it straight onto the
  digits ("下午4:16"), and the space-based split left those strings as one long line in a 50dp
  disc. 24-hour locales carry no day period and draw the single line.
- **The bar is one height.** Every capsule — the destinations capsule, the profile disc,
  search, the clock and settings — measures `GlassTokens.pillHeight` (50dp),
  and `GlassTokens.barHeight` is that same number. It used to be 66dp with the destinations
  capsule stretched to the full height, which read as two ranks of chrome that meant nothing: a
  library is not more important than search. The selected pill fills the capsule rather than
  sitting at a height of its own, so it reads as the current page and not as a lit label. The
  bar's gap is 8dp so that profile + every destination + search + clock + settings
  still fit a 960dp television without clipping the last destination's label.
- Search is a bar capsule, not a floating button: a hovered-over-grid control would cover
  posters and sit outside the D-pad path, so it lives in the bar one press away and stays
  visually separate from the library destinations. It is hidden on the Search page itself
  and on Settings, where it would land on the switches.
- The selected bar pill is ArchiveTune's dark SelectionLens glass chip (white label), so focus
  cannot be shown by the lens alone — a focused pill uses a dark rim, a light focus fill and a
  bigger scale, otherwise a focused tab looks identical to an unfocused one. Focus outlines are
  dark, never white; `BarPill`/`TabRow` rely on a dark rim plus the focus fill.
- `ui/components/TabRow.kt` has a glass branch that renders sub-navigation as capsules; every
  library/search/series page inherits it.
- `PreferencesContent` paints `surfaceColorAtElevation(1.dp)` behind the list; that has to be
  skipped in glass mode or it covers the glass sheet.
- Dialog ink: `BasicDialog` and `ScrollableDialog` provide `LocalContentColor` as white in glass
  mode. A dialog is its own window with no page surface to inherit an ink from, and the glass
  theme's `onSurface` is a dark ink, so unstyled labels were dark-on-dark over the smoked pane.
  New dialog content should either leave colour unspecified (the provider handles it) or branch
  on `LocalLiquidGlass`; hand-rolled `Dialog`s (the view-options popups, the programme card, the
  playlist picker) call `Modifier.glassDialogSurface(...)` and wrap their content in the same
  provider rather than painting their own elevation background.
- The Live TV listing is a **contrast-first carve-out**, not a glass pane: the page is black and
  full-bleed with a compact 38dp glass bar (`miniBar`, `compactTop = 56dp`), `GuideInfoHeader` is a
  plain-black masthead, and the dense `TvGuideGrid(dense = true)` resolves to the flat `GuideEpg`
  EPG branch even in glass. The non-dense guide's material is `GuideSlate` (`GuideBoard.kt`): a
  near-opaque cool-black board with an opaque header band and channel column, white-alpha cells,
  and a white-fill/black-ink focused cell. A schedule is a spreadsheet of small white type, so
  contrast is the feature; 200 glass tiles would both cost a blur pass each and look like
  confetti. The glass stays on the bar, tab strip, and every guide dialog/menu. See
  `docs/liquid-glass.md` §19.1.
- Per-account discovery: `AccountPreferences` carries `tmdbApiKey` and `seerrEnabled` as well as
  `liquidGlass`. Seerr's *credentials* were already per Jellyfin user (`SeerrUser.jellyfinUserRowId`,
  restored by `UserSwitchListener`); `seerrEnabled` is the separate question of whether that
  profile sees the Discover door, the requests rail and the request actions. It is combined into
  `NavDrawerService`'s `discoverActive`, so switching profile adds or removes the destination
  without a restart, and Home skips refreshing the requests rail when it is off. Both account
  switches live in the Discovery group on the settings page and write through
  `AccountPreferencesService`, never the device preference file.
- The glass settings sheet is a **fixed pane with air at both ends** (10dp top, 22dp bottom), and
  its list is `weight(1f)` under the title — not `fillMaxSize`, which measured the list against
  the whole column and painted the last rows past the pane's rounded bottom. A sheet flush with
  the screen edge loses its corners and reads as a page that scrolled.
- Settings group labels scroll with their rows in glass; they are not `stickyHeader`s. A pinned
  label is pushed up across the last row of its own group as the next group arrives, and the
  translucent header wash left both labels readable on top of each other at every boundary. The
  sheet's own title stays at the top, which is the orientation the list actually needs.
- **Home opens on a full-screen carousel** (`HomeHeroCarousel.kt`, Glass and Classic looks;
  Expressive keeps its own Stage): the first LazyColumn item fills the screen
  (`fillParentMaxHeight`; the list has zero content padding and bottom clearance lives in the
  trailing spacer, because `fillParentMaxHeight` subtracts content padding) with a full-bleed
  backdrop and slow push-in, logo/title, metadata, synopsis, Play/Details and arrow pills with
  position dots. `buildCarouselSlides` in `HomeFeed.kt` chooses up to six titles (waiting shows,
  the feed lead, Keep Going, live, New) and the hero rotates them every 9 s only while a hero
  control holds focus, crossfades backdrop and copy, and never auto-advances under reduced
  motion. The active title id is hoisted to `RenovatedHomeContent` so scrolling away and back
  keeps the slide. Play/Details/arrows stay composed so focus does not drop on a slide change;
  every existing shelf stays below the hero. The old Christmas scene banner is replaced by the
  greeting and countdown lines in the hero.
- On the TV emulator the home backdrop artwork can take ~20s to appear after a cold start; glass
  looks art-less and washed out until Coil/Jellyfin deliver it. Not a layout bug.
- **Performance (full contract in `docs/liquid-glass.md` §14):** continuous motion behind glass
  or in the sampled page samples the shared 20fps `BackdropFrameClock` (`LocalBackdropClock`,
  `rememberBackdropFrameClock`, whose only state is accumulated `elapsedNanos`) in draw lambdas —
  `LivePulseDot` (Glass), `Snowfall` and `ChristmasLights` (Glass, and every look while the
  app-wide Christmas dressing is on) and the focused-label scroll
  (`glassMarquee`, selected by `enableMarquee` in Glass only, which draws the primary and wrapped
  copies like stock; stock `basicMarquee` runs three display-rate passes, about 15–20s of 60fps
  page-layer and bar re-rendering per long-title focus move). Rare state changes and the other
  non-glass paths are not on this clock. Do not add `rememberInfiniteTransition`, `basicMarquee`
  or vsync loops in glass; classic and Expressive keep their own ambient and marquee loops, and
  their snow and lights use the shared clock while the Christmas dressing is on.
  `BackdropFrameIntervalNanos` is 20 fps; the ambient
  photo is static and `GlassBackdropWash` drift plus palette crossfade sample the same shared
  clock, the shell stops the clock while any
  `backdropOverlayGuard()` dialog window is open (`BackdropOverlayGate`), and
  `GlassBackdropWash` is skipped when `backdrop.imageUrl == null`.
- The shell and setup attach `BackdropInteractionGate` (`Modifier.backdropInputGate`, 900ms hold
  after the last key-down); while hot the clock stops, so the live wallpaper, live effects and
  marquee hold still during navigation. Pass the clock's active condition as a lambda: it is
  sampled with `snapshotFlow`/`rememberUpdatedState`/`collectLatest`, so pausing does not
  recompose the shell. Ambient and live effects sample accumulated `clock.elapsedNanos`, so a
  pause resumes the same pose instead of jumping.
- Emulator baseline (Dec 2026, debug build, `-gpu host`): Home idle went from ~60fps / 40.4ms p50
  to ~20fps / 18.0ms p50 once the live dot rode the clock; the long-title marquee went from
  ~15–20s of 60fps to ~20–22fps at 18.0ms; the setup ambient paused during a 3-key burst (11
  frames). The TV itself was not measured; method and numbers are in §14.4.

## Session continuity

- A cold start re-opens the page the viewer was on (`ContinuityService`, written from
  `NavigationManager.onBackStackChanged`). Android TV reclaims a backgrounded app without any
  saved instance state, so without this a viewer browsing a series came back to Home every time.
  The activity's own `savedInstanceState` path is unchanged and wins when it exists: continuity
  only fills the gap the system did not restore.
- The record is keyed by user id and carries a timestamp, and both are checks, not decoration: a
  profile switch must not reopen somebody else's page, and a screen from a month ago is a
  surprise rather than “where you left off”. `ContinuityPolicy` holds the rules and is unit
  tested, because the interesting question is what it is safe to bring back, not where it sits.
- **A player is not a place.** Playback, playback lists and slideshows are
  stripped when the stack is written, so a crash in the middle of an episode reopens the detail
  page with its Resume button rather than restarting the media. Restoring into a stale session
  is precisely the behaviour a resume prompt exists to prevent.
- Restore only happens while the back stack is a single `Home` entry. A configuration change, a
  restored instance state and a hot reload already carry a deep stack, and re-applying a
  remembered one would push the viewer backwards out of wherever they actually are.
- `DestinationCodec` is the one JSON configuration for the stack; the activity's save path and
  the continuity store must agree, or one writes a format the other cannot read.

## Detail headers

- A detail header is a pane, not type floating on artwork: `MovieDetails`, `SeriesDetails` and
  now the collection page wrap title, metadata, synopsis **and the action row** in one
  `GlassPanel(scrim = 1f)` at 66% width. The collection page was the last one still drawing its
  copy straight onto the backdrop, and a collection is the worst case for it — the header follows
  the focused member, so the text lands over whichever poster was last highlighted, and white
  copy over a white star on a red shield is genuinely unreadable.
- The actions belong inside the pane with the copy. Outside it they start at
  `HeaderUtils.startPadding` while the pane starts at `GlassTokens.screenInset`, which leaves two
  left edges a few dp apart — visible at ten feet as a page that cannot line up its own blocks.
  The movie page has always travelled the play buttons with the header for the same reason.
- Glass headers drop the fixed 180dp `HeaderUtils.height` and measure to their content; the
  classic slot stays fixed.

## Android TV home screen

- The recommendations channel (`TvProviderWorker`) caches its channel id in the `channels`
  preferences. That id is not permanent: the viewer can remove the row, and the launcher can drop
  the app's channels. Publishing against a dead id fails every program insert with a foreign key
  error, and because the id was never re-checked the row stayed gone for good. The worker now
  verifies the channel exists (recreating it when it does not) and rebuilds once if an insert is
  still rejected, so a tidied home screen costs one refresh rather than the feature.

## Search

- The empty page carries **recent searches** above the trending shelf (`RecentSearchService`,
  `RecentSearches.kt`). They are stored per user through `KeyValueService`, like the excluded
  search types, so two profiles on one television do not read each other's history. The writes
  run on the application's `@IoCoroutineScope`, not a ViewModel scope: leaving Search is exactly
  when a query is recorded, and a ViewModel job would be cancelled by the same navigation.
- A query is recorded on an explicit search and when the page is disposed, because the page
  searches as you type — most viewers never press the search key, so a history recorded only on
  that key would stay empty forever. `mergeRecentSearches` trims, drops repeats regardless of
  case (keeping the spelling it was first stored with, so a chip does not change case under the
  viewer), and keeps six — two chip rows, which is what fits above the shelf.
- Down from the field goes to the *newest* chip via `focusProperties { down = ... }`. Left to
  geometry, the nearest chip below the wide field is "Clear" at the end of the row, so one press
  of down and one of select would wipe the history the viewer was reaching for.
- The field owns `textFieldFocusRequester` alone. Attaching it to the wrapping Row as well made
  the request land on the group, whose first focusable child is the microphone, so Search opened
  with the mic armed instead of a caret.
- On a read-only field, direction keys are navigation: `onPreviewKeyEvent` moves focus itself
  while `!isSearchActive`. Left alone, the `BasicTextField` consumes the arrows to move a caret
  nobody can see, and D-pad down from the field never reaches the results or the shelf.
- The field row is **one composable**, `SearchFieldRow` in `ui/search/SearchFieldRow.kt`: the mic,
  the capsule, the filter disc, the read-only direction keys and the focus request all live
  there. The Seerr Discover search had its own stale copy of that row and had already drifted:
  it opened with the microphone armed (the request was attached to the focus group, whose first
  child is the mic) and its Back handler moved focus instead of leaving the page. A change to
  search input belongs in the shared row, not in either page.
- The row never intercepts Back at all. The on-screen keyboard is its own window and takes the
  first Back to close itself, so an app-level handler only ever sees the presses *after* the
  keyboard is gone — it cannot close what is already closed, and it swallows them: typing, then
  Back, then Back left Search needing a **third** press. `WindowInsets.isImeVisible` is not a way
  out either: the TV keyboard floats and does not resize the app, so its insets stay zero. The
  residual cost is that after the keyboard is dismissed with Back the field still thinks it is
  editing, so a direction press moves an invisible caret until Enter re-opens the keyboard or
  Back leaves the page; that is cheaper than a page that ignores two Backs.
- The trending shelf scrolls the row's heading and the required TMDB credit out of view when
  focus lands on a poster, because the scroll viewport under the field (about 282dp) is shorter
  than heading + credit + poster + caption. The credit is on the page before browsing and in the
  poster dialog; do not fix this by shrinking the posters into stamps.

## Discovery (TMDB)

- The TMDB key is a preference (`InterfacePreferences.tmdb_api_key`, proto field 18) and never a
  build constant or a resource: a build must not carry anyone's credentials. `TmdbService` reads
  it per call, accepts either a v3 key or a v4 bearer token, and treats a blank key as "no
  discovery" rather than an error.
- Never log a TMDB request, URL or exception message. A v3 key travels in the query string, so a
  logged URL or `Exception.message` is the key itself; only the failure class is logged.
- An empty Search page is the discovery surface (`TmdbTrendingSection`): with nothing typed there
  is nothing to search, and a shelf of what is trending beats a blank canvas. It is gated on
  `query.isBlank()` at the page level, not on `SearchResult.NoQuery`, because that branch is only
  reached in combined-results mode.
- Editing the key takes effect without leaving Search: `TmdbTrendingViewModel` follows
  `TmdbService.keyFlow` instead of reading the key once in `init`. Search stays on the back stack
  while Settings is open, so an init-time read would keep reporting "no key" after the viewer
  just added one.
- Without a key the section draws nothing at all, so the page stays exactly as it was. A failed
  request says so in one muted line instead, because a shelf that silently disappears reads as
  "the setting did nothing". `TmdbResult` keeps a rejected key (401/403) separate from an
  unreachable service: "TMDB rejected this key" and "Could not reach TMDB" send the viewer to
  different places, and a malformed body counts as unreachable rather than as a bad key.
- While the home rail has focus the hero follows it: `HomePageContent` swaps in the seed
  `BaseItem`, so the heading, the backdrop and a working Resume action all describe the show the
  rail is recommending from. Without that the hero keeps the last library row's item and the top
  of the screen contradicts the shelf under it. The seed must stay a real resume `BaseItem` for
  this reason, not just a title string.
- TMDB titles are not in the library, so there is no detail screen to open: tapping a poster opens
  a dialog with the overview. That dialog needs `DialogProperties(usePlatformDefaultWidth = false)`
  (the platform default squeezes the text column to half the card) and must not contain a
  `weight` child, which would make the column eat the window and the pane cover the screen.
- The attribution line is required by TMDB's terms and is shown on every shelf and in the dialog.
  On a shelf it sits **under the heading**, not after the posters: as a footer it is the last
  14dp of the row, so a home page that scrolls the next row into view leaves that fragment
  clipped and floating under the hero with nothing to attach to. `ItemRow` takes a `subtitle`
  slot for exactly this.
- Home has a second discovery surface: `TmdbHomeShelf`, headed "Because you're watching …", seeded
  from the most recently played unfinished title and filled from TMDB `/recommendations`. When
  the resume row is empty (the viewer finished everything), the top of the Next Up row seeds it
  instead — the order is pinned by `TmdbHomeSeedTest`. It
  follows the continue-watching row, so it reorders itself as the viewer moves between shows; with
  no watch row it goes after the last row rather than jumping to the top of a home page the
  viewer arranged deliberately. `HomePage` re-seeds it on every `LifecycleStartEffect`, which is
  what makes it follow the show that was just watched.
- Do not trust the resume endpoint's order: `/UserItems/Resume` is not sorted by last played (the
  Continue Watching row sorts its own combined list). The rail asks for a page and takes the item
  with the newest `userData.lastPlayedDate`, otherwise the heading can name a show that is merely
  alphabetically early.
- The seed is the *series*, not the episode: resume rows return episodes, and an episode's TMDB
  id would seed a list of other episodes. The service re-fetches the series/movie with
  `ItemFields.PROVIDER_IDS`, and falls back to a title/year search when the library was not
  scraped by Jellyfin. On a cold start the signed-in user can arrive after the home page composes,
  so the rail waits briefly for `currentUserFlow` instead of bailing out.
- The home rail is silent on every failure (no key, nothing in progress, no id, TMDB down). Search
  is the surface that reports TMDB health; an error line between two library rows just looks like
  a broken row.
- Discovery must never dead-end: the poster dialog carries a "Search your library" action that
  navigates to `Destination.Search(title)`, and a non-combined search where every type came back
  empty now says "Nothing in your library matches …" instead of rendering a blank page. TMDB
  recommendations are mostly *not* owned, so that empty state is the common result of the bridge,
  not an edge case.
- `ui/components/TmdbCard.kt` owns the poster, dialog, attribution and `TmdbPosterShelf` shared
  by both surfaces. Do not fork a second TMDB card — or a second titled shelf — for a new
  surface; the shelves have to be the same object. The shelf is a scrollable `LazyRow` of 142dp
  cards showing up to 10 items (5 when `singleRow` is true).
- Discovery participates in the focus model. A TMDB title is not in the library, so it has no
  item id and cannot go through `BackdropService.submit(BaseItem)`; the shelf reports the focused
  poster through `onFocusItem` and both TMDB ViewModels submit `TmdbService.imageUrl(backdropPath,
  "w1280")` under a `tmdb_<id>` key. Without that, the whole Search page kept refracting the
  previous screen's artwork while focus moved across posters. The empty page also seeds the first
  trending backdrop as soon as the shelf composes — that is the only artwork the surface has
  before anything is focused. Library results follow the same rule through
  `SearchViewModel.updateBackdrop`, which is why `SearchCombinedResults` takes both focus
  callbacks.
- The library is asked first, and `TmdbSearchSection` ("Also on TMDB") now shows beside the
  library results whenever the query is non-blank, not only when the library has no matches. In
  per-type search it follows the library rows; in combined search it sits under the library grid
  through `SearchGrid(footer = …)`, and in the empty-library branch it stays below the message
  with `singleRow = true` and the focus handoff. It is debounced by hand (`collectLatest` +
  `delay`) because a TV keyboard types one character at a time, and it stays silent without a key
  so the page keeps its old look.
- That shelf is the only focusable thing on an otherwise empty results page, so the search
  action (`searchClicked` in `SearchPage`) hands it focus through `firstFocusRequester`.
  Without the handoff the request targets result row 0, which drew nothing, and focus ends up
  nowhere while the posters sit on screen unreachable.
- The empty results page is **one list item**, message and shelf together, and its shelf is one
  poster row (`singleRow`). Compose scrolls a focused card into view by aligning the card, not
  its heading, so when the sentence and the shelf were separate items the handoff scrolled the
  heading and the TMDB credit off the top of the page — a clipped attribution, and the page's
  only copy — and two poster rows never fit under the search field in the first place. One
  item, one row, and the whole section is visible without scrolling.
- The same alignment rule sets the home page's `spaceAbovePx` (70dp, was 50dp): the discovery
  rail's heading block is taller than a normal row title because the credit sits under it, so a
  card-aligned scroll sliced the heading in half every time focus reached the posters. That
  number is what keeps a row's heading — and the credit — inside the viewport when the row is
  scrolled to the top.
- The Seerr Discover search is the same results composable with its own ViewModel, so it needed
  the same backdrop rule: `DiscoverSearchViewModel.updateBackdrop` submits the focused
  `DiscoverItem` through `BackdropService.submit(DiscoverItem)`. The page shares the combined
  results component, which is why it only had to pass `onFocusDiscoverItem`. A discovery surface
  without that call leaves the shell on the previous screen's artwork.
- `TmdbService` must be injected with `StandardOkHttpClient`, never `AuthOkHttpClient`: the
  auth client adds the Jellyfin `Authorization` header to every request, which would leak the
  user's Jellyfin token to `api.themoviedb.org` and can break TMDB calls.
- Discovery titles can be saved to **My List** (`TmdbWatchlistService`, per user through
  `KeyValueService` key `tmdbWatchlist`). It is deliberately TMDB-only: anything the library
  already owns belongs in Continue Watching or Next Up, where it is playable. The stored
  `TmdbItem` keeps its own poster and captions, so the row draws with no network and a title that
  leaves the trending page still reads correctly. Identity is the TMDB id **and** media type — a
  film and a show can share an id — and the list is capped at 24, dropping the oldest save.
  Writes go through the application's `IoCoroutineScope` under a mutex, and the toggle reads the
  stored value inside the lock, so closing the dialog cannot cancel a save and two fast presses
  cannot overwrite each other with a stale snapshot.
- Home draws My List as a shelf **above** "Because you're watching": saved titles are the
  viewer's own choice and outrank a suggestion. Each shelf is its own `LazyColumn` item
  (`HomePageContent(shelves = ...)`), not two rows stacked in one item; a block taller than the
  viewport cannot be scrolled fully into view, which sliced the lower row at the screen edge.
- Home shelves draw posters with **no captions** (`TmdbPosterCard(showCaption = false)`): the
  fixed glass hero leaves about 235dp of list viewport on a 540dp television, and a poster plus
  two caption lines is taller than that, so the focused card ran off the bottom edge. Home rows
  are posters everywhere else too; captions belong to the grid and the Search shelf, where there
  is vertical room.
- Removing the last saved title must not dismiss its dialog or drop its focus. `WatchlistShelf`
  keeps the row inside an always-composed `Column`, so the dialog's position in the composition
  does not change when the list empties; branching the whole shelf out recreated the dialog and
  left the remote with nothing focused.

## Removed evening features (December 2026)

The fake On air / Tonight / bedtime layer is gone: `OnAir*` virtual channels (`Destination.Nightly`
and its drawer item), the `FinishLine*` bedtime pill on movie pages, the bedtime preference and
its "At bedtime" sleep-timer option, and the Evening settings group. `ScreensaverSettings` moved
into the Playback (classic) and Watch (Expressive) groups. `bedtime_minutes` (proto 21) and
`hide_shuffle` (proto field 6) stay reserved so existing stores read cleanly. The sleep timer
(`SleepTimerPlan`, fixed lengths only) stays.

## Christmas

- `AppThemeColors.CHRISTMAS` is a palette (`ChristmasThemeColors`): spruce field, cream type,
  brass `secondary` and a holly `tertiary` that only lights an overrun. It is a choice in the theme
  list, not an automatic switch.
- `ChristmasMode` (pure, `ChristmasModeTest`) is the calendar: the season is December 1st to
  January 6th, and `greeting` names Christmas Eve, Christmas Day, New Year's Eve and New Year's Day.
- The home page wants the season only in the Christmas theme: the hero carries the greeting,
  and `HolidayShelf` sits above Keep Going. The shelf is a library query
  (`HolidayService`: genre "Holiday" or "Christmas", rating-ordered, at least four items), so it
  follows the library and is silent when there is nothing to show.
- `AppChristmasEffects` (wired once in `ApplicationContent` after the nav host) is the app-wide
  dressing for the Christmas theme: `Snowfall` (one seeded field, no glow halo over copy) over the
  whole frame and `ChristmasLights` dangling along the top edge. It appears only while
  `AppThemeColors.CHRISTMAS` is selected and is hidden on player surfaces
  (`shouldShowAppChristmasEffects` checks `Destination.isPlayerSurface`: Playback, PlaybackStream,
  PlaybackList, MultiView, Slideshow, NowPlaying; Now Playing keeps its own local seasonal scene
  and shares the same clock). Snow has three deliberately light levels
  (`AppPreference.ChristmasSnow`, proto `christmas_snow`, LOW 24 / MEDIUM 40 / HIGH 64 flakes,
  default MEDIUM); the top light string is a toggle (`AppPreference.ChristmasLights`, proto
  `christmas_lights`, default on). Both rows live in Look & Feel only while the Christmas theme is
  enabled. Reduced motion draws a still snow field and freezes the bulb twinkle in every look; in every look the snow
  and lights ride the shared backdrop clock while the dressing is shown (it pauses during remote
  input bursts and open dialogs), and standalone previews keep the local loops. The dead
  `ChristmasScene`/`WindowLight` composables were removed. Home no longer draws its own header snow
  field.
- `WatchedIcon` ticks in holly red in this theme; every other mark keeps the theme's border colour.

## Live TV

- The landing page is four tabs in this order: **Guide, Channels, Sports**, then DVR Schedule and
  the recording folders. Channels and Sports are not decoration: a tuner can be added to Jellyfin
  hours before its guide is fetched, so the page's default view used to be 48 hours of “No data”
  per channel with nothing pressable in it.
- The **guide hides channels with no listings of their own** (`guideChannels` in `TvGuideGrid`),
  falling back to the full list when nothing has listings at all. A sports tuner has programmes
  for the games and none for anything else: drawing all 34 channels turned twelve games into thirty
  rows and buried the schedule. The full list is one tab away in Channels.
- The programme header collapses when the focused cell is filler or empty. It used to reserve 30%
  of the page to headline the words “No data”, which on a sparse guide was most of the screen.
  `TvGuideHeader` also renders an **empty** title for a null programme: `program?.id.toString()`
  yields the literal string `"null"`, and the header is drawn while focus moves across gaps.
- The tab strip does **not** hide when the guide scrolls. It did, which left a viewer deep in a
  schedule with no way to reach Channels or Sports except Back — the two views a sports tuner
  exists for.
- Channel ordering and paging still run over the tuner's whole list. The grid draws the filtered
  subset, so its row index is translated back to the original channel before `onFocusChannel`, or
  deep scrolling stops fetching listings.

## Sports

- **There is one sports surface, and it is inside Live TV.** The standalone NFL page is gone:
  its schedule, its week stepper, its scoreboard and its per-game link editor were a second
  answer to a question the tuner already answers, and a bar slot spent on a page that duplicated
  Live TV. Sports is the fourth Live TV tab, reading the programmes the page has already loaded
  (`ProgramCategory.SPORTS`, i.e. Jellyfin's `IsSports` or an XMLTV `<category>sports</category>`).
  `InterfacePreferences.enable_sports` (proto 19) is **reserved**; nothing reads it.
- The tab opens with a heading and a count ("1 live · 20 coming up"), then a **feature card** — the
  live game, or the next kickoff when nothing is on — then one shelf per day (*Today*,
  *Tomorrow*, then the date). A week of fixtures is a calendar, and the day is what a viewer
  scans for; a single 24-item "Next up" shelf made them read every title to find Sunday.
- The feature card is also the live game's only appearance: the *Also live* shelf underneath
  lists the other games, so the page does not show the same fixture twice. Each card carries the
  live badge, `quickDetails` (start–end, duration, time left) and the channel name — but only
  when it differs from the title, because a sports tuner names the channel after the fixture.
- Every card opens `Destination.Playback(channelId)`, the same path a channel takes from the
  guide: one player, one resume story, one transcoding path. A pre-placed fixture whose stream
  does not exist yet is caught in the player (404 in `PlaybackViewModel.init`, HTTP 500 from the
  proxy's HLS segment in `onPlayerError`), which toasts "This channel is not streaming yet" and
  returns to the page instead of stranding the viewer on the error screen.
- A tuner can exist for hours before its guide does. Then the tab falls back to the channel grid
  and names the missing piece; its copy distinguishes "no guide data yet" (refresh the guide) from
  "no games in the guide" (this tuner does not carry sport). Sending the second viewer to refresh
  is advice that cannot work.
- `SportsColors.kt` holds the live red so the badge, the rule and the score block cannot drift
  into three different reds. `LiveRed` is tuned for fills; small red sentences need
  `LiveRedText`.

### Switching between games

- **A game switch happens inside the player, not back on the page.** `PlaybackViewModel
  .switchToChannel` fetches the channel and runs the same `play()` a tune does; `createPlayer`
  keeps the existing player when the backend has not changed, so a switch is one PlaybackInfo
  request and a `setMediaItem`. Navigating to `Destination.Playback` instead would tear down the
  player, the display mode and the session for every flip, which is the difference between
  flicking through four NFL games and waiting on four channel loads.
- **Up opens the game strip; the ball key on the transport opens it too.** From fullscreen, Up is
  the press a viewer already makes to reach the controls, and on a channel that is carrying a set
  of games it is spent on the thing they actually want. With nothing to switch between it still
  means "show the controls". The remote's channel up/down keys step one game, wrapping, without
  opening anything.
- The strip stays open after a switch: the next flip is the point, and closing and reopening the
  deck between games would double every press. It keeps itself awake with
  `showControls(Long.MAX_VALUE)`; Back puts the transport away instead of returning to it, because
  a play button left under a thumb that was flipping games is a control nobody asked for.
- `LiveGameSwitch` holds the ordering and is unit tested: the strip is in guide order rather than
  rotating around the current game (a list that reshuffles moves the next card under the finger
  after every switch), the channel on the screen is added when the guide did not call it sport so
  there is always a way back, and `startIndex` lands on the *next* game so open + select is one
  switch.
- A live deck has **no seek bar**: the window is live, so the timecodes read from a meaningless
  range and the knob cannot move. The live mark takes the header slot that a file uses for "Ends
  at", and the transport is what is left.

### Split games

- **Split games is the live-sport multi-view wall** (`Destination.MultiView(mode)`,
  `ui/multiview`). The Sports page's **Watch multiple** pill opens a Liquid Glass chooser
  (`MultiViewLayoutDialog`) with three previews: **Horizontal view**, **2×2** and **3×3**. One
  live game is enough to open the chooser; the wall never shows one channel twice. The enum name
  `WallMode.ONE_TO_TWO` is kept for serialization even though the card says Horizontal view.
- **Horizontal view shows a picked list.** Choosing it opens `HorizontalGamePickerDialog`, a
  checklist of live games capped at `SplitGamesPlanner.HORIZONTAL_PICK_LIMIT` (10), and **Watch**
  opens the carousel with exactly the checked games in that order. The picked channel ids ride on
  `Destination.MultiView.channelIds`; picked tiles are manual, so the auto-pick never replaces
  them. A wall opened with no picked list still auto-fills from the live snapshot.
- **Layout follows the chosen mode and tile count:** the Horizontal view carousel is a
  horizontal row of large rounded cards (at most three players open around the focused tile);
  2×2 holds up to four games and 3×3 up to nine in three columns. Fewer tiles fall back to the
  adaptive layouts (one full, two side by side, three feature-left). Tiles keep the full picture
  with letterboxing; never crop a live game to fill a tile.
- **Tile decode and bitrate caps follow the layout** (`SplitGameStreamPolicy.tileCaps`):
  Horizontal view 1280×720 / 3 Mbps, 2×2 960×540 / 1.5 Mbps, 3×3 640×360 / 1 Mbps. Wall players are created
  with those caps and `tunneling=false`; the fallback PlaybackInfo requests the same cap. The
  full-screen player takes the same provider-first path for live channels
  (`changeStreams(..., preferProviderDirect = isLiveTv)` in `PlaybackViewModel`), falling back to
  the Jellyfin relay with the toast "Direct stream failed; using Jellyfin".
- **Idle chrome hides itself.** After 3.5 s without input the wall shows only the streams: no
  header, live counter, badges, titles or outlines. Any key, focus move or picker close shows
  the focused tile's outline, title, score/channel and sound mark, plus a small top hint, then
  hides again. Loading, reconnecting, retry and error notes stay visible.
- **Tiles play the provider stream first.** The first PlaybackInfo request uses
  `openLiveStream=false`; when the channel has an HTTP(S) provider URL it is played direct
  (no server tuner or encoder). When it is missing, or after any provider error other than
  "not live", the tile falls back once to the server with `openLiveStream=true`. Provider
  404/410 means not live. `WallLoadErrorPolicy` fails any HTTP error response at once so the
  tile's own policy controls retries: server startup 5xx is retried about 1.5 s apart while
  the tile reads reconnecting; a behind-live-window error rejoins the live edge up to four
  times before using the server fallback. A live stream that ends is a failed tile, not a
  finished film.
- **The wall follows Allow transcoding.** With it on, the server fallback asks for a small
  transcode (about 3 Mbps); with it off, direct play or direct stream only, and a channel that
  needs conversion shows the turn-on-transcoding tile error and opens full screen on Select.
  Rules live in `SplitGameStreamPolicy` and are tested.
- **Sound follows the highlighted tile** and every other tile is muted. Wall players do not
  take Android audio focus (`createStandaloneVideoPlayer`), and `focusTile` is the single
  owner of volume.
- **Auto-pick is pure and tested** (`SplitGamesPlanner`): live only, real fixtures before
  filler, one game per channel, one fixture per wall, most recent kickoff first. An
  auto-picked tile that never played and whose source is confirmed off air is replaced by the
  next live game not on the wall or already failed; manual picks, transcoding refusals and
  server/API errors keep their error tile.
- **Long-press changes a tile's game.** Holding Select (or the remote's Menu/Info key) on a
  tile opens the game picker for that tile, listing live games and marking those already on
  the wall. Picking a game already on the wall exchanges the two tiles without restarting
  their players; picking a new game replaces and restarts only that slot. Select on a
  playing tile opens the normal full-screen player; Select on a not-streaming failed tile
  retries it in place. Back closes the picker before leaving the wall.
- **Tiles draw scores** through `ScoreboardService` and `ScoreMatcher` (title plus the
  game's local day). With no confident match they show the channel name instead.
- **Tiles start progressively.** Tiles appear as connecting placeholders as soon as the
  cached live-sport snapshot names the games, then each player starts on its own. Do not
  wait for all streams before showing the wall.
- **Sessions are owned by the view model.** Leaving, full screen, background, retry and tile
  replacement cancel in-flight requests, ignore late answers, release players, and report
  playback stopped on the server best-effort so its live stream and tuner close when the last
  consumer stops. Keep-screen-on is paired with release.
- **Selection and focus survive full screen and background** for the session: the view model
  remembers chosen channel ids and the focused tile, `load()` restores them in slot order
  and repairs games that have ended. Do not reset to the auto-pick.
- **No hardcoded English in the view model.** State exposes enums (`EmptyReason`,
  `WallFailure`, `TileStatus`) and the page resolves resources; wall strings live in
  `values/strings_live_extra.xml`.
- **Tests:** `SplitGamesPlannerTest`, `SplitGameStreamPolicyTest` and `ContinuityPolicyTest`
  cover wall selection, layouts, stream choices, retries and provider URL handling.

## Dialog keys

- **A long press must not click the menu it opens.** Every dialog root carries
  `Modifier.selectKeyPressGuard()` (`ui/components/Dialogs.kt`): a Select key-up with no matching
  key-down inside that dialog window is ignored. Do not add a raw `Dialog` without it and do not
  bring back `waitToLoad`/`waiting` timing hacks. The guard is on `BasicDialog`, `DialogPopup`,
  `DialogPopupContent` and every hand-rolled `Dialog` root (including all branches of
  `LocaleChoiceDialog`).

## Live TV details worth keeping

- **The guide draws gaps as gaps.** A tuner publishes one listing per fixture, so most of a
  48-hour grid is filler; the cells keep their slot (the grid is a calendar) but render as quiet
  space with no "No data" type and no white flash on focus. Twelve games now read as twelve
  games instead of thirty rows of the same words.
- Focus opens on the **first real programme**, not on slot 0, which on a sports tuner is usually
  a gap before kickoff.
- The programme header is a fixed 132dp slot — tall enough for a wrapped title, the time line and
  two lines of description — and the view-options disc lives in that slot beside the channel art
  rather than in a row of its own, which cost the schedule 44dp. The programme image is cropped
  into a 208×117 window: at its natural size it drew a stray thumbnail floating at the far right.
- **Channels** (`ui/detail/livetv/TvChannelBrowser.kt`) is the tuner itself: every channel as a
  16:9 card with its own art and a bottom band, playable immediately, with the count above it.
  The band carries the programme airing right now when it differs from the channel name, so the
  list doubles as a now/next board without a second request. Two lines for the name: a sports
  tuner's channel name *is* the fixture, and one line sliced it to "Washington Comm…".

## Playback sources and transcoding

- **Transcoding is off unless the household turns it on.** `PlaybackPreferences.allow_transcoding`
  (proto 27) defaults to false and rides on every `PlaybackInfo` request as
  `enableTranscoding`. Direct play and direct stream/remux stay allowed: they send the file as it
  is stored, and a remux is not a re-encode. A title that needs a real transcode stops with a
  sentence naming the switch instead of quietly converting.
- **The bitrate cap is ignored while transcoding is off.** `DeviceProfileService` and the
  `PlaybackInfo` DTO both report `UNLIMITED_BITRATE` in that mode. A 100 Mbps cap would otherwise
  mark a large remux incompatible and offer exactly the conversion that was forbidden.
  The player's *Max bitrate* row is hidden with it: the request no longer carries a meaningful
  ceiling, so leaving the row on the settings deck would be a control that does nothing.
- **"Play with transcoding" still wins for one title.** It is the deliberate escape hatch from a
  detail page; the switch is the household default. `PlaybackSourcePolicy.allowsTranscoding` is
  the single rule (`force || preference`), unit tested.
- **A live tune does not wait on the panel or on codec probing.** The device profile is built while
  the item and guide requests are in flight (`warmDeviceProfile`), and the display-mode switch runs
  beside `setMediaItem` instead of before it (`requestDisplayMode`). The switch blocks up to five
  seconds on the display listener plus a two second non-seamless settle, and a 60fps channel always
  matches a different mode, so every game used to sit on a black screen for it.
- **A channel is opened before the press, not after it.** Measured against this household's server
  (Jellyfin 12.4.0, QSV hardware encoding, 13 December 2026): `PlaybackInfo` answers in 0.08s and
  the HLS master playlist in 0.02s, but the first segment does not exist for about **ten seconds**
  while the tuner and encoder start. That wait sat between the press and the picture on every tune
  and every channel step, and no client setting can shorten it. `LiveStreamWarmup` therefore asks
  the server to open the channel when focus lands on it (a sports card, the guide row) and the
  player takes that answer instead of asking again. The warm answer is kept with the request flags
  that produced it and reused only for an identical request; it expires after 30 seconds; one
  channel is held at a time, because a tuner is a scarce device and browsing must not exhaust it.
  The player still asks the server itself whenever the cache misses, so a cold press works exactly
  as it did.
- **A channel that answers 5xx while its encoder starts is retried, not abandoned.** A remux or a
  transcode has no first segment until ffmpeg produces one, and the error handler read that as
  "this game has not started" and returned to the guide. `PlaybackSourcePolicy.retriesLiveStream`
  allows two silent retries (`prepare()` after 1.5s) for anything that is not a direct play; a
  direct channel with no stream is still a real answer. The count resets on every tune.
- **A channel tune asks for no intros.** `PlaybackSourcePolicy.wantsIntros` keeps cinema mode for
  files: a channel is already on the air, so that request's answer was always empty and it sat
  between the button press and the stream request.
- **The player's settings deck carries "Live stream source" for tuner channels.** Jellyfin's
  `MediaSourceInfo.path` is the provider/tuner URL, so `PlaybackSourcePolicy.directLiveUrl` takes
  it only when it is http(s). Choosing *Direct from provider* rebuilds the media item from that
  URL, **not** the server's `/videos/...` relay: the television opens the stream itself, so the
  picture follows its own connection instead of the server's route. *Via Jellyfin* switches back.
- The direct path is best-effort and honest: the row is disabled (with the reason) when the
  server did not return a provider link, the first player error while direct toasts "Direct
  stream failed; using Jellyfin" and rebuilds the server relay, and only then does the
  channel-not-streaming path apply. Direct mode is a session choice, not a stored preference; a
  new item starts on Jellyfin.
- `DefaultDataSource.Factory` is what makes this safe: the video player never attaches the
  Jellyfin `Authorization` header, so a provider URL cannot receive the household's server token.
- **A failed direct play is a screen, not a silent bounce.** A freshly created player can report
  `STATE_ENDED` before a media item exists; treating that as a finished film popped the page
  before `PlaybackInfo` returned, so the viewer saw Play do nothing. `STATE_ENDED` is ignored
  until `currentPlayback` exists. A real direct failure lands on `PlaybackErrorPage`, whose
  primary action is **Play with transcoding** (focused on entry). The retry re-requests with direct
  play and direct stream disabled, and can build the request from the known item when the
  compatibility check rejected the source before a `CurrentPlayback` was made.

## Living-room pass

- Settings rail labels are 78% white and turn white with a 20% fill and a white rim on focus; the
  62%/9% version disappeared over a bright frame and made the remote's position unreadable.
  Group headings are 72% white for the same reason.
- `VideoStreamDetails` is a `FlowRow` in the glass detail pane. As a `Row`, the last chip was
  measured with whatever width remained (often 2px), so “English PGS (+3)” collapsed to a bare CC
  icon; the chips now wrap and keep their labels.
- The series overview's episode actions sit **above** the episode row. Below it, on a 1080p
  screen, the Play button was past the bottom edge while the focused episode card was sliced.
- The TV library's **Recommended** tab uses `GlassHomeHeader` for its focused item, not the bare
  `HomePageHeader`: the bare header described the next episode with no way to start it, so the
  page offered a synopsis and no Play button. The glass hero is 160dp — the tallest this content
  fits — because at 178dp it pushed the Next Up posters past the bottom edge of a 1080p screen.
- Live TV's header says “Next Mon 7:15 PM” once the next game is not today; a bare “Next 7:15
  PM” at nine at night reads as a time that has already passed.

## Watch together (SyncPlay)

- **Watch together is the app's own room, not a second player.** `WatchPartyService` (singleton)
  owns the room: it opens/joins/leaves through `SyncPlayApi`, subscribes to the socket's
  `SyncPlayGroupUpdateCommandMessage` and `SyncPlayCommandMessage`, and exposes `party`, `rooms`,
  a `joinTarget` and a stream of player actions. It never navigates — only the page that knows
  where the viewer is can open a title, so the dialog/player consumes `joinTarget` and calls
  `consumeJoinTarget()` once. Two consumers both opening the host's title is two pages and two
  players.
- **The host publishes; guests follow.** `PlaybackViewModel.play()` reports every item it starts
  through `onLocalPlaybackStarted`, and the service sends `SetNewQueue` + `Unpause` only when this
  client is the host. The queue is one title long: a party is "watch this together", and a host
  who moves to the next episode publishes it the same way. A guest that published would fight the
  host for the queue.
- **The transport is read, not instrumented.** The follower ticks every 700 ms and compares
  `playWhenReady` and the position against the previous tick. Pause/seek reach the player from the
  D-pad, the transport, media keys and the trickplay bar; a party wired to one button would
  silently desync from every other path. An action applied from the group re-baselines the ticker
  (`partyTick = null`), which is the echo suppression — do not also add an `applyingRemote` flag in
  the UI, or a viewer press will be dropped twice.
- **Tolerances are deliberately different.** A pause/unpause corrects position only beyond 4 s
  (`PARTY_POSITION_TOLERANCE_MS`) — landing on the exact frame is worse than starting naturally
  when both clients are already close. A seek is corrected beyond 1.5 s
  (`WatchPartyProtocol.DRIFT_TOLERANCE_MS`). A drift of more than 2 s against the playback clock
  (`PARTY_SEEK_TOLERANCE_MS`) counts as the viewer seeking and is broadcast; buffering is skipped,
  because a stalled buffer would otherwise look like a seek. These are pinned in
  `WatchPartyProtocolTest`.
- **A guest opening the host's title starts paused when the room is paused.** `play()` checks the
  party after `player.play()` and pauses immediately; playing first would broadcast an unpause and
  resume everyone. Joining a room that is `WAITING` is treated the same as paused.
- **Leaving a player leaves the room, after a grace period.** `release()` calls
  `leaveIfSessionUnchanged()`; the service waits 2.5 s and leaves only if no new playback page
  opened (`notePlaybackSessionStart()` bumps the generation). Without the grace, a guest joining
  from inside a player would leave the room it just joined as the old page disposed. A host's
  leave sends `syncPlayStop` first, so the other televisions are not stranded on a title nobody can
  restart; a guest's leave does not stop anyone.
- **A party is a session, not a preference.** Nothing is stored: no proto field, no `KeyValueService`
  key, and continuity never brings one back. State clears on profile change, when the group ends,
  and when the server denies the room.
- **The dialog is the only place a room is opened, joined or left**
  (`ui/watchparty/WatchPartyDialog.kt`, `BasicDialog` + `glassDialogSurface` fallback — a dialog
  window cannot sample the shell's backdrop). Entry points: the "Watch together" pill in
  `ExpandablePlayButtons` (movie and episode pages only; the series footer does not show it) and
  the deck capsule. The capsule replaces the "Ends at" readout while a room exists rather than
  sitting beside it: the header row has one spare slot, and "who is in this with me" outranks the
  end time while the room controls the transport. It is also the way back to the dialog without
  leaving the player.
- **Failures are honest and quiet.** No SyncPlay on the server, a denied permission, or a socket
  that never confirms the room all surface as one line in the dialog (`This server does not
  support watch parties` / `This profile is not allowed…`) — never a spinning dialog and never a
  dead Play button. Only the failure class is logged, never a request URL.
- **The room outlives the player only within the app process.** Closing the player leaves the
  room after the grace period, and a cold start begins with no room at all. That is deliberate: a
  room from yesterday is a surprise rather than a resume, and the server evicts the session
  anyway when the app goes away.

## Fork releases and updates

- This fork publishes its own releases from `FrenchToast-i/BetterWholphin`, not upstream. The
  default update URL (`AppPreference.UpdateUrl`), `UpdateChecker.getRelease`, and
  `.github/workflows/fork-release.yml` all name that repository: a build that offered an upstream
  release would hand the viewer an APK signed with somebody else's key, and the install would be
  refused.
- One tag, one release. `v1.2.0` builds `assembleDefaultRelease`, renames the APKs to
  `Wholphin.apk` / `Wholphin-<abi>.apk`, and publishes them as the latest release. The updater
  compares the **release title** with `versionName`, so the title stays the bare tag.
- `versionCode` is the repository's commit count (`git rev-list --count HEAD`), not the number of
  tags. A fork does not carry every upstream tag — pushing them all would also run the release
  workflow once per tag — so a tag count differs between a developer checkout and CI, and Android
  refuses a build whose `versionCode` went backwards. The commit count is identical in both and
  only grows.
- The signing key is not in the repository. It lives at `~/.config/betterwholphin/release.jks`
  locally and in the repository secrets `SIGNING_KEY` (base64), `KEY_ALIAS`, `KEY_PASSWORD` and
  `KEY_STORE_PASSWORD`. The first release-signed install must be a clean uninstall of any debug
  build: Android will not overlay one signature with another.
- Updates stay **manual**, as in upstream: Settings → About → check for updates, then install.
  Nothing polls in the background and installs by itself.
- `.github/workflows/release.yml` was removed from the fork so a tag does not try to publish twice;
  `fork-release.yml` is the only TV release workflow.
- The phone app has its own workflow, `.github/workflows/mobile-release.yml`, separate from the TV
  release. Pushing a `mobile-v*` tag (for example `mobile-v1.26.0`) builds `:mobile:assembleDebug`,
  uploads the debug APK (`Wholphin-Mobile-debug.apk`) as the `wholphin-mobile` artifact, and
  creates a GitHub release for the tag with the APK attached. A manual dispatch
  (`workflow_dispatch`) builds and uploads the artifact without creating a release. The mobile
  release is created with `--latest=false` so it never becomes the TV updater's latest release,
  and `mobile-v*` tags do not match the TV workflow's `v*` pattern or the mobile build's `v*`
  version lookup. Only the debug variant is built for now: `:mobile:assembleRelease` fails at
  dex merge because the module and `:shared-ui` both contain `SukisuGlassSupportKt`. Release
  notes for a phone tag go in `release-notes/mobile-v<version>.md` like any other tag.

## Upstream merges

- Upstream's Jellyfin 12 SDK bump (`41657241`) is deliberately **not** taken: it drops Jellyfin
  10.10/10.11 support and renames API surface across the whole app. Revisit only when the
  household server moves to Jellyfin 12.
- Taken from upstream so far: the HDHomeRun Live TV direct-play fix (`liveStreamId` in the direct
  play URL), the `ApiRequestPager` serializer fix for artist requests, the Seerr add-server
  endless-loading fix, and the 2026-11 translations. Dependency-only bumps (AGP, nav3, DataStore)
  are skipped while the fork is still on SDK 1.7.1.
- Taken in the 13 December 2026 pass, ported by hand because the working tree carried another
  session's changes: remembered subtitles (`#2229` — the subtitle series choice was read as the
  *audio* one in both `PlaybackViewModel` and `StreamChoiceService`, so a chosen subtitle track
  was replaced on the next episode), hardware decoders first when reporting the maximum
  resolution (`#2024` — a software decoder that advertises more than the hardware one made the
  server transcode to a size the television cannot play), and AV1 reported only for hardware
  decoders (`#2200` — the platform's software AV1 decoder advertised support the box cannot
  play).
- Reviewed and **not** taken yet, with the reason: the DOVIInvalid direct-play switch (`#2065`,
  useful but it needs a proto field, a preference and a profile rebuild), the AVC/HEVC level
  override settings (`#2320`, same reason, larger), `#2196` (Home row cancellation conflicts with
  this fork's 60-second freshness window), the launcher-image-over-http fix (`#2162`), the URL
  intent fix (`#2354`) and the end/remaining-time fix (`#2037`) — all three touch files another
  session had open when this pass ran, so they are left for a pass on a clean tree. Translations,
  dependency bumps, card-overlay customization (`#2281`), the home filtered-library row (`#2297`)
  and the Seerr discover grid rework (`#2335`) are out of scope for this fork's glass UI.

## Request ledger and local credentials

- `docs/REQUESTS.md` is the product backlog. Every UI/UX request gets an ID and the exact wording,
  then a status (⬜ / 🟡 / ✅ / ⏸) and a note saying what was built and how it was checked. Read it
  before starting a new UI pass and update it in the same change as the work. Do not delete
  finished entries; they are the record of what a previous pass decided and why.
- `LOCAL-CREDENTIALS.md` holds the household's TMDB key, Seerr server/account and Jellyfin
  server/profile names (the Jellyfin API key can be added when available; it is not needed for the
  emulator, which is already signed in as `Main`). See **Emulator testing** for the current file
  contents, relay table and emulator state. It is ignored by `.gitignore` **and**
  `.git/info/exclude` and must never be committed, screenshotted, logged or pasted into a release.
  Deeper agent notes in this file must likewise never contain a key.

## Profiles (glass setup screen)

- The picker is a single pane anchored to the **top-right**, profiles as rows beneath each other,
  with the display title on the left. A centred sheet with a centred title had no hierarchy and
  forced a four-profile household to scroll a horizontal strip.
- `GlassUserList` caps its list at 320dp: four 60dp rows plus the 56dp Add row (306dp with the
  2dp gaps) fit a 540dp television above the server row. A fifth profile scrolls; the pane must
  never grow past the bottom edge, or the "Switch servers" row is the thing that gets cut. A cap
  at the exact content height clips the Add row by the rounding.
- Rows are not glass themselves. The pane is the material, the row is a 15dp fill on focus and a
  1.5dp rim; five stacked capsules would read as five pieces of chrome.
- `GlassType.hero` (52sp) exists for this screen. It is the only display line in the app.
- `ProfilePickerShotTest` renders the picker at 960×540 and writes `/tmp/profile_picker.png`. The
  setup screen cannot be reached on the emulator without a server, so this is the visual check.

## Home structure

- The page has labelled sections: watch rows → **For you** (My List, For You, Because you're
  watching) → **Your library** (the configured rows) → trailing discovery (Top 10, requests).
  Before this, all five discovery shelves were inserted directly under the first watch row, so
  every library row was two screens down and the page read as one undifferentiated stack.
- `HomePageContent(shelves = …)` is the For-you block; `trailingShelves = …` is the end of the
  page. `librarySectionStart` comes from the configured row list, not from the loaded rows, so a
  cold start does not label a pending Continue Watching row as "Your library".
- The section caption is a small tracked caps line, not a pill and not glass. It organises the
  shelves; it is not another object competing with them.

## Backdrop behaviour

- `BackdropService.submit()` shows the artwork **immediately** and extracts the palette
  afterwards. It used to set `imageUrl = null` for the whole 500ms extraction, so D-pad movement
  blanked the frame between cards and the background appeared not to follow focus. Never null the
  image to debounce colour work again.
- A focused item with no landscape art (a live channel, a person) **keeps the previous artwork**
  instead of clearing the frame. `submit(itemId, null)` is a no-op.
- `Backdrop()` falls back to `WholphinAmbientBackground` (`ui/theme/AmbientBackdrop.kt`) when no artwork is focused. It shows a theme-matched static 1920×1080 photo (one for each of the nine themes) with the theme palette as fallback and a top/bottom scrim; there is no zoom, drift, phase loop or frame clock. Setup (`MainContent`) shows the same photo behind server and user pickers. `BACKDROP_NONE` still draws nothing. `AmbientBackdropTest` guards the palettes.
- The palette guard is `itemId`, so a stale extraction cannot repaint a newer item's colours.

## Live TV order and search

- Live TV tabs are **Sports, Guide, Channels, DVR** (then recording folders). This fork's tuner is
  a sports tuner: every channel is a fixture and "what game is on?" is the question the page
  exists to answer. The guide is the detail view, not the landing page.
- Search combined mode draws Seerr results as a **separate shelf** (`SeerrSearchShelf`) above the
  library grid, and in the empty-library branch below the "nothing matches" sentence. Library
  types already include `TV_CHANNEL` and `LIVE_TV_PROGRAM`, so live sport is searched with
  everything else. Never merge request results into the library grid: the viewer then has to
  identify which posters they own.
- Seerr Discover de-duplicates: titles on the trending shelf are removed from the Movies/TV rows,
  and upcoming films and shows are one **Coming soon** shelf sorted by release date. The page used
  to be four views of the same catalogue.

## Guide controls

- In the guide, **OK tunes** a programme that is on now, and **hold** opens the details/record
  sheet. The sheet used to be the only path, which made every channel change two presses through
  a dialog — the wrong shape on a remote, and worse on a tuner where every channel is a live
  fixture. A programme that has not started still opens the sheet: tuning its channel would show
  whatever is on *now*, which is not what the viewer selected.
- Gaps stay unfocusable. A cell that cannot be watched must not collect D-pad presses.

## Home, as of the second overhaul

- **Home has no hero.** The 200dp focused-item pane above the rows was the reason a 540dp
  television showed exactly one row of its own library. The focused card's artwork is already the
  backdrop, and the cards already carry captions; the pane added nothing the page did not have.
  `HomePageContent` still accepts `showHeader` (default true) because the series recommendations
  page and the home-settings preview genuinely use a focused-item header — Home sets it false.
- **The discovery shelves are off Home.** My List, For You, Because you're watching, Top 10 and
  the Seerr requests rail are not part of the household's library and, per the scope rule at the
  top of this file, they do not belong above or between its rows. They remain on Search and
  Discover, where the viewer went looking for them. Do not add a discovery rail back to Home
  without a stronger reason than "it fills the page".
- The page opens on the viewer's own rows: Continue watching, Watch live, Recently added. The
  `Watch live` row is a configured `HomeRowConfig` row and already draws the tuner's live games as
  16:9 cards, so sport is one shelf from the top without a second data path.

## Home rows, December 2026 pass

- **Why Home looked empty:** `HomeFeed` consumes the watch rows, `TvPrograms` and every
  `RecentlyAdded` row into the lead, ON NOW, Keep going and New shelves. Under the default
  settings no library row was left to draw below them, so Home showed one section.
- `HomeSettingsService.withUsefulRows` appends real library rows without repeating configured
  ones: **Recently released** and **Suggestions** for Movies and Shows, **Genres** for Movies, and
  **Favorite** rows for MOVIE / SERIES. Empty rows are hidden by the page, so they cost nothing.
- `SUPPORTED_HOME_PAGE_SETTINGS_VERSION` is 2. v1 settings are migrated on load from any source
  (`loadFromLocal` and `migrateSettings` in `fetchSettingsFor`), and saved back for LOCAL and
  SERVER_PROFILE. Keep the migration when adding row types.
- Home now wires the discovery shelves back in: TMDB **Because you're watching**
  (`TmdbHomeShelf`), the Seerr requests rail (`SeerrRequestShelf`, only when
  `preferences.seerrEnabled`) and TMDB Top 10 (`TmdbTopTenShelf`), each hidden while its state is
  not `Ready`. `HomePage` refreshes them on `LifecycleStartEffect(seerrEnabled)`.

## Backdrops follow focus everywhere

- `CollectionFolderView` gated its focus submission on `viewOptions.showBackdrop`, which defaults
  to **false**: every library grid (Movies, Shows, music) therefore kept the previous page's art
  while the D-pad moved across its posters. In glass mode the grid now always submits the focused
  item. The switch still exists for the classic layouts, where a backdrop behind an opaque page
  was a per-library taste question.

## Settings: two panes in glass

- Glass settings is a **rail plus a detail list**, not one long column. `PreferencesContent` keeps
  its single list for classic, but when glass is on it renders `SettingsRail` (the group titles)
  and composes only the selected group's rows. The sheet widened from 74% to 84% because the rail
  is 198dp of fixed width.
- Focus starts on the rail so the first press can choose a section; Right walks into the rows.
  Switching sections scrolls the detail list to the top — without that, the second section opened
  at the previous section's scroll offset.
- The identity header (title, profile, version, hairline) spans both panes.

## Seerr Discover, second pass

- No page hero. A compact title and one-line subtitle say where the viewer is; the shelves are
  the page. The old header was a half-screen pane that only filled when a poster was focused.
- The order is Trending, Movies, Shows, Coming soon, then **Browse by genre** under its own
  caption at the end. The genre browsers are a browsing aid, not the lead.
- `ROW_GENRES_TV` read `state.movieGenres`; focusing a television genre looked up a film genre
  with the same index. It reads `state.tvGenres` now.

## Live TV: the band above the tabs

- `TabbedPage` takes an optional `header` slot. Live TV passes `LiveTvHeader`, which reports the
  live game count (a red chip) and the next kickoff on every tab — guide, channels and DVR alike.
  A viewer opening Live TV should not have to open a schedule to learn whether a game is on.
- The duplicate "Sports" heading inside the Sports tab is gone; the band carries the page title
  and the count once.
- A live feature card carries a thin red elapsed-time rule under its copy, matching the progress
  the guide cells already draw. A live game is a length, not just a state.

## Live TV filters

- The band above the tabs carries two toggle chips: **Favourites** and **Sports only**. They are
  not per-tab state: one filter applies to the guide, the channel grid and the sports board at
  once, so switching tabs can never silently change which channels are being described.
- Selected uses the white-fill/dark-type signal the bar uses for the current page. Focus is a
  dark rim, never a lighter fill: a white chip with a white focus ring is indistinguishable from
  a white chip.
- "Sports only" is built from the guide's own `ProgramCategory.SPORTS` programmes, so it appears
  only once listings exist. Before then the chip would filter to nothing, which reads as a broken
  page rather than as an empty category.
- Each surface has a filter-aware empty state ("No channels match these filters", "No favourite
  channels have games on") instead of the tuner-missing messages. Sending a viewer to refresh a
  guide that is working is worse than saying the filter matched nothing.

## Pruning pass, settings and discovery

- Settings reads in the order a household asks: **Profile** (who is signed in, home layout,
  language), **Interface** (theme, glass, logos, backdrop, top bar), **Playback** (skips, subtitle
  style, theme music, screensaver), **Next up**, **Discovery** (Seerr,
  TMDB), **About**, **More**. The old `User Profile Settings` group was a junk drawer that mixed a
  subtitle style with a PIN; nothing in the new order is in two groups at once.
- The update card and the server-version warning only appear at the top of **About**. They describe
  the build, and repeating them above Profile, Playback and Discovery made every section look like
  it had the same first row.
- One update action, not two: the About group's `Update` row was removed because the install card
  directly above it does the same thing more legibly.
- **Discover** has no Trending shelf. Trending films lead the Movies row and trending shows lead
  the TV row, de-duplicated by id, so each medium has one heading and no poster is shown twice.
  Splitting them into three rails was the redundancy the page never needed.

## Live TV opens before its recordings do

- `CollectionFolderLiveTv` used to wrap the whole page in `when (folders)`: a spinner until
  `getRecordingFolders` answered, and an error page if it failed. That made a shortcut to the
  recordings gate the sports board, the guide and the channels — the three views this tuner
  exists for. The folders now append their tabs when they arrive; a failed call costs the
  shortcut and nothing else.
- The band's filters gained **Live now** beside Favourites and Sports only. It is built from the
  fixtures airing at this moment, so it answers "where is the game that is on" rather than
  "which channels ever show sport". The chip only exists while something is live, and the filter
  clears itself when the last game ends: a chip that can only show an empty list is a trap.
- On the sports board a live-only filter with no fixture says "No games are on right now" — an
  answer, not a guide that failed to load.

## Landing on the shelf, not the suggestion rail

- Movies and Shows open on **Library**. `TabbedPage` now takes an `initialTabIndex`, used only
  when the profile has never chosen a tab; a remembered tab still wins. Opening a library on
  Jellyfin's recommendation rail put a curated shelf between the viewer and the films they own,
  and on a small library that rail can be empty — a blank page with the real shelf one tab away.
  The tab order is unchanged, so a remembered index still means the same tab.
- The library header no longer carries a **random** disc. It sat beside Shuffle and did the slower
  half of the same job (open one random title's page instead of starting it), costing a focus
  stop and a sixth control in a row whose job is "start something from here". Shuffle remains.
- Favorites remembers the position in each type's grid. Switching Movies → Series → Movies used
  to drop the viewer at the first favourite again, because every tab was composed at position 0.

## The episode page and the next-up card

- `EpisodeDetails` is a pane now, like a movie and a series: `GlassPanel(scrim = 1f)` at 66% holds
  the series name, episode name, quick details, description **and** the play row. It was the last
  detail page drawing copy straight onto the backdrop, and it is the detail page a viewer opens
  most often from a season list. The classic layout keeps its full-width column and its
  `HeaderUtils.topPadding`.
- The end-of-episode `NextUpEpisode` card sits over **video**, where there is nothing to refract.
  It therefore uses the player's smoked tint (62% black, 16dp corners) rather than the theme's
  opaque elevation surface, and white ink rather than the glass theme's dark `onSurface` — dark
  type on the smoked slab was invisible. `NextUpCard` takes the same ink so the countdown and the
  play glyph match the copy beside them.

## Bug reports

- The recorder is a **toggle**, not a form: one press starts a MediaProjection recording, the
  next stops it, packs the clip, the app's logcat and the device details into one zip, and
  uploads it. A television remote has no debug menu, but it has spare keys: a key remapper can
  send `com.github.damontecres.wholphin.BUG_REPORT_TOGGLE` and the viewer gets a dedicated button.
  The receiver opens `MainActivity` on the first press (Android always asks for the projection
  grant in front of the user) and stops the service directly on the second.
- The zip goes to a shared `bug-reports` GitHub release, uploaded as a release asset. Issues
  cannot carry a fifty-megabyte clip; release assets are the one binary endpoint a fine-grained
  token reaches with `contents: write` alone. `gh release download bug-reports` collects them.
- The token is the viewer's own fine-grained token, stored in the app's private preferences and
  never in source, resources or BuildConfig. A token in an APK is a token everybody has. The
  repository defaults to `FrenchToast-i/BetterWholphin`; with no token (or auto-upload off) the
  zip stays in `cache/bug_reports` and the settings page can share it.
- The service must be a foreground service of type `mediaProjection` and call `startForeground`
  **before** `getMediaProjection`, or Android 14 throws. The clip is 1280-wide H.264 at 4 Mbps:
  legible UI text at ten feet, small enough for a domestic upload.
- Failing to upload never loses the report: the zip remains on disk and the status says why.
- The page lives at More → Bug reports; it also shows the last report and a share action.

## Unified discovery, stream handoff and action rows

- **One detail page for discovery.** With Seerr active (and `seerrEnabled` on in the profile),
  selecting any TMDB poster opens the Seerr detail page via `TmdbRequestViewModel.open()`
  instead of `TmdbDetailDialog`. Navigation uses the TMDB data on the poster at once (no status
  call before navigating); the page reads Seerr itself. The custom dialog is only the fallback when
  Seerr is off or not connected. Seerr movie/series pages carry the My List bookmark
  (`fa_bookmark`) and show Play / Go to when the title is owned.
- **Request, then Stream, then Play.** The Seerr detail action row draws Request as the lit action
  while UNKNOWN, plus a quieter secondary Stream button when a stream server URL is configured.
  Submitting a request sets `SeerrAvailability.PENDING` immediately, before the network call, so
  the main button becomes Stream; a failed request reverts on refresh, and a lagging server keeps
  PENDING until polling confirms. Availability also falls back to the viewer's own requests when
  media status is UNKNOWN. Both `DiscoverMovieViewModel` and `DiscoverSeriesViewModel` poll every
  5 s (`REQUEST_STATUS_POLL_MS` in `DiscoverUtils.kt`) and switch the primary button to Play / Go to
  when Seerr reports AVAILABLE. A series streams its first regular episode, or the first episode of
  the requested season while in flight (`toStreamTmdbItem(preferredSeason)`); movies stream with
  `followLibrary = true`, so `PlaybackViewModel` hands over to the library copy once it lands.
- **Action rows must not hop.** Never call `bringIntoView()` from each button's `onFocusChanged`:
  moving sideways re-centres the tall header on every press. Put `Modifier.onFocusEnter` on the
  row (after `focusGroup()`) instead; it fires only when focus enters the row from outside. Applied
  to `MovieDetails`, `SeriesDetails`, `SeriesOverviewContent`, `DiscoverMovieDetails`,
  `DiscoverSeriesDetails`, `EpisodeDetails`, `AlbumDetailsPage` and `ArtistDetailsPage`.
- **Discovery data must fail loudly, never crash.** Seerr calls from shelves and background
  jobs catch their own errors: a failed similar/recommended rail is empty, a failed Seerr search
  is a `SearchResult.Error` (with a clear line, and cancelled when the query changes), and a
  rejected request reverts the optimistic Pending button and toasts `tmdb_request_failed`.
  `TmdbService.trending()` caches a successful answer for five minutes per key so Home and
  Search share one call; failures are never cached.
