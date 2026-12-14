package org.overcuriousity.bitvault

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.overcuriousity.bitvault.ui.BitVaultTheme
import org.overcuriousity.bitvault.ui.FailedSheet
import org.overcuriousity.bitvault.ui.LoadingSheet
import org.overcuriousity.bitvault.ui.OptionsSheet
import org.overcuriousity.bitvault.ui.ResultScreen
import org.overcuriousity.bitvault.ui.SettingsScreen
import org.overcuriousity.bitvault.ui.WorkingSheet

/**
 * The share target: a bottom sheet over the sending app (translucent window). Settings open in
 * the same sheet when no instance is saved, so the share, held by [ShareViewModel], waits.
 */
class ShareActivity : ComponentActivity() {
    private val vm: ShareViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After process death the intent and its URI grants come back with the activity, so the
        // share is read again rather than lost; `restored` keeps it from creating a second paste.
        vm.start(intent, restored = savedInstanceState != null)
        setContent {
            BitVaultTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                // While creating, a scrim tap, swipe or Back must not drop the share: Cancel is the way out.
                val sheet = rememberModalBottomSheetState(
                    skipPartiallyExpanded = true,
                    confirmValueChange = { it != SheetValue.Hidden || vm.state.value !is ShareState.Working },
                )
                ModalBottomSheet(
                    onDismissRequest = { if (vm.state.value !is ShareState.Working) close() },
                    sheetState = sheet,
                ) {
                    val m = Modifier.padding(bottom = 8.dp)
                    when (val s = state) {
                        is ShareState.Loading -> LoadingSheet(s, vm.shared, ::close)
                        ShareState.NeedsSettings -> SettingsScreen(
                            onSaved = { vm.load() },
                            modifier = m,
                            intro = stringResource(R.string.settings_first_share),
                        )
                        is ShareState.Sheet -> vm.shared?.let { OptionsSheet(s, it, vm::create, vm::openSettings, ::close) }
                        is ShareState.Working -> WorkingSheet(s, vm::cancel)
                        is ShareState.Result -> ResultScreen(s.created, ::close)
                        is ShareState.Failed -> FailedSheet(s, vm::retry, vm::openSettings, ::close)
                    }
                }
            }
        }
    }

    /**
     * Leaving the sheet stops any running work; a create's password is wiped by then. Nothing is
     * shown again first, so Done does not flash the options sheet.
     */
    private fun close() {
        vm.stop()
        finish()
    }
}
