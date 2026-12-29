package com.amed.clinic

import com.amed.clinic.domain.billing.StripUnitCalculator
import com.amed.clinic.domain.model.UnitTypes
import org.junit.Assert.assertEquals
import org.junit.Test

class StripUnitCalculatorTest {
    @Test
    fun convertsStripsAndLooseUnitsCorrectly() {
        assertEquals(46, StripUnitCalculator.toTotalUnits(strips = 4, looseUnits = 6, unitsPerStrip = 10))
        assertEquals(15, StripUnitCalculator.toTotalUnits(strips = 1, looseUnits = 0, unitsPerStrip = 15))
    }

    @Test
    fun derivesRoundedIntegerPaisePerUnit() {
        assertEquals(350L, StripUnitCalculator.deriveUnitSellPricePaise(stripSellPricePaise = 3500L, unitsPerStrip = 10))
        assertEquals(233L, StripUnitCalculator.deriveUnitSellPricePaise(stripSellPricePaise = 3500L, unitsPerStrip = 15))
    }

    @Test
    fun formatsHinglishStockStrings() {
        assertEquals("4 patte + 6 goli", StripUnitCalculator.formatStockUnits(46, 10, UnitTypes.TABLET))
        assertEquals("1 patta", StripUnitCalculator.formatStockUnits(10, 10, UnitTypes.TABLET))
        assertEquals("6 goli", StripUnitCalculator.formatStockUnits(6, 10, UnitTypes.TABLET))
        assertEquals("0 goli", StripUnitCalculator.formatStockUnits(0, 10, UnitTypes.TABLET))
        assertEquals("5 bottle", StripUnitCalculator.formatStockUnits(5, 1, UnitTypes.BOTTLE))
        assertEquals("1 patta = 10 goli", StripUnitCalculator.formatStripHint(10, UnitTypes.TABLET))
    }
}
