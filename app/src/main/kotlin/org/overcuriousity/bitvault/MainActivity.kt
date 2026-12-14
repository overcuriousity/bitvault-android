package org.overcuriousity.bitvault

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import org.overcuriousity.bitvault.ui.BitVaultTheme
import org.overcuriousity.bitvault.ui.SettingsScreen

/** The launcher entry: Settings. Shares go through [ShareActivity]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BitVaultTheme {
                Surface(Modifier.fillMaxSize()) {
                    SettingsScreen(onSaved = {}, modifier = Modifier.safeDrawingPadding())
                }
            }
        }
    }
}
