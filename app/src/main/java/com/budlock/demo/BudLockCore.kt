package com.budlock.demo

/** Same rules as core/budlock.c in the BudLock repo, written in Kotlin. */
enum class BlResult { OK, WRONG, BLOCKED, BUSY, EXPIRED, INSECURE, RATE_LIMITED, ERROR, NO_REQUEST }

class BudLockCore(
    private val random32: () -> Long?,          // 0 .. 2^32-1
    private val speakCode: (String) -> Boolean, // audio only, never shown on a screen
    private val switchTo: (String) -> Boolean,
) {
    companion object {
        const val CODE_LEN = 6
        const val TTL_MS = 30_000L
        const val MAX_TRIES = 3
        const val BLOCK_MS = 600_000L
        const val WINDOW_MS = 600_000L
        const val MAX_REQUESTS = 5
        const val BLOCK_SLOTS = 8
    }

    private var pending = false
    private var who = ""
    private var code = ""
    private var expires = 0L
    private var tries = 0
    private var windowStart = 0L
    private var requests = 0
    private val blockedId = arrayOfNulls<String>(BLOCK_SLOTS)
    private val blockedUntil = LongArray(BLOCK_SLOTS)

    private fun clear() {
        code = ""
        pending = false
    }

    private fun isBlocked(id: String, now: Long): Boolean {
        for (i in 0 until BLOCK_SLOTS) {
            if (blockedUntil[i] > now && blockedId[i] == id) return true
        }
        return false
    }

    private fun block(id: String, now: Long) {
        var slot = 0 // reuse the entry that ends soonest
        for (i in 1 until BLOCK_SLOTS) {
            if (blockedUntil[i] < blockedUntil[slot]) slot = i
        }
        blockedId[slot] = id
        blockedUntil[slot] = now + BLOCK_MS
    }

    private fun makeCode(): Boolean {
        val limit = 4_294_967_295L - 4_294_967_295L % 1_000_000L // no modulo bias
        for (n in 0 until 16) {
            val r = random32() ?: return false
            if (r >= limit) continue
            code = (r % 1_000_000L).toString().padStart(CODE_LEN, '0')
            return true
        }
        return false
    }

    fun request(id: String, encrypted: Boolean, now: Long): BlResult {
        if (!encrypted) return BlResult.INSECURE
        if (isBlocked(id, now)) return BlResult.BLOCKED
        if (pending && now < expires) return BlResult.BUSY
        clear()
        if (now - windowStart >= WINDOW_MS) {
            windowStart = now
            requests = 0
        }
        if (requests >= MAX_REQUESTS) return BlResult.RATE_LIMITED
        requests++
        if (!makeCode() || !speakCode(code)) {
            clear()
            return BlResult.ERROR
        }
        who = id
        expires = now + TTL_MS
        tries = 0
        pending = true
        return BlResult.OK
    }

    fun submit(id: String, input: String?, encrypted: Boolean, now: Long): BlResult {
        if (!encrypted) return BlResult.INSECURE
        if (isBlocked(id, now)) return BlResult.BLOCKED
        // A phone with no open request is ignored completely: nothing changes.
        if (!pending || who != id) return BlResult.NO_REQUEST
        if (now >= expires) {
            clear()
            return BlResult.EXPIRED
        }
        var diff = 1
        if (input != null && input.length == CODE_LEN) { // constant-time compare
            diff = 0
            for (i in 0 until CODE_LEN) diff = diff or (input[i].code xor code[i].code)
        }
        if (diff != 0) {
            tries++
            if (tries < MAX_TRIES) return BlResult.WRONG
            block(id, now)
            clear()
            return BlResult.BLOCKED
        }
        clear() // one use only
        return if (switchTo(id)) BlResult.OK else BlResult.ERROR
    }
}
