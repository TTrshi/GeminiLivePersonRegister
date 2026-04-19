package com.example.androidgeminilive.face

import com.example.androidgeminilive.data.model.IdentityState
import com.example.androidgeminilive.data.model.RealtimeTrackState
import com.example.androidgeminilive.data.model.ResolvedIdentity

class TemporalIdentityResolver(
    private val candidateThreshold: Float = 0.80f,
    private val confirmThreshold: Float = 0.88f,
    private val requiredVotes: Int = 3,
    private val windowMs: Long = 3_000L
) {
    fun resolve(state: RealtimeTrackState, nowMs: Long): ResolvedIdentity {
        val recent = state.history.filter { nowMs - it.timestampMs <= windowMs }
        if (recent.isEmpty()) return ResolvedIdentity(IdentityState.UNKNOWN, null, 0f)

        val grouped = recent
            .filter { it.personId != null }
            .groupBy { it.personId!! }

        val ranked = grouped.map { (personId, events) ->
            Triple(personId, events.size, events.map { it.similarity }.average().toFloat())
        }.sortedWith(
            compareByDescending<Triple<Long, Int, Float>> { it.second }
                .thenByDescending { it.third }
        )

        val best = ranked.firstOrNull()
            ?: return ResolvedIdentity(IdentityState.UNKNOWN, null, 0f)

        return when {
            best.second >= requiredVotes && best.third >= confirmThreshold ->
                ResolvedIdentity(IdentityState.CONFIRMED, best.first, best.third)
            best.third >= candidateThreshold ->
                ResolvedIdentity(IdentityState.CANDIDATE, best.first, best.third)
            else -> ResolvedIdentity(IdentityState.UNKNOWN, null, best.third)
        }
    }
}
