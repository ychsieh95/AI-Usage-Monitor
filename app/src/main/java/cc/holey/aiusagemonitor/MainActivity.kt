package cc.holey.aiusagemonitor

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import cc.holey.aiusagemonitor.data.AppLanguage
import cc.holey.aiusagemonitor.data.AppTheme
import cc.holey.aiusagemonitor.ui.AppRoot
import cc.holey.aiusagemonitor.ui.MainViewModel

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_WIDGET_SETTINGS = "open_widget_settings"
    }
    private val vm: MainViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        // Read the raw preferences here: AppGraph is not available before attachBaseContext.
        val prefs = newBase.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val language = AppLanguage.entries.find { it.name == prefs.getString("language", null) } ?: AppLanguage.SYSTEM
        val theme = AppTheme.entries.find { it.name == prefs.getString("theme", null) } ?: AppTheme.SYSTEM
        val configuration = Configuration(newBase.resources.configuration).apply {
            language.tag?.let { setLocale(java.util.Locale.forLanguageTag(it)) }
            val night = when (theme) {
                AppTheme.SYSTEM -> null
                AppTheme.LIGHT -> Configuration.UI_MODE_NIGHT_NO
                AppTheme.DARK -> Configuration.UI_MODE_NIGHT_YES
            }
            if (night != null) {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            }
        }
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppRoot(vm) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        setContent { AppRoot(vm) }
    }
}
