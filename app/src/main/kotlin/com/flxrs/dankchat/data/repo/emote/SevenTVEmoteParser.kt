package com.flxrs.dankchat.data.repo.emote

import com.flxrs.dankchat.data.api.seventv.dto.SevenTVEmoteDto
import com.flxrs.dankchat.data.api.seventv.dto.SevenTVEmoteFileDto
import com.flxrs.dankchat.data.twitch.emote.EmoteType
import com.flxrs.dankchat.data.twitch.emote.GenericEmote

/** Renders one 7TV emote DTO into a [GenericEmote]; disallowed or incomplete emotes yield null. */
internal fun parseSevenTVEmote(
    emote: SevenTVEmoteDto,
    type: EmoteType,
): GenericEmote? {
    val data = emote.data ?: return null
    if (data.isTwitchDisallowed) {
        return null
    }

    val base = "${data.host.url}/".withLeadingHttps
    val urls =
        data.host.files
            .filter { it.format == "WEBP" }
            .associate {
                val size = it.name.substringBeforeLast('.')
                size to it.emoteUrlWithFallback(base)
            }

    return GenericEmote(
        code = emote.name,
        url = urls["4x"] ?: return null,
        lowResUrl = urls["2x"] ?: urls["1x"] ?: return null,
        id = emote.id,
        scale = 1,
        emoteType = type,
        isOverlayEmote = emote.isZeroWidth,
    )
}

internal fun personalSevenTVEmoteType(emote: SevenTVEmoteDto) = EmoteType.PersonalSevenTVEmote(
    creator = emote.data?.owner?.displayName,
    baseName = emote.data?.baseName?.takeIf { emote.name != it },
)

private fun SevenTVEmoteFileDto.emoteUrlWithFallback(base: String): String = "$base$name"

private val String.withLeadingHttps: String
    get() =
        when {
            startsWith(prefix = "https:") -> this
            else -> "https:$this"
        }
