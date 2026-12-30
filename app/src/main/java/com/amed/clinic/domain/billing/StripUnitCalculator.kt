package com.amed.clinic.domain.billing

import com.amed.clinic.domain.model.UnitTypes
import kotlin.math.abs

/**
 * Pure Kotlin helper for strip-to-unit conversions (e.g. 1 patta = 10 goli).
 * All prices use integer `Long` paise - never Float/Double.
 */
object StripUnitCalculator {

    fun toTotalUnits(strips: Int, looseUnits: Int, unitsPerStrip: Int): Int {
        val safePerStrip = unitsPerStrip.coerceAtLeast(1).toLong()
        val safeStrips = strips.coerceAtLeast(0).toLong()
        val safeLoose = looseUnits.coerceAtLeast(0).toLong()
        return (safeStrips * safePerStrip + safeLoose).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /**
     * Rounds strip selling price up/nearest to exact integer paise per single unit.
     */
    fun deriveUnitSellPricePaise(stripSellPricePaise: Long, unitsPerStrip: Int): Long {
        val safePerStrip = unitsPerStrip.coerceAtLeast(1).toLong()
        if (stripSellPricePaise <= 0L) return 0L
        return (stripSellPricePaise + (safePerStrip / 2L)) / safePerStrip
    }

    fun calculateLineTotalPaise(unitPricePaise: Long, qtyUnits: Int): Long {
        if (qtyUnits <= 0 || unitPricePaise <= 0L) return 0L
        return Math.multiplyExact(unitPricePaise, qtyUnits.toLong())
    }

    /**
     * Formats exact stock quantity in Hinglish, e.g. `4 patte + 6 goli`, `1 patta`, `6 goli`,
     * or `-2 goli (baaki adjust)` if oversold.
     */
    fun formatStockUnits(totalUnits: Int, unitsPerStrip: Int, unitType: String): String {
        val safePerStrip = unitsPerStrip.coerceAtLeast(1)
        val unitLabel = UnitTypes.singularLabel(unitType)
        if (totalUnits == 0) return "0 $unitLabel"

        val prefix = if (totalUnits < 0) "-" else ""
        val absUnits = abs(totalUnits)

        if (safePerStrip <= 1) {
            return "$prefix$absUnits $unitLabel"
        }

        val packs = absUnits / safePerStrip
        val loose = absUnits % safePerStrip
        val packWord = if (packs == 1) {
            UnitTypes.packLabel(unitType, safePerStrip)
        } else {
            UnitTypes.pluralPackLabel(unitType, safePerStrip)
        }

        return when {
            packs > 0 && loose > 0 -> "$prefix$packs $packWord + $loose $unitLabel"
            packs > 0 -> "$prefix$packs $packWord"
            else -> "$prefix$loose $unitLabel"
        }
    }

    fun formatStripHint(unitsPerStrip: Int, unitType: String): String {
        val safePerStrip = unitsPerStrip.coerceAtLeast(1)
        if (safePerStrip <= 1) return "1 ${UnitTypes.singularLabel(unitType)}"
        return "1 ${UnitTypes.packLabel(unitType, safePerStrip)} = $safePerStrip ${UnitTypes.singularLabel(unitType)}"
    }
}
