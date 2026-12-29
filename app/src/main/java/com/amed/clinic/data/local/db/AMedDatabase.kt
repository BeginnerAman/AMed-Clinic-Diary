package com.amed.clinic.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.amed.clinic.data.local.db.dao.AuditLogDao
import com.amed.clinic.data.local.db.dao.ClinicExpenseDao
import com.amed.clinic.data.local.db.dao.ComboKitDao
import com.amed.clinic.data.local.db.dao.DraftDao
import com.amed.clinic.data.local.db.dao.MedicineDao
import com.amed.clinic.data.local.db.dao.PatientDao
import com.amed.clinic.data.local.db.dao.QuickServiceDao
import com.amed.clinic.data.local.db.dao.StockLedgerDao
import com.amed.clinic.data.local.db.dao.UdhaarLedgerDao
import com.amed.clinic.data.local.db.dao.VisitDao
import com.amed.clinic.data.local.db.dao.WholesalerDao
import com.amed.clinic.data.local.db.dao.WholesalerLedgerDao
import com.amed.clinic.data.local.db.entities.AuditLogEntity
import com.amed.clinic.data.local.db.entities.ClinicExpenseEntity
import com.amed.clinic.data.local.db.entities.ComboKitEntity
import com.amed.clinic.data.local.db.entities.ComboKitItemEntity
import com.amed.clinic.data.local.db.entities.DraftEntryEntity
import com.amed.clinic.data.local.db.entities.MedicineBatchEntity
import com.amed.clinic.data.local.db.entities.MedicineEntity
import com.amed.clinic.data.local.db.entities.PatientEntity
import com.amed.clinic.data.local.db.entities.QuickServiceEntity
import com.amed.clinic.data.local.db.entities.StockLedgerEntity
import com.amed.clinic.data.local.db.entities.UdhaarLedgerEntity
import com.amed.clinic.data.local.db.entities.VisitEntity
import com.amed.clinic.data.local.db.entities.VisitItemEntity
import com.amed.clinic.data.local.db.entities.WholesalerEntity
import com.amed.clinic.data.local.db.entities.WholesalerLedgerEntity

@Database(
    entities = [
        PatientEntity::class,
        MedicineEntity::class,
        MedicineBatchEntity::class,
        QuickServiceEntity::class,
        ComboKitEntity::class,
        ComboKitItemEntity::class,
        VisitEntity::class,
        VisitItemEntity::class,
        StockLedgerEntity::class,
        UdhaarLedgerEntity::class,
        WholesalerEntity::class,
        WholesalerLedgerEntity::class,
        ClinicExpenseEntity::class,
        AuditLogEntity::class,
        DraftEntryEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AMedDatabase : RoomDatabase() {
    abstract fun patientDao(): PatientDao
    abstract fun medicineDao(): MedicineDao
    abstract fun quickServiceDao(): QuickServiceDao
    abstract fun comboKitDao(): ComboKitDao
    abstract fun visitDao(): VisitDao
    abstract fun stockLedgerDao(): StockLedgerDao
    abstract fun udhaarLedgerDao(): UdhaarLedgerDao
    abstract fun wholesalerDao(): WholesalerDao
    abstract fun wholesalerLedgerDao(): WholesalerLedgerDao
    abstract fun clinicExpenseDao(): ClinicExpenseDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun draftDao(): DraftDao

    companion object {
        const val DB_NAME = "amed_clinic.db"

        fun build(context: Context): AMedDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AMedDatabase::class.java,
                DB_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        db.execSQL("PRAGMA foreign_keys = ON")
                    }
                })
                // Never use fallbackToDestructiveMigration() in production.
                .build()
        }
    }
}
