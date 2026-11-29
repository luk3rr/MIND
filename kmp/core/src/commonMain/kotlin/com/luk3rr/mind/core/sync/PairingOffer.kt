/*
 * Filename: PairingOffer.kt
 * Created on: November 29, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.io.encoding.Base64

private const val OFFER_PREFIX = "mind-sync:1:"
private const val MIN_SECRET_LENGTH = 12
private val ADDRESS = Regex("""^[^\s:]+:\d{1,5}$""")
private val FINGERPRINT = Regex("^[0-9a-f]{64}$")
private val SECRET = Regex("^[A-Za-z0-9_-]{${MIN_SECRET_LENGTH},}$")
private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)

/** What one device shows (as QR and as text) so another can pair with it. [expiresAtMs] is epoch milliseconds. */
data class PairingOffer(
    val address: String,
    val fingerprint: String,
    val secret: String,
    val deviceId: String,
    val deviceName: String,
    val expiresAtMs: Long,
)

/** The result of reading an offer. */
sealed interface OfferResult {
    data class Valid(val offer: PairingOffer) : OfferResult

    data class Refused(val code: SyncErrorCode) : OfferResult
}

/** The text of an offer: a fixed prefix and the URL-safe base64 of a JSON with fixed field order and no spaces. */
fun PairingOffer.toText(): String {
    fun string(value: String) = JsonPrimitive(value).toString()
    val json = "{\"v\":1,\"a\":${string(address)},\"f\":${string(fingerprint)},\"s\":${string(secret)}," +
        "\"d\":${string(deviceId)},\"n\":${string(deviceName)},\"e\":$expiresAtMs}"
    return OFFER_PREFIX + base64.encode(json.encodeToByteArray()).trimEnd('=')
}

/** Reads the text of an offer; [nowMs] decides whether it has expired. */
fun readPairingOffer(text: String, nowMs: Long): OfferResult {
    val offer = if (text.startsWith(OFFER_PREFIX)) parseOffer(text.removePrefix(OFFER_PREFIX)) else null
    return when {
        offer == null -> OfferResult.Refused(SyncErrorCode.OFFER_INVALID)
        nowMs >= offer.expiresAtMs -> OfferResult.Refused(SyncErrorCode.OFFER_EXPIRED)
        else -> OfferResult.Valid(offer)
    }
}

private fun parseOffer(payload: String): PairingOffer? {
    val json = runCatching { SyncJson.parseToJsonElement(base64.decode(payload).decodeToString()) }.getOrNull()
    val fields = json as? JsonObject
    val offer = fields?.takeIf { it.text("v") == null && it.number("v") == 1L }?.let(::offerOf)
    val valid = offer != null && ADDRESS.matches(offer.address) && FINGERPRINT.matches(offer.fingerprint) &&
        SECRET.matches(offer.secret) && offer.deviceId.isNotEmpty()
    return offer.takeIf { valid }
}

private fun offerOf(fields: JsonObject): PairingOffer? {
    val address = fields.text("a")
    val fingerprint = fields.text("f")
    val secret = fields.text("s")
    val deviceId = fields.text("d")
    val name = fields.text("n")
    val expires = fields.number("e")
    val complete = listOf(address, fingerprint, secret, deviceId, name).all { it != null } && expires != null
    return if (complete) PairingOffer(address!!, fingerprint!!, secret!!, deviceId!!, name!!, expires!!) else null
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

private fun JsonObject.number(key: String): Long? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
