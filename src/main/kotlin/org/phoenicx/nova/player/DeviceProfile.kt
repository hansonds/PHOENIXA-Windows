package org.phoenicx.nova.player

import org.json.JSONArray
import org.json.JSONObject

/**
 * The Jellyfin DeviceProfile for Windows. The player is libVLC (bundled with the app), which decodes
 * every common format itself (with the graphics card's help where it can): H.264, HEVC (10-bit),
 * AV1, VP9, MPEG-2/4, HDR10 / HDR10+ / HLG / Dolby Vision, DTS / DTS-HD, TrueHD, E-AC3… So the server
 * is told that everything plays as it is (direct play), the same as on Android.
 */
object DeviceProfile {

    /** Too large a picture to play? A PC can calculate what its graphics card can't decode, so never */
    @Suppress("UNUSED_PARAMETER")
    fun tooHeavy(codec: String, width: Int, height: Int): Boolean = false

    /** For a request where the server converts (a PC plays every size) */
    fun converting(progressive: Boolean): JSONObject = get(progressive)

    @Volatile private var cached: JSONObject? = null
    @Volatile private var cachedProgressive: JSONObject? = null

    @Synchronized
    fun get(progressive: Boolean = false): JSONObject =
        if (progressive) cachedProgressive ?: build(true).also { cachedProgressive = it }
        else cached ?: build(false).also { cached = it }

    /** progressive = transcode to a single MPEG-TS stream instead of HLS (last-resort fallback). */
    fun build(progressive: Boolean = false): JSONObject {
        val video = listOf("h264", "hevc", "h265", "vp8", "vp9", "av1", "mpeg2video", "mpeg4", "vc1", "msmpeg4v3", "theora")
        val audio = listOf(
            "aac", "mp3", "mp2", "ac3", "eac3", "dts", "dca", "truehd", "mlp", "flac", "alac", "opus", "vorbis",
            "pcm_s16le", "pcm_s24le", "pcm_s32le", "pcm_f32le", "wmav2", "wmapro",
        )
        val containers = "mkv,webm,mp4,m4v,mov,ts,mpegts,m2ts,avi,wmv,asf,flv,ogv,3gp,vob,mpg,mpeg"
        val directPlay = JSONArray()
            .put(JSONObject().put("Type", "Video").put("Container", containers)
                .put("VideoCodec", video.joinToString(",")).put("AudioCodec", audio.joinToString(",")))
            .put(JSONObject().put("Type", "Audio").put("Container", "mp3,aac,m4a,flac,ogg,opus,wav,wma,alac"))

        val transcodeAudio = "aac,ac3,eac3,mp3"
        val transcoding = JSONArray()
            .put(
                if (progressive)
                    JSONObject().put("Type", "Video").put("Container", "ts").put("Protocol", "http")
                        .put("VideoCodec", "h264").put("AudioCodec", "aac")
                        .put("Context", "Streaming").put("MaxAudioChannels", "2")
                else
                    JSONObject().put("Type", "Video").put("Container", "ts").put("Protocol", "hls")
                        .put("VideoCodec", "h264,hevc")
                        .put("AudioCodec", transcodeAudio)
                        .put("Context", "Streaming")
                        .put("MaxAudioChannels", "6")
                        .put("MinSegments", 1)
                        .put("BreakOnNonKeyFrames", false)
            )
            .put(JSONObject().put("Type", "Audio").put("Container", "mp3").put("AudioCodec", "mp3")
                .put("Protocol", "http").put("Context", "Streaming"))

        val subs = JSONArray()
        listOf("srt", "subrip", "ass", "ssa", "vtt", "webvtt", "pgs", "pgssub", "dvdsub", "dvbsub", "mov_text").forEach {
            subs.put(JSONObject().put("Format", it).put("Method", "Embed"))
        }
        listOf("srt", "subrip", "vtt", "webvtt", "ass", "ssa").forEach {
            subs.put(JSONObject().put("Format", it).put("Method", "External"))
        }

        // Every kind of HDR plays as it is: VLC shows HDR on an HDR screen and tone-maps it on a normal one
        val ranges = "SDR|HDR10|HDR10Plus|HLG|DOVI|DOVIWithHDR10|DOVIWithHDR10Plus|DOVIWithHLG|DOVIWithSDR|DOVIWithEL|DOVIWithELHDR10Plus"
        val codecProfiles = JSONArray()
            .put(JSONObject().put("Type", "Video").put("Codec", "hevc,h265,av1,vp9").put("Conditions", JSONArray()
                .put(JSONObject().put("Condition", "EqualsAny").put("Property", "VideoRangeType")
                    .put("Value", ranges).put("IsRequired", false))))

        return JSONObject()
            .put("Name", "PHOENIXA")
            .put("MaxStreamingBitrate", 200_000_000)
            .put("MaxStaticBitrate", 200_000_000)
            .put("MusicStreamingTranscodingBitrate", 320_000)
            .put("DirectPlayProfiles", directPlay)
            .put("TranscodingProfiles", transcoding)
            .put("SubtitleProfiles", subs)
            .put("ContainerProfiles", JSONArray())
            .put("CodecProfiles", codecProfiles)
    }
}
