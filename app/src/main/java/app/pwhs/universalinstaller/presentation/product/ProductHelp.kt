package app.pwhs.universalinstaller.presentation.product

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pwhs.universalinstaller.R
import app.pwhs.universalinstaller.analytics.AnalyticsEvent
import app.pwhs.universalinstaller.analytics.AnalyticsScreen
import app.pwhs.universalinstaller.analytics.AnalyticsSource
import app.pwhs.universalinstaller.analytics.ProductAnalytics
import java.text.NumberFormat

private val steps = listOf(R.string.help_step_choose, R.string.help_step_review, R.string.help_step_confirm)
private val helpCardInset = 16.dp

private data class HelpSection(@StringRes val title: Int, val topic: AnalyticsSource, val questions: List<Pair<Int, Int>>)

private val sections = listOf(
    HelpSection(R.string.help_section_packages, AnalyticsSource.HELP_PACKAGES, listOf(
        R.string.product_help_formats_title to R.string.product_help_formats,
        R.string.help_splits_title to R.string.help_splits,
        R.string.picker_help_title to R.string.decision_help_pick,
    )),
    HelpSection(R.string.help_section_installation, AnalyticsSource.HELP_INSTALLATION, listOf(
        R.string.library_help_permission_title to if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            R.string.help_permission_modern
        } else R.string.decision_help_legacy,
        R.string.product_help_assets_title to R.string.product_help_assets,
        R.string.help_rejected_title to R.string.help_rejected,
    )),
    HelpSection(R.string.help_section_library, AnalyticsSource.HELP_HISTORY, listOf(
        R.string.library_help_access_title to R.string.library_help_access,
        R.string.library_help_picker_title to R.string.library_help_picker,
        R.string.library_help_history_title to R.string.library_help_history,
    )),
)

@Composable
internal fun ProductHelp() {
    var expanded by rememberSaveable { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val tv = LocalConfiguration.current.isTvMode()
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 840.dp && LocalDensity.current.fontScale < 1.5f
        val bodyWidth = if (wide || tv) tvReadingColumnMaxWidth else productColumnMaxWidth
        val body = Modifier.widthIn(max = bodyWidth).fillMaxWidth()
            .then(if (tv) Modifier.productScrollbar(scroll) else Modifier)
            .verticalScroll(scroll).padding(horizontal = 20.dp, vertical = if (wide) 32.dp else 20.dp)
        val toggle: (Int) -> Unit = { expanded = if (expanded == it) 0 else it }
        if (wide) {
            Row(body, horizontalArrangement = Arrangement.spacedBy(if (tv) 32.dp else 48.dp)) {
                Column(Modifier.weight(if (tv) 0.70f else 0.85f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    QuickStart(Modifier.fillMaxWidth())
                    if (tv) TvHelpContact()
                }
                Questions(expanded, toggle, Modifier.weight(if (tv) 1.30f else 1.15f))
            }
        } else {
            Column(body, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                QuickStart(Modifier.fillMaxWidth())
                if (tv) TvHelpContact()
                Questions(expanded, toggle, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun TvHelpContact() {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(26.dp), tint = colors.primary)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.product_support), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.product_feedback_email), style = MaterialTheme.typography.bodyLarge, color = colors.primary)
            }
        }
    }
}

@Composable
private fun QuickStart(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val locale = (androidx.core.os.ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: java.util.Locale.getDefault())
    val numbers = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    Surface(modifier, shape = MaterialTheme.shapes.large, color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.help_quick_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge)
            steps.forEachIndexed { index, step ->
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(numbers.format(index + 1), Modifier.widthIn(min = 20.dp).alignByBaseline(),
                        style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(step), Modifier.weight(1f).alignByBaseline(),
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun Questions(expanded: Int, onToggle: (Int) -> Unit, modifier: Modifier) {
    val analytics = ProductAnalytics.get(LocalContext.current)
    val colors = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        sections.forEach { (section, topic, questions) ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Column {
                    Text(
                        stringResource(section),
                        Modifier.fillMaxWidth().background(colors.surfaceContainerLow)
                            .semantics { heading() }.padding(horizontal = helpCardInset, vertical = 12.dp),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    HorizontalDivider(color = colors.outlineVariant)
                    questions.forEachIndexed { index, (question, answer) ->
                        if (index > 0) {
                            HorizontalDivider(Modifier.padding(horizontal = helpCardInset), color = colors.outlineVariant)
                        }
                        HelpQuestion(question, answer, expanded == question) {
                            if (expanded != question) analytics.track(AnalyticsEvent.HELP_ANSWER, AnalyticsScreen.HELP, source = topic)
                            onToggle(question)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpQuestion(@StringRes question: Int, @StringRes answer: Int, expanded: Boolean, onToggle: () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    var revealOnOpen by remember { mutableStateOf(false) }
    val tv = LocalConfiguration.current.isTvMode()
    val focusInset = if (tv) 6.dp else 0.dp
    val firstQuestion = tv && question == R.string.product_help_formats_title
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(firstQuestion) { if (firstQuestion) initialFocus.requestFocus() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
        DisclosureButton(
            question, expanded,
            onToggle = {
                revealOnOpen = !expanded
                onToggle()
            },
            modifier = Modifier.padding(horizontal = focusInset, vertical = focusInset / 2)
                .then(if (firstQuestion) Modifier.focusRequester(initialFocus) else Modifier),
            showPressHighlight = false,
            horizontalPadding = helpCardInset - focusInset,
        )
        if (expanded) {
            Text(stringResource(answer), Modifier.padding(start = helpCardInset, end = helpCardInset, bottom = 16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            LaunchedEffect(Unit) {
                if (revealOnOpen) {
                    requester.bringIntoView()
                    revealOnOpen = false
                }
            }
        }
    }
}
