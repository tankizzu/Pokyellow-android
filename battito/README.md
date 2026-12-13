# Battito — prototipo

Runner ritmico a un tocco per Android, ispirato al genere di Geometry Dash ma con una meccanica propria:
**il cambio di fase**. Il cubo è ciano o magenta: *i blocchi del tuo colore sono solidi, quelli
dell'altro colore sono fantasmi*. I muri colorati non si saltano: li attraversi solo cambiando colore
al momento giusto, e le piattaforme colorate ti reggono solo se sei del loro colore.
Se cambi colore mentre sei dentro un blocco che diventa solido, muori.

## Livello e musica
"Primo Battito" dura 90 secondi (768 colonne) ed è agganciato al brano: 16 colonne = 1 battuta a 128 BPM.
Le sezioni del livello cadono sulle sezioni della musica (intro, crescendo, drop, pausa, secondo drop, outro).

La musica è **originale e generata dal gioco stesso** (`Synth.kt` + `Song.kt`): un piccolo sintetizzatore
suona la partitura in tempo reale. Nessun file audio, nessuna licenza: è tutta del progetto.
Per ascoltarla sul computer: `./gradlew testDebugUnitTest -Pbattito.wav=/percorso/brano.wav`.

## Impostazioni
Ingranaggio in alto a destra nel menu (in partita: pausa → Impostazioni):
volume musica, volume effetti (passi del 5%, cursore trascinabile o −/+), vibrazione sì/no.
Anche i tasti volume del telefono regolano l'audio del gioco.

## Aggiornamenti
Ogni APK consegnato ha un numero di aggiornamento (`aggiornamento` in `app/build.gradle.kts`):
compare nel menu in basso a sinistra e nel nome del file (`app/build/dist/Battito-aggN-vX.apk`).

| Agg. | Versione | Novità |
|---|---|---|
| 1 | 0.1.0 | Prototipo: cubo, salto, cambio di fase, livello breve |
| 2 | 0.2.0 | Livello completo da 90 s, musica originale, impostazioni volume, pausa |
| 3 | 0.3.0 | Navicella, portali (navicella/cubo, specchio, sottosopra), tasto gravità, numero di aggiornamento |
| 4 | 0.4.0 | Mappa "Leo" fatta con l'editor (`tools/editor.html`): spuntoni appesi e massi nell'intro, nuovi spuntoni colorati, muro ciano spostato, mini tratto in navicella e scalinata nel drop |
| 5 | 0.5.0 | Mappa "Versione 0.2": più spuntoni e una pedana nel drop, scalinata a gradini prima del corridoio, portale navicella alla colonna 267 che porta la nave fino al portale cubo della colonna 502, muro e spuntoni appesi al soffitto nel corridoio |
| 6 | 0.6.0 | Mappa "Versione 0.3": masso dell'intro alleggerito (più spazio sotto gli spuntoni appesi), portale navicella anticipato alla colonna 266 |
| 7 | 0.7.0 | Sezione **CREA** nel gioco: 6 mappe personali, editor a griglia con tavolozza di 17 pezzi, disegno trascinando, annulla, prova dall'inizio o da qui, salvataggio automatico sul telefono |

## Crea le tue mappe
Dal menu, **CREA LE TUE MAPPE** apre 6 posti di salvataggio. Un posto libero si riempie con una mappa **VUOTA**
o con una **COPIA** di Primo Battito; un posto pieno si può **MODIFICARE** o **GIOCARE**.

Nell'editor:
- **Tavolozza in basso**: scorri ◀▶, gomma ✕, blocco, blocchi ciano/magenta, spuntoni (a terra, appesi, ciano, magenta),
  pedana, anello e i 6 portali (navicella, cubo, specchio, fine specchio, sottosopra, gravità normale).
- **Tocca** una cella per mettere il pezzo; **trascina** per disegnarne tanti; toccare lo stesso pezzo lo toglie.
  C'è un solo portale per colonna.
- **Due dita** (o lo strumento ◀▶) per scorrere; la **minimappa** in alto porta subito in un punto.
- **ANNULLA** torna indietro di un passo (fino a 60).
- **▶ INIZIO** prova la mappa dall'inizio, **▶ DA QUI** dal punto che stai guardando (con lo stato dei portali già giusto).
  Indietro/pausa → EDITOR per tornare a modificare.
- Si salva da sola. Una mappa cambiata perde il record: per vedere **✓ COMPLETATA** va finita di nuovo dall'inizio.
- La lunghezza è fissa: 768 colonne = 48 battute = 90 s, così la musica resta a tempo. I numeri sulla griglia sono le battute.

Le mappe stanno nel telefono in `files/mappe/mappa_N.txt` (nome + 8 righe con la legenda di `Level`).

## Comandi
- **Metà destra dello schermo**: salto (tieni premuto per saltare di continuo).
  In **navicella**: ogni tocco la fa salire, se non tocchi scende
- **Metà sinistra**: cambia colore
- **Tasto ⇅ in basso a destra**: finché lo tieni premuto la gravità è invertita (corri sul soffitto).
  Attenzione: dove non c'è un soffitto si precipita nel vuoto
- **Cerchio in alto a destra**: pausa
- Tastiera (emulatore): Spazio/↑ salto, X/Shift/← colore, G/↓ gravità, P/Esc pausa

## Portali
| Portale | Effetto |
|---|---|
| NAVE (arancio) | diventi navicella |
| CUBO (verde) | torni cubo |
| ⇄ (oro) | specchio: il mondo si gira e corri da destra verso sinistra; un secondo ⇄ lo rimette dritto |
| ⇅ (blu) | sottosopra: la gravità tira verso l'alto; ⇅ bianco la rimette normale |

## Struttura
| File | Contenuto |
|---|---|
| `app/src/main/java/it/battito/game/Sim.kt` | Livello a griglia + fisica deterministica a 240 Hz (Kotlin puro, senza Android) |
| `app/src/main/java/it/battito/game/Levels.kt` | Livelli disegnati come testo (legenda in `Sim.kt`), generati da `tools/livello.py` |
| `tools/livello.py` | Editor del livello per coordinate: `python3 tools/livello.py` riscrive `Levels.kt` |
| `app/src/main/java/it/battito/game/GameView.kt` | Ciclo di gioco, input multitocco, disegno su Canvas, effetti |
| `app/src/main/java/it/battito/game/Synth.kt` | Sintetizzatore (cassa, clap, charleston, basso, pad, melodia, arpeggio, effetti) |
| `app/src/main/java/it/battito/game/Song.kt` | Partitura del brano + sequencer |
| `app/src/main/java/it/battito/game/AudioEngine.kt` | Thread audio, mixer musica/effetti con volumi separati |
| `app/src/main/java/it/battito/game/Settings.kt` | Impostazioni salvate |
| `app/src/main/java/it/battito/game/MainActivity.kt` | Schermo intero, orizzontale |
| `app/src/test/.../LevelSolvableTest.kt` | Un bot cerca una corsa vincente, anche con soli 15 input al secondo (niente passaggi al fotogramma) |
| `app/src/test/.../SongTest.kt` | Il brano non satura e dura quanto il livello |
| `app/src/test/.../ScreenshotTest.kt` | Foto delle schermate sul computer: `-Pbattito.shots=/cartella` |

Nessuna libreria esterna: solo Android SDK + Kotlin.

## Compilare
```
./gradlew testDebugUnitTest   # verifica che i livelli siano completabili
./gradlew assembleDebug       # APK in app/build/outputs/apk/debug/
```

## Prossimi passi possibili
Modalità pratica con checkpoint, più livelli e selettore,
nuove modalità di movimento, editor di livelli nel gioco.
