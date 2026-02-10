package com.slanttech.warecache

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.slanttech.warecache.data.WcRepository
import com.slanttech.warecache.ui.navigation.NavGraph
import com.slanttech.warecache.ui.theme.WareCacheTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var repository: WcRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WareCacheTheme {
                NavGraph(repository = repository)
            }
        }
    }
}
