# CURRENT_STATE

**Ultimo aggiornamento:** 2026-11-26

## Dove siamo
- **0.14.8-prototipo (2026-11-26)**: palestra di Plumbeopoli fino alla medaglia e all'uscita (11590 fotogrammi)
  controllata fotogramma per fotogramma: corretti il menu mosse (D-116) e il pavimento della palestra nel dialogo (D-117).
- **0.14.7-prototipo (2026-11-26)**: registrazione completa dal laboratorio a Plumbeopoli (34288 fotogrammi) controllata
  fotogramma per fotogramma: nessun lampeggio di dialogo o di START rimasto (D-109..D-114). Restano solo i lampi della
  lotta e le tendine, che sono del gioco.
- **0.14.3-prototipo (consegnata il 2026-11-20)**: Etere/Elisir/PP-su coi riquadri dell'app, disposizione B (D-093);
  fine cattura ferma (D-089), porte coi colori di fuori (D-090), fine lotta senza messaggio doppio (D-091), niente
  fotogrammi fuori posto dopo CURA (D-092), TIPO e POTENZA nella mossa da dimenticare (D-088). Prove complete: 101,
  tutte passate dopo la correzione di RomDataTest.
- **0.14.0-prototipo (consegnata il 2026-11-19)**: mossa da dimenticare (D-085), tendina e dissolvenze coi colori
  del luogo (D-083), TIPO/PP senza PP (D-084), analisi dalla cameretta al laboratorio. Prima, 0.13.4: OPZIONI in un solo riquadro (D-075, D-080, D-082), menu e nomi
  immediati (D-081), stelline una per una, vibrazione nei lampi. Prima, 0.12.4: analisi fotogramma per fotogramma dell'inizio (D-074, video con
  il numero del fotogramma), introduzione con stelle e Pikachu interi (D-076), vibrazione nel Tuonoshock (D-073),
  scritta (C) del titolo ferma in basso; bozza OPZIONI uniche (D-075). Prima, 0.12.0: introduzione senza bande nere (D-072), strumenti sui Pokémon a
  schermo intero (D-070), squadra del menu START dal mockup con icone animate e scorrimento (D-071), oltre a D-050…D-069
  (box e PC, negozio, cura, prima apertura, titolo, vibrazione, colori dei luoghi).
- 100 prove; quelle sul gioco vero chiedono una partita precisa (-Pgiallo.state.X) e senza si saltano.

## Cosa c'è nell'app
- Scelta del file del gioco (anche ZIP), controllo SHA-1 e intestazione.
- Avvio come sul Game Boy; menu iniziale ridisegnato (CONTINUA, CARICA PARTITA, OPZIONI, NUOVO GIOCO); Carica
  partita con i riquadri dei salvataggi.
- Gioco: vista estesa a tutto schermo; levetta; tocco = vai lì e parla, tocco nel vuoto vicino a qualcuno = parla;
  START in basso (nascosto in dialoghi e lotta); SELECT solo con un menu del gioco aperto.
- Dialoghi alla riga 9 (D-048); SÌ/NO in due riquadri in basso; schermata dei nomi del gioco mai visibile, nome con la
  tastiera del telefono.
- START aperto: squadra con icone dalla ROM; POKéMON, nome (scheda allenatore vera ridisposta), POKéDEX, OPZIONI,
  BORSA, SALVA. Schermate SQUADRA, scheda del Pokémon (immagine dalla ROM), POKéDEX, BORSA (USA/GETTA, SELECT e
  trascinamento), OPZIONI (comparsa testo, volume).
- Lotta: testo in alto, scena, SQUADRA/BORSA, mosse con PP, FUGA; un tocco = la mossa; i testi vanno avanti col tocco.
- Salvataggi: del gioco (batteria ogni 20 s se cambiata); dell'app manuale e automatico; scritture atomiche con .bak.

## Limiti noti
- Spostare i Pokémon della squadra: non ancora (serve una partita di prova con almeno 2 Pokémon); lo scambio degli
  strumenti è provato solo con la logica (serve una partita con almeno 2 strumenti). Chiesto al committente un .sav.
- Partita caricata a dialogo aperto: sulla mappa il dialogo dovrebbe ora spostarsi con la mappa disegnata sotto (D-094, da verificare); nelle
  scene senza mappa resta in basso.
- Persone fuori inquadratura disegnate ferme; al cambio di mappa la vista estesa può spegnersi per qualche fotogramma.
- Nessun telefono qui: l'app è provata sul computer con il banco di prova (telefono simulato), non su un telefono vero.

## Regola prima di ogni APK (D-042)
Far girare il banco di prova dell'interfaccia e guardare le foto:
`./gradlew testDebugUnitTest --tests '*Screen*Test*' -Pgiallo.rom=ROM -Pgiallo.state=STATO_LOTTA -Pgiallo.battery=SALVATAGGIO.sav
 -Pgiallo.state.squadra=STATO_CON_SQUADRA -Pgiallo.state.naming=STATO_NOME -Pgiallo.state.yesno=STATO_DOMANDA -Pgiallo.state.text=STATO_DIALOGO -Pgiallo.shots=CARTELLA_FOTO -Pgiallo.hostlib=LIB`
(le foto contengono immagini del gioco: cartella temporanea, mai nel repository).

## Prossimo passo
- Regola del committente (2026-11-26): si registrano e controllano fotogramma per fotogramma solo le novità (luoghi,
  dialoghi, scene nuove); le lotte solo se hanno qualcosa di mai visto. Le correzioni della lotta valgono per tutte.
1. APK 0.15.5 consegnata (D-130 VOLO dall'app; storia fino a Sabrina e MN Volo, stato v18/biancavilla.state). APK 0.15.4 consegnata (D-128 frecce, D-129 menu del gioco e 984; prove 133, fallite solo nella prova completa opzioniIniziali e riceviPozione, che da sole passano). APK 0.15.2 consegnata (D-121 continuità, D-122, D-123). Fatti anche Ponte Pepita, Bill, M/N Anna (Taglio) e palestra di Lt. Surge (cestini: D747 = indice del primo lucchetto, D748 del secondo; per colonne x=1+2*(i/3), y=7+2*(i%3)). Fatti anche (dopo 0.15.2) Strada 9, Strada 10, Tunnel Roccioso e arrivo a Lavandonia (TAGLIO dall'app D-125, sporgenze D-126). Poi Lavandonia, Strada 8, Sotterraneo, Strada 7 e Azzurropoli (APK 0.15.3, D-127). Fatti anche Erika (4 medaglie) e il covo del Team Rocket fino a Giovanni (Spettrosonda; chiave dell'ascensore rimessa in borsa a mano nella prova dopo averla vinta, perché la risalita del terzo piano con le frecce si inceppava). Poi Torre Pokémon (Marowak spettro, Jessie e James, Mr. Fuji: Pokéflauto), Snorlax sulla Strada 12 (flauto usato dalla borsa dell'app), Strade 13-15, Fucsiapoli e Koga (5 medaglie). Nella prova Pikachu ha di nuovo FULMINE scritto in memoria. Zona Safari fatta (MN Surf dalla casa segreta, Denti d'oro → MN Forza dal guardiano; uscita col contatore dei passi D711-D712 messo a zero nella prova). Fucsiapoli: camminando verso nord il gioco stesso scurisce i colori per ~5 fotogrammi ogni 4 passi (immagine grezza del gioco uguale): non è dell'app. Prossimo: bevanda dal tetto del Centro Commerciale di Azzurropoli, poi Zafferanopoli. APK 0.15.1 (prove: 126, 1 errore noto opzioniIniziali). Prove 0.15.3: 132, 1 fallita solo nella prova completa
   (ZzGlitchTest.opzioniIniziali: il tocco su OPZIONI del menu iniziale non arriva; da sola passa, fallisce anche prima di D-109). Palestra di Brock fatta (0.14.8, D-116, D-117). Strada 3, Strada 4 e Monte Luna (primo e secondo piano) controllati anche per le persone che spariscono (D-118): nulla da correggere. Monte Luna fino ai fossili (Team Rocket) controllato: corretti START dopo un dialogo e persone sul bordo (D-119, 0.14.9). Fossili, uscita dal Monte Luna e Strada 4 controllati: corretti dislivelli nel percorso e Poké Ball dopo la scala (D-120, D-121, 0.15.0). Celestopoli (città, Centro Pokémon, Market e due case) controllata: nulla da correggere; all'uscita da un edificio persone e giocatore compaiono insieme (D-121). Palestra di Misty fatta (0.15.1, correzione D-121 per chi sta sotto il riquadro di testo). Prossimo: Ponte Pepita, Bill.
2. Pagina "Fotogramma per fotogramma": da ripubblicare il tratto 3 (rivale) rifatto con D-108 (la pubblicazione chiede
   l'approvazione del committente). Regola: a ogni nuova proposta si cancellano le note precedenti.
3. 984 risolto (D-129). Ancora aperti: (storia di 984: si riproduce nella casa di Bill: stato v4/bill.state, programma f_bill;p_5_5_R;w_300;p_1_5_U;w_600;q;k_R_1;w_600, fotogramma 5222: le righe disegnate dalla mappa sotto il riquadro sono 10 pixel più a destra, mentre l'allineamento riportato è giusto; con m_0 (tutto dalla mappa) le righe sopra sono giuste e solo quelle dalla riga 96 sono spostate: è il disegno dalla mappa di quelle righe, non il dialogo; da capire), rivale che entra dalla porta, Blu
   fino alla porta da verificare.

## Diario del lavoro autonomo (dal 2026-11-18 19:30 UTC, per il resoconto)
- PC del giocatore (D-055) fatto e verificato; colori veri delle immagini dei Pokémon dalla ROM (tavolozze a 0x72B39,
  scelta per specie a 0x72961), verificati sulla scheda di Pikachu.
- Partita automatica nel banco di prova (ZzScenarioTest): dalla lotta col rivale verso Smeraldopoli per costruire
  partite di prova più avanti (negozio, più Pokémon). Prima tappa riuscita: Strada 1, Smeraldopoli, Pacco di Oak
  ricevuto al Pokémon Market (partite route1, viridian, parcel nella cartella temporanea). Seconda tappa riuscita:
  Pacco consegnato a Oak, negozio aperto (partite pokedex, shop).
- Negozio dell'app (D-056) fatto e verificato: comprare e vendere con cursore a scorrimento.
- Terza tappa: 7 Poké Ball, Rattata catturato (partita two: Pikachu + Rattata). Spostare i Pokémon (D-057) verificato.
- Cambio Pokémon in lotta dalla lista SQUADRA (D-050) verificato con due Pokémon.
- Pokémon KO: la lista dell'app chiede chi mandare in campo, verificato (Rattata KO → Pikachu). Corretti e
  verificati: scena della lotta visibile dietro la lista (prima bianca) e niente più "PIKACHU è già in campo!"
  (l'app ripeteva il cambio).
- Quarta tappa della partita automatica: Centro Pokémon di Smeraldopoli (partita center).
- PC del Centro (D-058): scelta del PC a riquadri e BOX POKéMON dell'app (deposita/ritira) fatti e verificati.
- SÌ/NO in lotta ("Usarne un altro?") ora nello stile del gioco come fuori dalla lotta (riquadri SÌ e NO in basso,
  riquadro del gioco nascosto), verificato col banco di prova.
- Richiesta del committente: cercare difetti, comparse sbagliate e luoghi che non si collegano. Corretto: vista
  estesa ai bordi tra luoghi collegati (D-059). Prove di tocchi lontano dalle persone: nessun dialogo indesiderato.
- 19/11: Segnala (D-064) fatto e verificato; prova completa riuscita; APK 0.10.0-prototipo consegnato.
- 19/11 mattina: risposte del committente (D-062) e mockup mosse e box (D-063): Box (scorrere a lato, LIBERA,
  AZIONI) e PC (AZIONI, BUTTA) fatti e verificati sul gioco vero; START e INDIETRO centrati, SÌ/NO simmetrici.
- 19/11 notte, richieste del committente: colori coerenti tra Biancavilla e le strade (D-060), cura CURA/ESCI nello
  stile dell'app (D-060), lampeggi in lotta trovati con un controllo fotogramma per fotogramma e corretti (D-061).
  Prova completa riuscita, APK 0.9.0-prototipo consegnato (01:08 UTC). Confine nord di Smeraldopoli (Strada 2):
  vista estesa e colori corretti (il passaggio è ancora chiuso dalla storia: "Non puoi passare da qui!").
- Controllo delle schermate del banco di prova in cerca di elementi inutili: tolto INDIETRO dalla lista del KO (il
  gioco obbliga a scegliere). Riepilogo del gameplay per un nuovo progetto: docs/GAMEPLAY.md. APK 0.8.1 consegnato.
- APK 0.8.0-prototipo consegnato (23:18 UTC). Domande al committente: cambio box, LIBERA PKMN, mossa da
  dimenticare.
- Prova completa del banco di prova: tutto riuscito (23:10 UTC). Commit bloccato dal controllo automatico dei
  permessi: le modifiche sono nella cartella del progetto, in attesa del permesso del committente.

## Ambiente di lavoro (cloud)
- Ambiente "Pokyellow-android" con accesso a dl.google.com e script che reinstalla l'SDK in `/opt/android-sdk`.
- Build: `ANDROID_HOME=/opt/android-sdk ./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.
- Test sul gioco vero: vedi TODO.md ("Test sul gioco vero").
- Push su GitHub funzionante (ramo `claude/pokemon-giallo-android-dquast`).
