package com.gugugaga.danmaku.render

import com.gugugaga.danmaku.DanmakuItem


fun upperBound(items: List<DanmakuItem>, t: Double): Int {
    var lo = 0
    var hi = items.size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (items[mid].timeMs <= t) lo = mid + 1 else hi = mid
    }
    return lo
}


fun lowerBound(items: List<DanmakuItem>, t: Double): Int {
    var lo = 0
    var hi = items.size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (items[mid].timeMs < t) lo = mid + 1 else hi = mid
    }
    return lo
}

private fun valid(it: DanmakuItem): Boolean = it.text.isNotEmpty()







class PreparedComments internal constructor(internal val items: List<DanmakuItem>) {
    val size: Int get() = items.size
}


fun prepareComments(list: List<DanmakuItem>): PreparedComments {
    val seen = HashSet<String>(list.size * 2)
    val out = ArrayList<DanmakuItem>(list.size)
    for (it in list) {
        if (!valid(it) || !seen.add(it.id)) continue
        out.add(it)
    }
    out.sortBy { it.timeMs }
    return PreparedComments(out)
}








class Timeline {
    private var items: ArrayList<DanmakuItem> = ArrayList()


    private var idSet: HashSet<String>? = null
    private fun ids(): HashSet<String> = idSet ?: HashSet<String>(items.size * 2).also { s -> for (i in items) s.add(i.id); idSet = s }
    private var cursor = 0
    private var lastT = Double.NEGATIVE_INFINITY
    private var late: ArrayList<DanmakuItem> = ArrayList()


    var liveLateMs = 2000.0

    val size: Int get() = items.size


    val cursorIndex: Int get() = cursor

    fun at(index: Int): DanmakuItem? = items.getOrNull(index)


    fun load(list: List<DanmakuItem>) = load(prepareComments(list))


    fun load(prepared: PreparedComments) {
        idSet = null
        late = ArrayList()
        items = ArrayList(prepared.items)
        cursor = 0
        lastT = Double.NEGATIVE_INFINITY
    }


    fun push(list: List<DanmakuItem>): Int {
        val fresh = ArrayList<DanmakuItem>()
        val ids = ids()
        for (it in list) {
            if (!valid(it) || it.id in ids) continue
            ids.add(it.id)
            fresh.add(it)
        }
        if (fresh.isEmpty()) return 0
        fresh.sortBy { it.timeMs }

        val tail = if (items.isNotEmpty()) items[items.size - 1].timeMs.toDouble() else Double.NEGATIVE_INFINITY
        if (fresh[0].timeMs >= tail) {
            items.addAll(fresh)
        } else if (fresh.size <= 4) {
            for (it in fresh) items.add(upperBound(items, it.timeMs.toDouble()), it)
        } else {

            val a = items
            val merged = ArrayList<DanmakuItem>(a.size + fresh.size)
            var i = 0
            var j = 0
            while (i < a.size && j < fresh.size) merged.add(if (a[i].timeMs <= fresh[j].timeMs) a[i++] else fresh[j++])
            while (i < a.size) merged.add(a[i++])
            while (j < fresh.size) merged.add(fresh[j++])
            items = merged
        }

        if (lastT > Double.NEGATIVE_INFINITY) {
            for (it in fresh) {
                if (it.timeMs <= lastT && lastT - it.timeMs <= liveLateMs) late.add(it)
            }
            cursor = upperBound(items, lastT)
        }
        return fresh.size
    }


    fun seek(t: Double) {
        cursor = upperBound(items, t)
        lastT = t
        late = ArrayList()
    }


    fun drain(t: Double, out: MutableList<DanmakuItem>) {
        if (late.isNotEmpty()) {
            out.addAll(late)
            late = ArrayList()
        }
        val list = items
        var c = cursor
        while (c < list.size && list[c].timeMs <= t) out.add(list[c++])
        cursor = c
        if (t > lastT) lastT = t
    }


    fun range(from: Double, to: Double, out: MutableList<DanmakuItem>) {
        val list = items
        var i = upperBound(list, from)
        while (i < list.size) {
            val it = list[i]
            if (it.timeMs > to) break
            out.add(it)
            i++
        }
    }

    fun clear() {
        items = ArrayList()
        idSet = null
        late = ArrayList()
        cursor = 0
        lastT = Double.NEGATIVE_INFINITY
    }
}
