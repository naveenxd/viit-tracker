package com.vignan.tracker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
actual fun App() {
    TrackerTheme {
        // Whole-app tablet layout: phones keep the full width, large screens
        // get one centered column so text and cards stay readable.
        BoxWithConstraints(modifier = Modifier.fillMaxHeight()) {
            val wide = maxWidth >= 600.dp
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .then(if (wide) Modifier.widthIn(max = 720.dp) else Modifier)
                    .fillMaxHeight(),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(modifier = if (wide) Modifier.widthIn(max = 720.dp) else Modifier) {
                    AttendanceScreen()
                }
            }
        }
    }
}
