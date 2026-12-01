package it.giallotouch.bridge

import it.giallotouch.bridge.MemoryMapIt as M

/**
 * Griglia dei passi della mappa corrente (ogni passo = 2×2 tile), costruita come fa il gioco:
 * un passo è calpestabile se il tile in basso a sinistra è nella lista dei tile calpestabili del set corrente.
 * I personaggi (sprite 1–14) occupano il loro passo. Il compagno che segue (sprite 15) non blocca.
 * Gli oggetti che il gioco ha nascosto (lista D5D2 + bit D5AA) non contano: né ostacolo né da toccare.
 * Dislivelli (grotte, foresta): tra certe coppie di tile il gioco non lascia passare anche se entrambi sono
 * calpestabili (tabella TilePairCollisionsLand), e il percorso ne tiene conto (D-120).
 * Sporgenze (D-126): dal tile giusto, verso la sporgenza nella direzione giusta, il gioco fa saltare di due passi
 * (tabella LedgeTiles del gioco, solo set esterno); nel percorso il salto è la stessa direzione due volte e
 * [lastPathJumps] dice dove comincia. Acqua con Surf: non calpestabile. È sempre il gioco a decidere se un passo riesce.
 */
class MapGrid(
    val width: Int,
    val height: Int,
    private val passable: BooleanArray,
    val people: Set<Pair<Int, Int>>,
    private val tiles: IntArray = IntArray(width * height),
    private val talkingOver: Set<Int> = emptySet(),
    val signs: Set<Pair<Int, Int>> = emptySet(),
    val tileset: Int = -1,
    /** Porte e scale (x, y): il percorso non ci passa sopra, tranne quando sono l'arrivo (D-123). */
    val warps: Set<Pair<Int, Int>> = emptySet(),
    /** Frecce sul pavimento (D-128): passo con la freccia → dove il gioco porta il giocatore (tabella della ROM). */
    val arrows: Map<Pair<Int, Int>, Pair<Int, Int>> = emptyMap(),
) {

    fun inside(x: Int, y: Int) = x in 0 until width && y in 0 until height
    fun isPassable(x: Int, y: Int) = inside(x, y) && passable[y * width + x]
    fun isFree(x: Int, y: Int) = isPassable(x, y) && (x to y) !in people
    fun tileAt(x: Int, y: Int) = if (inside(x, y)) tiles[y * width + x] else -1
    private fun isCounter(x: Int, y: Int) = inside(x, y) && tiles[y * width + x] in talkingOver

    /** Persona, oggetto a terra (sprite), cartello o bancone: toccarlo porta lì e fa parlare/esaminare. */
    fun isInteractive(x: Int, y: Int) = (x to y) in people || (x to y) in signs || isCounter(x, y)

    /**
     * Dove fermarsi per interagire con il passo (tx, ty): i passi liberi accanto, oppure dall'altra parte
     * di un bancone. Restituisce posizione → direzione verso cui guardare.
     */
    fun interactionSpots(tx: Int, ty: Int): Map<Pair<Int, Int>, Dir> {
        val out = HashMap<Pair<Int, Int>, Dir>()
        for (d in Dir.entries) {
            val n1 = tx - d.dx to ty - d.dy
            if (isFree(n1.first, n1.second)) out[n1] = d
            val n2 = tx - 2 * d.dx to ty - 2 * d.dy
            if (isCounter(n1.first, n1.second) && isFree(n2.first, n2.second)) out[n2] = d
        }
        return out
    }

    /** Passo vietato dal gioco tra due tile calpestabili a quote diverse (stessa tabella del gioco). */
    fun stepBlocked(a: Pair<Int, Int>, b: Pair<Int, Int>): Boolean {
        if (!inside(a.first, a.second) || !inside(b.first, b.second)) return false
        val ta = tiles[a.second * width + a.first]; val tb = tiles[b.second * width + b.first]
        return TILE_PAIRS.any { it.first == tileset && (it.second == ta && it.third == tb || it.second == tb && it.third == ta) }
    }

    /** Salto della sporgenza: da [a] verso [d] il gioco fa saltare di due passi (stessa tabella del gioco). */
    fun ledgeJump(a: Pair<Int, Int>, d: Dir): Boolean {
        if (tileset != OVERWORLD) return false
        val b = a.first + d.dx to a.second + d.dy
        if (!inside(a.first, a.second) || !inside(b.first, b.second)) return false
        val ta = tiles[a.second * width + a.first]; val tb = tiles[b.second * width + b.first]
        return LEDGES.any { it.first == d && it.second == ta && it.third == tb }
    }

    /** Indici del percorso trovato per ultimo in cui comincia un salto (due passi nella stessa direzione). */
    var lastPathJumps: Set<Int> = emptySet()
        private set

    /** Percorso più breve (direzioni) da (sx, sy) a uno degli obiettivi; null se irraggiungibile. */
    fun path(sx: Int, sy: Int, goals: Set<Pair<Int, Int>>): List<Dir>? {
        lastPathJumps = emptySet()
        if ((sx to sy) in goals) return emptyList()
        // per ogni passo raggiunto: da dove, in che direzione, e se con un salto (2 passi)
        val prev = HashMap<Pair<Int, Int>, Triple<Pair<Int, Int>, Dir, Boolean>>()
        val queue = ArrayDeque(listOf(sx to sy))
        val seen = hashSetOf(sx to sy)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (d in Dir.entries) {
                var next = cur.first + d.dx to cur.second + d.dy
                var jump = false
                if (ledgeJump(cur, d)) { next = cur.first + 2 * d.dx to cur.second + 2 * d.dy; jump = true }
                // freccia: il gioco spinge fino all'arrivo della freccia; il percorso si ricalcola da dove si arriva davvero
                val arrow = arrows[next]
                if (arrow != null && (next.first to next.second) !in people) {
                    if (arrow in seen || !inside(arrow.first, arrow.second)) continue
                    seen += arrow; prev[arrow] = Triple(cur, d, false)
                    if (arrow in goals) { next = arrow } else { queue.addLast(arrow); continue }
                } else
                if (next in seen || !isFree(next.first, next.second) || (!jump && stepBlocked(cur, next))) continue
                // passando su una porta o una scala il gioco cambia luogo: solo se è lì che si vuole andare
                if (next in warps && next !in goals) continue
                seen += next
                prev[next] = Triple(cur, d, jump)
                if (next in goals) {
                    val rev = ArrayList<Pair<Dir, Boolean>>()
                    var c = next
                    while (c != (sx to sy)) { val (p, dir, j) = prev.getValue(c); rev += dir to j; c = p }
                    val out = ArrayList<Dir>(); val jumps = HashSet<Int>()
                    for ((dir, j) in rev.reversed()) { if (j) { jumps += out.size; out += dir }; out += dir }
                    lastPathJumps = jumps
                    return out
                }
                queue.addLast(next)
            }
        }
        return null
    }

    enum class Dir(val dx: Int, val dy: Int, val key: Int) {
        UP(0, -1, Keys.UP), DOWN(0, 1, Keys.DOWN), LEFT(-1, 0, Keys.LEFT), RIGHT(1, 0, Keys.RIGHT)
    }

    companion object {
        /** Numero di porte del luogo, poi 4 byte per porta: riga, colonna, porta e luogo di arrivo. */
        private const val WARPS = 0xD3B2
        private const val OVERWORLD = 0
        /** LedgeTiles del gioco: direzione, tile su cui si sta, tile della sporgenza. */
        private val LEDGES = listOf(
            Triple(Dir.DOWN, 0x2C, 0x37), Triple(Dir.DOWN, 0x39, 0x36), Triple(Dir.DOWN, 0x39, 0x37),
            Triple(Dir.LEFT, 0x2C, 0x27), Triple(Dir.LEFT, 0x39, 0x27),
            Triple(Dir.RIGHT, 0x2C, 0x0D), Triple(Dir.RIGHT, 0x2C, 0x1D), Triple(Dir.RIGHT, 0x39, 0x0D),
        )
        private const val CAVERN = 17
        private const val FOREST = 3
        /** TilePairCollisionsLand del gioco: set, tile, tile. */
        private val TILE_PAIRS = listOf(
            Triple(CAVERN, 0x20, 0x05), Triple(CAVERN, 0x41, 0x05), Triple(FOREST, 0x30, 0x2E), Triple(CAVERN, 0x2A, 0x05),
            Triple(CAVERN, 0x05, 0x21), Triple(FOREST, 0x52, 0x2E), Triple(FOREST, 0x55, 0x2E), Triple(FOREST, 0x56, 0x2E),
            Triple(FOREST, 0x20, 0x2E), Triple(FOREST, 0x5E, 0x2E), Triple(FOREST, 0x5F, 0x2E),
        )
        /**
         * @param read legge [n] byte di memoria a partire da un indirizzo.
         * @param rom la ROM dell'utente (per blocchi e lista dei tile calpestabili).
         */
        fun build(read: (address: Int, n: Int) -> ByteArray, rom: ByteArray): MapGrid? {
            val dims = read(M.CUR_MAP_HEIGHT, 2)
            val h = dims[0].toInt() and 0xFF
            val w = dims[1].toInt() and 0xFF
            if (w == 0 || h == 0 || (w + 6) * (h + 6) > 1300) return null
            val ts = read(M.TILESET_BANK, 7)
            val bank = ts[0].toInt() and 0xFF
            val blocksPtr = (ts[1].toInt() and 0xFF) or ((ts[2].toInt() and 0xFF) shl 8)
            val collPtr = (ts[5].toInt() and 0xFF) or ((ts[6].toInt() and 0xFF) shl 8)
            if (blocksPtr !in 0x4000..0x7FFF) return null
            val collOffset = if (collPtr < 0x4000) collPtr else 0x4000 + (collPtr - 0x4000)
            val walkable = HashSet<Int>()
            var i = collOffset
            while (i < rom.size && (rom[i].toInt() and 0xFF) != 0xFF && walkable.size < 64) { walkable += rom[i].toInt() and 0xFF; i++ }
            if (walkable.isEmpty()) return null
            val blockset = bank * 0x4000 + (blocksPtr - 0x4000)
            val map = read(M.OVERWORLD_MAP, (w + 6) * (h + 6))
            val gw = w * 2
            val gh = h * 2
            val passable = BooleanArray(gw * gh)
            val tiles = IntArray(gw * gh) { -1 }
            for (y in 0 until gh) for (x in 0 until gw) {
                val block = map[(y / 2 + 3) * (w + 6) + x / 2 + 3].toInt() and 0xFF
                val t = blockset + block * 16 + ((y % 2) * 2 + 1) * 4 + (x % 2) * 2
                if (t !in rom.indices) continue
                tiles[y * gw + x] = rom[t].toInt() and 0xFF
                passable[y * gw + x] = tiles[y * gw + x] in walkable
            }
            val talking = read(M.TILESET_TALKING_OVER_TILES, 3).map { it.toInt() and 0xFF }.filter { it != 0xFF }.toSet()
            val s1 = read(M.SPRITE_STATE_DATA_1, 256)
            val s2 = read(M.SPRITE_STATE_DATA_2, 256)
            val people = HashSet<Pair<Int, Int>>()
            val hidden = hiddenSprites(read(M.TOGGLE_LIST, 64), read(M.TOGGLE_FLAGS, 32))
            for (n in 1..14) {
                if (s1[n * 16].toInt() == 0 || n in hidden) continue
                val py = (s2[n * 16 + 4].toInt() and 0xFF) - 4
                val px = (s2[n * 16 + 5].toInt() and 0xFF) - 4
                if (px in 0 until gw && py in 0 until gh) people += px to py
            }
            val signData = read(M.NUM_SIGNS, 1 + 2 * 16)
            val signCount = (signData[0].toInt() and 0xFF).coerceAtMost(16)
            val signs = (0 until signCount).map { k ->
                (signData[2 + 2 * k].toInt() and 0xFF) to (signData[1 + 2 * k].toInt() and 0xFF)
            }.toSet()
            val tileset = read(M.CUR_MAP_TILESET, 1)[0].toInt() and 0xFF
            val warpData = read(WARPS, 1 + 4 * 32)
            val warpCount = (warpData[0].toInt() and 0xFF).coerceAtMost(32)
            val warps = (0 until warpCount).map { k -> (warpData[2 + 4 * k].toInt() and 0xFF) to (warpData[1 + 4 * k].toInt() and 0xFF) }.toSet()
            val arrows = if (tileset == FACILITY) arrowTable(read(M.CUR_MAP, 1)[0].toInt() and 0xFF, tiles, gw, rom) else emptyMap()
            return MapGrid(gw, gh, passable, people, tiles, talking, signs, tileset, warps, arrows)
        }

        private const val FACILITY = 22
        private val ARROW_TILES = setOf(0x20, 0x21, 0x30)
        private val arrowCache = HashMap<Int, Map<Pair<Int, Int>, Pair<Int, Int>>>()

        /**
         * Frecce del luogo (D-128): nella ROM c'è per ogni luogo con frecce una lista (riga, colonna, puntatore ai movimenti
         * direzione/numero chiusi da 0xFF). La si cerca con le posizioni dei tile freccia della mappa; risultato in cache.
         */
        fun arrowTable(map: Int, tiles: IntArray, w: Int, rom: ByteArray): Map<Pair<Int, Int>, Pair<Int, Int>> {
            arrowCache[map]?.let { return it }
            val spots = tiles.indices.filter { tiles[it] in ARROW_TILES }.map { it % w to it / w }.toSet()
            if (spots.isEmpty()) return emptyMap<Pair<Int, Int>, Pair<Int, Int>>().also { arrowCache[map] = it }
            fun b(i: Int) = rom[i].toInt() and 0xFF
            var found = -1
            var off = 0
            while (off + 4 < rom.size && found < 0) {
                var i = off; var n = 0
                while (i + 3 < rom.size && b(i) != 0xFF && (b(i + 1) to b(i)) in spots) { n++; i += 4 }
                if (n == spots.size && i < rom.size && b(i) == 0xFF) found = off
                off++
            }
            val out = HashMap<Pair<Int, Int>, Pair<Int, Int>>()
            if (found >= 0) {
                var i = found
                while (b(i) != 0xFF) {
                    val y = b(i); val x = b(i + 1); val ptr = (found / 0x4000) * 0x4000 + ((b(i + 2) or (b(i + 3) shl 8)) - 0x4000)
                    var dx = 0; var dy = 0; var j = ptr
                    while (j + 1 < rom.size && b(j) != 0xFF) {
                        val c = b(j + 1)
                        when (b(j)) { 0x10 -> dx += c; 0x20 -> dx -= c; 0x40 -> dy -= c; 0x80 -> dy += c }
                        j += 2
                    }
                    out[x to y] = (x + dx) to (y + dy); i += 4
                }
            }
            arrowCache[map] = out
            return out
        }

        /** Sprite che il gioco ha nascosto (oggetti raccolti, persone non presenti): stessa regola del gioco. */
        fun hiddenSprites(list: ByteArray, flags: ByteArray): Set<Int> {
            val out = HashSet<Int>()
            var i = 0
            while (i + 1 < list.size) {
                val slot = list[i].toInt() and 0xFF
                if (slot == 0xFF) break
                val g = list[i + 1].toInt() and 0xFF
                if (g / 8 < flags.size && (flags[g / 8].toInt() shr (g % 8)) and 1 == 1) out += slot
                i += 2
            }
            return out
        }
    }
}
