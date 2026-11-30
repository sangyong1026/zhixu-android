package site.sangyong.zhixu.core.platform

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngineFactory

expect fun platformCurrentEpochMillis(): Long

expect fun platformName(): String

expect fun createPlatformHttpClientEngine(): HttpClientEngineFactory<*>

expect fun createPlatformHttpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient

expect fun platformRandomUuid(): String
