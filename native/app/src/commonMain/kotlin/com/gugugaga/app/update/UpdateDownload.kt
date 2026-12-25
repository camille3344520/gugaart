package com.gugugaga.app.update

import kotlinx.coroutines.CancellationException


class RangeResult(
    val status: Int,

    val total: Long?,
    val bytes: ByteArray?,

    val problem: String? = null,

    val start: Long? = null,

    val detail: String? = null,
) {
    val ok: Boolean get() = problem == null && status in 200..299 && bytes != null
}






fun interface RangeSource {
    suspend fun get(url: String, from: Long, toInclusive: Long): RangeResult
}


interface DownloadTarget {
    val path: String
    suspend fun length(): Long


    suspend fun read(offset: Long, max: Int): ByteArray
    suspend fun append(bytes: ByteArray)
    suspend fun truncate(size: Long)
    suspend fun delete()
}

sealed interface DownloadOutcome {
    data class Ok(val path: String, val size: Long) : DownloadOutcome


    data class Failed(val message: String, val detail: String? = null) : DownloadOutcome
}


const val UPDATE_CHUNK_BYTES = 1 shl 20





class PackageDownloader(private val source: RangeSource, private val chunk: Int = UPDATE_CHUNK_BYTES) {
    suspend fun download(
        url: String,
        asset: ReleaseAsset,
        target: DownloadTarget,
        onProgress: (done: Long, total: Long) -> Unit = { _, _ -> },
    ): DownloadOutcome {
        var have = target.length()
        if (have < 0 || have > asset.size) {

            target.truncate(0)
            have = 0
        }
        try {
            while (have < asset.size) {
                val to = minOf(have + chunk, asset.size) - 1
                var attempt = 0
                var appended = false
                var lastProblem: String? = null
                var lastDetail: String? = null
                while (!appended) {
                    attempt++
                    val r = try {
                        source.get(url, have, to)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        RangeResult(0, null, null, "网络中断")
                    }

                    val misplaced = r.ok && r.status == 206 && r.start != null && r.start != have
                    if (!r.ok || misplaced) {
                        lastProblem = if (misplaced) "服务器返回的片段位置不对" else (r.problem ?: "服务器返回 HTTP ${r.status}")
                        lastDetail = r.detail
                        if (attempt >= MAX_ATTEMPTS) return DownloadOutcome.Failed("下载失败：$lastProblem", lastDetail)
                        continue
                    }
                    var bytes = r.bytes!!

                    if (r.status == 200 && have > 0) {
                        if (bytes.size <= have) bytes = ByteArray(0) else bytes = bytes.copyOfRange(have.toInt(), bytes.size)
                    }
                    val room = (asset.size - have).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    val take = minOf(bytes.size, room)
                    if (take <= 0) {
                        lastProblem = "服务器没有返回数据"
                        if (attempt >= MAX_ATTEMPTS) return DownloadOutcome.Failed("下载中断：$lastProblem", lastDetail)
                        continue
                    }
                    target.append(if (take == bytes.size) bytes else bytes.copyOf(take))
                    have += take.toLong()
                    appended = true
                    onProgress(have, asset.size)
                }
            }
            if (target.length() != asset.size) {

                val got = target.length()
                target.truncate(0)
                return DownloadOutcome.Failed("下载的大小不对（$got / ${asset.size} 字节），已删除，请重试")
            }
            val hex = hashDownloadTarget(target)
            if (!hex.equals(asset.sha256, ignoreCase = true)) {

                target.truncate(0)
                return DownloadOutcome.Failed("下载校验失败（SHA-256 不一致），已删除，请重试")
            }
            return DownloadOutcome.Ok(target.path, asset.size)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return DownloadOutcome.Failed("下载失败：写入文件出错")
        }
    }

    private companion object {

        const val MAX_ATTEMPTS = 2
    }
}







suspend fun hashDownloadTarget(target: DownloadTarget): String {
    val digest = Sha256Digest()
    var offset = 0L
    val total = target.length()
    while (offset < total) {
        val piece = target.read(offset, 64 * 1024)
        if (piece.isEmpty()) break
        digest.update(piece)
        offset += piece.size
    }
    return digest.finishHex()
}