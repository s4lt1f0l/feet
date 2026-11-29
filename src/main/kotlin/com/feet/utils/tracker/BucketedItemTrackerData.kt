/*
 * Adapted from SkyHanni (https://github.com/SkyHanniStudios/SkyHanni),
 * utils/tracker/BucketedItemTrackerData.kt.
 *
 * This file is licensed under the GNU Lesser General Public License v2.1,
 * see licenses/SkyHanni-LGPL-2.1.txt. Changes from the original: string item ids, no scroll values,
 * buckets passed as a list instead of read from the enum class.
 */
package com.feet.utils.tracker

/**
 * Item tracker data split into buckets (e.g. one per dungeon floor). `selectedBucket == null` means "All":
 * every bucket merged together.
 */
abstract class BucketedItemTrackerData<E : Enum<E>> : ItemTrackerData() {

    var selectedBucket: E? = null

    val bucketedItems: MutableMap<E, MutableMap<String, TrackedItem>> = HashMap()

    /** Buckets the user can pick in the selector, in order. */
    abstract val selectableBuckets: List<E>

    abstract fun bucketName(): String

    /** Selector label. Do not override the enum's toString: Gson writes map keys with it. */
    open fun bucketLabel(bucket: E): String = bucket.name

    override fun reset() {
        super.reset()
        bucketedItems.clear()
    }

    final override fun addItem(internalName: String, amount: Int, name: String?) =
        throw UnsupportedOperationException("Use addItem(bucket, internalName, amount, name) instead")

    fun addItem(bucket: E, internalName: String, amount: Int, name: String?) {
        val bucketMap = bucketedItems.getOrPut(bucket) { HashMap() }
        bucketMap.getOrPut(internalName) { TrackedItem() }.processAdd(amount)
        if (name != null) names[internalName] = name
    }

    final override fun removeItem(internalName: String) =
        throw UnsupportedOperationException("Use removeItem(bucket, internalName) instead")

    fun removeItem(bucket: E?, internalName: String) {
        if (bucket != null) bucketedItems[bucket]?.remove(internalName)
        else bucketedItems.values.forEach { it.remove(internalName) }
    }

    final override fun toggleItemHide(internalName: String, currentlyHidden: Boolean) =
        throw UnsupportedOperationException("Use toggleItemHide(bucket, internalName, currentlyHidden) instead")

    fun toggleItemHide(bucket: E?, internalName: String, currentlyHidden: Boolean) {
        if (bucket != null) bucketedItems[bucket]?.get(internalName)?.hidden = !currentlyHidden
        else bucketedItems.values.forEach { it[internalName]?.hidden = !currentlyHidden }
    }

    fun getBucketedItems(bucket: E): MutableMap<String, TrackedItem> = bucketedItems.getOrPut(bucket) { HashMap() }

    val selectedBucketItems: Map<String, TrackedItem>
        get() = selectedBucket?.let { bucketedItems[it] } ?: flattenBucketsItems()

    private fun flattenBucketsItems(): Map<String, TrackedItem> {
        val merged = HashMap<String, TrackedItem>()
        for (bucketItems in bucketedItems.values) {
            for ((key, value) in bucketItems) merged.merge(key, value, ::mergeBuckets)
        }
        return merged
    }

    // "All" view: an item counts as hidden only if it is hidden in every bucket it appears in.
    private fun mergeBuckets(existing: TrackedItem, new: TrackedItem): TrackedItem = existing.copy(
        hidden = existing.hidden && new.hidden,
        totalAmount = existing.totalAmount + new.totalAmount,
        timesGained = existing.timesGained + new.timesGained,
        lastTimeUpdated = maxOf(existing.lastTimeUpdated, new.lastTimeUpdated),
    )
}
