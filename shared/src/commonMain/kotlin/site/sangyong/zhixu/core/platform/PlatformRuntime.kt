package site.sangyong.zhixu.core.platform

import io.ktor.client.engine.HttpClientEngineFactory

expect fun platformCurrentEpochMillis(): Long

expect fun platformName(): String

expect fun createPlatformHttpClientEngine(): HttpClientEngineFactory<*>

expect fun platformRandomUuid(): String
