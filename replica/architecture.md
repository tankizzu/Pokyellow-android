# Replica — Passo 2: Architettura

Legge: `replica/recon.md`, `replica/features.csv`.

## 1. Stack

Il committente ha già uno stack: questo repository è Kotlin + Jetpack Compose. Si resta lì.

| Strato | Scelta | Perché |
|---|---|---|
| Linguaggio | **Kotlin 2.4** | già usato nel progetto; lo stesso compilatore e la stessa cache di Gradle |
| Interfaccia | **Jetpack Compose** | come l'app attuale; i menu sono semplici liste e riquadri |
| Disegno del mondo | **Compose `Canvas`** con le caselle già pronte in `ImageBitmap` | niente motore di gioco esterno: la demo è piccola e 2D a caselle |
| Grafica | **pixel art scritta nel codice** (griglie di caratteri → immagini all'avvio) | originale, niente file d'immagine da gestire, si rivede nelle differenze di git |
| Audio | **`AudioTrack`** con onde quadre sintetizzate | suoni originali senza file né librerie |
| Logica di gioco | **Kotlin puro** (`core/`), senza Android | si prova sul computer con JUnit, veloce |
| Salvataggi | **file JSON** sul telefono con **kotlinx.serialization** | un giocatore, un telefono: un database sarebbe di troppo |
| Esporta/importa | **Storage Access Framework** di Android (`CreateDocument`/`OpenDocument`) | nessun permesso da chiedere, l'utente sceglie dove |
| Server, account, pagamenti | **nessuno** | deciso col committente: offline, gratuito |
| Distribuzione | **APK firmato** da installare a mano | per amici e famiglia; Play Store non serve |
| Versioni | Android min 26, target/compile 36 (SDK installato), AGP 9.5.1 | stesse del progetto principale, tranne compileSdk 36 (il 37 non è installato qui) |

Il gioco è un **progetto Gradle a parte** in `replica/game/`, così l'app attuale (quella con la ROM) non
viene toccata. Le due app hanno identificativi diversi e possono stare sullo stesso telefono.

## 2. Dati (al posto dello schema SQL)

Non c'è un database: c'è **un file di salvataggio** e un **catalogo fisso** (creature, mosse, mappe)
scritto nel codice. Le regole della skill sono adattate così:

| Regola della skill | Qui |
|---|---|
| id per riga | ogni creatura posseduta ha un `uid` (Long crescente); specie, mosse, strumenti, mappe hanno id testuali stabili (`"fiammino"`, `"braciere"`) |
| proprietario | un solo giocatore per file |
| chiavi esterne con regola di cancellazione | gli id del catalogo sono controllati al caricamento: un id sconosciuto (versione vecchia) viene tolto con un avviso nel registro, non manda in crash |
| vincoli | controllati in `SaveValidator`: squadra 1-6 (0 solo prima della scelta iniziale), box ≤ 40, livello 1-100, PV 0..max, PP 0..max, soldi 0..999 999, quantità strumenti 1..99 |
| orari in UTC | `savedAt` in millisecondi UTC; tempo di gioco in secondi |
| soldi in interi | `money: Int` (moneta di gioco, nessuna valuta) |
| accessi | il file sta nella cartella privata dell'app; nessun altro lo legge |
| versione | `version: Int` nel file; ogni cambio di formato ha una funzione di migrazione |

Formato completo: `replica/save-schema.json`.

Scrittura sicura: si scrive `save.json.tmp`, poi si rinomina su `save.json`; la versione
precedente resta in `save.json.bak`. Se `save.json` non si legge, si prova `.bak` e lo si dice al giocatore.

### Catalogo (sola lettura, nel codice)

```
Type        enum (12): NORMALE, FUOCO, ACQUA, ERBA, ELETTRO, ROCCIA, VOLANTE, INSETTO, VELENO, LOTTA, PSICO, SPETTRO
Move        id, nome, tipo, potenza, precisione, pp, effetto, probEffetto, priorità
Species     id, nome, tipi, base(pv, att, dif, vel, spe), tassoCattura, espBase, curva, mossePerLivello, evoluzione?, sprite
Item        id, nome, prezzo, uso
MapDef      id, caselle (righe di testo), collegamenti, porte, persone, incontri, musica, è al chiuso
Trainer     id, nome, classe, squadra, premio, frasi, vista
```

## 3. "API" interne

Non ci sono chiamate di rete. Le operazioni sono funzioni del codice, una tabella per flusso:

| Operazione | Cosa fa | Chi la chiama | Ingresso | Uscita | Flusso |
|---|---|---|---|---|---|
| `SaveStore.load()` | legge il salvataggio (o `.bak`) | menu iniziale | — | `GameState?` + avviso | F09 |
| `SaveStore.save(state)` | scrittura sicura | SALVA, uscita dall'app (`onStop`) | `GameState` | ok/errore | F09 |
| `SaveStore.export(uri)` / `import(uri)` | copia il file da/verso una cartella scelta | Opzioni | Uri | ok/errore (file non valido) | F09 |
| `World.step(input, dt)` | movimento, collisioni, porte, incontri, vista degli allenatori | ciclo dei fotogrammi | direzione, tocco | eventi (dialogo, lotta, cambio mappa) | F01-F03 |
| `World.interact(x,y)` | parla con chi è davanti / tocco vicino | tocco sullo schermo | casella | script | F01, F05, F06 |
| `Script.run` | sequenza di dialoghi, scelte, dare creature/strumenti, avviare lotte, bandiere | World | id script | eventi | F01, F08 |
| `Battle.start(…)` | prepara una lotta selvatica o con allenatore | World/Script | squadra, avversario | `Battle` | F02, F03 |
| `Battle.choose(action)` | un turno: mossa / cambio / strumento / fuga | schermata lotta | azione | lista di messaggi e animazioni | F02-F04 |
| `Battle.result` | vittoria, sconfitta, fuga, cattura | schermata lotta | — | esperienza, soldi, creatura presa | F02, F07 |
| `Party.gainExp` | livelli, nuove mosse, evoluzione | dopo la lotta | esperienza | eventi crescita | F04 |
| `Shop.buy/sell` | compra/vende | negozio | strumento, quantità | soldi e borsa aggiornati | F06 |
| `Center.heal` | PV, PP e stato al massimo | infermiera | — | — | F05, F07 |
| `Pc.deposit/withdraw` | sposta tra squadra e box | PC | uid | — | F10 |

**Lavori in background:** solo il salvataggio automatico all'uscita (`onStop`) e ogni 2 minuti di gioco
se è cambiato qualcosa. **Webhook:** nessuno.

## 4. Le parti che mordono

- **Ciclo di vita di Android:** l'app può essere chiusa in qualsiasi momento → salvataggio in `onStop`
  scritto in modo sicuro; la rotazione non deve ricominciare la partita (stato fuori dalla Activity, verticale bloccato).
- **Casualità e prove:** lotte e incontri usano un `Random` passato da fuori, così le prove sono ripetibili.
- **Fotogrammi:** schermi a 60/90/120 Hz → il movimento usa il tempo reale (`dt`), non il numero di fotogrammi.
- **Tocchi:** levetta e tocco per parlare non devono pestarsi i piedi (soglia di trascinamento di 12 dp).
- **Formato del salvataggio:** cambierà tra le versioni → `version` + migrazioni da subito.
- **Dimensioni dello schermo:** caselle scalate a numeri interi per avere pixel netti; quello che avanza
  è altra mappa, mai bande nere.
- **Offline:** tutto è offline per scelta; nessuna parte dipende dalla rete.
- **Privacy/GDPR:** nessun dato personale lascia il telefono; il nome del giocatore resta nel file.
- Non si applicano: fusi orari, webhook doppi, limiti delle API, ricerca, tempo reale, email, più utenti.

## 5. Ordine di costruzione

| Tappa | Contenuto | Schermate | Dati | Operazioni |
|---|---|---|---|---|
| **M1 Fetta verticale** | camminare su una mappa, entrare nell'erba, lotta selvatica brutta ma vera, catturare | S04, S11-S13 | Species, Move, Type, GameState | World.step, Battle.* |
| **M2 Must: esplorazione** | 4 mappe (città, 2 percorsi, palestra) + interni, porte, persone, dialoghi, SÌ/NO, tocco per parlare | S04, S05 | MapDef | World.interact, Script |
| **M3 Must: storia** | titolo, nuova partita, nome, creatura iniziale, rivale, allenatori, palestra, medaglia, sconfitta | S01-S03, S06, S22 | Trainer, flags | Script, Battle |
| **M4 Must: menu e città** | START, squadra, scheda, borsa, negozio, centro, salvataggio manuale e automatico | S07-S10, S15, S16, S21 | Item, save.json | SaveStore, Shop, Center |
| **M5 Should** | stati alterati, modifiche statistiche, evoluzione, PC/box, dex, scheda allenatore, opzioni, effetti sonori, esporta/importa | S14, S17-S20 | — | Pc, export/import |
| **M6 Could** | musica, creatura che segue, vendere | — | — | — |
| **M7 Correzioni** | quello che trovano replica-test, replica-diff e replica-entrepreneur | — | — | — |

## Riepilogo

- **Stack:** Kotlin + Compose + Canvas, logica in Kotlin puro, salvataggio JSON locale, nessun server.
- **Tabelle:** 0 nel database (non c'è); 1 file di salvataggio con 6 parti (giocatore, squadra, box, borsa, dex, bandiere) + 6 cataloghi fissi.
- **Operazioni:** 13, tutte interne.
- **Rischi:** motore di lotta corretto; contenuti originali bilanciati; ciclo di vita e salvataggi senza perdite.
- **Prossimo:** `/replica-design`.
