package com.gugugaga.accelerator





internal class BufferPool(private var bufSize: Int, private var cap: Int) {
    private val free = ArrayDeque<ByteArray>()
    private var live = 0

    fun acquire(): ByteArray? {
        free.removeLastOrNull()?.let { return it }
        if (live >= cap) return null
        live++
        return ByteArray(bufSize)
    }

    fun release(b: ByteArray) {
        if (b.size == bufSize && free.size < cap) free.addLast(b) else live--
    }


    fun trim() {
        live -= free.size
        free.clear()
    }


    fun reset(bufSize: Int, cap: Int) {
        free.clear()
        live = 0
        this.bufSize = bufSize
        this.cap = cap
    }


    val allocatedBytes: Long get() = live.toLong() * bufSize
}
