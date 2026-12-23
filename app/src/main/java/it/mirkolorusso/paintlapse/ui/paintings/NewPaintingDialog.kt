package it.mirkolorusso.paintlapse.ui.paintings

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import it.mirkolorusso.paintlapse.R

/**
 * Chiede il titolo del nuovo quadro. Il testo è in `rememberSaveable`: regge rotazione e morte del processo
 * (come un form con `old()` in Laravel). Lasciarlo vuoto è ammesso: [onConfirm] riceve il testo grezzo e chi crea
 * il quadro usa il titolo predefinito, mostrato qui come suggerimento.
 */
@Composable
fun NewPaintingDialog(
    defaultTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.nuovo_quadro_titolo)) },
        text = {
            OutlinedTextField(
                value = text,
                // Il campo non accetta oltre il massimo: si taglia qui, non si segnala un errore.
                onValueChange = { text = it.takeCodePoints(MAX_TITLE_LENGTH) },
                modifier = Modifier.focusRequester(focus),
                placeholder = { Text(defaultTitle) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm(text) }),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) { Text(stringResource(R.string.nuovo_quadro_crea)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.nuovo_quadro_annulla)) }
        },
    )
}
