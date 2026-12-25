package com.businessdatamanager.core.model.text

/**
 * An icon as Android drawable resource IDs: [mono] takes the content colour, [color] is the multicolored picture of the
 * icon style setting (`claude/main/ui.md`, *Icons*). Without [color], [mono] takes the primary colour in that style.
 */
data class IconRes(val mono: Int, val color: Int? = null)
