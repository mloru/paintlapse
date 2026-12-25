package it.mirkolorusso.paintlapse.ui.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Quello che lei può scrivere a mano di un quadro. [finished] è null se è ancora in corso. */
data class PaintingDetails(val started: LocalDate, val finished: LocalDate?, val purchased: LocalDate?, val link: String?)

private enum class DateField { PURCHASED, STARTED, FINISHED }

/** Date e link del kit. Niente si salva finché non tocca «Salva». */
@Composable
fun DetailsDialog(details: PaintingDetails, onSave: (PaintingDetails) -> Unit, onDismiss: () -> Unit, today: LocalDate = LocalDate.now()) {
    // `LocalDate` è Serializable: rememberSaveable la conserva così com'è.
    var purchased by rememberSaveable { mutableStateOf(details.purchased) }
    var started by rememberSaveable { mutableStateOf(details.started) }
    var finished by rememberSaveable { mutableStateOf(details.finished) }
    var link by rememberSaveable { mutableStateOf(details.link.orEmpty()) }
    var wrongLink by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf<DateField?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.scheda_dettagli)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DateRow(R.string.scheda_campo_acquisto, purchased, onPick = { picking = DateField.PURCHASED }, onClear = { purchased = null })
                DateRow(R.string.scheda_campo_inizio, started, onPick = { picking = DateField.STARTED })
                finished?.let { DateRow(R.string.scheda_campo_fine, it, onPick = { picking = DateField.FINISHED }) }
                OutlinedTextField(
                    value = link,
                    onValueChange = {
                        link = it
                        wrongLink = false
                    },
                    label = { Text(stringResource(R.string.scheda_campo_link)) },
                    isError = wrongLink,
                    supportingText = if (wrongLink) ({ Text(stringResource(R.string.scheda_link_sbagliato)) }) else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val found = findLink(link)
                    wrongLink = link.isNotBlank() && found == null
                    if (!wrongLink) onSave(PaintingDetails(started, finished, purchased, found))
                },
            ) { Text(stringResource(R.string.quadro_rinomina_salva)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.nuovo_quadro_annulla)) } },
    )

    when (picking) {
        DateField.PURCHASED -> DayPicker(purchased ?: today, null, today, { purchased = it }) { picking = null }
        // Mai un quadro finito prima di essere iniziato.
        DateField.STARTED -> DayPicker(started, null, finished ?: today, { started = it }) { picking = null }
        DateField.FINISHED -> DayPicker(finished ?: today, started, today, { finished = it }) { picking = null }
        null -> Unit
    }
}

@Composable
private fun DateRow(label: Int, day: LocalDate?, onPick: () -> Unit, onClear: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (day != null && onClear != null) TextButton(onClick = onClear) { Text(stringResource(R.string.scheda_togli)) }
        TextButton(onClick = onPick) { Text(day?.let(SHORT_DAY::format) ?: stringResource(R.string.scheda_scegli)) }
    }
}

/** Il calendario di Material ragiona in millisecondi UTC a mezzanotte: la conversione sta tutta qui. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(selected: LocalDate, from: LocalDate?, to: LocalDate, onPick: (LocalDate) -> Unit, onClose: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = selected.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.toDay().let { it <= to && (from == null || it >= from) }
            override fun isSelectableYear(year: Int) = year <= to.year && (from == null || year >= from.year)
        },
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onPick(it.toDay()) }
                    onClose()
                },
            ) { Text(stringResource(R.string.scheda_data_ok)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.nuovo_quadro_annulla)) } },
    ) {
        DatePicker(state)
    }
}

private fun Long.toDay(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
