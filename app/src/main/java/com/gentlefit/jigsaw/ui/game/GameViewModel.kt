package com.gentlefit.jigsaw.ui.game

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gentlefit.jigsaw.AppContainer
import com.gentlefit.jigsaw.data.CompletionReward
import com.gentlefit.jigsaw.data.db.PuzzleEntity
import com.gentlefit.jigsaw.data.settings.BoardBackground
import com.gentlefit.jigsaw.data.settings.Settings
import com.gentlefit.jigsaw.engine.DropResult
import com.gentlefit.jigsaw.engine.JigsawGame
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

sealed interface GameLoad {
    data object Loading : GameLoad
    data class Failed(val message: String) : GameLoad
    data class Ready(
        val puzzle: PuzzleEntity,
        val game: JigsawGame,
        val image: ImageBitmap,
        val graphics: PieceGraphics,
    ) : GameLoad
}

data class UserMessage(val text: String, val id: Long = System.nanoTime())

/**
 * Owns one game. The model is only touched on the main thread; saves are
 * encoded there and written on IO. Placements are saved immediately, loose
 * moves shortly after, and everything once more when the screen stops.
 */
class GameViewModel(
    private val c: AppContainer,
    val puzzleId: String,
    val pieceCount: Int,
    val mystery: Boolean,
) : ViewModel() {

    val load = MutableStateFlow<GameLoad>(GameLoad.Loading)
    val revision = MutableStateFlow(0L)
    val selected = MutableStateFlow<Int?>(null)
    val edgesOnly = MutableStateFlow(false)
    val showPreview = MutableStateFlow(false)
    val message = MutableStateFlow<UserMessage?>(null)
    val completion = MutableStateFlow<CompletionReward?>(null)
    val settings: StateFlow<Settings> = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    private var startedAt = System.currentTimeMillis()
    private val saveMutex = Mutex()
    private var pendingSave: Job? = null
    private var finishing = false

    private val ready get() = load.value as? GameLoad.Ready
    val game: JigsawGame? get() = ready?.game

    init {
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        val puzzle = c.db.puzzles().get(puzzleId)
        if (puzzle == null) {
            load.value = GameLoad.Failed("This puzzle couldn't be found.")
            return
        }
        val unlocked = c.progress.observeUnlockedIds().first()
        if (c.progress.isLocked(puzzle, unlocked)) {
            load.value = GameLoad.Failed("Unlock this bonus collection with coins to play it.")
            return
        }
        val bitmap = try {
            c.images.puzzleBitmap(puzzle, maxPx = if (pieceCount >= 196) 2048 else 1600)
        } catch (e: Exception) {
            load.value = GameLoad.Failed(e.message ?: "The picture couldn't be opened.")
            return
        }
        val save = c.progress.loadSave(puzzleId, pieceCount, mystery)
        val restored = save?.takeIf { it.completedAt == null }?.let { s ->
            runCatching { JigsawGame.decode(s.state).also { it.validate() } }.getOrNull()
                ?.takeIf { it.pieceCount == pieceCount }
        }
        val game = restored ?: JigsawGame.newGame(pieceCount, Random.nextLong())
        startedAt = if (restored != null) save?.startedAt ?: System.currentTimeMillis() else System.currentTimeMillis()
        load.value = GameLoad.Ready(puzzle, game, bitmap.asImageBitmap(), PieceGraphics(game.layout))
        // Persist straight away so the cut and the original shuffle survive even
        // if the app is closed before the first move.
        if (restored == null) saveNow()
        bump()
        if (game.isComplete) finish() // e.g. the app closed during the last save
    }

    private fun bump() {
        revision.value = game?.revision ?: 0
    }

    // ------------------------------------------------------------ actions

    fun select(id: Int?) {
        selected.value = if (selected.value == id) null else id
    }

    /** A piece released on the board with its cell top-left at (bx, by). */
    fun drop(id: Int, bx: Float, by: Float) {
        val g = game ?: return
        when (g.dropAt(id, bx, by)) {
            DropResult.Placed -> onPlaced(id)
            DropResult.Loose -> {
                g.bringToFront(id)
                scheduleSave()
            }
            DropResult.Ignored -> Unit
        }
        bump()
    }

    /** Tap-to-place: put the selected piece on a cell. */
    fun tapCell(row: Int, col: Int) {
        val g = game ?: return
        val id = selected.value ?: return
        if (g.isPlaced(id)) {
            selected.value = null
            return
        }
        if (g.tryPlaceAtCell(id, row, col)) onPlaced(id)
        else say("Not quite — that piece belongs somewhere else. Try another spot.")
        bump()
    }

    fun returnToTray(id: Int) {
        game?.returnToTray(id)
        scheduleSave()
        bump()
    }

    fun gatherLoose() {
        val n = game?.returnAllLooseToTray() ?: 0
        say(if (n == 0) "All pieces are already in the tray." else "Moved $n pieces back to the tray.")
        scheduleSave()
        bump()
    }

    fun bringToFront(id: Int) {
        game?.bringToFront(id)
        bump()
    }

    fun hint() {
        val g = game ?: return
        val id = g.hint(selected.value) ?: return
        say("A piece has been placed for you.")
        onPlaced(id)
        bump()
    }

    fun undo() {
        val g = game ?: return
        val id = g.undo()
        if (id == null) say("Nothing to undo.") else {
            say("Last placement undone.")
            saveNow()
        }
        bump()
    }

    fun toggleEdges() {
        edgesOnly.value = !edgesOnly.value
    }

    fun setPreview(show: Boolean) {
        // Mystery mode never shows the picture before completion.
        showPreview.value = show && !mystery
    }

    fun setBackground(b: BoardBackground) = viewModelScope.launch { c.settings.setBackground(b) }

    fun clearMessage(m: UserMessage) {
        if (message.value?.id == m.id) message.value = null
    }

    private fun say(text: String) {
        message.value = UserMessage(text)
    }

    private fun onPlaced(id: Int) {
        if (selected.value == id) selected.value = null
        val s = settings.value
        c.feedback.snap(s.soundOn, s.vibrationOn)
        if (game?.isComplete == true) finish() else saveNow()
    }

    private fun finish() {
        val r = ready ?: return
        if (finishing) return
        finishing = true
        val s = settings.value
        c.feedback.complete(s.soundOn, s.vibrationOn)
        viewModelScope.launch {
            pendingSave?.cancel()
            // Completion + reward are one transaction keyed per puzzle/size/mode.
            val result = runCatching {
                saveMutex.withLock { c.progress.complete(r.puzzle, r.game, mystery, startedAt) }
            }
            result.onFailure {
                // Keep the finished board so reopening the puzzle retries the
                // (idempotent) reward instead of losing the last piece.
                runCatching {
                    c.progress.save(puzzleId, pieceCount, mystery, r.game.encode(), r.game.placedCount, startedAt)
                }
                say("Finished! Your reward couldn't be saved just now — reopen this puzzle to collect it.")
            }
            completion.value = result.getOrElse { CompletionReward(0, 0) }
        }
    }

    // ------------------------------------------------------------ saving

    private fun scheduleSave() {
        pendingSave?.cancel()
        pendingSave = viewModelScope.launch {
            delay(500)
            persist(snapshot() ?: return@launch)
        }
    }

    fun saveNow() {
        if (completion.value != null || finishing) return
        val snap = snapshot() ?: return
        pendingSave?.cancel()
        viewModelScope.launch { persist(snap) }
    }

    private data class Snapshot(val state: String, val placed: Int)

    private fun snapshot(): Snapshot? = game?.let { Snapshot(it.encode(), it.placedCount) }

    private suspend fun persist(s: Snapshot) = saveMutex.withLock {
        if (finishing) return@withLock
        c.progress.save(puzzleId, pieceCount, mystery, s.state, s.placed, startedAt)
    }

    override fun onCleared() {
        // Final save on an app-wide scope: viewModelScope is already cancelled.
        if (!finishing) {
            val snap = snapshot()
            if (snap != null) {
                c.appScope.launch {
                    c.progress.save(puzzleId, pieceCount, mystery, snap.state, snap.placed, startedAt)
                }
            }
        }
        super.onCleared()
    }
}
