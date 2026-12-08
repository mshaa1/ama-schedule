# Spec: widget Android "Orari AMA"

Nasce dal Brainstorm [2026-12-03-orari-bus-ama](wizspec/brainstorms/2026-12-03-orari-bus-ama.md).

## Cosa fa

Un widget sulla home di Android mostra le prossime corse AMA per le tratte di tutti i giorni. Non usa
rete, GPS né tempo reale: gli orari sono salvati dentro l'app.

| Direzione | Fermata (dove aspetti) | Linee |
| --- | --- | --- |
| Andata | Stazione (orari di partenza dal capolinea) | 2U/ |
| Andata | Viale Corrado IV | A, B |
| Ritorno | Università Coppito (verso Viale Corrado IV) | A, B, 2UT |

## Regole

- **Finestra.** Il widget mostra le corse che partono nella prossima ora, raggruppate per fermata e linea.
  Una corsa resta visibile per tutto il suo minuto: quella delle 8:53 sparisce alle 8:54.
- **Nessuna corsa nella finestra.** Mostra la prossima corsa della giornata.
- **Giorno.** Sopra il titolo ("Verso Università" / "Verso Corrado IV") c'è il giorno di oggi:
  "Oggi · giovedì 3 dicembre".
- **Corse finite o festivo.** Al posto delle righe compare un avviso centrato: "Corse di oggi finite"
  oppure "Oggi è festivo · Non ci sono orari caricati", seguito dal prossimo giorno con corse
  ("Prossime corse: domani · lunedì 7 dicembre"). Le corse di quel giorno non vengono mostrate.
- **Tasto ↔.** Alterna andata e ritorno. Ogni giorno alle 4:00 il widget torna su andata.
- **Tocco sul widget.** Toccando qualsiasi punto tranne il tasto ↔ si apre l'app.
- **Aggiornamento.** Il widget non si aggiorna a intervalli fissi. Si aggiorna solo quando cambia qualcosa:
  una corsa passa, una nuova corsa entra nella finestra dell'ora, oppure scattano le 4:00. L'allarme non
  sveglia il telefono: se lo schermo è spento, l'aggiornamento avviene alla riaccensione.
- **Giorni.** Gli orari caricati sono quelli feriali (dal lunedì al sabato). La domenica e i festivi
  nazionali (compresa Pasquetta) sono trattati come giorni senza corse.

## Dati

Il file è `app/src/main/assets/orari.json`. È trascritto a mano dai PDF di AMA, quindi quando AMA cambia
gli orari si aggiorna il file e si ricompila l'app.

- Linea A, feriale dal 10 ottobre 2026: <https://www.ama.laquila.it/wp-content/uploads/2021/05/Orario-A_08102026.pdf>
- Linea B, feriale dal 15 ottobre 2026: <https://www.ama.laquila.it/wp-content/uploads/2021/05/Orario-B_15102026.pdf>
- Linea 2U/, feriale dal 2 novembre 2026: <https://www.ama.laquila.it/wp-content/uploads/2022/10/orario2U_02112026.pdf>

Per la 2U/ il PDF riporta solo la partenza dalla Stazione, non gli orari alle fermate intermedie.
Per scelta, il widget mostra **gli orari ufficiali dalla Stazione** con l'etichetta "Stazione", senza stime.
Alle fermate successive il bus passa qualche minuto dopo. Le ultime corse di A (21:10) e di B (20:45) finiscono
all'Università e non tornano a Corrado IV, quindi sono escluse dal ritorno.

## Corse scolastiche (2UT)

La 2UT al ritorno parte dall'Università e passa da Viale Corrado IV dopo Hotel Amiternum; il PDF riporta
l'orario all'Università, non a Corrado IV. Le corse con nota "S" (12:55, 16:02, 17:05, 18:05) passano solo
nel periodo scolastico. Il file dati usa il calendario scolastico dell'Abruzzo 2026/27 (lezioni dal
16 settembre 2026 al 9 giugno 2027, sospese il 7 dicembre, dal 23 dicembre al 6 gennaio e dal 25 al
30 marzo): è un'approssimazione, perché AMA non pubblica il proprio calendario delle corse "S".

## Controllo dei nuovi orari (app)

`orari.json` ha una sezione `fonti` con il PDF AMA da cui è stata trascritta ogni linea (A, B, 2U/2UT) e
lo schema del nome dei suoi PDF. Una volta al giorno, insieme alle notizie (e all'apertura dell'app se
l'ultimo controllo ha più di 12 ore), l'app legge l'elenco degli ultimi 100 PDF caricati sul sito AMA
(API WordPress `/wp-json/wp/v2/media`). Se per una linea il PDF più recente non è quello usato, in cima
alla sezione Orari compare un avviso con il link al nuovo PDF; si può nascondere. Gli orari non si
aggiornano da soli: vanno trascritti di nuovo e va aggiornata la voce in `fonti`, e l'avviso sparisce.

## Notizie (app)

L'app ha una sezione Notizie, raggiungibile dalla barra in basso. Legge il feed RSS del sito AMA
(<https://www.ama.laquila.it/feed/>), lo scarica una volta al giorno in background (WorkManager, solo con rete)
e quando apri l'app se la copia ha più di 6 ore; c'è anche un tasto per aggiornare a mano. Ogni notizia è
etichettata Sciopero, Servizio o Avviso; il filtro predefinito mostra solo scioperi e modifiche al servizio.
Un pallino rosso su "Notizie" segnala scioperi o modifiche nuovi. Toccando una notizia si apre l'articolo
sul sito AMA. Il widget non cambia.

## Fuori da questa versione

Orari festivi, orari estivi, i tempi a piedi, il tempo reale.

## Da verificare

- Se la 2U/ passa anche il sabato: il PDF dice "si effettua dal lunedì al venerdì", ma non è chiaro a quali corse si riferisca.
- Il significato della nota "B" sulla corsa 2U/ delle 7:30 (non spiegata nella legenda).
