# Orari dei miei autobus AMA (L'Aquila)

Status: chosen
Started 2026-12-03.

## The spark

"Vorrei realizzare un'applicazione mobile per gli orari dell'autobus che prendo ogni giorno."
Solo alcune linee AMA e solo alcune vie. Indeciso tra app mobile e bot Telegram.
Cerca: sapere al volo quando passa il *suo* autobus, senza sfogliare l'orario completo.

## Where it stands

Un widget sulla home con un tasto ↔ e tre tratte fisse:

- **Andata** (due righe): Stazione → Università (linea 2U/); Viale Corrado IV → Università (linee A e B).
- **Ritorno**: Università → Viale Corrado IV.

Mostra le corse della prossima ora e si aggiorna solo quando ne passa una. Ogni mattina il tasto torna da solo su "andata".
Niente GPS, niente tempo reale: orari salvati sul telefono.

## Sketches

- **Foglietto sul frigo / widget**: una schermata o un widget con i prossimi passaggi alle proprie
  fermate. Reaction: "andrebbe benissimo", ma diventa complesso con le andate e i ritorni tra vie diverse.
- **Bot a domanda (Telegram)**: un bottone per ogni tratta, risponde con i prossimi passaggi. Reaction: nessuna ancora.
- **Bot che scrive lui**: messaggio automatico all'ora in cui si esce. Reaction: nessuna ancora.
- **"Esci ora"**: tiene conto del tempo a piedi fino alla fermata, propone alternative se l'hai perso. Reaction: nessuna ancora.
- **Tempo reale e comunità di pendolari**: la versione più spinta. Reaction: nessuna ancora.
- **(mio) Il ritorno come problema principale; i periodi scolastici, estivi e festivi gestiti da soli**: Reaction: nessuna ancora.
- **(mio) Varianti del widget per le tratte multiple**: widget che sceglie la tratta in base all'ora
  e al giorno, in base al luogo in cui ti trovi, con tratte salvate e un tasto per invertirle, o con
  una tratta sola, "la prossima della mia giornata". Reaction: le tratte sono solo una fermata della 2U/ → università
  (Coppito) e, al massimo, Viale Corrado IV → università.
- **(mio) Widget a due righe**: verso Coppito mostra insieme i passaggi della 2U/ e da Corrado IV.
  Il ritorno viene mostrato dopo l'orario delle lezioni oppure con un tasto "↔". Reaction: in attesa.
- **(mio) "Quale mi conviene?"**: confronta le due partenze tenendo conto del tempo a piedi e
  dell'arrivo a Coppito. Reaction: nessuna diretta; si è chiesto prima quanta batteria consuma.
- **Batteria**: con orari salvati sul telefono, orari assoluti, tempi a piedi fissi e niente GPS,
  il consumo è trascurabile. Consumano invece il GPS, il tempo reale e il conto alla rovescia minuto per minuto.
- **(utente) Widget con tasto ↔**: un tasto inverte andata (→ Università) e ritorno (Università →). Mostra
  le corse dentro una finestra (es. 8:53–9:53) e si aggiorna solo quando passa una corsa. Reaction:
  proposta dell'utente, è la direzione che sta prendendo forma.

## Reminders

- Nessuna decisione o brainstorm precedente in questa cartella: niente da ricordare.

## Narrowing

- **Fonte degli orari**: non risulta un feed GTFS/open data di AMA; gli orari sono PDF per linea su
  ama.laquila.it ("linee e orari"). Con 3 linee (2U, A, B) la via realistica è trascriverli a mano in un
  piccolo file dati, una volta per periodo (scolastico / non scolastico / estivo / festivo).
  Leggere i PDF in automatico è fragile e non conviene per 3 linee. Il costo vero è la manutenzione: bisogna
  ricontrollare quando AMA cambia orario (settembre, giugno). In gioco.
- **App con widget nativo**: l'unico modo per avere il widget. Il costo dipende dal telefono:
  - Android: widget in Kotlin, APK installato a mano, senza store né costi. L'aggiornamento "quando passa la
    corsa" si fa con un allarme programmato.
  - iPhone: WidgetKit in Swift; serve un Mac. Con l'account gratuito l'app va reinstallata ogni 7 giorni,
    oppure si paga l'account sviluppatore (99 $/anno). La "timeline" di WidgetKit fa nativamente "aggiorna alle 8:53".
  - (mio) Scorciatoia iPhone: l'app Scriptable permette widget in JavaScript senza Mac né account;
    iOS però decide lui quanto spesso aggiornarli.
  Il telefono è Android: tenuta la strada Android, iPhone e Scriptable non servono più.
- **App multipiattaforma (Flutter/React Native)**: i widget vanno comunque scritti in nativo per ogni
  piattaforma; per un solo telefono non porta niente. Lasciata.
- **PWA**: niente widget sulla home. Lasciata.
- **Bot Telegram**: nessun widget, va aperto e interrogato (o manda un messaggio la mattina); serve un
  server sempre acceso. Perde la forma scelta (widget + ↔). Lasciato salvo ripensamenti.

## Outcome

App Android personale (Kotlin) con un widget sulla home, installata come APK senza store. Tre tratte fisse:
Stazione → Università (2U/), Corrado IV → Università (A, B), Università → Corrado IV.
Un tasto ↔ alterna andata e ritorno e ogni mattina torna su andata. Il widget mostra le corse
della prossima ora e si aggiorna solo quando ne passa una. Gli orari sono trascritti a mano dai PDF
AMA in un file dati dentro l'app. Niente GPS, rete o tempo reale.

Perché: il widget era la forma voluta e su Android si fa senza costi né store. Il consumo di
batteria è trascurabile e i dati sono poche linee, che si possono trascrivere a mano.

Lasciati: bot Telegram (niente widget, serve un server), PWA (niente widget), multipiattaforma
(nessun vantaggio per un solo telefono), GPS e tempo reale (batteria, nessuna fonte dati).

## Open questions

- A che ora il tasto torna su "andata"? (es. alle 4:00)
- Come si gestiscono i periodi (scolastico/estivo/festivo): scelti a mano o per data?
- Il ritorno Università → Corrado IV usa le stesse linee A e B?

## Next

- Spec: [docs/spec-widget-orari.md](../../spec-widget-orari.md)
- Codice: `orari-ama/` (progetto Android); APK: `OrariAMA.apk` (test della logica ok, non ancora provato su telefono)
