package com.sbf.app

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.sbf.app.training.CatalogueLoader
import com.sbf.app.training.ErrorScreen
import com.sbf.app.training.HomeScreen
import com.sbf.app.training.LoadingScreen
import com.sbf.app.training.Phase
import com.sbf.app.training.Question
import com.sbf.app.training.QuestionScreen
import com.sbf.app.training.ResultsScreen
import com.sbf.app.training.Section
import com.sbf.app.training.Session
import com.sbf.app.training.SessionStore
import com.sbf.app.training.TrainingEngine
import com.sbf.app.ui.theme.SbfTheme
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lightBarStyle = SystemBarStyle.light(
            android.graphics.Color.TRANSPARENT,
            android.graphics.Color.argb(128, 0, 0, 0)
        )
        enableEdgeToEdge(statusBarStyle = lightBarStyle, navigationBarStyle = lightBarStyle)
        setContent {
            SbfTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    androidx.compose.foundation.layout.Box(Modifier.padding(innerPadding)) {
                        TrainingApp()
                    }
                }
            }
        }
    }
}

@Composable
private fun TrainingApp() {
    val context = LocalContext.current
    val store = remember(context) { SessionStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var catalogue by remember { mutableStateOf<List<Question>?>(null) }
    var sectionName by rememberSaveable { mutableStateOf<String?>(null) }
    var session by remember { mutableStateOf<Session?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf<(suspend () -> Unit)?>(null) }

    fun perform(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        retry = action
        scope.launch {
            try {
                action()
                retry = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.e("SbfTraining", "Training operation failed", failure)
                error = failure.localizedMessage ?: failure.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    fun loadCatalogue() {
        perform {
            catalogue = withContext(Dispatchers.IO) { CatalogueLoader.load(context.applicationContext) }
        }
    }

    fun openSection(section: Section, forceNew: Boolean = false) {
        val questions = catalogue ?: return
        perform {
            val next = withContext(Dispatchers.IO) {
                val saved = if (forceNew) null else store.load(section)
                if (saved == null || saved.phase == Phase.FINISHED) {
                    val created = TrainingEngine.start(section, questions, Random.Default)
                    check(store.save(created)) { "Der Trainingsstand konnte nicht gespeichert werden." }
                    created
                } else {
                    saved
                }
            }
            session = next
            sectionName = section.name
        }
    }

    fun goHome() {
        if (busy) return
        error = null
        retry = null
        sectionName = null
        session = null
        if (catalogue == null) loadCatalogue()
    }

    LaunchedEffect(Unit) { loadCatalogue() }
    LaunchedEffect(catalogue, sectionName) {
        val name = sectionName
        if (catalogue != null && name != null && session == null) {
            perform {
                session = withContext(Dispatchers.IO) {
                    requireNotNull(store.load(Section.valueOf(name))) {
                        "Der gespeicherte Trainingsstand wurde nicht gefunden."
                    }
                }
            }
        }
    }
    BackHandler(enabled = busy || sectionName != null) {
        if (!busy) goHome()
    }

    val problem = error
    val questions = catalogue
    val current = session
    when {
        problem != null -> ErrorScreen(
            message = problem,
            onRetry = { retry?.let { perform(it) } },
            onHome = { goHome() }
        )
        questions == null -> LoadingScreen()
        sectionName == null -> HomeScreen(onSectionSelected = { openSection(it) }, busy = busy)
        current == null -> LoadingScreen()
        current.phase == Phase.FINISHED -> {
            val (correct, incorrect) = TrainingEngine.score(current, questions)
            ResultsScreen(
                current.section,
                correct,
                incorrect,
                onHome = { goHome() },
                onRestart = { openSection(current.section, forceNew = true) }
            )
        }
        else -> {
            val question = questions.single { it.id == current.questionIds[current.index] }
            QuestionScreen(
                session = current,
                question = question,
                busy = busy,
                onAnswer = { answer ->
                    val next = TrainingEngine.select(current, question, answer)
                    perform {
                        check(withContext(Dispatchers.IO) { store.save(next) }) {
                            "Die Antwort konnte nicht gespeichert werden."
                        }
                        session = next
                    }
                },
                onAdvance = {
                    val next = TrainingEngine.advance(current)
                    perform {
                        check(withContext(Dispatchers.IO) { store.save(next) }) {
                            "Der Fortschritt konnte nicht gespeichert werden."
                        }
                        session = next
                    }
                },
                onHome = { goHome() }
            )
        }
    }
}
