package com.dhruvaxtechnologies.currentpulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dhruvaxtechnologies.currentpulse.BuildConfig

/** The developer's signature — hidden: shown only after tapping the app logo in Settings › About 8 times. */
object Signature {
    const val NAME = "Ravi Kumar"
    const val LINE = "Designed & developed by $NAME"
    const val ORG = "DhruvaX Technologies · Bengaluru, India"
    const val TAPS = 8
}

/** Small app logo; [Signature.TAPS] taps open the signature card. No hint is ever shown. */
@Composable
fun SignatureLogo(modifier: Modifier = Modifier) {
    var taps by remember { mutableIntStateOf(0) }
    var show by remember { mutableStateOf(false) }
    Box(modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(HeaderColors.today))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                taps++
                if (taps >= Signature.TAPS) { show = true; taps = 0 }
            }) {
        PulseMotif(Modifier.fillMaxWidth().height(56.dp))
    }
    if (show) AlertDialog(
        onDismissRequest = { show = false },
        confirmButton = { TextButton({ show = false }) { Text("Close") } },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(HeaderColors.today))) {
                    PulseMotif(Modifier.fillMaxWidth().height(72.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text("Current Pulse", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Text(Signature.LINE, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                     textAlign = TextAlign.Center)
                Text(Signature.ORG, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                     color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall,
                     color = Color.Gray)
            }
        },
    )
}
