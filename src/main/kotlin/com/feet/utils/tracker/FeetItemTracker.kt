/*
 * Adapted from SkyHanni (https://github.com/SkyHanniStudios/SkyHanni),
 * utils/tracker/SkyHanniItemTracker.kt and SkyHanniBucketedItemTracker.kt.
 *
 * This file is licensed under the GNU Lesser General Public License v2.1,
 * see licenses/SkyHanni-LGPL-2.1.txt. Changes from the original: Renderable rows replaced with
 * TrackerLine, prices from Feet's ItemPrices, no item icons/search/scrolling/rare-drop titles/price source button,
 * no /shedittracker command.
 */
package com.feet.utils.tracker

import com.feet.utils.ItemPrices
import com.feet.utils.modMessage
import com.feet.utils.noControlCodes
import com.feet.utils.tracker.ItemTrackerData.Companion.SKYBLOCK_COIN
import com.feet.utils.tracker.ItemTrackerData.TrackedItem
import java.util.Locale
import kotlin.math.abs

/** Tracker that lists items with amounts and prices and sums them into a profit line. */
abstract class FeetItemTracker<Data : ItemTrackerData>(
    name: String,
    fileName: String,
    dataClass: Class<Data>,
    createNewSession: () -> Data,
) : FeetTracker<Data>(name, fileName, dataClass, createNewSession) {

    /** Max item rows drawn (most valuable first). */
    open val itemsShown: Int get() = 15

    /** Hidden items don't count toward the profit total. */
    open val excludeHiddenItemsInPrice: Boolean get() = true

    open fun getPricePer(internalName: String): Double =
        if (internalName == SKYBLOCK_COIN) 1.0 else ItemPrices.price(internalName) ?: 0.0

    open fun addItem(internalName: String, amount: Int, name: String?) {
        modify { it.addItem(internalName, amount, name) }
        // Keep the session's hidden flag in sync with the saved total.
        val hidden = get(DisplayMode.TOTAL).items[internalName]?.hidden ?: return
        get(DisplayMode.SESSION).items[internalName]?.hidden = hidden
    }

    open fun addCoins(amount: Int) = addItem(SKYBLOCK_COIN, amount, "§6Coins")

    protected open fun itemsOf(data: Data): Map<String, TrackedItem> = data.items

    protected open fun removeItemFrom(data: Data, internalName: String) = data.removeItem(internalName)

    protected open fun toggleHideIn(data: Data, internalName: String, currentlyHidden: Boolean) =
        data.toggleItemHide(internalName, currentlyHidden)

    fun displayName(data: Data, internalName: String): String =
        data.names[internalName] ?: internalName.lowercase(Locale.US).split('_').joinToString(" ") { it.replaceFirstChar(Char::titlecase) }

    /**
     * Adds one row per item to [lines], most valuable first. Click hides/shows, Ctrl+Click removes.
     * Returns the summed value of the (non-hidden) items.
     */
    fun drawItems(data: Data, lines: MutableList<TrackerLine>, filter: (String) -> Boolean = { true }): Double {
        var profit = 0.0
        val items = itemsOf(data)
        val prices = HashMap<String, Long>()
        for ((internalName, item) in items) {
            if (!filter(internalName)) continue
            val price = (getPricePer(internalName) * item.totalAmount).toLong()
            if (inventoryOpen || !item.hidden) prices[internalName] = price
            if (!item.hidden || !excludeHiddenItemsInPrice) profit += price
        }

        val sorted = prices.entries.sortedByDescending { it.value }
        for ((internalName, price) in sorted.take(itemsShown)) {
            val item = items[internalName] ?: continue
            val cleanName = displayName(data, internalName)
            val hidden = item.hidden
            val amount = if (internalName == SKYBLOCK_COIN) item.timesGained else item.totalAmount
            val newDrop = System.currentTimeMillis() - item.lastTimeUpdated < 10_000
            val numberColor = if (newDrop) "§a§l" else "§7"
            val shownName = if (hidden) "§8§m${cleanName.noControlCodes}" else cleanName
            val priceText = formatCoin(price, gray = hidden)

            val tips = buildList {
                add(cleanName)
                add("")
                add("§7Gained §e${addSeparators(item.timesGained)} §7time${if (item.timesGained == 1L) "" else "s"}.")
                if (internalName != SKYBLOCK_COIN) add("§7Price each: §6${shortFormat(getPricePer(internalName))}")
                add("")
                if (newDrop) {
                    add("§aYou obtained this item recently.")
                    add("")
                }
                add("§eClick to " + (if (hidden) "show" else "hide") + "!")
                add("§eControl + Click to remove this item!")
            }

            lines.add(TrackerLine(" $numberColor${addSeparators(amount)}x §r$shownName§7: $priceText", tips) { ctrl ->
                if (ctrl) {
                    modify { removeItemFrom(it, internalName) }
                    modMessage("Removed $cleanName §efrom $name.")
                } else {
                    modify { toggleHideIn(it, internalName, hidden) }
                }
            })
        }
        if (sorted.size > itemsShown) lines.add(TrackerLine(" §8+${sorted.size - itemsShown} more"))
        return profit
    }

    /** "Total Profit: X coins" line, with per-[action] average in the tooltip. */
    fun addTotalProfit(lines: MutableList<TrackerLine>, profit: Double, totalAmount: Long, action: String) {
        val prefix = if (profit < 0) "§c" else "§6"
        val tips = buildList {
            if (totalAmount > 0) add("§7Profit per $action: $prefix${shortFormat(profit / totalAmount)}")
        }
        lines.add(TrackerLine("§e$displayMode Profit: $prefix${addSeparators(profit.toLong())} coins", tips))
    }

    companion object {
        fun addSeparators(value: Long): String = String.format(Locale.US, "%,d", value)

        fun shortFormat(value: Double): String {
            val a = abs(value)
            val sign = if (value < 0) "-" else ""
            return sign + when {
                a >= 1e9 -> String.format(Locale.US, "%.2fB", a / 1e9)
                a >= 1e6 -> String.format(Locale.US, "%.2fM", a / 1e6)
                a >= 1e3 -> String.format(Locale.US, "%.1fk", a / 1e3)
                else -> String.format(Locale.US, "%.0f", a)
            }
        }

        fun formatCoin(price: Long, gray: Boolean = false): String = (if (gray) "§7" else "§6") + shortFormat(price.toDouble())
    }
}

/** Item tracker split into buckets (e.g. dungeon floors), with a bucket selector row. */
abstract class FeetBucketedItemTracker<E : Enum<E>, Data : BucketedItemTrackerData<E>>(
    name: String,
    fileName: String,
    dataClass: Class<Data>,
    createNewSession: () -> Data,
) : FeetItemTracker<Data>(name, fileName, dataClass, createNewSession) {

    final override fun addItem(internalName: String, amount: Int, name: String?) =
        throw UnsupportedOperationException("Use addItem(bucket, internalName, amount, name) instead")

    fun addItem(bucket: E, internalName: String, amount: Int, name: String?) {
        modify { it.addItem(bucket, internalName, amount, name) }
        val hidden = get(DisplayMode.TOTAL).getBucketedItems(bucket)[internalName]?.hidden ?: return
        get(DisplayMode.SESSION).getBucketedItems(bucket)[internalName]?.hidden = hidden
    }

    final override fun addCoins(amount: Int) = throw UnsupportedOperationException("Use addCoins(bucket, amount) instead")

    fun addCoins(bucket: E, amount: Int) = addItem(bucket, SKYBLOCK_COIN, amount, "§6Coins")

    override fun itemsOf(data: Data): Map<String, TrackedItem> = data.selectedBucketItems

    // The selected bucket is a view choice, so apply removes/hides with the bucket the user is looking at.
    override fun removeItemFrom(data: Data, internalName: String) = data.removeItem(get(displayMode).selectedBucket, internalName)

    override fun toggleHideIn(data: Data, internalName: String, currentlyHidden: Boolean) =
        data.toggleItemHide(get(displayMode).selectedBucket, internalName, currentlyHidden)

    /** Selector row: click = next bucket, Ctrl+Click = previous. "All" = [nullLabel]. */
    fun addBucketSelector(lines: MutableList<TrackerLine>, data: Data, label: String, nullLabel: String = "All") {
        if (!inventoryOpen) return
        val current = data.selectedBucket?.let { data.bucketLabel(it) } ?: nullLabel
        lines.add(TrackerLine("§7$label: §b$current", listOf("§eClick for next ${data.bucketName()}.", "§eControl + Click for previous.")) { ctrl ->
            val universe: List<E?> = listOf<E?>(null) + data.selectableBuckets
            val index = universe.indexOf(data.selectedBucket).coerceAtLeast(0)
            val next = universe[(index + (if (ctrl) -1 else 1)).mod(universe.size)]
            modify { it.selectedBucket = next }
        })
    }
}
