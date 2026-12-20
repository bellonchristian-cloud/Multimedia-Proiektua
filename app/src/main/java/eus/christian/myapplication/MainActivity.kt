package eus.christian.myapplication

import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import eus.christian.myapplication.app.MainViewModel
import eus.christian.myapplication.app.navigation.AppNavHost
import eus.christian.myapplication.core.designsystem.feedback.LocalHapticFeedbackEnabled
import eus.christian.myapplication.core.designsystem.feedback.AppSoundPlayer
import eus.christian.myapplication.core.designsystem.feedback.LocalSoundFeedbackEnabled
import eus.christian.myapplication.core.designsystem.theme.AppTheme
import eus.christian.myapplication.core.util.appLocaleList
import eus.christian.myapplication.data.PublicStatsSyncManager
import eus.christian.myapplication.domain.repository.SocialRepository
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var socialRepository: Lazy<SocialRepository>

    @Inject
    lateinit var publicStatsSyncManager: Lazy<PublicStatsSyncManager>

    private var statsNetworkCallback: ConnectivityManager.NetworkCallback? = null
    private var openWorkoutRequested by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openWorkoutRequested = intent?.getBooleanExtra(EXTRA_OPEN_WORKOUT, false) == true
        handleAuthDeepLink(intent)
        setupPublicStatsSync()
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = hiltViewModel()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val language by viewModel.language.collectAsStateWithLifecycle()
            val soundEnabled by viewModel.soundEnabled.collectAsStateWithLifecycle()
            val hapticsEnabled by viewModel.hapticsEnabled.collectAsStateWithLifecycle()

            LaunchedEffect(soundEnabled) {
                if (soundEnabled) AppSoundPlayer.preload(applicationContext)
            }

            LaunchedEffect(language) {
                val target = appLocaleList(language)
                if (AppCompatDelegate.getApplicationLocales() != target) {
                    AppCompatDelegate.setApplicationLocales(target)
                }
            }

            AppTheme(themeMode = themeMode) {
                CompositionLocalProvider(
                    LocalSoundFeedbackEnabled provides soundEnabled,
                    LocalHapticFeedbackEnabled provides hapticsEnabled,
                ) {
                    AppNavHost(
                        mainViewModel = viewModel,
                        openWorkoutRequested = openWorkoutRequested,
                        onOpenWorkoutHandled = { openWorkoutRequested = false },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_WORKOUT, false)) {
            openWorkoutRequested = true
        }
        handleAuthDeepLink(intent)
    }

    private fun setupPublicStatsSync() {
        lifecycleScope.launch { publicStatsSyncManager.get().syncIfPossible() }
        val manager = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                lifecycleScope.launch { publicStatsSyncManager.get().syncIfPossible() }
            }
        }
        statsNetworkCallback = callback
        runCatching { manager.registerDefaultNetworkCallback(callback) }
    }

    override fun onDestroy() {
        statsNetworkCallback?.let { callback ->
            runCatching {
                getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(callback)
            }
        }
        super.onDestroy()
    }

    private fun handleAuthDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "eus.christian.myapplication" && data.host == "auth-callback") {
            runCatching { socialRepository.get().handleDeeplink(intent) }
        }
    }

    companion object {
        const val EXTRA_OPEN_WORKOUT = "eus.christian.myapplication.extra.OPEN_WORKOUT"
    }

}
