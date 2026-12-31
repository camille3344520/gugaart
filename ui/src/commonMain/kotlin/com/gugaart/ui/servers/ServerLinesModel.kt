package com.gugaart.ui.servers

import com.gugugaga.core.AddressParts
import com.gugugaga.core.StoredLine
import com.gugugaga.core.addressFromBaseUrl
import com.gugugaga.core.assembleUrl







const val MAX_LINES = 8


fun lineKey(url: String): String = assembleUrl(addressFromBaseUrl(url)).lowercase().trimEnd('/').removeSuffix("/emby")

fun lineKey(parts: AddressParts): String = lineKey(assembleUrl(parts))


fun lineShown(parts: AddressParts): String = assembleUrl(parts).substringAfter("://")


fun nextLineName(lines: List<StoredLine>): String {
    val used = lines.map { it.remark }.toSet()
    var n = 2
    while ("线路 $n" in used) n++
    return "线路 $n"
}


fun lineCountText(backups: Int): String = if (backups <= 0) "仅主地址" else "${backups + 1} 条"


fun addProblem(main: AddressParts, lines: List<StoredLine>, add: AddressParts): String? = when {
    lineKey(add) == lineKey(main) || lines.any { lineKey(it.address) == lineKey(add) } -> "已有这条线路"
    lines.size >= MAX_LINES -> "最多添加 $MAX_LINES 条线路"
    else -> null
}


fun movedLines(lines: List<StoredLine>, index: Int, delta: Int): List<StoredLine> {
    val to = index + delta
    if (index !in lines.indices || to !in lines.indices) return lines
    return lines.toMutableList().apply { add(to, removeAt(index)) }
}




fun linesAfterPromote(oldMain: AddressParts, lines: List<StoredLine>, index: Int): List<StoredLine> {
    if (index !in lines.indices) return lines
    val rest = lines.filterIndexed { i, l -> i != index && lineKey(l.address) != lineKey(oldMain) }
    return (listOf(StoredLine(oldMain, nextLineName(rest))) + rest).take(MAX_LINES)
}


fun mergedLines(main: AddressParts, first: List<StoredLine>, more: List<StoredLine>): List<StoredLine> =
    (first + more).filter { assembleUrl(it.address).isNotEmpty() && lineKey(it.address) != lineKey(main) }
        .distinctBy { lineKey(it.address) }
        .take(MAX_LINES)
