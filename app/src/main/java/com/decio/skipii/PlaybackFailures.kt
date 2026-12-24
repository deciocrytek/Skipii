package com.decio.skipii

import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import org.schabi.newpipe.extractor.exceptions.*
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException
import java.net.SocketTimeoutException

internal class NoPlayableStream(val formatsOffered: Boolean) : Exception("No playable stream (formats offered: $formatsOffered)")
internal class InvalidPlayerResponse : Exception("Expected a player response")
internal class PlayerHttpFailure(val status: Int) : Exception("Player HTTP $status")

internal fun playerResponseFailure(code: Int, text: String?): Exception? = when {
    code !in 200..299 -> PlayerHttpFailure(code)
    text.isNullOrBlank() || text.trimStart().startsWith('<') -> InvalidPlayerResponse()
    else -> null
}

// HLS and DASH manifests, missing types, and generic binary responses are valid media inputs.
internal fun acceptsMediaType(type: String?): Boolean = when (type?.substringBefore(';')?.trim()?.lowercase()) {
    "text/html", "application/xhtml+xml", "application/json" -> false
    else -> true
}

internal enum class PlaybackFailure(val message: Int, val reconnect: Boolean = false, val external: Boolean = false) {
    Age(R.string.player_error_age_restricted, external = true),
    Bot(R.string.player_error_bot_check, external = true),
    Login(R.string.player_error_login, external = true),
    SignedOut(R.string.ui_signed_out_error),
    Geo(R.string.player_error_geo),
    Private(R.string.player_error_private),
    Members(R.string.player_error_members_only),
    Unavailable(R.string.player_error_unavailable),
    RateLimited(R.string.player_error_rate_limited),
    Refused(R.string.player_error_refused, external = true),
    Service(R.string.player_error_service),
    ConnectTimeout(R.string.player_error_connect_timeout, reconnect = true),
    Timeout(R.string.player_error_timeout, reconnect = true),
    Offline(R.string.player_error_offline, reconnect = true),
    InvalidResponse(R.string.player_error_response),
    NoStream(R.string.player_error_no_stream, external = true),
    Unsupported(R.string.player_error_unplayable, external = true),
    Other(R.string.player_error_generic)
}

internal val PlaybackFailure.needsConfirmation get() = this == PlaybackFailure.Bot || this == PlaybackFailure.Login

internal fun PlaybackFailure.confirmationError(): Exception =
    if (this == PlaybackFailure.Bot) SignInConfirmNotBotException("Playback confirmation required")
    else ContentNotAvailableException("LOGIN_REQUIRED")

internal fun httpFailure(status: Int) = when (status) {
    401 -> PlaybackFailure.Login
    403, 410 -> PlaybackFailure.Refused
    429 -> PlaybackFailure.RateLimited
    in 500..599 -> PlaybackFailure.Service
    else -> PlaybackFailure.Unavailable
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun Throwable.httpStatus() = generateSequence(this) { it.cause?.takeUnless { cause -> cause === it } }
    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode

internal fun PlaybackException.shouldRefreshLinks() =
    httpStatus() in listOf(403, 410)

internal fun playbackFailure(error: Throwable): PlaybackFailure {
    val causes = generateSequence(error) { it.cause?.takeUnless { cause -> cause === it } }.toList()
    // A transport exception can wrap a more specific server answer.
    for (t in causes) when (t) {
        is AgeRestrictedContentException -> return PlaybackFailure.Age
        is GeographicRestrictionException -> return PlaybackFailure.Geo
        is SignInConfirmNotBotException -> return PlaybackFailure.Bot
        is PrivateContentException -> return PlaybackFailure.Private
        is PaidContentException -> return PlaybackFailure.Members
        is ReCaptchaException -> return PlaybackFailure.RateLimited
        is NotSignedInException -> return PlaybackFailure.SignedOut
        is YouTubeRefusedException -> return if (t.code == 401 || t.code == 403) PlaybackFailure.SignedOut else httpFailure(t.code)
        is PlayerHttpFailure -> return httpFailure(t.status)
        is InvalidPlayerResponse -> return PlaybackFailure.InvalidResponse
        is SocketTimeoutException -> return if (t.message.orEmpty().contains("connect", ignoreCase = true))
            PlaybackFailure.ConnectTimeout else PlaybackFailure.Timeout
        is NoPlayableStream -> return if (t.formatsOffered) PlaybackFailure.Unsupported else PlaybackFailure.NoStream
    }
    if (causes.any { it is ContentNotAvailableException && "LOGIN_REQUIRED" in it.message.orEmpty() }) return PlaybackFailure.Login
    error.httpStatus()?.let { return httpFailure(it) }
    if (error is PlaybackException) return when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> PlaybackFailure.Timeout
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> PlaybackFailure.Offline
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE -> PlaybackFailure.InvalidResponse
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> PlaybackFailure.Service
        else -> PlaybackFailure.Unsupported
    }
    val denial = causes.filterIsInstance<ContentNotAvailableException>().firstOrNull()
    return when {
        denial != null -> when {
            denial.message.orEmpty().contains("member", ignoreCase = true) -> PlaybackFailure.Members
            else -> PlaybackFailure.Unavailable
        }
        causes.any { it is IOException } -> PlaybackFailure.Offline
        causes.any { it is StreamInfo.StreamExtractException } -> PlaybackFailure.NoStream
        causes.any { it is ParsingException } -> PlaybackFailure.InvalidResponse
        else -> PlaybackFailure.Other
    }
}
