package com.github.damontecres.wholphin.ui.playback

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.genreAffinity
import java.util.UUID

/** One card on the end-of-video screen: a playable library item and its reason line. */
data class EndPickItem(
    val item: BaseItem,
    val reason: String,
)

/** The title that just finished, reduced to the signals a pick can be based on. */
data class EndPickTitle(
    val id: UUID,
    val name: String,
    val genres: List<String> = emptyList(),
    val people: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
)

/** One title from the viewer's own watch history, newest first. */
data class EndPickHistoryItem(
    val id: UUID,
    val name: String,
    val genres: List<String> = emptyList(),
    val people: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val favorite: Boolean = false,
    val playCount: Int = 0,
)

/**
 * One candidate the service found for the end screen.
 *
 * Deliberately free of Jellyfin DTOs so ranking and exclusions can be unit tested without a
 * server. Every field is a real signal from the library or Streamystats; there is no random
 * source.
 */
data class EndPickCandidate(
    val id: UUID,
    val name: String,
    val genres: List<String> = emptyList(),
    val people: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    /** Position in Jellyfin's Similar items for the finished title. */
    val similarPosition: Int? = null,
    /** Streamystats similarity score, when Streamystats answered for this user. */
    val streamystatsSimilarity: Double? = null,
    /** The watched titles Streamystats says this pick is based on. */
    val streamystatsBasedOn: List<String> = emptyList(),
    /** Streamystats' own reason sentence, shown only when it has no based-on titles. */
    val streamystatsReason: String? = null,
    val communityRating: Double? = null,
    val played: Boolean = false,
    val hasProgress: Boolean = false,
    val playCount: Int = 0,
    val favorite: Boolean = false,
)

/** One ranked pick and the truthful reason the card shows under its title. */
data class EndPick(
    val candidate: EndPickCandidate,
    val reason: String,
    val score: Double,
)

/**
 * The rules behind the three titles at the end of a video.
 *
 * The screen is a suggestion, not a lottery. A candidate is only eligible when:
 *
 * - it is not the title that just finished, or another entry of the same series;
 * - the viewer has not finished it (`played`, `playCount`) and has not abandoned it
 *   (`hasProgress`, a resume point with no finish);
 * - it has at least one learned signal: Streamystats similarity, Jellyfin's Similar items for the
 *   finished title, a genre the viewer returns to or that the finished title carries, a shared
 *   person, or a shared studio.
 *
 * Streamystats is the strongest signal when it answers because it is built from this viewer's
 * watch history. Jellyfin's Similar list is next, then genre affinity from the viewer's own
 * history, then shared people and studios. Ratings only break near-ties.
 *
 * The reason line is derived from the signal that actually matched, so it is never a claim the
 * data does not support.
 */
object EndPicksPlanner {
    /** Three cards, like the end screens viewers already know. */
    const val LIMIT = 3

    private const val STREAMYSTATS_WEIGHT = 3.0
    private const val SIMILAR_BOOST = 2.2
    private const val SIMILAR_DECAY = 4.0
    private const val GENRE_WEIGHT = 1.0
    private const val PERSON_WEIGHT = 0.5
    private const val STUDIO_WEIGHT = 0.25
    private const val RATING_WEIGHT = 0.15
    private const val MAX_REASON_LENGTH = 80

    fun plan(
        finished: EndPickTitle,
        finishedSeriesId: UUID? = null,
        candidates: List<EndPickCandidate>,
        history: List<EndPickHistoryItem>,
        limit: Int = LIMIT,
    ): List<EndPick> {
        val watchedIds = history.map { it.id }.toSet()
        val affinity =
            buildMap {
                putAll(genreAffinity(history.map { it.genres }))
                finished.genres.forEach { genre ->
                    val key = genre.lowercase()
                    put(key, maxOf(get(key) ?: 0.0, 1.0))
                }
            }
        val finishedPeople = finished.people.map { it.lowercase() }.toSet()
        val finishedStudios = finished.studios.map { it.lowercase() }.toSet()
        val historyPeople = history.flatMap { it.people }.map { it.lowercase() }.toSet()
        val historyStudios = history.flatMap { it.studios }.map { it.lowercase() }.toSet()

        val mergedCandidates =
            candidates
                .groupBy { it.id }
                .values
                .map { group ->
                    val first = group.first()
                    first.copy(
                        genres = group.flatMap { it.genres }.distinct(),
                        people = group.flatMap { it.people }.distinct(),
                        studios = group.flatMap { it.studios }.distinct(),
                        similarPosition = group.mapNotNull { it.similarPosition }.minOrNull(),
                        streamystatsSimilarity =
                            group.mapNotNull { it.streamystatsSimilarity }.maxOrNull(),
                        streamystatsBasedOn = group.flatMap { it.streamystatsBasedOn }.distinct(),
                        streamystatsReason =
                            group.firstNotNullOfOrNull { it.streamystatsReason?.takeIf(String::isNotBlank) },
                        communityRating = group.mapNotNull { it.communityRating }.maxOrNull(),
                        played = group.any { it.played },
                        hasProgress = group.any { it.hasProgress },
                        playCount = group.maxOf { it.playCount },
                        favorite = group.any { it.favorite },
                    )
                }

        return mergedCandidates
            .filter { candidate ->
                candidate.id != finished.id &&
                    (finishedSeriesId == null || candidate.id != finishedSeriesId) &&
                    candidate.id !in watchedIds &&
                    !candidate.played &&
                    !candidate.hasProgress &&
                    candidate.playCount <= 0
            }.mapNotNull { candidate ->
                val genreScore =
                    candidate.genres.sumOf { affinity[it.lowercase()] ?: 0.0 } * GENRE_WEIGHT
                val sharedPeople =
                    candidate.people.count { person ->
                        val key = person.lowercase()
                        key in finishedPeople || key in historyPeople
                    }
                val sharedStudio =
                    candidate.studios.any { studio ->
                        val key = studio.lowercase()
                        key in finishedStudios || key in historyStudios
                    }
                val streamystatsScore =
                    candidate.streamystatsSimilarity
                        ?.coerceIn(0.0, 1.0)
                        ?.times(STREAMYSTATS_WEIGHT)
                        ?: if (candidate.streamystatsBasedOn.isNotEmpty()) STREAMYSTATS_WEIGHT / 2 else 0.0
                val similarScore =
                    candidate.similarPosition?.let { position ->
                        SIMILAR_BOOST / (1.0 + position / SIMILAR_DECAY)
                    } ?: 0.0
                val hasSignal =
                    candidate.streamystatsSimilarity != null ||
                        candidate.streamystatsBasedOn.isNotEmpty() ||
                        candidate.similarPosition != null ||
                        genreScore > 0.0 ||
                        sharedPeople > 0 ||
                        sharedStudio
                if (!hasSignal) return@mapNotNull null

                val personScore = sharedPeople.coerceAtMost(3) * PERSON_WEIGHT
                val studioScore = if (sharedStudio) STUDIO_WEIGHT else 0.0
                val ratingScore =
                    (candidate.communityRating ?: 0.0).coerceIn(0.0, 10.0) / 10.0 * RATING_WEIGHT
                val reason = reasonFor(candidate, finished, history) ?: return@mapNotNull null
                EndPick(
                    candidate = candidate,
                    reason = reason,
                    score =
                        streamystatsScore + similarScore + genreScore + personScore +
                            studioScore + ratingScore,
                )
            }.sortedWith(
                compareByDescending<EndPick> { it.score }
                    .thenBy { it.candidate.name.lowercase() },
            ).take(limit.coerceAtLeast(0))
    }

    /**
     * The card's short reason line, chosen from the strongest signal that really matched.
     *
     * "Because you watched ..." is only used for a title Jellyfin returned as similar to the
     * finished one, or a title Streamystats named in `basedOn`. A shared genre or person names
     * the watched title that shares it, so the sentence stays true.
     */
    private fun reasonFor(
        candidate: EndPickCandidate,
        finished: EndPickTitle,
        history: List<EndPickHistoryItem>,
    ): String? {
        candidate.streamystatsBasedOn.firstOrNull { it.isNotBlank() }?.let { basedOn ->
            return "Because you watched $basedOn"
        }
        if (candidate.similarPosition != null) {
            return "Because you watched ${finished.name}"
        }
        candidate.streamystatsReason?.trim()?.takeIf { it.isNotBlank() }?.let { reason ->
            return reason.take(MAX_REASON_LENGTH)
        }
        if (candidate.streamystatsSimilarity != null) {
            return "Matches your watch history"
        }
        val finishedPeople = finished.people.map { it.lowercase() }.toSet()
        val personHistorySeed =
            history.firstOrNull { watched ->
                candidate.people.any { person ->
                    watched.people.any { it.equals(person, ignoreCase = true) }
                }
            }
        if (personHistorySeed != null) return "Shares cast with ${personHistorySeed.name}"
        if (candidate.people.any { it.lowercase() in finishedPeople }) {
            return "Shares cast with ${finished.name}"
        }
        val studioHistorySeed =
            history.firstOrNull { watched ->
                candidate.studios.any { studio ->
                    watched.studios.any { it.equals(studio, ignoreCase = true) }
                }
            }
        if (studioHistorySeed != null) return "Same studio as ${studioHistorySeed.name}"
        val finishedStudios = finished.studios.map { it.lowercase() }.toSet()
        if (candidate.studios.any { it.lowercase() in finishedStudios }) {
            return "Same studio as ${finished.name}"
        }
        val genreHistorySeed =
            history.firstOrNull { watched ->
                candidate.genres.any { genre ->
                    watched.genres.any { it.equals(genre, ignoreCase = true) }
                }
            }
        if (genreHistorySeed != null) return "Same genre as ${genreHistorySeed.name}"
        val finishedGenres = finished.genres.map { it.lowercase() }.toSet()
        if (candidate.genres.any { it.lowercase() in finishedGenres }) {
            return "Same genre as ${finished.name}"
        }
        return null
    }
}
