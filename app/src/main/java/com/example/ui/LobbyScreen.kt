package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GameConfig
import com.example.data.ProfileRepository
import com.example.ui.theme.CardFill
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.LineSubtle
import com.example.ui.theme.OrbitronFamily
import com.example.ui.theme.PanelGlass
import com.example.ui.theme.PanelSolid
import com.example.ui.theme.RacingRed
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private val SlantedMenuShape = GenericShape { size, _ ->
    val cut = size.height * 0.28f
    moveTo(0f, 0f)
    lineTo(size.width - cut, 0f)
    lineTo(size.width, cut)
    lineTo(size.width - cut * 0.55f, size.height)
    lineTo(0f, size.height)
    close()
}

private val IceCtaShape = GenericShape { size, _ ->
    val slant = size.height * 0.34f
    moveTo(slant, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - slant, size.height)
    lineTo(0f, size.height)
    close()
}

@Composable
fun LobbyScreen(
    state: CityRushUiState,
    vm: CityRushViewModel
) {
    val isDrawerOpen = state.lobbyTab != LobbyTab.HOME

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
    ) {
        val compactH = maxHeight < 440.dp
        val ultraCompactH = maxHeight < 330.dp
        val compactW = maxWidth < 760.dp
        val leftMenuW = if (compactW) 168.dp else 192.dp
        val rightPanelW = if (compactW) 224.dp else 252.dp
        val drawerW = minOf(460.dp, (maxWidth - leftMenuW - 44.dp).coerceAtLeast(280.dp))

        // Full-bleed edge vignettes so UI remains crisp over bright showroom reflections
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color(0xCC050910), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD805080E))))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = if (compactH) 6.dp else 8.dp)
        ) {
            // ZONE 1: TOP BAR
            RaceMaxTopBar(
                state = state,
                vm = vm,
                compactW = compactW
            )

            Spacer(Modifier.height(if (compactH) 6.dp else 10.dp))

            // ZONE 2: MIDDLE WORKSPACE (Left Menu + Open 3D Stage + Right Telemetry/Play OR Drawer)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                // LEFT INTERACTIVE MENU
                val leftMenuItems = listOf(
                    LobbyTab.PROFILE,
                    LobbyTab.GARAGE,
                    LobbyTab.SHOP,
                    LobbyTab.MOD,
                    LobbyTab.UPGRADE
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (compactH) 5.dp else 8.dp),
                    modifier = Modifier
                        .width(leftMenuW)
                        .fillMaxHeight()
                        .then(if (ultraCompactH) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                ) {
                    leftMenuItems.forEach { tab ->
                        RaceMaxLeftMenuButton(
                            tab = tab,
                            selected = state.lobbyTab == tab,
                            compact = compactH,
                            onClick = { vm.selectLobbyTab(tab) },
                            modifier = if (!ultraCompactH) {
                                Modifier.weight(1f)
                            } else {
                                Modifier.height(40.dp)
                            }
                        )
                    }
                }

                if (!isDrawerOpen) {
                    // CENTER OPEN 3D SHOWROOM STAGE + SUBTLE CAR NAMEPLATE
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 8.dp)
                    ) {
                        CenterCarNameplate(
                            state = state,
                            vm = vm,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 2.dp)
                        )
                    }

                    // RIGHT COLUMN: Flexible Telemetry Card + Always-Visible Play/Start Panel
                    Column(
                        verticalArrangement = Arrangement.spacedBy(if (compactH) 6.dp else 8.dp),
                        modifier = Modifier
                            .width(rightPanelW)
                            .fillMaxHeight()
                    ) {
                        Box(
                            contentAlignment = Alignment.TopCenter,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            RightPerformanceStatsCard(
                                state = state,
                                compact = compactH,
                                onCustomize = { vm.openCustomize() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        PlayRacePanel(
                            state = state,
                            vm = vm,
                            compact = compactH
                        )
                    }
                } else {
                    Spacer(Modifier.weight(1f))

                    // RIGHT DRAWER PANEL (with integrated Play footer)
                    Surface(
                        color = Color(0xE00B121D),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0x4D60CFFF)),
                        modifier = Modifier
                            .width(drawerW)
                            .fillMaxHeight()
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0x55132033))
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = state.lobbyTab.label,
                                    fontFamily = OrbitronFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = CyanAccent
                                )
                                Surface(
                                    color = Color(0x28FFFFFF),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 40.dp, minHeight = 36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .testTag("drawer_close_button")
                                        .clickable { vm.selectLobbyTab(LobbyTab.HOME) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Tutup", tint = TextPrimary, modifier = Modifier.size(16.dp))
                                        Text("Lobi", fontSize = 11.5.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                LobbyPanelBody(state = state, vm = vm)
                            }

                            // Compact Start footer inside drawer so Play/Start stays accessible
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0x6609101A))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    TrackSetupChip(state = state) { vm.setShowRaceSetupDialog(true) }
                                }
                                Box(modifier = Modifier.width(156.dp)) {
                                    PrimaryRaceStartButton(state = state, vm = vm, compact = true)
                                }
                            }
                        }
                    }
                }
            }

            // ZONE 3: BOTTOM CAROUSEL (when HOME)
            if (!isDrawerOpen) {
                Spacer(Modifier.height(if (compactH) 6.dp else 8.dp))
                BottomCarCarousel(
                    state = state,
                    vm = vm,
                    compact = compactH
                )
            }
        }

        // Race Setup Modal Dialog
        if (state.showRaceSetupDialog) {
            RaceSetupModal(state = state, vm = vm)
        }

        // Lobby Toast
        AnimatedVisibility(
            visible = state.lobbyToast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp)
        ) {
            state.lobbyToast?.let { t ->
                Surface(
                    color = Color(0xEC0E1624),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, if (t.isBad) RacingRed else CyanAccent)
                ) {
                    Text(
                        text = t.text,
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RaceMaxTopBar(
    state: CityRushUiState,
    vm: CityRushViewModel,
    compactW: Boolean,
    modifier: Modifier = Modifier
) {
    val p = state.profile
    val lv = ProfileRepository.levelFromXp(p.xp)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth()
    ) {
        // Left: Avatar + Name + XP bar + Level Shield
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compactW) 8.dp else 10.dp)
        ) {
            Surface(
                color = Color(0xCC111926),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.2.dp, Color(0x706CE2FF)),
                modifier = Modifier
                    .size(if (compactW) 38.dp else 42.dp)
                    .clickable { vm.selectLobbyTab(LobbyTab.PROFILE) }
            ) {
                DriverAvatarGraphic()
            }

            Column(modifier = Modifier.width(if (compactW) 104.dp else 124.dp)) {
                Text(
                    text = p.name.ifBlank { "ApexRacer" },
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compactW) 12.5.sp else 13.5.sp,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0x38FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((lv.into.toFloat() / lv.need.coerceAtLeast(1)).coerceIn(0.08f, 1f))
                            .background(Brush.horizontalGradient(listOf(ElectricBlue, CyanAccent)))
                    )
                }
            }

            Surface(
                color = Color(0xAA121B28),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, Color(0x45FFD166))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = "Level", tint = GoldCoin, modifier = Modifier.size(15.dp))
                    Text(
                        text = "LV. ${lv.level}",
                        fontFamily = OrbitronFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = TextPrimary
                    )
                }
            }
        }

        // Right: Gold + Gems + Fuel + Settings
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compactW) 6.dp else 8.dp)
        ) {
            CurrencyPill(
                text = ProfileRepository.fmtInt(p.coins),
                accentColor = GoldCoin,
                showPlus = false,
                onPlusClick = null,
                leading = { GoldCoinBadge() }
            )

            CurrencyPill(
                text = ProfileRepository.fmtInt(p.gems),
                accentColor = Color(0xFFD66BFF),
                showPlus = true,
                onPlusClick = { vm.exchangeGemsForCoins() },
                leading = { GemDiamondBadge() }
            )

            CurrencyPill(
                text = "${p.fuel}/${p.maxFuel}",
                accentColor = Color(0xFF66EE78),
                showPlus = true,
                onPlusClick = { vm.refillFuel() },
                leading = {
                    Icon(
                        imageVector = Icons.Filled.LocalGasStation,
                        contentDescription = "Fuel",
                        tint = Color(0xFF66EE78),
                        modifier = Modifier.size(16.dp)
                    )
                }
            )

            Surface(
                color = Color(0xAA121B28),
                shape = CircleShape,
                border = BorderStroke(1.dp, Color(0x38FFFFFF))
            ) {
                IconButton(
                    onClick = { vm.selectLobbyTab(LobbyTab.SETTINGS) },
                    modifier = Modifier
                        .size(if (compactW) 38.dp else 42.dp)
                        .testTag("nav_settings")
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = TextPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun CurrencyPill(
    text: String,
    accentColor: Color,
    showPlus: Boolean,
    onPlusClick: (() -> Unit)?,
    leading: @Composable () -> Unit
) {
    Surface(
        color = Color(0xAA0E1622),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0x30FFFFFF))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 8.dp, end = if (showPlus) 4.dp else 10.dp, top = 5.dp, bottom = 5.dp)
        ) {
            leading()
            Text(
                text = text,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = TextPrimary
            )
            if (showPlus && onPlusClick != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.85f))
                        .clickable(onClick = onPlusClick)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add", tint = Color(0xFF0A0F18), modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
private fun DriverAvatarGraphic() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF283A52), Color(0xFF101824)))
        )
        // Shoulders/jacket
        drawCircle(color = Color(0xFF1B2432), radius = w * 0.44f, center = Offset(w * 0.5f, h * 1.02f))
        // Head
        drawCircle(color = Color(0xFFE0B495), radius = w * 0.21f, center = Offset(w * 0.5f, h * 0.42f))
        // Hair
        val hair = Path().apply {
            moveTo(w * 0.28f, h * 0.40f)
            quadraticTo(w * 0.48f, h * 0.14f, w * 0.72f, h * 0.36f)
            lineTo(w * 0.68f, h * 0.24f)
            lineTo(w * 0.34f, h * 0.22f)
            close()
        }
        drawPath(hair, color = Color(0xFF2B211B))
    }
}

@Composable
private fun GoldCoinBadge() {
    Canvas(modifier = Modifier.size(18.dp)) {
        drawCircle(color = Color(0xFFFFC83A))
        drawCircle(color = Color(0xFFD99010), radius = size.minDimension * 0.34f)
    }
}

@Composable
private fun GemDiamondBadge() {
    Canvas(modifier = Modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.18f)
            lineTo(w * 0.78f, h * 0.18f)
            lineTo(w * 0.96f, h * 0.46f)
            lineTo(w * 0.50f, h * 0.92f)
            lineTo(w * 0.04f, h * 0.46f)
            close()
        }
        drawPath(path, color = Color(0xFFCC4CFF))
    }
}

@Composable
private fun CenterCarNameplate(
    state: CityRushUiState,
    vm: CityRushViewModel,
    modifier: Modifier = Modifier
) {
    val carId = state.inspectedCarId
    val spec = GameConfig.CARS[carId] ?: return
    val owned = state.profile.cars[carId]
    val isPreviewLocked = owned == null

    Surface(
        color = Color(0xA809111C),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isPreviewLocked) Color(0x55FFD166) else Color(0x3A73D2FF)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            CarClassBadge(spec.cls)
            Text(
                text = spec.name,
                fontFamily = OrbitronFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isPreviewLocked) {
                Surface(
                    color = Color(0x33FFD166),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.selectCar(state.profile.selected) }
                ) {
                    Text(
                        text = "Terkunci · Kembali",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = GoldCoin,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else {
                Text(
                    text = "${owned.cond}%",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (owned.cond < 45) RacingRed else CyanAccent
                )
            }
        }
    }
}

@Composable
private fun RaceMaxLeftMenuButton(
    tab: LobbyTab,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon: ImageVector = when (tab) {
        LobbyTab.PROFILE -> Icons.Filled.Person
        LobbyTab.GARAGE -> Icons.Filled.DirectionsCar
        LobbyTab.SHOP -> Icons.Filled.ShoppingCart
        LobbyTab.MOD -> Icons.Filled.Tune
        LobbyTab.UPGRADE -> Icons.Filled.Build
        else -> Icons.Filled.Settings
    }

    val bg = if (selected) {
        Brush.horizontalGradient(listOf(Color(0xE01A486C), Color(0xCC0F2840)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xCC131E2E), Color(0xB30C131E)))
    }
    val borderColor = if (selected) CyanAccent else Color(0x3D9AD9FF)

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 36.dp)
            .clip(SlantedMenuShape)
            .background(bg)
            .border(1.1.dp, borderColor, SlantedMenuShape)
            .testTag("nav_${tab.key}")
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 7.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tab.label,
                tint = if (selected) CyanAccent else Color(0xFFD6E4F5),
                modifier = Modifier.size(if (compact) 17.dp else 19.dp)
            )
            Text(
                text = tab.label,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 10.5.sp else 11.5.sp,
                letterSpacing = 0.5.sp,
                color = TextPrimary,
                maxLines = 2,
                lineHeight = 13.sp
            )
        }
    }
}

@Composable
private fun RightPerformanceStatsCard(
    state: CityRushUiState,
    compact: Boolean,
    onCustomize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = state.profile
    val carId = state.inspectedCarId
    val owned = p.cars[carId]
    val bars = ProfileRepository.statBars(carId, owned)

    Surface(
        color = Color(0xCC0B1420),
        shape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp, topEnd = 4.dp, bottomStart = 4.dp),
        border = BorderStroke(1.dp, Color(0x4D73D2FF)),
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 11.dp, vertical = if (compact) 8.dp else 10.dp)
        ) {
            StatTelemetryRow(
                icon = Icons.Filled.Speed,
                label = "SPEED",
                valueText = "${bars.topSpeedKmh} km/h",
                fraction = bars.speed / 100f
            )
            StatTelemetryRow(
                icon = Icons.Filled.Timer,
                label = "ACCEL",
                valueText = String.format(Locale.US, "%.1fs", bars.accelZeroToHundredSec),
                fraction = bars.accel / 100f
            )
            StatTelemetryRow(
                icon = Icons.Filled.Tune,
                label = "HANDLING",
                valueText = "${bars.handlingScore}",
                fraction = bars.handling / 100f
            )
            StatTelemetryRow(
                icon = Icons.Filled.Whatshot,
                label = "NITRO",
                valueText = "${bars.nitroScore}",
                fraction = bars.nitro / 100f
            )

            Spacer(Modifier.height(2.dp))
            Surface(
                color = Color(0xD81E2C3E),
                shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
                border = BorderStroke(1.dp, Color(0x5EA0D8FF)),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = if (compact) 34.dp else 38.dp)
                    .clip(CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp))
                    .testTag("customize_button")
                    .clickable(onClick = onCustomize)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = if (compact) 6.dp else 8.dp)
                ) {
                    Icon(Icons.Filled.Build, contentDescription = null, tint = Color(0xFFD8ECFF), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "CUSTOMIZE",
                        fontFamily = OrbitronFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTelemetryRow(
    icon: ImageVector,
    label: String,
    valueText: String,
    fraction: Float
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(icon, contentDescription = null, tint = Color(0xFFAEC5DE), modifier = Modifier.size(13.dp))
                Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC5D5E8), letterSpacing = 0.6.sp)
            }
            Text(valueText, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0x28FFFFFF))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceIn(0.06f, 1f))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF47B8FF), Color(0xFF9DF2FF))))
            )
        }
    }
}

@Composable
private fun PlayRacePanel(
    state: CityRushUiState,
    vm: CityRushViewModel,
    compact: Boolean
) {
    Surface(
        color = Color(0xD80A1422),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.2.dp, Color(0x666CE2FF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(if (compact) 7.dp else 9.dp)
        ) {
            TrackSetupChip(
                state = state,
                onClick = { vm.setShowRaceSetupDialog(true) }
            )
            PrimaryRaceStartButton(
                state = state,
                vm = vm,
                compact = compact
            )
        }
    }
}

@Composable
private fun TrackSetupChip(state: CityRushUiState, onClick: () -> Unit) {
    val mapSpec = GameConfig.MAPS[state.raceSetup.map] ?: GameConfig.MAPS.getValue("mc")
    val laps = if (state.raceSetup.laps > 0) state.raceSetup.laps else mapSpec.laps
    Surface(
        color = Color(0xCC111D2D),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color(0x45FFFFFF)),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(8.dp))
            .testTag("race_setup_chip")
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            Text(
                text = "🏁 ${mapSpec.name}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${laps}L · ${state.raceSetup.rivals}AI ▾",
                fontSize = 10.5.sp,
                color = CyanAccent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PrimaryRaceStartButton(
    state: CityRushUiState,
    vm: CityRushViewModel,
    compact: Boolean = false
) {
    val p = state.profile
    val carId = state.inspectedCarId
    val isOwned = p.cars.containsKey(carId)
    val spec = GameConfig.CARS[carId] ?: GameConfig.CARS.getValue("hammerhead")

    val btnBrush = if (isOwned) {
        Brush.horizontalGradient(listOf(Color(0xFFCFF6FF), Color(0xFF6FE0FF)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFFFFD86B), Color(0xFFFFA83A)))
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (compact) 44.dp else 48.dp)
            .clip(IceCtaShape)
            .background(btnBrush)
            .testTag("start_race_button")
            .clickable {
                if (isOwned) vm.startRace() else vm.buyCar(carId)
            }
            .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isOwned) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play",
                    tint = Color(0xFF07131E),
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = if (isOwned) "PLAY / START" else "BELI  🪙 ${ProfileRepository.fmtInt(spec.price)}",
                fontFamily = OrbitronFamily,
                fontWeight = FontWeight.Black,
                fontSize = if (compact) 12.5.sp else 13.5.sp,
                letterSpacing = 0.8.sp,
                color = Color(0xFF07131E),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BottomCarCarousel(
    state: CityRushUiState,
    vm: CityRushViewModel,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val carIds = GameConfig.CAR_ORDER

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        CarouselArrowButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            cd = "Prev Car",
            compact = compact
        ) {
            scope.launch {
                val cur = (listState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                listState.animateScrollToItem(cur)
            }
        }

        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(carIds) { id ->
                val spec = GameConfig.CARS.getValue(id)
                val owned = state.profile.cars.containsKey(id)
                val selected = state.inspectedCarId == id
                val thumb = state.carThumbnails[id]

                Surface(
                    color = if (selected) Color(0xCC132B45) else Color(0xB80E1622),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) Color(0xFF7BE7FF) else Color(0x36FFFFFF)
                    ),
                    modifier = Modifier
                        .width(if (compact) 128.dp else 148.dp)
                        .height(if (compact) 58.dp else 68.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .testTag("carousel_car_$id")
                        .clickable { vm.selectOrPreviewCarFromCarousel(id) }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (thumb != null) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = spec.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(Icons.Filled.DirectionsCar, contentDescription = spec.name, tint = Color(0x66FFFFFF))
                            }
                        }

                        // Gradient bottom label
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD060A10))))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = spec.name,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (!owned) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Terkunci",
                                tint = GoldCoin,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        CarouselArrowButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            cd = "Next Car",
            compact = compact
        ) {
            scope.launch {
                val cur = (listState.firstVisibleItemIndex + 1).coerceAtMost(carIds.lastIndex)
                listState.animateScrollToItem(cur)
            }
        }
    }
}

@Composable
private fun CarouselArrowButton(
    icon: ImageVector,
    cd: String,
    compact: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = Color(0xBD101B29),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color(0x4580D8FF)),
        modifier = Modifier
            .size(width = 36.dp, height = if (compact) 58.dp else 68.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = cd, tint = TextPrimary, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun RaceSetupModal(state: CityRushUiState, vm: CityRushViewModel) {
    val p = state.profile
    val s = p.settings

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
            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.45f)),
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pengaturan Balapan", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    IconButton(onClick = { vm.setShowRaceSetupDialog(false) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Tutup", tint = TextPrimary)
                    }
                }
                Spacer(Modifier.height(8.dp))

                GameConfig.MAP_ORDER.forEach { mapId ->
                    val m = GameConfig.MAPS.getValue(mapId)
                    val best = p.stats.bestLaps[mapId]
                    val isSel = state.raceSetup.map == mapId
                    Surface(
                        color = CardFill,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, if (isSel) CyanAccent else LineSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .testTag("map_card_$mapId")
                            .clickable { vm.selectMap(mapId) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            val bmp = vm.mapThumbnails[mapId]
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = m.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF0B0F17))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.name, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                                Text(m.desc, fontSize = 11.5.sp, color = TextMuted)
                                Text("Lap terbaik: ${ProfileRepository.fmtTime(best)}", fontSize = 11.sp, color = CyanAccent)
                            }
                        }
                    }
                }

                SegmentedRow("Jumlah lap", listOf(0 to "Default", 1 to "1", 2 to "2", 3 to "3", 5 to "5"), state.raceSetup.laps, "setup_laps") {
                    vm.setSetupLaps(it)
                }
                SegmentedRow("Lawan AI", listOf(0 to "0", 1 to "1", 2 to "2", 3 to "3", 4 to "4", 5 to "5"), state.raceSetup.rivals, "setup_rivals") {
                    vm.setSetupRivals(it)
                }
                SegmentedRow("Cuaca", GameConfig.WEATHERS.map { it.id to "${it.icon} ${it.name}" }, s.weather, "setup_weather") { w ->
                    vm.updateSettings { it.copy(weather = w) }
                }
                SegmentedRow("Transmisi", listOf("auto" to "Otomatis", "manual" to "Manual"), s.transmission, "setup_trans") { t ->
                    vm.updateSettings { it.copy(transmission = t) }
                }
                SegmentedRow("Kontrol", listOf("arrows" to "Panah", "wheel" to "Setir Virtual", "tilt" to "Tilt / Gyro"), s.steering, "setup_steer") { st ->
                    vm.updateSettings { it.copy(steering = st) }
                }

                if (p.items.nitro > 0) {
                    SegmentedRow("Paket Nitro (${p.items.nitro})", listOf(true to "Mulai Nitro Penuh"), state.raceSetup.usePack, "setup_pack") {
                        vm.toggleNitroPack()
                    }
                }

                Spacer(Modifier.height(12.dp))
                GradientCtaButton("MULAI BALAP ▶", "setup_start_button") {
                    vm.startRace()
                }
            }
        }
    }
}

@Composable
private fun LobbyPanelBody(state: CityRushUiState, vm: CityRushViewModel) {
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(14.dp)
    ) {
        when (state.lobbyTab) {
            LobbyTab.GARAGE -> GarageTab(state, vm)
            LobbyTab.SHOP -> ShopTab(state, vm)
            LobbyTab.MOD -> ModTab(state, vm)
            LobbyTab.UPGRADE -> UpgradeWorkshopContent(state.profile, vm)
            LobbyTab.PROFILE -> ProfileTab(state, vm)
            LobbyTab.SETTINGS -> SettingsContent(state.profile.settings, vm)
            LobbyTab.HOME -> Unit
        }
    }
}

@Composable
private fun GarageTab(state: CityRushUiState, vm: CityRushViewModel) {
    val p = state.profile
    Text("Geser 3D garasi untuk memutar, cubit untuk zoom.", fontSize = 12.sp, color = TextMuted)
    Spacer(Modifier.height(8.dp))

    GameConfig.CAR_ORDER.forEach { id ->
        val c = GameConfig.CARS.getValue(id)
        val own = p.cars[id]
        val sel = p.selected == id
        Surface(
            color = CardFill,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.5.dp, if (sel) CyanAccent else LineSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(c.name, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                    CarClassBadge(c.cls)
                }
                Spacer(Modifier.height(3.dp))
                Text(c.desc, fontSize = 11.5.sp, color = TextMuted)
                Spacer(Modifier.height(8.dp))
                StatBarsBlock(id, own)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (own != null) {
                        if (sel) {
                            Surface(
                                color = Color(0x332B8BFF),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ElectricBlue),
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                    Text("Dipakai", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            Button(
                                onClick = { vm.selectCar(id) },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier.testTag("garage_select_$id")
                            ) {
                                Text("Pakai")
                            }
                        }
                    } else {
                        Button(
                            onClick = {
                                vm.selectShopTab("cars")
                                vm.selectLobbyTab(LobbyTab.SHOP)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0x22FFFFFF)),
                            modifier = Modifier.testTag("garage_goshop_$id")
                        ) {
                            Text("🔒 ${ProfileRepository.fmtInt(c.price)}")
                        }
                    }

                    OutlinedButton(
                        onClick = { vm.inspectCar(id) },
                        border = BorderStroke(1.dp, LineSubtle),
                        modifier = Modifier.testTag("garage_inspect_$id")
                    ) {
                        Text(if (own != null) "Lihat 3D" else "Pratinjau 3D", color = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopTab(state: CityRushUiState, vm: CityRushViewModel) {
    val p = state.profile
    val tabs = listOf("cars" to "Mobil", "paint" to "Cat", "wheel" to "Velg & Kaliper", "neon" to "Neon", "parts" to "Suku Cadang")

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        tabs.forEach { (id, title) ->
            val on = state.shopTab == id
            Surface(
                color = if (on) ElectricBlue else Color(0x18FFFFFF),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (on) ElectricBlue else LineSubtle),
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .testTag("shop_tab_$id")
                    .clickable { vm.selectShopTab(id) }
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(title, fontSize = 12.5.sp, color = TextPrimary, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))

    when (state.shopTab) {
        "cars" -> {
            GameConfig.CAR_ORDER.forEach { id ->
                val c = GameConfig.CARS.getValue(id)
                val own = p.cars[id]
                Surface(
                    color = CardFill,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (own != null) ElectricBlue else LineSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(c.name, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                            CarClassBadge(c.cls)
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(c.desc, fontSize = 11.5.sp, color = TextMuted)
                        Spacer(Modifier.height(8.dp))
                        StatBarsBlock(id, own)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (own != null) {
                                Surface(
                                    color = Color(0x332B8BFF),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, ElectricBlue)
                                ) {
                                    Text("Dimiliki", fontSize = 12.sp, color = TextPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                                }
                            } else {
                                Button(
                                    onClick = { vm.buyCar(id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                    modifier = Modifier.testTag("shop_buy_car_$id")
                                ) {
                                    Text("Beli  🪙 ${ProfileRepository.fmtInt(c.price)}")
                                }
                            }
                            OutlinedButton(
                                onClick = { vm.inspectCar(id) },
                                border = BorderStroke(1.dp, LineSubtle)
                            ) {
                                Text("Lihat 3D", color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }

        "parts" -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = CardFill, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, LineSubtle)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("🔥 Paket Nitro", fontWeight = FontWeight.Bold, color = TextPrimary)
                            Text("Mulai balapan berikutnya dengan tangki nitro penuh. Dimiliki: ${p.items.nitro}", fontSize = 12.sp, color = TextMuted)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { vm.buyNitroPack() },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            modifier = Modifier.testTag("shop_buy_nitro")
                        ) {
                            Text("🪙 1.500")
                        }
                    }
                }
                Surface(color = CardFill, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, LineSubtle)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("🧰 Repair Kit", fontWeight = FontWeight.Bold, color = TextPrimary)
                            Text("Memulihkan 40% kondisi mobil yang dipakai.", fontSize = 12.sp, color = TextMuted)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { vm.buyRepairKit() },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            modifier = Modifier.testTag("shop_buy_repair")
                        ) {
                            Text("🪙 1.200")
                        }
                    }
                }
            }
        }

        else -> CosmeticGrid(kind = state.shopTab, profile = p, fromShop = true, vm = vm)
    }
}

@Composable
private fun ModTab(state: CityRushUiState, vm: CityRushViewModel) {
    val p = state.profile
    val carName = GameConfig.CARS[p.selected]?.name ?: p.selected
    val tabs = listOf(
        "paint" to "Cat", "finish" to "Finish", "wheel" to "Velg",
        "caliper" to "Kaliper", "neon" to "Neon", "perf" to "Performa"
    )

    Text(carName, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
    Spacer(Modifier.height(6.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        tabs.forEach { (id, title) ->
            val on = state.modTab == id
            Surface(
                color = if (on) ElectricBlue else Color(0x18FFFFFF),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (on) ElectricBlue else LineSubtle),
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .testTag("mod_tab_$id")
                    .clickable { vm.selectModTab(id) }
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(title, fontSize = 12.5.sp, color = TextPrimary, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))

    if (state.modTab == "perf") {
        UpgradeWorkshopContent(p, vm)
    } else {
        CosmeticGrid(kind = state.modTab, profile = p, fromShop = false, vm = vm)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileTab(state: CityRushUiState, vm: CityRushViewModel) {
    val p = state.profile
    val lv = ProfileRepository.levelFromXp(p.xp)
    val st = p.stats
    var confirmReset by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(12.dp))
        ) {
            DriverAvatarGraphic()
        }
        Column(modifier = Modifier.weight(1f)) {
            OutlinedTextField(
                value = p.name,
                onValueChange = { vm.updatePlayerName(it) },
                singleLine = true,
                label = { Text("Nama pembalap") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.normalizePlayerNameOnDone() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedBorderColor = ElectricBlue,
                    unfocusedBorderColor = LineSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_name_input")
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Level ${lv.level} · ${ProfileRepository.fmtInt(lv.into)} / ${ProfileRepository.fmtInt(lv.need)} XP",
                fontSize = 11.5.sp,
                color = TextMuted
            )
        }
    }

    Spacer(Modifier.height(10.dp))
    val statsCells = listOf(
        "${st.races}" to "Balapan",
        "${st.wins}" to "Menang",
        "${st.podiums}" to "Podium",
        String.format(Locale.US, "%.1f km", st.distance) to "Jarak",
        "${st.topSpeed.roundToInt()} km/h" to "Kec. maks",
        String.format(Locale.US, "%.1f km", st.driftDist) to "Drift"
    )
    statsCells.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            pair.forEach { (v, lbl) ->
                Surface(color = CardFill, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                        Text(v, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
                        Text(lbl, fontSize = 11.sp, color = TextMuted)
                    }
                }
            }
        }
    }

    SectionHeading("Koleksi mobil (${p.cars.size}/${GameConfig.CAR_ORDER.size})")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GameConfig.CAR_ORDER.forEach { id ->
            val owned = p.cars.containsKey(id)
            Surface(
                color = if (owned) Color(0x382B8BFF) else CardFill,
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(
                    text = (if (owned) "✔ " else "🔒 ") + GameConfig.CARS.getValue(id).name,
                    fontSize = 11.sp,
                    color = if (owned) TextPrimary else TextMuted,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    Button(
        onClick = { confirmReset = true },
        colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FF2B3A)),
        border = BorderStroke(1.dp, RacingRed),
        modifier = Modifier.testTag("profile_reset_button")
    ) {
        Text("Reset progres", color = TextPrimary)
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset Progres?") },
            text = { Text("Hapus semua progres, mobil, koin, dan mulai dari awal?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    vm.resetProgress()
                }) {
                    Text("Reset", color = RacingRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text("Batal")
                }
            }
        )
    }
}
