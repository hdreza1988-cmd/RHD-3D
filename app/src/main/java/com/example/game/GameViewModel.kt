package com.example.game

import androidx.lifecycle.ViewModel
import com.example.BuildConfig
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.character.FacingDirection8
import com.example.game.character.LocomotionState
import com.example.game.character.MechLoadout
import com.example.game.cosmetic.MechCosmeticCatalog
import com.example.game.equipment.AuxiliaryInventoryItem
import com.example.game.equipment.CombineValidation
import com.example.game.equipment.EquipmentComparison
import com.example.game.equipment.EquipmentForgeRules
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentPersistence
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentRepository
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.EquipmentStatsCalculator
import com.example.game.equipment.InventoryCategory
import com.example.game.equipment.InventoryFilter
import com.example.game.equipment.InventorySortOption
import com.example.game.equipment.OperationResult
import com.example.game.equipment.SetBonusStatus
import com.example.game.equipment.UpgradePreview
import com.example.game.render.DayPhase
import com.example.game.render.RenderStats
import com.example.game.render.WorldRenderer
import com.example.game.settings.GameSettings
import com.example.game.settings.QualityPreset
import com.example.game.weapon.MechWeaponCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import kotlin.math.roundToInt

/**
 * Top-level stage distinguishing the integrated Hangar Lobby, the Modular Garage rigging bay,
 * and active 2.5D Desert Basin sandbox exploration.
 */
enum class GameSessionStage {
    LOBBY,
    GARAGE,
    SANDBOX,
}

enum class GarageTab(val label: String) {
    LOADOUT("LOADOUT"),
    INVENTORY("INVENTORY"),
    FORGE("FORGE"),
    COSMETICS("STYLE"),
    GUNS("GUNS"),
}

/**
 * Throttled HUD + Garage snapshot emitted to Jetpack Compose overlays so the game Canvas
 * runs smoothly at display refresh rate without triggering heavy full-screen recompositions.
 */
data class GameUiState(
    val sessionStage: GameSessionStage = GameSessionStage.LOBBY,
    val garageTab: GarageTab = GarageTab.LOADOUT,
    val hasActiveSandboxSession: Boolean = false,
    val isPaused: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val isLoadoutOpen: Boolean = false,
    val isFullMapOpen: Boolean = false,
    val isDiscoveryDialogOpen: Boolean = false,
    val hasDiscoveredCairn: Boolean = false,
    val canInteract: Boolean = false,
    val playerX: Float = 0f,
    val playerY: Float = 4.5f,
    val facingAngleRad: Float = (-Math.PI * 0.5).toFloat(),
    val facing8: FacingDirection8 = FacingDirection8.N,
    val locomotion: LocomotionState = LocomotionState.IDLE,
    val mechLoadout: MechLoadout = MechLoadout(),
    val previewLoadout: MechLoadout = MechLoadout(),
    val previewCandidate: EquipmentInstance? = null,
    val previewComparison: EquipmentComparison? = null,
    val confirmedCosmeticId: String = MechCosmeticCatalog.DEFAULT_ID,
    val previewCosmeticId: String? = null,
    val confirmedWeaponId: String = MechWeaponCatalog.DEFAULT_ID,
    val previewWeaponId: String? = null,
    val selectedEquipmentSlot: EquipmentSlot = EquipmentSlot.HELMET,
    val allEquipment: List<EquipmentInstance> = emptyList(),
    val filteredEquipment: List<EquipmentInstance> = emptyList(),
    val equippedIdsBySlot: Map<EquipmentSlot, String?> = emptyMap(),
    val equippedBySlot: Map<EquipmentSlot, EquipmentInstance?> = emptyMap(),
    val auxiliaryInventory: List<AuxiliaryInventoryItem> = emptyList(),
    val selectedInventoryCategory: InventoryCategory = InventoryCategory.EQUIPMENT,
    val inventoryFilter: InventoryFilter = InventoryFilter(),
    val inventorySort: InventorySortOption = InventorySortOption.RARITY_DESC,
    val setBonusStatuses: List<SetBonusStatus> = emptyList(),
    val activeSetStatuses: List<SetBonusStatus> = emptyList(),
    val forgeCombineSelectedIds: List<String> = emptyList(),
    val forgeCombineValidation: CombineValidation? = null,
    val forgeUpgradeTargetId: String? = null,
    val forgeUpgradePreview: UpgradePreview? = null,
    val equipmentStatusMessage: String? = null,
    val gameVersionName: String = BuildConfig.GAME_VERSION_NAME,
    val gameVersionCode: Int = BuildConfig.GAME_VERSION_CODE,
    val currentAmmo: Int = 24,
    val magazineCapacity: Int = 24,
    val isReloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val dayPhase: DayPhase = DayPhase.MORNING,
    val fps: Int = 60,
    val renderStats: RenderStats = RenderStats(),
    val settings: GameSettings = GameSettings(),
)

class GameViewModel : ViewModel() {

    val engine = GameEngine()
    val renderer = WorldRenderer()
    val equipmentRepository = EquipmentRepository()

    private var hasAttachedStorage = false

    private val _uiState = MutableStateFlow(buildInitialUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    // Lightweight frame counter for Canvas invalidation tick
    private val _frameTick = MutableStateFlow(0L)
    val frameTick: StateFlow<Long> = _frameTick.asStateFlow()

    private var uiSyncAccumulator = 0f
    private var fpsAccumTime = 0f
    private var fpsFrameCount = 0
    private var currentFps = 60
    private var lastRenderStats = RenderStats()

    init {
        syncEngineFromRepository()
        refreshEquipmentState()
    }

    private fun buildInitialUiState(): GameUiState {
        val eval = equipmentRepository.evaluate()
        val snap = equipmentRepository.state.resolveVisualSnapshot()
        val loadout = MechLoadout(
            armAttachment = equipmentRepository.state.armAttachment,
            armorPlating = equipmentRepository.state.legacyArmorTier,
            equipment = snap,
            attributes = eval.attributes,
            cosmeticId = equipmentRepository.state.confirmedCosmeticId,
            weaponId = equipmentRepository.state.confirmedWeaponId,
        )
        return GameUiState(
            playerX = engine.playerX,
            playerY = engine.playerY,
            facingAngleRad = engine.currentPose.facingAngleRad,
            facing8 = engine.currentPose.facing8,
            mechLoadout = loadout,
            previewLoadout = loadout,
            confirmedCosmeticId = equipmentRepository.state.confirmedCosmeticId,
            previewCosmeticId = null,
            confirmedWeaponId = equipmentRepository.state.confirmedWeaponId,
            previewWeaponId = null,
            allEquipment = equipmentRepository.state.inventory,
            filteredEquipment = equipmentRepository.queryInventory(InventoryFilter(), InventorySortOption.RARITY_DESC),
            equippedIdsBySlot = equipmentRepository.state.equippedIds,
            equippedBySlot = equipmentRepository.state.equippedBySlot,
            auxiliaryInventory = equipmentRepository.state.auxiliaryItems,
            setBonusStatuses = eval.setStatuses,
            activeSetStatuses = eval.activeSetStatuses,
            forgeUpgradeTargetId = snap.helmet?.id,
            forgeUpgradePreview = snap.helmet?.let { EquipmentForgeRules.previewUpgrade(it) },
            currentAmmo = engine.currentAmmo,
            magazineCapacity = engine.magazineCapacity,
            dayPhase = engine.dayNight.phase,
        )
    }

    fun attachStorageDir(filesDir: File) {
        if (hasAttachedStorage) return
        hasAttachedStorage = true
        val file = File(filesDir, EquipmentPersistence.FILE_NAME)
        val hasExistingSave = file.exists() && file.length() > 0L
        equipmentRepository.attachStorageFile(file, reloadExisting = hasExistingSave)
        if (hasExistingSave) {
            syncEngineFromRepository()
            refreshEquipmentState()
        }
    }

    fun attachStorageFileForTesting(file: File, reloadExisting: Boolean = true) {
        hasAttachedStorage = true
        equipmentRepository.attachStorageFile(file, reloadExisting = reloadExisting)
        syncEngineFromRepository()
        refreshEquipmentState()
    }

    private fun syncEngineFromRepository() {
        val repoState = equipmentRepository.state
        val eval = equipmentRepository.evaluate()
        val snap = repoState.resolveVisualSnapshot()
        val restoredLoadout = MechLoadout(
            armAttachment = repoState.armAttachment,
            armorPlating = repoState.legacyArmorTier,
            equipment = snap,
            attributes = eval.attributes,
            cosmeticId = repoState.confirmedCosmeticId,
            weaponId = repoState.confirmedWeaponId,
        )
        engine.restorePersistedState(restoredLoadout, repoState.hasDiscoveredCairn)
    }

    val isSimulationActive: Boolean
        get() {
            val s = _uiState.value
            return s.sessionStage == GameSessionStage.SANDBOX &&
                !s.isPaused &&
                !s.isSettingsOpen &&
                !s.isLoadoutOpen &&
                !s.isFullMapOpen &&
                !s.isDiscoveryDialogOpen
        }

    fun onFrame(dt: Float) {
        if (!isSimulationActive) {
            return
        }
        engine.step(dt)
        _frameTick.value = _frameTick.value + 1L

        fpsAccumTime += dt
        fpsFrameCount++
        if (fpsAccumTime >= 0.45f) {
            currentFps = (fpsFrameCount / fpsAccumTime).roundToInt().coerceIn(1, 144)
            fpsAccumTime = 0f
            fpsFrameCount = 0
        }

        uiSyncAccumulator += dt
        if (uiSyncAccumulator >= 0.08f) {
            uiSyncAccumulator = 0f
            syncHudSnapshot()
        }
    }

    fun reportRenderStats(stats: RenderStats) {
        lastRenderStats = stats
    }

    // --- Lobby / Garage / Sandbox Session Navigation ---

    fun deployToSandbox(resetToSpawn: Boolean = false) {
        engine.setJoystickInput(0f, 0f)
        if (resetToSpawn) {
            engine.resetPlayerToSpawn()
        }
        _frameTick.value = _frameTick.value + 1L
        _uiState.update {
            it.copy(
                sessionStage = GameSessionStage.SANDBOX,
                hasActiveSandboxSession = true,
                previewCandidate = null,
                previewComparison = null,
                previewCosmeticId = null,
                previewWeaponId = null,
                previewLoadout = engine.mechLoadout,
                isPaused = false,
                isSettingsOpen = false,
                isLoadoutOpen = false,
                isFullMapOpen = false,
                isDiscoveryDialogOpen = false,
                playerX = engine.playerX,
                playerY = engine.playerY,
                facingAngleRad = engine.currentPose.facingAngleRad,
                facing8 = engine.currentPose.facing8,
                locomotion = engine.currentPose.locomotion,
                mechLoadout = engine.mechLoadout,
                currentAmmo = engine.currentAmmo,
                magazineCapacity = engine.magazineCapacity,
                isReloading = engine.isReloading,
                reloadProgress = engine.reloadProgress,
                canInteract = engine.canInteractWithDiscovery,
                hasDiscoveredCairn = engine.isDiscoveryComplete,
                dayPhase = engine.dayNight.phase,
            )
        }
    }

    fun openGarage(tab: GarageTab = GarageTab.LOADOUT) {
        engine.setJoystickInput(0f, 0f)
        _uiState.update {
            it.copy(
                sessionStage = GameSessionStage.GARAGE,
                garageTab = tab,
                isPaused = false,
                isSettingsOpen = false,
                isLoadoutOpen = false,
                isFullMapOpen = false,
                isDiscoveryDialogOpen = false,
            )
        }
    }

    fun returnToLobby() {
        engine.setJoystickInput(0f, 0f)
        _uiState.update {
            it.copy(
                sessionStage = GameSessionStage.LOBBY,
                previewCandidate = null,
                previewComparison = null,
                previewCosmeticId = null,
                previewWeaponId = null,
                previewLoadout = engine.mechLoadout,
                isPaused = false,
                isSettingsOpen = false,
                isLoadoutOpen = false,
                isFullMapOpen = false,
                isDiscoveryDialogOpen = false,
            )
        }
    }

    // --- 5-Slot Equipment, Inventory & Forge Controls (100% Free Development Mode) ---

    fun selectGarageTab(tab: GarageTab) {
        _uiState.update { it.copy(garageTab = tab) }
    }

    fun selectEquipmentSlot(slot: EquipmentSlot) {
        val equippedForSlot = equipmentRepository.state.equippedBySlot[slot]
        _uiState.update {
            it.copy(
                selectedEquipmentSlot = slot,
                previewCandidate = null,
                previewComparison = null,
                previewLoadout = engine.mechLoadout,
                forgeUpgradeTargetId = equippedForSlot?.id ?: it.forgeUpgradeTargetId,
            )
        }
        refreshEquipmentState()
    }

    fun previewEquipmentCandidate(candidate: EquipmentInstance) {
        val comparison = equipmentRepository.compareCandidate(candidate)
        val previewSnap = engine.mechLoadout.equipment.withReplacedSlot(candidate, candidate.slot)
        val previewAttrs = comparison.candidate
        val effectiveCosmetic = _uiState.value.previewCosmeticId ?: engine.mechLoadout.cosmeticId
        val effectiveWeapon = MechWeaponCatalog.findOrDefault(_uiState.value.previewWeaponId ?: engine.mechLoadout.weaponId)
        val previewRig = engine.mechLoadout.copy(
            equipment = previewSnap,
            attributes = previewAttrs,
            cosmeticId = effectiveCosmetic,
            weaponId = effectiveWeapon.id,
            armAttachment = effectiveWeapon.archetype.legacyAttachment,
        )
        _uiState.update {
            it.copy(
                selectedEquipmentSlot = candidate.slot,
                previewCandidate = candidate,
                previewComparison = comparison,
                previewLoadout = previewRig,
                forgeUpgradeTargetId = candidate.id,
                forgeUpgradePreview = EquipmentForgeRules.previewUpgrade(candidate),
            )
        }
    }

    fun clearEquipmentPreview() {
        _uiState.update {
            val effectiveCosmetic = it.previewCosmeticId ?: engine.mechLoadout.cosmeticId
            val effectiveWeapon = MechWeaponCatalog.findOrDefault(it.previewWeaponId ?: engine.mechLoadout.weaponId)
            it.copy(
                previewCandidate = null,
                previewComparison = null,
                previewLoadout = engine.mechLoadout.copy(
                    cosmeticId = effectiveCosmetic,
                    weaponId = effectiveWeapon.id,
                    armAttachment = effectiveWeapon.archetype.legacyAttachment,
                ),
            )
        }
    }

    // --- 30-Design Cosmetic Gallery (Free Preview Separate from Confirmed Selection) ---

    fun previewCosmetic(cosmeticId: String) {
        val valid = MechCosmeticCatalog.findById(cosmeticId) ?: return
        _uiState.update { current ->
            current.copy(
                previewCosmeticId = valid.id,
                previewLoadout = current.previewLoadout.copy(cosmeticId = valid.id),
            )
        }
        _frameTick.value = _frameTick.value + 1L
    }

    fun clearCosmeticPreview() {
        _uiState.update { current ->
            current.copy(
                previewCosmeticId = null,
                previewLoadout = current.previewLoadout.copy(cosmeticId = engine.mechLoadout.cosmeticId),
            )
        }
        _frameTick.value = _frameTick.value + 1L
    }

    fun confirmCosmeticSelection() {
        val targetId = _uiState.value.previewCosmeticId ?: return
        when (val res = equipmentRepository.updateConfirmedCosmetic(targetId)) {
            is OperationResult.Success -> {
                syncEngineFromRepository()
                _frameTick.value = _frameTick.value + 1L
                refreshEquipmentState(
                    statusMessage = res.message,
                    clearPreview = false,
                )
                _uiState.update { current ->
                    current.copy(
                        confirmedCosmeticId = res.value,
                        previewCosmeticId = null,
                        mechLoadout = engine.mechLoadout,
                        previewLoadout = current.previewLoadout.copy(cosmeticId = res.value),
                    )
                }
            }
            is OperationResult.Failure -> {
                _uiState.update { it.copy(equipmentStatusMessage = res.reason) }
            }
        }
    }

    // --- 30-Model Armory Guns Tab (Free Preview Separate from Confirmed Selection) ---

    fun previewWeapon(weaponId: String) {
        val valid = MechWeaponCatalog.findById(weaponId) ?: return
        _uiState.update { current ->
            current.copy(
                previewWeaponId = valid.id,
                previewLoadout = current.previewLoadout.copy(
                    weaponId = valid.id,
                    armAttachment = valid.archetype.legacyAttachment,
                ),
            )
        }
        _frameTick.value = _frameTick.value + 1L
    }

    fun clearWeaponPreview() {
        _uiState.update { current ->
            current.copy(
                previewWeaponId = null,
                previewLoadout = current.previewLoadout.copy(
                    weaponId = engine.mechLoadout.weaponId,
                    armAttachment = engine.mechLoadout.armAttachment,
                ),
            )
        }
        _frameTick.value = _frameTick.value + 1L
    }

    fun confirmWeaponSelection() {
        val targetId = _uiState.value.previewWeaponId ?: return
        when (val res = equipmentRepository.updateConfirmedWeapon(targetId)) {
            is OperationResult.Success -> {
                syncEngineFromRepository()
                _frameTick.value = _frameTick.value + 1L
                val equipped = MechWeaponCatalog.findOrDefault(res.value)
                refreshEquipmentState(
                    statusMessage = res.message,
                    clearPreview = false,
                )
                _uiState.update { current ->
                    current.copy(
                        confirmedWeaponId = res.value,
                        previewWeaponId = null,
                        mechLoadout = engine.mechLoadout,
                        previewLoadout = current.previewLoadout.copy(
                            weaponId = res.value,
                            armAttachment = equipped.archetype.legacyAttachment,
                        ),
                        currentAmmo = engine.currentAmmo,
                        magazineCapacity = engine.magazineCapacity,
                        isReloading = engine.isReloading,
                        reloadProgress = engine.reloadProgress,
                    )
                }
            }
            is OperationResult.Failure -> {
                _uiState.update { it.copy(equipmentStatusMessage = res.reason) }
            }
        }
    }

    fun confirmPreviewEquip() {
        val candidate = _uiState.value.previewCandidate ?: return
        equipEquipmentItem(candidate.id)
    }

    fun equipEquipmentItem(itemId: String) {
        when (val res = equipmentRepository.equipItem(itemId)) {
            is OperationResult.Success -> {
                syncEngineFromRepository()
                _frameTick.value = _frameTick.value + 1L
                refreshEquipmentState(
                    statusMessage = res.message,
                    clearPreview = true,
                    upgradeTargetOverride = res.value.id,
                )
            }
            is OperationResult.Failure -> {
                _uiState.update { it.copy(equipmentStatusMessage = res.reason) }
            }
        }
    }

    fun unequipEquipmentSlot(slot: EquipmentSlot) {
        when (val res = equipmentRepository.unequipSlot(slot)) {
            is OperationResult.Success -> {
                syncEngineFromRepository()
                _frameTick.value = _frameTick.value + 1L
                refreshEquipmentState(statusMessage = res.message, clearPreview = true)
            }
            is OperationResult.Failure -> {
                _uiState.update { it.copy(equipmentStatusMessage = res.reason) }
            }
        }
    }

    fun createAndEquipFreeVariant(
        slot: EquipmentSlot,
        set: EquipmentSet,
        rarity: EquipmentRarity,
        visualVariantId: String,
        level: Int = 1,
    ) {
        when (
            val res = equipmentRepository.grantFreeEquipment(
                slot = slot,
                rarity = rarity,
                set = set,
                visualVariantId = visualVariantId,
                level = level,
                equipImmediately = true,
            )
        ) {
            is OperationResult.Success -> {
                syncEngineFromRepository()
                _frameTick.value = _frameTick.value + 1L
                refreshEquipmentState(
                    statusMessage = res.message,
                    clearPreview = true,
                    upgradeTargetOverride = res.value.id,
                )
            }
            is OperationResult.Failure -> {
                _uiState.update { it.copy(equipmentStatusMessage = res.reason) }
            }
        }
    }

    fun applyFreeSetPreset(set: EquipmentSet, rarity: EquipmentRarity) {
        when (val res = equipmentRepository.equipSetPresetFree(set, rarity)) {
            is OperationResult.Success -> {
                syncEngineFromRepository()
                _frameTick.value = _frameTick.value + 1L
                refreshEquipmentState(statusMessage = res.message, clearPreview = true)
            }
            is OperationResult.Failure -> {
                _uiState.update { it.copy(equipmentStatusMessage = res.reason) }
            }
        }
    }

    fun upgradeEquipmentFree(itemId: String) {
        when (val res = equipmentRepository.upgradeItemFree(itemId)) {
            is OperationResult.Success -> {
                syncEngineFromRepository()
                _frameTick.value = _frameTick.value + 1L
                val curPreview = _uiState.value.previewCandidate
                if (curPreview?.id == res.value.id) {
                    previewEquipmentCandidate(res.value)
                }
                refreshEquipmentState(
                    statusMessage = res.message,
                    clearPreview = false,
                    upgradeTargetOverride = res.value.id,
                )
            }
            is OperationResult.Failure -> {
                _uiState.update { it.copy(equipmentStatusMessage = res.reason) }
            }
        }
    }

    fun setEquipmentLevelFree(itemId: String, level: Int) {
        when (val res = equipmentRepository.setItemLevelFree(itemId, level)) {
            is OperationResult.Success -> {
                syncEngineFromRepository()
                _frameTick.value = _frameTick.value + 1L
                if (_uiState.value.previewCandidate?.id == res.value.id) {
                    previewEquipmentCandidate(res.value)
                }
                refreshEquipmentState(
                    statusMessage = res.message,
                    clearPreview = false,
                    upgradeTargetOverride = res.value.id,
                )
            }
            is OperationResult.Failure -> {
                _uiState.update { it.copy(equipmentStatusMessage = res.reason) }
            }
        }
    }

    fun toggleEquipmentLock(itemId: String) {
        when (val res = equipmentRepository.toggleLock(itemId)) {
            is OperationResult.Success -> {
                val updatedPreview = if (_uiState.value.previewCandidate?.id == itemId) res.value else _uiState.value.previewCandidate
                _uiState.update { it.copy(previewCandidate = updatedPreview) }
                refreshEquipmentState(statusMessage = res.message, clearPreview = false)
            }
            is OperationResult.Failure -> {
                _uiState.update { it.copy(equipmentStatusMessage = res.reason) }
            }
        }
    }

    fun salvageEquipmentItem(itemId: String) {
        when (val res = equipmentRepository.salvageItem(itemId)) {
            is OperationResult.Success -> {
                val nextSelected = _uiState.value.forgeCombineSelectedIds.filterNot { it == itemId }
                _uiState.update { it.copy(forgeCombineSelectedIds = nextSelected) }
                val shouldClearPreview = _uiState.value.previewCandidate?.id == itemId
                refreshEquipmentState(
                    statusMessage = "${res.message} (+${res.value.materialYieldCount} Mats)",
                    clearPreview = shouldClearPreview,
                )
            }
            is OperationResult.Failure -> {
                _uiState.update { it.copy(equipmentStatusMessage = res.reason) }
            }
        }
    }

    fun selectForgeUpgradeTarget(itemId: String?) {
        val target = equipmentRepository.state.inventory.firstOrNull { it.id == itemId }
        _uiState.update {
            it.copy(
                forgeUpgradeTargetId = target?.id,
                forgeUpgradePreview = target?.let { eq -> EquipmentForgeRules.previewUpgrade(eq) },
            )
        }
    }

    fun toggleForgeCombineSelection(itemId: String) {
        val current = _uiState.value.forgeCombineSelectedIds.toMutableList()
        if (itemId in current) {
            current.remove(itemId)
        } else {
            if (current.size >= 3) {
                current.removeAt(0)
            }
            current.add(itemId)
        }
        _uiState.update { it.copy(forgeCombineSelectedIds = current) }
        refreshEquipmentState(clearPreview = false)
    }

    fun clearForgeCombineSelection() {
        _uiState.update { it.copy(forgeCombineSelectedIds = emptyList()) }
        refreshEquipmentState(clearPreview = false)
    }

    fun executeForgeCombine() {
        val ids = _uiState.value.forgeCombineSelectedIds
        when (val res = equipmentRepository.combineItemsFree(ids)) {
            is OperationResult.Success -> {
                _uiState.update { it.copy(forgeCombineSelectedIds = emptyList()) }
                refreshEquipmentState(
                    statusMessage = res.message,
                    clearPreview = false,
                    upgradeTargetOverride = res.value.id,
                )
            }
            is OperationResult.Failure -> {
                _uiState.update { it.copy(equipmentStatusMessage = res.reason) }
            }
        }
    }

    fun selectInventoryCategory(category: InventoryCategory) {
        _uiState.update { it.copy(selectedInventoryCategory = category) }
    }

    fun updateInventoryFilter(filter: InventoryFilter) {
        _uiState.update { it.copy(inventoryFilter = filter) }
        refreshEquipmentState(clearPreview = false)
    }

    fun updateInventorySort(sort: InventorySortOption) {
        _uiState.update { it.copy(inventorySort = sort) }
        refreshEquipmentState(clearPreview = false)
    }

    fun clearEquipmentStatusMessage() {
        _uiState.update { it.copy(equipmentStatusMessage = null) }
    }

    private fun refreshEquipmentState(
        statusMessage: String? = null,
        clearPreview: Boolean = false,
        upgradeTargetOverride: String? = null,
    ) {
        val repoState = equipmentRepository.state
        val eval = equipmentRepository.evaluate()
        val filter = _uiState.value.inventoryFilter
        val sort = _uiState.value.inventorySort
        val queried = equipmentRepository.queryInventory(filter, sort)
        val byId = repoState.inventory.associateBy { it.id }

        val targetId = upgradeTargetOverride
            ?: _uiState.value.forgeUpgradeTargetId?.takeIf { byId.containsKey(it) }
            ?: repoState.equippedBySlot[_uiState.value.selectedEquipmentSlot]?.id
            ?: repoState.inventory.firstOrNull()?.id
        val upgradeTarget = targetId?.let { byId[it] }

        val combineIds = _uiState.value.forgeCombineSelectedIds.filter { byId.containsKey(it) }
        val combineItems = combineIds.mapNotNull { byId[it] }
        val combineValidation = if (combineItems.isNotEmpty()) {
            EquipmentForgeRules.validateAndPreviewCombine(
                selectedItems = combineItems,
                equippedIds = repoState.equippedIdSet,
            )
        } else {
            null
        }

        val currentPreviewCand = if (clearPreview) null else _uiState.value.previewCandidate?.let { byId[it.id] }
        val previewComparison = currentPreviewCand?.let { equipmentRepository.compareCandidate(it) }
        val activeCosmeticPreviewId = _uiState.value.previewCosmeticId
        val effectiveCosmeticId = activeCosmeticPreviewId ?: engine.mechLoadout.cosmeticId
        val activeWeaponPreviewId = _uiState.value.previewWeaponId
        val effectiveWeapon = MechWeaponCatalog.findOrDefault(activeWeaponPreviewId ?: engine.mechLoadout.weaponId)
        val previewRig = if (currentPreviewCand != null && previewComparison != null) {
            engine.mechLoadout.copy(
                equipment = engine.mechLoadout.equipment.withReplacedSlot(currentPreviewCand, currentPreviewCand.slot),
                attributes = previewComparison.candidate,
                cosmeticId = effectiveCosmeticId,
                weaponId = effectiveWeapon.id,
                armAttachment = effectiveWeapon.archetype.legacyAttachment,
            )
        } else {
            engine.mechLoadout.copy(
                cosmeticId = effectiveCosmeticId,
                weaponId = effectiveWeapon.id,
                armAttachment = effectiveWeapon.archetype.legacyAttachment,
            )
        }

        _uiState.update {
            it.copy(
                mechLoadout = engine.mechLoadout,
                previewLoadout = previewRig,
                confirmedCosmeticId = repoState.confirmedCosmeticId,
                previewCosmeticId = activeCosmeticPreviewId,
                confirmedWeaponId = repoState.confirmedWeaponId,
                previewWeaponId = activeWeaponPreviewId,
                previewCandidate = currentPreviewCand,
                previewComparison = previewComparison,
                allEquipment = repoState.inventory,
                filteredEquipment = queried,
                equippedIdsBySlot = repoState.equippedIds,
                equippedBySlot = repoState.equippedBySlot,
                auxiliaryInventory = repoState.auxiliaryItems,
                setBonusStatuses = eval.setStatuses,
                activeSetStatuses = eval.activeSetStatuses,
                forgeUpgradeTargetId = targetId,
                forgeUpgradePreview = upgradeTarget?.let { item -> EquipmentForgeRules.previewUpgrade(item) },
                forgeCombineSelectedIds = combineIds,
                forgeCombineValidation = combineValidation,
                equipmentStatusMessage = statusMessage ?: it.equipmentStatusMessage,
                hasDiscoveredCairn = engine.isDiscoveryComplete,
            )
        }
    }

    // --- Sandbox Gameplay & Legacy Arm/Armor Quick Actions ---

    fun onJoystickChange(dx: Float, dy: Float) {
        engine.setJoystickInput(dx, dy)
    }

    fun onInteractPressed() {
        if (engine.triggerDiscovery()) {
            equipmentRepository.updateWeaponAndProgression(hasDiscoveredCairn = true)
            _uiState.update {
                it.copy(
                    hasDiscoveredCairn = true,
                    isDiscoveryDialogOpen = true,
                )
            }
            engine.setJoystickInput(0f, 0f)
        }
    }

    fun onFirePressed() {
        val fired = engine.fire()
        if (fired) {
            _frameTick.value = _frameTick.value + 1L
        }
        syncHudSnapshot()
    }

    fun onReloadPressed() {
        if (engine.reload()) {
            _frameTick.value = _frameTick.value + 1L
            syncHudSnapshot()
        }
    }

    fun dismissDiscoveryDialog() {
        _uiState.update { it.copy(isDiscoveryDialogOpen = false) }
    }

    fun togglePause() {
        engine.setJoystickInput(0f, 0f)
        _uiState.update {
            it.copy(
                isPaused = !it.isPaused,
                isSettingsOpen = false,
                isLoadoutOpen = false,
                isFullMapOpen = false,
            )
        }
    }

    fun resumeGame() {
        _uiState.update {
            it.copy(
                isPaused = false,
                isSettingsOpen = false,
                isLoadoutOpen = false,
                isFullMapOpen = false,
                isDiscoveryDialogOpen = false,
            )
        }
    }

    fun openSettings() {
        engine.setJoystickInput(0f, 0f)
        _uiState.update { it.copy(isSettingsOpen = true, isLoadoutOpen = false, isFullMapOpen = false) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(isSettingsOpen = false) }
    }

    fun openLoadout() {
        openGarage()
    }

    fun closeLoadout() {
        _uiState.update { it.copy(isLoadoutOpen = false) }
    }

    fun equipArmAttachment(attachment: ArmAttachment) {
        val mapped = MechWeaponCatalog.defaultForLegacyAttachment(attachment)
        engine.equipArmAttachment(attachment)
        equipmentRepository.updateConfirmedWeapon(mapped.id)
        _frameTick.value = _frameTick.value + 1L
        syncHudSnapshot()
        refreshEquipmentState(clearPreview = false)
    }

    fun equipArmorPlating(plating: ArmorPlating) {
        engine.equipArmorPlating(plating)
        equipmentRepository.updateWeaponAndProgression(legacyArmorTier = plating)
        _frameTick.value = _frameTick.value + 1L
        syncHudSnapshot()
        refreshEquipmentState(clearPreview = false)
    }

    fun openFullMap() {
        engine.setJoystickInput(0f, 0f)
        _uiState.update { it.copy(isFullMapOpen = true, isSettingsOpen = false, isLoadoutOpen = false) }
    }

    fun closeFullMap() {
        _uiState.update { it.copy(isFullMapOpen = false) }
    }

    fun resetPlayerToSpawn() {
        engine.resetPlayerToSpawn()
        _frameTick.value = _frameTick.value + 1L
        _uiState.update {
            it.copy(
                sessionStage = GameSessionStage.SANDBOX,
                hasActiveSandboxSession = true,
                isPaused = false,
                isFullMapOpen = false,
                isSettingsOpen = false,
                isLoadoutOpen = false,
                playerX = engine.playerX,
                playerY = engine.playerY,
                facingAngleRad = engine.currentPose.facingAngleRad,
                facing8 = engine.currentPose.facing8,
                locomotion = engine.currentPose.locomotion,
                mechLoadout = engine.mechLoadout,
                currentAmmo = engine.currentAmmo,
                magazineCapacity = engine.magazineCapacity,
                isReloading = engine.isReloading,
                reloadProgress = engine.reloadProgress,
                canInteract = engine.canInteractWithDiscovery,
                dayPhase = engine.dayNight.phase,
            )
        }
    }

    fun updateQualityPreset(preset: QualityPreset) {
        _uiState.update { it.copy(settings = it.settings.copy(qualityPreset = preset)) }
        _frameTick.value = _frameTick.value + 1L
    }

    private fun syncHudSnapshot() {
        _uiState.update {
            it.copy(
                playerX = engine.playerX,
                playerY = engine.playerY,
                facingAngleRad = engine.currentPose.facingAngleRad,
                facing8 = engine.currentPose.facing8,
                locomotion = engine.currentPose.locomotion,
                mechLoadout = engine.mechLoadout,
                previewLoadout = if (it.previewCandidate == null && it.previewCosmeticId == null && it.previewWeaponId == null) {
                    engine.mechLoadout
                } else {
                    it.previewLoadout
                },
                currentAmmo = engine.currentAmmo,
                magazineCapacity = engine.magazineCapacity,
                isReloading = engine.isReloading,
                reloadProgress = engine.reloadProgress,
                canInteract = engine.canInteractWithDiscovery,
                hasDiscoveredCairn = engine.isDiscoveryComplete,
                dayPhase = engine.dayNight.phase,
                fps = currentFps,
                renderStats = lastRenderStats,
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        renderer.release()
    }
}
