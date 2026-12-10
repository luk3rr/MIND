/*
 * Filename: FileTransfers.kt
 * Created on: December 8, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val BYTES_PER_MB = 1024L * 1024L

/** A file larger than this does not come by itself: only when the person asks for it. */
const val AUTO_FILE_LIMIT_BYTES = 200L * BYTES_PER_MB

/** What a download must leave free on the disk. */
const val FREE_RESERVE_BYTES = 1024L * BYTES_PER_MB

/** How often, in bytes, the progress of a download is told. */
private const val PROGRESS_STEP = 512L * 1024L

private const val NOT_MATCHING = "O arquivo recebido não confere com o original e foi descartado"
private const val NO_SOURCE = "Nenhum aparelho com este arquivo respondeu. O download continua quando um deles aparecer"

/** Where the bytes of a file being fetched go: a part that grows and becomes the file once it is checked. */
interface FileTarget {
    /** How many bytes of the file are here already. */
    suspend fun partLength(): Long

    /** Opens the part to add bytes at its end. */
    suspend fun append(): Incoming

    /** Checks the whole part against the hash and puts it in place; `false`, and the part is gone, when it differs. */
    suspend fun finish(): Boolean

    /** Throws the part away. */
    suspend fun discard()

    /** The bytes free on the disk the file goes to. */
    suspend fun free(): Long
}

/** A device that may have a file, and how to read it from a byte on. Failures are exceptions. */
class FileSource(val deviceId: String, val name: String, val read: suspend (from: Long, sink: ByteSink) -> Unit)

/**
 * A file to fetch. [key] tells it apart in the queue and in the screens; [group] is what it belongs to (a workspace),
 * so the files of a group can be set all at once. [hash] and [size] are what the file must be.
 */
class FileJob(
    val key: String,
    val group: String,
    val label: String,
    val hash: String,
    val size: Long,
    val sources: List<FileSource>,
    val target: FileTarget,
    /** Where the file belongs, as the person knows it (the name of the workspace). */
    val place: String = "",
    /** Whether the file comes whatever its size, because the person already asked for it. */
    val unlimited: Boolean = false,
)

/** Where a file of the queue is. */
enum class FileStage {
    /** Waiting for its turn. */
    QUEUED,

    /** Arriving now. */
    FETCHING,

    /** Larger than the limit: it comes only when the person asks. */
    TOO_LARGE,

    /** Fetching it would leave less than the reserve free. */
    NO_SPACE,

    /** No device that has it answered; it is tried again on the next exchange. */
    WAITING,

    /** What arrived did not match it; it is tried again on the next exchange or when the person asks. */
    FAILED,
}

/** A file of the queue as the screens show it. [done] bytes are here; [from] is the device it is coming from. */
data class FileState(
    val key: String,
    val group: String,
    val label: String,
    val size: Long,
    val stage: FileStage,
    val done: Long = 0,
    val from: String? = null,
    val reason: String? = null,
    val place: String = "",
)

/** The queue of files: each one that is not here yet, in the order they are fetched, and whether it is moving. */
data class FilesStatus(val active: Boolean = false, val files: List<FileState> = emptyList()) {
    val current: FileState? get() = files.firstOrNull { it.stage == FileStage.FETCHING }
}

/**
 * Fetches files one at a time, in the background: each from the first of its sources that has it, going on from the
 * bytes already here, checked against its hash before it takes its place. A file larger than [autoLimit] waits for
 * the person to ask for it; none is fetched when it would leave less than [reserve] free. Nothing is kept on disk
 * about the queue: the caller sets it again from what is missing (a part on disk is picked up by its hash).
 */
@Suppress("TooManyFunctions") // what the queue offers, and the steps of one download
class FileTransfers(
    private val scope: CoroutineScope,
    private val autoLimit: Long = AUTO_FILE_LIMIT_BYTES,
    private val reserve: Long = FREE_RESERVE_BYTES,
) {
    private val lock = Mutex()
    private val jobs = LinkedHashMap<String, FileJob>()
    private val states = mutableMapOf<String, FileState>()
    private val asked = mutableSetOf<String>()
    private var paused = true
    private var worker: Job? = null
    private var running: String? = null
    private val mutableStatus = MutableStateFlow(FilesStatus())

    val status: StateFlow<FilesStatus> = mutableStatus

    /**
     * Makes [wanted] the files of [group]. A file no longer wanted leaves the queue (its download stops and its part is
     * thrown away); one that waited, failed or had no space is tried again.
     */
    suspend fun put(group: String, wanted: List<FileJob>) {
        val gone = mutableListOf<FileJob>()
        val replaced = mutableListOf<FileJob>()
        lock.withLock {
            val keys = wanted.map { it.key }.toSet()
            jobs.values.filter { it.group == group && it.key !in keys }.forEach { job ->
                gone += job
                jobs.remove(job.key)
                states.remove(job.key)
                asked.remove(job.key)
            }
            for (job in wanted) {
                val before = jobs[job.key]
                // The same file keeps its place and, while it arrives, its download; otherwise it takes the new
                // sources (the devices around now).
                if (before != null && before.hash == job.hash && before.size == job.size) {
                    if (job.key != running) {
                        jobs[job.key] = job
                        states[job.key]?.let { states[job.key] = it.queued() }
                    }
                    continue
                }
                before?.let { replaced += it }
                jobs[job.key] = job
                states[job.key] = job.state(FileStage.QUEUED)
            }
            publish()
        }
        if ((gone + replaced).any { it.key == running }) restart()
        gone.forEach { runCatching { it.target.discard() } }
        kick()
    }

    /** The person asks for the file [key]: it goes first and comes even when it is larger than the limit. */
    suspend fun ask(key: String) {
        lock.withLock {
            if (key !in jobs) return
            asked += key
            moveFirst(key)
            states[key]?.takeIf { it.stage != FileStage.FETCHING }?.let { states[key] = it.queued() }
            publish()
        }
        kick()
    }

    /** The file [key] goes first, when it is in the queue and may come by itself. */
    suspend fun first(key: String) {
        lock.withLock {
            if (key !in jobs) return
            moveFirst(key)
            publish()
        }
        kick()
    }

    /** Stops fetching; the file arriving keeps what came and goes on from there after [resume]. */
    suspend fun pause() {
        lock.withLock {
            paused = true
            publish()
        }
        worker?.cancel()
    }

    suspend fun resume() {
        lock.withLock {
            paused = false
            publish()
        }
        kick()
    }

    /** Forgets the whole queue (synchronization was turned off). Parts on disk stay for later. */
    suspend fun clear() {
        pause()
        lock.withLock {
            jobs.clear()
            states.clear()
            asked.clear()
            publish()
        }
    }

    private fun FileJob.state(stage: FileStage, done: Long = 0, from: String? = null, why: String? = null) =
        FileState(key, group, label, size, stage, done, from, why, place)

    private fun FileState.queued() = copy(stage = FileStage.QUEUED, reason = null, from = null)

    private fun moveFirst(key: String) {
        val job = jobs.remove(key) ?: return
        val rest = jobs.toMap()
        jobs.clear()
        jobs[key] = job
        jobs.putAll(rest)
    }

    private fun publish() {
        val ordered = jobs.keys.mapNotNull { states[it] }
        mutableStatus.value = FilesStatus(!paused && running != null, ordered)
    }

    private suspend fun restart() {
        worker?.cancel()
        worker?.join()
        kick()
    }

    private suspend fun kick() {
        lock.withLock {
            if (paused || worker?.isActive == true) return
            worker = scope.launch { work() }
        }
    }

    private suspend fun work() {
        while (true) {
            val job = lock.withLock {
                if (paused) return
                jobs.values.firstOrNull { states[it.key]?.stage == FileStage.QUEUED }?.also { running = it.key }
            } ?: return
            try {
                fetch(job)
            } catch (cancel: CancellationException) {
                lock.withLock {
                    states[job.key]?.let { states[job.key] = it.queued() }
                    running = null
                    publish()
                }
                throw cancel
            }
            lock.withLock {
                running = null
                publish()
            }
        }
    }

    private suspend fun set(job: FileJob, stage: FileStage, done: Long = 0, from: String? = null, why: String? = null) {
        lock.withLock {
            if (jobs[job.key] !== job) return
            states[job.key] = job.state(stage, done, from, why)
            publish()
        }
    }

    private suspend fun fetch(job: FileJob) {
        val manual = job.unlimited || lock.withLock { job.key in asked }
        if (job.size > autoLimit && !manual) return set(job, FileStage.TOO_LARGE)
        var have = job.target.partLength()
        if (have > job.size) {
            job.target.discard()
            have = 0
        }
        if (job.target.free() - (job.size - have) < reserve) return set(job, FileStage.NO_SPACE, have)
        for (source in job.sources) {
            if (have >= job.size) break
            set(job, FileStage.FETCHING, have, source.name)
            have = fetchFrom(job, source, have)
        }
        when {
            have < job.size -> set(job, FileStage.WAITING, have, why = NO_SOURCE)

            job.target.finish() -> lock.withLock {
                if (jobs[job.key] === job) {
                    jobs.remove(job.key)
                    states.remove(job.key)
                    asked.remove(job.key)
                }
            }

            else -> set(job, FileStage.FAILED, why = NOT_MATCHING)
        }
    }

    /** Reads what [source] has of the file from [have] on; answers how many bytes are here afterwards. */
    private suspend fun fetchFrom(job: FileJob, source: FileSource, have: Long): Long {
        var told = have
        try {
            job.target.append().use { part ->
                var arrived = have
                source.read(
                    have,
                    object : ByteSink {
                        override fun write(bytes: ByteArray, offset: Int, length: Int) {
                            part.write(bytes, offset, length)
                            arrived += length
                            if (arrived - told >= PROGRESS_STEP) {
                                told = arrived
                                progress(job, arrived, source.name)
                            }
                        }
                    },
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception) {
            // The device does not have it, or the connection fell: the next source goes on from what arrived.
        }
        return job.target.partLength()
    }

    /** Tells the bytes that arrived without waiting for the lock: a write must not block on the screens. */
    private fun progress(job: FileJob, done: Long, from: String) {
        if (lock.tryLock()) {
            try {
                if (jobs[job.key] === job) {
                    states[job.key] = job.state(FileStage.FETCHING, done, from)
                    publish()
                }
            } finally {
                lock.unlock()
            }
        }
    }
}
