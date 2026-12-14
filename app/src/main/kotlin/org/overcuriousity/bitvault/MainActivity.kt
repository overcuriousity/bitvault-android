package org.overcuriousity.bitvault

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.overcuriousity.bitvault.ui.BitVaultTheme
import org.overcuriousity.bitvault.ui.ContentsScreen
import org.overcuriousity.bitvault.ui.HomeFailedScreen
import org.overcuriousity.bitvault.ui.HomeScreen
import org.overcuriousity.bitvault.ui.PasswordScreen
import org.overcuriousity.bitvault.ui.SettingsRoute
import org.overcuriousity.bitvault.ui.WorkingScreen

/**
 * The launcher entry: the home box, with Settings as an in-app route. Creating goes through
 * [ShareActivity], started with the box's text. Nothing here is saved state: after process death
 * the app opens on the empty box. That promise is about this home screen: if Android kills the app
 * while [ShareActivity] is open, its intent, with the text, is delivered again.
 */
class MainActivity : ComponentActivity() {
    private val vm: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BitVaultTheme {
                Surface(Modifier.fillMaxSize()) {
                    // In the ViewModel's memory: kept across routes and rotation, never saved state.
                    val box = vm.box
                    val state by vm.state.collectAsStateWithLifecycle()
                    BackHandler(enabled = state !is HomeState.Home) { vm.back() }
                    val m = Modifier.safeDrawingPadding()
                    when (val s = state) {
                        HomeState.Home -> HomeScreen(box, enabled = true, { vm.submit(box.text.toString()) }, vm::openSettings, m)
                        is HomeState.Create -> {
                            HomeScreen(box, enabled = false, {}, {}, m)
                            LaunchedEffect(s) {
                                if (handOff(s.text)) {
                                    vm.handedOff()
                                } else {
                                    vm.handOffFailed()
                                }
                            }
                        }
                        is HomeState.Settings -> SettingsRoute(s.waiting, vm::settingsSaved, vm::back, m)
                        HomeState.Working -> WorkingScreen(vm::back, m)
                        is HomeState.Password -> PasswordScreen(s, vm::unlock, vm::back, m)
                        is HomeState.Contents -> ContentsScreen(s.opened, vm::back, m)
                        is HomeState.Failed -> HomeFailedScreen(s, vm::back, vm::openSettings, m)
                    }
                }
            }
        }
    }

    /**
     * Starts the share flow with `text`, as any app's text share would. False when Android refuses
     * the Intent, e.g. text too large for one.
     */
    private fun handOff(text: String): Boolean = try {
        startActivity(
            Intent(Intent.ACTION_SEND)
                .setClass(this, ShareActivity::class.java)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text),
        )
        true
    } catch (e: RuntimeException) {
        false
    }
}
