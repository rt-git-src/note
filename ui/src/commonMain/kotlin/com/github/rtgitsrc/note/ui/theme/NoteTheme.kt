package com.github.rtgitsrc.note.ui.theme

import androidx.compose.runtime.Composable
import com.github.rtgitsrc.glass.theme.GlassPalette
import com.github.rtgitsrc.glass.theme.GlassPalettes
import com.github.rtgitsrc.glass.theme.GlassTheme
import com.github.rtgitsrc.note.domain.settings.ThemeColour

fun ThemeColour.toGlassPalette(): GlassPalette = when (this) {
    ThemeColour.LAVENDER -> GlassPalettes.Lavender
    ThemeColour.SKY -> GlassPalettes.Sky
    ThemeColour.MINT -> GlassPalettes.Mint
    ThemeColour.PEACH -> GlassPalettes.Peach
    ThemeColour.ROSE -> GlassPalettes.Rose
    ThemeColour.SAND -> GlassPalettes.Sand
}

@Composable
fun NoteTheme(preset: ThemeColour, content: @Composable () -> Unit) =
    GlassTheme(palette = preset.toGlassPalette(), content = content)
