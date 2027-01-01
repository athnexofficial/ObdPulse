package com.obdpulse.app.data

import android.content.Context
import com.obdpulse.app.model.IncidentBlackboxRecord
import com.obdpulse.app.model.SavedVehicleMemory
import com.obdpulse.app.model.TripSessionRecord
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleGarageProfile
import java.io.File

/**
 * Atomic file-backed persistence for vehicle memory, driving trip history,
 * VIN-keyed Multi-Vehicle Garage profiles, and Incident Blackbox snapshots.
 */
class VehicleHistoryRepository(private val context: Context) {

    companion object {
        private const val MEMORY_FILE = "vehicle_memory.json"
        private const val TRIPS_FILE = "trip_history.json"
        private const val GARAGE_FILE = "garage_profiles.json"
        private const val BLACKBOX_FILE = "blackbox_records.json"
        private const val CUSTOM_PIDS_FILE = "custom_pids.json"
        private const val SERVICE_REMINDERS_FILE = "service_reminders.json"
        private const val CODING_BACKUPS_FILE = "coding_backups.json"
        private const val SAVED_AUDITS_FILE = "saved_car_audits.json"
        private const val MAX_TRIPS = 50
        private const val MAX_BLACKBOX = 25
        private const val MAX_AUDITS = 30
    }

    private val lock = Any()

    fun loadVehicleMemory(): SavedVehicleMemory {
        synchronized(lock) {
            val file = File(context.filesDir, MEMORY_FILE)
            if (!file.exists()) return SavedVehicleMemory()
            return runCatching {
                HistoryJsonCodec.decodeVehicleMemory(file.readText())
            }.getOrDefault(SavedVehicleMemory())
        }
    }

    fun saveVehicleMemory(memory: SavedVehicleMemory) {
        synchronized(lock) {
            runCatching {
                val json = HistoryJsonCodec.encodeVehicleMemory(memory)
                writeAtomically(File(context.filesDir, MEMORY_FILE), json)
            }
        }
    }

    fun loadTrips(): List<TripSessionRecord> {
        synchronized(lock) {
            val file = File(context.filesDir, TRIPS_FILE)
            if (!file.exists()) return emptyList()
            return runCatching {
                HistoryJsonCodec.decodeTripHistory(file.readText())
                    .sortedByDescending { it.startTimeMillis }
            }.getOrDefault(emptyList())
        }
    }

    fun upsertTrip(trip: TripSessionRecord): List<TripSessionRecord> {
        synchronized(lock) {
            val current = loadTrips().filterNot { it.id == trip.id }
            val updated = (listOf(trip) + current)
                .sortedByDescending { it.startTimeMillis }
                .take(MAX_TRIPS)
            saveTripsInternal(updated)
            return updated
        }
    }

    fun updateTripDetails(tripId: String, newTitle: String, newNotes: String): List<TripSessionRecord> {
        synchronized(lock) {
            val updated = loadTrips().map { trip ->
                if (trip.id == tripId) {
                    trip.copy(
                        title = newTitle.trim().ifBlank { trip.title },
                        notes = newNotes.trim()
                    )
                } else {
                    trip
                }
            }
            saveTripsInternal(updated)
            return updated
        }
    }

    fun deleteTrip(tripId: String): List<TripSessionRecord> {
        synchronized(lock) {
            val updated = loadTrips().filterNot { it.id == tripId }
            saveTripsInternal(updated)
            return updated
        }
    }

    fun clearAllTrips(): List<TripSessionRecord> {
        synchronized(lock) {
            saveTripsInternal(emptyList())
            return emptyList()
        }
    }

    fun clearVehicleMemory() {
        synchronized(lock) {
            runCatching { File(context.filesDir, MEMORY_FILE).delete() }
        }
    }

    // Multi-Vehicle Garage Profiles
    fun loadGarageProfiles(): List<VehicleGarageProfile> {
        synchronized(lock) {
            val file = File(context.filesDir, GARAGE_FILE)
            if (!file.exists()) return emptyList()
            return runCatching {
                HistoryJsonCodec.decodeGarageProfiles(file.readText())
                    .sortedByDescending { it.lastConnectedMillis }
            }.getOrDefault(emptyList())
        }
    }

    fun upsertGarageProfile(profile: VehicleGarageProfile): List<VehicleGarageProfile> {
        synchronized(lock) {
            val current = loadGarageProfiles().filterNot { it.id == profile.id }
            val updated = (listOf(profile) + current)
                .sortedByDescending { it.lastConnectedMillis }
                .take(15)
            saveGarageInternal(updated)
            return updated
        }
    }

    fun deleteGarageProfile(profileId: String): List<VehicleGarageProfile> {
        synchronized(lock) {
            val updated = loadGarageProfiles().filterNot { it.id == profileId }
            saveGarageInternal(updated)
            return updated
        }
    }

    // Incident Blackbox Snapshots
    fun loadBlackboxRecords(): List<IncidentBlackboxRecord> {
        synchronized(lock) {
            val file = File(context.filesDir, BLACKBOX_FILE)
            if (!file.exists()) return emptyList()
            return runCatching {
                HistoryJsonCodec.decodeBlackboxRecords(file.readText())
                    .sortedByDescending { it.timestampMillis }
            }.getOrDefault(emptyList())
        }
    }

    fun addBlackboxRecord(record: IncidentBlackboxRecord): List<IncidentBlackboxRecord> {
        synchronized(lock) {
            val current = loadBlackboxRecords().filterNot { it.id == record.id }
            val updated = (listOf(record) + current)
                .sortedByDescending { it.timestampMillis }
                .take(MAX_BLACKBOX)
            saveBlackboxInternal(updated)
            return updated
        }
    }

    fun deleteBlackboxRecord(recordId: String): List<IncidentBlackboxRecord> {
        synchronized(lock) {
            val updated = loadBlackboxRecords().filterNot { it.id == recordId }
            saveBlackboxInternal(updated)
            return updated
        }
    }

    fun clearBlackboxRecords(): List<IncidentBlackboxRecord> {
        synchronized(lock) {
            saveBlackboxInternal(emptyList())
            return emptyList()
        }
    }

    fun createCsvExportFile(trip: TripSessionRecord, unitSystem: UnitSystem): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = trip.title
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
            .ifBlank { "obd_trip" }
        val outFile = File(exportDir, "${safeName}.csv")
        outFile.writeText(HistoryJsonCodec.exportTripToCsv(trip, unitSystem))
        return outFile
    }

    fun createGpxExportFile(trip: TripSessionRecord): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = trip.title
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
            .ifBlank { "obd_trip" }
        val outFile = File(exportDir, "${safeName}.gpx")
        outFile.writeText(HistoryJsonCodec.exportTripToGpx(trip))
        return outFile
    }

    fun createAuditReportFile(
        report: com.obdpulse.app.model.PrePurchaseAuditReport,
        unitSystem: UnitSystem
    ): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val vinPart = (report.vin ?: "vehicle").replace(Regex("[^A-Za-z0-9_-]"), "_")
        val outFile = File(exportDir, "OBD_Audit_${vinPart}.txt")
        outFile.writeText(HistoryJsonCodec.exportPrePurchaseAuditReport(report, unitSystem))
        return outFile
    }

    fun loadCustomPids(): List<com.obdpulse.app.model.CustomPidDefinition> {
        val file = File(context.filesDir, CUSTOM_PIDS_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            HistoryJsonCodec.decodeCustomPids(file.readText())
        }.getOrDefault(emptyList())
    }

    fun saveCustomPids(pids: List<com.obdpulse.app.model.CustomPidDefinition>) {
        writeAtomically(
            File(context.filesDir, CUSTOM_PIDS_FILE),
            HistoryJsonCodec.encodeCustomPids(pids)
        )
    }

    fun loadServiceReminders(): List<com.obdpulse.app.model.ServiceReminderItem> {
        val file = File(context.filesDir, SERVICE_REMINDERS_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            HistoryJsonCodec.decodeServiceReminders(file.readText())
        }.getOrDefault(emptyList())
    }

    fun saveServiceReminders(items: List<com.obdpulse.app.model.ServiceReminderItem>) {
        writeAtomically(
            File(context.filesDir, SERVICE_REMINDERS_FILE),
            HistoryJsonCodec.encodeServiceReminders(items)
        )
    }

    fun loadCodingBackups(): List<com.obdpulse.app.model.CarCodingBackupRecord> {
        val file = File(context.filesDir, CODING_BACKUPS_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            HistoryJsonCodec.decodeCodingBackups(file.readText())
        }.getOrDefault(emptyList())
    }

    fun saveCodingBackups(backups: List<com.obdpulse.app.model.CarCodingBackupRecord>) {
        writeAtomically(
            File(context.filesDir, CODING_BACKUPS_FILE),
            HistoryJsonCodec.encodeCodingBackups(backups)
        )
    }

    fun loadSavedCarAudits(): List<com.obdpulse.app.model.PrePurchaseAuditReport> {
        val file = File(context.filesDir, SAVED_AUDITS_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            HistoryJsonCodec.decodeSavedCarAudits(file.readText())
                .sortedByDescending { it.timestampMillis }
        }.getOrDefault(emptyList())
    }

    fun saveCarAudit(report: com.obdpulse.app.model.PrePurchaseAuditReport): List<com.obdpulse.app.model.PrePurchaseAuditReport> {
        val entry = if (report.id.isBlank()) {
            report.copy(id = "audit_${System.currentTimeMillis()}")
        } else {
            report
        }
        val merged = (listOf(entry) + loadSavedCarAudits().filterNot { it.id == entry.id })
            .take(MAX_AUDITS)
        writeAtomically(
            File(context.filesDir, SAVED_AUDITS_FILE),
            HistoryJsonCodec.encodeSavedCarAudits(merged)
        )
        return merged
    }

    fun deleteCarAudit(auditId: String): List<com.obdpulse.app.model.PrePurchaseAuditReport> {
        val remaining = loadSavedCarAudits().filterNot { it.id == auditId }
        writeAtomically(
            File(context.filesDir, SAVED_AUDITS_FILE),
            HistoryJsonCodec.encodeSavedCarAudits(remaining)
        )
        return remaining
    }

    private fun saveTripsInternal(trips: List<TripSessionRecord>) {
        runCatching {
            writeAtomically(File(context.filesDir, TRIPS_FILE), HistoryJsonCodec.encodeTripHistory(trips))
        }
    }

    private fun saveGarageInternal(profiles: List<VehicleGarageProfile>) {
        runCatching {
            writeAtomically(File(context.filesDir, GARAGE_FILE), HistoryJsonCodec.encodeGarageProfiles(profiles))
        }
    }

    private fun saveBlackboxInternal(records: List<IncidentBlackboxRecord>) {
        runCatching {
            writeAtomically(File(context.filesDir, BLACKBOX_FILE), HistoryJsonCodec.encodeBlackboxRecords(records))
        }
    }

    private fun writeAtomically(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }
}
