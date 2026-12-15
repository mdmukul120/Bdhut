package com.example.ui.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.IndexSeekMap
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import kotlin.math.roundToLong

internal data class MkvClusterIndex(
    val positions: LongArray,
    val timesUs: LongArray,
    val durationUs: Long
)

/**
 * Lightweight EBML/Matroska Cluster indexer for MKV files whose Cues are missing,
 * incomplete, or placed after an interrupted download — enabling instant VLC-style
 * seeking and timeline scrubbing across the full video.
 */
internal object MkvClusterIndexer {

    private const val ID_EBML = 0x1A45DFA3L
    private const val ID_SEGMENT = 0x18538067L
    private const val ID_INFO = 0x1549A966L
    private const val ID_TIMECODE_SCALE = 0x2AD7B1L
    private const val ID_DURATION = 0x4489L
    private const val ID_CLUSTER = 0x1F43B675L
    private const val ID_CLUSTER_TIMECODE = 0xE7L

    fun resolveLocalFile(uriString: String?): File? {
        if (uriString.isNullOrBlank()) return null
        val trimmed = uriString.trim()
        val path = when {
            trimmed.startsWith("file://", ignoreCase = true) -> Uri.parse(trimmed).path
            trimmed.startsWith("/") -> trimmed
            else -> null
        } ?: return null
        return File(path).takeIf { it.exists() && it.isFile && it.length() > 64L }
    }

    fun buildClusterIndex(file: File): MkvClusterIndex? {
        if (!file.exists() || !file.isFile || file.length() < 64L) return null
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val fileLength = raf.length()
                val header = readElementHeader(raf, 0L, fileLength) ?: return null
                if (header.id != ID_EBML) return null

                var pos = if (header.dataSize >= 0L) header.dataOffset + header.dataSize else 0L
                if (pos <= 0L || pos >= fileLength) {
                    pos = findSignature(raf, 0L, minOf(fileLength, 1024L * 1024L), byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67))
                        ?: return null
                }

                // Locate Segment (0x18538067)
                var segmentEnd = fileLength
                var cursor = pos
                var foundSegment = false
                while (cursor < fileLength - 8L) {
                    val el = readElementHeader(raf, cursor, fileLength) ?: break
                    if (el.id == ID_SEGMENT) {
                        foundSegment = true
                        cursor = el.dataOffset
                        if (el.dataSize > 0L) {
                            segmentEnd = minOf(fileLength, el.dataOffset + el.dataSize)
                        }
                        break
                    }
                    if (el.dataSize <= 0L) break
                    cursor = el.dataOffset + el.dataSize
                }
                if (!foundSegment) return null

                var timecodeScaleNs = 1_000_000L
                var durationUs = C.TIME_UNSET
                val clusterPositions = ArrayList<Long>(1024)
                val clusterTimesUs = ArrayList<Long>(1024)

                while (cursor < segmentEnd - 4L && clusterPositions.size < 25_000) {
                    val el = readElementHeader(raf, cursor, segmentEnd) ?: break
                    when (el.id) {
                        ID_INFO -> {
                            if (el.dataSize in 1L..65_536L) {
                                val (scale, dur) = parseInfoElement(
                                    raf = raf,
                                    start = el.dataOffset,
                                    end = minOf(segmentEnd, el.dataOffset + el.dataSize),
                                    defaultScale = timecodeScaleNs
                                )
                                timecodeScaleNs = scale
                                if (dur > 0L) durationUs = dur
                            }
                            cursor = if (el.dataSize >= 0L) el.dataOffset + el.dataSize else segmentEnd
                        }

                        ID_CLUSTER -> {
                            val clusterTimecode = readClusterTimecode(
                                raf = raf,
                                clusterDataStart = el.dataOffset,
                                maxEnd = minOf(segmentEnd, el.dataOffset + 128L)
                            )
                            if (clusterTimecode != null) {
                                val timeUs = ((clusterTimecode.toDouble() * timecodeScaleNs.toDouble()) / 1000.0).roundToLong()
                                val lastTime = clusterTimesUs.lastOrNull()
                                if (lastTime == null || timeUs >= lastTime) {
                                    clusterPositions.add(cursor)
                                    clusterTimesUs.add(timeUs)
                                }
                            }
                            cursor = if (el.dataSize > 0L) {
                                el.dataOffset + el.dataSize
                            } else {
                                findSignature(
                                    raf = raf,
                                    startOffset = el.dataOffset + 4L,
                                    limitOffset = segmentEnd,
                                    sig = byteArrayOf(0x1F, 0x43, 0xB6.toByte(), 0x75)
                                ) ?: segmentEnd
                            }
                        }

                        else -> {
                            cursor = if (el.dataSize >= 0L) {
                                el.dataOffset + el.dataSize
                            } else {
                                findSignature(
                                    raf = raf,
                                    startOffset = el.dataOffset + 4L,
                                    limitOffset = segmentEnd,
                                    sig = byteArrayOf(0x1F, 0x43, 0xB6.toByte(), 0x75)
                                ) ?: segmentEnd
                            }
                        }
                    }
                }

                if (clusterPositions.size < 2) return null
                val computedDuration = if (durationUs > 0L && durationUs != C.TIME_UNSET) {
                    durationUs
                } else {
                    (clusterTimesUs.last() + 2_000_000L).coerceAtLeast(1L)
                }

                MkvClusterIndex(
                    positions = clusterPositions.toLongArray(),
                    timesUs = clusterTimesUs.toLongArray(),
                    durationUs = computedDuration
                )
            }
        }.getOrNull()
    }

    private data class EbmlHeader(
        val id: Long,
        val dataOffset: Long,
        val dataSize: Long
    )

    private fun readElementHeader(raf: RandomAccessFile, offset: Long, limit: Long): EbmlHeader? {
        if (offset < 0L || offset >= limit) return null
        raf.seek(offset)
        val idByte = raf.read()
        if (idByte <= 0) return null
        val idLen = vintLength(idByte)
        if (idLen < 1 || idLen > 4 || offset + idLen >= limit) return null

        var id = idByte.toLong()
        for (i in 1 until idLen) {
            val b = raf.read()
            if (b < 0) return null
            id = (id shl 8) or b.toLong()
        }

        val sizeFirst = raf.read()
        if (sizeFirst <= 0) return null
        val sizeLen = vintLength(sizeFirst)
        if (sizeLen < 1 || sizeLen > 8 || offset + idLen + sizeLen > limit) return null

        val mask = (0x80 shr (sizeLen - 1)) - 1
        var size = (sizeFirst and mask).toLong()
        var allOnes = (sizeFirst and mask) == mask
        for (i in 1 until sizeLen) {
            val b = raf.read()
            if (b < 0) return null
            if (b != 0xFF) allOnes = false
            size = (size shl 8) or b.toLong()
        }

        val resolvedSize = if (allOnes) -1L else size
        return EbmlHeader(
            id = id,
            dataOffset = offset + idLen + sizeLen,
            dataSize = resolvedSize
        )
    }

    private fun parseInfoElement(
        raf: RandomAccessFile,
        start: Long,
        end: Long,
        defaultScale: Long
    ): Pair<Long, Long> {
        var scale = defaultScale
        var rawDuration: Double? = null
        var cursor = start
        while (cursor < end - 3L) {
            val child = readElementHeader(raf, cursor, end) ?: break
            if (child.dataSize < 0L) break
            when (child.id) {
                ID_TIMECODE_SCALE -> {
                    if (child.dataSize in 1L..8L && child.dataOffset + child.dataSize <= end) {
                        scale = readUnsignedInt(raf, child.dataOffset, child.dataSize.toInt()).coerceAtLeast(1L)
                    }
                }
                ID_DURATION -> {
                    if (child.dataOffset + child.dataSize <= end) {
                        val buf = ByteArray(child.dataSize.toInt())
                        raf.seek(child.dataOffset)
                        raf.readFully(buf)
                        rawDuration = when (buf.size) {
                            4 -> ByteBuffer.wrap(buf).float.toDouble()
                            8 -> ByteBuffer.wrap(buf).double
                            else -> null
                        }
                    }
                }
            }
            cursor = child.dataOffset + child.dataSize
        }
        val durationUs = if (rawDuration != null && rawDuration > 0.0) {
            ((rawDuration * scale.toDouble()) / 1000.0).roundToLong()
        } else {
            C.TIME_UNSET
        }
        return scale to durationUs
    }

    private fun readClusterTimecode(raf: RandomAccessFile, clusterDataStart: Long, maxEnd: Long): Long? {
        var cursor = clusterDataStart
        while (cursor < maxEnd - 2L) {
            val child = readElementHeader(raf, cursor, maxEnd) ?: return null
            if (child.id == ID_CLUSTER_TIMECODE && child.dataSize in 1L..8L && child.dataOffset + child.dataSize <= maxEnd) {
                return readUnsignedInt(raf, child.dataOffset, child.dataSize.toInt())
            }
            if (child.dataSize <= 0L) return null
            cursor = child.dataOffset + child.dataSize
        }
        return null
    }

    private fun readUnsignedInt(raf: RandomAccessFile, offset: Long, len: Int): Long {
        raf.seek(offset)
        var value = 0L
        repeat(len) {
            val b = raf.read()
            if (b < 0) return value
            value = (value shl 8) or b.toLong()
        }
        return value
    }

    private fun vintLength(firstByte: Int): Int {
        var mask = 0x80
        for (len in 1..8) {
            if ((firstByte and mask) != 0) return len
            mask = mask shr 1
        }
        return 1
    }

    private fun findSignature(
        raf: RandomAccessFile,
        startOffset: Long,
        limitOffset: Long,
        sig: ByteArray
    ): Long? {
        val buf = ByteArray(64 * 1024)
        var pos = startOffset.coerceAtLeast(0L)
        val overlap = sig.size - 1
        while (pos < limitOffset) {
            raf.seek(pos)
            val toRead = minOf(buf.size.toLong(), limitOffset - pos).toInt()
            val read = raf.read(buf, 0, toRead)
            if (read < sig.size) break
            for (i in 0..(read - sig.size)) {
                var match = true
                for (j in sig.indices) {
                    if (buf[i + j] != sig[j]) {
                        match = false
                        break
                    }
                }
                if (match) return pos + i
            }
            pos += (read - overlap).coerceAtLeast(1)
        }
        return null
    }
}

/**
 * Custom ExtractorsFactory that upgrades MatroskaExtractor with Cluster-level seeking
 * when an MKV file/link has missing or corrupted Cues, mirroring VLC's ability to scrub
 * any MKV video smoothly.
 */
@OptIn(UnstableApi::class)
internal class CricPlayExtractorsFactory(
    private val sourceUri: String?
) : ExtractorsFactory {

    private val delegateFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
        .setConstantBitrateSeekingAlwaysEnabled(true)

    override fun createExtractors(): Array<Extractor> {
        return wrapMatroskaExtractors(delegateFactory.createExtractors())
    }

    override fun createExtractors(
        uri: Uri,
        responseHeaders: Map<String, List<String>>
    ): Array<Extractor> {
        val targetUri = uri.toString().ifBlank { sourceUri }
        return wrapMatroskaExtractors(delegateFactory.createExtractors(uri, responseHeaders), targetUri)
    }

    private fun wrapMatroskaExtractors(
        extractors: Array<Extractor>,
        overrideUri: String? = sourceUri
    ): Array<Extractor> {
        return Array(extractors.size) { idx ->
            val ext = extractors[idx]
            if (ext is MatroskaExtractor) {
                SeekableMatroskaExtractor(ext, MkvClusterIndexer.resolveLocalFile(overrideUri))
            } else {
                ext
            }
        }
    }
}

@OptIn(UnstableApi::class)
private class SeekableMatroskaExtractor(
    private val delegate: MatroskaExtractor,
    private val localFile: File?
) : Extractor {

    private var realOutput: ExtractorOutput? = null
    private var pendingClusterSync = false
    private var firstClusterPos = 0L
    private var observedInputLength = C.LENGTH_UNSET.toLong()

    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun init(output: ExtractorOutput) {
        realOutput = output
        val wrappedOutput = object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = output.track(id, type)

            override fun endTracks() = output.endTracks()

            override fun seekMap(seekMap: SeekMap) {
                if (seekMap.isSeekable) {
                    output.seekMap(seekMap)
                    return
                }
                val indexed = localFile?.let { MkvClusterIndexer.buildClusterIndex(it) }
                if (indexed != null && indexed.positions.size >= 2) {
                    firstClusterPos = indexed.positions.first()
                    output.seekMap(
                        IndexSeekMap(
                            indexed.positions,
                            indexed.timesUs,
                            indexed.durationUs
                        )
                    )
                    return
                }
                val totalLength = localFile?.length() ?: observedInputLength
                val durUs = seekMap.durationUs
                if (totalLength > 64L * 1024L && durUs > 0L && durUs != C.TIME_UNSET) {
                    output.seekMap(EstimatedMkvSeekMap(firstClusterPos.coerceAtLeast(4096L), totalLength, durUs))
                } else {
                    output.seekMap(seekMap)
                }
            }
        }
        delegate.init(wrappedOutput)
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (input.length > 0L) {
            observedInputLength = input.length
        }
        if (firstClusterPos == 0L && input.position > 0L) {
            firstClusterPos = input.position
        }
        if (pendingClusterSync) {
            val nextClusterOffset = scanForwardForClusterSignature(input)
            if (nextClusterOffset != null) {
                pendingClusterSync = false
                if (nextClusterOffset != input.position) {
                    seekPosition.position = nextClusterOffset
                    return Extractor.RESULT_SEEK
                }
            } else {
                pendingClusterSync = false
            }
        }
        return delegate.read(input, seekPosition)
    }

    override fun seek(position: Long, timeUs: Long) {
        pendingClusterSync = localFile == null && position > firstClusterPos
        delegate.seek(position, timeUs)
    }

    override fun release() {
        delegate.release()
    }

    override fun getUnderlyingImplementation(): Extractor = delegate

    private fun scanForwardForClusterSignature(input: ExtractorInput): Long? {
        val headerCheck = ByteArray(4)
        if (!input.peekFully(headerCheck, 0, 4, true)) return null
        if (headerCheck[0] == 0x1F.toByte() &&
            headerCheck[1] == 0x43.toByte() &&
            headerCheck[2] == 0xB6.toByte() &&
            headerCheck[3] == 0x75.toByte()
        ) {
            return input.position
        }

        // Scan ahead up to 2MB for the next Matroska Cluster EBML signature (0x1F 43 B6 75)
        val chunk = ByteArray(32 * 1024)
        var scanned = 0
        while (scanned < 2 * 1024 * 1024) {
            val baseOffset = input.position
            val read = input.read(chunk, 0, chunk.size)
            if (read < 4) return null
            for (i in 0..(read - 4)) {
                if (chunk[i] == 0x1F.toByte() &&
                    chunk[i + 1] == 0x43.toByte() &&
                    chunk[i + 2] == 0xB6.toByte() &&
                    chunk[i + 3] == 0x75.toByte()
                ) {
                    return baseOffset + i
                }
            }
            scanned += read
        }
        return null
    }

    private class EstimatedMkvSeekMap(
        private val firstDataByte: Long,
        private val totalBytes: Long,
        private val durationUs: Long
    ) : SeekMap {
        override fun isSeekable(): Boolean = durationUs > 0L && totalBytes > firstDataByte

        override fun getDurationUs(): Long = durationUs

        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
            val clampedTime = timeUs.coerceIn(0L, durationUs)
            val usableBytes = (totalBytes - firstDataByte).coerceAtLeast(1L)
            val pos = firstDataByte + ((clampedTime.toDouble() / durationUs.toDouble()) * usableBytes).toLong()
            return SeekMap.SeekPoints(SeekPoint(clampedTime, pos.coerceIn(firstDataByte, totalBytes - 1L)))
        }
    }
}
