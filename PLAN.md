# Where this build stands

The code compiles and its unit tests pass (`:app:assembleDefaultDebug`, the FocusPaths, TmdbRequest,
FinishLinePlanner and ChristmasMode suites). **Nothing was viewed on a device.** The emulator has no
network to the PC's servers, so the Snowfall band, the holiday shelf, the finish line and the
Stream pill were checked by compile and tests only.

Not committed or released. Say the word and I will commit, tag (e.g. `v1.11.0`) and let the
release workflow publish the APKs.

## Done in this round

1. **Tonight removed.** Page, service, planner, its test, the moon disc and its bar stop are gone.
   Its On Air half is now a real destination, "On air" (`fa_tv`), the first nav drawer item.
   Bedtime stays, under a settings group now called "Evening", and feeds two things:
2. **Finish line.** The movie page says "Ends at 11:05 · before bed" / "20m over · until 11:50",
   from `FinishLinePlanner` (pure, tested) and the runtime already on the item.
3. **Christmas, all in.**
   - Palette: `CHRISTMAS` theme, holly-red watched ticks.
   - Home: snow band with the greeting on it (season is Dec 1 – Jan 6; named on Christmas Eve,
     Christmas Day, New Year's Eve and New Year's Day), shown only in the Christmas theme.
   - Shelf: "Happy holidays" gathers the library's own Holiday/Christmas-genre films above Keep
     Going. It follows the library, and is silent when there are fewer than four.
4. **Stream pill.** The dialog drew it from a flag that a failed lookup cleared, so it vanished
   exactly when you wanted to retry. It now keys on the title's state only, and a test pins that.
5. PBS playback and Kids load speed were fixed earlier in this round (see the previous message).

## The Stream button on your TV

I could not reproduce it on your hardware. The app's side had the vanishing bug above, now fixed.
If it is still missing after installing this build, the other suspects are, in order: the stream
server address in Settings (a blank address means the feature is off), Seerr reporting the title
as Available with an id (then the dialog shows "Open in library" instead), and the Apple TV /
Android TV build you installed not yet having the fix. Install this debug APK, open a title that
is not in your library, and tell me what the dialog shows.

## Ideas that need your pick (each is a build of its own)

1. **Shelf that talks to the watch row.** Jellyfin reports `NextUp` on the *series*, and the
   detail page already knows the next episode's runtime. The finish line could also sit on the
   Play button of Keep Going cards, so you see the deadline before opening anything. Small, and
   directly on the path you use every evening.
2. **"Waiting for you" on the home lead.** When three series have new episodes and nothing is
   mid-watch, lead with "3 shows have new episodes" and one button per show. Stops the app
   recommending something new when the honest answer is the show you were in the middle of.
3. **Streamystats suggestions.** The server has play history across the household. A pure
   ranker (`SuggestionRanker`) fed by `/api/stats` could answer "what the household likes that
   you have not played", which For You cannot: For You only sees this profile. I have not built
   an HTTP client for it, because I do not know your instance's shape — send me one JSON response
   from the server and I will make the client match instead of guessing.
4. **Sports board first, always.** The sports page could remember the last team you opened and pin
   its game to the top on the next visit in the same week.
5. **Jump to the next thing.** A "Next" key on the remote during playback that starts the next
   episode immediately, bypassing the countdown, for people who already know.
6. **Owned-only nav.** A one-switch "living room mode" that hides Discover, requests and the
   watchlist shelves, leaving Home, libraries, Live TV and Sports. Matches the app's stated
   purpose and removes the parts of the UI that are not for watching.
7. **Kids page night mode.** The Kids page after 19:30 defaults to calmer shows (an episode
   runtime under 20 minutes) instead of the usual grid.

## Running several tasks at once (Freebuff)

The work here is mostly in the same handful of files, so parallel sessions are only worth it when
the tasks touch **different** areas. What works in Freebuff:

- **Worktrees.** `git worktree add ../bw-<name> -b <name>` per task. Gradle is slow enough that
  two builds in the same folder will fight; separate worktrees also keep the two diffs readable.
  Each worktree needs its own `local.properties`.
- **Separate sessions per worktree.** Start one chat per worktree and say in the first message:
  "You own `<files>`; change nothing else; report files changed and the command you checked
  with." That is the same brief I give to sub-agents, and it is what stops two sessions editing
  `HomeRenovated.kt` at once.
- **Groups that never collide:** (a) Home layout and shelves, (b) detail pages and headers,
  (c) settings and preferences, (d) playback and player, (e) Live TV and sports, (f) strings and
  translations. Run at most 3 builds at a time on one machine.
- **One merge session** at the end: merge in the order above, then one `assembleDefaultDebug` and
  one test run. Do not run the full test suite in every worktree — it is the slowest part of the
  loop.
