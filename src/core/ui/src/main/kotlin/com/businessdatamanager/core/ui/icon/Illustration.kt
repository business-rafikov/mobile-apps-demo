package com.businessdatamanager.core.ui.icon

import androidx.annotation.DrawableRes
import com.businessdatamanager.core.model.text.IconRes
import com.businessdatamanager.core.ui.R

/**
 * The illustrative icons of the UI (`claude/main/ui.md`, *Icons*). A Fluent UI Emoji motif has a multicolored ([color])
 * and a black-and-white ([mono]) drawable; a Material Symbol has only [mono] and takes a theme colour in the
 * multicolored style.
 */
enum class Illustration(@DrawableRes val color: Int?, @DrawableRes val mono: Int) {
    ITEMS(R.drawable.ic_emoji_package_color, R.drawable.ic_emoji_package_mono),
    TASKS(R.drawable.ic_emoji_clipboard_color, R.drawable.ic_emoji_clipboard_mono),
    CONTACTS(R.drawable.ic_emoji_card_index_color, R.drawable.ic_emoji_card_index_mono),
    GROUPS(R.drawable.ic_emoji_busts_in_silhouette_color, R.drawable.ic_emoji_busts_in_silhouette_mono),
    CATEGORIES(R.drawable.ic_emoji_label_color, R.drawable.ic_emoji_label_mono),
    LOCATIONS(R.drawable.ic_emoji_round_pushpin_color, R.drawable.ic_emoji_round_pushpin_mono),
    SETTINGS(R.drawable.ic_emoji_gear_color, R.drawable.ic_emoji_gear_mono),
    ADD(R.drawable.ic_emoji_plus_color, R.drawable.ic_emoji_plus_mono),
    HOME(R.drawable.ic_emoji_house_color, R.drawable.ic_emoji_house_mono),
    DELETE(R.drawable.ic_emoji_wastebasket_color, R.drawable.ic_emoji_wastebasket_mono),
    SEARCH(
        R.drawable.ic_emoji_magnifying_glass_tilted_left_color,
        R.drawable.ic_emoji_magnifying_glass_tilted_left_mono
    ),
    EXPORT(R.drawable.ic_emoji_outbox_tray_color, R.drawable.ic_emoji_outbox_tray_mono),
    EMAIL(R.drawable.ic_emoji_envelope_color, R.drawable.ic_emoji_envelope_mono),
    CHAT(R.drawable.ic_emoji_speech_balloon_color, R.drawable.ic_emoji_speech_balloon_mono),
    SAVE(R.drawable.ic_emoji_floppy_disk_color, R.drawable.ic_emoji_floppy_disk_mono),
    FILTER(null, R.drawable.ic_action_filter),
    SHARE(null, R.drawable.ic_action_share);

    val icon: IconRes get() = IconRes(mono, color)
}
