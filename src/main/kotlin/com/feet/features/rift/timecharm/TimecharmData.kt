package com.feet.features.rift.timecharm

import com.feet.utils.skyblock.Island
import net.minecraft.world.phys.Vec3

class Need(val id: String, val name: String, val count: Int = 1)

/**
 * One step of the guide. [id] is saved to disk: never rename one.
 * Done when you have all [needs] at once or when [doneChat] appears in chat; with neither it's ticked by hand.
 */
class Step(
    val id: String,
    val title: String,
    val pos: Vec3? = null,
    val island: Island = Island.Rift,
    val needs: List<Need> = emptyList(),
    val doneChat: String? = null,
    val tip: String? = null,
)

class Charm(val itemId: String, val name: String, val gate: String, val steps: List<Step>)

/** Steps to all 8 Timecharms. Data: hypixelskyblock.minecraft.wiki, item ids and names from NEU-REPO. */
object TimecharmData {
    private fun at(x: Int, y: Int, z: Int) = Vec3(x.toDouble(), y.toDouble(), z.toDouble())

    private fun secure(charm: String) = Step("$charm.secure", "Secure it in the Rift Gallery", at(14, 56, 79))

    /** Talk in the Rift, do the task on [island], report back. The task's chat line is the same for every Eleanor. */
    private fun eleanor(n: String, rift: Vec3, island: Island, pos: Vec3?, place: String, wear: String, pet: String, hold: String, then: String) = listOf(
        Step("8.e$n.talk", "Talk to Eleanor $n", rift, doneChat = "Goldsworth $n: Confirm your identity for me"),
        Step("8.e$n.do", "Eleanor $n: $place", pos, island, doneChat = "You sense a watchful presence",
            tip = "Wear (full set): $wear\nLegendary pet: $pet\nHold: $hold\nThen: $then"),
        Step("8.e$n.claim", "Return to Eleanor $n", rift, doneChat = "Goldsworth $n: You've proven your identity"),
    )

    private val ELEANORS = listOf(
        eleanor(
            "I", at(0, 115, 36), Island.DeepCaverns, at(-29, 42, -427), "Slimehill, Deep Caverns",
            "Heat, Flamebreaker, Sorrow, Divan", "Armadillo, Mithril Golem, Scatha, Silverfish, Snail", "any drill",
            "sneak twice within 1s in the right part of Slimehill",
        ),
        eleanor(
            "V", at(6, 151, 23), Island.FarmingIsland, at(128, 82, -286), "carrot field, The Barn",
            "Cropie, Squash, Fermento, Helianthus", "Elephant, Mooshroom Cow", "Euclid's, Gauss, Turing, Newton, Pythagorean or Eclipse tool, or an upgrade",
            "type \"Eleanor is the best!\" in chat",
        ),
        eleanor(
            "VII", at(8, 180, 38), Island.ThePark, at(-467, 127, -83), "Jungle Island, The Park",
            "Golden, Gold Hunter, Divan, Diver's", "Ocelot", "any axe (shown: Treecapitator)", "break the jungle logs there",
        ),
        eleanor(
            "IX", at(38, 130, 42), Island.DwarvenMines, at(-151, 200, -72), "cave in the Dwarven Mines",
            "Sponge, Shark Scale, Nutcracker, Gold / Diamond Hunter, Diver's, Abyssal, Thunder + Thunderbolt Necklace", "Flying Fish, Ammonite", "any fishing rod",
            "splash yourself with a potion. Cave entrance: -121 205 -60",
        ),
        eleanor(
            "X", at(24, 155, 43), Island.SpiderDen, null, "Arachne's Burrow or Sanctuary, Spider's Den",
            "any dragon, Kuudra or Wither set, Necromancer Lord, Final Destination, Reaper, Frozen Blaze and others",
            "Wolf, Ender Dragon, Golden Dragon, Enderman, Kuudra, Phoenix, Tiger",
            "Hyperion and other Necron's Blades, Livid Dagger, Shadow Fury, Giant's Sword, Dark Claymore, AotD and others",
            "vanish: /hub or disconnect",
        ),
    ).flatten().toTypedArray()

    val charms: List<Charm> = listOf(
        Charm(
            "RIFT_TROPHY_WYLDLY_SUPREME", "Supreme Timecharm",
            gate = "Black Lagoon needs 4:00",
            steps = listOf(
                Step("1.sword", "Talk to the 3 Argofay Threebrothers, buy a Wyld Sword", at(-93, 77, 109), needs = listOf(Need("WYLD_SWORD", "Wyld Sword")),
                    tip = "Others at -98 77 154 and -136 76 113. Costs 333 Motes + 3 Shy Crux"),
                Step("1.hook", "Talk to Bughunter, buy a Larva Hook from Bugshopper", at(-85, 109, 97), needs = listOf(Need("LARVA_HOOK", "Larva Hook")),
                    tip = "Bugshopper: -95 111 95. Costs 6 Shy Crux"),
                Step("1.silk", "Bring Bughunter 1 Larva Silk, then 6 more", at(-85, 109, 97), needs = listOf(Need("SILKWIRE_STICK", "Silkwire Stick")),
                    tip = "Hook larvae in the branches"),
                Step("1.odonata", "Catch 4 Bottled Odonata", at(-95, 111, 95), needs = listOf(Need("BOTTLED_ODONATA", "Bottled Odonata", 4)),
                    tip = "Empty bottle: 2 Shy Crux + 400 Motes. Show one to Bughunter, then look at an Odonata within 3 blocks for 3s"),
                Step("1.spine", "Kill Deadgehogs for 24 Spines", at(-118, 70, 38), needs = listOf(Need("DEADGEHOG_SPINE", "Deadgehog Spine", 24)),
                    tip = "12 more for the Leech Sword"),
                Step("1.pad", "Kill Lagoon Leeches for 32 Lil' Pads", at(-163, 68, 74), needs = listOf(Need("LIL_PAD", "Lil' Pad", 32)),
                    tip = "They spawn when you enter the water. Keep extra pads to cross to the Lagoon Hut"),
                Step("1.paper", "Ask Dr. Hibble, then get the paper from Kay", at(-191, 69, 59), needs = listOf(Need("VERY_SCIENTIFIC_PAPER", "Very Scientific Paper")),
                    tip = "Dr. Hibble: -79 74 10"),
                Step("1.edwin", "Give the paper to Dr. Edwin", at(-79, 74, 10), doneChat = "Dr. Edwin: I can send you to the Leeches Lair"),
                Step("1.leech", "Kill Leech Supreme", at(-79, 74, 10), needs = listOf(Need("LEECH_SUPREME_FRAGMENT", "Leech Supreme Fragment", 8)),
                    tip = "8 per kill, respawns in 40s: 4 for the charm, 4 for the Leech Sword. 12 more needed for charm 7"),
                Step("1.leechsword", "Craft a Leech Sword", needs = listOf(Need("LEECH_SWORD", "Leech Sword")),
                    tip = "12 Spines + 4 Fragments + Wyld Sword. Needed for charm 5"),
                Step("1.craft", "Craft the Supreme Timecharm", needs = listOf(Need("RIFT_TROPHY_WYLDLY_SUPREME", "Supreme Timecharm")),
                    tip = "4 Odonata, 32 Lil' Pads, 24 Spines, 4 Fragments"),
                Step("1.elise", "Show it to Elise in the Wizard Tower", at(-50, 123, 69), doneChat = "Elise: Use the warp to the gallery",
                    tip = "This opens the Rift Gallery. She gives the Rift Necklace after you secure it"),
                secure("1"),
            ),
        ),
        Charm(
            "RIFT_TROPHY_MIRRORED", "mrahcemiT esrevrorriM",
            gate = "West Village and Mirrorverse need 3:00 and the Supreme Timecharm secured",
            steps = listOf(
                Step("2.okron", "Get the Warding Diamathame from Sorcerer Okron", at(-52, 71, -99), needs = listOf(Need("WAND_OF_WARDING", "Warding Diamathame")),
                    tip = "Given at the start of the quest. Keep it: the Walk of Fame needs it"),
                Step("2.gloves", "Vacuum 4 flies, 4 spiders, 4 silverfish, buy Disinfestor Gloves from Kat", at(-34, 71, -90), needs = listOf(Need("DISINFESTOR_GLOVES", "Disinfestor Gloves")),
                    tip = "Costs 12 Shadow Crux. Keep them for Shen's Ringalia"),
                Step("2.crux", "Get 10 Shadow Crux and 10,000 Motes", at(-61, 70, -48), needs = listOf(Need("SHADOW_CRUX", "Shadow Crux", 10))),
                Step("2.rooms", "Clear the 7 Mirrorverse rooms", at(-83, 65, -118),
                    tip = "Rift Time is frozen inside. Feet's Mirrorverse Parkour and Dance Room Helper cover rooms 2, 4, 6, 7"),
                Step("2.buy", "Buy it from ttemme .rD in the reward room", at(-293, 56, -87), needs = listOf(Need("RIFT_TROPHY_MIRRORED", "mrahcemiT esrevrorriM"))),
                secure("2"),
            ),
        ),
        Charm(
            "RIFT_TROPHY_CHICKEN_N_EGG", "Chicken N Egg Timecharm",
            gate = "Dreadfarm needs the Supreme Timecharm secured",
            steps = listOf(
                Step("3.wand", "Talk to Shania to get the Wand of Farming", at(-48, 73, -161), needs = listOf(Need("FARMING_WAND", "Wand of Farming")),
                    tip = "Crops only drop with this wand"),
                Step("3.blowgun", "Harvest 60 Wilted Berberis, craft a Berberis Blowgun", at(-63, 72, -139), needs = listOf(Need("BERBERIS_BLOWGUN", "Berberis Blowgun")),
                    tip = "Dead bushes with purple particles"),
                Step("3.bunches", "Craft 4 Berberis, 3 Caducous, 3 Agaricus bunches", at(-63, 72, -139), needs = listOf(Need("WILTED_BERBERIS_BUNCH", "Wilted Berberis Bunch", 4), Need("CADUCOUS_STEM_BUNCH", "Caducous Stem Bunch", 3), Need("AGARICUS_CAP_BUNCH", "Agaricus Cap Bunch", 3)),
                    tip = "20 crops each. Caducous: top to bottom. Agaricus: look at a brown mushroom until it turns red"),
                Step("3.proto", "Give Shania 2 of each bunch", at(-48, 73, -161), needs = listOf(Need("PROTOCHICKEN", "Proto-Chicken"))),
                Step("3.eggs", "Shoot chickens for 8 Metaphoric Eggs", at(-49, 73, -153), needs = listOf(Need("METAPHORIC_EGG", "Metaphoric Egg", 8)),
                    tip = "Use the Berberis Blowgun"),
                Step("3.craft", "Craft the Chicken N Egg Timecharm", needs = listOf(Need("RIFT_TROPHY_CHICKEN_N_EGG", "Chicken N Egg Timecharm")),
                    tip = "2 Berberis, 1 Caducous, 1 Agaricus bunch, 8 Eggs, Proto-Chicken"),
                secure("3"),
            ),
        ),
        Charm(
            "RIFT_TROPHY_CITIZEN", "SkyBlock Citizen Timecharm",
            gate = "Village Plaza needs 8:00, and mrahcemiT esrevrorriM and Chicken N Egg secured",
            steps = listOf(
                Step("4.barry", "Talk to Barry in Barry HQ", at(-45, 55, -142), doneChat = "Barry: Go and hear a protestor's complaint"),
                Step("4.creed", "Convince Creed", at(-16, 74, -112), doneChat = "Creed: I'll support Barry",
                    tip = "Hear the complaint, tell Barry, come back and answer.\nAnswer: Give 300 Motes"),
                Step("4.dust", "Convince Dust", at(-12, 72, -101), doneChat = "Dust: It's so simple, but so true",
                    tip = "Hear the complaint, tell Barry, come back and answer.\nAnswer: Patience comes to those who wait."),
                Step("4.frankie", "Convince Frankie", at(-5, 74, -112), doneChat = "Frankie: That fixed it",
                    tip = "Hear the complaint, tell Barry, come back and answer.\nAnswer: You might be on a bad proxy."),
                Step("4.harriette", "Convince Harriette", at(-2, 75, -109), doneChat = "Harriette: They should say so on the cover",
                    tip = "Hear the complaint, tell Barry, come back and answer.\nAnswer: ...the Rift Herald is bought and paid for by the mob."),
                Step("4.stain", "Convince Stain", at(-7, 72, -101), doneChat = "Stain: Barry, the famous wizard",
                    tip = "Hear the complaint, tell Barry, come back and answer.\nAnswer: Berry said that his name is Barry."),
                Step("4.violetta", "Convince Violetta", at(-5, 74, -106), doneChat = "Violetta: Incredible! How did you figure it out",
                    tip = "Hear the complaint, tell Barry, come back and answer.\nAnswer: In 10 years."),
                Step("4.soma", "Convince Soma", at(-17, 75, -108), doneChat = "Soma: It's not that bad after all",
                    tip = "Hear the complaint, tell Barry, come back and answer.\nAnswers: highest bracket, but progressive → 5 → 20k, 40k, 70k, 100k+ → 10/20/30/40/50% → 32,000"),
                Step("4.pen", "Get Barry's Montgray Pen from Barry", at(-45, 55, -142), needs = listOf(Need("BARRY_PEN", "Barry's Montgray Pen"))),
                Step("4.crux", "Kill Scribes for 16 Scribe Crux", at(2, 71, -90), needs = listOf(Need("SCRIBE_CRUX", "Scribe Crux", 16))),
                Step("4.box", "Trade at the Old Election Box in Barry HQ", at(-68, 57, -150), needs = listOf(Need("RIFT_TROPHY_CITIZEN", "SkyBlock Citizen Timecharm"))),
                secure("4"),
            ),
        ),
        Charm(
            "RIFT_TROPHY_LAZY_LIVING", "Living Timecharm",
            gate = "Living Cave needs 5:00 and SkyBlock Citizen secured",
            steps = listOf(
                Step("5.pickaxe", "Craft a Self-Recursive Pickaxe", at(14, 72, -150), needs = listOf(Need("SELF_RECURSIVE_PICKAXE", "Self-Recursive Pickaxe")),
                    tip = "6 Nullified Metal (Autonulls) + 24 Wilted Berberis + Leech Sword"),
                Step("5.spawns", "Mine 24 Living Metal, craft the 4 armor spawns", at(14, 69, -198), needs = listOf(Need("LM_EGG_CAP", "Living Metal Capspawn"), Need("LM_EGG_CHEST", "Living Metal Chestspawn"), Need("LM_EGG_LEGS", "Living Metal Pantspawn"), Need("LM_EGG_BOOTS", "Living Metal Bootspawn")),
                    tip = "Keep mining without a break: up to 5x"),
                Step("5.suit", "Use the spawns until your armor is 100% Living Metal", at(14, 69, -198),
                    tip = "Required: without it Living Stillness takes 60s of Rift Time per second"),
                Step("5.pungi", "Craft a Frozen Water Pungi", at(14, 48, -197), needs = listOf(Need("FROZEN_WATER_PUNGI", "Frozen Water Pungi")),
                    tip = "128 Frozen Water (ice in Living Stillness) + 8 Nullified Metal. Keep it for the Walk of Fame"),
                Step("5.metal", "Mine 160 Living Metal", at(14, 48, -197), needs = listOf(Need("LIVING_METAL", "Living Metal", 160)),
                    tip = "Doubled in Living Stillness"),
                Step("5.crux", "Kill Frozilles for 20 Frosty Crux", at(14, 48, -197), needs = listOf(Need("FROSTY_CRUX", "Frosty Crux", 20))),
                Step("5.craft", "Craft the Living Timecharm", needs = listOf(Need("RIFT_TROPHY_LAZY_LIVING", "Living Timecharm")),
                    tip = "160 Living Metal + 20 Frosty Crux"),
                secure("5"),
            ),
        ),
        Charm(
            "RIFT_TROPHY_SLIME", "Globulate Timecharm",
            gate = "Colosseum needs 15:00 and the Living Timecharm secured",
            steps = listOf(
                Step("6.bacte", "Defeat Bacte for 8 Fragments", at(-135, 70, -52), needs = listOf(Need("BACTE_FRAGMENT", "Bacte Fragment", 8)),
                    tip = "8 per kill. 28 needed in total (8 here, 8 for Reed, 12 for Bloodbadges) = 4 kills"),
                Step("6.crux", "Kill Shies for 20 Shy Crux", at(-81, 70, 112), needs = listOf(Need("SHAME_CRUX", "Shy Crux", 20))),
                Step("6.craft", "Craft the Globulate Timecharm", needs = listOf(Need("RIFT_TROPHY_SLIME", "Globulate Timecharm"))),
                secure("6"),
            ),
        ),
        Charm(
            "RIFT_TROPHY_VAMPIRIC", "Vampiric Timecharm",
            gate = "Barrier Street needs 10:00 and the Globulate Timecharm secured",
            steps = listOf(
                Step("7.anchor", "Craft a Living Metal Anchor", at(14, 69, -198), needs = listOf(Need("LIVING_METAL_ANVIL", "Living Metal Anchor")),
                    tip = "9 Living Metal Hearts (calm a snake with the Pungi, mine it to the head) + 128 Living Metal"),
                Step("7.boat", "Give Reed all 5 parts, buy the Rift Boat", at(-212, 73, 61), needs = listOf(Need("REED_BOAT", "Rift Boat")),
                    tip = "In order: 16 Larva Silk, 64 Wilted Berberis, 128 Half-Eaten Carrot (Half-Eaten Cave, -10 70 2), Anchor, 8 Bacte Fragments. Then 25,000 Motes"),
                Step("7.deer", "Cross the Photon Pathway, talk to Deer", at(139, 71, -12),
                    tip = "Or pay Phaser (60 71 -88) 150,000 Motes to skip. Have the Rift Boat in your inventory"),
                Step("7.melon", "Kill vampires, craft a Healing Melon", at(168, 77, 80), needs = listOf(Need("HEALING_MELON", "Healing Melon")),
                    tip = "12 Vampiric Melons"),
                Step("7.maddox", "Show the Healing Melon to Maddox", at(205, 78, 45), doneChat = "Maddox the Slayer: Very good", tip = "Starts Vampire Slayer"),
                Step("7.slayer", "Reach Vampire Slayer 3", at(205, 78, 45),
                    tip = "Needed to craft Bloodbadges. Steak Stake (level 2): 18 Coven Seals + 3 Berberis Bunches"),
                Step("7.badges", "Craft 6 Bloodbadges", needs = listOf(Need("BLOODBADGE", "Bloodbadge", 6)),
                    tip = "Total: 384 Coven Seal, 12 Bacte and 12 Leech Supreme Fragments, 12 each of Shy, Shadow, Volt, Scribe, Frosty, Splatter Crux"),
                Step("7.bunch", "Craft 3 Wilted Berberis Bunches", at(-63, 72, -139), needs = listOf(Need("WILTED_BERBERIS_BUNCH", "Wilted Berberis Bunch", 3))),
                Step("7.craft", "Craft the Vampiric Timecharm", needs = listOf(Need("RIFT_TROPHY_VAMPIRIC", "Vampiric Timecharm"))),
                secure("7"),
            ),
        ),
        Charm(
            "RIFT_TROPHY_MOUNTAIN", "Celestial Timecharm",
            gate = "Mountaintop needs 9:00 and the Vampiric Timecharm secured",
            steps = listOf(
                Step("8.pickaxe", "Buy an Anti-Sentient Pickaxe from Chipper McPickaxe", at(17, 102, 27), needs = listOf(Need("ANTI_SENTIENT_PICKAXE", "Anti-Sentient Pickaxe")),
                    tip = "24,999 Motes. Old Timer (17 98 19) explains the ores"),
                Step("8.gun", "Mine 32 Youngite, craft a Time Gun", at(17, 102, 27), needs = listOf(Need("TIME_GUN", "Time Gun")),
                    tip = "+ Berberis Blowgun. Needs Timite collection 1"),
                Step("8.eon", "Craft an Eon Pickaxe", needs = listOf(Need("EON_PICKAXE", "Eon Pickaxe")),
                    tip = "32 Youngite + Anti-Sentient Pickaxe. Needed to mine Timite"),
                Step("8.chrono", "Craft a Chrono Pickaxe", needs = listOf(Need("CHRONO_PICKAXE", "Chrono Pickaxe")),
                    tip = "64 Timite + Eon Pickaxe. Needed to mine Obsolite. Time Gun: 2s per stage"),
                Step("8.mats", "Gather the Ringalia materials", needs = listOf(Need("YOUNGITE", "Youngite", 20), Need("TIMITE", "Timite", 20), Need("OBSOLITE", "Obsolite", 20), Need("PUFF_CRUX", "Puff Crux", 64)),
                    tip = "Puffs: 10% per kill, better when chained"),
                *ELEANORS,
                Step("8.ringalia", "Buy Shen's Ringalia from Eleanor X", at(24, 155, 43), needs = listOf(Need("SHENS_RINGALIA", "Shen's Ringalia")),
                    tip = "After all 5 Eleanors. Also 25,000 Motes + Disinfestor Gloves"),
                Step("8.fame1", "Walk of Fame 1: trace the heart with the Warding Diamathame", at(-224, 18, 97),
                    tip = "Enter through Argofay Doorholder (-5 181 25). Each room's NPC asks for one of your Timecharms: here Chicken N Egg"),
                Step("8.fame2", "Walk of Fame 2: jump where the mirror shows blocks", tip = "Asks for mrahcemiT esrevrorriM"),
                Step("8.fame3", "Walk of Fame 3: pass the Temporal Pillars", at(-224, 18, 42), tip = "Asks for SkyBlock Citizen"),
                Step("8.fame4", "Walk of Fame 4: calm the snake with the Pungi and mine it", at(-223, 18, 4), tip = "Asks for Living. Bring the Pungi and a pickaxe"),
                Step("8.fame5", "Walk of Fame 5: hit the Globowls into B", at(-223, 18, -12), tip = "Asks for Globulate"),
                Step("8.fame6", "Walk of Fame 6: break both Blood Effigies within 1:30", at(-223, 18, -50), doneChat = "Spike: Fancy that",
                    tip = "Asks for Vampiric. One is up the tree to the right, one through the castle room on the left"),
                Step("8.obo", "Show Shen's Ringalia to Obo", at(-228, 22, -63), doneChat = "Obo: You can go in"),
                Step("8.shen", "Solve 3 button sequences in the Cerebral Citadel", at(-260, 19, -68), needs = listOf(Need("RIFT_TROPHY_MOUNTAIN", "Celestial Timecharm")),
                    tip = "Stone buttons, counted from the left: 1) light every lamp 2) 2-4-6 3) 2-5-6-7. Left wooden button resets, right one picks the sequence"),
                secure("8"),
            ),
        ),
    )

    /** Every item id the guide cares about. */
    val itemIds: Set<String> = charms.flatMapTo(HashSet()) { charm -> charm.steps.flatMap { it.needs }.map { it.id } + charm.itemId }
}
