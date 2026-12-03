package dev.fitface.studio.feature.library

import dev.fitface.studio.core.model.FaceActivityRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** An in-memory [FaceActivityRepository] for ViewModel tests. */
internal class FakeFaceActivity(initial: Map<String, Long> = emptyMap()) : FaceActivityRepository {
    override val lastUsed = MutableStateFlow(initial)

    override suspend fun recordUse(faceId: String, atEpochMillis: Long) {
        lastUsed.update { it + (faceId to maxOf(atEpochMillis, it[faceId] ?: Long.MIN_VALUE)) }
    }
}
