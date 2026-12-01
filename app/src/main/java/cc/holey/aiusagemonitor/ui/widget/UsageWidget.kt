package cc.holey.aiusagemonitor.ui.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.layout.size
import androidx.glance.appwidget.cornerRadius
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import cc.holey.aiusagemonitor.AppGraph
import cc.holey.aiusagemonitor.MainActivity
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.data.WidgetMode
import cc.holey.aiusagemonitor.ui.CardStatus
import cc.holey.aiusagemonitor.ui.ProviderCardUi
import cc.holey.aiusagemonitor.ui.ResourceUsageText
import cc.holey.aiusagemonitor.ui.UsageFormat
import cc.holey.aiusagemonitor.ui.localizedContext
import cc.holey.aiusagemonitor.ui.WindowUi
import kotlinx.coroutines.CancellationException

class UsageWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UsageWidget()
}

class UsageWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = AppGraph.get(context)
        val settingsAction = actionStartActivity<MainActivity>(
            actionParametersOf(OpenWidgetSettingsKey to true),
        )
        provideContent {
            // Collect inside the composition: Glance keeps the session alive after an action, and
            // updateAll() then only recomposes, so values captured outside provideContent go stale.
            val settings by graph.settingsStore.settings.collectAsState()
            val snapshot by graph.repository.snapshot.collectAsState()
            val cards = remember(settings, snapshot) {
                val now = System.currentTimeMillis() / 1000
                val text = ResourceUsageText(context, settings.language)
                settings.providerOrder.filter { it in settings.widgetProviders }.map { provider ->
                    UsageFormat.card(snapshot[provider], graph.repository.tokenOrigin(provider), settings, now, text = text)
                }
            }
            val labels = remember(settings) { widgetLabels(context, settings) }
            WidgetContent(cards, labels, settings.widgetMode, settings.widgetOpacityPercent, settingsAction)
        }
    }

    private fun widgetLabels(context: Context, settings: Settings): WidgetLabels {
        val localized = localizedContext(context, settings.language)
        return WidgetLabels(
            title = localized.getString(R.string.widget_title),
            openToRefresh = localized.getString(R.string.widget_loading),
            suffix = localized.getString(if (settings.displayMode == DisplayMode.REMAINING) R.string.left_suffix else R.string.used_suffix),
            refresh = localized.getString(R.string.refresh),
            stale = localized.getString(R.string.widget_stale),
            error = localized.getString(R.string.widget_error),
            settings = localized.getString(R.string.widget_settings),
            transparencyValue = localized.getString(
                R.string.widget_transparency_value,
                100 - settings.widgetOpacityPercent,
            ),
        )
    }
}

private data class WidgetLabels(
    val title: String,
    val openToRefresh: String,
    val suffix: String,
    val refresh: String,
    val stale: String,
    val error: String,
    val settings: String,
    val transparencyValue: String,
)

private val foreground = ColorProvider(Color(0xFF202126), Color(0xFFF1F1F4))
private val muted = ColorProvider(Color(0xFF62636B), Color(0xFFB9BAC2))
private val accent = ColorProvider(Color(0xFF455D9B), Color(0xFFAFC3FF))
private val OpenWidgetSettingsKey = ActionParameters.Key<Boolean>(MainActivity.EXTRA_OPEN_WIDGET_SETTINGS)

@Composable
private fun WidgetContent(
    cards: List<ProviderCardUi>,
    labels: WidgetLabels,
    mode: WidgetMode,
    opacityPercent: Int,
    settingsAction: Action,
) {
    val signedIn = cards.filter { it.status != CardStatus.SIGNED_OUT }
    val compact = LocalSize.current.width < 260.dp
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .background(widgetBaseColor(opacityPercent))
            .padding(12.dp),
    ) {
        Row(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Text(
                labels.title,
                modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
                style = TextStyle(color = accent, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                labels.refresh,
                modifier = GlanceModifier.clickable(actionRunCallback<RefreshUsageAction>()).padding(8.dp),
                style = TextStyle(color = accent, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                labels.transparencyValue,
                modifier = GlanceModifier.clickable(actionRunCallback<CycleWidgetTransparencyAction>()).padding(8.dp),
                style = TextStyle(color = accent, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Image(
                provider = ImageProvider(R.drawable.ic_widget_settings),
                contentDescription = labels.settings,
                modifier = GlanceModifier.size(36.dp).padding(6.dp).clickable(settingsAction),
            )
        }
        if (signedIn.isEmpty()) {
            Text(
                labels.openToRefresh,
                modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity<MainActivity>()),
                style = TextStyle(color = muted),
            )
        } else {
            LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                items(signedIn.size) { index ->
                    Column(GlanceModifier.fillMaxWidth()) {
                        ProviderLine(signedIn[index], labels, compact, mode, opacityPercent)
                        Spacer(GlanceModifier.height(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderLine(
    card: ProviderCardUi,
    labels: WidgetLabels,
    compact: Boolean,
    mode: WidgetMode,
    opacityPercent: Int,
) {
    val providerColor = card.accentArgb?.let { ColorProvider(Color(it), Color(it)) } ?: widgetProviderAccent(card.provider)
    Column(
        GlanceModifier.fillMaxWidth()
            .background(widgetCardColor(opacityPercent)).cornerRadius(16.dp).padding(10.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Spacer(GlanceModifier.fillMaxWidth().height(3.dp).background(providerColor).cornerRadius(2.dp))
        Row(GlanceModifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Text(card.provider.displayName, modifier = GlanceModifier.defaultWeight(), style = TextStyle(color = providerColor, fontWeight = FontWeight.Bold), maxLines = 1)
            card.planLabel?.let { Text(it, style = TextStyle(color = muted), maxLines = 1) }
        }
        if (card.status == CardStatus.STALE || card.status == CardStatus.ERROR) {
            Text(if (card.status == CardStatus.STALE) labels.stale else labels.error, style = TextStyle(color = muted), maxLines = 1)
        }
        if (card.primaryWindows.isEmpty()) {
            if (card.status != CardStatus.ERROR) Text(labels.openToRefresh, style = TextStyle(color = muted))
        } else if (compact) {
            card.primaryWindows.forEach { window ->
                Spacer(GlanceModifier.height(5.dp))
                WindowCell(window, labels.suffix, mode, providerColor, GlanceModifier.fillMaxWidth())
            }
        } else {
            Row(GlanceModifier.fillMaxWidth().padding(top = 5.dp)) {
                card.primaryWindows.forEachIndexed { index, window ->
                    if (index > 0) Spacer(GlanceModifier.width(8.dp))
                    WindowCell(window, labels.suffix, mode, providerColor, GlanceModifier.defaultWeight())
                }
            }
        }
    }
}

private fun widgetBaseColor(opacityPercent: Int): GlanceColorProvider {
    val alpha = opacityPercent.coerceIn(0, 100) / 100f * 0.55f
    return ColorProvider(Color(0xFFF2F2F5).copy(alpha = alpha), Color(0xFF18191D).copy(alpha = alpha))
}

private fun widgetCardColor(opacityPercent: Int): GlanceColorProvider {
    val alpha = opacityPercent.coerceIn(0, 100) / 100f
    return ColorProvider(Color.White.copy(alpha = alpha), Color(0xFF27282E).copy(alpha = alpha))
}

@Composable
private fun WindowCell(window: WindowUi, suffix: String, mode: WidgetMode, providerColor: GlanceColorProvider, modifier: GlanceModifier) {
    Column(modifier) {
        Text(window.label, style = TextStyle(color = muted), maxLines = 1)
        Text("${window.displayPercent}% $suffix", style = TextStyle(color = providerColor, fontWeight = FontWeight.Bold), maxLines = 1)
        if (mode == WidgetMode.PROGRESS_BAR) {
            Box(GlanceModifier.width(100.dp).height(5.dp).background(muted)) {
                Spacer(GlanceModifier.width((window.displayFraction * 100).dp).height(5.dp).background(providerColor))
            }
        }
        Text(window.resetText, style = TextStyle(color = muted), maxLines = 1)
    }
}

private fun widgetProviderAccent(provider: cc.holey.aiusagemonitor.model.Provider): GlanceColorProvider = when (provider) {
    cc.holey.aiusagemonitor.model.Provider.CLAUDE -> ColorProvider(Color(0xFF7653A6), Color(0xFFBFA2E8))
    cc.holey.aiusagemonitor.model.Provider.CODEX -> ColorProvider(Color(0xFF087F77), Color(0xFF65D5CA))
    cc.holey.aiusagemonitor.model.Provider.GEMINI -> ColorProvider(Color(0xFF2F68C5), Color(0xFF9BBEFF))
    cc.holey.aiusagemonitor.model.Provider.GROK -> ColorProvider(Color(0xFFB14F2C), Color(0xFFFFAA88))
}

class RefreshUsageAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        AppGraph.get(context).repository.refresh(force = true)
        UsageWidgetUpdater.updateAll(context)
    }
}

class CycleWidgetTransparencyAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val graph = AppGraph.get(context)
        val currentTransparency = 100 - graph.settingsStore.settings.value.widgetOpacityPercent
        val nextTransparency = TRANSPARENCY_STEPS.firstOrNull { it > currentTransparency } ?: TRANSPARENCY_STEPS.first()
        graph.settingsStore.update { it.copy(widgetOpacityPercent = 100 - nextTransparency) }
        UsageWidgetUpdater.updateAll(context)
    }

    private companion object {
        val TRANSPARENCY_STEPS = listOf(0, 25, 50, 75, 100)
    }
}

object UsageWidgetUpdater {
    suspend fun requestPin(context: Context): Boolean =
        GlanceAppWidgetManager(context).requestPinGlanceAppWidget(UsageWidgetReceiver::class.java)

    suspend fun updateAll(context: Context) {
        try {
            UsageWidget().updateAll(context)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // A widget host may disappear between repository refresh and update.
        }
    }
}
