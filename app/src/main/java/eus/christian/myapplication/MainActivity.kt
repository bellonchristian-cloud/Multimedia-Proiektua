package eus.christian.myapplication

import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import eus.christian.myapplication.app.MainViewModel
import eus.christian.myapplication.app.navigation.AppNavHost
import eus.christian.myapplication.core.designsystem.feedback.LocalHapticFeedbackEnabled
import eus.christian.myapplication.core.designsystem.feedback.LocalSoundFeedbackEnabled
import eus.christian.myapplication.core.designsystem.theme.AppTheme
import eus.christian.myapplication.core.util.applyAppLanguage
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleAuthDeepLink(intent)
        setupPublicStatsSync()
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = hiltViewModel()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val language by viewModel.language.collectAsStateWithLifecycle()
            val soundEnabled by viewModel.soundEnabled.collectAsStateWithLifecycle()
            val hapticsEnabled by viewModel.hapticsEnabled.collectAsStateWithLifecycle()

            LaunchedEffect(language) {
                if (language.tag != null) {
                    applyAppLanguage(language)
                }
            }

            AppTheme(themeMode = themeMode) {
                CompositionLocalProvider(
                    LocalSoundFeedbackEnabled provides soundEnabled,
                    LocalHapticFeedbackEnabled provides hapticsEnabled,
                ) {
                    AppNavHost(mainViewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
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
}
