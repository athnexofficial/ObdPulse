package com.obdpulse.app.data

import android.content.Context
import com.obdpulse.app.model.SavedVehicleMemory
import com.obdpulse.app.model.TripSessionRecord
import com.obdpulse.app.model.UnitSystem
import java.io.File

class VehicleHistoryRepository(private val context: Context) {

    companion object {
        private const val MEMORY_FILE = "vehicle_memory.json"
        private const val TRIPS_FILE = "trip_history.json"
        private const val MAX_TRIPS = 50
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

    private fun saveTripsInternal(trips: List<TripSessionRecord>) {
        runCatching {
            val json = HistoryJsonCodec.encodeTripHistory(trips)
            writeAtomically(File(context.filesDir, TRIPS_FILE), json)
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
