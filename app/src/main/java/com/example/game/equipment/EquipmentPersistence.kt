package com.example.game.equipment

import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.cosmetic.MechCosmeticCatalog
import com.example.game.weapon.MechWeaponCatalog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Validated persisted equipment, inventory, progression, and optional currency snapshot.
 */
data class PersistedEquipmentState(
    val schemaVersion: Int = 1,
    val inventory: List<EquipmentInstance>,
    val equippedIds: Map<EquipmentSlot, String?>,
    val auxiliaryItems: List<AuxiliaryInventoryItem>,
    val armAttachment: ArmAttachment = ArmAttachment.ROTARY_AUTOCANNON,
    val legacyArmorTier: ArmorPlating = ArmorPlating.STANDARD_CHASSIS,
    val hasDiscoveredCairn: Boolean = false,
    val currencies: Map<String, Int> = emptyMap(),
    val confirmedCosmeticId: String = MechCosmeticCatalog.DEFAULT_ID,
    val confirmedWeaponId: String = MechWeaponCatalog.DEFAULT_ID,
)

/**
 * Local atomic JSON persistence with validation, corruption tolerance, and legacy migration.
 * Zero currency is spent or required during Free Development Mode, while any existing currency
 * balances or progression flags are preserved intact across saves.
 */
class EquipmentPersistence(private val file: File?) {

    fun loadOrNull(): PersistedEquipmentState? {
        val target = file ?: return null
        if (!target.exists() || target.length() == 0L) return null
        return try {
            val raw = target.readText(Charsets.UTF_8)
            decodeAndValidate(raw)
        } catch (_: Exception) {
            null
        }
    }

    fun save(state: PersistedEquipmentState): Boolean {
        val target = file ?: return false
        return try {
            target.parentFile?.mkdirs()
            val encoded = encode(state)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            if (target.exists()) {
                target.delete()
            }
            if (!tmp.renameTo(target)) {
                target.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val FILE_NAME = "rhd_equipment_state_v1.json"

        fun encode(state: PersistedEquipmentState): String {
            val root = JSONObject()
            root.put("schemaVersion", state.schemaVersion)
            root.put("armAttachment", state.armAttachment.name)
            root.put("legacyArmorTier", state.legacyArmorTier.name)
            root.put("hasDiscoveredCairn", state.hasDiscoveredCairn)
            root.put("confirmedCosmeticId", MechCosmeticCatalog.findOrDefault(state.confirmedCosmeticId).id)
            root.put("confirmedWeaponId", MechWeaponCatalog.findOrDefault(state.confirmedWeaponId).id)

            val currObj = JSONObject()
            for ((k, v) in state.currencies) {
                currObj.put(k, v)
            }
            root.put("currencies", currObj)

            val eqObj = JSONObject()
            for (slot in EquipmentSlot.entries) {
                val id = state.equippedIds[slot]
                if (id != null) eqObj.put(slot.name, id)
            }
            root.put("equippedIds", eqObj)

            val invArray = JSONArray()
            for (item in state.inventory) {
                val o = JSONObject()
                o.put("id", item.id)
                o.put("slot", item.slot.name)
                o.put("rarity", item.rarity.name)
                o.put("level", item.clampedLevel)
                o.put("set", item.set.name)
                o.put("visualVariantId", item.visualVariantId)
                o.put("isLocked", item.isLocked)
                o.put("createdAtEpochMs", item.createdAtEpochMs)
                if (item.customName != null) o.put("customName", item.customName)
                invArray.put(o)
            }
            root.put("inventory", invArray)

            val auxArray = JSONArray()
            for (aux in state.auxiliaryItems) {
                val o = JSONObject()
                o.put("id", aux.id)
                o.put("category", aux.category.name)
                o.put("name", aux.name)
                o.put("description", aux.description)
                o.put("rarity", aux.rarity.name)
                o.put("quantity", aux.quantity.coerceAtLeast(0))
                auxArray.put(o)
            }
            root.put("auxiliaryItems", auxArray)

            return root.toString(2)
        }

        fun decodeAndValidate(rawJson: String): PersistedEquipmentState? {
            val root = JSONObject(rawJson)
            val schemaVersion = root.optInt("schemaVersion", 1)

            val armAttachment = parseEnum<ArmAttachment>(root.optString("armAttachment"))
                ?: ArmAttachment.ROTARY_AUTOCANNON
            val legacyArmor = parseEnum<ArmorPlating>(root.optString("legacyArmorTier"))
                ?: ArmorPlating.STANDARD_CHASSIS
            val discovered = root.optBoolean("hasDiscoveredCairn", false)
            val confirmedCosmeticId = MechCosmeticCatalog.findOrDefault(
                root.optString("confirmedCosmeticId").takeIf { it.isNotBlank() },
            ).id
            val confirmedWeaponId = MechWeaponCatalog.findOrDefault(
                root.optString("confirmedWeaponId").takeIf { it.isNotBlank() },
            ).id

            val currencies = mutableMapOf<String, Int>()
            val currObj = root.optJSONObject("currencies")
            if (currObj != null) {
                val keys = currObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    currencies[k] = currObj.optInt(k, 0).coerceAtLeast(0)
                }
            }

            // Parse and validate every inventory instance without dropping valid records
            val parsedInventory = mutableListOf<EquipmentInstance>()
            val seenIds = mutableSetOf<String>()
            val invArray = root.optJSONArray("inventory") ?: JSONArray()
            for (i in 0 until invArray.length()) {
                val o = invArray.optJSONObject(i) ?: continue
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                if (!seenIds.add(id)) continue
                val slot = parseEnum<EquipmentSlot>(o.optString("slot")) ?: continue
                val rarity = parseEnum<EquipmentRarity>(o.optString("rarity")) ?: EquipmentRarity.COMMON
                val set = parseEnum<EquipmentSet>(o.optString("set")) ?: EquipmentSet.VANGUARD
                val rawLevel = o.optInt("level", 1)
                val clampedLevel = rawLevel.coerceIn(1, rarity.maxLevel)
                val rawVariant = o.optString("visualVariantId")
                val validVariant = EquipmentVisualCatalog.findById(rawVariant)
                    ?.takeIf { it.slot == slot }?.id
                    ?: EquipmentVisualCatalog.defaultVariantFor(slot, set).id
                val locked = o.optBoolean("isLocked", false)
                val created = o.optLong("createdAtEpochMs", 1_700_000_000_000L)
                val customName = if (o.has("customName") && !o.isNull("customName")) o.optString("customName") else null

                parsedInventory += EquipmentInstance(
                    id = id,
                    slot = slot,
                    rarity = rarity,
                    level = clampedLevel,
                    set = set,
                    visualVariantId = validVariant,
                    isLocked = locked,
                    createdAtEpochMs = created,
                    customName = customName,
                )
            }

            // Validate equipped references against parsed inventory & matching slot
            val byId = parsedInventory.associateBy { it.id }
            val equippedIds = mutableMapOf<EquipmentSlot, String?>()
            val eqObj = root.optJSONObject("equippedIds")
            val hasExplicitEqObj = eqObj != null
            for (slot in EquipmentSlot.entries) {
                val candidateId = eqObj?.optString(slot.name)?.takeIf { it.isNotBlank() }
                val match = candidateId?.let { byId[it] }?.takeIf { it.slot == slot }
                if (match != null) {
                    equippedIds[slot] = match.id
                } else if (!hasExplicitEqObj) {
                    // Legacy migration: assign matching item from parsed inventory or leave null safely
                    val fallbackSet = when (legacyArmor) {
                        ArmorPlating.STANDARD_CHASSIS -> EquipmentSet.VANGUARD
                        ArmorPlating.REINFORCED_BULWARK -> EquipmentSet.SENTINEL
                        ArmorPlating.JUGGERNAUT_SIEGE -> EquipmentSet.AEGIS
                    }
                    equippedIds[slot] = parsedInventory.firstOrNull { it.slot == slot && it.set == fallbackSet }?.id
                        ?: parsedInventory.firstOrNull { it.slot == slot }?.id
                } else {
                    equippedIds[slot] = null
                }
            }

            // Auxiliary items (never dropped; fallback to defaults only if array missing completely)
            val auxArray = root.optJSONArray("auxiliaryItems")
            val parsedAux = mutableListOf<AuxiliaryInventoryItem>()
            if (auxArray != null) {
                for (i in 0 until auxArray.length()) {
                    val o = auxArray.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val cat = parseEnum<InventoryCategory>(o.optString("category")) ?: continue
                    if (cat == InventoryCategory.EQUIPMENT) continue
                    val name = o.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val desc = o.optString("description", "")
                    val rarity = parseEnum<EquipmentRarity>(o.optString("rarity")) ?: EquipmentRarity.COMMON
                    val qty = o.optInt("quantity", 1).coerceAtLeast(0)
                    parsedAux += AuxiliaryInventoryItem(
                        id = id,
                        category = cat,
                        name = name,
                        description = desc,
                        rarity = rarity,
                        quantity = qty,
                    )
                }
            }

            return PersistedEquipmentState(
                schemaVersion = schemaVersion,
                inventory = parsedInventory,
                equippedIds = equippedIds,
                auxiliaryItems = if (auxArray == null) defaultAuxiliaryInventory() else parsedAux,
                armAttachment = armAttachment,
                legacyArmorTier = legacyArmor,
                hasDiscoveredCairn = discovered,
                currencies = currencies,
                confirmedCosmeticId = confirmedCosmeticId,
                confirmedWeaponId = confirmedWeaponId,
            )
        }

        private inline fun <reified T : Enum<T>> parseEnum(raw: String?): T? {
            if (raw.isNullOrBlank()) return null
            return enumValues<T>().firstOrNull { it.name == raw }
        }

        fun defaultAuxiliaryInventory(): List<AuxiliaryInventoryItem> = listOf(
            AuxiliaryInventoryItem(
                id = "mat_titanium_plate",
                category = InventoryCategory.UPGRADE_MATERIALS,
                name = "Titanium Alloy Plate",
                description = "Reinforced desert-grade structural plating (not required in Free Dev Mode).",
                rarity = EquipmentRarity.UNCOMMON,
                quantity = 48,
            ),
            AuxiliaryInventoryItem(
                id = "mat_servo_coil",
                category = InventoryCategory.UPGRADE_MATERIALS,
                name = "Hydraulic Servo Coil",
                description = "Precision actuator winding for leg and arm joints.",
                rarity = EquipmentRarity.RARE,
                quantity = 24,
            ),
            AuxiliaryInventoryItem(
                id = "mat_optic_prism",
                category = InventoryCategory.UPGRADE_MATERIALS,
                name = "Optic Calibration Prism",
                description = "Multi-spectrum glass for visor sensor pods.",
                rarity = EquipmentRarity.EPIC,
                quantity = 12,
            ),
            AuxiliaryInventoryItem(
                id = "res_salvage_scrap",
                category = InventoryCategory.RESOURCES,
                name = "Basin Salvage Scrap",
                description = "Reclaimed exo-frame alloys recovered across the desert basin.",
                rarity = EquipmentRarity.COMMON,
                quantity = 160,
            ),
            AuxiliaryInventoryItem(
                id = "res_coolant_gel",
                category = InventoryCategory.RESOURCES,
                name = "Refined Coolant Gel",
                description = "Thermal compound for rear power housing stacks.",
                rarity = EquipmentRarity.UNCOMMON,
                quantity = 35,
            ),
            AuxiliaryInventoryItem(
                id = "res_solar_cell",
                category = InventoryCategory.RESOURCES,
                name = "Solar Capacitor Cell",
                description = "High-density charge cell for auxiliary subsystems.",
                rarity = EquipmentRarity.LEGENDARY,
                quantity = 8,
            ),
            AuxiliaryInventoryItem(
                id = "cons_repair_nanogel",
                category = InventoryCategory.CONSUMABLES,
                name = "Field Repair Nanogel",
                description = "Rapid polymer sealant for chassis micro-fractures.",
                rarity = EquipmentRarity.RARE,
                quantity = 6,
            ),
            AuxiliaryInventoryItem(
                id = "cons_gyro_pack",
                category = InventoryCategory.CONSUMABLES,
                name = "Gyro Stabilizer Pack",
                description = "Temporary balance calibration canister for rough dunes.",
                rarity = EquipmentRarity.UNCOMMON,
                quantity = 10,
            ),
            AuxiliaryInventoryItem(
                id = "coll_cairn_gnomon",
                category = InventoryCategory.COLLECTIBLES,
                name = "Sun-Dial Beacon Schematic",
                description = "Surveyor engraving recovered from Waymarker 01.",
                rarity = EquipmentRarity.EPIC,
                quantity = 1,
            ),
            AuxiliaryInventoryItem(
                id = "coll_amp_blueprint",
                category = InventoryCategory.COLLECTIBLES,
                name = "MK-I Industrial Exo Blueprint",
                description = "Archival mechanical rig drafting sheet from M-0101.",
                rarity = EquipmentRarity.MYTHIC,
                quantity = 1,
            ),
        )
    }
}
