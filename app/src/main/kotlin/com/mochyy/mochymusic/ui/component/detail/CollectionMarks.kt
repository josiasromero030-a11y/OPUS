package com.mochyy.mochymusic.ui.component.detail

import androidx.compose.runtime.saveable.listSaver

/** Keys identify collection entries. An empty snapshot still has to be restorable. */
internal data class CollectionMarks<K : Any>(
    val selected: Set<K> = emptySet(),
    val previous: Set<K>? = null,
) {
    fun toggle(key: K): CollectionMarks<K> =
        copy(selected = if (key in selected) selected - key else selected + key)

    fun selectAllOrRestore(scope: Iterable<K>): CollectionMarks<K> =
        previous?.let { CollectionMarks(selected = it) }
            ?: CollectionMarks(selected = scope.toSet(), previous = selected)

    fun keep(valid: Set<K>): CollectionMarks<K> =
        copy(selected = selected.intersect(valid), previous = previous?.intersect(valid))
}

internal fun <K : Any> collectionMarksSaver() = listSaver<CollectionMarks<K>, ArrayList<K>>(
    save = { marks ->
        buildList {
            add(ArrayList(marks.selected))
            marks.previous?.let { add(ArrayList(it)) }
        }
    },
    restore = { CollectionMarks(it.first().toSet(), it.getOrNull(1)?.toSet()) },
)
