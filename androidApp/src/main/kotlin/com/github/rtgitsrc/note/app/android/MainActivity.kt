package com.github.rtgitsrc.note.app.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.github.rtgitsrc.note.app.NoteApp
import com.github.rtgitsrc.note.domain.events.RefreshBus
import org.koin.mp.KoinPlatform

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { NoteApp() }
    }

    override fun onResume() {
        super.onResume()
        runCatching { KoinPlatform.getKoinOrNull()?.get<RefreshBus>()?.ping() }
    }
}
