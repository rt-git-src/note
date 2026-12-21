package com.github.rtgitsrc.note.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.glass.components.DimText
import com.github.rtgitsrc.glass.components.GlassPillButton
import com.github.rtgitsrc.glass.components.HSpacer
import com.github.rtgitsrc.glass.components.IconGlassButton
import com.github.rtgitsrc.glass.components.SectionLabel
import com.github.rtgitsrc.glass.components.VSpacer
import com.github.rtgitsrc.glass.icons.GlassIcons
import com.github.rtgitsrc.glass.surface.GlassSurface
import com.github.rtgitsrc.glass.theme.GlassPalettes
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.note.domain.settings.ThemeColour
import com.github.rtgitsrc.note.ui.resources.Res
import com.github.rtgitsrc.note.ui.resources.about
import com.github.rtgitsrc.note.ui.resources.back
import com.github.rtgitsrc.note.ui.resources.change_folder
import com.github.rtgitsrc.note.ui.resources.notes_folder
import com.github.rtgitsrc.note.ui.resources.settings
import com.github.rtgitsrc.note.ui.resources.theme_colour
import com.github.rtgitsrc.note.ui.resources.theme_lavender
import com.github.rtgitsrc.note.ui.resources.theme_mint
import com.github.rtgitsrc.note.ui.resources.theme_peach
import com.github.rtgitsrc.note.ui.resources.theme_rose
import com.github.rtgitsrc.note.ui.resources.theme_sand
import com.github.rtgitsrc.note.ui.resources.theme_sky
import com.github.rtgitsrc.note.ui.resources.version
import org.jetbrains.compose.resources.stringResource

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onThemeSelected: (ThemeColour) -> Unit,
    onChangeFolder: () -> Unit,
) {
    val colors = LocalGlassColors.current
    BackHandler(onBack = onBack)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconGlassButton(
                icon = GlassIcons.ChevronLeft,
                contentDescription = stringResource(Res.string.back),
                onClick = onBack,
            )
            HSpacer(12)
            Text(
                text = stringResource(Res.string.settings),
                color = colors.text,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        SectionLabel(stringResource(Res.string.theme_colour))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ThemeColour.entries.forEach { preset ->
                ThemeSwatch(
                    preset = preset,
                    selected = state.themeColour == preset,
                    onClick = { onThemeSelected(preset) },
                )
            }
        }

        VSpacer(4)
        SectionLabel(stringResource(Res.string.notes_folder))
        GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 24) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = state.folderName ?: "—",
                    modifier = Modifier.weight(1f),
                    color = colors.text,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                HSpacer(12)
                GlassPillButton(
                    text = stringResource(Res.string.change_folder),
                    onClick = onChangeFolder,
                )
            }
        }

        VSpacer(4)
        SectionLabel(stringResource(Res.string.about))
        DimText(stringResource(Res.string.version, state.version), fontSize = 14)
        VSpacer(24)
    }
}

@Composable
private fun ThemeSwatch(
    preset: ThemeColour,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val name = swatchLabel(preset)
    val fill = when (preset) {
        ThemeColour.LAVENDER -> GlassPalettes.Lavender.light.accent
        ThemeColour.SKY -> GlassPalettes.Sky.light.accent
        ThemeColour.MINT -> GlassPalettes.Mint.light.accent
        ThemeColour.PEACH -> GlassPalettes.Peach.light.accent
        ThemeColour.ROSE -> GlassPalettes.Rose.light.accent
        ThemeColour.SAND -> GlassPalettes.Sand.light.accent
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(fill)
            .then(if (selected) Modifier.border(2.dp, colors.text, CircleShape) else Modifier)
            .semantics {
                contentDescription = name
                role = Role.RadioButton
            }
            .clickable(onClickLabel = name, onClick = onClick),
    )
}

@Composable
private fun swatchLabel(colour: ThemeColour): String = stringResource(
    when (colour) {
        ThemeColour.LAVENDER -> Res.string.theme_lavender
        ThemeColour.SKY -> Res.string.theme_sky
        ThemeColour.MINT -> Res.string.theme_mint
        ThemeColour.PEACH -> Res.string.theme_peach
        ThemeColour.ROSE -> Res.string.theme_rose
        ThemeColour.SAND -> Res.string.theme_sand
    },
)
