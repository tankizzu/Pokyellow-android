# Replica — Passo 1: Recon

**Gioco di riferimento:** Pokémon Giallo (Game Boy, 1998/1999), versione italiana.
**Data:** 2026-12-02

## 0. Regola di partenza (clean-room)

Ricostruiamo **le meccaniche e il modo di giocare** (un genere: GDR con creature da catturare,
lotte a turni, palestre), **non** il gioco. Del gioco originale non si prende nulla:

- niente nomi (Pokémon, Pikachu, Biancavilla, Brock, Oak…), niente specie, mosse con i loro nomi o dati;
- niente grafica, musica, suoni, mappe o testi;
- la ROM dell'utente non viene letta per questo progetto;
- nessuna immagine del gioco salvata in `replica/screens/` (la cartella resta vuota apposta: le
  immagini del gioco sono protette e la regola del repository vieta di salvarle).

Le meccaniche descritte qui sotto sono generali del genere e documentate pubblicamente.

## 1. Ambito (deciso con il committente)

| Domanda | Risposta |
|---|---|
| Piattaforma | **App Android (APK)**, telefono in verticale, comandi touch |
| Parte del gioco | **Demo**: 1 città, 2 percorsi, 1 palestra, ~12 creature originali (30-60 min) |
| Per chi | Il committente, amici e famiglia. Gratuito, niente pubblicità né pagamenti |
| Salvataggi | **Solo sul telefono**, niente account né server; esporta/importa salvataggio |

Ciclo principale (core loop): **esplora → incontra una creatura nell'erba → lotta → indebolisci e
cattura → la squadra cresce di livello → sconfiggi gli allenatori e il capopalestra.**

## 2. Fonti

| # | Fonte | URL | Cosa dà |
|---|---|---|---|
| 1 | Wikipedia IT – Pokémon Rosso e Blu / Giallo | https://it.wikipedia.org/wiki/Pok%C3%A9mon_Giallo | struttura del gioco, ciclo principale |
| 2 | Bulbapedia – Pokémon Yellow | https://bulbapedia.bulbagarden.net/wiki/Pok%C3%A9mon_Yellow_Version | elenco funzioni, differenze col Rosso/Blu (creatura che segue) |
| 3 | Bulbapedia – Damage (Gen I) | https://bulbapedia.bulbagarden.net/wiki/Damage | formula dei danni del genere (meccanica, non contenuto) |
| 4 | Bulbapedia – Catch rate (Gen I) | https://bulbapedia.bulbagarden.net/wiki/Catch_rate | logica della cattura |
| 5 | Bulbapedia – Experience | https://bulbapedia.bulbagarden.net/wiki/Experience | curve di esperienza |
| 6 | Bulbapedia – Type chart | https://bulbapedia.bulbagarden.net/wiki/Type | idea della tabella dei tipi (la nostra è nuova) |
| 7 | Questo repository: `docs/GAMEPLAY.md`, `DECISIONS.md` | (locale) | come il committente vuole i comandi touch in verticale: levetta, tocco per parlare, menu toccabili. **Il riferimento UX più prezioso** |
| 8 | Partita del committente sulla sua copia | (sul suo telefono) | il gioco vero, tutti gli stati |

Le pagine 3-6 servono solo per capire *come funziona* un sistema; numeri e tabelle del nostro gioco
saranno nostri.

## 3. Inventario schermate

| ID | Schermata | Come ci si arriva | Scopo | Componenti | Stati |
|---|---|---|---|---|---|
| S01 | Titolo | avvio app | entrare nel gioco | logo, "tocca per iniziare" | primo avvio, con salvataggio |
| S02 | Menu iniziale | tocco su S01 | continua / nuova partita / opzioni | riquadro menu | senza salvataggio (solo NUOVA), con salvataggio |
| S03 | Introduzione | NUOVA PARTITA | presentazione del professore, nome giocatore | dialogo, tastiera | nome vuoto, nome troppo lungo |
| S04 | Mappa (esplorazione) | dopo S03 o CONTINUA | camminare, parlare, entrare negli edifici | mappa a caselle, giocatore, persone, levetta, START | all'aperto, al chiuso, dialogo aperto, transizione |
| S05 | Dialogo | tocco vicino a persona/cartello | leggere testi | riquadro testo, freccia ▼ | testo che scorre, fine testo, domanda SÌ/NO |
| S06 | Scelta della creatura iniziale | laboratorio | scegliere 1 di 3 | 3 sfere/creature, scheda | anteprima, conferma |
| S07 | Menu START | pulsante START | aprire squadra, borsa, scheda, salva, opzioni | lista voci | in città, sfera senza squadra |
| S08 | Squadra | START → SQUADRA | vedere/ordinare le creature | 6 righe con icona, PV | 1 creatura, 6, creatura KO |
| S09 | Scheda creatura | tocco su S08 | statistiche e mosse | immagine, statistiche, mosse, PP | — |
| S10 | Borsa | START → BORSA | usare/gettare strumenti | lista, quantità | vuota, strumento non usabile qui |
| S11 | Lotta | erba alta, allenatore | combattere | scena, barre PV, testo, LOTTA/SQUADRA/BORSA/FUGA | selvatica, allenatore, fuga riuscita/fallita, KO, vittoria, sconfitta |
| S12 | Scelta mossa | LOTTA in S11 | scegliere la mossa | 4 mosse, tipo, PP | PP esauriti |
| S13 | Cattura | BORSA → sfera in S11 | lanciare la sfera | animazione scosse | catturata, scappata, squadra piena (va nel box) |
| S14 | Livello su / nuova mossa | dopo vittoria | crescita | riquadro statistiche, mossa da dimenticare | 4 mosse già piene |
| S15 | Negozio | bancone del market | comprare/vendere | lista prezzi, quantità, soldi | soldi insufficienti |
| S16 | Centro cura | infermiera | curare la squadra | dialogo, animazione | — |
| S17 | PC / Box | PC del centro | depositare/ritirare | due liste | box vuoto, squadra con 1 sola creatura (non si deposita) |
| S18 | Raccolta creature (dex) | START → DEX | creature viste/catturate | lista, scheda | vista ma non presa |
| S19 | Scheda allenatore | START → nome | nome, soldi, medaglie, tempo | riquadro | 0 o 1 medaglia |
| S20 | Opzioni | START / menu iniziale | velocità testo, volume, animazioni | interruttori | — |
| S21 | Salvataggio | START → SALVA | salvare | conferma | salvataggio esistente sovrascritto |
| S22 | Sconfitta / Vittoria finale | tutta la squadra KO / medaglia | conseguenza | dialogo | perdi metà soldi e torni al centro; titoli di coda demo |

## 4. Flussi

```
F01 Nuova partita fino alla prima creatura
    S01 → S02 → S03 (nome) → S04 casa → S04 città → S05 professore → S06 scelta → S11 prima lotta col rivale
    edge: nome vuoto, l'app chiusa durante l'introduzione
    tocchi percorso felice: ~12

F02 Catturare una creatura selvatica
    S04 erba alta → S11 → S12 (indebolire) → S11 BORSA → S13 → (S18 aggiornato)
    edge: sfere finite, creatura fugge dalla sfera, squadra piena → box, propria creatura KO
    tocchi: ~6

F03 Lotta con un allenatore
    S04 l'allenatore ti vede (linea di vista) → S05 → S11/S12 ×N → vittoria → soldi
    edge: cambio creatura, KO e scelta della successiva, sconfitta totale (F07)

F04 Crescere: livello e nuova mossa
    vittoria → esperienza → S14 → (4 mosse: scegli quale dimenticare o rinuncia)

F05 Curarsi
    S04 centro → S16 → squadra a PV e PP pieni

F06 Comprare
    S04 market → S15 → scegli strumento → quantità → conferma
    edge: soldi insufficienti, borsa piena

F07 Sconfitta
    tutta la squadra KO → S22 → metà soldi persi → riappari al centro, squadra curata

F08 Palestra e medaglia (fine demo)
    S04 palestra → allenatori della palestra (F03) → capopalestra → medaglia → S22 fine demo

F09 Salvare e riprendere
    S07 → S21 → chiudi app → S01 → S02 CONTINUA → S04 dove eri
    edge: salvataggio automatico all'uscita, file rovinato (copia .bak)

F10 Gestire squadra e box
    S07 → S08 (riordina) / S16 PC → S17
```

## 5. Componenti ricorrenti

| Componente | Varianti | Stati | Schermate |
|---|---|---|---|
| Riquadro (bordo pixel) | menu, dialogo, scheda | — | quasi tutte |
| Riquadro dialogo | testo, domanda SÌ/NO | scrive, attende tocco, fine | S03,S05,S11,S14-S16 |
| Lista con cursore ▶ | menu, squadra, borsa, negozio, box | selezionato, disabilitato | S02,S07,S08,S10,S15,S17 |
| Barra PV | verde / gialla / rossa | animazione calo | S08,S11 |
| Barra esperienza | — | riempimento | S11 |
| Pulsante SÌ/NO | — | premuto | S05,S14 |
| Levetta virtuale | appare dove si tocca | attiva, nascosta | S04 |
| Pulsante START | — | nascosto in dialogo/lotta | S04 |
| Sprite creatura (fronte/retro) | 12 specie | normale, KO, lampeggio danno | S06,S09,S11,S13 |
| Sprite personaggio | giocatore, rivale, prof, infermiera, commesso, allenatori, capopalestra | 4 direzioni, passo | S04 |
| Casella mappa | erba, erba alta, albero, acqua, sentiero, muro, porta, pavimento, bancone, cartello | — | S04 |
| Transizione | dissolvenza, tendina lotta | — | S04→S11 |

## 6. Modello dati dedotto

```
Specie       id, nome, tipo1, tipo2?, statistiche base (PV, ATT, DIF, VEL, SPE),
             tasso di cattura, esperienza data, curva di crescita, mosse per livello, evoluzione (livello, specie)
             evidenza: S09, S18, fonti 2/4/5     confidenza: alta
Mossa        id, nome, tipo, potenza, precisione, PP, categoria (fisica/speciale secondo il tipo in Gen I),
             effetto (nessuno, sonno, veleno, paralisi, calo statistica…) + probabilità
             evidenza: S12, fonte 3              confidenza: alta
Creatura     id, specie, soprannome, livello, esperienza, PV attuali, stato alterato,
             mosse[4] con PP attuali, valori individuali (DV 0-15), punti allenamento (stat exp)
             evidenza: S08, S09                  confidenza: alta
Giocatore    nome, soldi, medaglie, posizione (mappa, x, y, direzione), tempo di gioco,
             squadra[≤6], box[≤20 nella demo], borsa[strumento→quantità], dex (visti, presi),
             eventi (bandiere: creatura iniziale presa, allenatori sconfitti, cartelli…)
             evidenza: S19, S07, S17             confidenza: alta
Strumento    id, nome, prezzo, uso (cura PV, cura stato, sfera con bonus cattura, fuga), dove si usa
             evidenza: S10, S15                  confidenza: alta
Mappa        id, larghezza, altezza, caselle, collegamenti (bordo → mappa), porte (casella → mappa, x, y),
             persone (sprite, posizione, dialogo, movimento, è allenatore?), tabella incontri (specie, livelli, %)
             evidenza: S04                       confidenza: media (struttura dedotta)
Allenatore   nome, classe, squadra (specie, livello), soldi premio, frasi prima/dopo, raggio di vista
             evidenza: F03                       confidenza: alta
Tipo         12-15 tipi con tabella efficacia (×2, ×½, ×0)    confidenza: alta
```

## 7. Matrice funzioni

Vedi `replica/features.csv` (priorità must/should/could; colonna `clone` = `no` all'inizio).

## 8. Cosa non si copia

| Cosa | Perché | Al suo posto |
|---|---|---|
| Nomi, specie, personaggi, luoghi, mosse coi loro nomi | proprietà di Nintendo/Game Freak/Creatures | creature, luoghi e personaggi originali |
| Grafica (sprite, caselle, carattere) | protetta | pixel art nostra, disegnata nel codice |
| Musica ed effetti sonori | protetti | suoni sintetizzati nostri, semplici |
| Testi e storia | protetti | storia breve originale |
| Mappe | protette | mappe nuove |
| Creatura che segue il giocatore (tratto distintivo del Giallo) | il meccanismo è generico, ma la mascotte no | **could**: una creatura nostra che segue, se c'è tempo |
| Scambi via cavo, lotte in collegamento | richiede rete/hardware; fuori dalla demo | — |
| Minigiochi (surf, casinò) | fuori dalla demo | — |

## 9. Dimensione

- **22 schermate, 10 flussi, 8 entità.**
- Parti difficili:
  1. **Motore di lotta** fedele al genere (formula danni, tipi, stati, precisione, priorità per velocità, IA avversario).
  2. **Contenuti originali**: 12 creature con sprite, 4 mappe, personaggi, dialoghi, bilanciamento.
  3. **Comandi touch in verticale** senza pulsantiera (levetta che compare, tocco per parlare) + rendering a caselle fluido.
- Facile qui: nessun server, nessun pagamento, nessuna sincronizzazione.
- **Dimensione: M** (qualche settimana per una persona; per noi: una demo completa ma piccola). Nessuna
  promessa di un clone perfetto: è un gioco nuovo nello stesso genere.

**Prossimo passo:** `/replica-architect`.
