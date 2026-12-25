package com.gugugaga.app.platform

import com.gugugaga.danmaku.match.CommentStore
import com.gugugaga.danmaku.match.CommentStoreSize








class CommentBlobStore(private val blobs: BlobCache) : CommentStore {
    override suspend fun get(key: String): ByteArray? = blobs.get(key)

    override suspend fun put(key: String, bytes: ByteArray) = blobs.put(key, bytes)

    override suspend fun remove(key: String) = blobs.remove(key)

    override suspend fun size(): CommentStoreSize = blobs.size().let { CommentStoreSize(it.entries, it.bytes) }

    override suspend fun clear(): CommentStoreSize = blobs.clear().let { CommentStoreSize(it.entries, it.bytes) }
}