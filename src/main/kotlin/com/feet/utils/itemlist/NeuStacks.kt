package com.feet.utils.itemlist

import com.feet.FeetMod.mc
import com.google.common.collect.ImmutableMultimap
import com.mojang.authlib.GameProfile
import com.mojang.authlib.properties.Property
import com.mojang.authlib.properties.PropertyMap
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.DyedItemColor
import net.minecraft.world.item.component.ItemLore
import net.minecraft.world.item.component.ResolvableProfile
import java.util.UUID

/** Builds display ItemStacks for NEU-REPO items (cached). Client thread only. */
object NeuStacks {
    private val cache = HashMap<String, ItemStack>()
    private val modelRegex = Regex("""ItemModel:"([a-z0-9_.-]+):([a-z0-9_./-]+)"""")
    private val textureRegex = Regex("""Value:"([A-Za-z0-9+/=]+)"""")
    private val colorRegex = Regex("""color:(\d+)""")

    fun clear() { cache.clear(); textured.clear() }

    /** Stack for a repo id; SKYBLOCK_COIN and unknown ids get a placeholder. */
    fun stack(id: String): ItemStack = cache.getOrPut(id) {
        val item = NeuRepo.items[id]
        when {
            item != null -> build(item)
            id == "SKYBLOCK_COIN" -> ItemStack(Items.GOLD_NUGGET).apply { set(DataComponents.CUSTOM_NAME, Component.literal("§6Coins")) }
            else -> ItemStack(Items.BARRIER).apply { set(DataComponents.CUSTOM_NAME, Component.literal("§c$id")) }
        }
    }

    private val textured = HashMap<String, ItemStack>()

    /** [id]'s stack with its skull texture swapped (skin variants / animation frames). */
    fun withTexture(id: String, texture: String): ItemStack = textured.getOrPut("$id|$texture") {
        stack(id).copy().apply { set(DataComponents.PROFILE, profile(texture)) }
    }

    private fun build(item: NeuItem): ItemStack {
        val model = modelRegex.find(item.nbt)
        val base: Item = model?.takeIf { it.groupValues[1] == "minecraft" }?.let { itemById("minecraft:" + it.groupValues[2]) }
            ?: legacy(item.legacyItemId, item.damage)
        val stack = ItemStack(base)
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(item.displayName))
        stack.set(DataComponents.LORE, ItemLore(item.lore.map { Component.literal(it) }))
        // Hypixel's own models only exist with their resource pack loaded.
        model?.takeIf { it.groupValues[1] != "minecraft" }?.let {
            val modelId = Identifier.fromNamespaceAndPath(it.groupValues[1], it.groupValues[2])
            if (mc.resourceManager.getResource(Identifier.fromNamespaceAndPath(modelId.namespace, "items/${modelId.path}.json")).isPresent)
                stack.set(DataComponents.ITEM_MODEL, modelId)
        }
        if (base == Items.PLAYER_HEAD) textureRegex.find(item.nbt)?.let { stack.set(DataComponents.PROFILE, profile(it.groupValues[1])) }
        if ("ench:[" in item.nbt) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
        colorRegex.find(item.nbt)?.let { m -> if ("leather" in item.legacyItemId) stack.set(DataComponents.DYED_COLOR, DyedItemColor(m.groupValues[1].toInt())) }
        return stack
    }

    private fun profile(texture: String): ResolvableProfile {
        val multimap = ImmutableMultimap.builder<String, Property>().put("textures", Property("textures", texture)).build()
        return ResolvableProfile.createResolved(GameProfile(UUID.nameUUIDFromBytes(texture.toByteArray()), "_", PropertyMap(multimap)))
    }

    private fun itemById(id: String): Item? =
        Identifier.tryParse(id)?.let { BuiltInRegistries.ITEM.getOptional(it).orElse(null) }?.takeIf { it != Items.AIR }

    private val COLORS = listOf("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black")
    private val DYES = listOf("ink_sac", "red_dye", "green_dye", "cocoa_beans", "lapis_lazuli", "purple_dye", "cyan_dye", "light_gray_dye", "gray_dye", "pink_dye", "lime_dye", "yellow_dye", "light_blue_dye", "magenta_dye", "orange_dye", "bone_meal")

    /** 1.8 item id + damage → modern item, for the few entries without a minecraft ItemModel. */
    private fun legacy(id: String, damage: Int): Item {
        val name = id.removePrefix("minecraft:")
        val color = COLORS.getOrNull(damage) ?: "white"
        val mapped = when (name) {
            "skull" -> if (damage == 3) "player_head" else "skeleton_skull"
            "dye" -> DYES.getOrNull(damage) ?: "ink_sac"
            "wool" -> "${color}_wool"
            "stained_glass" -> "${color}_stained_glass"
            "stained_glass_pane" -> "${color}_stained_glass_pane"
            "stained_hardened_clay" -> "${color}_terracotta"
            "carpet" -> "${color}_carpet"
            "banner" -> "${COLORS.getOrNull(15 - damage) ?: "white"}_banner"
            "fish" -> listOf("cod", "salmon", "tropical_fish", "pufferfish").getOrNull(damage) ?: "cod"
            "cooked_fish" -> if (damage == 1) "cooked_salmon" else "cooked_cod"
            "red_flower" -> listOf("poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip", "oxeye_daisy").getOrNull(damage) ?: "poppy"
            "yellow_flower" -> "dandelion"
            "log" -> listOf("oak_log", "spruce_log", "birch_log", "jungle_log").getOrNull(damage) ?: "oak_log"
            "log2" -> if (damage == 1) "dark_oak_log" else "acacia_log"
            "planks" -> listOf("oak_planks", "spruce_planks", "birch_planks", "jungle_planks", "acacia_planks", "dark_oak_planks").getOrNull(damage) ?: "oak_planks"
            "sapling" -> listOf("oak_sapling", "spruce_sapling", "birch_sapling", "jungle_sapling", "acacia_sapling", "dark_oak_sapling").getOrNull(damage) ?: "oak_sapling"
            "leaves" -> listOf("oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves").getOrNull(damage) ?: "oak_leaves"
            "spawn_egg" -> "pig_spawn_egg"
            "golden_horse_armor" -> "golden_horse_armor"
            "melon" -> "melon_slice"
            "reeds" -> "sugar_cane"
            "speckled_melon" -> "glistering_melon_slice"
            "firework_charge" -> "firework_star"
            "fireworks" -> "firework_rocket"
            "lit_pumpkin" -> "jack_o_lantern"
            "web" -> "cobweb"
            else -> name
        }
        return itemById("minecraft:$mapped") ?: Items.PAPER
    }
}
