package com.doraemon.toolbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.doraemon.toolbox.ui.navigation.DoraemonApp
import com.doraemon.toolbox.ui.theme.DoraemonTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as DoraemonApplication).container
        setContent {
            DoraemonTheme {
                DoraemonApp(container)
            }
        }
    }
}