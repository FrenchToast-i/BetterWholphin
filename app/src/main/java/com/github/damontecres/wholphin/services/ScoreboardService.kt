package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import okhttp3.Request
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Scores for the fixtures the tuner already carries.
 *
 * Jellyfin knows a game is on; it does not know the score. This service asks ESPN's public
 * scoreboard for the day and matches the answer to a programme title by team name. A title that
 * cannot be matched with confidence gets no score, which is the honest answer for a tuner that
 * names its channels after the fixture just as often as it names the teams.
 *
 * Every failure is quiet. A television that cannot reach ESPN still shows the game, the time and
 * the channel.
 */
@Singleton
class ScoreboardService
    @Inject
    constructor(
        @param:StandardOkHttpClient private val client: OkHttpClient,
    ) {
        data class TeamScore(
            val name: String,
            val abbreviation: String,
            val score: Int?,
        )

        data class GameScore(
            val home: TeamScore,
            val away: TeamScore,
            /** "Q3 4:12", "Final", "7:30 PM" as the provider words it. */
            val detail: String,
            val isLive: Boolean,
            val isFinal: Boolean,
            /** The local day the provider scheduled the game, for fixture matching. */
            val day: LocalDate? = null,
        ) {
            fun line(): String {
                val scores = "${away.abbreviation} ${away.score ?: "-"} – ${home.abbreviation} ${home.score ?: "-"}"
                return when {
                    isFinal -> "Final · $scores"
                    home.score != null || away.score != null -> "$scores · $detail"
                    // Before kickoff the provider has no score. Its own start time is the useful
                    // line, not "- – -".
                    else -> detail
                }
            }
        }

        private val _games = MutableStateFlow<List<GameScore>>(emptyList())
        val games: StateFlow<List<GameScore>> = _games.asStateFlow()

        private val mutex = Mutex()
        private var loadedAtMs = 0L

        suspend fun refreshIfStale(
            maxAgeMs: Long = FRESH_MS,
        ): List<GameScore> {
            if (System.currentTimeMillis() - loadedAtMs < maxAgeMs) return _games.value
            return refresh()
        }

        suspend fun refresh(): List<GameScore> =
            withContext(WholphinDispatchers.IO) {
                mutex.withLock {
                    val games =
                        LEAGUES
                            .flatMap { league ->
                                runCatching { fetchLeague(league) }
                                    .onFailure { Timber.d("Scoreboard %s unavailable", league) }
                                    .getOrDefault(emptyList())
                            }
                    loadedAtMs = System.currentTimeMillis()
                    _games.value = games
                    games
                }
            }

        private fun fetchLeague(league: String): List<GameScore> {
            val request =
                Request
                    .Builder()
                    .url("https://site.api.espn.com/apis/site/v2/sports/$league/scoreboard?limit=100")
                    .header("Accept", "application/json")
                    .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string() ?: return emptyList()
                val events = Json.parseToJsonElement(body).jsonObject["events"]?.jsonArray ?: return emptyList()
                return events.mapNotNull { element -> parseEvent(element.jsonObject) }
            }
        }

        private fun parseEvent(event: kotlinx.serialization.json.JsonObject): GameScore? {
            val competition = event["competitions"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
            val competitors = competition["competitors"]?.jsonArray ?: return null
            val teams =
                competitors.mapNotNull { element ->
                    val c = element.jsonObject
                    val team = c["team"]?.jsonObject ?: return@mapNotNull null
                    val homeAway = c["homeAway"]?.jsonPrimitive?.contentOrNull
                    val name =
                        team["shortDisplayName"]?.jsonPrimitive?.contentOrNull
                            ?: team["displayName"]?.jsonPrimitive?.contentOrNull
                            ?: return@mapNotNull null
                    val abbreviation = team["abbreviation"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    Triple(
                        homeAway,
                        TeamScore(name, abbreviation, c["score"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()),
                        name,
                    )
                }
            if (teams.size < 2) return null
            val home = teams.firstOrNull { it.first == "home" } ?: teams[0]
            val away = teams.firstOrNull { it.first == "away" } ?: teams[1]
            val status = competition["status"]?.jsonObject
            val type = status?.get("type")?.jsonObject
            val state = type?.get("state")?.jsonPrimitive?.contentOrNull ?: "pre"
            val detail =
                type?.get("detail")?.jsonPrimitive?.contentOrNull
                    ?: status?.get("displayClock")?.jsonPrimitive?.contentOrNull
                    ?: ""
            val day =
                event["date"]?.jsonPrimitive?.contentOrNull?.let { raw ->
                    runCatching { Instant.parse(raw).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrNull()
                }
            return GameScore(
                home = home.second,
                away = away.second,
                detail = detail,
                isLive = state == "in",
                isFinal = state == "post",
                day = day,
            )
        }

        private companion object {
            const val FRESH_MS = 60_000L
            val LEAGUES =
                listOf(
                    "football/nfl",
                    "basketball/nba",
                    "hockey/nhl",
                    "football/college-football",
                    "basketball/mens-college-basketball",
                )
        }
    }

/**
 * Matches a guide title to a scoreboard game.
 *
 * Team names are the only shared vocabulary: the tuner writes "Chiefs at Bills" while ESPN writes
 * "Kansas City Chiefs". The provider's short name is usually the word a title uses, and the
 * three-letter abbreviation catches the rest. Both sides must hit, so a title containing one team
 * does not inherit an unrelated game.
 */
object ScoreMatcher {
    fun scoreFor(
        title: String?,
        games: List<ScoreboardService.GameScore>,
        day: LocalDate? = null,
    ): ScoreboardService.GameScore? {
        val haystack = normalise(title ?: return null)
        if (haystack.isBlank()) return null
        return games.firstOrNull { game ->
            (day == null || game.day == null || game.day == day) &&
                teamMatches(haystack, game.home) &&
                teamMatches(haystack, game.away)
        }
    }

    private fun teamMatches(
        haystack: String,
        team: ScoreboardService.TeamScore,
    ): Boolean {
        val tokens = haystack.split(' ')
        val name = normalise(team.name)
        if (name.isNotBlank() && haystack.contains(name)) return true
        val abbreviation = normalise(team.abbreviation)
        if (abbreviation.length >= 2 && abbreviation in tokens) return true
        // The provider names a team "Chiefs" while the tuner writes "Kansas City Chiefs", so a
        // shared meaningful word is the match. Short filler words are excluded: "North Texas
        // Mean Green" and "Green Bay Packers" must not collide on "green".
        val words = tokens.filter { it.length >= 4 && it !in GENERIC_WORDS }.toSet()
        return name.split(' ').any { it.length >= 4 && it !in GENERIC_WORDS && it in words }
    }

    private val GENERIC_WORDS =
        setOf("city", "state", "green", "red", "blue", "tech", "county", "united", "club", "west", "east", "north", "south")

    private fun normalise(value: String): String =
        value
            .lowercase()
            .replace("&", " and ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
}
