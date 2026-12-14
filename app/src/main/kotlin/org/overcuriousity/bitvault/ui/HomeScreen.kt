package org.overcuriousity.bitvault.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.overcuriousity.bitvault.HomeState
import org.overcuriousity.bitvault.R
import org.overcuriousity.bitvault.home.canSubmit

/**
 * One text box: words or a link of a paste open it, anything else becomes a paste. `box` is the
 * caller's `remember`ed state, never saved state: typed text may be sensitive.
 */
@Composable
fun HomeScreen(box: TextFieldState, enabled: Boolean, onSubmit: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onSettings) {
                Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings_title))
            }
        }
        Text(stringResource(R.string.home_intro), style = MaterialTheme.typography.bodyMedium, color = BvColors.muted())
        OutlinedTextField(
            state = box,
            enabled = enabled,
            label = { Text(stringResource(R.string.home_box)) },
            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 6, maxHeightInLines = 16),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = onSubmit, enabled = enabled && canSubmit(box.text), modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_submit))
        }
    }
}

/** Asking the server; Cancel goes back to the box. */
@Composable
fun WorkingScreen(onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        CircularProgressIndicator()
        Text(stringResource(R.string.home_working), style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
    }
}

/** One sentence and Back; Settings too when the saved address is not allowed. */
@Composable
fun HomeFailedScreen(state: HomeState.Failed, onBack: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            if (state.badAddress) stringResource(R.string.bad_address) else state.message.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
            if (state.badAddress) OutlinedButton(onClick = onSettings) { Text(stringResource(R.string.open_settings)) }
            Button(onClick = onBack) { Text(stringResource(R.string.back)) }
        }
    }
}

/** Settings inside the app, with Back. `waiting`: a submitted text continues after Save. */
@Composable
fun SettingsRoute(waiting: Boolean, onSaved: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(start = 8.dp)) { Text(stringResource(R.string.back)) }
        SettingsScreen(
            onSaved = onSaved,
            modifier = Modifier.weight(1f),
            intro = if (waiting) stringResource(R.string.settings_first_home) else null,
        )
    }
}
