package it.mirkolorusso.paintlapse.ui.paintings

import androidx.annotation.StringRes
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import it.mirkolorusso.paintlapse.R

/**
 * Chiede il titolo di un quadro, nuovo o da rinominare. Il testo è in `rememberSaveable`: regge rotazione e morte del processo
 * (come un form con `old()` in Laravel). Lasciarlo vuoto è ammesso: [onConfirm] riceve il testo grezzo e chi salva
 * usa [fallbackTitle], mostrato qui come suggerimento.
 */
@Composable
fun PaintingTitleDialog(
    fallbackTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    initial: String = "",
    @StringRes confirmLabel: Int = R.string.nuovo_quadro_crea,
    @StringRes hint: Int? = null,
) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) // cursore in fondo
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.nuovo_quadro_titolo)) },
        text = {
            OutlinedTextField(
                value = text,
                // Il campo non accetta oltre il massimo: si taglia qui, non si segnala un errore.
                onValueChange = { text = it.copy(text = it.text.takeCodePoints(MAX_TITLE_LENGTH)) },
                modifier = Modifier.focusRequester(focus),
                placeholder = { Text(fallbackTitle) },
                supportingText = hint?.let { { Text(stringResource(it)) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm(text.text) }),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.text) }) { Text(stringResource(confirmLabel)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.nuovo_quadro_annulla)) }
        },
    )
}
