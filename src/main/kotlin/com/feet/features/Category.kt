package com.feet.features

@ConsistentCopyVisibility
data class Category private constructor(val name: String) {
    companion object {

        /**
         * Map containing all the categories, with the key being the name.
         */
        val categories: LinkedHashMap<String, Category> = linkedMapOf()

        @JvmField
        val DUNGEON = custom("Dungeon")
        @JvmField
        val KUUDRA = custom("Kuudra")
        @JvmField
        val BOSS = custom("Boss")
        @JvmField
        val RENDER = custom("Render")
        @JvmField
        val SKYBLOCK = custom("Skyblock")
        @JvmField
        val NETHER = custom("Nether")
        @JvmField
        val RIFT = custom("Rift")

        /**
         * Returns a category with name provided.
         *
         * If a category with the same name has already been made, it won't reallocate.
         * Otherwise, it will be added to [categories].
         */
        fun custom(name: String): Category = categories.getOrPut(name) { Category(name) }
    }
}