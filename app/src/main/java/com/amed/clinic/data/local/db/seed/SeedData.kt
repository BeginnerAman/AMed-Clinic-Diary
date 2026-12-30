package com.amed.clinic.data.local.db.seed

import androidx.room.withTransaction
import com.amed.clinic.core.format.DateFormatters
import com.amed.clinic.core.search.FuzzySearchMatcher
import com.amed.clinic.data.local.db.AMedDatabase
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.ComboKitItemEntity
import com.amed.clinic.data.local.db.entities.MedicineBatchEntity
import com.amed.clinic.data.local.db.entities.MedicineEntity
import com.amed.clinic.data.local.db.entities.PatientEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.local.db.entities.StockLedgerEntity
import com.amed.clinic.data.local.db.entities.UdhaarLedgerEntity
import com.amed.clinic.data.local.db.entities.VisitEntity
import com.amed.clinic.data.local.db.entities.VisitItemEntity
import com.amed.clinic.data.local.prefs.AppPrefs
import com.amed.clinic.domain.billing.StripUnitCalculator
import com.amed.clinic.domain.model.ActorRoles
import com.amed.clinic.domain.model.PaymentModes
import com.amed.clinic.domain.model.StockLedgerReasons
import com.amed.clinic.domain.model.UdhaarEntryTypes
import com.amed.clinic.domain.model.UnitTypes
import com.amed.clinic.domain.model.VisitEntryTypes
import com.amed.clinic.domain.model.VisitItemTypes
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private data class SeedMedicine(
    val name: String,
    val generic: String,
    val unitType: String,
    val unitsPerStrip: Int,
    val stripSellPaise: Long,
    val stripBuyPaise: Long,
    val openingStrips: Int,
    val lowThresholdUnits: Int = 20
)

/**
 * Idempotent starter seeder: 60 common Indian clinic medicines, 4 quick services,
 * 3 combo kits, and 3 clearly marked `is_sample = true` patient/visit demo entries.
 */
class DatabaseSeeder(
    private val db: AMedDatabase,
    private val prefs: AppPrefs
) {
    private val seedMutex = Mutex()

    suspend fun ensureSeeded() {
        seedMutex.withLock {
            if (prefs.isSeedCompleted()) return
            val existingCount = db.medicineDao().countAll()
            if (existingCount > 0) {
                prefs.markSeedCompleted()
                return
            }

            val now = System.currentTimeMillis()
            val today = DateFormatters.todayEpochDay()
            val futureExpiryOneYear = today + 365L

            db.withTransaction {
                val medicineIdByName = mutableMapOf<String, Long>()

                for (med in STARTER_MEDICINES) {
                    val unitSell = StripUnitCalculator.deriveUnitSellPricePaise(
                        med.stripSellPaise,
                        med.unitsPerStrip
                    )
                    val medId = db.medicineDao().insertMedicine(
                        MedicineEntity(
                            name = med.name,
                            nameNormalized = FuzzySearchMatcher.normalize(med.name + " " + med.generic),
                            genericName = med.generic,
                            unitType = med.unitType,
                            unitsPerStrip = med.unitsPerStrip,
                            stripSellPricePaise = med.stripSellPaise,
                            unitSellPricePaise = unitSell,
                            stripBuyPricePaise = med.stripBuyPaise,
                            lowStockThresholdUnits = med.lowThresholdUnits,
                            isSample = false,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    medicineIdByName[med.name] = medId

                    // Starter catalog ships with 0 stock so clinics never start with fake inventory numbers.
                    val openingUnits = 0
                    if (openingUnits > 0) {
                        val batchId = db.medicineDao().insertBatch(
                            MedicineBatchEntity(
                                medicineId = medId,
                                batchNumber = "OPENING",
                                expiryDate = futureExpiryOneYear,
                                qtyInitialUnits = openingUnits,
                                qtyRemainingUnits = openingUnits,
                                buyPricePerStripPaise = med.stripBuyPaise,
                                receivedAt = now,
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                        db.stockLedgerDao().insert(
                            StockLedgerEntity(
                                medicineId = medId,
                                batchId = batchId,
                                deltaUnits = openingUnits,
                                balanceAfterUnits = openingUnits,
                                reason = StockLedgerReasons.OPENING,
                                note = "Starter clinic stock",
                                entryTimestamp = now,
                                actorRole = ActorRoles.OWNER
                            )
                        )
                    }
                }

                // 4 non-medicine quick services
                val feesId = db.quickServiceDao().insert(
                    QuickServiceEntity(name = "Doctor Fees", defaultAmountPaise = 5000L, sortOrder = 1, createdAt = now, updatedAt = now)
                )
                db.quickServiceDao().insertAll(
                    listOf(
                        QuickServiceEntity(name = "Injection", defaultAmountPaise = 3000L, sortOrder = 2, createdAt = now, updatedAt = now),
                        QuickServiceEntity(name = "Dressing", defaultAmountPaise = 5000L, sortOrder = 3, createdAt = now, updatedAt = now),
                        QuickServiceEntity(name = "Drip / IV", defaultAmountPaise = 15000L, sortOrder = 4, createdAt = now, updatedAt = now)
                    )
                )

                // 3 default combo kits
                val bukharKitId = db.comboKitDao().insertKit(
                    ComboKitEntity(
                        name = "Fever Kit",
                        nameNormalized = FuzzySearchMatcher.normalize("Fever Kit Bukhar"),
                        defaultFeePaise = 10000L,
                        sortOrder = 1,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                db.comboKitDao().insertItems(
                    listOfNotNull(
                        medicineIdByName["Dolo 650"]?.let { ComboKitItemEntity(kitId = bukharKitId, medicineId = it, defaultQtyUnits = 6, dosageNote = "1-1-1") },
                        medicineIdByName["Pan 40"]?.let { ComboKitItemEntity(kitId = bukharKitId, medicineId = it, defaultQtyUnits = 4, dosageNote = "1-0-0 (Before food)") },
                        ComboKitItemEntity(kitId = bukharKitId, serviceId = feesId, defaultQtyUnits = 1)
                    )
                )

                val khansiKitId = db.comboKitDao().insertKit(
                    ComboKitEntity(
                        name = "Cold & Cough Kit",
                        nameNormalized = FuzzySearchMatcher.normalize("Cold Cough Khansi Sardi Kit"),
                        defaultFeePaise = 12000L,
                        sortOrder = 2,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                db.comboKitDao().insertItems(
                    listOfNotNull(
                        medicineIdByName["Cheston Cold"]?.let { ComboKitItemEntity(kitId = khansiKitId, medicineId = it, defaultQtyUnits = 6, dosageNote = "1-0-1") },
                        medicineIdByName["Cetirizine 10"]?.let { ComboKitItemEntity(kitId = khansiKitId, medicineId = it, defaultQtyUnits = 4, dosageNote = "0-0-1") },
                        medicineIdByName["Ascoril LS Syrup"]?.let { ComboKitItemEntity(kitId = khansiKitId, medicineId = it, defaultQtyUnits = 1, dosageNote = "5ml (3 times/day)") }
                    )
                )

                val petKitId = db.comboKitDao().insertKit(
                    ComboKitEntity(
                        name = "Acidity & Pain Kit",
                        nameNormalized = FuzzySearchMatcher.normalize("Acidity Gas Pain Loose Motion Kit"),
                        defaultFeePaise = 10000L,
                        sortOrder = 3,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                db.comboKitDao().insertItems(
                    listOfNotNull(
                        medicineIdByName["Meftal-Spas"]?.let { ComboKitItemEntity(kitId = petKitId, medicineId = it, defaultQtyUnits = 4, dosageNote = "SOS (For pain)") },
                        medicineIdByName["Pantocid-D"]?.let { ComboKitItemEntity(kitId = petKitId, medicineId = it, defaultQtyUnits = 4, dosageNote = "1-0-0") },
                        medicineIdByName["ORS Electral"]?.let { ComboKitItemEntity(kitId = petKitId, medicineId = it, defaultQtyUnits = 2, dosageNote = "Mix in 1L water") }
                    )
                )

                // 3 sample demo entries (safe 1-tap removal via is_sample = 1)
                val p1 = db.patientDao().insert(
                    PatientEntity(
                        name = "Ramesh Kumar",
                        nameNormalized = FuzzySearchMatcher.normalize("Ramesh Kumar"),
                        phone = "9000000001",
                        guardianName = "S/o Ramprasad",
                        villageArea = "Rampur",
                        age = 38,
                        gender = "Male",
                        notes = "Sample patient",
                        isSample = true,
                        createdAt = now - 3600_000L,
                        updatedAt = now - 3600_000L
                    )
                )
                val p2 = db.patientDao().insert(
                    PatientEntity(
                        name = "Ramesh Kumar",
                        nameNormalized = FuzzySearchMatcher.normalize("Ramesh Kumar"),
                        phone = "9000000002",
                        guardianName = "S/o Mahesh",
                        villageArea = "Shivnagar",
                        age = 24,
                        gender = "Male",
                        notes = "Sample duplicate-name example",
                        isSample = true,
                        createdAt = now - 2400_000L,
                        updatedAt = now - 2400_000L
                    )
                )
                val p3 = db.patientDao().insert(
                    PatientEntity(
                        name = "Sunita Devi",
                        nameNormalized = FuzzySearchMatcher.normalize("Sunita Devi"),
                        phone = "9000000001", // Shared family phone example
                        guardianName = "W/o Ramesh Kumar",
                        villageArea = "Rampur",
                        age = 32,
                        gender = "Female",
                        notes = "Sample shared-phone example",
                        isSample = true,
                        createdAt = now - 1200_000L,
                        updatedAt = now - 1200_000L
                    )
                )

                val v1 = db.visitDao().insertVisit(
                    VisitEntity(
                        patientId = p1,
                        visitDate = today,
                        visitTimestamp = now - 3600_000L,
                        complaintNote = "Fever Kit (Sample)",
                        totalAmountPaise = 10000L,
                        netAmountPaise = 10000L,
                        paidCashPaise = 10000L,
                        paymentSummaryMode = PaymentModes.CASH,
                        entryType = VisitEntryTypes.VISIT,
                        isSample = true,
                        createdAt = now - 3600_000L,
                        updatedAt = now - 3600_000L
                    )
                )
                db.visitDao().insertItems(
                    listOf(
                        VisitItemEntity(
                            visitId = v1,
                            itemType = VisitItemTypes.SERVICE,
                            serviceId = feesId,
                            itemNameSnapshot = "Doctor Fees",
                            qtyUnits = 1,
                            unitLabelSnapshot = "visit",
                            unitPricePaise = 10000L,
                            lineTotalPaise = 10000L
                        )
                    )
                )

                val v2 = db.visitDao().insertVisit(
                    VisitEntity(
                        patientId = p2,
                        visitDate = today,
                        visitTimestamp = now - 2400_000L,
                        complaintNote = "Cold & Cough (Sample)",
                        totalAmountPaise = 15000L,
                        netAmountPaise = 15000L,
                        paidUpiPaise = 15000L,
                        paymentSummaryMode = PaymentModes.UPI,
                        entryType = VisitEntryTypes.VISIT,
                        isSample = true,
                        createdAt = now - 2400_000L,
                        updatedAt = now - 2400_000L
                    )
                )
                db.visitDao().insertItems(
                    listOf(
                        VisitItemEntity(
                            visitId = v2,
                            itemType = VisitItemTypes.SERVICE,
                            serviceId = feesId,
                            itemNameSnapshot = "Cold & Cough Kit",
                            qtyUnits = 1,
                            unitLabelSnapshot = "kit",
                            unitPricePaise = 15000L,
                            lineTotalPaise = 15000L
                        )
                    )
                )

                val v3 = db.visitDao().insertVisit(
                    VisitEntity(
                        patientId = p3,
                        visitDate = today,
                        visitTimestamp = now - 1200_000L,
                        complaintNote = "Acidity (Sample Due)",
                        totalAmountPaise = 12000L,
                        netAmountPaise = 12000L,
                        udhaarPaise = 12000L,
                        paymentSummaryMode = PaymentModes.UDHAAR,
                        entryType = VisitEntryTypes.VISIT,
                        isSample = true,
                        createdAt = now - 1200_000L,
                        updatedAt = now - 1200_000L
                    )
                )
                db.visitDao().insertItems(
                    listOf(
                        VisitItemEntity(
                            visitId = v3,
                            itemType = VisitItemTypes.SERVICE,
                            serviceId = feesId,
                            itemNameSnapshot = "Acidity & Pain Kit",
                            qtyUnits = 1,
                            unitLabelSnapshot = "kit",
                            unitPricePaise = 12000L,
                            lineTotalPaise = 12000L
                        )
                    )
                )
                db.udhaarLedgerDao().insert(
                    UdhaarLedgerEntity(
                        patientId = p3,
                        visitId = v3,
                        deltaPaise = 12000L,
                        balanceAfterPaise = 12000L,
                        entryType = UdhaarEntryTypes.BILL_DUE,
                        paymentMode = PaymentModes.UDHAAR,
                        entryDate = today,
                        note = "Sample due entry",
                        isSample = true,
                        entryTimestamp = now - 1200_000L,
                        actorRole = ActorRoles.OWNER
                    )
                )
            }

            prefs.markSeedCompleted()
        }
    }

    companion object {
        // 60 common medicines used daily in local Indian clinics.
        private val STARTER_MEDICINES = listOf(
            // Fever & Pain
            SeedMedicine("Dolo 650", "Paracetamol 650mg", UnitTypes.TABLET, 15, 3500L, 2200L, 10),
            SeedMedicine("Crocin 500", "Paracetamol 500mg", UnitTypes.TABLET, 15, 2500L, 1600L, 6),
            SeedMedicine("Calpol Syrup", "Paracetamol 250mg/5ml", UnitTypes.BOTTLE, 1, 4500L, 3200L, 8, 3),
            SeedMedicine("Combiflam", "Ibuprofen + Paracetamol", UnitTypes.TABLET, 20, 4500L, 3000L, 6),
            SeedMedicine("Zerodol-SP", "Aceclofenac + Paracetamol + Serratiopeptidase", UnitTypes.TABLET, 10, 12000L, 8000L, 6),
            SeedMedicine("Zerodol-P", "Aceclofenac + Paracetamol", UnitTypes.TABLET, 10, 6500L, 4200L, 6),
            SeedMedicine("Voveran SR 100", "Diclofenac 100mg", UnitTypes.TABLET, 10, 9000L, 6000L, 4),
            SeedMedicine("Meftal-Spas", "Mefenamic Acid + Dicyclomine", UnitTypes.TABLET, 10, 5500L, 3500L, 6),
            SeedMedicine("Saridon", "Propyphenazone + Paracetamol", UnitTypes.TABLET, 10, 4500L, 3000L, 5),
            SeedMedicine("Sumo L", "Nimesulide + Paracetamol", UnitTypes.TABLET, 15, 7500L, 4800L, 5),

            // Gastro & Acidity
            SeedMedicine("Pan 40", "Pantoprazole 40mg", UnitTypes.TABLET, 15, 16500L, 10500L, 6),
            SeedMedicine("Pantocid-D", "Pantoprazole + Domperidone", UnitTypes.CAPSULE, 15, 21000L, 13000L, 6),
            SeedMedicine("Rantac 150", "Ranitidine 150mg", UnitTypes.TABLET, 30, 5500L, 3500L, 4),
            SeedMedicine("Omez 20", "Omeprazole 20mg", UnitTypes.CAPSULE, 20, 6500L, 4200L, 6),
            SeedMedicine("Domstal 10", "Domperidone 10mg", UnitTypes.TABLET, 10, 4000L, 2600L, 5),
            SeedMedicine("Ondem 4", "Ondansetron 4mg", UnitTypes.TABLET, 10, 6000L, 3800L, 5),
            SeedMedicine("Avomine", "Promethazine 25mg", UnitTypes.TABLET, 10, 5000L, 3200L, 4),
            SeedMedicine("Digene", "Antacid", UnitTypes.TABLET, 15, 2500L, 1600L, 5),
            SeedMedicine("Gelusil Syrup", "Antacid Liquid", UnitTypes.BOTTLE, 1, 12000L, 8800L, 5, 2),
            SeedMedicine("ORS Electral", "Oral Rehydration Salts", UnitTypes.SACHET, 1, 2500L, 1700L, 20, 6),
            SeedMedicine("Sporlac", "Probiotic Lactic Acid", UnitTypes.TABLET, 20, 8000L, 5500L, 4),
            SeedMedicine("Econorm", "Saccharomyces boulardii", UnitTypes.SACHET, 1, 6000L, 4200L, 10, 4),

            // Antibiotics & Anti-infectives
            SeedMedicine("Azee 500", "Azithromycin 500mg", UnitTypes.TABLET, 5, 12500L, 8200L, 8, 10),
            SeedMedicine("Augmentin 625", "Amoxycillin + Clavulanic Acid", UnitTypes.TABLET, 10, 22500L, 15000L, 5),
            SeedMedicine("Taxim-O 200", "Cefixime 200mg", UnitTypes.TABLET, 10, 12000L, 7800L, 6),
            SeedMedicine("Mox 500", "Amoxycillin 500mg", UnitTypes.CAPSULE, 10, 8000L, 5200L, 6),
            SeedMedicine("Ciplox 500", "Ciprofloxacin 500mg", UnitTypes.TABLET, 10, 5500L, 3600L, 6),
            SeedMedicine("Norflox-TZ", "Norfloxacin + Tinidazole", UnitTypes.TABLET, 10, 9500L, 6200L, 6),
            SeedMedicine("O2", "Ofloxacin + Ornidazole", UnitTypes.TABLET, 10, 15000L, 9500L, 5),
            SeedMedicine("Metrogyl 400", "Metronidazole 400mg", UnitTypes.TABLET, 15, 3500L, 2200L, 6),
            SeedMedicine("Albendazole 400", "Albendazole 400mg", UnitTypes.TABLET, 1, 1500L, 900L, 20, 5),

            // Cold, Cough & Allergy
            SeedMedicine("Cetirizine 10", "Cetirizine 10mg", UnitTypes.TABLET, 10, 2200L, 1300L, 10),
            SeedMedicine("Levocet 5", "Levocetirizine 5mg", UnitTypes.TABLET, 10, 3500L, 2100L, 8),
            SeedMedicine("Allegra 120", "Fexofenadine 120mg", UnitTypes.TABLET, 10, 21000L, 14500L, 3),
            SeedMedicine("Montair-LC", "Montelukast + Levocetirizine", UnitTypes.TABLET, 10, 19500L, 12500L, 4),
            SeedMedicine("Sinarest New", "PCM + Phenylephrine + CPM", UnitTypes.TABLET, 10, 6500L, 4000L, 8),
            SeedMedicine("Cheston Cold", "Cetirizine + PCM + PE", UnitTypes.TABLET, 10, 5500L, 3400L, 8),
            SeedMedicine("Avil 25", "Pheniramine 25mg", UnitTypes.TABLET, 15, 2000L, 1200L, 5),
            SeedMedicine("Ascoril LS Syrup", "Ambroxol + Levosalbutamol", UnitTypes.BOTTLE, 1, 13500L, 9500L, 6, 2),
            SeedMedicine("Grilinctus Syrup", "Cough Suppressant", UnitTypes.BOTTLE, 1, 14000L, 9800L, 5, 2),
            SeedMedicine("Benadryl Syrup", "Diphenhydramine", UnitTypes.BOTTLE, 1, 13000L, 9200L, 5, 2),

            // Vitamins & Supplements
            SeedMedicine("Becosules", "B-Complex + Vitamin C", UnitTypes.CAPSULE, 20, 5500L, 3600L, 6),
            SeedMedicine("Neurobion Forte", "Vitamin B1 + B6 + B12", UnitTypes.TABLET, 30, 4500L, 3000L, 5),
            SeedMedicine("Shelcal 500", "Calcium + Vitamin D3", UnitTypes.TABLET, 15, 13500L, 9200L, 4),
            SeedMedicine("Limcee 500", "Vitamin C 500mg", UnitTypes.TABLET, 15, 3000L, 1800L, 6),
            SeedMedicine("Evion 400", "Vitamin E 400mg", UnitTypes.CAPSULE, 10, 4200L, 2800L, 5),
            SeedMedicine("Folvite 5", "Folic Acid 5mg", UnitTypes.TABLET, 45, 7500L, 5000L, 3),
            SeedMedicine("Orofer XT", "Iron + Folic Acid", UnitTypes.TABLET, 10, 17500L, 12000L, 3),
            SeedMedicine("Liv-52", "Liver Tonic", UnitTypes.BOTTLE, 1, 16500L, 12000L, 4, 2),

            // Chronic Common
            SeedMedicine("Telma 40", "Telmisartan 40mg", UnitTypes.TABLET, 15, 18500L, 13000L, 2),
            SeedMedicine("Amlong 5", "Amlodipine 5mg", UnitTypes.TABLET, 15, 4500L, 2800L, 3),
            SeedMedicine("Glycomet 500", "Metformin 500mg", UnitTypes.TABLET, 20, 4800L, 3100L, 3),
            SeedMedicine("Ecosprin 75", "Aspirin 75mg", UnitTypes.TABLET, 14, 1500L, 900L, 4),

            // Topicals & Drops
            SeedMedicine("Betadine Ointment", "Povidone Iodine 20g", UnitTypes.TUBE, 1, 9500L, 6800L, 6, 2),
            SeedMedicine("Soframycin", "Framycetin Cream 30g", UnitTypes.TUBE, 1, 6500L, 4600L, 6, 2),
            SeedMedicine("Candid-B", "Clotrimazole + Beclomethasone", UnitTypes.TUBE, 1, 14000L, 9800L, 5, 2),
            SeedMedicine("Volini Gel", "Diclofenac Pain Gel 30g", UnitTypes.TUBE, 1, 11500L, 8200L, 5, 2),
            SeedMedicine("Moxicip Eye Drop", "Moxifloxacin 0.5%", UnitTypes.DROP, 1, 15500L, 11000L, 4, 2),

            // Injections
            SeedMedicine("Inj. Diclofenac", "Diclofenac 75mg/3ml", UnitTypes.INJECTION, 1, 2000L, 1000L, 25, 8),
            SeedMedicine("Inj. Pantoprazole", "Pantoprazole 40mg IV", UnitTypes.INJECTION, 1, 5500L, 3200L, 15, 5),
            SeedMedicine("Inj. Ondansetron", "Ondansetron 2mg/ml", UnitTypes.INJECTION, 1, 2500L, 1300L, 20, 6),
            SeedMedicine("Inj. TT", "Tetanus Toxoid 0.5ml", UnitTypes.INJECTION, 1, 2500L, 1400L, 15, 5)
        )
    }
}
