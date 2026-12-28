package com.rosenii.mafari.engine.gecko

import android.content.Context
import com.rosenii.mafari.BuildConfig
import com.rosenii.mafari.util.Diag
import mozilla.telemetry.glean.BuildInfo
import mozilla.telemetry.glean.Glean
import mozilla.telemetry.glean.config.Configuration
import java.util.Calendar

/**
 * GeckoView 子进程会持续把 FOG 指标发回主进程；Glean 不初始化时它们堆在预初始化队列里，内存不断增长
 * （Mozilla bug 2083374）。这里只为让队列能被清掉而初始化，上传永久关闭，不提供开关。
 */
object GeckoGlean {
    private var done = false

    /** 主进程、主线程，GeckoRuntime 创建之后调用 */
    fun init(context: Context) {
        if (done) return
        done = true
        runCatching {
            Glean.initialize(
                applicationContext = context.applicationContext,
                uploadEnabled = false,
                // 兜底：即使有待发的 ping，也只会发到本机无效端口，不会到 Mozilla
                configuration = Configuration(serverEndpoint = "http://127.0.0.1:9"),
                buildInfo = BuildInfo(
                    versionCode = BuildConfig.VERSION_CODE.toString(),
                    versionName = BuildConfig.VERSION_NAME,
                    buildDate = Calendar.getInstance(),
                ),
            )
        }.onFailure { Diag.log("Glean 初始化失败: ${it.javaClass.simpleName}: ${it.message}") }
    }
}
