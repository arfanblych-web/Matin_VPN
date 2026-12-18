package com.matin.vpn

import android.util.Base64
import io.nekohasekai.libbox.Libbox
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Converts common share links into a minimal sing-box configuration.
 * Unsupported transports or malformed links fail closed instead of creating
 * a misleading "connected" state.
 */
object ProfileConfigBuilder {
    // Build revision: profile import and sing-box 1.14 DNS compatibility.
    fun build(profile: String): String {
        val link = profile.trim()
        require(link.isNotEmpty()) { "پروفایل خالی است." }
        val outbound = when {
            link.startsWith("vless://", true) -> vless(link)
            link.startsWith("vmess://", true) -> vmess(link)
            link.startsWith("ss://", true) -> shadowsocks(link)
            else -> throw IllegalArgumentException("فرمت پروفایل پشتیبانی نمی‌شود.")
        }

        val outbounds = JSONArray()
            .put(outbound)
            .put(JSONObject().put("type", "direct").put("tag", "direct"))
            .put(JSONObject().put("type", "block").put("tag", "block"))

        val config = JSONObject()
            .put("log", JSONObject().put("level", "warn"))
            // sing-box 1.14 removed legacy DNS server objects using "address".
            .put("dns", JSONObject()
                .put("servers", JSONArray()
                    .put(JSONObject()
                        .put("type", "tls")
                        .put("tag", "dns-remote")
                        .put("server", "1.1.1.1"))
                    .put(JSONObject()
                        .put("type", "local")
                        .put("tag", "dns-local")))
                .put("final", "dns-remote"))
            .put("inbounds", JSONArray().put(
                JSONObject()
                    .put("type", "tun")
                    .put("tag", "tun-in")
                    .put("interface_name", "tun0")
                    .put("address", JSONArray().put("172.19.0.1/30").put("fdfe:dcba:9876::1/126"))
                    .put("mtu", 1500)
                    .put("auto_route", true)
                    .put("strict_route", true)
                    .put("stack", "mixed")
            ))
            .put("outbounds", outbounds)
            .put("route", JSONObject()
                .put("auto_detect_interface", true)
                .put("final", "proxy"))

        val result = config.toString()
        Libbox.checkConfig(result)
        return result
    }

    private fun vless(link: String): JSONObject {
        val uri = URI(link)
        val uuid = decode(uri.rawUserInfo.orEmpty().substringBefore(':'))
        require(uuid.isNotBlank() && uri.host != null && uri.port in 1..65535) {
            "لینک VLESS ناقص است."
        }
        val query = query(uri.rawQuery)
        val security = query["security"].orEmpty().lowercase()
        val outbound = JSONObject()
            .put("type", "vless")
            .put("tag", "proxy")
            .put("server", uri.host)
            .put("server_port", uri.port)
            .put("uuid", uuid)
        query["flow"]?.takeIf { it.isNotBlank() }?.let { outbound.put("flow", it) }
        if (security == "tls" || security == "reality") {
            val tls = JSONObject().put("enabled", true)
            query["sni"]?.takeIf { it.isNotBlank() }?.let { tls.put("server_name", it) }
            query["fp"]?.takeIf { it.isNotBlank() }?.let {
                tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", it))
            }
            if (security == "reality") {
                val reality = JSONObject().put("enabled", true)
                query["pbk"]?.takeIf { it.isNotBlank() }?.let { reality.put("public_key", it) }
                query["sid"]?.takeIf { it.isNotBlank() }?.let { reality.put("short_id", it) }
                tls.put("reality", reality)
            }
            outbound.put("tls", tls)
        }
        addTransport(outbound, query["type"].orEmpty(), query["path"], query["host"], query["serviceName"])
        return outbound
    }

    private fun vmess(link: String): JSONObject {
        val payload = link.substringAfter("://").substringBefore('#')
        val decoded = decodeBase64(payload)
        val data = JSONObject(decoded)
        val host = data.optString("add")
        val port = data.optInt("port")
        val uuid = data.optString("id")
        require(host.isNotBlank() && port in 1..65535 && uuid.isNotBlank()) {
            "لینک VMess ناقص است."
        }
        val outbound = JSONObject()
            .put("type", "vmess")
            .put("tag", "proxy")
            .put("server", host)
            .put("server_port", port)
            .put("uuid", uuid)
            .put("security", data.optString("scy").ifBlank { "auto" })
            .put("alter_id", data.optInt("aid", 0))
        val tlsEnabled = data.optString("tls").equals("tls", true)
        if (tlsEnabled) {
            val tls = JSONObject().put("enabled", true)
            val sni = data.optString("sni").ifBlank { data.optString("host") }
            if (sni.isNotBlank()) tls.put("server_name", sni)
            outbound.put("tls", tls)
        }
        addTransport(
            outbound,
            data.optString("net", "tcp"),
            data.optString("path"),
            data.optString("host"),
            data.optString("path")
        )
        return outbound
    }

    private fun shadowsocks(link: String): JSONObject {
        val withoutFragment = link.substringAfter("://").substringBefore('#')
        require(!withoutFragment.substringAfter('?', "").contains("plugin=", true)) {
            "پلاگین Shadowsocks در این نسخه پشتیبانی نمی‌شود."
        }
        val raw = withoutFragment.substringBefore('?')
        val at = raw.lastIndexOf('@')
        val userInfo: String
        val serverPart: String
        if (at >= 0) {
            userInfo = raw.substring(0, at)
            serverPart = raw.substring(at + 1)
        } else {
            val decoded = decodeBase64(raw)
            val decodedAt = decoded.lastIndexOf('@')
            require(decodedAt > 0) { "لینک Shadowsocks نامعتبر است." }
            userInfo = decoded.substring(0, decodedAt)
            serverPart = decoded.substring(decodedAt + 1)
        }
        val credentials = decode(userInfo).let {
            if (it.contains(':')) it else decodeBase64(it)
        }
        val colon = credentials.indexOf(':')
        require(colon > 0 && colon < credentials.lastIndex) {
            "روش رمزگذاری یا رمز عبور Shadowsocks نامعتبر است."
        }
        val serverUri = URI("ss://placeholder@$serverPart")
        require(serverUri.host != null && serverUri.port in 1..65535) {
            "نشانی سرور Shadowsocks ناقص است."
        }
        return JSONObject()
            .put("type", "shadowsocks")
            .put("tag", "proxy")
            .put("server", serverUri.host)
            .put("server_port", serverUri.port)
            .put("method", credentials.substring(0, colon))
            .put("password", credentials.substring(colon + 1))
    }

    private fun addTransport(
        outbound: JSONObject,
        rawType: String,
        rawPath: String?,
        rawHost: String?,
        rawServiceName: String?
    ) {
        val type = rawType.ifBlank { "tcp" }.lowercase()
        when (type) {
            "tcp" -> Unit
            "ws" -> {
                val transport = JSONObject().put("type", "ws")
                val path = rawPath?.takeIf { it.isNotBlank() } ?: "/"
                transport.put("path", path)
                rawHost?.takeIf { it.isNotBlank() }?.let {
                    transport.put("headers", JSONObject().put("Host", it))
                }
                outbound.put("transport", transport)
            }
            "grpc" -> {
                val transport = JSONObject().put("type", "grpc")
                rawServiceName?.takeIf { it.isNotBlank() }?.let { transport.put("service_name", it) }
                outbound.put("transport", transport)
            }
            "httpupgrade" -> {
                val transport = JSONObject().put("type", "httpupgrade")
                rawPath?.takeIf { it.isNotBlank() }?.let { transport.put("path", it) }
                rawHost?.takeIf { it.isNotBlank() }?.let { transport.put("host", it) }
                outbound.put("transport", transport)
            }
            else -> throw IllegalArgumentException("انتقال $type در این نسخه پشتیبانی نشده است.")
        }
    }

    private fun query(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split('&').mapNotNull { item ->
            if (item.isBlank()) return@mapNotNull null
            val parts = item.split('=', limit = 2)
            decode(parts[0]) to decode(parts.getOrElse(1) { "" })
        }.toMap()
    }

    private fun decode(value: String): String =
        URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())

    private fun decodeBase64(value: String): String {
        val normalized = value.replace('-', '+').replace('_', '/')
        val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
        return try {
            String(Base64.decode(padded, Base64.DEFAULT), StandardCharsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            String(Base64.decode(padded, Base64.URL_SAFE or Base64.NO_WRAP), StandardCharsets.UTF_8)
        }
    }
}
