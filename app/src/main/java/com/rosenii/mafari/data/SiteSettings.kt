/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateMapOf
import com.rosenii.mafari.engine.EngineSupport
import org.json.JSONObject

/**
 * 按站点（完整主机名）覆盖的「网站设定」。字段为 null / 没有 key = 跟随全局默认。
 * 只有 [Config.enabled] 时才生效；关闭开关会保留已选的值。
 */
object SiteSettings {

    data class Config(
        val enabled: Boolean = false,
        val textZoom: Int? = null,
        /** 沉浸式浏览体验（IMMERSIVE_*）；null = 跟随全局 */
        val immersive: Int? = null,
        /** 导航栏样式（BAR_POS_* 或 [BAR_HIDDEN]）；null = 跟随全局 */
        val barPos: Int? = null,
        /** 自定义 UA；null = 跟随全局 */
        val ua: String? = null,
        val desktop: Boolean? = null,
        val images: Boolean? = null,
        val adblock: Boolean? = null,
        val javaScript: Boolean? = null,
        /** 返回不重载（前进后退缓存） */
        val backCache: Boolean? = null,
        /** 权限 key（见 GeckoSitePerms）→ 0 询问 / 1 允许 / 2 拒绝 */
        val perms: Map<String, Int> = emptyMap(),
    )

    /** 界面读这份（Compose 可观察） */
    private val sites = mutableStateMapOf<String, Config>()

    /** 请求拦截线程读这份 */
    @Volatile private var snapshot: Map<String, Config> = emptyMap()

    private var prefs: SharedPreferences? = null

    private fun norm(host: String) = host.trim().lowercase()

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("mafari_site_settings", Context.MODE_PRIVATE)
        prefs = p
        runCatching {
            val root = JSONObject(p.getString("sites", "{}").orEmpty())
            root.keys().forEach { host ->
                val o = root.getJSONObject(host)
                val perms = o.optJSONObject("perms")
                sites[host] = Config(
                    enabled = o.optBoolean("enabled"),
                    textZoom = if (o.has("zoom")) o.getInt("zoom") else null,
                    immersive = if (o.has("imm")) o.getInt("imm") else null,
                    barPos = if (o.has("bar")) o.getInt("bar") else null,
                    ua = if (o.has("ua")) o.getString("ua") else null,
                    desktop = if (o.has("desktop")) o.getBoolean("desktop") else null,
                    images = if (o.has("images")) o.getBoolean("images") else null,
                    adblock = if (o.has("adblock")) o.getBoolean("adblock") else null,
                    javaScript = if (o.has("js")) o.getBoolean("js") else null,
                    backCache = if (o.has("bfcache")) o.getBoolean("bfcache") else null,
                    perms = perms?.keys()?.asSequence()?.associateWith { perms.getInt(it) }.orEmpty(),
                )
            }
        }
        snapshot = sites.toMap()
        // gecko 版：单独指定过「智能取色」的网站同样改成「网页自适应」，只做一次
        if (EngineSupport.GECKO_BUNDLED && !p.getBoolean(KEY_SMART_COLOR_MIGRATED, false)) {
            val forced = sites.filterValues { it.immersive == IMMERSIVE_FORCED }
            forced.forEach { (host, c) -> sites[host] = c.copy(immersive = IMMERSIVE_ADAPTIVE) }
            if (forced.isNotEmpty()) save()
            p.edit().putBoolean(KEY_SMART_COLOR_MIGRATED, true).apply()
        }
    }

    /** 保存的配置（不论开关） */
    fun get(host: String): Config = sites[norm(host)] ?: Config()

    /** 所有保存过设定的站点（含开关已关的），开着的排前面 */
    fun all(): List<Pair<String, Config>> =
        sites.entries.map { it.key to it.value }
            .sortedWith(compareByDescending<Pair<String, Config>> { it.second.enabled }.thenBy { it.first })

    /** 生效中的配置；开关没开返回 null */
    fun active(host: String): Config? = sites[norm(host)]?.takeIf { it.enabled }

    /** [url] 实际使用的沉浸模式：站点设定优先，否则跟随全局 [global] */
    fun immersiveMode(url: String, global: Int, gecko: Boolean): Int =
        immersiveForEngine(forUrl(url)?.immersive ?: global, gecko)

    /** [url] 实际使用的导航栏样式；主页（url 为空）跟随全局 */
    fun barPosition(url: String, global: Int): Int = forUrl(url)?.barPos ?: global

    private fun forUrl(url: String): Config? {
        if (url.isEmpty()) return null
        return android.net.Uri.parse(url).host?.let { active(it) }
    }

    /** 只用于网站设定：该网站不显示导航栏 */
    const val BAR_HIDDEN = 6

    /** 滑动换边：当前网站单独指定了样式就改它的，否则改全局（返回 false） */
    fun moveBar(url: String, pos: Int): Boolean {
        val host = url.takeIf { it.isNotEmpty() }?.let { android.net.Uri.parse(it).host } ?: return false
        if (active(host)?.barPos == null) return false
        update(host) { it.copy(barPos = pos) }
        return true
    }

    /** 去广告的站点覆盖（线程安全） */
    fun adblockOverride(host: String): Boolean? {
        val map = snapshot
        if (map.isEmpty()) return null
        return map[norm(host)]?.takeIf { it.enabled }?.adblock
    }

    /** 所有生效站点的权限覆盖 */
    fun activePerms(): Map<String, Map<String, Int>> =
        sites.filter { it.value.enabled && it.value.perms.isNotEmpty() }.mapValues { it.value.perms }

    fun update(host: String, change: (Config) -> Config) {
        val h = norm(host)
        if (h.isEmpty()) return
        sites[h] = change(get(h))
        save()
    }

    fun reset(host: String) {
        sites.remove(norm(host))
        save()
    }

    private fun save() {
        snapshot = sites.toMap()
        val root = JSONObject()
        snapshot.forEach { (host, c) ->
            val o = JSONObject().put("enabled", c.enabled)
            c.textZoom?.let { o.put("zoom", it) }
            c.immersive?.let { o.put("imm", it) }
            c.barPos?.let { o.put("bar", it) }
            c.ua?.let { o.put("ua", it) }
            c.desktop?.let { o.put("desktop", it) }
            c.images?.let { o.put("images", it) }
            c.adblock?.let { o.put("adblock", it) }
            c.javaScript?.let { o.put("js", it) }
            c.backCache?.let { o.put("bfcache", it) }
            if (c.perms.isNotEmpty()) o.put("perms", JSONObject(c.perms))
            root.put(host, o)
        }
        prefs?.edit()?.putString("sites", root.toString())?.apply()
    }
}
