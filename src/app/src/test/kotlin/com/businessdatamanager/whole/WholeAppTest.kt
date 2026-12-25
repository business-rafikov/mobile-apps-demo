package com.businessdatamanager.whole

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import com.businessdatamanager.core.data.TermsAcceptanceStore
import com.businessdatamanager.core.model.config.LegalDocs
import com.businessdatamanager.core.model.domain.DomainConfig
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The base of the tests that run the whole app: its real dependency graph, databases and files, without a device
 * (claude/dev/testing.md, *Whole-app tests*). Every test starts with an app that was never opened.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = HiltTestApplication::class, qualifiers = "w360dp-h640dp-xhdpi")
abstract class WholeAppTest {
    @get:Rule(order = 0)
    internal val dispatcher = AwakeUiDispatcher()

    @get:Rule(order = 1)
    internal val keystore = EmptyAndroidKeystore()

    @get:Rule(order = 2)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 3)
    val compose = createEmptyComposeRule()

    @Inject
    lateinit var terms: TermsAcceptanceStore

    @Inject
    lateinit var domain: DomainConfig

    internal val app = OpenedApp(compose) { domain }

    @Before
    fun inject() = hilt.inject()

    @After
    fun close() = app.close()

    /** Skips a test of the master domain's fields or app name in a domain branch, which has its own. */
    internal fun onlyInMaster() = assumeTrue(domain.domainId == "master")

    /** As after the onboarding, so that the app opens on its main page. */
    internal fun openAfterOnboarding() {
        runBlocking { terms.record(LegalDocs.VERSION, "en") }
        app.open()
        app.waitForMainPage()
    }
}
