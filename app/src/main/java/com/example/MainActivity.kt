package com.example

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine3d.GameGLSurfaceView
import com.example.ui.AppMode
import com.example.ui.CityRushViewModel
import com.example.ui.LobbyScreen
import com.example.ui.LobbyTab
import com.example.ui.RaceHudScreen
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CityRushTheme
import com.example.ui.theme.OrbitronFamily
import com.example.ui.theme.RacingOrange
import com.example.ui.theme.RacingRed
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

class MainActivity : ComponentActivity() {
    private val vm: CityRushViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            CityRushTheme {
                val state by vm.uiState.collectAsStateWithLifecycle()

                BackHandler(enabled = state.mode == AppMode.RACING || (state.mode == AppMode.LOBBY && state.lobbyTab != LobbyTab.HOME)) {
                    when (state.mode) {
                        AppMode.RACING -> {
                            if (state.raceResult != null) vm.quitRace()
                            else if (state.isPaused) vm.resumeRace()
                            else vm.pauseRace()
                        }
                        AppMode.LOBBY -> vm.selectLobbyTab(LobbyTab.HOME)
                        else -> Unit
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgObsidian)
                ) {
                    // Persistent OpenGL ES 3.0 3D Viewport (Showroom + Race World)
                    AndroidView(
                        factory = { ctx ->
                            GameGLSurfaceView(ctx, vm.audio, vm.input).also { gl ->
                                vm.attachGlView(gl)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    when (state.mode) {
                        AppMode.LOBBY -> LobbyScreen(state = state, vm = vm)
                        AppMode.RACING -> RaceHudScreen(state = state, vm = vm)
                        AppMode.BOOT, AppMode.LOADING_RACE -> LoadingOverlay(
                            text = state.loadingText,
                            progress = state.loadingProgress
                        )
                    }

                    state.errorText?.let { err ->
                        AlertDialog(
                            onDismissRequest = { vm.clearError() },
                            title = { Text("Terjadi Kesalahan") },
                            text = { Text(err) },
                            confirmButton = {
                                TextButton(onClick = { vm.clearError() }) {
                                    Text("Tutup")
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        vm.onAppPause()
    }

    override fun onResume() {
        super.onResume()
        vm.onAppResume()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (vm.input.onKeyDown(keyCode, event.repeatCount)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (vm.input.onKeyUp(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }
}

@Composable
private fun LoadingOverlay(text: String, progress: Float) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF162033), Color(0xFF07090E))
                )
            )
            .padding(24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = TextPrimary)) { append("CITY") }
                    withStyle(SpanStyle(color = RacingRed)) { append("RUSH") }
                    withStyle(SpanStyle(color = TextPrimary)) { append(" ARCADE") }
                },
                fontFamily = OrbitronFamily,
                fontWeight = FontWeight.Black,
                fontSize = 22.sp,
                letterSpacing = 2.8.sp
            )
            Spacer(Modifier.height(22.dp))
            Text(text = text, color = TextMuted, fontSize = 13.5.sp)
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x1FFFFFFF))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.coerceIn(0.02f, 1f))
                        .background(Brush.horizontalGradient(listOf(RacingRed, RacingOrange)))
                )
            }
        }
    }
}
