/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.net

import com.rosenii.mafari.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 拓展安装失败时的提示：出口 IP 在中国大陆时，附加「切换非 CN IP 后重试」 */
object InstallFailureHint {

    private const val TRACE_URL = "https://www.cloudflare.com/cdn-cgi/trace"

    /** [uri] 为本地文件时与网络无关，原样返回；查不到归属地时也原样返回 */
    suspend fun message(uri: String, error: String): String {
        if (uri.startsWith("file://") || !isCnIp()) return error
        return tr("{0}\n当前为中国大陆 IP，请切换非 CN IP 后重试", error)
    }

    private suspend fun isCnIp(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            HttpFetcher.getText(TRACE_URL, HttpFetcher.Options(httpsOnly = true, connectTimeoutMs = 3_000, readTimeoutMs = 3_000))
                .lineSequence().any { it.trim() == "loc=CN" }
        }.getOrDefault(false)
    }
}
