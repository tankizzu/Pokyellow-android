package it.battito.game

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Vista di gioco: ciclo a passo fisso (240 Hz) agganciato al Choreographer, disegno su Canvas.
 * Comandi: metà DESTRA dello schermo = salto (tieni premuto per saltare di continuo; in navicella: ogni tocco sale),
 *          metà SINISTRA = cambio colore (ciano ↔ magenta),
 *          tasto rotondo in basso a destra = gravità invertita finché lo tieni premuto.
 *          In alto a destra: pausa / impostazioni.
 * Sezione CREA: 6 mappe personali con editor a griglia (vedi la parte "editor" in fondo).
 */
@SuppressLint("ViewConstructor")
class GameView(context: Context, private val audio: AudioEngine) : View(context), Choreographer.FrameCallback {

    private enum class Mode { MENU, SETTINGS, PLAY, PAUSED, DEAD, WON, MAKER, EDITOR, EDIT_MENU }

    private var level: Level = Levels.primo
    private var sim = Sim(level)
    private var mode = Mode.MENU
    /** Da dove si è aperta la schermata impostazioni (MENU o PAUSED). */
    private var settingsReturn = Mode.MENU

    private val settings = Settings(context)
    private var best = settings.best(level)

    // Sezione CREA
    private val store = MapStore(context)
    /** Mappa personale in uso (-1 = Primo Battito). */
    private var slot = -1
    /** Si sta provando la mappa dall'editor. */
    private var testing = false
    /** Colonna da cui parte la prova (0 = dall'inizio). */
    private var testFrom = 0
    private val slotLevels = arrayOfNulls<Level>(MapStore.SLOTS)
    private val slotBitmaps = arrayOfNulls<Bitmap>(MapStore.SLOTS)
    private var editCam = -1f
    private var tool = 2
    private var editDirty = false
    private val undo = ArrayDeque<List<String>>()
    private var strokeSnapshot: List<String>? = null
    private var strokeChanged = false
    private var paintPointer = -1
    private var paintErase = false
    private var lastPaintCell = -1
    private var lastPX = 0f
    private var lastPY = 0f
    private var panPointer = -1
    private var panLastX = 0f
    private var miniPointer = -1
    private var miniBitmap: Bitmap? = null
    private var miniDirty = true
    private var confirmDelete = false
    private var msg = ""
    private var msgT = 0f
    private var attempts = 0
    private var stateTimer = 0f
    private var time = 0f
    private var acc = 0f
    private var lastNs = 0L
    private var running = false

    // Effetti
    private var rot = 0f
    private var shake = 0f
    private var flash = 0f
    private var phaseFlash = 0f
    private val trail = ArrayDeque<FloatArray>()
    private val particles = ArrayList<Particle>()
    private val rnd = Random(7)

    private class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val color: Int, val size: Float)

    // Input
    private val jumpPointers = HashSet<Int>()
    private val gravityPointers = HashSet<Int>()
    private var keyJump = false
    private var keyGravity = false
    /** Animazione dello specchio: 1 = dritto, -1 = specchiato (in mezzo il mondo "si gira"). */
    private var mirrorAnim = 1f
    private var portalFlash = 0f
    private val versionLabel: String = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        "v${info.versionName} · aggiornamento ${info.versionCode}"
    } catch (e: Exception) { "" }
    private var dragSlider = -1      // 0 = musica, 1 = effetti
    private var dragPointer = -1

    // Geometria schermo
    private var tile = 1f
    private var groundY = 0f

    // Colori
    private val cyan = Color.rgb(25, 230, 255)
    private val magenta = Color.rgb(255, 47, 210)
    private val yellow = Color.rgb(255, 216, 74)
    private val blockFill = Color.rgb(20, 16, 48)
    private val blockLine = Color.rgb(140, 124, 255)
    private val panelFill = Color.argb(235, 14, 10, 34)
    private fun phaseColor(p: Int) = if (p == 0) cyan else magenta

    // Pennelli
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bg = Paint()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
    }
    private val rect = RectF()
    private val path = Path()

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        audio.musicVolume = settings.musicVolume
        audio.sfxVolume = settings.sfxVolume
    }

    // Agganci per le foto di prova (test sul computer)
    internal val debugSim: Sim get() = sim
    internal fun debugUpdate(dt: Float) = update(dt)
    internal fun debugSnapMirror() { mirrorAnim = if (sim.mirror) -1f else 1f }
    internal val debugMode: String get() = mode.name
    internal val debugLevel: Level get() = level
    internal fun debugCardButton(i: Int, k: Int) = cardButton(i, k, RectF())
    internal fun debugEditButton(i: Int) = editButton(i, RectF())
    internal fun debugPaletteRect(i: Int) = paletteRect(i, RectF())
    internal fun debugMakerButton() = makerButton(RectF())
    internal fun debugSetCam(x: Float) { editCam = x }

    // ───────────────────────── ciclo di vita ─────────────────────────

    fun resume() {
        if (running) return
        running = true
        lastNs = 0L
        if (mode == Mode.MENU || mode == Mode.MAKER || mode == Mode.EDITOR || mode == Mode.EDIT_MENU ||
            (mode == Mode.SETTINGS && settingsReturn == Mode.MENU)) audio.playMenuLoop()
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun pause() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
        jumpPointers.clear(); gravityPointers.clear(); keyJump = false; keyGravity = false
        syncInput()
        if (paintPointer >= 0) endStroke()
        panPointer = -1; miniPointer = -1
        when (mode) {
            Mode.EDITOR, Mode.EDIT_MENU -> saveCurrent()
            Mode.PLAY -> pauseGame()
            Mode.DEAD -> { mode = Mode.MENU }
            else -> {}
        }
    }

    /** true se il "indietro" è stato gestito dal gioco. */
    fun onBack(): Boolean = when (mode) {
        Mode.MENU -> false
        Mode.SETTINGS -> { closeSettings(); true }
        Mode.PLAY -> { pauseGame(); true }
        Mode.PAUSED, Mode.DEAD, Mode.WON -> { exitRun(); true }
        Mode.MAKER -> { goToMenu(); true }
        Mode.EDITOR -> { saveCurrent(); openMaker(); true }
        Mode.EDIT_MENU -> { mode = Mode.EDITOR; confirmDelete = false; true }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        val dt = if (lastNs == 0L) 0f else ((frameTimeNanos - lastNs) / 1e9f).coerceAtMost(0.05f)
        lastNs = frameTimeNanos
        update(dt)
        invalidate()
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        tile = h / 10.8f
        groundY = h - 1.5f * tile
        bg.shader = LinearGradient(0f, 0f, 0f, h.toFloat(),
            Color.rgb(9, 6, 28), Color.rgb(34, 16, 78), Shader.TileMode.CLAMP)
        stroke.strokeWidth = tile * 0.07f
        dashed.strokeWidth = tile * 0.05f
        dashed.pathEffect = DashPathEffect(floatArrayOf(tile * 0.18f, tile * 0.12f), 0f)
    }

    // ───────────────────────── transizioni ─────────────────────────

    private fun startRun() {
        if (testing && testFrom > 0) {
            placeForTest()
            audio.playFrom(testFrom / Sim.SPEED)
        } else {
            sim.reset()
            audio.playFromStart()
        }
        syncInput()
        mirrorAnim = if (sim.mirror) -1f else 1f
        attempts++
        mode = Mode.PLAY
        acc = 0f; rot = 0f
        trail.clear()
    }

    private fun setLevel(l: Level) {
        level = l
        sim = Sim(l)
        best = settings.best(l)
        miniDirty = true
    }

    /** Uscita da una corsa: torna all'editor (prova), alla sezione CREA (mappa personale) o al menu. */
    private fun exitRun() {
        when {
            testing -> backToEditor()
            slot >= 0 -> openMaker()
            else -> goToMenu()
        }
    }

    private fun pauseGame() {
        mode = Mode.PAUSED
        jumpPointers.clear(); gravityPointers.clear(); syncInput()
        audio.pauseMusic()
    }

    private fun resumeGame() {
        mode = Mode.PLAY
        acc = 0f
        // riparte esattamente dal punto della corsa: musica e livello restano allineati
        audio.playFrom(sim.x / Sim.SPEED)
    }

    private fun goToMenu() {
        mode = Mode.MENU
        testing = false; slot = -1
        if (level !== Levels.primo) setLevel(Levels.primo)
        jumpPointers.clear(); gravityPointers.clear(); syncInput()
        particles.clear()
        sim.reset(); mirrorAnim = 1f
        audio.playMenuLoop()
    }

    private fun openSettings() {
        settingsReturn = mode
        mode = Mode.SETTINGS
        // in impostazioni la musica suona sempre, così si sente il volume mentre lo si regola
        audio.playMenuLoop()
        click()
    }

    private fun closeSettings() {
        mode = settingsReturn
        dragSlider = -1
        click()
        if (mode == Mode.PAUSED) audio.stopMusic()
    }

    private fun click() = audio.click()

    private fun syncInput() {
        sim.setHold(jumpPointers.isNotEmpty() || keyJump)
        sim.setGravityHeld(gravityPointers.isNotEmpty() || keyGravity)
    }

    private fun vibrate(kind: Int) {
        if (settings.vibration) performHapticFeedback(kind, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
    }

    // ───────────────────────── logica ─────────────────────────

    private fun update(dt: Float) {
        time += dt
        shake = (shake - dt * 3f).coerceAtLeast(0f)
        flash = (flash - dt * 2.5f).coerceAtLeast(0f)
        phaseFlash = (phaseFlash - dt * 4f).coerceAtLeast(0f)
        portalFlash = (portalFlash - dt * 3f).coerceAtLeast(0f)
        val mirrorTarget = if (sim.mirror) -1f else 1f
        mirrorAnim += (mirrorTarget - mirrorAnim).coerceIn(-dt * 5f, dt * 5f)

        when (mode) {
            Mode.PLAY -> {
                acc += dt
                while (acc >= Sim.STEP) {
                    acc -= Sim.STEP
                    sim.step()
                    when (sim.lastEvent) {
                        Sim.Event.PAD, Sim.Event.ORB -> {
                            burst(sim.x + Sim.SIZE / 2, sim.y, yellow, 10, 4f)
                            audio.blip()
                        }
                        Sim.Event.FLAP -> burst(sim.x, sim.y + Sim.SIZE / 2, Color.argb(255, 255, 170, 60), 4, 3f)
                        Sim.Event.PORTAL -> {
                            portalFlash = 1f
                            burst(sim.x + Sim.SIZE, sim.y + Sim.SIZE / 2, Color.WHITE, 16, 7f)
                            audio.portal()
                        }
                        else -> {}
                    }
                    if (!sim.alive) { onDeath(); break }
                    if (sim.won) { onWin(); break }
                }
                if (mode == Mode.PLAY) {
                    if (sim.ship) {
                        // la navicella si inclina secondo la velocità verticale
                        val target = -Math.toDegrees(kotlin.math.atan2(sim.vy.toDouble(), Sim.SPEED.toDouble())).toFloat() * 0.8f
                        rot += (target - rot) * (dt * 12f).coerceAtMost(1f)
                    } else if (sim.grounded) {
                        val target = (rot / 90f).roundToInt() * 90f
                        rot += (target - rot) * (dt * 25f).coerceAtMost(1f)
                    } else {
                        rot += 430f * dt * sim.gravity
                    }
                    trail.addLast(floatArrayOf(sim.x, sim.y))
                    while (trail.size > 14) trail.removeFirst()
                }
            }
            Mode.DEAD -> {
                stateTimer -= dt
                if (stateTimer <= 0f) startRun()
            }
            Mode.WON -> stateTimer -= dt
            Mode.EDITOR, Mode.EDIT_MENU -> msgT = (msgT - dt).coerceAtLeast(0f)
            else -> {}
        }

        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.life -= dt
            if (p.life <= 0f) { it.remove(); continue }
            p.vy -= 30f * dt
            p.x += p.vx * dt; p.y += p.vy * dt
        }
    }

    private fun onDeath() {
        mode = Mode.DEAD
        stateTimer = 0.75f
        shake = 1f
        flash = 0.6f
        burst(sim.x + Sim.SIZE / 2, sim.y + Sim.SIZE / 2, phaseColor(sim.phase), 36, 12f)
        burst(sim.x + Sim.SIZE / 2, sim.y + Sim.SIZE / 2, Color.WHITE, 12, 8f)
        audio.stopMusic()
        audio.death()
        vibrate(HapticFeedbackConstants.LONG_PRESS)
        saveBest((sim.progress * 100).toInt())
    }

    private fun onWin() {
        mode = Mode.WON
        stateTimer = 1.2f
        flash = 1f
        for (i in 0 until 5) burst(sim.x - i * 2f, 3f + i % 3, if (i % 2 == 0) cyan else magenta, 20, 14f)
        audio.win()
        saveBest(100)
    }

    private fun saveBest(pct: Int) {
        if (testing && testFrom > 0) return   // una prova "da qui" non vale come record
        if (pct > best) {
            best = pct
            settings.saveBest(level, best)
        }
    }

    private fun burst(wx: Float, wy: Float, color: Int, n: Int, speed: Float) {
        repeat(n) {
            val a = rnd.nextFloat() * 2f * PI.toFloat()
            val s = speed * (0.3f + rnd.nextFloat() * 0.7f)
            particles += Particle(wx, wy, cos(a) * s, sin(a) * s + speed * 0.3f,
                0.4f + rnd.nextFloat() * 0.5f, color, 0.12f + rnd.nextFloat() * 0.18f)
        }
    }

    private fun togglePhase() {
        if (mode != Mode.PLAY) return
        sim.togglePhase()
        phaseFlash = 1f
        burst(sim.x + Sim.SIZE / 2, sim.y + Sim.SIZE / 2, phaseColor(sim.phase), 8, 5f)
        if (!sim.alive) onDeath()
        else {
            audio.phase(toCyan = sim.phase == 0)
            vibrate(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    // ───────────────────────── geometria dei pulsanti ─────────────────────────

    private fun cornerButtonX() = width - tile * 1.1f
    private fun cornerButtonY() = tile * 1.1f
    private fun cornerButtonR() = tile * 0.6f
    private fun inCornerButton(x: Float, y: Float) =
        hypot(x - cornerButtonX(), y - cornerButtonY()) < cornerButtonR() * 1.6f

    private fun gravityButtonX() = width - tile * 1.6f
    private fun gravityButtonY() = height - tile * 1.6f
    private fun gravityButtonR() = tile * 1.0f
    private fun inGravityButton(x: Float, y: Float) =
        hypot(x - gravityButtonX(), y - gravityButtonY()) < gravityButtonR() * 1.25f

    /** Pulsanti del menu di pausa: 0 riprendi, 1 impostazioni, 2 menu. */
    private fun pauseButton(i: Int, out: RectF): RectF {
        val bw = tile * 7f; val bh = tile * 1.15f
        val cy = height * 0.42f + i * tile * 1.55f
        return out.apply { set(width / 2f - bw / 2, cy - bh / 2, width / 2f + bw / 2, cy + bh / 2) }
    }

    private fun panel(out: RectF): RectF {
        val pw = minOf(width * 0.82f, tile * 17f)
        return out.apply { set(width / 2f - pw / 2, tile * 1.2f, width / 2f + pw / 2, height - tile * 0.8f) }
    }

    private fun settingsRowY(i: Int) = tile * 3.6f + i * tile * 1.7f

    private val tmpPanel = RectF()
    private fun trackLeft() = panel(tmpPanel).left + tile * 6.6f
    private fun trackRight() = panel(tmpPanel).right - tile * 3.6f
    private fun minusX() = trackLeft() - tile * 0.9f
    private fun plusX() = trackRight() + tile * 0.9f

    private fun backButton(out: RectF): RectF {
        val bw = tile * 5f; val bh = tile * 1.1f
        val cy = settingsRowY(3) + tile * 0.4f
        return out.apply { set(width / 2f - bw / 2, cy - bh / 2, width / 2f + bw / 2, cy + bh / 2) }
    }

    private fun setVolume(which: Int, v: Float) {
        val q = (v * 20f).roundToInt() / 20f   // passi del 5%
        if (which == 0) { settings.musicVolume = q; audio.musicVolume = settings.musicVolume }
        else { settings.sfxVolume = q; audio.sfxVolume = settings.sfxVolume }
    }

    private fun volume(which: Int) = if (which == 0) settings.musicVolume else settings.sfxVolume

    // ───────────────────────── input ─────────────────────────

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val idx = e.actionIndex
        val id = e.getPointerId(idx)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> onPointerDown(id, e.getX(idx), e.getY(idx), e.pointerCount)
            MotionEvent.ACTION_MOVE -> {
                if (dragSlider >= 0) {
                    val pi = e.findPointerIndex(dragPointer)
                    if (pi >= 0) setVolume(dragSlider, (e.getX(pi) - trackLeft()) / (trackRight() - trackLeft()))
                }
                if (mode == Mode.EDITOR) onEditorMove(e)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                jumpPointers -= id
                gravityPointers -= id
                if (id == dragPointer) {
                    if (dragSlider == 1) audio.blip()   // anteprima del volume effetti
                    dragSlider = -1; dragPointer = -1
                }
                if (id == paintPointer) endStroke()
                if (id == panPointer) panPointer = -1
                if (id == miniPointer) miniPointer = -1
            }
            MotionEvent.ACTION_CANCEL -> {
                jumpPointers.clear(); gravityPointers.clear(); dragSlider = -1
                if (paintPointer >= 0) endStroke()
                panPointer = -1; miniPointer = -1
            }
        }
        syncInput()
        return true
    }

    private fun onPointerDown(id: Int, x: Float, y: Float, pointers: Int = 1) {
        when (mode) {
            Mode.MENU -> when {
                inCornerButton(x, y) -> openSettings()
                makerButton(rect).contains(x, y) -> { click(); openMaker() }
                else -> startRun()
            }
            Mode.PLAY -> when {
                inCornerButton(x, y) -> { pauseGame(); click() }
                inGravityButton(x, y) -> gravityPointers += id
                x < width / 2f -> togglePhase()
                else -> jumpPointers += id
            }
            Mode.DEAD -> if (inCornerButton(x, y)) exitRun()
            Mode.PAUSED -> {
                when {
                    pauseButton(0, rect).contains(x, y) || inCornerButton(x, y) -> { click(); resumeGame() }
                    pauseButton(1, rect).contains(x, y) -> openSettings()
                    pauseButton(2, rect).contains(x, y) -> { click(); exitRun() }
                }
            }
            Mode.SETTINGS -> onSettingsDown(id, x, y)
            Mode.WON -> if (stateTimer <= 0f) { click(); exitRun() }
            Mode.MAKER -> onMakerDown(x, y)
            Mode.EDITOR -> onEditorDown(id, x, y, pointers)
            Mode.EDIT_MENU -> onEditMenuDown(x, y)
        }
    }

    private fun onSettingsDown(id: Int, x: Float, y: Float) {
        if (backButton(rect).contains(x, y)) { closeSettings(); return }
        for (row in 0..1) {
            val ry = settingsRowY(row)
            if (abs(y - ry) > tile * 0.75f) continue
            when {
                abs(x - minusX()) < tile * 0.7f -> { setVolume(row, volume(row) - 0.1f); click() }
                abs(x - plusX()) < tile * 0.7f -> { setVolume(row, volume(row) + 0.1f); click() }
                x > trackLeft() - tile * 0.3f && x < trackRight() + tile * 0.3f -> {
                    dragSlider = row; dragPointer = id
                    setVolume(row, (x - trackLeft()) / (trackRight() - trackLeft()))
                }
            }
            return
        }
        val vy = settingsRowY(2)
        if (abs(y - vy) < tile * 0.75f && x > trackLeft() - tile && x < trackRight()) {
            settings.vibration = !settings.vibration
            click()
            vibrate(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    // Tastiera (utile su emulatore/Chromebook): Spazio/↑ = salto, Shift/X/← = colore, Esc/P = pausa
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount > 0) return true
        when (keyCode) {
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> when (mode) {
                Mode.MENU -> startRun()
                Mode.WON -> if (stateTimer <= 0f) exitRun()
                Mode.PAUSED -> resumeGame()
                else -> { keyJump = true; sim.setHold(true) }
            }
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_DPAD_LEFT -> togglePhase()
            KeyEvent.KEYCODE_G, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> { keyGravity = true; syncInput() }
            KeyEvent.KEYCODE_P, KeyEvent.KEYCODE_ESCAPE -> if (mode == Mode.PLAY) pauseGame() else if (mode == Mode.PAUSED) resumeGame()
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_W) {
            keyJump = false
            syncInput()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_G || keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_S) {
            keyGravity = false
            syncInput()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    // ───────────────────────── disegno ─────────────────────────

    /** Impulso sul battito: in corsa segue la posizione nel livello (= posizione nel brano). */
    private val beat: Float
        get() {
            val t = when (mode) {
                Mode.PLAY, Mode.DEAD, Mode.PAUSED, Mode.WON -> sim.x / Sim.SPEED
                else -> time
            }
            return (1f - ((t * Song.BPM / 60f) % 1f)).pow(3)
        }

    private var camX = 0f
    private fun sx(wx: Float) = (wx - camX) * tile
    private fun sy(wy: Float) = groundY - wy * tile

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (mode == Mode.EDITOR || mode == Mode.EDIT_MENU) { drawEditor(c, w, h); return }
        if (mode == Mode.MAKER) { drawMaker(c, w, h); return }
        camX = sim.x - (w * 0.28f) / tile

        c.drawRect(0f, 0f, w, h, bg)

        c.save()
        if (shake > 0f) {
            val m = shake * shake * tile * 0.35f
            c.translate((rnd.nextFloat() - 0.5f) * m, (rnd.nextFloat() - 0.5f) * m)
        }
        // Specchio: il mondo si ribalta orizzontalmente (con animazione)
        if (mirrorAnim < 0.999f) c.scale(mirrorAnim, 1f, w / 2f, h / 2f)

        drawBackdrop(c, w)
        drawLevel(c, w)
        drawGround(c, w, h)
        if (sim.ship) drawShipCeiling(c, w)
        drawFinish(c)
        if (mode != Mode.DEAD && mode != Mode.WON) drawPlayer(c)
        drawParticles(c)
        c.restore()

        val f = maxOf(flash, portalFlash * 0.35f)
        if (f > 0f) {
            fill.color = Color.argb((f * 120).toInt().coerceIn(0, 255), 255, 255, 255)
            c.drawRect(0f, 0f, w, h, fill)
        }

        when (mode) {
            Mode.MENU -> { drawMenu(c, w, h); drawGear(c) }
            Mode.SETTINGS -> drawSettings(c, w, h)
            Mode.PAUSED -> { drawHud(c, w, h); drawPauseMenu(c, w, h) }
            Mode.WON -> drawWin(c, w, h)
            Mode.MAKER, Mode.EDITOR, Mode.EDIT_MENU -> {}
            else -> { drawHud(c, w, h); drawPauseIcon(c); drawGravityButton(c) }
        }
    }

    private fun drawBackdrop(c: Canvas, w: Float) {
        val b = beat
        val pc = phaseColor(sim.phase)
        fill.color = Color.argb((18 + b * 22 + phaseFlash * 40).toInt(), Color.red(pc), Color.green(pc), Color.blue(pc))
        c.drawRect(0f, 0f, w, groundY, fill)

        // Quadrati lontani (parallasse lenta)
        stroke.color = Color.argb(28, 200, 180, 255)
        val far = camX * 0.2f
        val spacing = 6f
        var i = floor(far / spacing).toInt() - 1
        while (true) {
            val px = (i * spacing - far) * tile
            if (px > w + tile * 4) break
            val hsh = ((i * 73856093) xor 0x5bd1e995).let { abs(it % 1000) / 1000f }
            val size = tile * (1.2f + hsh * 2.2f) * (1f + b * 0.06f)
            val py = groundY - tile * (3f + hsh * 5f)
            c.save()
            c.rotate(time * 12f + hsh * 90f, px, py)
            rect.set(px - size / 2, py - size / 2, px + size / 2, py + size / 2)
            c.drawRect(rect, stroke)
            c.restore()
            i++
        }

        // Griglia verticale (parallasse media)
        fill.color = Color.argb(16, 255, 255, 255)
        val mid = camX * 0.5f
        var gx = floor(mid / 2f) * 2f
        while ((gx - mid) * tile < w) {
            val px = (gx - mid) * tile
            c.drawRect(px, 0f, px + 2f, groundY, fill)
            gx += 2f
        }
    }

    private fun drawLevel(c: Canvas, w: Float) {
        val b = beat
        val from = floor(camX).toInt() - 1
        val to = (camX + w / tile).toInt() + 1
        for (tx in from..to) {
            val p = level.portalAt(tx)
            if (p != '.') drawPortal(c, tx, p, b)
        }
        for (tx in from..to) for (ty in 0 until level.height) {
            val ch = level.at(tx, ty)
            if (ch == '.') continue
            val l = sx(tx.toFloat()); val r = sx(tx + 1f)
            val t = sy(ty + 1f); val bt = sy(ty.toFloat())
            when (ch) {
                '#' -> drawBlock(c, l, t, r, bt, blockFill, blockLine, b)
                'C', 'M' -> {
                    val col = if (ch == 'C') cyan else magenta
                    if (editorView || sim.isSolid(ch)) drawBlock(c, l, t, r, bt, col, Color.WHITE, b)
                    else {
                        dashed.color = Color.argb(90, Color.red(col), Color.green(col), Color.blue(col))
                        val ins = tile * 0.12f
                        c.drawRect(l + ins, t + ins, r - ins, bt - ins, dashed)
                    }
                }
                '^' -> drawSpike(c, l, t, r, bt, up = true, color = Color.rgb(245, 240, 255), ghost = false)
                'v' -> drawSpike(c, l, t, r, bt, up = false, color = Color.rgb(245, 240, 255), ghost = false)
                'c' -> drawSpike(c, l, t, r, bt, up = true, color = cyan, ghost = !editorView && sim.phase != 0)
                'm' -> drawSpike(c, l, t, r, bt, up = true, color = magenta, ghost = !editorView && sim.phase != 1)
                'p' -> {
                    fill.color = yellow
                    rect.set(l + tile * 0.1f, bt - tile * 0.22f, r - tile * 0.1f, bt)
                    c.drawRoundRect(rect, tile * 0.1f, tile * 0.1f, fill)
                    fill.color = Color.argb((60 + b * 80).toInt(), 255, 216, 74)
                    c.drawRect(l + tile * 0.2f, bt - tile * 0.9f, r - tile * 0.2f, bt - tile * 0.22f, fill)
                }
                'o' -> {
                    val cx = (l + r) / 2; val cy = (t + bt) / 2
                    stroke.color = yellow
                    c.drawCircle(cx, cy, tile * (0.34f + b * 0.06f), stroke)
                    fill.color = Color.argb(120, 255, 216, 74)
                    c.drawCircle(cx, cy, tile * 0.2f, fill)
                }
            }
        }
    }

    private fun portalColor(p: Char): Int = when (p) {
        'N' -> Color.rgb(255, 150, 40)     // navicella: arancio
        'Q' -> Color.rgb(90, 255, 140)     // cubo: verde
        '<', '>' -> Color.rgb(255, 230, 90) // specchio: oro
        'U' -> Color.rgb(120, 140, 255)    // sottosopra: blu
        else -> Color.rgb(230, 230, 255)   // gravità normale: bianco
    }

    private fun portalLabel(p: Char): String = when (p) {
        'N' -> "NAVE"; 'Q' -> "CUBO"; '<' -> "⇄"; '>' -> "⇄"; 'U' -> "⇅"; else -> "⇅"
    }

    private fun drawPortal(c: Canvas, tx: Int, p: Char, b: Float) {
        val col = portalColor(p)
        val cx = sx(tx + 0.5f)
        val top = sy(Sim.WORLD_TOP - 0.2f); val bottom = sy(0.1f)
        val rw = tile * (0.55f + b * 0.08f)
        // alone
        fill.color = Color.argb(45, Color.red(col), Color.green(col), Color.blue(col))
        rect.set(cx - rw * 1.6f, top - tile * 0.2f, cx + rw * 1.6f, bottom + tile * 0.1f)
        c.drawRoundRect(rect, rw * 1.6f, rw * 1.6f, fill)
        // anello
        stroke.color = col
        rect.set(cx - rw, top, cx + rw, bottom)
        c.drawRoundRect(rect, rw, rw, stroke)
        fill.color = Color.argb(70, Color.red(col), Color.green(col), Color.blue(col))
        c.drawRoundRect(rect, rw, rw, fill)
        // scritta (girata insieme al mondo se c'è lo specchio, quindi la raddrizziamo)
        c.save()
        val my = (sy(Sim.WORLD_TOP / 2f))
        if (mirrorAnim < 0f) c.scale(-1f, 1f, cx, my)
        text.textSize = tile * (if (portalLabel(p).length > 1) 0.34f else 0.8f)
        text.color = Color.WHITE
        c.drawText(portalLabel(p), cx, my + tile * 0.12f, text)
        c.restore()
    }

    private fun drawShipCeiling(c: Canvas, w: Float) {
        val y = sy(Sim.WORLD_TOP)
        fill.color = Color.rgb(12, 8, 30)
        c.drawRect(0f, 0f, w, y, fill)
        fill.color = Color.argb((90 + beat * 120).toInt(), 255, 150, 40)
        c.drawRect(0f, y - tile * 0.12f, w, y + tile * 0.04f, fill)
        fill.color = Color.WHITE
        c.drawRect(0f, y - 1.5f, w, y + 1.5f, fill)
    }

    private fun drawGravityButton(c: Canvas) {
        val x = gravityButtonX(); val y = gravityButtonY(); val r = gravityButtonR()
        val on = sim.gravityHeld
        fill.color = if (on) Color.argb(200, 120, 140, 255) else Color.argb(120, 10, 8, 28)
        c.drawCircle(x, y, r, fill)
        stroke.color = Color.argb(220, 160, 175, 255)
        c.drawCircle(x, y, r, stroke)
        // frecce su/giù
        path.reset()
        val a = r * 0.42f
        path.moveTo(x - a * 0.7f, y - a * 0.2f); path.lineTo(x, y - a * 1.1f); path.lineTo(x + a * 0.7f, y - a * 0.2f); path.close()
        path.moveTo(x - a * 0.7f, y + a * 0.2f); path.lineTo(x, y + a * 1.1f); path.lineTo(x + a * 0.7f, y + a * 0.2f); path.close()
        fill.color = Color.WHITE
        c.drawPath(path, fill)
        if (attempts <= 3) {
            text.textSize = tile * 0.26f
            text.color = Color.argb(170, 255, 255, 255)
            c.drawText("GRAVITÀ", x, y - r - tile * 0.2f, text)
        }
    }

    private fun drawBlock(c: Canvas, l: Float, t: Float, r: Float, b: Float, fillC: Int, lineC: Int, beatV: Float) {
        val ins = tile * 0.04f
        fill.color = fillC
        if (fillC != blockFill) fill.alpha = 210
        c.drawRect(l, t, r, b, fill)
        fill.color = Color.argb((25 + beatV * 35).toInt(), 255, 255, 255)
        c.drawRect(l + tile * 0.25f, t + tile * 0.25f, r - tile * 0.25f, b - tile * 0.25f, fill)
        stroke.color = lineC
        c.drawRect(l + ins, t + ins, r - ins, b - ins, stroke)
    }

    private fun drawSpike(c: Canvas, l: Float, t: Float, r: Float, b: Float, up: Boolean, color: Int, ghost: Boolean) {
        path.reset()
        val m = tile * 0.06f
        if (up) {
            path.moveTo(l + m, b); path.lineTo((l + r) / 2, t + m * 2); path.lineTo(r - m, b)
        } else {
            path.moveTo(l + m, t); path.lineTo((l + r) / 2, b - m * 2); path.lineTo(r - m, t)
        }
        path.close()
        if (ghost) {
            dashed.color = Color.argb(90, Color.red(color), Color.green(color), Color.blue(color))
            c.drawPath(path, dashed)
            return
        }
        fill.color = Color.rgb(16, 12, 36)
        c.drawPath(path, fill)
        stroke.color = color
        c.drawPath(path, stroke)
    }

    private fun drawGround(c: Canvas, w: Float, h: Float) {
        fill.color = Color.rgb(12, 8, 30)
        c.drawRect(0f, groundY, w, h, fill)
        fill.color = Color.argb(30, 255, 255, 255)
        var gx = floor(camX)
        while ((gx - camX) * tile < w) {
            val px = (gx - camX) * tile
            c.drawRect(px, groundY + tile * 0.15f, px + 2f, h, fill)
            gx += 1f
        }
        val pc = phaseColor(sim.phase)
        fill.color = Color.argb((90 + beat * 120).toInt(), Color.red(pc), Color.green(pc), Color.blue(pc))
        c.drawRect(0f, groundY - tile * 0.04f, w, groundY + tile * 0.12f, fill)
        fill.color = Color.WHITE
        c.drawRect(0f, groundY - 1.5f, w, groundY + 1.5f, fill)
    }

    private fun drawFinish(c: Canvas) {
        val px = sx(level.width.toFloat())
        if (px > width + tile) return
        for (i in 0 until 6) {
            fill.color = Color.argb(160 - i * 25, 255, 255, 255)
            c.drawRect(px + i * tile * 0.15f, 0f, px + i * tile * 0.15f + tile * 0.08f, groundY, fill)
        }
    }

    private fun drawPlayer(c: Canvas) {
        val s = Sim.SIZE * tile
        val pc = phaseColor(sim.phase)
        trail.forEachIndexed { i, p ->
            val a = (i + 1f) / trail.size
            fill.color = Color.argb((a * 90).toInt(), Color.red(pc), Color.green(pc), Color.blue(pc))
            val q = s * 0.35f * a
            val cx = sx(p[0] + Sim.SIZE / 2); val cy = sy(p[1] + Sim.SIZE / 2)
            c.drawRect(cx - q / 2, cy - q / 2, cx + q / 2, cy + q / 2, fill)
        }
        val l = sx(sim.x); val t = sy(sim.y + Sim.SIZE)
        val cx = l + s / 2; val cy = t + s / 2
        c.save()
        c.rotate(rot, cx, cy)
        fill.color = Color.argb((60 + phaseFlash * 120).toInt(), Color.red(pc), Color.green(pc), Color.blue(pc))
        val g = s * (0.18f + phaseFlash * 0.3f)
        c.drawRect(l - g, t - g, l + s + g, t + s + g, fill)
        if (sim.ship) {
            drawShip(c, l, t, s, pc)
        } else {
            fill.color = pc
            c.drawRect(l, t, l + s, t + s, fill)
            fill.color = Color.rgb(10, 8, 26)
            c.drawRect(l + s * 0.2f, t + s * 0.2f, l + s * 0.8f, t + s * 0.8f, fill)
            fill.color = Color.WHITE
            c.drawRect(l + s * 0.36f, t + s * 0.36f, l + s * 0.64f, t + s * 0.64f, fill)
        }
        c.restore()
    }

    /** Navicella: scafo a freccia con il cubo come cabina e la fiamma del motore. */
    private fun drawShip(c: Canvas, l: Float, t: Float, s: Float, pc: Int) {
        val flip = sim.gravity < 0
        val cy = t + s / 2
        fun yy(v: Float) = if (flip) cy - (v - cy) else v
        // fiamma
        val fl = s * (0.35f + 0.25f * abs(sin(time * 40f)))
        fill.color = Color.rgb(255, 150, 40)
        path.reset()
        path.moveTo(l - fl, yy(t + s * 0.72f)); path.lineTo(l, yy(t + s * 0.58f)); path.lineTo(l, yy(t + s * 0.9f)); path.close()
        c.drawPath(path, fill)
        // scafo
        path.reset()
        path.moveTo(l - s * 0.1f, yy(t + s * 0.55f))
        path.lineTo(l + s * 1.25f, yy(t + s * 0.72f))
        path.lineTo(l + s * 0.85f, yy(t + s * 1.0f))
        path.lineTo(l - s * 0.1f, yy(t + s * 1.0f))
        path.close()
        fill.color = pc
        c.drawPath(path, fill)
        stroke.color = Color.WHITE
        c.drawPath(path, stroke)
        // cabina (cubo piccolo)
        val q = s * 0.5f
        val qx = l + s * 0.18f
        val qy = if (flip) yy(t + s * 0.55f) else t + s * 0.55f - q
        fill.color = pc
        c.drawRect(qx, qy, qx + q, qy + q, fill)
        fill.color = Color.rgb(10, 8, 26)
        c.drawRect(qx + q * 0.25f, qy + q * 0.25f, qx + q * 0.75f, qy + q * 0.75f, fill)
    }

    private fun drawParticles(c: Canvas) {
        for (p in particles) {
            val a = (p.life * 2f).coerceAtMost(1f)
            fill.color = p.color
            fill.alpha = (a * 255).toInt()
            val q = p.size * tile
            val px = sx(p.x); val py = sy(p.y)
            c.drawRect(px - q / 2, py - q / 2, px + q / 2, py + q / 2, fill)
        }
    }

    // ───────────── interfaccia ─────────────

    private fun drawCornerCircle(c: Canvas) {
        fill.color = Color.argb(150, 10, 8, 28)
        c.drawCircle(cornerButtonX(), cornerButtonY(), cornerButtonR(), fill)
        stroke.color = Color.argb(200, 255, 255, 255)
        c.drawCircle(cornerButtonX(), cornerButtonY(), cornerButtonR(), stroke)
    }

    private fun drawPauseIcon(c: Canvas) {
        drawCornerCircle(c)
        fill.color = Color.WHITE
        val x = cornerButtonX(); val y = cornerButtonY(); val r = cornerButtonR()
        c.drawRect(x - r * 0.35f, y - r * 0.4f, x - r * 0.1f, y + r * 0.4f, fill)
        c.drawRect(x + r * 0.1f, y - r * 0.4f, x + r * 0.35f, y + r * 0.4f, fill)
    }

    /** Icona ingranaggio = impostazioni. */
    private fun drawGear(c: Canvas) {
        drawCornerCircle(c)
        val x = cornerButtonX(); val y = cornerButtonY(); val r = cornerButtonR()
        fill.color = Color.WHITE
        c.save()
        c.rotate(time * 20f, x, y)
        for (k in 0 until 8) {
            c.save()
            c.rotate(k * 45f, x, y)
            c.drawRect(x - r * 0.12f, y - r * 0.68f, x + r * 0.12f, y - r * 0.4f, fill)
            c.restore()
        }
        c.drawCircle(x, y, r * 0.45f, fill)
        fill.color = Color.rgb(10, 8, 28)
        c.drawCircle(x, y, r * 0.2f, fill)
        c.restore()
        text.textSize = tile * 0.24f
        text.color = Color.argb(200, 255, 255, 255)
        c.drawText("IMPOSTAZIONI", x, y + r + tile * 0.4f, text)
    }

    private fun drawButton(c: Canvas, r: RectF, label: String, accent: Int, size: Float = 0.45f) {
        fill.color = Color.argb(200, 20, 14, 46)
        c.drawRoundRect(r, tile * 0.25f, tile * 0.25f, fill)
        stroke.color = accent
        c.drawRoundRect(r, tile * 0.25f, tile * 0.25f, stroke)
        // la scritta si rimpicciolisce se il pulsante è stretto
        text.textSize = minOf(tile * size, r.width() * 0.88f / (label.length * 0.62f))
        text.color = Color.WHITE
        c.drawText(label, r.centerX(), r.centerY() + text.textSize * 0.36f, text)
    }

    private fun drawHud(c: Canvas, w: Float, h: Float) {
        val bw = w * 0.4f; val bh = tile * 0.16f
        val bx = (w - bw) / 2; val by = tile * 0.45f
        fill.color = Color.argb(70, 255, 255, 255)
        rect.set(bx, by, bx + bw, by + bh)
        c.drawRoundRect(rect, bh, bh, fill)
        fill.color = phaseColor(sim.phase)
        rect.set(bx, by, bx + bw * sim.progress, by + bh)
        c.drawRoundRect(rect, bh, bh, fill)
        text.textSize = tile * 0.36f
        text.color = Color.WHITE
        c.drawText("${(sim.progress * 100).toInt()}%", w / 2, by + bh + tile * 0.45f, text)

        text.textAlign = Paint.Align.LEFT
        text.textSize = tile * 0.3f
        text.color = Color.argb(180, 255, 255, 255)
        c.drawText((if (testing) "PROVA · " else "") + "TENTATIVO $attempts", tile * 0.5f, tile * 0.65f, text)
        text.textAlign = Paint.Align.CENTER

        val r = tile * 0.32f
        val ix = tile * 0.8f; val iy = h - tile * 0.75f
        fill.color = phaseColor(sim.phase)
        c.drawCircle(ix, iy, r * (1f + phaseFlash * 0.4f), fill)
        stroke.color = phaseColor(1 - sim.phase)
        c.drawCircle(ix + r * 2.6f, iy, r * 0.7f, stroke)

        if (attempts <= 3 && mode != Mode.PAUSED) {
            val a = if (attempts <= 1) 110 else 55
            text.textSize = tile * 0.42f
            text.color = Color.argb(a, 255, 255, 255)
            c.drawText("◀ CAMBIA COLORE", w * 0.25f, h - tile * 0.55f, text)
            c.drawText(if (sim.ship) "TOCCA PER SALIRE ▶" else "SALTA ▶", w * 0.72f, h - tile * 0.55f, text)
            fill.color = Color.argb(a / 4, 255, 255, 255)
            c.drawRect(w / 2 - 1f, groundY + tile * 0.3f, w / 2 + 1f, h - tile * 0.2f, fill)
        }
    }

    private fun drawMenu(c: Canvas, w: Float, h: Float) {
        fill.color = Color.argb(150, 6, 4, 18)
        c.drawRect(0f, 0f, w, h, fill)

        val ty = h * 0.34f
        text.textSize = tile * 1.7f
        val off = tile * 0.06f * (1f + beat)
        text.color = Color.argb(200, Color.red(cyan), Color.green(cyan), Color.blue(cyan))
        c.drawText("BATTITO", w / 2 - off, ty, text)
        text.color = Color.argb(200, Color.red(magenta), Color.green(magenta), Color.blue(magenta))
        c.drawText("BATTITO", w / 2 + off, ty, text)
        text.color = Color.WHITE
        c.drawText("BATTITO", w / 2, ty, text)

        text.textSize = tile * 0.36f
        text.color = Color.argb(220, 255, 255, 255)
        c.drawText(level.name.uppercase() + "  ·  MIGLIORE $best%", w / 2, ty + tile * 0.9f, text)

        text.textSize = tile * 0.3f
        text.color = Color.argb(170, 255, 255, 255)
        c.drawText("DESTRA: salta (tieni premuto per saltare di continuo)", w / 2, ty + tile * 1.9f, text)
        c.drawText("SINISTRA: cambia colore. Il tuo colore è solido, l'altro è un fantasma.", w / 2, ty + tile * 2.4f, text)
        c.drawText("TASTO ⇅ in basso a destra: tienilo premuto per invertire la gravità.", w / 2, ty + tile * 2.9f, text)

        val pulse = 0.55f + 0.45f * sin(time * 4f)
        text.textSize = tile * 0.48f
        text.color = Color.argb((pulse * 255).toInt(), 255, 255, 255)
        c.drawText("TOCCA PER GIOCARE", w / 2, ty + tile * 3.75f, text)

        drawButton(c, makerButton(rect), "CREA LE TUE MAPPE", yellow, 0.4f)

        text.textAlign = Paint.Align.LEFT
        text.textSize = tile * 0.26f
        text.color = Color.argb(140, 255, 255, 255)
        c.drawText(versionLabel, tile * 0.5f, h - tile * 0.5f, text)
        text.textAlign = Paint.Align.CENTER
    }

    private fun drawPauseMenu(c: Canvas, w: Float, h: Float) {
        fill.color = Color.argb(170, 6, 4, 18)
        c.drawRect(0f, 0f, w, h, fill)
        text.textSize = tile * 0.9f
        text.color = Color.WHITE
        c.drawText("PAUSA", w / 2, h * 0.27f, text)
        drawButton(c, pauseButton(0, rect), "RIPRENDI", cyan)
        drawButton(c, pauseButton(1, rect), "IMPOSTAZIONI", Color.WHITE)
        drawButton(c, pauseButton(2, rect), if (testing) "EDITOR" else "MENU", magenta)
    }

    private fun drawSettings(c: Canvas, w: Float, h: Float) {
        fill.color = Color.argb(170, 6, 4, 18)
        c.drawRect(0f, 0f, w, h, fill)
        val p = panel(RectF())
        fill.color = panelFill
        c.drawRoundRect(p, tile * 0.35f, tile * 0.35f, fill)
        stroke.color = Color.argb(160, 140, 124, 255)
        c.drawRoundRect(p, tile * 0.35f, tile * 0.35f, stroke)

        text.textSize = tile * 0.7f
        text.color = Color.WHITE
        c.drawText("IMPOSTAZIONI", w / 2, p.top + tile * 1.1f, text)

        drawSliderRow(c, 0, "MUSICA", cyan)
        drawSliderRow(c, 1, "EFFETTI", magenta)

        // Vibrazione
        val vy = settingsRowY(2)
        drawRowLabel(c, "VIBRAZIONE", vy)
        val on = settings.vibration
        val tw = tile * 1.8f; val th = tile * 0.8f
        val tl = trackLeft()
        rect.set(tl, vy - th / 2, tl + tw, vy + th / 2)
        fill.color = if (on) cyan else Color.argb(80, 255, 255, 255)
        c.drawRoundRect(rect, th / 2, th / 2, fill)
        fill.color = Color.WHITE
        c.drawCircle(if (on) tl + tw - th / 2 else tl + th / 2, vy, th * 0.38f, fill)
        text.textAlign = Paint.Align.LEFT
        text.textSize = tile * 0.4f
        c.drawText(if (on) "SÌ" else "NO", tl + tw + tile * 0.4f, vy + tile * 0.14f, text)
        text.textAlign = Paint.Align.CENTER

        drawButton(c, backButton(rect), "INDIETRO", Color.WHITE)
    }

    private fun drawRowLabel(c: Canvas, label: String, y: Float) {
        text.textAlign = Paint.Align.LEFT
        text.textSize = tile * 0.42f
        text.color = Color.WHITE
        c.drawText(label, panel(tmpPanel).left + tile * 0.7f, y + tile * 0.15f, text)
        text.textAlign = Paint.Align.CENTER
    }

    private fun drawSliderRow(c: Canvas, row: Int, label: String, accent: Int) {
        val y = settingsRowY(row)
        drawRowLabel(c, label, y)
        val l = trackLeft(); val r = trackRight()
        val v = volume(row)
        val th = tile * 0.18f
        fill.color = Color.argb(70, 255, 255, 255)
        rect.set(l, y - th / 2, r, y + th / 2)
        c.drawRoundRect(rect, th, th, fill)
        fill.color = accent
        rect.set(l, y - th / 2, l + (r - l) * v, y + th / 2)
        c.drawRoundRect(rect, th, th, fill)
        val kx = l + (r - l) * v
        fill.color = Color.WHITE
        c.drawCircle(kx, y, tile * (if (dragSlider == row) 0.36f else 0.3f), fill)

        // pulsanti − e +
        for ((bx, sign) in listOf(minusX() to "−", plusX() to "+")) {
            stroke.color = Color.argb(200, 255, 255, 255)
            c.drawCircle(bx, y, tile * 0.38f, stroke)
            text.textSize = tile * 0.5f
            text.color = Color.WHITE
            c.drawText(sign, bx, y + tile * 0.17f, text)
        }
        text.textAlign = Paint.Align.LEFT
        text.textSize = tile * 0.42f
        text.color = Color.WHITE
        c.drawText("${(v * 100).roundToInt()}%", plusX() + tile * 0.6f, y + tile * 0.15f, text)
        text.textAlign = Paint.Align.CENTER
    }

    private fun drawWin(c: Canvas, w: Float, h: Float) {
        fill.color = Color.argb(140, 6, 4, 18)
        c.drawRect(0f, 0f, w, h, fill)
        text.textSize = tile * 1.2f
        text.color = Color.WHITE
        c.drawText("COMPLETATO!", w / 2, h * 0.4f, text)
        text.textSize = tile * 0.42f
        c.drawText("Tentativi: $attempts", w / 2, h * 0.4f + tile * 1.1f, text)
        if (stateTimer <= 0f) {
            text.color = Color.argb(200, 255, 255, 255)
            c.drawText("Tocca per tornare al menu", w / 2, h * 0.4f + tile * 2.1f, text)
        }
    }

    // ═════════════════════════ sezione CREA ═════════════════════════

    private val editorView get() = mode == Mode.EDITOR || mode == Mode.EDIT_MENU

    /** Pezzi della tavolozza. 'H' = scorri la vista, 'X' = gomma, gli altri sono celle del livello. */
    private val palette = "HX#CM^vcmpoNQ<>UD"

    private fun pieceName(ch: Char): String = when (ch) {
        'H' -> "SCORRI: trascina per muovere la vista"
        'X' -> "GOMMA"
        '#' -> "BLOCCO"
        'C' -> "BLOCCO CIANO (solido quando sei ciano)"
        'M' -> "BLOCCO MAGENTA (solido quando sei magenta)"
        '^' -> "SPUNTONE"
        'v' -> "SPUNTONE APPESO"
        'c' -> "SPUNTONE CIANO"
        'm' -> "SPUNTONE MAGENTA"
        'p' -> "PEDANA (salto alto)"
        'o' -> "ANELLO (tocca mentre lo attraversi)"
        'N' -> "PORTALE NAVICELLA"
        'Q' -> "PORTALE CUBO"
        '<' -> "PORTALE SPECCHIO"
        '>' -> "FINE SPECCHIO"
        'U' -> "PORTALE SOTTOSOPRA"
        else -> "PORTALE GRAVITÀ NORMALE"
    }

    private fun toast(t: String) { msg = t; msgT = 1.8f }

    // ───── schermata delle mappe ─────

    private fun openMaker() {
        testing = false
        slot = -1
        mode = Mode.MAKER
        jumpPointers.clear(); gravityPointers.clear(); syncInput()
        particles.clear()
        if (level !== Levels.primo) setLevel(Levels.primo)
        sim.reset(); mirrorAnim = 1f
        for (i in 0 until MapStore.SLOTS) {
            slotLevels[i] = store.load(i)
            slotBitmaps[i] = slotLevels[i]?.let { mapBitmap(it) }
        }
        audio.playMenuLoop()
    }

    private fun makerButton(out: RectF): RectF {
        val bw = tile * 6.4f; val bh = tile * 1.0f
        val cy = height - tile * 1.1f
        return out.apply { set(width / 2f - bw / 2, cy - bh / 2, width / 2f + bw / 2, cy + bh / 2) }
    }

    private fun makerBack(out: RectF): RectF = out.apply { set(tile * 0.4f, tile * 0.35f, tile * 3.6f, tile * 1.25f) }

    private fun card(i: Int, out: RectF): RectF {
        val left = tile * 0.6f; val right = width - tile * 0.6f
        val top = tile * 1.7f; val bottom = height - tile * 0.45f
        val gap = tile * 0.4f
        val cw = (right - left - gap * 2) / 3f
        val ch = (bottom - top - gap) / 2f
        val col = i % 3; val row = i / 3
        val l = left + col * (cw + gap); val t = top + row * (ch + gap)
        return out.apply { set(l, t, l + cw, t + ch) }
    }

    /** I due pulsanti in fondo a una scheda: 0 = sinistra, 1 = destra. */
    private fun cardButton(i: Int, k: Int, out: RectF): RectF {
        val cr = card(i, out)
        val pad = tile * 0.25f
        val bw = (cr.width() - pad * 3) / 2
        val l = cr.left + pad + k * (bw + pad)
        val b = cr.bottom - pad
        return out.apply { set(l, b - tile * 0.9f, l + bw, b) }
    }

    private fun previewRect(i: Int, out: RectF): RectF {
        val cr = card(i, out)
        return out.apply { set(cr.left + tile * 0.25f, cr.top + tile * 0.95f, cr.right - tile * 0.25f, cr.bottom - tile * 1.75f) }
    }

    private fun onMakerDown(x: Float, y: Float) {
        if (makerBack(rect).contains(x, y)) { click(); goToMenu(); return }
        for (i in 0 until MapStore.SLOTS) {
            if (!card(i, rect).contains(x, y)) continue
            val k = (0..1).firstOrNull { cardButton(i, it, rect).contains(x, y) } ?: return
            click()
            val l = slotLevels[i]
            if (l != null) {
                if (k == 0) openEditor(i, l) else playSlot(i, l)
            } else {
                val nl = if (k == 0) MapStore.empty(MapStore.slotName(i)) else MapStore.copyOf(Levels.primo, MapStore.slotName(i))
                store.save(i, nl)
                settings.saveBest(nl, 0)
                openEditor(i, nl)
            }
            return
        }
    }

    private fun playSlot(i: Int, l: Level) {
        slot = i
        testing = false
        setLevel(l)
        attempts = 0
        startRun()
    }

    // ───── editor ─────

    private fun openEditor(i: Int, l: Level) {
        slot = i
        testing = false
        setLevel(l)
        sim.reset(); mirrorAnim = 1f
        undo.clear()
        editDirty = false
        editCam = -1f
        confirmDelete = false
        mode = Mode.EDITOR
        toast("Tocca per mettere un pezzo · trascina per disegnare · due dita per scorrere")
        audio.playMenuLoop()
    }

    private fun backToEditor() {
        testing = false
        mode = Mode.EDITOR
        jumpPointers.clear(); gravityPointers.clear(); syncInput()
        particles.clear()
        sim.reset(); mirrorAnim = 1f
        audio.playMenuLoop()
    }

    private fun saveCurrent() {
        if (slot < 0 || !editDirty) return
        store.save(slot, level)
        settings.saveBest(level, 0)      // mappa cambiata: il record va rifatto
        best = 0
        editDirty = false
    }

    private fun startTest(fromHere: Boolean) {
        saveCurrent()
        testing = true
        testFrom = if (fromHere) (editCam + 2f).toInt().coerceIn(0, level.width - 1) else 0
        attempts = 0
        startRun()
    }

    /** Prova "da qui": ricostruisce lo stato dei portali fino a quella colonna e trova un punto libero. */
    private fun placeForTest() {
        var ship = false; var mirror = false; var grav = 1
        for (col in 0..testFrom) when (level.portalAt(col)) {
            'N' -> ship = true; 'Q' -> ship = false
            '<' -> mirror = true; '>' -> mirror = false
            'U' -> grav = -1; 'D' -> grav = 1
        }
        fun free(ch: Char) = ch == '.' || ch == 'o' || ch in Level.PORTALS
        val order = if (grav > 0 || ship) (0 until level.height) else (level.height - 1 downTo 0)
        var row = 0
        for (r in order) if (free(level.at(testFrom, r)) && free(level.at(testFrom + 1, r))) { row = r; break }
        val py = if (grav < 0 && !ship) row + 1f - Sim.SIZE else row.toFloat()
        sim.startAt(testFrom.toFloat(), py, 0, ship, mirror, grav)
        if (sim.overlapsSolid()) sim.togglePhase()   // dentro un blocco ciano: parti magenta
        if (!sim.alive) sim.startAt(testFrom.toFloat(), py, 0, ship, mirror, grav)
    }

    private fun topBarH() = tile * 1.2f

    /** Pulsanti in alto: 0 menu, 1 annulla, 2 prova dall'inizio, 3 prova da qui. */
    private val editLabels = arrayOf("MENU", "ANNULLA", "▶ INIZIO", "▶ DA QUI")
    private val editWidths = floatArrayOf(2.0f, 2.6f, 2.6f, 2.6f)
    private fun editButton(i: Int, out: RectF): RectF {
        var l = tile * 0.3f
        for (k in 0 until i) l += tile * (editWidths[k] + 0.2f)
        return out.apply { set(l, tile * 0.15f, l + tile * editWidths[i], tile * 1.05f) }
    }

    private fun miniRect(out: RectF): RectF {
        val l = editButton(3, out).right + tile * 0.35f
        return out.apply { set(l, tile * 0.2f, width - tile * 0.3f, tile * 1.0f) }
    }

    private fun paletteSize() = minOf(tile * 1.15f, (width - tile * 0.6f) / palette.length - tile * 0.08f)
    private fun paletteRect(i: Int, out: RectF): RectF {
        val s = paletteSize(); val gap = tile * 0.08f
        val total = palette.length * s + (palette.length - 1) * gap
        val l = (width - total) / 2 + i * (s + gap)
        val cy = groundY + (height - groundY) / 2 + tile * 0.05f
        return out.apply { set(l, cy - s / 2, l + s, cy + s / 2) }
    }

    private fun viewCols() = width / tile
    private fun clampCam(v: Float) = v.coerceIn(-2f, level.width - viewCols() + 2f)

    private fun onEditorDown(id: Int, x: Float, y: Float, pointers: Int) {
        if (pointers >= 2) {
            // seconda dita: si scorre la vista e il tratto appena iniziato si annulla
            if (paintPointer >= 0) cancelStroke()
            panPointer = id; panLastX = x
            return
        }
        when {
            y < topBarH() -> {
                for (i in 0..3) if (editButton(i, rect).contains(x, y)) {
                    click()
                    when (i) {
                        0 -> { mode = Mode.EDIT_MENU; confirmDelete = false }
                        1 -> undoLast()
                        2 -> startTest(false)
                        3 -> startTest(true)
                    }
                    return
                }
                if (miniRect(rect).contains(x, y)) { miniPointer = id; scrollToMini(x) }
            }
            y > groundY + tile * 0.1f -> {
                for (i in palette.indices) if (paletteRect(i, rect).let { it.inset(-tile * 0.04f, -tile * 0.15f); it.contains(x, y) }) {
                    tool = i; click()
                    toast(pieceName(palette[i]))
                    return
                }
            }
            palette[tool] == 'H' -> { panPointer = id; panLastX = x }
            else -> beginStroke(id, x, y)
        }
    }

    private fun onEditorMove(e: MotionEvent) {
        if (paintPointer >= 0) {
            val pi = e.findPointerIndex(paintPointer)
            if (pi >= 0) {
                // si riempiono anche le celle saltate con un trascinamento veloce
                val nx = e.getX(pi); val ny = e.getY(pi)
                val n = (hypot(nx - lastPX, ny - lastPY) / (tile * 0.3f)).toInt().coerceAtLeast(1)
                for (k in 1..n) paintAt(lastPX + (nx - lastPX) * k / n, lastPY + (ny - lastPY) * k / n, false)
                lastPX = nx; lastPY = ny
            }
        }
        if (panPointer >= 0) {
            val pi = e.findPointerIndex(panPointer)
            if (pi >= 0) {
                editCam = clampCam(editCam - (e.getX(pi) - panLastX) / tile)
                panLastX = e.getX(pi)
            }
        }
        if (miniPointer >= 0) {
            val pi = e.findPointerIndex(miniPointer)
            if (pi >= 0) scrollToMini(e.getX(pi))
        }
    }

    private fun scrollToMini(x: Float) {
        val r = miniRect(rect)
        val f = ((x - r.left) / r.width()).coerceIn(0f, 1f)
        editCam = clampCam(f * level.width - viewCols() / 2f)
    }

    private fun beginStroke(id: Int, x: Float, y: Float) {
        paintPointer = id
        strokeSnapshot = level.rows()
        strokeChanged = false
        lastPaintCell = -1
        lastPX = x; lastPY = y
        paintAt(x, y, true)
    }

    private fun endStroke() {
        val snap = strokeSnapshot
        if (strokeChanged && snap != null) {
            undo.addLast(snap)
            while (undo.size > 60) undo.removeFirst()
            editDirty = true
        }
        paintPointer = -1; strokeSnapshot = null
    }

    private fun cancelStroke() {
        strokeSnapshot?.let { if (strokeChanged) { level.setRows(it); miniDirty = true } }
        paintPointer = -1; strokeSnapshot = null
    }

    private fun undoLast() {
        val last = undo.removeLastOrNull()
        if (last == null) { toast("Niente da annullare"); return }
        level.setRows(last)
        editDirty = true; miniDirty = true
    }

    private fun paintAt(x: Float, y: Float, first: Boolean) {
        if (y < topBarH() || y > groundY) return
        val col = floor(editCam + x / tile).toInt()
        val row = floor((groundY - y) / tile).toInt()
        if (col !in 0 until level.width || row !in 0 until level.height) return
        val key = col * 16 + row
        if (key == lastPaintCell) return
        lastPaintCell = key
        val t = palette[tool]
        val cur = level.at(col, row)
        if (first) paintErase = t == 'X' || cur == t      // toccare lo stesso pezzo lo toglie
        if (!first && t in Level.PORTALS && !paintErase) return   // i portali si mettono uno alla volta
        if (paintErase) {
            if (cur == '.') return
            level.set(col, row, '.')
        } else {
            if (cur == t) return
            if (t in Level.PORTALS) for (yy in 0 until level.height) if (level.at(col, yy) in Level.PORTALS) level.set(col, yy, '.')
            level.set(col, row, t)
            if (first) audio.click()
        }
        strokeChanged = true; miniDirty = true
    }

    private fun onEditMenuDown(x: Float, y: Float) {
        when {
            pauseButton(0, rect).contains(x, y) -> { click(); mode = Mode.EDITOR; confirmDelete = false }
            pauseButton(1, rect).contains(x, y) -> { click(); saveCurrent(); openMaker() }
            pauseButton(2, rect).contains(x, y) -> {
                click()
                if (!confirmDelete) confirmDelete = true
                else {
                    store.delete(slot)
                    settings.saveBest(level, 0)
                    editDirty = false
                    openMaker()
                }
            }
        }
    }

    // ───── disegno della sezione CREA ─────

    private fun pieceColor(ch: Char): Int = when (ch) {
        '#' -> blockLine
        'C', 'c' -> cyan
        'M', 'm' -> magenta
        '^', 'v' -> Color.rgb(245, 240, 255)
        'p', 'o' -> yellow
        else -> portalColor(ch)
    }

    /** Miniatura della mappa: un pixel per cella. */
    private fun mapBitmap(l: Level): Bitmap {
        val b = Bitmap.createBitmap(l.width, l.height, Bitmap.Config.ARGB_8888)
        for (x in 0 until l.width) {
            val p = l.portalAt(x)
            for (y in 0 until l.height) {
                val ch = l.at(x, y)
                val col = when {
                    ch != '.' -> pieceColor(ch)
                    p != '.' -> Color.argb(90, Color.red(portalColor(p)), Color.green(portalColor(p)), Color.blue(portalColor(p)))
                    else -> Color.TRANSPARENT
                }
                b.setPixel(x, l.height - 1 - y, col)
            }
        }
        return b
    }

    private val pixelPaint = Paint().apply { isFilterBitmap = false }

    private fun drawMapPreview(c: Canvas, b: Bitmap?, r: RectF) {
        fill.color = Color.argb(200, 6, 4, 18)
        c.drawRect(r, fill)
        if (b != null) c.drawBitmap(b, null, r, pixelPaint)
        fill.color = Color.argb(160, Color.red(cyan), Color.green(cyan), Color.blue(cyan))
        c.drawRect(r.left, r.bottom - 2f, r.right, r.bottom, fill)
    }

    private fun drawMaker(c: Canvas, w: Float, h: Float) {
        camX = time * 2f
        c.drawRect(0f, 0f, w, h, bg)
        drawBackdrop(c, w)
        fill.color = Color.argb(150, 6, 4, 18)
        c.drawRect(0f, 0f, w, h, fill)

        text.textSize = tile * 0.7f
        text.color = Color.WHITE
        c.drawText("CREA LE TUE MAPPE", w / 2, tile * 1.15f, text)
        drawButton(c, makerBack(rect), "◀ MENU", Color.WHITE, 0.38f)

        for (i in 0 until MapStore.SLOTS) {
            val l = slotLevels[i]
            val cr = card(i, RectF())
            fill.color = panelFill
            c.drawRoundRect(cr, tile * 0.3f, tile * 0.3f, fill)
            stroke.color = if (l != null) Color.argb(170, 140, 124, 255) else Color.argb(90, 255, 255, 255)
            c.drawRoundRect(cr, tile * 0.3f, tile * 0.3f, stroke)

            text.textAlign = Paint.Align.LEFT
            text.textSize = tile * 0.42f
            text.color = Color.WHITE
            c.drawText(l?.name ?: MapStore.slotName(i), cr.left + tile * 0.3f, cr.top + tile * 0.65f, text)
            text.textAlign = Paint.Align.RIGHT
            text.textSize = tile * 0.3f
            if (l != null) {
                val b = settings.best(l)
                text.color = if (b >= 100) Color.rgb(90, 255, 140) else Color.argb(190, 255, 255, 255)
                c.drawText(if (b >= 100) "✓ COMPLETATA" else "MIGLIORE $b%", cr.right - tile * 0.3f, cr.top + tile * 0.62f, text)
            } else {
                text.color = Color.argb(140, 255, 255, 255)
                c.drawText("LIBERO", cr.right - tile * 0.3f, cr.top + tile * 0.62f, text)
            }
            text.textAlign = Paint.Align.CENTER

            val pr = previewRect(i, RectF())
            if (l != null) {
                drawMapPreview(c, slotBitmaps[i], pr)
                text.textSize = tile * 0.26f
                text.color = Color.argb(160, 255, 255, 255)
                c.drawText("${l.pieces()} pezzi", pr.centerX(), pr.bottom + tile * 0.36f, text)
                drawButton(c, cardButton(i, 0, rect), "MODIFICA", cyan, 0.36f)
                drawButton(c, cardButton(i, 1, rect), "GIOCA", magenta, 0.36f)
            } else {
                text.textSize = tile * 0.36f
                text.color = Color.argb(170, 255, 255, 255)
                c.drawText("+ NUOVA MAPPA", pr.centerX(), pr.centerY() + tile * 0.12f, text)
                drawButton(c, cardButton(i, 0, rect), "VUOTA", yellow, 0.36f)
                drawButton(c, cardButton(i, 1, rect), "COPIA PRIMO BATTITO", yellow, 0.36f)
            }
        }
    }

    private fun drawEditor(c: Canvas, w: Float, h: Float) {
        if (editCam < -1.5f) editCam = -1f
        editCam = clampCam(editCam)
        camX = editCam
        c.drawRect(0f, 0f, w, h, bg)
        drawBackdrop(c, w)
        drawEditorGrid(c, w)
        drawLevel(c, w)
        drawGround(c, w, h)
        drawFinish(c)
        // punto di partenza
        if (sx(0f) > -tile) {
            stroke.color = cyan
            val s = Sim.SIZE * tile
            c.drawRect(sx(0f), sy(Sim.SIZE), sx(0f) + s, sy(0f), stroke)
            text.textSize = tile * 0.24f
            text.color = cyan
            c.drawText("VIA", sx(0f) + s / 2, sy(Sim.SIZE) - tile * 0.15f, text)
        }

        // barra in alto
        fill.color = Color.argb(235, 10, 8, 28)
        c.drawRect(0f, 0f, w, topBarH(), fill)
        fill.color = Color.argb(120, 140, 124, 255)
        c.drawRect(0f, topBarH() - 2f, w, topBarH(), fill)
        val accents = intArrayOf(Color.WHITE, Color.WHITE, Color.rgb(90, 255, 140), Color.rgb(90, 255, 140))
        for (i in 0..3) drawButton(c, editButton(i, rect), editLabels[i], accents[i], 0.36f)
        val mr = miniRect(RectF())
        if (miniDirty || miniBitmap == null) { miniBitmap = mapBitmap(level); miniDirty = false }
        drawMapPreview(c, miniBitmap, mr)
        val vl = mr.left + mr.width() * (editCam / level.width)
        val vr = mr.left + mr.width() * ((editCam + viewCols()) / level.width)
        stroke.color = Color.WHITE
        c.drawRect(maxOf(vl, mr.left), mr.top - 3f, minOf(vr, mr.right), mr.bottom + 3f, stroke)

        // tavolozza in basso
        fill.color = Color.argb(225, 10, 8, 28)
        c.drawRect(0f, groundY + tile * 0.12f, w, h, fill)
        for (i in palette.indices) drawPaletteItem(c, i)

        // pezzo scelto e messaggi
        text.textAlign = Paint.Align.LEFT
        text.textSize = tile * 0.3f
        text.color = Color.argb(200, 255, 255, 255)
        c.drawText("PEZZO: " + pieceName(palette[tool]), tile * 0.4f, topBarH() + tile * 0.8f, text)
        text.textAlign = Paint.Align.CENTER
        if (msgT > 0f && mode == Mode.EDITOR) {
            text.textSize = tile * 0.34f
            val tw = text.measureText(msg) + tile * 0.8f
            val my = topBarH() + tile * 1.6f
            fill.color = Color.argb((minOf(1f, msgT * 2f) * 210).toInt(), 10, 8, 28)
            rect.set(w / 2 - tw / 2, my - tile * 0.45f, w / 2 + tw / 2, my + tile * 0.25f)
            c.drawRoundRect(rect, tile * 0.2f, tile * 0.2f, fill)
            text.color = Color.argb((minOf(1f, msgT * 2f) * 255).toInt(), 255, 255, 255)
            c.drawText(msg, w / 2, my, text)
        }

        if (mode == Mode.EDIT_MENU) {
            fill.color = Color.argb(185, 6, 4, 18)
            c.drawRect(0f, 0f, w, h, fill)
            text.textSize = tile * 0.8f
            text.color = Color.WHITE
            c.drawText(level.name, w / 2, h * 0.27f, text)
            text.textSize = tile * 0.3f
            text.color = Color.argb(170, 255, 255, 255)
            c.drawText("${level.pieces()} pezzi · le modifiche si salvano da sole", w / 2, h * 0.27f + tile * 0.6f, text)
            drawButton(c, pauseButton(0, rect), "CONTINUA", cyan)
            drawButton(c, pauseButton(1, rect), "SALVA ED ESCI", Color.WHITE)
            drawButton(c, pauseButton(2, rect), if (confirmDelete) "TOCCA ANCORA: ELIMINA" else "ELIMINA MAPPA", magenta)
        }
    }

    private fun drawEditorGrid(c: Canvas, w: Float) {
        val top = sy(Sim.WORLD_TOP)
        // fuori dalla mappa: zona scura
        fill.color = Color.argb(140, 0, 0, 0)
        if (sx(0f) > 0f) c.drawRect(0f, top, sx(0f), groundY, fill)
        if (sx(level.width.toFloat()) < w) c.drawRect(sx(level.width.toFloat()), top, w, groundY, fill)
        // tetto del mondo
        fill.color = Color.argb(90, 255, 150, 40)
        c.drawRect(0f, top - 1.5f, w, top + 1.5f, fill)
        for (r in 1 until level.height) {
            fill.color = Color.argb(16, 255, 255, 255)
            c.drawRect(0f, sy(r.toFloat()) - 0.5f, w, sy(r.toFloat()) + 0.5f, fill)
        }
        val from = floor(camX).toInt(); val to = (camX + w / tile).toInt() + 1
        text.textAlign = Paint.Align.LEFT
        text.textSize = tile * 0.24f
        for (col in from..to) {
            if (col < 0 || col > level.width) continue
            val px = sx(col.toFloat())
            val bar = col % 16 == 0
            fill.color = Color.argb(if (bar) 70 else 16, 255, 255, 255)
            c.drawRect(px - (if (bar) 1.5f else 0.5f), top, px + (if (bar) 1.5f else 0.5f), groundY, fill)
            if (bar && col < level.width) {
                text.color = Color.argb(150, 255, 255, 255)
                c.drawText("${col / 16 + 1}", px + tile * 0.08f, top + tile * 0.3f, text)
            }
        }
        text.textAlign = Paint.Align.CENTER
    }

    private fun drawPaletteItem(c: Canvas, i: Int) {
        val r = paletteRect(i, RectF())
        val ch = palette[i]
        val sel = i == tool
        fill.color = if (sel) Color.argb(230, 40, 30, 90) else Color.argb(160, 20, 14, 46)
        c.drawRoundRect(r, tile * 0.18f, tile * 0.18f, fill)
        stroke.color = if (sel) yellow else Color.argb(90, 255, 255, 255)
        c.drawRoundRect(r, tile * 0.18f, tile * 0.18f, stroke)
        val s = r.width() * 0.62f
        val l = r.centerX() - s / 2; val t = r.centerY() - s / 2
        when (ch) {
            'H' -> {
                text.textSize = r.width() * 0.32f; text.color = Color.WHITE
                c.drawText("◀▶", r.centerX(), r.centerY() + text.textSize * 0.36f, text)
            }
            'X' -> {
                stroke.color = magenta
                c.drawLine(l, t, l + s, t + s, stroke); c.drawLine(l + s, t, l, t + s, stroke)
            }
            '#' -> drawBlock(c, l, t, l + s, t + s, blockFill, blockLine, 0f)
            'C' -> drawBlock(c, l, t, l + s, t + s, cyan, Color.WHITE, 0f)
            'M' -> drawBlock(c, l, t, l + s, t + s, magenta, Color.WHITE, 0f)
            '^' -> drawSpike(c, l, t, l + s, t + s, true, Color.rgb(245, 240, 255), false)
            'v' -> drawSpike(c, l, t, l + s, t + s, false, Color.rgb(245, 240, 255), false)
            'c' -> drawSpike(c, l, t, l + s, t + s, true, cyan, false)
            'm' -> drawSpike(c, l, t, l + s, t + s, true, magenta, false)
            'p' -> {
                fill.color = yellow
                rect.set(l, t + s * 0.7f, l + s, t + s)
                c.drawRoundRect(rect, s * 0.1f, s * 0.1f, fill)
            }
            'o' -> {
                stroke.color = yellow
                c.drawCircle(r.centerX(), r.centerY(), s * 0.42f, stroke)
            }
            else -> {
                val col = portalColor(ch)
                rect.set(r.centerX() - s * 0.28f, t - s * 0.1f, r.centerX() + s * 0.28f, t + s * 1.1f)
                fill.color = Color.argb(90, Color.red(col), Color.green(col), Color.blue(col))
                c.drawRoundRect(rect, s * 0.28f, s * 0.28f, fill)
                stroke.color = col
                c.drawRoundRect(rect, s * 0.28f, s * 0.28f, stroke)
                val lab = when (ch) { 'N' -> "N"; 'Q' -> "Q"; '<' -> "⇄"; '>' -> "⇄"; 'U' -> "⇅"; else -> "⇅" }
                text.textSize = s * 0.42f; text.color = Color.WHITE
                c.drawText(lab, r.centerX(), r.centerY() + text.textSize * 0.36f, text)
                if (ch == '>' || ch == 'D') {   // "fine": barretta sotto
                    fill.color = Color.WHITE
                    c.drawRect(r.centerX() - s * 0.2f, t + s * 1.0f, r.centerX() + s * 0.2f, t + s * 1.06f, fill)
                }
            }
        }
    }
}
