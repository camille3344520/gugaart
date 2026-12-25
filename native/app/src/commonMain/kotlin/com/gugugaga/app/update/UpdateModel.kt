package com.gugugaga.app.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive









data class UpdateConfig(

    val baseUrl: String = "",

    val publicKeyB64: String = "",

    val channel: String = "stable",

    val assetKey: String = "windows-msi",




    val testChannel: Boolean = false,

    val versionName: String = "",

    val versionCode: Int = 0,
) {

    val enabled: Boolean get() = baseUrl.isNotBlank() && publicKeyB64.isNotBlank()

    fun manifestUrl(): String = baseUrl.trim().trimEnd('/') + "/v1/manifest/" + channel + ".json"


    fun assetUrl(asset: ReleaseAsset): String = baseUrl.trim().trimEnd('/') + "/v1/files/" + asset.path.trim().trimStart('/')
}


data class ReleaseAsset(

    val path: String,

    val sha256: String,
    val size: Long,
)


data class ReleaseInfo(
    val channel: String = "",
    val version: String = "",
    val versionCode: Int = 0,
    val minVersionCode: Int = 0,
    val rolloutPercent: Int = 100,
    val notes: String = "",
    val publishedAt: String = "",
    val assets: Map<String, ReleaseAsset> = emptyMap(),
) {

    fun asset(key: String): ReleaseAsset? = assets[key]?.takeIf { it.path.isNotBlank() && it.sha256.length == 64 && it.size > 0 }
}


data class SignedManifest(val payload: String, val signatureB64: String)

private val lenient = Json { ignoreUnknownKeys = true; isLenient = true }





fun parseSignedManifest(text: String): SignedManifest? {
    val o = try {
        lenient.parseToJsonElement(text) as? JsonObject
    } catch (_: Exception) {
        null
    } ?: return null
    fun str(k: String): String? = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }
    return SignedManifest(str("payload") ?: return null, str("signature") ?: return null)
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content


private fun JsonObject.num(key: String): Int? {
    val p = this[key] as? JsonPrimitive ?: return null
    return p.content.toIntOrNull() ?: p.content.toDoubleOrNull()?.toInt()
}


fun parseReleaseInfo(payload: String): ReleaseInfo? {
    val o = try {
        lenient.parseToJsonElement(payload) as? JsonObject
    } catch (_: Exception) {
        null
    } ?: return null
    val assets = LinkedHashMap<String, ReleaseAsset>()
    (o["assets"] as? JsonObject)?.forEach { (key, v) ->
        val a = v as? JsonObject ?: return@forEach
        val path = a.text("path")?.trim().orEmpty()
        val sha = a.text("sha256")?.trim()?.lowercase().orEmpty()
        val size = a.num("size")?.toLong() ?: 0L
        if (path.isNotEmpty() && sha.length == 64 && size > 0) assets[key] = ReleaseAsset(path, sha, size)
    }
    val version = o.text("version")?.trim().orEmpty()
    val versionCode = o.num("versionCode") ?: return null
    if (version.isEmpty() || versionCode <= 0) return null
    return ReleaseInfo(
        channel = o.text("channel")?.trim().orEmpty(),
        version = version,
        versionCode = versionCode,
        minVersionCode = o.num("minVersionCode") ?: 0,

        rolloutPercent = (o.num("rolloutPercent") ?: 100).coerceIn(0, 100),
        notes = o.text("notes") ?: "",
        publishedAt = o.text("publishedAt") ?: "",
        assets = assets,
    )
}


fun rolloutBucket(installId: String): Int {
    if (installId.isEmpty()) return 0
    val h = sha256Hex(installId.encodeToByteArray())

    return (h.substring(0, 8).toLong(16) % 100L).toInt()
}


fun releaseNotesText(notes: String): String = notes.trim().ifEmpty { "这次更新没有填写说明。" }.take(4000)


sealed interface UpdateDecision {

    data object UpToDate : UpdateDecision


    data object NotInRollout : UpdateDecision


    data class Offer(val release: ReleaseInfo, val forced: Boolean, val asset: ReleaseAsset?) : UpdateDecision


    data object NotForThisChannel : UpdateDecision
}








fun decideUpdate(config: UpdateConfig, release: ReleaseInfo, installId: String, channel: String = config.channel): UpdateDecision {
    if (release.channel.isNotEmpty() && release.channel != channel) return UpdateDecision.NotForThisChannel
    if (release.versionCode <= config.versionCode) return UpdateDecision.UpToDate
    val forced = release.minVersionCode > config.versionCode
    if (!forced && rolloutBucket(installId) >= release.rolloutPercent) return UpdateDecision.NotInRollout
    return UpdateDecision.Offer(release, forced, release.asset(config.assetKey))
}