package com.jonatanbengtsson.gymprogresstracker.ui.start

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.fitsTemplateName
import com.jonatanbengtsson.gymprogresstracker.ui.NameDialog

/** Asks for a new name for the template named [name]. One [isTaken] says another template has can't be used. */
@Composable
fun RenameTemplateDialog(
    name: String,
    isTaken: (String) -> Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    NameDialog(
        title = stringResource(R.string.rename_template_title),
        confirmText = stringResource(R.string.rename_template_confirm),
        initialName = name,
        replacesInitialName = true,
        capitalization = KeyboardCapitalization.Sentences,
        fits = ::fitsTemplateName,
        isTaken = isTaken,
        takenMessage = stringResource(R.string.rename_template_name_taken),
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}
