package pe.novatick.anitec.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import pe.novatick.anitec.ui.theme.PrimaryGreenAccent

@Composable
internal fun WithGreenStatusBar(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        content()
        Spacer(Modifier.fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars.union(WindowInsets.displayCutout))
            .background(PrimaryGreenAccent))
    }
}
