package com.businessdatamanager.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.businessdatamanager.core.l10n.R as L10n
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Drives master's app on a device and records which code it needs (claude/main/robustness.md, *Baseline profiles*).
 * Runs only through `:app:generateBaselineProfile`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val profiles = BaselineProfileRule()

    /** Set by the plugin: the app ID of the build that is driven. */
    private val packageName: String by lazy {
        checkNotNull(InstrumentationRegistry.getArguments().getString("androidx.benchmark.targetPackageName")) {
            "Start the generator with :app:generateBaselineProfile"
        }
    }
    private val app by lazy { DrivenApp(packageName) }

    /** Not part of a profile: the onboarding happens once, and an empty list would show no rows. */
    @Before
    fun prepareApp() {
        app.start()
        if (app.passOnboarding()) {
            repeat(ITEMS) { number -> app.addItem("Item ${number + 1}") }
        }
    }

    /** Also orders the release's code files for a faster start. */
    @Test
    fun startup() = profiles.collect(packageName = packageName, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        app.waitForMainPage()
    }

    @Test
    fun itemsList() = profiles.collect(packageName = packageName) {
        pressHome()
        startActivityAndWait()
        app.waitForMainPage()
        app.tap(L10n.string.home_section_items)
        app.scrollList()
    }

    private companion object {
        /** More than fit on the screen of a phone. */
        const val ITEMS = 20
    }
}
