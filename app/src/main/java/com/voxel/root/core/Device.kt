package com.voxel.root.core

import android.os.Build

/** Headsets the engine supports, keyed by the `ro.product.device` codename. */
enum class Headset(val codename: String, val label: String) {
    QUEST_3("eureka", "Quest 3"),
    QUEST_3S("panther", "Quest 3S"),
    QUEST_2("hollywood", "Quest 2"),
    QUEST_PRO("seacliff", "Quest Pro");

    /** Quest 2 and Quest Pro use the q2 engine and its loopback root channel. */
    val usesQ2Channel: Boolean
        get() = this == QUEST_2 || this == QUEST_PRO

    companion object {
        fun detect(): Headset? = entries.firstOrNull { it.codename == Build.DEVICE }
    }
}

// Made by dup3r
