package top.lanrhyme.horizon

/** Reorder one visible group without moving hidden tabs in other spaces or pin groups. */
internal fun <T> MutableList<T>.moveWithin(group: List<T>, from: Int, to: Int) {
    if (from !in group.indices || to !in group.indices || from == to) return
    val members = group.toSet()
    val slots = indices.filter { this[it] in members }
    // Ignore stale gestures when a tab has closed or moved since drag start.
    if (slots.map { this[it] } != group) return
    val moved = group.toMutableList().apply { add(to, removeAt(from)) }
    slots.forEachIndexed { i, slot -> this[slot] = moved[i] }
}
