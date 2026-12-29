package com.amed.clinic

import com.amed.clinic.domain.billing.FifoAllocator
import com.amed.clinic.domain.billing.FifoBatchSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FifoAllocatorTest {
    @Test
    fun deductsEarliestNonExpiredBatchesFirst() {
        val today = 20000L
        val batches = listOf(
            FifoBatchSnapshot(id = 2, expiryEpochDay = today + 180, qtyRemainingUnits = 10, receivedAt = 100L),
            FifoBatchSnapshot(id = 1, expiryEpochDay = today + 30, qtyRemainingUnits = 4, receivedAt = 200L),
            FifoBatchSnapshot(id = 3, expiryEpochDay = today - 10, qtyRemainingUnits = 20, receivedAt = 50L)
        )

        val result = FifoAllocator.allocate(batches, requestedQtyUnits = 7, todayEpochDay = today)

        assertFalse(result.usedExpiredBatch)
        assertFalse(result.hadZeroStockShortage)
        assertEquals(2, result.allocations.size)
        assertEquals(1L, result.allocations[0].batchId)
        assertEquals(4, result.allocations[0].qtyUnits)
        assertEquals(2L, result.allocations[1].batchId)
        assertEquals(3, result.allocations[1].qtyUnits)
    }

    @Test
    fun usesExpiredAndShortageWithoutBlocking() {
        val today = 20000L
        val batches = listOf(
            FifoBatchSnapshot(id = 1, expiryEpochDay = today - 5, qtyRemainingUnits = 3, receivedAt = 100L)
        )

        val result = FifoAllocator.allocate(batches, requestedQtyUnits = 5, todayEpochDay = today)

        assertTrue(result.usedExpiredBatch)
        assertTrue(result.hadZeroStockShortage)
        assertEquals(2, result.allocations.size)
        assertEquals(1L, result.allocations[0].batchId)
        assertTrue(result.allocations[0].wasExpired)
        assertNull(result.allocations[1].batchId)
        assertEquals(2, result.allocations[1].qtyUnits)
        assertTrue(result.allocations[1].wasUnbatchedShortage)
    }

    @Test
    fun restoresReturnQtyInReverseAllocationOrder() {
        val today = 20000L
        val batches = listOf(
            FifoBatchSnapshot(id = 1, expiryEpochDay = today + 10, qtyRemainingUnits = 4, receivedAt = 1L),
            FifoBatchSnapshot(id = 2, expiryEpochDay = today + 40, qtyRemainingUnits = 10, receivedAt = 2L)
        )
        val alloc = FifoAllocator.allocate(batches, requestedQtyUnits = 6, todayEpochDay = today).allocations
        val restore = FifoAllocator.planReturnRestore(alloc, returnQtyUnits = 3)

        assertEquals(2, restore.size)
        assertEquals(2L, restore[0].batchId)
        assertEquals(2, restore[0].qtyUnits)
        assertEquals(1L, restore[1].batchId)
        assertEquals(1, restore[1].qtyUnits)
    }
}
