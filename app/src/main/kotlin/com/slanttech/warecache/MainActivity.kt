package com.slanttech.warecache

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slanttech.warecache.data.WcRepository
import com.slanttech.warecache.ui.navigation.NavGraph
import com.slanttech.warecache.ui.theme.ThemePreferenceManager
import com.slanttech.warecache.ui.theme.WareCacheTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var repository: WcRepository
    @Inject lateinit var themePreferenceManager: ThemePreferenceManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by themePreferenceManager.themeMode.collectAsStateWithLifecycle()
            WareCacheTheme(themeMode = themeMode) {
                NavGraph(repository = repository)
            }
        }
    }
}
