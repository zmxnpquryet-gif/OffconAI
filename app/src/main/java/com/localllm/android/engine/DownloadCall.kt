package com.localllm.android.engine

import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import okhttp3.Call
import okhttp3.Response
import java.io.IOException

/** Keep cancellation connected to OkHttp through both header and body reads. */
internal suspend inline fun <T> Call.useDownloadResponse(block: (Response) -> T): T {
    val context = currentCoroutineContext()
    context.ensureActive()
    // Parent completion would wait for the blocking read. A child with no work
    // completes immediately when the parent is cancelled and wakes up the reader.
    val lifetime = Job(context.job)
    lifetime.invokeOnCompletion { cause -> if (cause != null) cancel() }
    try {
        return execute().use(block)
    } catch (failure: IOException) {
        context.ensureActive()
        throw failure
    } finally {
        lifetime.complete()
    }
}
