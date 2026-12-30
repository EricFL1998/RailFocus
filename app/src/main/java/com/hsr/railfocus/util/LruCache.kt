package com.hsr.railfocus.util

import java.util.Collections

/** 按访问顺序淘汰。单次读写线程安全，耗时的计算应放在锁外。 */
internal fun <K, V> synchronizedLruCache(capacity: Int): MutableMap<K, V> {
    require(capacity > 0)
    return Collections.synchronizedMap(
        object : LinkedHashMap<K, V>(capacity, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>): Boolean =
                size > capacity
        },
    )
}
