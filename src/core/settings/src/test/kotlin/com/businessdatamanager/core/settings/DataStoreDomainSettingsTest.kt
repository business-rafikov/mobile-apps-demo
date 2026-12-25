package com.businessdatamanager.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.businessdatamanager.core.model.domain.DomainSetting
import com.businessdatamanager.core.model.field.ChoiceOption
import com.businessdatamanager.core.model.text.TextRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The values of a domain's own settings (claude/features/settings.md, *Domain settings*). */
class DataStoreDomainSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val dataStore = PreferenceDataStoreFactory.create(scope = scope) {
        folder.root.resolve("settings.preferences_pb")
    }
    private val repository = DataStoreDomainSettings(dataStore)
    private val toggle = DomainSetting.Toggle("round", TextRes(1), default = true)
    private val choice = DomainSetting.Choice("unit", TextRes(1), listOf(option("kg"), option("lb")), default = "kg")

    private fun option(key: String) = ChoiceOption(key, TextRes(1))

    private suspend fun values() = repository.domainSettings.first()

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun valuesAreStoredAndDeleteAllResetsThem() = runBlocking {
        assertTrue(values().isOn(toggle))
        assertEquals("kg", values().chosen(choice))

        repository.set(toggle, false)
        repository.set(choice, "lb")
        assertFalse(values().isOn(toggle))
        assertEquals("lb", values().chosen(choice))

        DataStoreDataSettings(dataStore).resetAll()
        assertTrue(values().isOn(toggle))
        assertEquals("kg", values().chosen(choice))
    }

    @Test
    fun anOptionThatIsGoneMeansTheDefault() = runBlocking {
        repository.set(choice, "lb")
        assertEquals("kg", values().chosen(choice.copy(options = listOf(option("kg")))))
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.set(choice, "stone") } }
        Unit
    }
}
