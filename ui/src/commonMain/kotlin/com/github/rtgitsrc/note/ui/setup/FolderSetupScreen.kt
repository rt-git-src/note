package com.github.rtgitsrc.note.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.glass.components.PrimaryButton
import com.github.rtgitsrc.glass.components.WarnText
import com.github.rtgitsrc.glass.icons.GlassIcons
import com.github.rtgitsrc.glass.surface.GlassSurface
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.note.ui.resources.Res
import com.github.rtgitsrc.note.ui.resources.choose_folder
import com.github.rtgitsrc.note.ui.resources.folder_setup_lost
import com.github.rtgitsrc.note.ui.resources.folder_setup_message
import com.github.rtgitsrc.note.ui.resources.folder_setup_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun FolderSetupScreen(accessLost: Boolean, onChoose: () -> Unit) {
    val colors = LocalGlassColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlassSurface(cornerRadius = 24) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(Res.string.folder_setup_title),
                    color = colors.text,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(Res.string.folder_setup_message),
                    color = colors.textDim,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
                if (accessLost) {
                    Spacer(Modifier.height(12.dp))
                    WarnText(stringResource(Res.string.folder_setup_lost))
                }
                Spacer(Modifier.height(24.dp))
                PrimaryButton(
                    text = stringResource(Res.string.choose_folder),
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = GlassIcons.Plus,
                    onClick = onChoose,
                )
            }
        }
    }
}
