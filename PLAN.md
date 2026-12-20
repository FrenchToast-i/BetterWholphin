# Where this build stands

v1.20.0 (December 2026) is ready: Liquid Glass home and motion, animated per-theme ambient
backgrounds (merged from `ambient-themes`), the Watch multiple chooser / 2×2 and 3×3 game wall
from the previous two commits, the Look selector (Classic / Expressive / Glass), Expressive
contrast, the Expressive home, spine and Live TV hub, and the Control Room settings layout.

Removed in this round: fake On air virtual channels, the Tonight page, the finish-line bedtime
pill, the Bedtime preference and its "At bedtime" sleep timer option, the Evening settings group
(screensaver moved to Playback / Watch), Play something (bar disc and spine row; `Surprise*`)
and the top-bar live-game capsule with its drawer and spine rows (`LiveSportsPick`). For You and
`TasteProfileService` stay. `bedtime_minutes` (proto 21) and `hide_shuffle` (proto 6) are
reserved.

Checks and known gaps for this release are in `release-notes/v1.20.0.md`.
