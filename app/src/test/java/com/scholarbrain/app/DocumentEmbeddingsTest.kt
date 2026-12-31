package com.scholarbrain.app

import com.scholarbrain.app.data.repository.embedDocument
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentEmbeddingsTest {
    @Test
    fun greedyLectureUsesElevenFullBatchesAndOneTailInOrder() = runBlocking {
        for (model in listOf("text-embedding-v3", "text-embedding-v4")) {
            val sizes = mutableListOf<Int>()
            val texts = List(115) { it.toString() }
            val vectors = embedDocument(model, texts) { batch ->
                sizes.add(batch.size)
                Result.success(batch.map { floatArrayOf(it.toFloat()) })
            }
            assertEquals(List(11) { 10 } + 5, sizes)
            assertEquals(texts, vectors?.map { it.single().toInt().toString() })
        }
    }

    @Test
    fun otherModelsKeepExistingBatchSize() = runBlocking {
        val sizes = mutableListOf<Int>()
        embedDocument("BAAI/bge-m3", List(32) { "text" }) { batch ->
            sizes.add(batch.size)
            Result.success(batch.map { floatArrayOf(1f) })
        }
        assertEquals(listOf(16, 16), sizes)
    }

    @Test
    fun incompleteOrInvalidBatchesFallBackWithoutPartialIndex() = runBlocking {
        for (badBatch in listOf(
            Result.failure<List<FloatArray>>(IllegalStateException()),
            Result.success(List(9) { floatArrayOf(1f) }),
            Result.success(List(10) { floatArrayOf() }),
            Result.success(List(10) { floatArrayOf(1f, 2f) })
        )) {
            var calls = 0
            val vectors = embedDocument("text-embedding-v3", List(21) { "text" }) {
                if (++calls == 1) Result.success(it.map { floatArrayOf(1f) }) else badBatch
            }
            assertNull(vectors)
            assertEquals(2, calls)
        }
    }
}
