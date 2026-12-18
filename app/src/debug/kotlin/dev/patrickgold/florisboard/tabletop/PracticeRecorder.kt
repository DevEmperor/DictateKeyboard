package dev.patrickgold.florisboard.tabletop

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.roundToInt

/**
 * Main-thread API. Call [stop] to finish the session; this recorder stops accepting frames at 15 s
 * even if the caller's stop timer is late. [close] discards any session not delivered to the caller.
 *
 * ZIP v1: `capture.json` contains `version`, `prompt` (not ground truth), and an ordered `frames`
 * array. Each record names its JPEG (`image`, under `frames/`) and stores the original `timeMs`,
 * unordered `hands` (MediaPipe-order `[x,y,z]` points, non-finite values as null), and nullable
 * predicted `key`. JPEGs preserve the input orientation and are downscaled to a 640 px long edge.
 * Frames can be omitted under queue or size pressure, so consumers should use the timestamps.
 */
class PracticeRecorder internal constructor(
    private val directory: () -> File,
    private val postToMain: (() -> Unit) -> Unit,
    private val elapsedRealtime: () -> Long,
) : Closeable {
    constructor(context: Context) : this(
        captureDirectory(context.applicationContext),
        mainDispatcher(),
        SystemClock::elapsedRealtime,
    )

    private val worker = Executors.newSingleThreadExecutor { Thread(it, "TabletopPractice") }
    private var active: Session? = null
    private var closed = false

    /** Starts one session; no-op while another session is recording or finishing, or after close. */
    fun start(prompt: String) {
        if (closed || active != null) return
        val session = Session(prompt, elapsedRealtime())
        active = session
        worker.execute {
            val result = try {
                Result.success(writeCapture(session))
            } catch (e: Exception) {
                Result.failure(e)
            }
            postToMain {
                if (active === session) {
                    session.queue.clear()
                    session.result = result
                    deliver(session)
                }
            }
        }
    }

    /** The displayed bitmap is held by reference: do not mutate, reuse or recycle it. */
    fun append(bitmap: Bitmap, frame: HandsFrame, key: Char?) {
        append(frame, key) { writeJpeg(bitmap, it) }
    }

    internal fun append(frame: HandsFrame, key: Char?, encodeJpeg: (OutputStream) -> Boolean) {
        val session = active ?: return
        if (session.callback != null || session.result != null || session.accepted >= MAX_FRAMES ||
            elapsedRealtime() - session.startedAtMs >= MAX_DURATION_MS ||
            session.queue.remainingCapacity() <= 1
        ) return
        if (frame.hands.size > 2 || frame.hands.any { it.size != 21 }) return
        val snapshot = frame.copy(hands = frame.hands.map { it.toList() })
        if (session.queue.offer(Frame(snapshot, key, encodeJpeg))) session.accepted++
    }

    /** Delivers a file or error on the main thread, unless the recorder is closed first. */
    fun stop(onResult: (Result<File>) -> Unit) {
        if (closed) return
        val session = active
        if (session == null || session.callback != null) {
            postToMain {
                if (!closed) onResult(Result.failure(IllegalStateException("No practice session to stop")))
            }
            return
        }
        session.callback = onResult
        if (session.result == null) {
            session.queue.offer(Finish) // append always reserves one queue slot for this marker.
        } else {
            postToMain { deliver(session) }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        val session = active
        active = null
        if (session != null) {
            session.cancelled = true
            session.callback = null
            session.queue.clear()
            session.queue.offer(Finish) // wake the writer if it was waiting for a frame
            worker.execute { session.completedFile?.delete() }
        }
        worker.shutdown()
    }

    private fun deliver(session: Session) {
        if (active !== session) return
        val callback = session.callback ?: return
        val result = session.result ?: return
        active = null
        callback(result)
    }

    private fun writeCapture(session: Session): File {
        if (session.cancelled) throw CancellationException()
        if (session.prompt.length > MAX_PROMPT_LENGTH) throw IOException("Practice prompt is too long")
        val dir = directory()
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
            throw IOException("Could not create practice cache directory")
        }
        // Also sweep abandoned files after a process death, when the expiry callback was lost.
        dir.listFiles()?.filter { it.name.startsWith("practice-") &&
            System.currentTimeMillis() - it.lastModified() > SHARE_TTL_MS
        }?.forEach { it.delete() }
        val temp = File.createTempFile("practice-", ".part", dir)
        try {
            ZipOutputStream(temp.outputStream().buffered()).use { zip ->
                zip.setLevel(Deflater.BEST_SPEED)
                val records = mutableListOf<JsonObject>()
                var remainingBytes = MAX_JPEG_BYTES
                while (!session.cancelled) {
                    val next = session.queue.take()
                    if (next !is Frame || session.cancelled) break
                    if (remainingBytes == 0) continue
                    val jpeg = ByteArrayOutputStream()
                    if (!next.encodeJpeg(jpeg)) throw IOException("Could not encode practice JPEG")
                    if (session.cancelled) break
                    if (jpeg.size() > remainingBytes) {
                        remainingBytes = 0
                        continue
                    }
                    val entry = "frames/${records.size}-${next.landmarks.timeMs}.jpg"
                    zip.putNextEntry(ZipEntry(entry))
                    jpeg.writeTo(zip)
                    zip.closeEntry()
                    records += next.metadata(entry)
                    remainingBytes -= jpeg.size()
                }
                if (session.cancelled) throw CancellationException()
                val metadata = buildJsonObject {
                    put("version", 1)
                    put("prompt", session.prompt)
                    put("frames", JsonArray(records))
                }
                zip.putNextEntry(ZipEntry("capture.json"))
                zip.write(metadata.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            if (session.cancelled) throw CancellationException()
            val file = File(dir, temp.nameWithoutExtension + ".zip")
            if (!temp.renameTo(file)) throw IOException("Could not finish practice archive")
            session.completedFile = file
            return file
        } finally {
            temp.delete()
        }
    }

    private class Session(val prompt: String, val startedAtMs: Long) {
        // The queue and cancellation are shared. The writer owns completedFile; the main thread
        // owns admission and callback state.
        val queue = ArrayBlockingQueue<Work>(QUEUE_FRAMES + 1)
        var accepted = 0
        var callback: ((Result<File>) -> Unit)? = null
        var result: Result<File>? = null
        @Volatile
        var cancelled = false
        var completedFile: File? = null
    }

    private sealed interface Work
    private data object Finish : Work
    private class Frame(
        val landmarks: HandsFrame,
        val key: Char?,
        val encodeJpeg: (OutputStream) -> Boolean,
    ) : Work {
        fun metadata(image: String) = buildJsonObject {
            put("image", image)
            put("timeMs", landmarks.timeMs)
            put("key", key?.let { JsonPrimitive(it.toString()) } ?: JsonNull)
            put("hands", JsonArray(landmarks.hands.map { hand ->
                JsonArray(hand.map { p -> JsonArray(listOf(p.x.json(), p.y.json(), p.z.json())) })
            }))
        }
    }

    private companion object {
        const val QUEUE_FRAMES = 3
        const val MAX_DURATION_MS = 15_000L
        const val MAX_FRAMES = 450
        const val MAX_JPEG_BYTES = 24 * 1024 * 1024
        const val MAX_PROMPT_LENGTH = 4096
        const val MAX_EDGE = 640

        fun captureDirectory(context: Context): () -> File = { File(context.cacheDir, "tabletop") }

        fun mainDispatcher(): (() -> Unit) -> Unit {
            val handler = Handler(Looper.getMainLooper())
            return { block -> handler.post { block() } }
        }

        fun Float.json() = if (isFinite()) JsonPrimitive(this) else JsonNull

        fun writeJpeg(bitmap: Bitmap, output: OutputStream): Boolean {
            val longEdge = maxOf(bitmap.width, bitmap.height)
            val source = if (longEdge > MAX_EDGE) {
                val scale = MAX_EDGE.toDouble() / longEdge
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                    (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            return try {
                source.compress(Bitmap.CompressFormat.JPEG, 80, output)
            } finally {
                if (source !== bitmap) source.recycle()
            }
        }
    }
}
