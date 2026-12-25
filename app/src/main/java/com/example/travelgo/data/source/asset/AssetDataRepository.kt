package com.example.travelgo.data.source.asset

import android.content.Context
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.SemVer
import com.example.travelgo.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.io.File
import java.security.MessageDigest
import kotlin.math.*

internal val REQUIRED_BASELINE_FILES = setOf(
    "manifest.json",
    "stops.json",
    "directions.json",
    "routes.json"
)

internal object BaselineDataParser {
    fun loadFromDirectory(dir: File): BaselineData {
        require(dir.isDirectory) { "Baseline directory does not exist: ${dir.path}" }
        for (name in REQUIRED_BASELINE_FILES) {
            val file = File(dir, name)
            require(file.isFile) { "Missing required baseline file: $name" }
        }
        return parse { name -> File(dir, name).readBytes() }
    }

    fun parse(readFile: (String) -> ByteArray): BaselineData {
        val manifestJson = Json.parseToJsonElement(readFile("manifest.json").decodeToString()).jsonObject
        val files = manifestJson.getValue("files").jsonObject.mapValues { (_, value) ->
            val file = value.jsonObject
            DatasetFile(file.long("sizeBytes"), file.text("sha256"))
        }
        require(files.keys == setOf("stops.json", "directions.json", "routes.json"))
        val datasets = files.mapValues { (name, file) ->
            val bytes = readFile(name)
            val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it.toInt() and 255) }
            require(bytes.size.toLong() == file.sizeBytes && hash == file.sha256) {
                "Invalid baseline checksum: $name"
            }
            Json.parseToJsonElement(bytes.decodeToString()).jsonArray
        }
        val totals = manifestJson.getValue("counts").jsonObject
        val manifest = DatasetManifest(
            manifestJson.text("version"), manifestJson.text("releasedAt"),
            manifestJson.long("sizeBytes"), files,
            DatasetCounts(totals.int("routes"), totals.int("directions"), totals.int("stops"), totals.int("stopVisits")),
            manifestJson["collectedAt"]?.jsonPrimitive?.contentOrNull
        )
        require(SemVer.parseOrNull(manifest.version) != null) { "Invalid baseline semver: ${manifest.version}" }
        require(manifest.sizeBytes == files.values.sumOf { it.sizeBytes })
        val stops = datasets.getValue("stops.json").map {
            val row = it.jsonObject
            Stop(row.int("id"), row.text("name"), row.text("address"),
                LatLng(row.double("lat"), row.double("lng")), row.text("searchKey"))
        }
        val directions = datasets.getValue("directions.json").map {
            val row = it.jsonObject
            val ids = row.getValue("stopIds").jsonArray
            val orders = row.getValue("stationOrders").jsonArray
            val segments = row.getValue("segments").jsonArray
            require(ids.size == orders.size && ids.size == segments.size && ids.isNotEmpty())
            val visits = ids.indices.map { index ->
                val segment = segments[index].jsonObject
                val path = segment.text("pathPoints").trim().let { text ->
                    if (text.isEmpty()) emptyList() else text.split(Regex("\\s+")).map { point ->
                        val coordinates = point.split(",")
                        require(coordinates.size == 2)
                        LatLng(coordinates[1].toDouble(), coordinates[0].toDouble())
                    }
                }
                val source = segment["synthesizedFrom"]?.takeUnless { source -> source is JsonNull }?.jsonObject
                StopVisit(ids[index].jsonPrimitive.int, orders[index].jsonPrimitive.int,
                    ShapeSegment(path, path.zipWithNext().sumOf { (a, b) -> distanceMeters(a, b) }),
                    segment.getValue("synthesized").jsonPrimitive.boolean,
                    source?.let { sourceRow -> SynthesizedFrom(sourceRow.int("direction"), sourceRow.int("stationOrder")) })
            }
            require(visits.first().segment.path.isEmpty())
            require(visits.zipWithNext().all { (a, b) -> a.stationOrder < b.stationOrder })
            RouteDirection(row.text("id"), row.int("routeId"), row.int("direction"), row.text("name"), visits)
        }
        val routes = datasets.getValue("routes.json").map {
            val row = it.jsonObject
            val fare = row.getValue("fare").jsonObject
            val fareStatus = when (fare.text("status")) {
                "normal" -> FareStatus.Normal(fare.int("amountVnd"))
                "fareConflict" -> FareStatus.FareConflict(fare.int("amountVnd"), fare.text("rawText"))
                "fareMissing" -> FareStatus.FareMissing
                else -> error("Unknown fare status")
            }
            val headway = when (val value = row.getValue("headwayMinutes")) {
                JsonNull -> null
                is JsonArray -> {
                    require(value.size == 2)
                    Headway.Minutes(value[0].jsonPrimitive.int, value[1].jsonPrimitive.int)
                }
                else -> Headway.RawText(value.jsonObject.text("rawText"))
            }
            val hours = row.getValue("operatingHours").jsonObject
            val operatingHours = if ("rawText" in hours) OperatingHours.RawText(hours.text("rawText"))
                else OperatingHours.Minutes(hours.int("startMinutes"), hours.int("endMinutes"))
            val group = when (row.text("group")) {
                "regular" -> RouteGroup.REGULAR
                "special" -> RouteGroup.SPECIAL
                else -> error("Unknown route group")
            }
            Route(row.int("id"), row.text("routeNo"), row.text("name"), row.text("type"), group,
                row.text("operator"), fareStatus, headway, operatingHours, row.text("timeOfTrip"),
                row.text("totalTrip"), row.text("timetableIn"), row.text("timetableOut"),
                row.getValue("directionIds").jsonArray.map { id -> id.jsonPrimitive.content })
        }
        require(stops.isNotEmpty() && directions.isNotEmpty() && routes.isNotEmpty())
        val stopIds = stops.map { it.id }.toSet()
        val directionLookup = directions.associateBy { it.id }
        val routeIds = routes.map { it.id }.toSet()
        require(stopIds.size == stops.size && directionLookup.size == directions.size && routeIds.size == routes.size)
        require(directions.all { direction ->
            direction.routeId in routeIds && direction.visits.all { it.stopId in stopIds }
        })
        require(routes.all { route ->
            route.directionIds.toSet() == directions.filter { it.routeId == route.id }.map { it.id }.toSet()
        })
        require(manifest.counts == DatasetCounts(routes.size, directions.size, stops.size, directions.sumOf { it.visits.size }))
        return BaselineData(manifest, stops, directions, routes)
    }
}

class AssetDataRepository(
    private val readAsset: (String) -> ByteArray
) : DataRepository {
    constructor(context: Context) : this({ name ->
        context.applicationContext.assets.open("baseline/$name").use { it.readBytes() }
    })

    private val mutex = Mutex()
    private var cached: BaselineData? = null

    override suspend fun loadBaseline(): BaselineData = mutex.withLock {
        cached ?: withContext(Dispatchers.IO) {
            BaselineDataParser.parse(readAsset).also { cached = it }
        }
    }
}

private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
private fun JsonObject.int(key: String) = getValue(key).jsonPrimitive.int
private fun JsonObject.long(key: String) = getValue(key).jsonPrimitive.long
private fun JsonObject.double(key: String) = getValue(key).jsonPrimitive.double

private fun distanceMeters(a: LatLng, b: LatLng): Double {
    val latitude = Math.toRadians(b.latitude - a.latitude)
    val longitude = Math.toRadians(b.longitude - a.longitude)
    val value = sin(latitude / 2).pow(2) +
        cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(longitude / 2).pow(2)
    return 12_742_000 * asin(sqrt(value.coerceIn(0.0, 1.0)))
}
