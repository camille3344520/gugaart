package com.gugugaga.danmaku.match



















internal fun sameWorkAs(bindingTitle: String, bindingSource: String, hitTitle: String, hitSource: String): Boolean {
    val want = norm(bindingTitle)
    val got = norm(hitTitle)
    if (want.isEmpty() || got.isEmpty()) return false
    if (want == got) return true
    if (bindingSource != hitSource) return false
    val a = parseCandidateTitle(bindingTitle)
    val b = parseCandidateTitle(hitTitle)
    if (a.compact.isEmpty() || a.compact != b.compact) return false
    if (a.season != b.season || a.part != b.part) return false
    if (a.markers.map { it.id }.toSet() != b.markers.map { it.id }.toSet()) return false
    if (a.year != null && b.year != null && a.year != b.year) return false
    return true
}