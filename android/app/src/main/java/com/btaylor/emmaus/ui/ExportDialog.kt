package com.btaylor.emmaus.ui

import android.content.Context
import androidx.core.content.FileProvider
import com.btaylor.emmaus.data.Handout
import com.btaylor.emmaus.data.HandoutInputs
import com.btaylor.emmaus.data.HandoutPdf
import java.io.File
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R

/** Picks between a JSON backup and a Markdown copy of the notebook. */
@Composable
fun ExportDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val shareJsonTitle = stringResource(R.string.export_share_json)
    val shareHandoutTitle = stringResource(R.string.export_share_handout)
    val shareNotesTitle = stringResource(R.string.export_share_notes)
    val bookFallbackFormat = stringResource(R.string.export_book_fallback)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(stringResource(R.string.export_title), color = c.ink, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                ExportOption(
                    title = stringResource(R.string.export_json_title),
                    detail = stringResource(R.string.export_json_detail)
                ) {
                    share(
                        context,
                        vm.user.exportJson(),
                        "application/json",
                        shareJsonTitle
                    )
                    onDismiss()
                }
                Spacer(Modifier.height(8.dp))
                ExportOption(
                    title = stringResource(R.string.export_handout_title),
                    detail = stringResource(R.string.export_handout_detail)
                ) {
                    vm.handoutInputs()?.let {
                        share(
                            context,
                            Handout.chapter(it),
                            "text/markdown",
                            shareHandoutTitle
                        )
                    }
                    onDismiss()
                }
                Spacer(Modifier.height(8.dp))
                ExportOption(
                    title = stringResource(R.string.export_handout_pdf_title),
                    detail = stringResource(R.string.export_handout_pdf_detail)
                ) {
                    vm.handoutInputs()?.let { sharePdf(context, it) }
                    onDismiss()
                }
                Spacer(Modifier.height(8.dp))
                ExportOption(
                    title = stringResource(R.string.export_markdown_title),
                    detail = stringResource(R.string.export_markdown_detail)
                ) {
                    share(
                        context,
                        vm.user.exportMarkdown { id ->
                            vm.bible.book(id)?.name ?: String.format(locale, bookFallbackFormat, id)
                        },
                        "text/markdown",
                        shareNotesTitle
                    )
                    onDismiss()
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel), color = c.muted) } }
    )
}

@Composable
private fun ExportOption(title: String, detail: String, onClick: () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(c.background)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Text(title, color = c.ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        Text(detail, color = c.muted, fontSize = 9.5.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

private fun sharePdf(context: Context, inputs: HandoutInputs) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(dir, "${inputs.reference.replace(Regex("[^A-Za-z0-9 ]"), "")} Handout.pdf")
    HandoutPdf.write(inputs, file)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.export_share_handout)))
}

private fun share(context: Context, text: String, mime: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, title))
}
