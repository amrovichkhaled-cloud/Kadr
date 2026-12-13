package app.kadr

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kadr.ai.configureAppCheck
import app.kadr.model.AppLang
import app.kadr.model.AppTheme
import app.kadr.ui.KadrRoot
import app.kadr.ui.KadrTheme

class MainActivity : AppCompatActivity() {

    private val vm: KadrViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check synchronously before any UI or ViewModel usage
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            val options by vm.options.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (options.theme) {
                AppTheme.NIGHT -> true
                AppTheme.DAY -> false
                AppTheme.AUTO -> systemDark
            }

            SideEffect {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            KadrTheme(darkTheme = isDark) {
                val sysLocale = LocalConfiguration.current.locales[0]
                val dir = when (options.lang) {
                    AppLang.AR -> LayoutDirection.Rtl
                    AppLang.EN -> LayoutDirection.Ltr
                    AppLang.AUTO -> if (sysLocale?.language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
                }
                CompositionLocalProvider(LocalLayoutDirection provides dir) {
                    KadrRoot(vm)
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            vm.onVolumeKey(event?.repeatCount ?: 0)
        ) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) && vm.volumeActive()) return true
        return super.onKeyUp(keyCode, event)
    }
}
