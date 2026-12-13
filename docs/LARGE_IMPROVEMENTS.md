# BetterWholphin: large improvements

Reviewed 13 December 2026 as a household user, not as a developer.

- Server: Jellyfin 12.4.0, 48 Live TV channels, 2,318 guide programmes, 63 sport fixtures, normal Movies/Shows/Music libraries.
- Client: debug build `1.15.0-3-g70f3d0e` (versionCode 76) on a 1080p Android TV emulator.
- Used: Home, Live TV guide, Sports, live playback (including the transcoding fallback), player deck, Games strip and in-player channel switching.
- Not tested: VOD playback, search, subtitle/audio tracks, recording/DVR, watch party, glass mode, multi-user.

The tuner in this test carries some 48-hour filler programmes ("NFL GameDay", "NFL RedZone"). That is unusual, but the app must handle placeholders and long programmes, and it exposed real problems.

The numbering is the order I would take. The first four are the large moves; the rest are fixes worth doing on the way.

## 1. Make live TV surfable with Channel Up/Down

| | |
|---|---|
| **Observed** | In a live channel, Channel Up/Down only move through the sports Games list. On a normal channel they do nothing. Changing channel means going Back to the guide and picking another row. |
| **Why it is large** | Channel surfing is the basic live TV interaction, and this household has 48 channels. The hard path already exists: `PlaybackViewModel.switchToChannel()` tunes a channel without tearing down the player, and it carries the transcoding decision. It is only wired to the sports list. |
| **Evidence** | `PlaybackPage.kt`: `onChannelStep` calls `LiveGameSwitch.neighbour(viewModel.liveGames.value, ...)`. `PlaybackViewModel.refreshLiveGames()` requests `GetProgramsDto(isSports = true, ...)`. A normal channel has no entries, so the key is not handled. |
| **Fix** | When a TV channel starts, load the tuner's ordered channel list once. Map Channel Up/Down to the previous/next channel and call the existing `switchToChannel`. Show a 2–3 second banner with number, name, now/next. Keep the Games strip for sport, but let a normal channel step through channels. |
| **Owner** | A small shared `LiveTvChannelCache`/service used by `LiveTvViewModel` and the player. Do not fetch 48 channels on every tune. |
| **Size** | Medium. One player path plus a neighbour policy and tests for the ends. |

## 2. Put live scores next to the fixture

| | |
|---|---|
| **Observed** | The Sports page names the fixture, channel and time, but not the score. The viewer must tune to each game to know what is happening. |
| **Why it is large** | A sports-first viewer opens a sports page to answer "who is winning?" before choosing a game. The page currently answers "what is on?", which the guide already does. This is the largest missing feature on the app's second main surface. |
| **Evidence** | `LiveTvSportsPage` and `SportsGuide` draw title/time/channel/art only. `BaseItemDto` has no score field, and the app has no scoreboard service. The test server showed four live games and no score anywhere. |
| **Fix** | Add a `ScoreboardService` with a 30-second cache and a provider adapter (for example ESPN's public scoreboard JSON, after confirming terms and coverage). Match by league, a date window and normalised team names; no confident match means no score. Show score, period/clock and "Final" on the feature card, live cards and Games strip. Add a compact score bug in the player for the tuned game. Start with NFL, NBA, NCAAF and NCAAB. |
| **Risk** | Team-name mapping and provider reliability. Do a mapping spike on real fixtures before the UI work. |
| **Size** | Large. New service, mapping tests, three surfaces. |

## 3. Recording and "watch from start" are hidden

| | |
|---|---|
| **Observed** | Recording exists, but only through a long-press on a fixture or guide row, which opens the programme dialog. The player deck has no Record action (the deck is hand, settings, prev, rewind, pause, forward, next, CC, audio, clock). There is no "watch from start" action on a live channel. |
| **Why it is large** | A sports household records games, and a viewer joining a game late wants to start from the beginning. Both are core to a sports tuner. Recording is not discoverable, and a recording cannot be started from the screen where the game is playing. |
| **Evidence** | `SportsGuide.kt` wires `onLongClickProgram` to the programme dialog; `ProgramDialog` has Record and Record series. The player deck's action list has no Record. `tuneChannel` starts playback at position 0, which is the live edge, not the programme start. |
| **Fix** | Add a one-press Record on the Sports feature card, a Record action in the player deck, and visible recording state. Add "Watch from start" when the tuner/DVR supports it; hide it otherwise. Test the DVR path before building on it. |
| **Size** | Medium–large. Depends on tuner DVR support; the record action is small, start-over needs a server capability check. |

## 4. Lead with the actual game, not a 48-hour filler

| | |
|---|---|
| **Observed** | At 11:08 the Sports feature card was "NFL GameDay", a 48-hour placeholder from Saturday 6 PM to Monday 6 PM, with blank art and "30h 52m left". The real live games (Alcorn State at Florida Gulf Coast, Western Carolina at Virginia) were in "Also live" below. Home's hero and "On now" rail have the same bias. |
| **Why it is large** | The page and the home lead exist to surface what is worth watching now. A placeholder that started earliest wins, and the actual game is pushed down. |
| **Evidence** | `SportsGuide.kt`: `val featured = onNow.firstOrNull() ?: later.firstOrNull()`. `sportPrograms` is ordered by start, so the 48-hour filler is first. `HomeFeed.kt`: `val leadLive = live.firstOrNull()`. |
| **Fix** | Add a pure `SportsFeaturePolicy.pick(live, now)`: prefer live programmes with a bounded duration (for example 6 hours or less), then the most recent start; fall back to the first live item. For Home, rank bounded live items first but do not hard-filter: a 24-hour news or weather channel is legitimate. Keep long placeholders in the guide and in "Also live". |
| **Size** | Small policy plus tests. High visible value. |

## 5. The guide can fetch the same range twice on a cold open

| | |
|---|---|
| **Observed** | On the first cold open, the guide painted 10 channels, then the focus callback queued a full 48-channel fetch while the init full fetch was also running. The duplicate was caused by two focus callbacks at 11:03:38.227 and .229; the second ran alongside the init request. |
| **What it costs** | One extra 874-programme request and mutex time. It does not blank the page or stall the viewer: the guide was complete at 11:03:43, and the duplicate ran 11:03:43–11:03:47. It doubles the server work for that open and can delay the next queued guide fetch. Observed once, not on every open; it is a timing race when focus lands before the full fetch. |
| **Cause** | `init()` loads 0..<10, sets `loading = Success`, then queues the full 0..<48 fetch. `onFocusChannel` sees `fetchedRange = 0..9`; its `newFetchRange = 0..47` is not within that, so it queues another full fetch. The mutex serialises the requests but does not deduplicate them. |
| **Fix** | Mark the in-flight range before starting the full fetch; set a debounce, because focus fires twice. In `onFocusChannel`, do nothing when the requested range is covered by loaded or in-flight data. Extract `LiveTvRangePolicy.shouldFetch(loaded, inFlight, requested)` and test the ranges from the log. Update the fetched range only when a fetch completes. |
| **Size** | Small. |

## 6. Home re-queries every row on every return

| | |
|---|---|
| **Observed** | Eight `Starting loadHomeRows` passes in 12 minutes, including pairs 33 seconds and 4 minutes apart. Every return to Home runs all row queries again. |
| **What it costs** | Server load and redundant requests. The page does not blank or flicker: `loadHomeRows` sets `refresh = true` and keeps the existing rows while each one updates in place. |
| **Cause** | `HomePage` calls `init()` on lifecycle start; `HomeViewModel` starts a new load job when the previous one is idle. There is no freshness window and no row-level reuse. |
| **Fix** | Add a short stale-while-revalidate window (60–120 seconds). On return from playback, refresh only the watch rows (resume/next up). Keep the existing independent row loading. Put the policy in `HomeViewModel.loadHomeRows`/`HomeDataService` with a row-category API; do not duplicate row logic in the page. |
| **Size** | Medium. A row policy and tests. |

## Smaller, but real

- **Time formatting for long and cross-day programmes.** A 48-hour programme reads "6:00 PM – 6:00 PM"; the Games strip reads "1849m left". Include the date when a range crosses days, and format durations over 90 minutes as hours and minutes. One shared formatter for Home, Sports, guide and the Games strip, with tests.
- **The live transcoding gate.** The observed tuner channel needed transcoding (audio codec). With "Allow transcoding" off, the first guide tune landed on "Can't play this title" until "Play with transcoding" was pressed. In-player switches carry the decision; a new guide tune does not. Consider a live-TV-scoped "allow transcoding for channels" prompt, remembered per device, or an automatic fallback with a toast. Do not change the file-playback default.
- **The guide cache is only fresh for 90 seconds.** After that, visiting Sports or Live TV fetches the full 48 hours again. The UI paints cached data while refreshing, but the server load is high. A 5–10 minute freshness, or refreshing only the visible window/current programmes, would cut this.
- **Tuning feedback is a bare spinner.** The observed live switch started at 11:10:28, first segments at 11:10:53, picture about 11:11:08. Some of that is server-side, but the player should show the channel name and "Tuning…" and allow Back to the previous game. The Games strip stays visible, which helps; the spinner alone looks stuck.

## What already works well

- Home hierarchy, hero and independent rows that let the page paint early.
- Guide density, channel logos, filter disk and half-hour ruler.
- Sports layout (feature, Also live, one row per day), live/upcoming counts and the Games strip.
- In-player switching without a page teardown; transcoding fallback; resume, Next Up and skip segments.

## Limits

VOD playback, search, subtitles/audio tracks, recording and glass mode were not exercised. The tuner's 48-hour placeholders are unusual; a real tuner may use different fillers. The score finding is a gap, not a measured failure: the app has no score feature to fail. The recording and start-over recommendation needs a DVR test before it is scheduled.
