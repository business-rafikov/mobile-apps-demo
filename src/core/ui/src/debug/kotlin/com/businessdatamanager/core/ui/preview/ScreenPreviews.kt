package com.businessdatamanager.core.ui.preview

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/**
 * Android Studio's previews of a main screen: light, dark and right to left (`claude/main/architecture.md`, *Coding
 * conventions*). Previews and their sample data live in `src/debug/`, so no release contains them.
 */
@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Right to left", locale = "ar")
annotation class ScreenPreviews
