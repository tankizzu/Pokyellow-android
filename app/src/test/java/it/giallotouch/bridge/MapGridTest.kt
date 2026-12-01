package it.giallotouch.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Percorso sulla griglia dei passi: dislivelli delle grotte come nel gioco (D-120). */
class MapGridTest {

    /** Corridoio 3×1: tile 0x20, 0x05, 0x20; tutti calpestabili. */
    private fun corridoio(tileset: Int) =
        MapGrid(3, 1, BooleanArray(3) { true }, emptySet(), intArrayOf(0x20, 0x05, 0x20), tileset = tileset)

    @Test
    fun grotta_dislivelloNonSiAttraversa() {
        assertNull(corridoio(17).path(0, 0, setOf(2 to 0)))
    }

    @Test
    fun fuoriDallaGrotta_stessiTileSiAttraversano() {
        assertEquals(2, corridoio(0).path(0, 0, setOf(2 to 0))?.size)
    }

    @Test
    fun grotta_ilPercorsoGiraIntorno() {
        // 3×2: sopra 0x20 0x05 0x20 (dislivello), sotto pavimento 0x20: si passa da sotto.
        val g = MapGrid(3, 2, BooleanArray(6) { true }, emptySet(), intArrayOf(0x20, 0x05, 0x20, 0x20, 0x20, 0x20), tileset = 17)
        assertEquals(4, g.path(0, 0, setOf(2 to 0))?.size)
    }

    @Test
    fun portaSulPercorso_siGiraIntorno() {
        // 3×2 tutto pavimento, porta in (1,0): da (0,0) a (2,0) si passa da sotto, non sulla porta.
        val g = MapGrid(3, 2, BooleanArray(6) { true }, emptySet(), IntArray(6), warps = setOf(1 to 0))
        assertEquals(4, g.path(0, 0, setOf(2 to 0))?.size)
        // ma se la porta è l'arrivo ci si va
        assertEquals(1, g.path(0, 0, setOf(1 to 0))?.size)
    }

    /** Colonna 1×3 del set esterno: erba 0x2C, sporgenza 0x37 (non calpestabile), erba 0x2C. */
    private fun sporgenza() = MapGrid(1, 3, booleanArrayOf(true, false, true), emptySet(), intArrayOf(0x2C, 0x37, 0x2C), tileset = 0)

    @Test
    fun sporgenza_siSaltaInGiu() {
        val g = sporgenza()
        assertEquals(listOf(MapGrid.Dir.DOWN, MapGrid.Dir.DOWN), g.path(0, 0, setOf(0 to 2)))
        assertEquals(setOf(0), g.lastPathJumps)
    }

    @Test
    fun sporgenza_nonSiRisale() {
        assertNull(sporgenza().path(0, 2, setOf(0 to 0)))
    }

    @Test
    fun sporgenza_soloNelSetEsterno() {
        assertNull(MapGrid(1, 3, booleanArrayOf(true, false, true), emptySet(), intArrayOf(0x2C, 0x37, 0x2C), tileset = 17).path(0, 0, setOf(0 to 2)))
    }

    @Test
    fun freccia_portaAllArrivo() {
        // corridoio 5×1 tutto pavimento, freccia in (1,0) che porta in (4,0): da (0,0) a (4,0) basta un passo a destra
        val g = MapGrid(5, 1, BooleanArray(5) { true }, emptySet(), IntArray(5), arrows = mapOf((1 to 0) to (4 to 0)))
        assertEquals(listOf(MapGrid.Dir.RIGHT), g.path(0, 0, setOf(4 to 0)))
        // (2,0), saltato dalla freccia, si raggiunge tornando indietro dall'arrivo
        assertEquals(listOf(MapGrid.Dir.RIGHT, MapGrid.Dir.LEFT, MapGrid.Dir.LEFT), g.path(0, 0, setOf(2 to 0)))
    }
}
