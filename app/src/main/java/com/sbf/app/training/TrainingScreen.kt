package com.sbf.app.training

import android.graphics.BitmapFactory
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sbf.app.R
import kotlinx.coroutines.delay

@StringRes
fun Section.labelRes(): Int = when (this) {
    Section.BASIS -> R.string.section_basis
    Section.BINNEN -> R.string.section_binnen
    Section.SEGELN -> R.string.section_segeln
}

@Composable
fun HomeScreen(onSectionSelected: (Section) -> Unit, busy: Boolean = false) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = stringResource(R.string.app_icon_description),
            modifier = Modifier.align(Alignment.CenterHorizontally).size(112.dp).background(Color.White)
        )
        Text(stringResource(R.string.training_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.select_section), style = MaterialTheme.typography.bodyLarge)
        Section.entries.forEach { section ->
            Button(
                onClick = { onSectionSelected(section) },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                    disabledContainerColor = Color.White,
                    disabledContentColor = Color.DarkGray
                ),
                border = BorderStroke(1.dp, if (busy) Color.LightGray else Color.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(section.labelRes()))
            }
        }
        Spacer(Modifier.weight(1f, fill = false))
        Text(stringResource(R.string.source_attribution), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun QuestionScreen(
    session: Session,
    question: Question,
    busy: Boolean,
    onAnswer: (String) -> Unit,
    onAdvance: () -> Unit,
    onHome: () -> Unit = {}
) {
    val latestAdvance by rememberUpdatedState(onAdvance)
    val questionScrollState = key(question.id) { rememberScrollState() }
    LaunchedEffect(session.phase, session.index, session.questionIds) {
        if (session.phase == Phase.FEEDBACK) {
            delay(3_000)
            latestAdvance()
        }
    }
    val selectedAnswer = session.answers[question.id]
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(questionScrollState).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(onClick = onHome, enabled = !busy) { Text(stringResource(R.string.home)) }
            Text(stringResource(session.section.labelRes()), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.question_progress, session.index + 1, session.questionIds.size))
            LinearProgressIndicator(
                progress = { session.index.toFloat() / session.questionIds.size },
                modifier = Modifier.fillMaxWidth()
            )
            RichCatalogueText(question.text, modifier = Modifier.fillMaxWidth())
            question.images.forEach { CatalogueImage(it) }
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                session.answerOrders.getValue(question.id).forEachIndexed { index, answerId ->
                    val answer = question.answers.single { it.id == answerId }
                    Row(
                        modifier = Modifier.fillMaxWidth().selectable(
                            selected = selectedAnswer == answerId,
                            enabled = !busy && session.phase == Phase.ANSWERING,
                            role = Role.RadioButton,
                            onClick = { onAnswer(answerId) }
                        ).padding(vertical = 4.dp)
                    ) {
                        RadioButton(
                            selected = selectedAnswer == answerId,
                            enabled = !busy && session.phase == Phase.ANSWERING,
                            onClick = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f).padding(top = 12.dp)) {
                            RichCatalogueText("${'A' + index}. ${answer.text}")
                            answer.images.forEach { CatalogueImage(it) }
                        }
                    }
                }
            }
        }
        if (session.phase == Phase.FEEDBACK) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        stringResource(
                            if (selectedAnswer == question.correctAnswerId) R.string.correct_feedback
                            else R.string.incorrect_feedback
                        ),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(stringResource(R.string.correct_answer), style = MaterialTheme.typography.labelLarge)
                    val answer = question.answers.single { it.id == question.correctAnswerId }
                    RichCatalogueText(answer.text)
                    answer.images.forEach { CatalogueImage(it) }
                }
            }
        }
    }
}

@Composable
fun ResultsScreen(section: Section, correct: Int, incorrect: Int, onHome: () -> Unit, onRestart: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(stringResource(R.string.results_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(section.labelRes()), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.correct_total, correct))
        Text(stringResource(R.string.incorrect_total, incorrect))
        Button(onClick = onRestart, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.restart))
        }
        TextButton(onClick = onHome, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home))
        }
    }
}

@Composable
fun LoadingScreen() {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CircularProgressIndicator()
        Text(stringResource(R.string.loading))
    }
}

@Composable
fun ErrorScreen(message: String, onRetry: () -> Unit, onHome: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(stringResource(R.string.error_title), style = MaterialTheme.typography.titleLarge)
        Text(message)
        Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        TextButton(onClick = onHome) { Text(stringResource(R.string.home)) }
    }
}

private val tokenPattern = Regex("\\[\\[image:(catalogue_images/[a-zA-Z0-9_.-]+\\.png)]]")

@Composable
private fun RichCatalogueText(text: String, modifier: Modifier = Modifier) {
    val matches = remember(text) { tokenPattern.findAll(text).toList() }
    val annotated = remember(text) {
        buildAnnotatedString {
            var start = 0
            matches.forEach { match ->
                append(text.substring(start, match.range.first))
                appendInlineContent(match.groupValues[1], "[Symbol]")
                start = match.range.last + 1
            }
            append(text.substring(start))
        }
    }
    val inline = matches.associate { match ->
        val path = match.groupValues[1]
        path to InlineTextContent(Placeholder(32.sp, 14.sp, PlaceholderVerticalAlign.Center)) {
            val bitmap = catalogueBitmap(path)
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.inline_symbol_description),
                modifier = Modifier.fillMaxSize().background(Color.White),
                contentScale = ContentScale.Fit
            )
        }
    }
    Text(annotated, modifier = modifier, inlineContent = inline, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun CatalogueImage(path: String) {
    Image(
        bitmap = catalogueBitmap(path),
        contentDescription = stringResource(R.string.image_description),
        modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp).background(Color.White),
        contentScale = ContentScale.Fit
    )
}

@Composable
private fun catalogueBitmap(path: String): androidx.compose.ui.graphics.ImageBitmap {
    val context = LocalContext.current
    return remember(path) {
        context.assets.open(path).use { stream ->
            requireNotNull(BitmapFactory.decodeStream(stream)) { "Bild konnte nicht geladen werden: $path" }
                .asImageBitmap()
        }
    }
}
