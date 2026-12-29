package com.amed.clinic.domain.billing

import com.amed.clinic.domain.model.BatchAllocation

data class FifoBatchSnapshot(
    val id: Long,
    val expiryEpochDay: Long?,
    val qtyRemainingUnits: Int,
    val receivedAt: Long
)

data class FifoAllocationResult(
    val allocations: List<BatchAllocation>,
    val usedExpiredBatch: Boolean,
    val hadZeroStockShortage: Boolean
)

/**
 * Pure Kotlin Silent FIFO allocator.
 * Priority:
 * 1. Earliest-expiry non-expired batches with remaining stock (> 0).
 * 2. Batches with no expiry date set (FIFO by receivedAt).
 * 3. Expired batches (only if still short) - sets `usedExpiredBatch = true` (non-blocking warning).
 * 4. Unbatched shortage remainder - sets `hadZeroStockShortage = true` (billing never blocks).
 */
object FifoAllocator {

    fun allocate(
        batches: List<FifoBatchSnapshot>,
        requestedQtyUnits: Int,
        todayEpochDay: Long
    ): FifoAllocationResult {
        if (requestedQtyUnits <= 0) {
            return FifoAllocationResult(emptyList(), usedExpiredBatch = false, hadZeroStockShortage = false)
        }

        val available = batches.filter { it.qtyRemainingUnits > 0 }

        val validDated = available
            .filter { it.expiryEpochDay != null && it.expiryEpochDay >= todayEpochDay }
            .sortedWith(compareBy<FifoBatchSnapshot> { it.expiryEpochDay }.thenBy { it.receivedAt }.thenBy { it.id })

        val undated = available
            .filter { it.expiryEpochDay == null }
            .sortedWith(compareBy<FifoBatchSnapshot> { it.receivedAt }.thenBy { it.id })

        val expired = available
            .filter { it.expiryEpochDay != null && it.expiryEpochDay < todayEpochDay }
            .sortedWith(compareBy<FifoBatchSnapshot> { it.expiryEpochDay }.thenBy { it.receivedAt }.thenBy { it.id })

        val ordered = validDated + undated + expired
        val allocations = mutableListOf<BatchAllocation>()
        var remaining = requestedQtyUnits
        var usedExpired = false

        for (batch in ordered) {
            if (remaining <= 0) break
            val take = minOf(remaining, batch.qtyRemainingUnits)
            if (take <= 0) continue
            val isExpired = batch.expiryEpochDay != null && batch.expiryEpochDay < todayEpochDay
            if (isExpired) usedExpired = true
            allocations.add(
                BatchAllocation(
                    batchId = batch.id,
                    qtyUnits = take,
                    wasExpired = isExpired,
                    wasUnbatchedShortage = false
                )
            )
            remaining -= take
        }

        var hadShortage = false
        if (remaining > 0) {
            hadShortage = true
            allocations.add(
                BatchAllocation(
                    batchId = null,
                    qtyUnits = remaining,
                    wasExpired = false,
                    wasUnbatchedShortage = true
                )
            )
        }

        return FifoAllocationResult(
            allocations = allocations,
            usedExpiredBatch = usedExpired,
            hadZeroStockShortage = hadShortage
        )
    }

    /**
     * Computes which batch allocations to credit back when returning `returnQtyUnits`.
     * Restores non-shortage real batches in reverse order (LIFO of what was deducted).
     */
    fun planReturnRestore(
        originalAllocations: List<BatchAllocation>,
        returnQtyUnits: Int
    ): List<BatchAllocation> {
        if (returnQtyUnits <= 0) return emptyList()
        var remaining = returnQtyUnits
        val restores = mutableListOf<BatchAllocation>()
        for (alloc in originalAllocations.asReversed()) {
            if (remaining <= 0) break
            val giveBack = minOf(remaining, alloc.qtyUnits)
            if (giveBack > 0) {
                restores.add(alloc.copy(qtyUnits = giveBack))
                remaining -= giveBack
            }
        }
        if (remaining > 0) {
            restores.add(
                BatchAllocation(
                    batchId = null,
                    qtyUnits = remaining,
                    wasUnbatchedShortage = true
                )
            )
        }
        return restores
    }
}
