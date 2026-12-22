# Material 3 Expressive UI and motion

Material 3 Expressive is a user-facing toggle, like Liquid Glass.

- Settings -> Interface -> **Material 3 Expressive** turns it on for the profile.
- The two looks are exclusive. Turn on Material 3 Expressive and Liquid Glass turns off;
  turn on Liquid Glass and Material 3 Expressive turns off.
- With both toggles off, the app keeps its original classic Material 3 look.
- Storage: profile preference `AccountPreferences.materialExpressive` (overrides the device
  fallback `InterfacePreferences.material_expressive = 24`). `UserPreferences.expressiveUi`
  is `!liquidGlass && materialExpressive`; Liquid Glass wins when an older store has both.
- `LocalMaterialExpressive` (default `false`) gates every Expressive surface, shape, font,
  motion and loader. `WholphinTheme(liquidGlass, materialExpressive)` picks the motion
  scheme, type and shape scale for the active mode.

Liquid Glass keeps its own design system. Classic with the toggle off keeps the original
baseline shapes, typography and animations; every Expressive path is gated by
`LocalMaterialExpressive.current`.

## Library stack

| Need | Library | Version |
| --- | --- | --- |
| Expressive theme, motion scheme, shapes, loaders | `androidx.compose.material3:material3` (via Compose BOM) | BOM `2026.12.00` (material3 1.5.0) |
| TV surfaces, cards, lists, focus | `androidx.tv:tv-material` | 1.1.0 |
| Material shape morphing | `androidx.graphics:graphics-shapes` | 1.1.0 |
| Variable UI font | Roboto Flex (`res/font/roboto_flex.ttf`) | OFL, license in `app/src/main/assets/font-roboto/` |
| Skeleton shimmer | `com.valentinilk.shimmer:compose-shimmer` | 1.5.0 |

Material 3 Expressive needs `minSdk 24` and Compose 1.13 (`compileSdk 37.2`).
TV Material 1.1.0 has no `MotionScheme` or `MaterialExpressiveTheme`, so `WholphinTheme`
provides `MaterialExpressiveTheme` for color/typography/shapes/motion, then the TV
`MaterialTheme` for TV components. Both read the same `ExpressiveTokens`.

## Motion

`ui/theme/Expressive.kt` exposes:

- `LocalMotionScheme`: the official `MotionScheme.expressive()` when Material 3 Expressive
  is on, `MotionScheme.standard()` otherwise. Use `LocalMotionScheme.current` for custom
  springs.
- `expressiveSpatialSpec()` / `expressiveSlowSpatialSpec()`: spatial springs (scale, size,
  position, expand/shrink).
- `expressiveEffectsSpec()`: effects spring (color, alpha, fade).
- `Modifier.expressiveScale(...)`: spring focus/press scale on a `MutableInteractionSource`.
  TV components use their own tween focus scale, so callers disable that built-in scale and
  apply this on the same interaction source.
- `Modifier.expressiveAnimateItem(scope, keepClassicAnimation = false)`: Lazy list item
  enter/exit fades and placement springs when the toggle is on; leaves the list unchanged when
  off unless `keepClassicAnimation = true` (rows that already animated in classic keep
  `animateItem()`).
- `Modifier.expressiveEnter(...)`: spring scale/alpha entrance for dialogs and panes.
- `LocalReduceMotion` / `rememberReduceMotion()`: reads
  `Settings.Global.ANIMATOR_DURATION_SCALE`. When it is 0, looping marks (`LivePulseDot`,
  `LiveMaterialShape`) do not create their infinite transition and draw a still frame;
  `expressiveEnter` and the shimmer also skip their animation.

Expressive Home's Stage keeps its gentle loops (decor shape turn, record spin, aperture Ken
Burns, live slate turn/breathe, portal art, live arcs, empty state and `MarqueeSkeleton` pulse).
R-018 briefly froze them and R-019 restored them; the focus light sweep (`FocusSheenOverlay`)
stays removed.

Where the motion lives (all gated by `LocalMaterialExpressive`):

- Cards: 20dp corner radius, 1.07/0.96 spring focus scale, tonal focus border, no glow.
- Buttons, tabs and list rows: spring focus/press scale; tabs are tonal pills instead of
  underlines; preference rows use tonal focus fills and a spring row scale (built-in tween
  scale disabled).
- Focusable text and chips (`OverviewText`, `TitleValueText`, `VideoStreamDetails`):
  animated tonal focus fill, pill/card shapes and spring scale.
- Home feed and list screens: `expressiveAnimateItem` for item enter/exit and placement;
  live marks use `LiveMaterialShape` (Material `Morph` between `Circle` and `Sunny`).
- Expand/collapse surfaces (`CollectionFolderGrid`, `CollectionFolderList`,
  `CollectionFolderView`, `NavDrawer`, `SeriesOverviewContent`, `DiscoverGridHeader`):
  spatial expand/shrink with effects fades; header content also springs.
- Screens and overlays: page entrances (`SubtitlePreferencesContent`,
  `UserProfilePreferencesPage`), `PersonPage`/`SeriesDetails`/`SlideshowPage`/`NowPlayingPage`
  visibility, `AppScreensaver` fades, `Backdrop` colour wash, `CollectionDetails` header
  transition (with `SharedTransitionLayout` bounds using the same specs),
  `SwitchServerContent` message slide, `SetPinFlow` step slide and `ChoicePreference`,
  `MultiChoicePreference`, `ComposablePreference` dialog visibility.
- Playback: springs for overlay fade/slide, seek-bar and slider focus growth, play/pause icon
  cross-fade, bottom dialog and next-up panel entrance, trickplay badge pill, channel guide
  card shape/scale, lyrics line glide.
- Music: album cover panel shape, now-playing track card shape.
- Live TV: DVR and channel-browser cards take tonal focus colors, card shapes and spring
  scales; guide image clips and controls use the card shape.
- Dialogs and menus: 28dp panel shape with spring entrance (`Dialogs`, `GlassDialog`,
  `GlassMenuDialog`, `GlassMenuSheet`, `StringInputDialog`, `QuickConnectDialog`,
  `PlaybackDialog`, `NextUpEpisode`).
- Navigation drawer: spring width and content-size animation.
- Multi-view wall: card-shaped tiles, accent focus border, spring tile scale, expressive
  loader and connecting pill shape.
- Kids: status panel and PBS show loaders switch to `LoadingIndicator`.
- Update installer: determinate download uses `CircularWavyProgressIndicator`; release notes
  and action panels use 28dp shapes with spring entrances.
- Live TV and sports: guide boards, programme cells, channel cards, DVR rows, On air and the
  sports header/live badge use tonal surfaces, card/pill shapes, theme colours and spring marks.
  The dense guide keeps its original layout on classic and glass, while M3E uses the spacious
  board.
- Setup and navigation: server/user cards, switch-server and switch-user panes, PIN dots,
  Android drawer sheets/rows and RGB/login text use expressive shapes, tonal focus and motion.
- Discover/Requests/Search: Discover and Requests headers, Search page insets and the empty
  requests state have explicit M3E paths. Shared cards, tabs, fields and buttons carry the rest.
- Settings: grouped tonal cards with hairline borders and chevrons, floating rounded settings
  sheet with spring entrance, animated removed-row lists and M3E row defaults.
- Music/playback/slideshow: album and artist art, transport keys, queue/chapter/subtitle rows,
  seek previews, sliders, skip marks and the now-playing cover use M3E shapes, colours and
  spring motion.
- Home: M3E typography roles replace glass type, cards get spring focus scales, and lead tiles,
  shelf copy and skeleton shapes use expressive tokens.
- Screensaver/dream: the dream service now resolves the profile expressive toggle (with glass
  still winning when both are set) as well as the device fallback.

## Tests

- `ExpressiveUiTest`: the active-look rule (`!liquidGlass && materialExpressive`).
- `ExpressiveShotTest`: renders Material 3 Expressive, classic toggle-off and Liquid Glass at
  TV size to catch collapsed compositions.

## Loaders

- `CircularProgress` wraps the official `LoadingIndicator`; the remaining direct spinners
  (`KidsPage`, `PbsShowPage`, `MultiViewPage`) use `LoadingIndicator` when the toggle is on.
- `LoadingGlyph` wraps `ContainedLoadingIndicator` and is used by `LoadingPage` and
  `DelayedLoadingPage`.
- `InstallUpdatePage` uses `CircularWavyProgressIndicator` for determinate downloads.
- `LoadingRow` uses shimmering poster skeletons while rows load (compose-shimmer); reduced
  motion draws them still.
- Live marks use `Morph` from `androidx.graphics.shapes` (built from Material3
  `MaterialShapes.Circle` and `MaterialShapes.Sunny`) through `MorphingMaterialShape` and
  `LiveMaterialShape`.

## Font and shapes

Roboto Flex is bundled twice through `FontVariation.Settings` (width 100 and width 112
expanded). Classic typography (`ExpressiveMaterialTypography`, `ExpressiveTvTypography`) uses
Roboto Flex; glass keeps Inter (`GlassMaterialTypography` / existing glass type).
`ExpressiveTvShapes` and `ExpressiveMaterialShapes` map the rounder Expressive corner scale
(8/12/16/20/28dp) into the TV and Compose Material themes.

## Adding more

1. Read `LocalMaterialExpressive.current` and keep a baseline branch for every change so
   classic (toggle off) and Liquid Glass stay untouched. Glass paths stay as they are.
2. Prefer `expressiveSpatialSpec()` for scale/size/position and `expressiveEffectsSpec()` for
   color/alpha. Avoid layout-phase loops; use `graphicsLayer`/draw phase. Resolve specs into
   locals before non-composable lambdas such as `transitionSpec`.
3. For TV Cards/Buttons/rows, disable the built-in tween scale and pass the same interaction
   source to `Modifier.expressiveScale(...)`.
4. Use `ExpressiveTokens` (radii, scales, shapes) and `Modifier.expressiveAnimateItem(this)`
   instead of new literals or bare `animateItem()`.
5. Use official indicators (`LoadingIndicator`, `ContainedLoadingIndicator`,
   `CircularWavyProgressIndicator`, `MaterialShapes`) before writing new drawing code.
