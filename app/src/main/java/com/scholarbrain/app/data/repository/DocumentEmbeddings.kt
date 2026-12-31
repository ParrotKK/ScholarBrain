package com.scholarbrain.app.data.repository

/** Return a complete set in chunk order, or null so the document can still use BM25. */
internal suspend fun embedDocument(
    model: String,
    texts: List<String>,
    request: suspend (List<String>) -> Result<List<FloatArray>>
): List<FloatArray>? {
    // DashScope's synchronous text-embedding-v3/v4 API accepts at most 10 inputs.
    val limit = when (model.trim().lowercase()) {
        "text-embedding-v3", "text-embedding-v4" -> 10
        else -> 16
    }
    if (texts.isEmpty()) return null
    val vectors = ArrayList<FloatArray>(texts.size)
    for (batch in texts.chunked(limit)) {
        val result = request(batch).getOrNull() ?: return null
        if (result.size != batch.size) return null
        val dimension = vectors.firstOrNull()?.size ?: result.first().size
        if (dimension == 0 || result.any { it.size != dimension }) return null
        vectors.addAll(result)
    }
    return vectors
}
