package com.flxrs.dankchat.data.repo.emote

import androidx.collection.LruCache
import com.flxrs.dankchat.data.UserId
import com.flxrs.dankchat.data.api.seventv.SevenTVApiClient
import com.flxrs.dankchat.data.api.seventv.dto.SevenTVEmoteSetFlags
import com.flxrs.dankchat.data.twitch.emote.GenericEmote
import com.flxrs.dankchat.di.DispatchersProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Single

/**
 * Resolves other users' 7TV personal emote sets by Twitch user id. Personal emotes are public per user, but
 * they only render in their owner's messages, so a channel needs a lookup per sender.
 *
 * Mirrors SevenTVCosmeticsRepository: results (including misses) are memoised, lookups are coalesced and
 * rendering reads [getCached] while [prefetch] fills the cache off the main thread.
 */
@Single
class SevenTVPersonalEmotesRepository(
    private val sevenTVApiClient: SevenTVApiClient,
    private val dispatchersProvider: DispatchersProvider,
) {
    private val cache = LruCache<UserId, List<GenericEmote>>(CACHE_SIZE)
    private val inFlight = mutableSetOf<UserId>()

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun getCached(userId: UserId): List<GenericEmote>? = synchronized(cache) { cache[userId] }

    /** Starts a lookup unless this user is already resolved or being fetched. Returns immediately. */
    fun prefetch(
        scope: CoroutineScope,
        userId: UserId,
    ) {
        synchronized(cache) {
            if (cache[userId] != null || !inFlight.add(userId)) return
        }

        scope.launch {
            val emotes =
                runCatching { withContext(dispatchersProvider.io) { fetch(userId) } }
                    .getOrNull()
                    .orEmpty()
            synchronized(cache) {
                cache.put(userId, emotes)
                inFlight.remove(userId)
                _version.value++
            }
        }
    }

    private suspend fun fetch(userId: UserId): List<GenericEmote> {
        val user = sevenTVApiClient.getSevenTVChannelEmotes(userId).getOrNull()?.user ?: return emptyList()
        val personalSetId = user.emoteSets.firstOrNull { it.flags and SevenTVEmoteSetFlags.PERSONAL != 0L }?.id ?: return emptyList()
        val set = sevenTVApiClient.getSevenTVEmoteSet(personalSetId).getOrNull() ?: return emptyList()
        return set.emotes.orEmpty().mapNotNull { emote -> parseSevenTVEmote(emote, personalSevenTVEmoteType(emote)) }
    }

    private companion object {
        const val CACHE_SIZE = 256
    }
}
