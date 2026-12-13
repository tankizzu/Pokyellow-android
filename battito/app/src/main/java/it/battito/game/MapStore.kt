package it.battito.game

import android.content.Context
import java.io.File

/**
 * Le mappe create dal giocatore, salvate sul telefono (6 posti).
 * Ogni file: prima riga il nome, poi 8 righe di testo dall'alto in basso (stessa legenda di [Level]).
 * La lunghezza è fissa a 768 colonne = 48 battute, così la musica resta a tempo.
 */
class MapStore(context: Context) {
    companion object {
        const val SLOTS = 6
        const val COLS = 768
        const val ROWS = 8

        fun empty(name: String) = Level(name, List(ROWS) { ".".repeat(COLS) })

        fun copyOf(src: Level, name: String) = Level(name, src.rows().map { it.take(COLS).padEnd(COLS, '.') })

        fun slotName(i: Int) = "MAPPA ${i + 1}"
    }

    private val dir = File(context.filesDir, "mappe").apply { mkdirs() }
    private fun file(i: Int) = File(dir, "mappa_$i.txt")

    fun load(i: Int): Level? = try {
        val f = file(i)
        if (!f.exists()) null else {
            val lines = f.readLines()
            if (lines.size < 1 + ROWS) null
            else Level(lines[0].ifBlank { slotName(i) }, lines.subList(1, 1 + ROWS).map { row ->
                String(CharArray(COLS) { x -> row.getOrNull(x)?.takeIf { it in Level.PIECES } ?: '.' })
            })
        }
    } catch (e: Exception) { null }

    fun save(i: Int, level: Level) {
        val tmp = File(dir, "mappa_$i.tmp")
        tmp.writeText((listOf(level.name) + level.rows()).joinToString("\n"))
        if (!tmp.renameTo(file(i))) { file(i).writeText(tmp.readText()); tmp.delete() }
    }

    fun delete(i: Int) { file(i).delete() }
}
