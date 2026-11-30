package site.sangyong.zhixu.core.platform

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.okhttp.OkHttp

actual fun platformCurrentEpochMillis(): Long = System.currentTimeMillis()

actual fun platformName(): String = "Android"

actual fun createPlatformHttpClientEngine(): HttpClientEngineFactory<*> = OkHttp

actual fun platformRandomUuid(): String = java.util.UUID.randomUUID().toString()
