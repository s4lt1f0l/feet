package com.feet.utils.skyblock

import com.feet.utils.noControlCodes

import com.google.common.collect.ImmutableMultimap
import com.mojang.authlib.GameProfile
import com.mojang.authlib.properties.Property
import com.mojang.authlib.properties.PropertyMap
import com.feet.FeetMod.mc
import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.CustomData
import net.minecraft.world.item.component.ItemLore
import net.minecraft.world.item.component.ResolvableProfile
import java.util.*

const val ID = "id"
const val UUID_STRING = "uuid"

inline val ItemStack.customData: CompoundTag
    get() =
        getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()

inline val ItemStack.itemId: String
    get() =
        customData.getString(ID).orElse("")!!

inline val CompoundTag.itemId: String
    get() =
        getString(ID).orElse("")!!

inline val ItemStack.itemUUID: String
    get() =
        customData.getString(UUID_STRING).orElse("")!!

inline val ItemStack.lore: List<Component>
    get() =
        getOrDefault(DataComponents.LORE, ItemLore.EMPTY).styledLines()

inline val ItemStack.loreString: List<String>
    get() =
        lore.map { it.string }

val ItemStack.texture: String?
    get() =
        get(DataComponents.PROFILE)?.partialProfile()?.properties?.get("textures")?.firstOrNull()?.value

val strengthRegex = Regex("""^Strength:\s*\+([\d,]+(?:\.\d+)?)""")

inline val ItemStack.weaponStrength: Double
    get() = loreString.firstNotNullOfOrNull { line ->
        strengthRegex.find(line.noControlCodes.trim())?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
    } ?: 0.0

inline val ItemStack.strength: Int
    get() = weaponStrength.toInt()

fun createSkullStack(textureHash: String): ItemStack {
    val stack = ItemStack(Items.PLAYER_HEAD)

    val property = Property(
        "textures",
        Base64.getEncoder().encodeToString("{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/$textureHash\"}}}".toByteArray())
    )
    val multimap = ImmutableMultimap.builder<String, Property>().put("textures", property).build()
    val gameProfile = GameProfile(UUID.randomUUID(), "_", PropertyMap(multimap))

    stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(gameProfile))
    return stack
}

fun ItemStack.hasGlint(): Boolean =
    components.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE) != null

fun EquipmentSlot.isItem(itemId: String): Boolean =
    mc.player?.getItemBySlot(this)?.itemId == itemId
