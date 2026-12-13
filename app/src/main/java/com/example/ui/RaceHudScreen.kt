package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ProfileRepository
import com.example.data.RaceResult
import com.example.ui.theme.CardFill
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.LineSubtle
import com.example.ui.theme.OrbitronFamily
import com.example.ui.theme.PanelSolid
import com.example.ui.theme.RacingRed
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun RaceHudScreen(
    state: CityRushUiState,
    vm: CityRushViewModel
) {
    val hud = state.hud
    val settings = state.profile.settings
    val isMph = settings.units == "mph"
    val speedVal = (hud.speedMps * (if (isMph) 2.23694f else 3.6f)).roundToInt()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .displayCutoutPadding()
    ) {
        val compact = maxWidth < 760.dp || maxHeight < 500.dp
        val showBoard = hud.board.isNotEmpty() && maxWidth >= 600.dp

        // Top-left: Position, Lap, Time, Best, Condition + Leaderboard
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 14.dp, top = 10.dp)
        ) {
            Column {
                Text(
                    text = "${hud.rank}/${hud.totalRacers}",
                    fontFamily = OrbitronFamily,
                    fontSize = if (compact) 30.sp else 40.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    color = TextPrimary
                )
                Text(
                    text = "LAP ${hud.currentLap}/${hud.totalLaps}",
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    fontSize = 13.sp,
                    color = TextPrimary
                )
                Text(
                    text = ProfileRepository.fmtTime(hud.raceTime),
                    fontFamily = OrbitronFamily,
                    fontSize = 20.sp,
                    color = TextPrimary
                )
                Text(
                    text = "Terbaik ${ProfileRepository.fmtTime(hud.bestLap)}",
                    fontSize = 11.5.sp,
                    color = Color(0xFFCFD6E6)
                )
                Text(
                    text = "Kondisi ${hud.condition}%",
                    fontSize = 11.5.sp,
                    color = if (hud.condition < 40) RacingRed else Color(0xFFCFD6E6)
                )
            }

            if (showBoard) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    hud.board.forEach { entry ->
                        Surface(
                            color = if (entry.isPlayer) Color(0x99FF2B3A) else Color(0x77000000),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${entry.rank}  ${entry.name}",
                                fontSize = 12.sp,
                                fontWeight = if (entry.isPlayer) FontWeight.Bold else FontWeight.Normal,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // Top-right: Pause button, Camera button, Circular Minimap
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 10.dp, end = 14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = Color(0x55000000),
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, Color(0x59FFFFFF))
                ) {
                    IconButton(
                        onClick = { vm.pauseRace() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("hud_pause_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Pause,
                            contentDescription = stringResource(R.string.cd_pause_race),
                            tint = Color.White
                        )
                    }
                }
                Surface(
                    color = Color(0x55000000),
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, Color(0x59FFFFFF))
                ) {
                    IconButton(
                        onClick = { vm.input.triggerCamera() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("hud_camera_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = stringResource(R.string.cd_camera_switch),
                            tint = Color.White
                        )
                    }
                }
            }

            MinimapCanvas(
                state = state,
                sizeDp = if (compact) 114.dp else 144.dp
            )
        }

        // Center Turn Hint & Toasts
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 72.dp)
        ) {
            if (hud.turnHint.isNotEmpty()) {
                Text(
                    text = hud.turnHint,
                    fontFamily = OrbitronFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFFFE46B)
                )
            }
            Spacer(Modifier.height(6.dp))
            state.hudToasts.forEach { t ->
                val bg = when (t.kind) {
                    "lap" -> Color(0xCC2B8BFF)
                    "drift" -> Color(0xD9FFAA1E)
                    "warn" -> Color(0xD9FF2B3A)
                    else -> Color(0xAA000000)
                }
                val fg = if (t.kind == "drift") Color(0xFF111111) else Color.White
                Surface(
                    color = bg,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.padding(vertical = 2.dp)
                ) {
                    Text(
                        text = t.text,
                        color = fg,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (t.kind == "big") 22.sp else 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Big animated Countdown / GO!
        if (hud.bigMsg.isNotEmpty() && hud.bigMsgSeq > 0) {
            BigPopBanner(text = hud.bigMsg, seq = hud.bigMsgSeq, modifier = Modifier.align(Alignment.Center))
        }

        // Bottom-center Transmission Toggle + Speedometer Gauge
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 6.dp)
        ) {
            if (!state.isPaused && state.raceResult == null) {
                Surface(
                    color = if (hud.isManual) Color(0xCC133352) else Color(0x880B121D),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (hud.isManual) CyanAccent else Color(0x45FFFFFF)),
                    modifier = Modifier
                        .defaultMinSize(minWidth = 96.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("hud_trans_toggle")
                        .clickable { vm.toggleQuickTransmission() }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (hud.isManual) "⚙ MANUAL" else "⚙ AUTO",
                            fontFamily = OrbitronFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.8.sp,
                            color = if (hud.isManual) CyanAccent else TextPrimary
                        )
                    }
                }
            }

            SpeedometerGauge(
                speed = speedVal,
                unit = if (isMph) "MPH" else "KM/H",
                rpm = hud.rpm,
                nitroFrac = hud.nitroFrac,
                nitroOn = hud.nitroOn,
                gear = hud.gearLabel,
                transLabel = if (hud.isManual) "MANUAL" else "AUTO",
                scale = if (compact) 0.80f else 1.0f
            )
        }

        // Touch Controls Layer
        val showTouch = when (settings.touch) {
            "off" -> false
            else -> true
        }
        if (showTouch && !state.isPaused && state.raceResult == null) {
            TouchControlsLayer(
                steeringMode = settings.steering,
                isManual = hud.isManual || settings.transmission == "manual",
                opacity = settings.controlsOpacity,
                compact = compact,
                vm = vm
            )
        }

        // Pause Overlay
        if (state.isPaused) {
            PauseOverlay(state = state, vm = vm)
        }

        // Results Overlay
        state.raceResult?.let { res ->
            ResultsOverlay(result = res, vm = vm)
        }
    }
}

@Composable
private fun BigPopBanner(text: String, seq: Long, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(1.8f) }
    val alpha = remember { Animatable(1f) }

    LaunchedEffect(seq) {
        scale.snapTo(1.8f)
        alpha.snapTo(1f)
        scale.animateTo(0.95f, animationSpec = tween(750))
        alpha.animateTo(0f, animationSpec = tween(250))
    }

    Text(
        text = text,
        fontFamily = OrbitronFamily,
        fontSize = 86.sp,
        fontWeight = FontWeight.Black,
        fontStyle = FontStyle.Italic,
        color = Color.White,
        modifier = modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            this.alpha = alpha.value
        }
    )
}

@Composable
private fun MinimapCanvas(state: CityRushUiState, sizeDp: Dp) {
    val base = state.minimapBase
    val mm = state.minimapMeta
    val hud = state.hud

    Canvas(modifier = Modifier.size(sizeDp)) {
        val w = size.width
        val h = size.height
        val radius = w / 2f - 3f
        val circlePath = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(3f, 3f, w - 3f, h - 3f))
        }

        clipPath(circlePath) {
            drawRect(Color(0xFF0B0F17))
            if (base != null && mm != null) {
                val u = (hud.playerX - mm.x0) / mm.scale
                val v = (hud.playerZ - mm.z0) / mm.scale
                val zoom = 0.6f * 4.5f * (w / 200f)
                val angleDeg = Math.toDegrees((-PI / 2.0 - atan2(cos(hud.playerYaw.toDouble()), sin(hud.playerYaw.toDouble())))).toFloat()

                withTransform({
                    translate(left = w / 2f, top = h * 0.62f)
                    rotate(degrees = angleDeg, pivot = Offset.Zero)
                    scale(scaleX = zoom, scaleY = zoom, pivot = Offset.Zero)
                    translate(left = -u, top = -v)
                }) {
                    drawImage(base.asImageBitmap(), topLeft = Offset.Zero)
                    hud.dots.filter { !it.isPlayer }.forEach { dot ->
                        val ax = (dot.x - mm.x0) / mm.scale
                        val az = (dot.z - mm.z0) / mm.scale
                        val col = try {
                            Color(android.graphics.Color.parseColor(dot.colorHex))
                        } catch (_: Exception) {
                            Color.White
                        }
                        drawCircle(color = Color.Black, radius = 6f / zoom, center = Offset(ax, az))
                        drawCircle(color = col, radius = 4.5f / zoom, center = Offset(ax, az))
                    }
                }
            }
        }

        // Player arrow at center
        val cx = w / 2f
        val cy = h * 0.62f
        val arrow = Path().apply {
            moveTo(cx, cy - 9.dp.toPx())
            lineTo(cx + 6.5.dp.toPx(), cy + 7.dp.toPx())
            lineTo(cx, cy + 3.5.dp.toPx())
            lineTo(cx - 6.5.dp.toPx(), cy + 7.dp.toPx())
            close()
        }
        drawPath(arrow, color = Color.White)
        drawPath(arrow, color = RacingRed, style = Stroke(width = 1.8.dp.toPx()))

        drawCircle(
            color = Color(0x59FFFFFF),
            radius = radius,
            center = Offset(w / 2f, h / 2f),
            style = Stroke(width = 2.5.dp.toPx())
        )
    }
}

@Composable
private fun SpeedometerGauge(
    speed: Int,
    unit: String,
    rpm: Float,
    nitroFrac: Float,
    nitroOn: Boolean,
    gear: String,
    transLabel: String,
    scale: Float,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size((196 * scale).dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val pad = 16f * scale
            val outerSize = Size(w - pad * 2, w - pad * 2)
            val outerTopLeft = Offset(pad, pad)
            val innerPad = pad + 18f * scale
            val innerSize = Size(w - innerPad * 2, w - innerPad * 2)
            val innerTopLeft = Offset(innerPad, innerPad)

            val startAngle = 135f
            val sweepTotal = 270f

            // Background RPM arc
            drawArc(
                color = Color(0x20FFFFFF),
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = outerTopLeft,
                size = outerSize,
                style = Stroke(width = 12f * scale, cap = StrokeCap.Round)
            )
            // Redline zone
            drawArc(
                color = Color(0x55FF3C46),
                startAngle = startAngle + sweepTotal * 0.88f,
                sweepAngle = sweepTotal * 0.12f,
                useCenter = false,
                topLeft = outerTopLeft,
                size = outerSize,
                style = Stroke(width = 12f * scale, cap = StrokeCap.Round)
            )
            // Active RPM arc
            val rpmSweep = sweepTotal * rpm.coerceIn(0f, 1f)
            drawArc(
                brush = Brush.sweepGradient(listOf(CyanAccent, Color(0xFFFFD23A), RacingRed)),
                startAngle = startAngle,
                sweepAngle = rpmSweep,
                useCenter = false,
                topLeft = outerTopLeft,
                size = outerSize,
                style = Stroke(width = 12f * scale, cap = StrokeCap.Round)
            )

            // Nitro inner arc
            drawArc(
                color = Color(0x20FFFFFF),
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = innerTopLeft,
                size = innerSize,
                style = Stroke(width = 6f * scale, cap = StrokeCap.Round)
            )
            drawArc(
                color = if (nitroOn) Color(0xFF9FE2FF) else ElectricBlue,
                startAngle = startAngle,
                sweepAngle = sweepTotal * nitroFrac.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = innerTopLeft,
                size = innerSize,
                style = Stroke(width = 6f * scale, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = speed.toString(),
                fontFamily = OrbitronFamily,
                fontSize = (40 * scale).sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                color = TextPrimary
            )
            Text(
                text = unit,
                fontSize = (10 * scale).sp,
                color = TextMuted,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height((6 * scale).dp))
            Text(
                text = gear,
                fontFamily = OrbitronFamily,
                fontSize = (22 * scale).sp,
                fontWeight = FontWeight.Black,
                color = GoldCoin
            )
        }

        Text(
            text = transLabel,
            fontSize = (9.5 * scale).sp,
            color = TextMuted,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 6.dp, bottom = (38 * scale).dp)
        )
        Text(
            text = "NITRO",
            fontSize = (10 * scale).sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (nitroOn) Color(0xFF9FE2FF) else Color(0x884AA8FF),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 4.dp, bottom = (38 * scale).dp)
        )
    }
}

@Composable
private fun TouchControlsLayer(
    steeringMode: String,
    isManual: Boolean,
    opacity: Float,
    compact: Boolean,
    vm: CityRushViewModel
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .alpha(opacity)
    ) {
        // Left Steering Zone
        when (steeringMode) {
            "wheel" -> {
                VirtualSteeringWheel(
                    sizeDp = if (compact) 130.dp else 166.dp,
                    onSteerChange = { vm.input.touchWheelSteer = it },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 14.dp, bottom = 14.dp)
                )
            }
            "tilt" -> {
                HoldButton(
                    label = "📱 KALIBRASI",
                    width = 120.dp,
                    height = 68.dp,
                    bg = Color(0x28FFFFFF),
                    border = Color(0x59FFFFFF),
                    testTag = "ctrl_calibrate_tilt",
                    onState = { down -> if (down) vm.input.calibrateTilt() },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 20.dp, bottom = 28.dp)
                )
            }
            else -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, bottom = 22.dp)
                ) {
                    val btnSz = if (compact) 74.dp else 84.dp
                    HoldButton(
                        label = "◀",
                        width = btnSz,
                        height = btnSz,
                        corner = 20.dp,
                        bg = Color(0x24FFFFFF),
                        border = Color(0x59FFFFFF),
                        testTag = "ctrl_left",
                        onState = { vm.input.touchLeft = it }
                    )
                    HoldButton(
                        label = "▶",
                        width = btnSz,
                        height = btnSz,
                        corner = 20.dp,
                        bg = Color(0x24FFFFFF),
                        border = Color(0x59FFFFFF),
                        testTag = "ctrl_right",
                        onState = { vm.input.touchRight = it }
                    )
                }
            }
        }

        // Right Pedals & Actions
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isManual) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HoldButton(
                            label = "▲ GIGI",
                            width = 74.dp,
                            height = 48.dp,
                            corner = 14.dp,
                            bg = Color(0x24FFFFFF),
                            border = Color(0x59FFFFFF),
                            testTag = "ctrl_shift_up",
                            onState = { down -> if (down) vm.input.triggerShiftUp() }
                        )
                        HoldButton(
                            label = "▼ GIGI",
                            width = 74.dp,
                            height = 48.dp,
                            corner = 14.dp,
                            bg = Color(0x24FFFFFF),
                            border = Color(0x59FFFFFF),
                            testTag = "ctrl_shift_down",
                            onState = { down -> if (down) vm.input.triggerShiftDown() }
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HoldButton(
                        label = "DRIFT",
                        width = 64.dp,
                        height = 64.dp,
                        corner = 32.dp,
                        bg = Color(0x24FFFFFF),
                        border = Color(0x59FFFFFF),
                        testTag = "ctrl_drift",
                        onState = { vm.input.touchHandbrake = it }
                    )
                    HoldButton(
                        label = "REM",
                        width = if (compact) 76.dp else 84.dp,
                        height = if (compact) 76.dp else 84.dp,
                        corner = 42.dp,
                        bg = Color(0x4DFF2B3A),
                        border = RacingRed,
                        testTag = "ctrl_brake",
                        onState = { vm.input.touchBrake = it }
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HoldButton(
                        label = "NOS",
                        width = 72.dp,
                        height = 72.dp,
                        corner = 36.dp,
                        bg = Color(0x592B8BFF),
                        border = ElectricBlue,
                        testTag = "ctrl_nitro",
                        onState = { vm.input.touchNitro = it }
                    )
                    HoldButton(
                        label = "GAS",
                        width = if (compact) 92.dp else 104.dp,
                        height = if (compact) 92.dp else 104.dp,
                        corner = 52.dp,
                        bg = Color(0x593CC85A),
                        border = Color(0xFF4DDC78),
                        testTag = "ctrl_gas",
                        onState = { vm.input.touchGas = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun HoldButton(
    label: String,
    width: Dp,
    height: Dp,
    corner: Dp = 18.dp,
    bg: Color,
    border: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onState: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width, height)
            .clip(RoundedCornerShape(corner))
            .background(if (pressed) Color(0x8C2B8BFF) else bg)
            .border(2.dp, border, RoundedCornerShape(corner))
            .testTag(testTag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onState(true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        pressed = false
                        onState(false)
                    }
                }
            }
    ) {
        Text(
            text = label,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (label.length <= 2) 24.sp else 12.sp
        )
    }
}

@Composable
private fun VirtualSteeringWheel(
    sizeDp: Dp,
    onSteerChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var wheelRad by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(Color(0x40000000))
            .border(2.dp, Color(0x59FFFFFF), CircleShape)
            .testTag("ctrl_steering_wheel")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    var prevA = atan2(down.position.y - cy, down.position.x - cx)
                    while (true) {
                        val event = awaitPointerEvent()
                        val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val curA = atan2(ch.position.y - cy, ch.position.x - cx)
                        var d = curA - prevA
                        while (d > PI) d -= (2 * PI).toFloat()
                        while (d < -PI) d += (2 * PI).toFloat()
                        prevA = curA
                        wheelRad = (wheelRad + d).coerceIn(-1.6f, 1.6f)
                        onSteerChange((wheelRad / 1.2f).coerceIn(-1f, 1f))
                    }
                    wheelRad = 0f
                    onSteerChange(0f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val deg = Math.toDegrees(wheelRad.toDouble()).toFloat()
            withTransform({
                rotate(degrees = deg, pivot = Offset(size.width / 2f, size.height / 2f))
            }) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension * 0.42f
                drawCircle(
                    color = Color(0xCCFFFFFF),
                    radius = r,
                    center = c,
                    style = Stroke(width = 9.dp.toPx())
                )
                drawCircle(color = Color(0xCCFFFFFF), radius = 10.dp.toPx(), center = c)
                drawLine(Color(0xCCFFFFFF), c, Offset(c.x - r, c.y), strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color(0xCCFFFFFF), c, Offset(c.x + r, c.y), strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color(0xCCFFFFFF), c, Offset(c.x, c.y + r), strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
                // Red top marker
                drawRect(
                    color = RacingRed,
                    topLeft = Offset(c.x - 5.dp.toPx(), c.y - r - 6.dp.toPx()),
                    size = Size(10.dp.toPx(), 14.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun PauseOverlay(state: CityRushUiState, vm: CityRushViewModel) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .padding(16.dp)
    ) {
        Surface(
            color = PanelSolid,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, LineSubtle),
            modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Text("⏸ Jeda", fontFamily = OrbitronFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                SettingsContent(state.profile.settings, vm, quickMode = true)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        GradientCtaButton("Lanjut", "pause_resume_button") { vm.resumeRace() }
                    }
                    OutlinedButton(
                        onClick = { vm.restartRace() },
                        border = BorderStroke(1.dp, LineSubtle),
                        modifier = Modifier.defaultMinSize(minHeight = 50.dp).testTag("pause_restart_button")
                    ) {
                        Text("Ulangi", color = TextPrimary)
                    }
                    Button(
                        onClick = { vm.quitRace() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FF2B3A)),
                        border = BorderStroke(1.dp, RacingRed),
                        modifier = Modifier.defaultMinSize(minHeight = 50.dp).testTag("pause_quit_button")
                    ) {
                        Text("Keluar", color = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultsOverlay(result: RaceResult, vm: CityRushViewModel) {
    val rankTitle = when (result.rank) {
        1 -> "🥇 JUARA 1"
        2 -> "🥈 Juara 2"
        3 -> "🥉 Juara 3"
        else -> "Posisi ${result.rank}"
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA000000))
            .padding(16.dp)
    ) {
        Surface(
            color = PanelSolid,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, LineSubtle),
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Text(rankTitle, fontFamily = OrbitronFamily, fontWeight = FontWeight.Black, fontSize = 24.sp, color = TextPrimary)
                Spacer(Modifier.height(10.dp))

                result.list.forEachIndexed { idx, r ->
                    Surface(
                        color = if (r.isPlayer) Color(0x38FF2B3A) else CardFill,
                        shape = RoundedCornerShape(10.dp),
                        border = if (r.isPlayer) BorderStroke(1.dp, RacingRed) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("${idx + 1}", fontWeight = FontWeight.Bold, color = TextPrimary, modifier = Modifier.width(28.dp))
                            Text(r.name, color = TextPrimary, modifier = Modifier.weight(1f))
                            Text(
                                text = if (r.time != null) ProfileRepository.fmtTime(r.time) else "DNF",
                                color = TextMuted,
                                fontStyle = FontStyle.Italic
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                val cards = listOf(
                    "🪙 ${ProfileRepository.fmtInt(result.coins)}" to "Hadiah",
                    "${ProfileRepository.fmtInt(result.xp)} XP" to "Pengalaman",
                    ProfileRepository.fmtTime(result.best) to "Lap terbaik",
                    "${(result.topSpeedMps * 3.6f).roundToInt()}" to "Kec. maks km/h",
                    ProfileRepository.fmtInt(result.drift) to "Poin drift"
                )
                cards.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        row.forEach { (v, l) ->
                            Surface(color = CardFill, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
                                    Text(v, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                                    Text(l, fontSize = 10.5.sp, color = TextMuted)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        GradientCtaButton("Balap lagi", "results_again_button") { vm.restartRace() }
                    }
                    OutlinedButton(
                        onClick = { vm.quitRace() },
                        border = BorderStroke(1.dp, LineSubtle),
                        modifier = Modifier.defaultMinSize(minHeight = 50.dp).testTag("results_lobby_button")
                    ) {
                        Text("Ke lobi", color = TextPrimary)
                    }
                }
            }
        }
    }
}
