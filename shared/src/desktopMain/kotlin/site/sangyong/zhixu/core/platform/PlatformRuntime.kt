package site.sangyong.zhixu.core.platform

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.okhttp.OkHttp

actual fun platformCurrentEpochMillis(): Long = System.currentTimeMillis()

actual fun platformName(): String = "Desktop"

actual fun createPlatformHttpClientEngine(): HttpClientEngineFactory<*> = OkHttp

actual fun createPlatformHttpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(OkHttp, block)

actual fun platformRandomUuid(): String = java.util.UUID.randomUUID().toString()
