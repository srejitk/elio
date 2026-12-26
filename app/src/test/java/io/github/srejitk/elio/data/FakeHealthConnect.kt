package io.github.srejitk.elio.data

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.ChangesTokenRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.response.ChangesResponse
import androidx.health.connect.client.response.ReadRecordsResponse
import java.lang.reflect.Proxy
import java.time.Duration
import java.time.Instant
import kotlin.reflect.KClass

/**
 * Health Connect as the phone's behaves when permissions are missing: a read, an aggregate, a changes token or a
 * changes call that touches one type the user refused throws [SecurityException]. Holds [records]; [granted] can change.
 */
class FakeHealthConnect(var granted: Set<String>) {
    var records: List<Record> = emptyList()

    /** The span each read of a type asked for. */
    val reads = mutableListOf<Pair<KClass<*>, Pair<Instant, Instant>>>()

    /** Throws for a read that starts more than 30 days back while the history permission is missing. */
    var strictHistory = false
    private val tokens = mutableMapOf<String, Set<KClass<out Record>>>()

    private fun need(types: Collection<KClass<out Record>>) = types.forEach {
        val p = HealthPermission.getReadPermission(it)
        if (p !in granted) throw SecurityException("$p not granted")
    }

    private fun timeOf(r: Record): Instant = when (r) {
        is SleepSessionRecord -> r.startTime
        is ExerciseSessionRecord -> r.startTime
        is HeartRateRecord -> r.startTime
        is StepsRecord -> r.startTime
        is HeartRateVariabilityRmssdRecord -> r.time
        is RestingHeartRateRecord -> r.time
        is WeightRecord -> r.time
        else -> Instant.EPOCH
    }

    private fun read(q: ReadRecordsRequest<*>): Any {
        need(listOf(q.recordType))
        val from = q.timeRangeFilter.startTime!!
        val to = q.timeRangeFilter.endTime!!
        reads += q.recordType to (from to to)
        if (strictHistory && HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY !in granted &&
            from.isBefore(Instant.now().minus(Duration.ofDays(30)))) throw SecurityException("history not granted")
        val hit = records.filter { q.recordType.isInstance(it) && !timeOf(it).isBefore(from) && timeOf(it).isBefore(to) }
            .filter { q.dataOriginFilter.isEmpty() || it.metadata.dataOrigin in q.dataOriginFilter }
        return ReadRecordsResponse::class.java.constructors.first { it.parameterCount == 2 }.newInstance(hit, null)
    }

    private val permissions = object : PermissionController {
        override suspend fun getGrantedPermissions(): Set<String> = granted
        override suspend fun revokeAllPermissions() { granted = emptySet() }
    }

    // a proxy, because the interface has many calls Elio never makes
    val client: HealthConnectClient = Proxy.newProxyInstance(
        HealthConnectClient::class.java.classLoader, arrayOf(HealthConnectClient::class.java),
    ) { _, m, args ->
        when (m.name) {
            "getPermissionController" -> permissions
            "readRecords" -> read(args[0] as ReadRecordsRequest<*>)
            "aggregate" -> {
                need(listOf(StepsRecord::class))
                AggregationResult::class.java.constructors.first { it.parameterCount == 3 }
                    .newInstance(emptyMap<String, Long>(), emptyMap<String, Double>(), emptySet<Any>())
            }
            "aggregateGroupByPeriod" -> { need(listOf(StepsRecord::class)); emptyList<Any>() }
            "getChangesToken" -> {
                val types = (args[0] as ChangesTokenRequest).let { q ->
                    @Suppress("UNCHECKED_CAST")
                    q.javaClass.getMethod("getRecordTypes").invoke(q) as Set<KClass<out Record>>
                }
                need(types)
                "token${tokens.size}".also { tokens[it] = types }
            }
            "getChanges" -> {
                need(tokens.getValue(args[0] as String))
                ChangesResponse::class.java.constructors.first { it.parameterCount == 4 }
                    .newInstance(emptyList<Any>(), args[0], false, false)
            }
            else -> throw UnsupportedOperationException(m.name)
        }
    } as HealthConnectClient
}
