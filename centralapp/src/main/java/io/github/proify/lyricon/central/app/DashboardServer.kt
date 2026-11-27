/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */
package io.github.proify.lyricon.central.app

import android.util.Log
import io.github.proify.lyricon.central.debug.CentralDebug
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import com.highcapable.kavaref.extension.classOf

/**
 * Central 调试看板 HTTP 服务。
 *
 * 只提供当前快照：活跃提供者、全部提供者、全部订阅者。
 * 所有请求都需要启动时生成的 token；loopback 请求放行。
 */
object DashboardServer {

    private const val TAG = "CentralDashboard"
    private const val DEFAULT_PORT = 6740
    private const val PORT_COUNT = 10

    /** 可供内置浏览器探测的端口范围。 */
    internal val ports: IntRange = DEFAULT_PORT until (DEFAULT_PORT + PORT_COUNT)

    private val started = AtomicBoolean(false)

    @Volatile
    private var html: String = ""

    private val token: String by lazy {
        val bytes = ByteArray(8)
        SecureRandom().nextBytes(bytes)
        bytes.joinToString("") { "%02x".format(it) }
    }

    /** 启动看板服务；重复调用无副作用。 */
    fun start() {
        if (!started.compareAndSet(false, true)) return
        try {
            CentralDebug.initialize()
            val server = openServer()
            if (server == null) {
                started.set(false)
                Log.e(TAG, "dashboard: no free port in $DEFAULT_PORT..${DEFAULT_PORT + PORT_COUNT - 1}")
                return
            }

            html = loadAsset()
            logAddresses(server.localPort)

            thread(isDaemon = true, name = "lyricon-dashboard-accept") {
                acceptLoop(server)
            }
        } catch (t: Throwable) {
            started.set(false)
            Log.e(TAG, "dashboard: start failed", t)
        }
    }

    private fun openServer(): ServerSocket? {
        for (port in ports) {
            try {
                return ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress("0.0.0.0", port), 32)
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun acceptLoop(server: ServerSocket) {
        while (!server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: Exception) {
                break
            }
            thread(isDaemon = true, name = "lyricon-dashboard-client") {
                handle(client)
            }
        }
    }

    private fun handle(socket: Socket) {
        try {
            socket.soTimeout = 10_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2 || parts[0] != "GET") {
                writeResponse(socket, "405 Method Not Allowed", "text/plain; charset=utf-8", "method not allowed")
                return
            }

            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }

            val uri = runCatching { java.net.URI(parts[1]) }.getOrNull()
            if (uri == null) {
                writeResponse(socket, "400 Bad Request", "text/plain; charset=utf-8", "bad request")
                return
            }

            val isLoopback = socket.inetAddress?.isLoopbackAddress == true
            if (!isLoopback && parseQuery(uri.rawQuery)["token"] != token) {
                writeResponse(socket, "401 Unauthorized", "text/plain; charset=utf-8", "unauthorized")
                return
            }

            when (uri.path ?: "/") {
                "/" -> writeResponse(socket, "200 OK", "text/html; charset=utf-8", html)
                "/api/state" -> writeResponse(socket, "200 OK", "application/json; charset=utf-8", snapshotJson())
                "/api/lyrics" -> writeResponse(
                    socket,
                    "200 OK",
                    "application/json; charset=utf-8",
                    lyricsJson(parseQuery(uri.rawQuery))
                )
                "/api/health" -> writeResponse(socket, "200 OK", "application/json; charset=utf-8", """{"ok":true}""")
                else -> writeResponse(socket, "404 Not Found", "text/plain; charset=utf-8", "not found")
            }
        } catch (_: Exception) {
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun loadAsset(): String =
        classOf<DashboardServer>().classLoader
            ?.getResourceAsStream("dashboard.html")
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: error("dashboard.html not found on module classpath")

    private fun logAddresses(port: Int) {
        val addresses = runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching emptyList()
            Collections.list(interfaces)
                .asSequence()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { Collections.list(it.inetAddresses) }
                .filterIsInstance<Inet4Address>()
                .filterNot { it.isLoopbackAddress }
                .mapNotNull { it.hostAddress }
                .toList()
        }.getOrDefault(emptyList())

        val targets = addresses.ifEmpty { listOf("127.0.0.1") }
        targets.forEach { address ->
            Log.i(TAG, "dashboard ready: http://$address:$port/?token=$token")
        }
    }

    private fun snapshotJson(): String {
        val snapshot = CentralDebug.snapshot()
        return JSONObject().apply {
            put("timestamp", snapshot.timestamp)
            put("providers", JSONArray().apply {
                snapshot.providers.forEach { put(providerJson(it)) }
            })
            put("subscribers", JSONArray().apply {
                snapshot.subscribers.forEach { put(subscriberJson(it)) }
            })
            put("active", snapshot.active?.let(::activeJson) ?: JSONObject.NULL)
        }.toString()
    }

    private fun providerJson(provider: CentralDebug.ProviderEntry): JSONObject = JSONObject().apply {
        put("providerAppLabel", provider.providerAppLabel ?: JSONObject.NULL)
        put("providerPackageName", provider.providerPackageName)
        put("playerAppLabel", provider.playerAppLabel ?: JSONObject.NULL)
        put("playerPackageName", provider.playerPackageName)
        put("processName", provider.processName ?: JSONObject.NULL)
        put("metadata", provider.metadata ?: JSONObject.NULL)
        put("connectedAt", provider.connectedAt)
        put("songId", provider.songId ?: JSONObject.NULL)
        put("songName", provider.songName ?: JSONObject.NULL)
        put("artist", provider.artist ?: JSONObject.NULL)
        put("songDuration", provider.songDuration)
        put("lyricLines", provider.lyricLines)
        put("translationLines", provider.translationLines)
        put("text", provider.text ?: JSONObject.NULL)
        put("lyricType", provider.lyricType)
        put("isPlaying", provider.isPlaying)
        put("position", provider.position)
        put("displayTranslation", provider.displayTranslation)
        put("displayRoma", provider.displayRoma)
        put("active", provider.isActive)
    }

    private fun subscriberJson(subscriber: CentralDebug.SubscriberEntry): JSONObject = JSONObject().apply {
        put("appLabel", subscriber.appLabel ?: JSONObject.NULL)
        put("packageName", subscriber.packageName)
        put("processName", subscriber.processName)
        put("connectedAt", subscriber.connectedAt)
        put("activeProviderPackageName", subscriber.activeProviderPackageName ?: JSONObject.NULL)
        put("activePlayerPackageName", subscriber.activePlayerPackageName ?: JSONObject.NULL)
        put("songId", subscriber.songId ?: JSONObject.NULL)
        put("songName", subscriber.songName ?: JSONObject.NULL)
        put("artist", subscriber.artist ?: JSONObject.NULL)
        put("text", subscriber.text ?: JSONObject.NULL)
        put("lyricLines", subscriber.lyricLines)
        put("isPlaying", subscriber.isPlaying)
        put("position", subscriber.position)
    }

    private fun activeJson(active: CentralDebug.ActivePlayer): JSONObject = JSONObject().apply {
        put("providerAppLabel", active.providerAppLabel ?: JSONObject.NULL)
        put("providerPackageName", active.providerPackageName ?: JSONObject.NULL)
        put("playerAppLabel", active.playerAppLabel ?: JSONObject.NULL)
        put("playerPackageName", active.playerPackageName ?: JSONObject.NULL)
        put("processName", active.processName ?: JSONObject.NULL)
        put("songId", active.songId ?: JSONObject.NULL)
        put("songName", active.songName ?: JSONObject.NULL)
        put("artist", active.artist ?: JSONObject.NULL)
        put("duration", active.duration)
        put("lyricType", active.lyricType)
        put("lyricLines", active.lyricLines)
        put("translationLines", active.translationLines)
        put("text", active.text ?: JSONObject.NULL)
        put("isPlaying", active.isPlaying)
        put("position", active.position)
        put("displayTranslation", active.displayTranslation)
        put("displayRoma", active.displayRoma)
    }

    private fun lyricsJson(query: Map<String, String>): String {
        val kind = query["kind"] ?: "provider"
        val index = query["index"]?.toIntOrNull() ?: -1
        val preview = if (kind == "subscriber") {
            CentralDebug.subscriberLyrics(index)
        } else {
            CentralDebug.providerLyrics(index)
        }

        return JSONObject().apply {
            put("songId", preview?.songId ?: JSONObject.NULL)
            put("songName", preview?.songName ?: JSONObject.NULL)
            put("artist", preview?.artist ?: JSONObject.NULL)
            put("lines", JSONArray().apply {
                preview?.lines.orEmpty().forEach { line ->
                    put(JSONObject().apply {
                        put("index", line.index)
                        put("begin", line.begin)
                        put("end", line.end)
                        put("text", line.text ?: JSONObject.NULL)
                        put("translation", line.translation ?: JSONObject.NULL)
                        put("roma", line.roma ?: JSONObject.NULL)
                    })
                }
            })
        }.toString()
    }

    private fun writeResponse(socket: Socket, status: String, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun parseQuery(raw: String?): Map<String, String> = raw
        ?.split('&')
        ?.mapNotNull { pair ->
            val index = pair.indexOf('=')
            if (index <= 0) return@mapNotNull null
            runCatching {
                URLDecoder.decode(pair.substring(0, index), "UTF-8") to
                        URLDecoder.decode(pair.substring(index + 1), "UTF-8")
            }.getOrNull()
        }
        ?.toMap()
        ?: emptyMap()
}
