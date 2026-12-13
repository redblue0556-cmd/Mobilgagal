package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GameConfig
import com.example.data.GameSettings
import com.example.data.OwnedCar
import com.example.data.PlayerProfile
import com.example.data.ProfileRepository
import com.example.ui.theme.CardFill
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.GreenFree
import com.example.ui.theme.LineSubtle
import com.example.ui.theme.RacingOrange
import com.example.ui.theme.RacingRed
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlin.math.roundToInt

@Composable
fun SectionHeading(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = TextMuted,
        letterSpacing = 1.4.sp,
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
    )
}

@Composable
fun StatBarsBlock(carId: String, owned: OwnedCar?) {
    val b = ProfileRepository.statBars(carId, owned)
    val rows = listOf(
        "Kecepatan" to b.speed,
        "Akselerasi" to b.accel,
        "Handling" to b.handling,
        "Nitro" to b.nitro
    )
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        rows.forEach { (label, pct) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = TextMuted,
                    modifier = Modifier.width(74.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x20FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((pct / 100f).coerceIn(0.04f, 1f))
                            .background(
                                Brush.horizontalGradient(listOf(ElectricBlue, CyanAccent))
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun CarClassBadge(cls: String) {
    Surface(
        color = RacingRed,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = cls,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun PriceLabel(price: Int) {
    if (price <= 0) {
        Text("Gratis", color = GreenFree, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    } else {
        Text("🪙 ${ProfileRepository.fmtInt(price)}", color = GoldCoin, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> SegmentedRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    tagPrefix: String,
    onSelect: (T) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 5.dp)) {
        Text(label, fontSize = 12.sp, color = TextMuted, modifier = Modifier.padding(bottom = 5.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (value, title) ->
                val isOn = value == selected
                Surface(
                    color = if (isOn) ElectricBlue else Color(0x18FFFFFF),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isOn) ElectricBlue else LineSubtle),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .testTag("${tagPrefix}_$value")
                        .clickable { onSelect(value) }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = title,
                            color = TextPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = if (isOn) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GradientCtaButton(
    text: String,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(RacingRed, RacingOrange)))
            .testTag(testTag)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp)
    ) {
        Text(
            text = text,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            letterSpacing = 1.sp
        )
    }
}

@Composable
fun CosmeticGrid(
    kind: String,
    profile: PlayerProfile,
    fromShop: Boolean,
    vm: CityRushViewModel
) {
    val look = profile.cars[profile.selected]?.look ?: return
    data class SwatchItem(val key: String, val label: String, val price: Int, val colorHex: String, val realKind: String)

    val items: List<SwatchItem> = when (kind) {
        "paint" -> GameConfig.PAINTS.map { SwatchItem(it.hex, it.name, it.price, it.hex, "paint") }
        "finish" -> GameConfig.FINISHES.map { SwatchItem(it.id, it.name, it.price, "#8A93A3", "finish") }
        "wheel" -> GameConfig.RIM_COLORS.map { SwatchItem(it.hex ?: "#101114", "Velg ${it.name}", it.price, it.hex ?: "#101114", "rim") }
        "caliper" -> GameConfig.CALIPERS.map { SwatchItem(it.hex ?: "#e01b24", "Kaliper ${it.name}", it.price, it.hex ?: "#e01b24", "caliper") }
        "neon" -> GameConfig.NEON.map { SwatchItem(it.hex ?: "off", "Neon ${it.name}", it.price, it.hex ?: "#22252C", "neon") }
        else -> emptyList()
    }

    val currentKey = when (kind) {
        "paint" -> look.paint
        "finish" -> look.finish
        "wheel" -> look.rim
        "caliper" -> look.caliper
        "neon" -> look.neon ?: "off"
        else -> ""
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val chunked = items.chunked(3)
        chunked.forEach { rowItems ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowItems.forEach { item ->
                    val unlocked = vm.isUnlocked(profile, item.realKind, item.key, item.price)
                    val equipped = currentKey.equals(item.key, ignoreCase = true)
                    val swatchColor = try {
                        Color(android.graphics.Color.parseColor(item.colorHex))
                    } catch (_: Exception) {
                        Color.Gray
                    }

                    Surface(
                        color = if (equipped) Color(0x332B8BFF) else CardFill,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (equipped) ElectricBlue else LineSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 96.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .testTag("cosmetic_${item.realKind}_${item.key}")
                            .clickable {
                                vm.applyOrBuyCosmetic(item.realKind, item.key, item.price, fromShop)
                            }
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(2.dp, Color(0x66FFFFFF), CircleShape)
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = item.label,
                                fontSize = 11.sp,
                                color = TextPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            val sub = when {
                                unlocked && equipped -> "Terpasang"
                                unlocked -> "Dimiliki"
                                else -> "🪙 ${ProfileRepository.fmtInt(item.price)}"
                            }
                            Text(
                                text = sub,
                                fontSize = 10.sp,
                                color = if (unlocked) TextMuted else GoldCoin,
                                fontWeight = if (unlocked) FontWeight.Normal else FontWeight.Bold
                            )
                        }
                    }
                }
                repeat(3 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        if (kind == "wheel" && fromShop) {
            SectionHeading("Kaliper")
            CosmeticGrid(kind = "caliper", profile = profile, fromShop = true, vm = vm)
        }
    }
}

@Composable
fun UpgradeWorkshopContent(profile: PlayerProfile, vm: CityRushViewModel) {
    val carId = profile.selected
    val owned = profile.cars[carId] ?: return
    val spec = GameConfig.CARS[carId] ?: return
    val repairCost = GameConfig.repairCost(carId, owned.cond.toFloat())

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            color = CardFill,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, LineSubtle)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(spec.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text("Kondisi ${owned.cond}%", fontSize = 12.sp, color = TextMuted)
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x20FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((owned.cond / 100f).coerceIn(0f, 1f))
                            .background(if (owned.cond < 40) RacingRed else ElectricBlue)
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (owned.cond >= 100) {
                    Text("Mobil dalam kondisi prima.", fontSize = 12.sp, color = GreenFree)
                } else {
                    Button(
                        onClick = { vm.repairSelectedCar() },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        modifier = Modifier.testTag("repair_full_button")
                    ) {
                        Text("Perbaiki penuh  🪙 ${ProfileRepository.fmtInt(repairCost)}")
                    }
                }
            }
        }

        StatBarsBlock(carId, owned)

        GameConfig.UPGRADES.values.forEach { u ->
            val lvl = owned.up[u.id]
            val maxed = lvl >= GameConfig.MAX_UP
            val cost = GameConfig.upgradeCost(u.id, lvl)

            Surface(
                color = CardFill,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, LineSubtle)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${u.icon} ${u.name}", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (i in 0 until GameConfig.MAX_UP) {
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (i < lvl) GoldCoin else Color(0x24FFFFFF))
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("+${(u.per * 100).roundToInt()}% per tingkat", fontSize = 11.sp, color = TextMuted)
                    }
                    Spacer(Modifier.width(8.dp))
                    if (maxed) {
                        Surface(
                            color = Color(0x332B8BFF),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ElectricBlue)
                        ) {
                            Text(
                                "MAKS",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    } else {
                        Button(
                            onClick = { vm.upgradeSelectedCar(u.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0x22FFFFFF)),
                            border = BorderStroke(1.dp, LineSubtle),
                            modifier = Modifier.testTag("upgrade_${u.id}_button")
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Upgrade", fontSize = 12.sp, color = TextPrimary)
                                Text("🪙 ${ProfileRepository.fmtInt(cost)}", fontSize = 11.sp, color = GoldCoin, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsContent(
    settings: GameSettings,
    vm: CityRushViewModel,
    quickMode: Boolean = false
) {
    @Composable
    fun sliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, display: String, tag: String, onChange: (Float) -> Unit) {
        Column(modifier = Modifier.padding(vertical = 3.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(label, fontSize = 12.5.sp, color = TextMuted)
                Text(display, fontSize = 12.5.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            }
            Slider(
                value = value,
                onValueChange = onChange,
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = RacingRed,
                    activeTrackColor = RacingRed,
                    inactiveTrackColor = Color(0x33FFFFFF)
                ),
                modifier = Modifier.testTag(tag)
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SectionHeading("Audio")
        sliderRow("Volume utama", settings.master, 0f..1f, "${(settings.master * 100).roundToInt()}", "slider_master") { v ->
            vm.updateSettings { it.copy(master = v) }
        }
        sliderRow("Mesin", settings.engine, 0f..1f, "${(settings.engine * 100).roundToInt()}", "slider_engine") { v ->
            vm.updateSettings { it.copy(engine = v) }
        }
        sliderRow("Efek suara", settings.sfx, 0f..1f, "${(settings.sfx * 100).roundToInt()}", "slider_sfx") { v ->
            vm.updateSettings { it.copy(sfx = v) }
        }
        sliderRow("Musik", settings.music, 0f..1f, "${(settings.music * 100).roundToInt()}", "slider_music") { v ->
            vm.updateSettings { it.copy(music = v) }
        }

        SectionHeading("Kontrol")
        SegmentedRow(
            label = "Gaya kemudi",
            options = listOf("arrows" to "◀ ▶ Tombol", "wheel" to "🎡 Setir", "tilt" to "📱 Tilt"),
            selected = settings.steering,
            tagPrefix = "set_steer"
        ) { v -> vm.updateSettings { it.copy(steering = v) } }

        sliderRow("Sensitivitas tilt", settings.tiltSens, 0.5f..2.0f, String.format("%.2f", settings.tiltSens), "slider_tilt_sens") { v ->
            vm.updateSettings { it.copy(tiltSens = v) }
        }
        sliderRow("Transparansi tombol", settings.controlsOpacity, 0.3f..1.0f, "${(settings.controlsOpacity * 100).roundToInt()}%", "slider_ctrl_opacity") { v ->
            vm.updateSettings { it.copy(controlsOpacity = v) }
        }

        SegmentedRow(
            label = "Transmisi",
            options = listOf("auto" to "Otomatis", "manual" to "Manual"),
            selected = settings.transmission,
            tagPrefix = "set_trans"
        ) { v -> vm.updateSettings { it.copy(transmission = v) } }

        SegmentedRow(
            label = "Tombol layar",
            options = listOf("auto" to "Otomatis", "on" to "Selalu", "off" to "Sembunyi"),
            selected = settings.touch,
            tagPrefix = "set_touch"
        ) { v -> vm.updateSettings { it.copy(touch = v) } }

        SectionHeading("Tampilan")
        SegmentedRow(
            label = "Kualitas grafis",
            options = listOf("low" to "Rendah", "medium" to "Sedang", "high" to "Tinggi"),
            selected = settings.quality,
            tagPrefix = "set_quality"
        ) { v -> vm.updateSettings { it.copy(quality = v) } }

        SegmentedRow(
            label = "Satuan",
            options = listOf("kmh" to "km/jam", "mph" to "mph"),
            selected = settings.units,
            tagPrefix = "set_units"
        ) { v -> vm.updateSettings { it.copy(units = v) } }

        if (!quickMode) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Keyboard: ←→/A D belok · ↑/W gas · ↓/S rem · Shift nitro · Spasi drift · E/Q gigi · C kamera · R pulihkan · Esc jeda.",
                fontSize = 11.5.sp,
                color = TextMuted
            )
        }
    }
}
