package com.localllm.android.engine

import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Mirror selection and credential policy shared by API lookups and model downloads. */
object HfSource {
    const val OFFICIAL = "https://huggingface.co"
    const val MIRROR = "https://hf-mirror.com"
    const val OFFICIAL_HOST = "huggingface.co"
    const val MIRROR_HOST = "hf-mirror.com"

    @Volatile
    var useMirror: Boolean = false

    fun rewrite(url: String): String {
        if (!useMirror) return url
        val parsed = url.toHttpUrlOrNull() ?: return url
        return if (parsed.host == OFFICIAL_HOST && acceptsToken(parsed)) {
            parsed.newBuilder().host(MIRROR_HOST).build().toString()
        } else url
    }

    val currentHost: String
        get() = if (useMirror) MIRROR_HOST else OFFICIAL_HOST

    fun hasUserInfo(url: HttpUrl): Boolean = url.username.isNotEmpty() || url.password.isNotEmpty()

    fun acceptsToken(url: HttpUrl): Boolean =
        url.isHttps && url.port == 443 && !hasUserInfo(url) &&
            (url.host == OFFICIAL_HOST || url.host == "cas-bridge.xethub.huggingface.co")

    /** Only the final, parsed request target is authoritative after a mirror rewrite. */
    fun withAuth(builder: Request.Builder, token: String?): Request.Builder {
        val target = builder.build().url
        require(!hasUserInfo(target)) { SharedI18n.get(SharedTextKey.MODEL_URL_INVALID) }
        builder.removeHeader("Authorization")
        val trimmed = token?.trim()
        if (!trimmed.isNullOrBlank() && acceptsToken(target)) {
            builder.header("Authorization", "Bearer $trimmed")
        }
        return builder
    }

    /** OkHttp invokes network interceptors per exchange, including every redirect. */
    fun guardedClient(client: OkHttpClient): OkHttpClient = client.newBuilder()
        .followSslRedirects(false)
        .addNetworkInterceptor { chain ->
            val request = chain.request()
            if (hasUserInfo(request.url)) throw IOException(SharedI18n.get(SharedTextKey.MODEL_URL_INVALID))
            val safeRequest = if (acceptsToken(request.url)) request
                else request.newBuilder().removeHeader("Authorization").build()
            chain.proceed(safeRequest)
        }
        .build()
}
