package com.businessdatamanager.core.ui.l10n

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.businessdatamanager.core.l10n.R
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The one Arabic option is Modern Standard Arabic, read in every Arabic-speaking region (claude/main/localization.md
 * §2): no common string may use a word that only one spoken dialect uses.
 */
@RunWith(RobolectricTestRunner::class)
class ArabicWordingTest {
    private val arabic: Context = ApplicationProvider.getApplicationContext<Context>().let { context ->
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag("ar")) }
        )
    }

    @Test
    fun arabicStringsUseNoDialectOnlyWords() {
        val texts = R.string::class.java.fields.map { arabic.getString(it.getInt(null)) } +
            R.plurals::class.java.fields.flatMap { field ->
                QUANTITIES.map { arabic.resources.getQuantityString(field.getInt(null), it, it, it) }
            }
        val found = texts.flatMap { text ->
            DIALECT_WORDS.filter { word -> Regex("(^|[\\s\\p{P}])$word($|[\\s\\p{P}])").containsMatchIn(text) }
                .map { "$it in: $text" }
        }
        assertEquals(emptyList<String>(), found)
    }

    private companion object {
        /** Counts that select every Arabic plural category: zero, one, two, few, many, other. */
        val QUANTITIES = listOf(0, 1, 2, 3, 11, 100)

        /** Common words of one spoken dialect that Modern Standard Arabic does not use. */
        val DIALECT_WORDS = listOf(
            // Egyptian
            "دلوقتي", "عايز", "عاوز", "إزاي", "ازاي", "مش", "بتاع", "كده", "اللي",
            // Moroccan
            "بغيت", "دابا", "ديال", "واخا", "بزاف", "شنو", "كاين", "ماشي",
            // Algerian
            "راني", "راك", "واش", "كيفاش", "درك", "نتاع", "صح",
            // Sudanese
            "داير", "هسع", "هسه", "ياخ", "ساي", "زول"
        )
    }
}
