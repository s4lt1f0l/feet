/*
 * Adapted from SkyHanni (https://github.com/SkyHanniStudios/SkyHanni),
 * utils/tracker/ItemTrackerData.kt and TrackerData.kt.
 *
 * This file is licensed under the GNU Lesser General Public License v2.1,
 * see licenses/SkyHanni-LGPL-2.1.txt. Changes from the original: string item ids instead of
 * NeuInternalName, no session-uptime stopwatches, stored display names, plain Gson fields.
 */
package com.feet.utils.tracker

/** Data held by one tracker view (total or session). */
interface TrackerData {
    fun reset()
}

open class ItemTrackerData : TrackerData {

    /** Item id (SkyBlock id / bazaar product id, or [SKYBLOCK_COIN]) to tracked amounts. */
    var items: MutableMap<String, TrackedItem> = HashMap()

    /** Display names captured when items were added, keyed by item id. */
    var names: MutableMap<String, String> = HashMap()

    override fun reset() {
        items.clear()
    }

    open fun addItem(internalName: String, amount: Int, name: String?) {
        val item = items.getOrPut(internalName) { TrackedItem() }
        item.processAdd(amount)
        if (name != null) names[internalName] = name
    }

    open fun removeItem(internalName: String) {
        items.remove(internalName)
    }

    open fun toggleItemHide(internalName: String, currentlyHidden: Boolean) {
        val item = items.getOrPut(internalName) { TrackedItem() }
        item.hidden = !currentlyHidden
    }

    fun TrackedItem.processAdd(amount: Int) = apply {
        timesGained++
        totalAmount += amount
        lastTimeUpdated = System.currentTimeMillis()
    }

    data class TrackedItem(
        var timesGained: Long = 0,
        var totalAmount: Long = 0,
        var hidden: Boolean = false,
        @Transient var lastTimeUpdated: Long = 0,
    )

    companion object {
        const val SKYBLOCK_COIN = "SKYBLOCK_COIN"
    }
}
