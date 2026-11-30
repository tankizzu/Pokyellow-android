package it.giallotouch.bridge

/**
 * Cammina lungo un percorso premendo le frecce del gioco, un passo alla volta, e controlla in memoria
 * che ogni passo sia avvenuto (circuito chiuso). Alla fine può girarsi verso un bersaglio e premere A.
 * Si ferma subito se il gioco prende il controllo (scena, lotta, testo) o se un passo non riesce:
 * le collisioni le decide sempre il gioco.
 */
class WalkExecutor(private val maxFramesPerStep: Int = 50) {
    private enum class Phase { IDLE, WALK, SETTLE, TURN, PAUSE, PRESS_A }

    data class Position(val map: Int, val x: Int, val y: Int)

    private var phase = Phase.IDLE
    private val steps = ArrayDeque<MapGrid.Dir>()
    private var face: MapGrid.Dir? = null
    private var stepStart: Position? = null
    private var counter = 0

    val busy: Boolean get() = phase != Phase.IDLE

    /** Indici (nel percorso rimasto) dove comincia un salto di sporgenza: due passi uguali, comandi bloccati in aria (D-126). */
    private val jumps = HashSet<Int>()
    private var done = 0

    fun start(path: List<MapGrid.Dir>, faceAtEnd: MapGrid.Dir?, jumpStarts: Set<Int> = emptySet()) {
        steps.clear(); steps.addAll(path)
        jumps.clear(); jumps.addAll(jumpStarts); done = 0
        face = faceAtEnd
        stepStart = null
        counter = 0
        phase = if (steps.isNotEmpty()) Phase.WALK else if (face != null) Phase.TURN else Phase.IDLE
    }

    fun cancel() { phase = Phase.IDLE; steps.clear() }

    /** Una chiamata per fotogramma. [gameBusy] = scena, lotta, testo o menu in corso. */
    fun step(pos: Position, gameBusy: Boolean): Int {
        if (phase == Phase.IDLE) return 0
        val jumping = phase == Phase.WALK && done in jumps
        if (gameBusy && !jumping) { cancel(); return 0 }
        return when (phase) {
            Phase.WALK -> {
                val start = stepStart ?: pos.also { stepStart = it; counter = 0 }
                if (pos != start) {
                    if (pos.map != start.map) { cancel(); return 0 }   // porta o scala: si è cambiato luogo
                    // in un salto si aspetta di essere atterrati, due passi più in là
                    val need = if (jumping) 2 else 1
                    if (Math.abs(pos.x - start.x) + Math.abs(pos.y - start.y) < need) { if (++counter > maxFramesPerStep * 2) cancel(); return 0 }
                    repeat(need) { steps.removeFirst() }
                    done += need
                    stepStart = null
                    if (steps.isEmpty()) { phase = if (face != null) Phase.SETTLE else Phase.IDLE; counter = 0; return 0 }
                    return if (gameBusy) 0 else step(pos, gameBusy)
                }
                if (++counter > (if (jumping) maxFramesPerStep * 2 else maxFramesPerStep)) { cancel(); return 0 }  // passo non riuscito: ci si ferma
                if (jumping && gameBusy) 0 else steps.first().key
            }
            Phase.SETTLE -> { if (++counter >= 18) { phase = Phase.TURN; counter = 0 }; 0 }
            Phase.TURN -> { if (++counter >= 4) { phase = Phase.PAUSE; counter = 0 }; face!!.key }
            Phase.PAUSE -> { if (++counter >= 8) { phase = Phase.PRESS_A; counter = 0 }; 0 }
            Phase.PRESS_A -> { if (++counter >= 4) { phase = Phase.IDLE }; Keys.A }
            Phase.IDLE -> 0
        }
    }
}
