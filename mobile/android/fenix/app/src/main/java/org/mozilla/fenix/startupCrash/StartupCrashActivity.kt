/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.startupCrash

import android.content.Intent
import android.os.Bundle
import android.os.Process
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.mozilla.fenix.R
import org.mozilla.fenix.theme.DefaultThemeProvider
import org.mozilla.fenix.theme.FirefoxTheme

/**
 * The [StartupCrashActivity] is launched when the ExceptionHandler is invoked before the
 * visualCompletenessQueue is ready, allowing the user to restart the app cleanly.
 */
class StartupCrashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_startup_crash)

        findViewById<ComposeView>(R.id.startupCrashActivity).setContent {
            FirefoxTheme(theme = DefaultThemeProvider.provideTheme()) {
                StartupCrashScreen(onReopenClick = ::restartFenix)
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private fun restartFenix() {
        packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }?.let(::startActivity)
        finishAndRemoveTask()
        // Kill the existing process to ensure we get a clean start of the application
        Process.killProcess(Process.myPid())
    }
}
