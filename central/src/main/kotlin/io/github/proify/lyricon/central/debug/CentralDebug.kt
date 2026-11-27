/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */
package io.github.proify.lyricon.central.debug

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import io.github.proify.lyricon.central.CentralRegistry
import io.github.proify.lyricon.central.provider.player.ActivePlayerListener
import io.github.proify.lyricon.lyric.model.Song
import io.github.proify.lyricon.provider.ProviderInfo
import java.util.concurrent.ConcurrentHashMap

/**
 * 中央运行时只读调试快照。
 *
 * 仅供本地看板读取当前活跃提供者、全部提供者与订阅者的最近状态。
 */
object CentralDebug {

    /** 提供端连接及其最近推送的数据。 */
    data class ProviderEntry(
        val providerAppLabel: String?,
        val providerPackageName: String,
        val playerAppLabel: String?,
        val playerPackageName: String,
        val processName: String?,
        val metadata: String?,
        val connectedAt: Long,
        val songId: String?,
        val songName: String?,
        val artist: String?,
        val songDuration: Long,
        val lyricLines: Int,
        val translationLines: Int,
        val text: String?,
        val lyricType: String,
        val isPlaying: Boolean,
        val position: Long,
        val displayTranslation: Boolean,
        val displayRoma: Boolean,
        val isActive: Boolean,
    )

    /** 订阅端连接及其最近收到的数据。 */
    data class SubscriberEntry(
        val appLabel: String?,
        val packageName: String,
        val processName: String,
        val connectedAt: Long,
        val activeProviderPackageName: String?,
        val activePlayerPackageName: String?,
        val songId: String?,
        val songName: String?,
        val artist: String?,
        val text: String?,
        val lyricLines: Int,
        val isPlaying: Boolean,
        val position: Long,
    )

    /** 当前活跃提供者的聚合状态。 */
    data class ActivePlayer(
        val providerAppLabel: String?,
        val providerPackageName: String?,
        val playerAppLabel: String?,
        val playerPackageName: String?,
        val processName: String?,
        val songId: String?,
        val songName: String?,
        val artist: String?,
        val duration: Long,
        val lyricType: String,
        val lyricLines: Int,
        val translationLines: Int,
        val text: String?,
        val isPlaying: Boolean,
        val position: Long,
        val displayTranslation: Boolean,
        val displayRoma: Boolean,
    )

    /** 一行结构化歌词。 */
    data class LyricLineEntry(
        val index: Int,
        val begin: Long,
        val end: Long,
        val text: String?,
        val translation: String?,
        val roma: String?,
    )

    /** 某个连接最近一次收到的完整歌词。 */
    data class LyricsPreview(
        val songId: String?,
        val songName: String?,
        val artist: String?,
        val lines: List<LyricLineEntry>,
    )

    /** 一次完整快照。 */
    data class Snapshot(
        val timestamp: Long,
        val providers: List<ProviderEntry>,
        val subscribers: List<SubscriberEntry>,
        val active: ActivePlayer?,
    )

    @Volatile
    private var appContext: Context? = null

    private val labelCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var initialized = false

    @Volatile
    private var activeProvider: ProviderInfo? = null

    @Volatile
    private var activeSong: Song? = null

    @Volatile
    private var activeText: String? = null

    @Volatile
    private var lyricType: String = "NONE"

    @Volatile
    private var isPlaying: Boolean = false

    @Volatile
    private var position: Long = 0L

    @Volatile
    private var displayTranslation: Boolean = false

    @Volatile
    private var displayRoma: Boolean = false

    /** 注册活跃播放器监听；重复调用无副作用。 */
    @Synchronized
    fun initialize(context: Context? = null) {
        if (context != null) appContext = context.applicationContext
        if (initialized) return
        initialized = true

        CentralRegistry.activePlayers.addListener(object : ActivePlayerListener {
            override fun onActiveProviderChanged(providerInfo: ProviderInfo?) {
                activeProvider = providerInfo
                if (providerInfo == null) {
                    activeSong = null
                    activeText = null
                    lyricType = "NONE"
                }
            }

            override fun onSongChanged(song: Song?) {
                activeSong = song
                activeText = null
                lyricType = if (song == null) "NONE" else "SONG"
            }

            override fun onPlaybackStateChanged(isPlaying: Boolean) {
                this@CentralDebug.isPlaying = isPlaying
            }

            override fun onPositionChanged(position: Long) {
                this@CentralDebug.position = position
            }

            override fun onSeekTo(position: Long) {
                this@CentralDebug.position = position
            }

            override fun onSendText(text: String?) {
                activeText = text
                activeSong = null
                lyricType = if (text == null) "NONE" else "TEXT"
            }

            override fun onDisplayTranslationChanged(isDisplayTranslation: Boolean) {
                displayTranslation = isDisplayTranslation
            }

            override fun onDisplayRomaChanged(isDisplayRoma: Boolean) {
                displayRoma = isDisplayRoma
            }
        })
    }

    /** 读取当前完整快照。 */
    fun snapshot(): Snapshot = Snapshot(
        timestamp = System.currentTimeMillis(),
        providers = CentralRegistry.providers.snapshot().map { connection ->
            val info = connection.providerInfo
            val state = connection.debugState()
            val song = state?.song
            ProviderEntry(
                providerAppLabel = labelOf(info.providerPackageName),
                providerPackageName = info.providerPackageName,
                playerAppLabel = labelOf(info.playerPackageName),
                playerPackageName = info.playerPackageName,
                processName = info.processName,
                metadata = info.metadata?.toString(),
                connectedAt = connection.createdAt,
                songId = song?.id,
                songName = song?.name,
                artist = song?.artist,
                songDuration = song?.duration ?: 0L,
                lyricLines = song?.lyrics?.size ?: 0,
                translationLines = song?.lyrics.orEmpty().count { !it.translation.isNullOrBlank() },
                text = state?.text,
                lyricType = state?.lyricType?.name ?: "NONE",
                isPlaying = state?.isPlaying ?: false,
                position = state?.position ?: -1L,
                displayTranslation = state?.isDisplayTranslation ?: false,
                displayRoma = state?.isDisplayRoma ?: false,
                isActive = info == activeProvider,
            )
        },
        subscribers = CentralRegistry.subscribers.snapshot().map { connection ->
            val info = connection.subscriberInfo
            val state = connection.debugState()
            val provider = state?.providerInfo
            val song = state?.song
            SubscriberEntry(
                appLabel = labelOf(info.packageName),
                packageName = info.packageName,
                processName = info.processName,
                connectedAt = connection.createdAt,
                activeProviderPackageName = provider?.providerPackageName,
                activePlayerPackageName = provider?.playerPackageName,
                songId = song?.id,
                songName = song?.name,
                artist = song?.artist,
                text = state?.text,
                lyricLines = song?.lyrics?.size ?: 0,
                isPlaying = state?.isPlaying ?: false,
                position = state?.position ?: -1L,
            )
        },
        active = activeSnapshot(),
    )

    /** 读取指定提供者最近一次推送的完整结构化歌词。 */
    fun providerLyrics(index: Int): LyricsPreview? {
        val connection = CentralRegistry.providers.snapshot().getOrNull(index) ?: return null
        return buildLyrics(connection.debugState()?.song)
    }

    /** 读取指定订阅者最近一次收到的完整结构化歌词。 */
    fun subscriberLyrics(index: Int): LyricsPreview? {
        val connection = CentralRegistry.subscribers.snapshot().getOrNull(index) ?: return null
        return buildLyrics(connection.debugState()?.song)
    }

    private fun buildLyrics(song: Song?): LyricsPreview? {
        song ?: return null
        return LyricsPreview(
            songId = song.id,
            songName = song.name,
            artist = song.artist,
            lines = song.lyrics.orEmpty().mapIndexed { index, line ->
                LyricLineEntry(
                    index = index,
                    begin = line.begin,
                    end = line.end,
                    text = line.text,
                    translation = line.translation,
                    roma = line.roma,
                )
            },
        )
    }

    private fun labelOf(packageName: String?): String? {
        if (packageName.isNullOrBlank()) return null
        return labelCache[packageName] ?: run {
            val label = resolveLabel(packageName) ?: packageName
            labelCache[packageName] = label
            label
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveLabel(packageName: String): String? {
        val packageManager = appContext?.packageManager ?: return null
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0)
                )
            } else {
                packageManager.getApplicationInfo(packageName, 0)
            }
            packageManager.getApplicationLabel(info).toString()
        }.getOrNull()
    }

    private fun activeSnapshot(): ActivePlayer? {
        val provider = activeProvider ?: return null
        val song = activeSong
        val lines = song?.lyrics.orEmpty()

        return ActivePlayer(
            providerAppLabel = labelOf(provider.providerPackageName),
            providerPackageName = provider.providerPackageName,
            playerAppLabel = labelOf(provider.playerPackageName),
            playerPackageName = provider.playerPackageName,
            processName = provider.processName,
            songId = song?.id,
            songName = song?.name,
            artist = song?.artist,
            duration = song?.duration ?: 0L,
            lyricType = lyricType,
            lyricLines = lines.size,
            translationLines = lines.count { !it.translation.isNullOrBlank() },
            text = activeText,
            isPlaying = isPlaying,
            position = position,
            displayTranslation = displayTranslation,
            displayRoma = displayRoma,
        )
    }
}
