package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CarLook
import com.example.data.GameConfig
import com.example.data.GameSettings
import com.example.data.MinimapMeta
import com.example.data.OwnedCar
import com.example.data.PlayerProfile
import com.example.data.ProfileRepository
import com.example.data.RaceResult
import com.example.data.RaceSetup
import com.example.engine3d.GameGLSurfaceView
import com.example.game.AudioEngine
import com.example.game.HudSnapshot
import com.example.game.HudToast
import com.example.game.InputController
import com.example.game.RaceEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LobbyTab(val key: String, val label: String) {
    HOME("home", "GARAGE"),
    PROFILE("profile", "PROFILE"),
    GARAGE("garage", "CARS & GARAGE"),
    SHOP("shop", "SHOP"),
    MOD("mod", "TUNING & MODS"),
    UPGRADE("upgrade", "REPAIR & UPGRADE"),
    SETTINGS("settings", "SETTINGS")
}

enum class AppMode {
    BOOT, LOBBY, LOADING_RACE, RACING
}

data class LobbyToastMsg(
    val id: Long,
    val text: String,
    val isBad: Boolean = false
)

data class CityRushUiState(
    val mode: AppMode = AppMode.BOOT,
    val lobbyTab: LobbyTab = LobbyTab.HOME,
    val shopTab: String = "cars",
    val modTab: String = "paint",
    val profile: PlayerProfile = PlayerProfile(),
    val inspectedCarId: String = "hammerhead",
    val carThumbnails: Map<String, Bitmap> = emptyMap(),
    val raceSetup: RaceSetup = RaceSetup(),
    val showRaceSetupDialog: Boolean = false,
    val loadingText: String = "Memulai…",
    val loadingProgress: Float = 0.05f,
    val errorText: String? = null,
    val lobbyToast: LobbyToastMsg? = null,
    val isPaused: Boolean = false,
    val raceResult: RaceResult? = null,
    val hud: HudSnapshot = HudSnapshot(),
    val hudToasts: List<HudToast> = emptyList(),
    val minimapBase: Bitmap? = null,
    val minimapMeta: MinimapMeta? = null
)

class CityRushViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = ProfileRepository(application)
    val audio = AudioEngine()
    val input = InputController(application)

    private val initialProfile = repo.load()

    private val _uiState = MutableStateFlow(
        CityRushUiState(
            profile = initialProfile,
            inspectedCarId = initialProfile.selected
        )
    )
    val uiState: StateFlow<CityRushUiState> = _uiState.asStateFlow()

    val mapThumbnails: Map<String, Bitmap> = GameConfig.MAP_ORDER.mapNotNull { id ->
        try {
            application.assets.open("maps/$id/minimap.png").use { stream ->
                BitmapFactory.decodeStream(stream)?.let { id to it }
            }
        } catch (_: Exception) {
            null
        }
    }.toMap()

    private var glView: GameGLSurfaceView? = null
    private var toastSeq = 0L
    private var activeRaceEngine: RaceEngine? = null

    init {
        audio.start()
        val s = _uiState.value.profile.settings
        audio.setVolumes(s.master, s.engine, s.sfx, s.music)
        input.tiltSensitivity = s.tiltSens
    }

    fun attachGlView(view: GameGLSurfaceView) {
        if (glView === view) return
        glView = view
        view.listener = object : GameGLSurfaceView.Listener {
            override fun onShowroomReady() {
                val p = _uiState.value.profile
                val look = p.cars[p.selected]?.look ?: CarLook()
                view.showShowroomCar(p.selected, look)
                val looksMap = GameConfig.CAR_ORDER.associateWith { id ->
                    p.cars[id]?.look ?: CarLook()
                }
                view.generateMissingThumbnails(looksMap)
                _uiState.update { it.copy(mode = AppMode.LOBBY, inspectedCarId = p.selected, loadingProgress = 1f) }
                audio.startMusic("menu")
            }

            override fun onCarThumbnailsReady(thumbs: Map<String, Bitmap>) {
                _uiState.update { it.copy(carThumbnails = thumbs) }
            }

            override fun onLoadingProgress(text: String, progress: Float) {
                _uiState.update { it.copy(loadingText = text, loadingProgress = progress) }
            }

            override fun onRaceStarted(engine: RaceEngine) {
                activeRaceEngine = engine
                val baseBmp = buildMinimapRouteBitmap(engine)
                _uiState.update {
                    it.copy(
                        mode = AppMode.RACING,
                        isPaused = false,
                        raceResult = null,
                        hud = engine.buildHudSnapshot(),
                        hudToasts = emptyList(),
                        minimapBase = baseBmp,
                        minimapMeta = engine.minimapMeta
                    )
                }
                if (_uiState.value.profile.settings.steering == "tilt") {
                    input.startTilt()
                }
            }

            override fun onHudUpdate(snapshot: HudSnapshot, toasts: List<HudToast>) {
                _uiState.update { cur ->
                    val merged = if (toasts.isEmpty()) cur.hudToasts else (cur.hudToasts + toasts).takeLast(4)
                    cur.copy(hud = snapshot, hudToasts = merged)
                }
                if (toasts.isNotEmpty()) {
                    toasts.forEach { t ->
                        viewModelScope.launch {
                            delay(1700)
                            _uiState.update { cur ->
                                cur.copy(hudToasts = cur.hudToasts.filterNot { it.id == t.id })
                            }
                        }
                    }
                }
            }

            override fun onRacePauseRequested() {
                pauseRace()
            }

            override fun onRaceFinished(result: RaceResult) {
                commitRaceResult(result)
                _uiState.update { it.copy(raceResult = result) }
            }

            override fun onFatalError(msg: String) {
                _uiState.update { it.copy(errorText = msg, mode = AppMode.LOBBY) }
            }
        }
    }

    private fun buildMinimapRouteBitmap(engine: RaceEngine): Bitmap {
        val mm = engine.minimapMeta
        val src = engine.minimapBitmap
        val out = Bitmap.createBitmap(mm.w, mm.h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(src, 0f, 0f, null)

        val paint = Paint().apply {
            color = android.graphics.Color.argb(230, 40, 220, 255)
            strokeWidth = 2.4f
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            isAntiAlias = true
        }
        val path = android.graphics.Path()
        val r = engine.route
        for (i in 0 until r.n) {
            val u = (r.px[i] - mm.x0) / mm.scale
            val v = (r.pz[i] - mm.z0) / mm.scale
            if (i == 0) path.moveTo(u, v) else path.lineTo(u, v)
        }
        path.close()
        canvas.drawPath(path, paint)
        return out
    }

    fun selectLobbyTab(tab: LobbyTab) {
        audio.sfxClick()
        val p = _uiState.value.profile
        val nextTab = if (tab != LobbyTab.HOME && _uiState.value.lobbyTab == tab) LobbyTab.HOME else tab
        if (nextTab == LobbyTab.HOME || nextTab == LobbyTab.MOD || nextTab == LobbyTab.UPGRADE) {
            glView?.showShowroomCar(p.selected, p.cars[p.selected]?.look ?: CarLook())
            _uiState.update { it.copy(lobbyTab = nextTab, inspectedCarId = p.selected) }
        } else {
            _uiState.update { it.copy(lobbyTab = nextTab) }
        }
    }

    fun openCustomize() {
        audio.sfxClick()
        val p = _uiState.value.profile
        glView?.showShowroomCar(p.selected, p.cars[p.selected]?.look ?: CarLook())
        _uiState.update { it.copy(lobbyTab = LobbyTab.MOD, modTab = "paint", inspectedCarId = p.selected) }
    }

    fun setShowRaceSetupDialog(show: Boolean) {
        audio.sfxClick()
        _uiState.update { it.copy(showRaceSetupDialog = show) }
    }

    fun selectShopTab(tab: String) {
        audio.sfxClick()
        _uiState.update { it.copy(shopTab = tab) }
    }

    fun selectModTab(tab: String) {
        audio.sfxClick()
        _uiState.update { it.copy(modTab = tab) }
    }

    fun selectMap(mapId: String) {
        audio.sfxClick()
        _uiState.update { it.copy(raceSetup = it.raceSetup.copy(map = mapId)) }
    }

    fun setSetupLaps(laps: Int) {
        audio.sfxClick()
        _uiState.update { it.copy(raceSetup = it.raceSetup.copy(laps = laps)) }
    }

    fun setSetupRivals(rivals: Int) {
        audio.sfxClick()
        _uiState.update { it.copy(raceSetup = it.raceSetup.copy(rivals = rivals)) }
    }

    fun toggleNitroPack() {
        audio.sfxClick()
        _uiState.update { it.copy(raceSetup = it.raceSetup.copy(usePack = !it.raceSetup.usePack)) }
    }

    fun toggleQuickTransmission() {
        audio.sfxClick()
        val cur = _uiState.value.profile.settings
        val next = if (cur.transmission == "manual") "auto" else "manual"
        updateSettings { it.copy(transmission = next) }
        activeRaceEngine?.let { eng ->
            eng.player.phys.autoTransmission = (next != "manual")
        }
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        val cur = _uiState.value.profile
        val nextSettings = transform(cur.settings)
        val updated = cur.copy(settings = nextSettings)
        saveProfile(updated)
        audio.setVolumes(nextSettings.master, nextSettings.engine, nextSettings.sfx, nextSettings.music)
        input.tiltSensitivity = nextSettings.tiltSens
        if (nextSettings.steering == "tilt" && _uiState.value.mode == AppMode.RACING) {
            input.startTilt()
        } else {
            input.stopTilt()
        }
        glView?.updateQuality(nextSettings)
        activeRaceEngine?.let { eng ->
            eng.player.phys.autoTransmission = (nextSettings.transmission != "manual")
        }
    }

    fun updatePlayerName(name: String) {
        val cleaned = name.take(14)
        val cur = _uiState.value.profile
        saveProfile(cur.copy(name = cleaned))
    }

    fun normalizePlayerNameOnDone() {
        val cur = _uiState.value.profile
        if (cur.name.isBlank()) {
            saveProfile(cur.copy(name = "ApexRacer"))
        }
    }

    fun selectOrPreviewCarFromCarousel(carId: String) {
        val p = _uiState.value.profile
        if (p.cars.containsKey(carId)) {
            selectCar(carId)
        } else {
            inspectCar(carId)
        }
    }

    fun selectCar(carId: String) {
        val p = _uiState.value.profile
        if (!p.cars.containsKey(carId)) return
        audio.sfxOk()
        val updated = p.copy(selected = carId)
        saveProfile(updated)
        _uiState.update { it.copy(inspectedCarId = carId) }
        glView?.showShowroomCar(carId, updated.cars[carId]?.look ?: CarLook())
    }

    fun inspectCar(carId: String) {
        audio.sfxClick()
        val p = _uiState.value.profile
        val look = p.cars[carId]?.look ?: CarLook()
        _uiState.update { it.copy(inspectedCarId = carId) }
        glView?.showShowroomCar(carId, look)
    }

    fun buyCar(carId: String) {
        val spec = GameConfig.CARS[carId] ?: return
        val p = _uiState.value.profile
        if (p.cars.containsKey(carId)) return
        if (!trySpend(spec.price)) return
        val curAfterSpend = _uiState.value.profile
        val updated = curAfterSpend.copy(
            selected = carId,
            cars = curAfterSpend.cars + (carId to OwnedCar())
        )
        saveProfile(updated)
        _uiState.update { it.copy(inspectedCarId = carId) }
        glView?.showShowroomCar(carId, CarLook())
        showLobbyToast("${spec.name} dibeli!")
    }

    fun refillFuel() {
        val p = _uiState.value.profile
        if (p.fuel >= p.maxFuel) {
            showLobbyToast("Bahan bakar sudah penuh (${p.fuel}/${p.maxFuel})")
            return
        }
        if (p.gems >= 15) {
            saveProfile(p.copy(gems = p.gems - 15, fuel = p.maxFuel))
            audio.sfxOk()
            showLobbyToast("Bahan bakar terisi penuh (-15 Gems)")
        } else {
            saveProfile(p.copy(fuel = p.maxFuel))
            audio.sfxOk()
            showLobbyToast("Bahan bakar diisi gratis")
        }
    }

    fun exchangeGemsForCoins() {
        val p = _uiState.value.profile
        if (p.gems < 100) {
            audio.sfxErr()
            showLobbyToast("Gems kurang (butuh 100 Gems)", isBad = true)
            return
        }
        saveProfile(p.copy(gems = p.gems - 100, coins = p.coins + 10000))
        audio.sfxBuy()
        showLobbyToast("+10.000 Gold (-100 Gems)")
    }

    fun buyNitroPack() {
        if (!trySpend(1500)) return
        val p = _uiState.value.profile
        val updated = p.copy(items = p.items.copy(nitro = p.items.nitro + 1))
        saveProfile(updated)
        showLobbyToast("Paket nitro +1")
    }

    fun buyRepairKit() {
        val p = _uiState.value.profile
        val car = p.cars[p.selected] ?: return
        if (car.cond >= 100) {
            showLobbyToast("Mobil sudah prima")
            return
        }
        if (!trySpend(1200)) return
        val p2 = _uiState.value.profile
        val c2 = p2.cars.getValue(p2.selected)
        val updated = p2.copy(cars = p2.cars + (p2.selected to c2.copy(cond = (c2.cond + 40).coerceAtMost(100))))
        saveProfile(updated)
        showLobbyToast("Kondisi +40%")
    }

    fun applyOrBuyCosmetic(kind: String, key: String, price: Int, fromShop: Boolean) {
        val p = _uiState.value.profile
        val unlocked = isUnlocked(p, kind, key, price)
        var currentProfile = p
        if (!unlocked) {
            if (!trySpend(price)) return
            currentProfile = unlockCosmetic(_uiState.value.profile, kind, key)
            saveProfile(currentProfile)
            showLobbyToast("Item terbuka!")
        }
        if (fromShop) return

        val car = currentProfile.cars[currentProfile.selected] ?: return
        val newLook = when (kind) {
            "paint" -> car.look.copy(paint = key)
            "finish" -> car.look.copy(finish = key)
            "rim" -> car.look.copy(rim = key)
            "caliper" -> car.look.copy(caliper = key)
            "neon" -> car.look.copy(neon = if (key == "off") null else key)
            else -> car.look
        }
        val updated = currentProfile.copy(
            cars = currentProfile.cars + (currentProfile.selected to car.copy(look = newLook))
        )
        saveProfile(updated)
        glView?.updateShowroomLook(newLook)
        audio.sfxOk()
    }

    fun repairSelectedCar() {
        val p = _uiState.value.profile
        val car = p.cars[p.selected] ?: return
        if (car.cond >= 100) return
        val cost = GameConfig.repairCost(p.selected, car.cond.toFloat())
        if (!trySpend(cost)) return
        val p2 = _uiState.value.profile
        val c2 = p2.cars.getValue(p2.selected)
        saveProfile(p2.copy(cars = p2.cars + (p2.selected to c2.copy(cond = 100))))
        showLobbyToast("Mobil diperbaiki")
    }

    fun upgradeSelectedCar(upId: String) {
        val p = _uiState.value.profile
        val car = p.cars[p.selected] ?: return
        val curLvl = car.up[upId]
        if (curLvl >= GameConfig.MAX_UP) return
        val cost = GameConfig.upgradeCost(upId, curLvl)
        if (!trySpend(cost)) return
        val p2 = _uiState.value.profile
        val c2 = p2.cars.getValue(p2.selected)
        val nextUp = c2.up.increment(upId)
        saveProfile(p2.copy(cars = p2.cars + (p2.selected to c2.copy(up = nextUp))))
        val upName = GameConfig.UPGRADES[upId]?.name ?: upId
        showLobbyToast("$upName naik ke ${curLvl + 1}")
    }

    fun resetProgress() {
        audio.sfxClick()
        val fresh = repo.reset()
        _uiState.update {
            it.copy(
                profile = fresh,
                inspectedCarId = fresh.selected,
                lobbyTab = LobbyTab.HOME,
                raceSetup = RaceSetup()
            )
        }
        glView?.showShowroomCar(fresh.selected, fresh.cars[fresh.selected]?.look ?: CarLook())
        showLobbyToast("Progres direset")
    }

    fun startRace() {
        if (_uiState.value.mode == AppMode.LOADING_RACE || _uiState.value.mode == AppMode.RACING) return
        audio.sfxClick()
        audio.stopMusic()
        var p = _uiState.value.profile
        var setup = _uiState.value.raceSetup
        if (p.fuel > 0) {
            p = p.copy(fuel = p.fuel - 1)
            saveProfile(p)
        }
        if (setup.usePack && p.items.nitro > 0) {
            p = p.copy(items = p.items.copy(nitro = p.items.nitro - 1))
            saveProfile(p)
        } else if (setup.usePack) {
            setup = setup.copy(usePack = false)
        }
        _uiState.update {
            it.copy(
                mode = AppMode.LOADING_RACE,
                showRaceSetupDialog = false,
                loadingText = "Menyiapkan balapan…",
                loadingProgress = 0.02f,
                raceSetup = setup.copy(usePack = false),
                errorText = null
            )
        }
        input.resetAllTouch()
        glView?.startRace(p, setup)
    }

    fun pauseRace() {
        if (_uiState.value.mode != AppMode.RACING) return
        glView?.setRacePaused(true)
        audio.suspend()
        input.resetAllTouch()
        _uiState.update { it.copy(isPaused = true) }
    }

    fun resumeRace() {
        if (_uiState.value.mode != AppMode.RACING) return
        glView?.setRacePaused(false)
        audio.resume()
        _uiState.update { it.copy(isPaused = false) }
    }

    fun restartRace() {
        abortRaceProgress()
        input.stopTilt()
        input.resetAllTouch()
        audio.resume()
        _uiState.update {
            it.copy(
                mode = AppMode.LOADING_RACE,
                isPaused = false,
                raceResult = null,
                loadingText = "Mengulang balapan…",
                loadingProgress = 0.05f
            )
        }
        val p = _uiState.value.profile
        glView?.startRace(p, _uiState.value.raceSetup)
    }

    fun quitRace() {
        abortRaceProgress()
        input.stopTilt()
        input.resetAllTouch()
        audio.resume()
        activeRaceEngine = null
        val p = _uiState.value.profile
        val look = p.cars[p.selected]?.look ?: CarLook()
        _uiState.update {
            it.copy(
                mode = AppMode.LOBBY,
                lobbyTab = LobbyTab.HOME,
                inspectedCarId = p.selected,
                isPaused = false,
                raceResult = null,
                hudToasts = emptyList()
            )
        }
        glView?.quitRaceToShowroom(p.selected, look)
    }

    fun clearError() {
        _uiState.update { it.copy(errorText = null) }
    }

    fun onAppPause() {
        if (_uiState.value.mode == AppMode.RACING && !_uiState.value.isPaused && _uiState.value.raceResult == null) {
            pauseRace()
        } else {
            audio.suspend()
        }
        glView?.onPause()
    }

    fun onAppResume() {
        glView?.onResume()
        if (!_uiState.value.isPaused) {
            audio.resume()
        }
    }

    private fun commitRaceResult(res: RaceResult) {
        val eng = activeRaceEngine ?: return
        if (eng.isCommitted()) return
        eng.markCommitted()
        val (cond, distKm, driftKm) = eng.buildCommitData()
        val (nitroUsed, crashes, playtime) = eng.getExtraStats()
        val p = _uiState.value.profile
        val st = p.stats
        val bestLaps = st.bestLaps.toMutableMap()
        if (res.best != null) {
            val prev = bestLaps[res.mapId]
            if (prev == null || res.best < prev) bestLaps[res.mapId] = res.best
        }
        val car = p.cars[eng.playerCarId]
        val updatedCars = if (car != null) p.cars + (eng.playerCarId to car.copy(cond = cond)) else p.cars
        val bonusGems = if (res.rank == 1) 25 else if (res.rank <= 3) 10 else 0
        val updated = p.copy(
            coins = p.coins + res.coins,
            gems = p.gems + bonusGems,
            xp = p.xp + res.xp,
            cars = updatedCars,
            stats = st.copy(
                races = st.races + 1,
                wins = st.wins + if (res.rank == 1) 1 else 0,
                podiums = st.podiums + if (res.rank <= 3) 1 else 0,
                distance = st.distance + distKm,
                topSpeed = maxOf(st.topSpeed, res.topSpeedMps * 3.6),
                driftDist = st.driftDist + driftKm,
                nitroUsed = st.nitroUsed + nitroUsed,
                crashes = st.crashes + crashes,
                playtime = st.playtime + playtime,
                bestLaps = bestLaps
            )
        )
        saveProfile(updated)
    }

    private fun abortRaceProgress() {
        val eng = activeRaceEngine ?: return
        if (!eng.isCommitted()) {
            val (cond, _, _) = eng.buildCommitData()
            val p = _uiState.value.profile
            val car = p.cars[eng.playerCarId]
            if (car != null) {
                saveProfile(p.copy(cars = p.cars + (eng.playerCarId to car.copy(cond = cond))))
            }
        }
    }

    private fun trySpend(amount: Int): Boolean {
        val p = _uiState.value.profile
        if (p.coins < amount) {
            showLobbyToast("Koin tidak cukup (kurang ${ProfileRepository.fmtInt(amount - p.coins)})", isBad = true)
            audio.sfxErr()
            return false
        }
        saveProfile(p.copy(coins = p.coins - amount))
        audio.sfxBuy()
        return true
    }

    fun isUnlocked(p: PlayerProfile, kind: String, key: String, price: Int): Boolean {
        if (price == 0) return true
        return when (kind) {
            "paint" -> p.unlocked.paint.contains(key)
            "finish" -> p.unlocked.finish.contains(key)
            "rim" -> p.unlocked.rim.contains(key)
            "caliper" -> p.unlocked.caliper.contains(key)
            "neon" -> p.unlocked.neon.contains(key)
            else -> false
        }
    }

    private fun unlockCosmetic(p: PlayerProfile, kind: String, key: String): PlayerProfile {
        val u = p.unlocked
        val nextU = when (kind) {
            "paint" -> u.copy(paint = u.paint + key)
            "finish" -> u.copy(finish = u.finish + key)
            "rim" -> u.copy(rim = u.rim + key)
            "caliper" -> u.copy(caliper = u.caliper + key)
            "neon" -> u.copy(neon = u.neon + key)
            else -> u
        }
        return p.copy(unlocked = nextU)
    }

    private fun saveProfile(profile: PlayerProfile) {
        repo.save(profile)
        _uiState.update { it.copy(profile = profile) }
    }

    private fun showLobbyToast(msg: String, isBad: Boolean = false) {
        val id = ++toastSeq
        _uiState.update { it.copy(lobbyToast = LobbyToastMsg(id, msg, isBad)) }
        viewModelScope.launch {
            delay(2000)
            _uiState.update { cur ->
                if (cur.lobbyToast?.id == id) cur.copy(lobbyToast = null) else cur
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        input.stopTilt()
        audio.release()
    }
}
