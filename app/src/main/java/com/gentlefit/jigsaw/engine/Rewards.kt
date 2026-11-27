package com.gentlefit.jigsaw.engine

/** Coins earned through play. Coins have no real-money value and cannot be bought. */
object Rewards {
    fun coinsFor(pieceCount: Int, mystery: Boolean): Int {
        val base = when (pieceCount) {
            36 -> 10
            64 -> 15
            100 -> 20
            144 -> 30
            196 -> 40
            256 -> 50
            400 -> 80
            else -> 10
        }
        return if (mystery) base + base / 2 else base
    }

    /**
     * The idempotency key for a completion reward. One reward per puzzle,
     * difficulty and mode — replays, reopening the app and retries after an
     * interruption all produce the same key, and the ledger's unique index
     * rejects the duplicate.
     */
    fun completionKey(puzzleId: String, pieceCount: Int, mystery: Boolean): String =
        "complete:$puzzleId:$pieceCount:${if (mystery) "mystery" else "standard"}"

    fun unlockKey(collectionId: String): String = "unlock:$collectionId"
}
