package com.nuvio.tv.data.profile

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.nuvio.tv.R
import com.nuvio.tv.data.remote.supabase.AvatarCatalogItem

/** VYRO's own profile pictures, shipped in the app. The drawings are original. */
internal data class VyroAvatar(
    val key: String,
    @StringRes val nameRes: Int,
    val category: String,
    val colorHex: String,
    @DrawableRes val imageRes: Int
) {
    /** Stored in the profile, so it must never change. */
    val id: String get() = "vyro_$key"

    fun imageUrl(context: Context): String = "android.resource://${context.packageName}/$imageRes"

    fun toCatalogItem(context: Context, sortOrder: Int) = AvatarCatalogItem(
        id = id,
        displayName = context.getString(nameRes),
        imageUrl = imageUrl(context),
        category = category,
        sortOrder = sortOrder,
        bgColor = colorHex
    )
}

internal val VyroAvatars = listOf(
    VyroAvatar("fox", R.string.avatar_name_fox, "animals", "#2B4C7E", R.drawable.avatar_vyro_fox),
    VyroAvatar("cat", R.string.avatar_name_cat, "animals", "#7A4FA3", R.drawable.avatar_vyro_cat),
    VyroAvatar("panda", R.string.avatar_name_panda, "animals", "#3F8F6B", R.drawable.avatar_vyro_panda),
    VyroAvatar("frog", R.string.avatar_name_frog, "animals", "#E0A12E", R.drawable.avatar_vyro_frog),
    VyroAvatar("owl", R.string.avatar_name_owl, "animals", "#1F6F78", R.drawable.avatar_vyro_owl),
    VyroAvatar("penguin", R.string.avatar_name_penguin, "animals", "#C65A7C", R.drawable.avatar_vyro_penguin),
    VyroAvatar("robot", R.string.avatar_name_robot, "creatures", "#30343F", R.drawable.avatar_vyro_robot),
    VyroAvatar("alien", R.string.avatar_name_alien, "creatures", "#2A2660", R.drawable.avatar_vyro_alien),
    VyroAvatar("ghost", R.string.avatar_name_ghost, "creatures", "#5661D6", R.drawable.avatar_vyro_ghost),
    VyroAvatar("monster", R.string.avatar_name_monster, "creatures", "#F08A5D", R.drawable.avatar_vyro_monster),
    VyroAvatar("octopus", R.string.avatar_name_octopus, "creatures", "#14708C", R.drawable.avatar_vyro_octopus),
    VyroAvatar("dragon", R.string.avatar_name_dragon, "creatures", "#A33B4B", R.drawable.avatar_vyro_dragon),
    VyroAvatar("popcorn", R.string.avatar_name_popcorn, "movienight", "#234A9C", R.drawable.avatar_vyro_popcorn),
    VyroAvatar("astronaut", R.string.avatar_name_astronaut, "movienight", "#121A3A", R.drawable.avatar_vyro_astronaut),
    VyroAvatar("star", R.string.avatar_name_star, "movienight", "#3B2F6B", R.drawable.avatar_vyro_star),
    VyroAvatar("moon", R.string.avatar_name_moon, "movienight", "#0F2038", R.drawable.avatar_vyro_moon),
    VyroAvatar("tape", R.string.avatar_name_tape, "movienight", "#D9534F", R.drawable.avatar_vyro_tape),
    VyroAvatar("cloud", R.string.avatar_name_cloud, "movienight", "#4AA3DF", R.drawable.avatar_vyro_cloud)
)

internal fun vyroAvatarCatalog(context: Context): List<AvatarCatalogItem> =
    VyroAvatars.mapIndexed { index, avatar -> avatar.toCatalogItem(context, index) }
