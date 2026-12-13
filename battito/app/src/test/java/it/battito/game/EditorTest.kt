package it.battito.game

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** L'editor delle mappe usato con tocchi veri: mettere, disegnare, cancellare, annullare, salvare, provare. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EditorTest {
    private val w = 2392; private val h = 1080
    private val tile = h / 10.8f
    private val groundY = h - 1.5f * tile

    private fun ev(v: View, action: Int, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, action, x, y, 0))
    }
    private fun tap(v: View, x: Float, y: Float) { ev(v, MotionEvent.ACTION_DOWN, x, y); ev(v, MotionEvent.ACTION_UP, x, y) }
    // cella (col, riga) con la vista che parte dalla colonna cam
    private fun cx(col: Int, cam: Float) = (col - cam + 0.5f) * tile
    private fun cy(row: Int) = groundY - (row + 0.5f) * tile

    @Test
    fun creaModificaSalvaEProva() {
        val app = RuntimeEnvironment.getApplication()
        MapStore(app).delete(0)
        val v = GameView(app, AudioEngine())
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)

        val mb = v.debugMakerButton()
        tap(v, mb.centerX(), mb.centerY())
        assertEquals("MAKER", v.debugMode)
        val nb = v.debugCardButton(0, 0)                  // posto 1: mappa vuota
        tap(v, nb.centerX(), nb.centerY())
        assertEquals("EDITOR", v.debugMode)
        val lv = v.debugLevel
        assertEquals(0, lv.pieces())
        assertEquals(768, lv.width)

        v.debugSetCam(0f)
        tap(v, cx(5, 0f), cy(0))                           // blocco (pezzo di partenza)
        assertEquals('#', lv.at(5, 0))
        // trascinamento: riga di blocchi dalla colonna 8 alla 12 (riga 2)
        ev(v, MotionEvent.ACTION_DOWN, cx(8, 0f), cy(2))
        ev(v, MotionEvent.ACTION_MOVE, cx(12, 0f), cy(2))
        ev(v, MotionEvent.ACTION_UP, cx(12, 0f), cy(2))
        for (x in 8..12) assertEquals('#', lv.at(x, 2))
        // spuntone: si sceglie dalla tavolozza (indice 5 = '^')
        val sp = v.debugPaletteRect(5)
        tap(v, sp.centerX(), sp.centerY())
        tap(v, cx(15, 0f), cy(0))
        assertEquals('^', lv.at(15, 0))
        tap(v, cx(15, 0f), cy(0))                          // toccarlo di nuovo lo toglie
        assertEquals('.', lv.at(15, 0))
        // portali: uno solo per colonna
        val pn = v.debugPaletteRect(11)                    // 'N'
        tap(v, pn.centerX(), pn.centerY())
        tap(v, cx(20, 0f), cy(3))
        tap(v, cx(20, 0f), cy(6))
        assertEquals('N', lv.portalAt(20)); assertEquals('.', lv.at(20, 3)); assertEquals('N', lv.at(20, 6))
        // annulla: torna lo stato prima dell'ultimo portale
        val ub = v.debugEditButton(1)
        tap(v, ub.centerX(), ub.centerY())
        assertEquals('N', lv.at(20, 3)); assertEquals('.', lv.at(20, 6))
        assertEquals(1 + 5 + 1, lv.pieces())

        // prova dall'inizio: salva e parte la corsa
        val pb = v.debugEditButton(2)
        tap(v, pb.centerX(), pb.centerY())
        assertEquals("PLAY", v.debugMode)
        assertEquals(0f, v.debugSim.x)
        val saved = MapStore(app).load(0)!!
        assertEquals(lv.rows(), saved.rows())
        // indietro: pausa, poi di nuovo all'editor
        v.onBack(); assertEquals("PAUSED", v.debugMode)
        v.onBack(); assertEquals("EDITOR", v.debugMode)
        // prova da qui (dopo il portale navicella): si parte in navicella
        v.debugSetCam(30f)
        val qb = v.debugEditButton(3)
        tap(v, qb.centerX(), qb.centerY())
        assertEquals("PLAY", v.debugMode)
        assertEquals(32f, v.debugSim.x)
        assertEquals(true, v.debugSim.ship)
        v.onBack(); v.onBack()

        // menu dell'editor: elimina (con conferma)
        val mbt = v.debugEditButton(0)
        tap(v, mbt.centerX(), mbt.centerY())
        assertEquals("EDIT_MENU", v.debugMode)
        v.onBack(); assertEquals("EDITOR", v.debugMode)
        v.onBack(); assertEquals("MAKER", v.debugMode)      // indietro dall'editor = salva ed esci
        val eb = v.debugCardButton(0, 0)
        tap(v, eb.centerX(), eb.centerY())                 // MODIFICA
        tap(v, mbt.centerX(), mbt.centerY())
        val del = RectFHelper.pauseButton(w, h, tile, 2)
        tap(v, del[0], del[1]); assertEquals("EDIT_MENU", v.debugMode)
        tap(v, del[0], del[1]); assertEquals("MAKER", v.debugMode)
        assertNull(MapStore(app).load(0))
    }
}

/** Stessa geometria dei pulsanti del menu di pausa in GameView. */
object RectFHelper {
    fun pauseButton(w: Int, h: Int, tile: Float, i: Int) = floatArrayOf(w / 2f, h * 0.42f + i * tile * 1.55f)
}
