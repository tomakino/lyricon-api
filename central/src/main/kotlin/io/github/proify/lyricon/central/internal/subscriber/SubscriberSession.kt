/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.proify.lyricon.central.internal.subscriber

import android.os.SharedMemory
import android.system.OsConstants
import android.util.Log
import io.github.proify.lyricon.central.internal.wire.SongPayloadCache
import io.github.proify.lyricon.central.provider.player.ActivePlayerListener
import io.github.proify.lyricon.core.wire.wireJson
import io.github.proify.lyricon.lyric.model.Song
import io.github.proify.lyricon.provider.ProviderInfo
import io.github.proify.lyricon.subscriber.IActivePlayerListener
import java.nio.ByteBuffer

/**
 * 单个订阅端的活跃播放器会话。
 *
 * 作为 [ActivePlayerListener] 注册到活跃播放器中枢，把状态事件转换为
 * 订阅端 AIDL 回调；位置经共享内存写入，歌曲/提供端信息序列化后传输。
 */
internal class SubscriberSession : ActivePlayerListener {

    /** 最近一次收到的活跃播放器状态。 */
    data class Snapshot(
        val providerInfo: ProviderInfo?,
        val song: Song?,
        val text: String?,
        val isPlaying: Boolean,
        val position: Long,
        val isDisplayTranslation: Boolean,
        val isDisplayRoma: Boolean,
    )

    @Volatile
    private var lastProviderInfo: ProviderInfo? = null

    @Volatile
    private var lastSong: Song? = null

    @Volatile
    private var lastText: String? = null

    @Volatile
    private var lastPlaying: Boolean = false

    @Volatile
    private var lastPosition: Long = 0L

    @Volatile
    private var lastTranslation: Boolean = false

    @Volatile
    private var lastRoma: Boolean = false

    /** 订阅端最近一次收到的状态快照。 */
    fun snapshot(): Snapshot = Snapshot(
        providerInfo = lastProviderInfo,
        song = lastSong,
        text = lastText,
        isPlaying = lastPlaying,
        position = lastPosition,
        isDisplayTranslation = lastTranslation,
        isDisplayRoma = lastRoma,
    )

    /** 订阅端的活跃播放器监听器。 */
    @Volatile
    var remoteListener: IActivePlayerListener? = null

    /** 位置共享内存（通过 AIDL 返回给订阅端）。 */
    var positionMemory: SharedMemory? = null
        private set

    /** [positionMemory] 的读写映射缓冲。 */
    private var positionBuffer: ByteBuffer? = null

    init {
        initializePositionMemory()
    }

    override fun onActiveProviderChanged(providerInfo: ProviderInfo?) {
        lastProviderInfo = providerInfo
        if (providerInfo == null) {
            lastSong = null
            lastText = null
        }
        if (providerInfo == null) {
            remoteListener?.onActiveProviderChanged(null)
            return
        }

        remoteListener?.onActiveProviderChanged(wireJson.encodeToString(providerInfo).toByteArray())
    }

    override fun onSongChanged(song: Song?) {
        lastSong = song
        lastText = null
        remoteListener?.onSongChanged(SongPayloadCache.encode(song))
    }

    override fun onPlaybackStateChanged(isPlaying: Boolean) {
        lastPlaying = isPlaying
        remoteListener?.onPlaybackStateChanged(isPlaying)
    }

    override fun onPositionChanged(position: Long) {
        lastPosition = position
        try {
            positionBuffer?.putLong(0, position)
        } catch (e: Exception) {
            Log.e(TAG, "Position write failed", e)
        }
    }

    override fun onSeekTo(position: Long) {
        lastPosition = position
        remoteListener?.onSeekTo(position)
    }

    override fun onSendText(text: String?) {
        lastText = text
        lastSong = null
        remoteListener?.onReceiveText(text)
    }

    override fun onDisplayTranslationChanged(isDisplayTranslation: Boolean) {
        lastTranslation = isDisplayTranslation
        remoteListener?.onDisplayTranslationChanged(isDisplayTranslation)
    }

    override fun onDisplayRomaChanged(isDisplayRoma: Boolean) {
        lastRoma = isDisplayRoma
        remoteListener?.onDisplayRomaChanged(isDisplayRoma)
    }

    /** 释放共享内存并清空监听引用。 */
    fun close() {
        positionBuffer = null
        positionMemory?.close()
        positionMemory = null
        remoteListener = null
        lastProviderInfo = null
        lastSong = null
        lastText = null
    }

    /** 创建位置共享内存并映射。 */
    private fun initializePositionMemory() {
        try {
            val name = "lyricon_subscriber_pos_${java.util.UUID.randomUUID()}"
            positionMemory =
                SharedMemory.create(name, Long.SIZE_BYTES).apply {
                    setProtect(OsConstants.PROT_READ or OsConstants.PROT_WRITE)
                    positionBuffer = mapReadWrite()
                }
        } catch (t: Throwable) {
            Log.e(TAG, "SharedMemory mapping failed", t)
        }
    }

    private companion object {
        private const val TAG = "SubscriberSession"
    }
}
