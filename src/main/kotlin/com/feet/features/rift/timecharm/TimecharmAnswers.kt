package com.feet.features.rift.timecharm

import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import java.util.Optional

/** Leaves only the correct answer in the questions of Barry's protestors (SkyBlock Citizen Timecharm). */
object TimecharmAnswers {
    /** Compared by text: the options come in a random order. */
    private val ANSWERS = setOf(
        "Give 300 Motes", // Creed
        "Patience comes to those who wait.", // Dust
        "You might be on a bad proxy.", // Frankie
        "Barry said the Rift Herald is bought and paid for by the mob.", // Harriette
        "Berry said that his name is Barry.", // Stain
        "In 10 years.", // Violetta
        // Soma, 5 questions in a row
        "You are in the highest tax bracket, but the tax system is progressive.",
        "5",
        "They go from 0 to 20k, then to 40k, 70k and finally 100k+.",
        "From first to last they are 10%, 20%, 30%, 40% and 50%.",
        "32,000",
    )

    private val question = Regex("""Select (?:an option|the appropriate Barry rhetoric):""")
    private val option = Regex("""\[([^\[\]]+)]""")

    /** [message] with only the correct option, which keeps its click action; null if it isn't one of these questions. */
    fun solve(message: Component): Component? {
        val text = StringBuilder()
        val styles = ArrayList<Style>() // one per character
        message.visit({ style, part ->
            text.append(part)
            repeat(part.length) { styles += style }
            Optional.empty<Unit>()
        }, Style.EMPTY)

        val header = question.find(text) ?: return null
        val options = option.findAll(text, header.range.last + 1).toList()
        if (options.size < 2) return null
        val answer = options.singleOrNull { it.groupValues[1] in ANSWERS } ?: return null

        val result = Component.empty()
        fun copy(range: IntRange, change: (Style) -> Style = { it }) {
            var start = range.first
            for (i in range) if (i == range.last || styles[i + 1] != styles[i]) {
                result.append(Component.literal(text.substring(start, i + 1)).withStyle(change(styles[i])))
                start = i + 1
            }
        }
        copy(0..header.range.last)
        result.append(" ")
        copy(answer.range) { it.withColor(ChatFormatting.GREEN) }
        return result
    }
}
