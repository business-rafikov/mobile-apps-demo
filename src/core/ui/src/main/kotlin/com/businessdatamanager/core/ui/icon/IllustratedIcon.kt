package com.businessdatamanager.core.ui.icon

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.businessdatamanager.core.model.text.IconRes
import com.businessdatamanager.core.ui.theme.LocalMulticoloredIcons

/**
 * Draws [illustration] in the icon style of the theme ([LocalMulticoloredIcons]). Black-and-white icons take the
 * content colour, so they work in light and dark themes.
 *
 * @param contentDescription `null` when a text next to the icon already says what it means
 */
@Composable
fun IllustratedIcon(
    illustration: Illustration,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) = IllustratedIcon(illustration.icon, contentDescription, modifier, size)

/** Draws [icon] like an [Illustration], such as the icon of a domain's own section. */
@Composable
fun IllustratedIcon(icon: IconRes, contentDescription: String?, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val multicolored = LocalMulticoloredIcons.current
    val color = icon.color
    when {
        multicolored && color != null ->
            Icon(painterResource(color), contentDescription, modifier.size(size), tint = Color.Unspecified)

        multicolored -> Icon(
            painterResource(icon.mono),
            contentDescription,
            modifier.size(size),
            tint = MaterialTheme.colorScheme.primary
        )

        else -> Icon(painterResource(icon.mono), contentDescription, modifier.size(size))
    }
}
