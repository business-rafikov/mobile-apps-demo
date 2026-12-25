package com.businessdatamanager

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.lifecycleScope
import com.businessdatamanager.core.l10n.R as L10n
import com.businessdatamanager.core.model.domain.DomainConfig
import com.businessdatamanager.core.settings.IconStyle
import com.businessdatamanager.core.settings.SettingsRepository
import com.businessdatamanager.core.settings.ThemeMode
import com.businessdatamanager.core.ui.component.LoadingState
import com.businessdatamanager.core.ui.locale.LocalFormatRegion
import com.businessdatamanager.core.ui.locale.systemRegion
import com.businessdatamanager.core.ui.section.DomainSectionScreen
import com.businessdatamanager.core.ui.security.rememberDeviceAuthentication
import com.businessdatamanager.core.ui.theme.BrandConfig
import com.businessdatamanager.core.ui.theme.BusinessDataManagerTheme
import com.businessdatamanager.feature.onboarding.OnboardingGate
import com.businessdatamanager.navigation.AppShell
import com.businessdatamanager.recovery.DamagedDataScreen
import com.businessdatamanager.recovery.KeyRecoveryScreen
import com.businessdatamanager.recovery.KeysUnavailableScreen
import com.businessdatamanager.recovery.MigrationFailedScreen
import com.businessdatamanager.recovery.MigrationScreen
import com.businessdatamanager.recovery.MigrationUnfinishedScreen
import com.businessdatamanager.recovery.StartupState
import com.businessdatamanager.recovery.StartupViewModel
import com.businessdatamanager.recovery.WipeFailedScreen
import com.businessdatamanager.review.ReviewPrompt
import com.businessdatamanager.security.AppLock
import com.businessdatamanager.security.AppLockGate
import dagger.hilt.android.AndroidEntryPoint
import java.util.Optional
import javax.inject.Inject
import kotlinx.coroutines.launch

/** AppCompatActivity for the per-app language on Android 8–12 (claude/main/localization.md §3). */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var settings: SettingsRepository

    @Inject
    lateinit var domain: DomainConfig

    @Inject
    lateinit var domainScreens: Set<@JvmSuppressWildcards DomainSectionScreen>

    @Inject
    lateinit var domainBrand: Optional<BrandConfig>

    @Inject
    lateinit var appLock: AppLock

    @Inject
    lateinit var maintenance: AppMaintenance

    @Inject
    internal lateinit var reviewPrompt: ReviewPrompt

    private val startup: StartupViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by settings.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val iconStyle by settings.iconStyle.collectAsState(initial = IconStyle.MULTICOLORED)
            val startupState by startup.state.collectAsState()
            val region by settings.regionFormat.collectAsState(initial = null)
            val brand = remember { domainBrand.orElseGet(::BrandConfig) }
            BusinessDataManagerTheme(darkTheme, multicoloredIcons = iconStyle == IconStyle.MULTICOLORED, brand) {
                val lock by appLock.state.collectAsState()
                SideEffect { setSecret(lock.isSecret) }
                AppLockGate(
                    state = lock,
                    onUnlocked = appLock::unlocked,
                    onNoticeShown = appLock::noticeShown,
                    onResetConfirmed = appLock::resetConfirmed
                ) {
                    Content(startupState, region)
                }
            }
        }
    }

    /** The key check and the migration run before anything opens a database (claude/features/storage-encryption.md). */
    @Composable
    private fun Content(startupState: StartupState, region: String?) = when (startupState) {
        StartupState.Checking -> Unit

        // Onboarding comes before the app (claude/main/privacy-legal.md, *Adults only*).
        StartupState.Ready -> OnboardingGate(onCloseApp = ::finishAndRemoveTask) {
            // The formatting locale: the app language with this region (claude/main/localization.md §3).
            CompositionLocalProvider(LocalFormatRegion provides (region ?: systemRegion())) {
                LifecycleStartEffect(maintenance) {
                    maintenance.onVisible()
                    onStopOrDispose { }
                }
                val openRestore by startup.openRestore.collectAsState()
                AppShell(
                    domain = domain,
                    domainScreens = domainScreens,
                    onRestart = ::restart,
                    openRestore = openRestore,
                    onRestoreOpened = startup::onRestoreOpened,
                    onItemSaved = ::requestReview
                )
            }
        }

        is StartupState.Migrating -> {
            val progress by startup.progress.collectAsState()
            MigrationScreen(startupState.request, progress, onCancel = startup::cancelMigration)
        }

        is StartupState.MigrationFailed ->
            MigrationFailedScreen(startupState.missingBytes, onContinue = startup::openApp)

        StartupState.MigrationUnfinished -> MigrationUnfinishedScreen(onCloseApp = ::closeApp)

        StartupState.Wiping -> LoadingState()

        StartupState.WipeFailed -> WipeFailedScreen(onRetry = startup::start, onCloseApp = ::closeApp)

        is StartupState.Damaged -> {
            val device = rememberDeviceAuthentication(stringResource(L10n.string.security_confirm_identity))
            DamagedDataScreen(
                onOpen = startup::openApp.takeIf { startupState.canOpen },
                onDelete = { device.unlockIfAvailable { startup.deleteAll() } },
                onCloseApp = ::closeApp
            )
        }

        StartupState.KeysUnavailable -> KeysUnavailableScreen(onRetry = startup::start, onCloseApp = ::closeApp)

        is StartupState.Recovery -> {
            val device = rememberDeviceAuthentication(stringResource(L10n.string.security_confirm_identity))
            KeyRecoveryScreen(
                status = startupState.status,
                phase = startupState.phase,
                onCleanUp = { restore -> device.unlockIfAvailable { startup.cleanUp(thenRestore = restore) } },
                onRetry = startup::start,
                onCloseApp = ::finishAndRemoveTask
            )
        }
    }

    /** The card never covers another screen, the lock screen included. */
    private fun requestReview(isInItemsList: () -> Boolean) {
        lifecycleScope.launch {
            reviewPrompt.onRecordSaved(this@MainActivity) {
                isInItemsList() && !appLock.state.value.locked &&
                    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            }
        }
    }

    private fun setSecret(secret: Boolean) {
        if (secret) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /** Ends the process, so that the next start opens every file anew. */
    private fun closeApp() {
        finishAndRemoveTask()
        Runtime.getRuntime().exit(0)
    }

    private fun restart() {
        startActivity(Intent.makeRestartActivityTask(ComponentName(this, MainActivity::class.java)))
        Runtime.getRuntime().exit(0)
    }
}
