package com.github.rtgitsrc.note.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.github.rtgitsrc.glass.surface.GlassBackdrop
import com.github.rtgitsrc.glass.theme.GlassPalettes
import com.github.rtgitsrc.glass.theme.GlassTheme
import com.github.rtgitsrc.glass.theme.LocalGlassColors

@Composable
fun NoteApp() {
    GlassTheme(palette = GlassPalettes.Lavender) {
        GlassBackdrop {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Note", color = LocalGlassColors.current.text)
            }
        }
    }
}
