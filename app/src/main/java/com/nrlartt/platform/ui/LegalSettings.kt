package com.nrlartt.platform.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

private const val PLATFORM_WEBSITE = "https://platform-web-production-52eb1c43.up.railway.app"

private enum class LegalDocument(val title: String, val fileName: String) {
    Privacy("Privacy Policy", "privacy.html"),
    Terms("Terms of Service", "terms.html"),
}

private val legalParagraphs = Regex("""<(h2|p)\b[^>]*>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)

@Composable
internal fun LegalSettingsPanel() {
    var openDocument by rememberSaveable { mutableStateOf<LegalDocument?>(null) }
    PanelCard {
        SectionTitle("Legal")
        for (document in LegalDocument.entries) {
            SecondaryButton(document.title, { openDocument = document }, Modifier.fillMaxWidth())
        }
    }
    openDocument?.let { document ->
        LegalDocumentDialog(document, onClose = { openDocument = null })
    }
}

@Composable
private fun LegalDocumentDialog(document: LegalDocument, onClose: () -> Unit) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val paragraphs = remember(context, document) {
        val article = context.assets.open("legal/${document.fileName}").bufferedReader().use { it.readText() }
        val linkStyles = TextLinkStyles(style = SpanStyle(color = Lavender, textDecoration = TextDecoration.Underline))
        legalParagraphs.findAll(article).map { match ->
            val isHeading = match.groupValues[1] == "h2"
            isHeading to AnnotatedString.fromHtml(match.groupValues[2], linkStyles = linkStyles)
        }.toList()
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(document.title, modifier = Modifier.semantics { heading() }) },
        text = {
            SelectionContainer {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for ((isHeading, paragraph) in paragraphs) {
                        Text(
                            paragraph,
                            modifier = if (isHeading) Modifier.semantics { heading() } else Modifier,
                            color = if (isHeading) Cloud else Muted,
                            style = if (isHeading) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { links.openUri("$PLATFORM_WEBSITE/${document.fileName}") }) { Text("Open online") }
        },
        confirmButton = { TextButton(onClose) { Text("Close") } },
    )
}
