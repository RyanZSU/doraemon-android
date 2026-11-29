package com.doraemon.toolbox

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.doraemon.toolbox.ui.navigation.DoraemonApp
import com.doraemon.toolbox.ui.theme.DoraemonTheme

/**
 * FragmentActivity so the diary tool can use BiometricPrompt with a Keystore
 * CryptoObject. Config changes are handled in the manifest to avoid a lock
 * cycle on rotation.
 */
class MainActivity : FragmentActivity() {

    private val container get() = (application as DoraemonApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            DoraemonTheme {
                DoraemonApp(container)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            // Leaving the app (or the biometric system sheet) locks the diary.
            container.diarySession.lock()
        }
    }
}