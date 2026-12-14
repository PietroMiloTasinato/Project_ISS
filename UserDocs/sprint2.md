# Sprint2

## Indice

- [Goal dello Sprint](#goal-dello-sprint)
- [Analisi dei requisiti](#analisi-dei-requisiti)
- [Analisi del Problema](#analisi-del-problema)
- [Piano di Test](#piano-di-test)
- [Project](#project)
- [Testing](#testing)
- [Deployment](#deployment)
- [Piano di lavoro](#piano-di-lavoro)
- [Team di lavoro](#team-di-lavoro)

## Goal dello Sprint

Lo [Sprint1](../UserDocs/sprint1.md) ha consegnato il prototipo eseguibile del core business: il `cargoservice` valuta le richieste, riserva lo slot e coordina il `cargorobot` lungo il percorso `IOPort → slot5 → slot riservato → home`. IOPort, sonar e led vi comparivano solo come **attori mock** con un vocabolario di messaggi provvisorio, e due requisiti erano rimasti in sospeso: il display (R8) e lo stato _Out of service_ (R9).

> **Sostituzione dei mock con i dispositivi reali**: l'IOPort diventa una **web-gui** (pushbutton e display) servita da un web server; sonar e led sono realizzati sul **Raspberry Pi Pico W**, come indicato dal committente nello [Sprint0](../UserDocs/sprint0.md). Lo Sprint2 analizza i dispositivi e le loro interazioni con il `cargoservice`, rivede il contratto di messaggi dei mock e chiude i requisiti R8 e R9, rendendo raggiungibile lo stato _Out of service_ (R2) e mostrando sul display lo stato della hold e del servizio.

## Analisi dei requisiti

La tabella riassume lo stato dei requisiti R1–R9 prima e dopo lo Sprint2.

| Req.  | Contenuto                                                                              | Dopo lo Sprint1                        | Nello Sprint2                                                                                  |
| ----- | -------------------------------------------------------------------------------------- | -------------------------------------- | ---------------------------------------------------------------------------------------------- |
| R1    | Richiesta di carico tramite il pushbutton dell'IOPort                                  | Simulata da `io_port` (`press_button`) | Pushbutton reale nella web-gui                                                                 |
| R2    | `retrylater` se IOPort occupata o sistema _Out of service_                             | Solo IOPort occupata                   | Ramo _Out of service_ raggiungibile                                                            |
| R3–R4 | Rifiuto se hold piena; accettazione con slot riservato                                 | Realizzati                             | L'esito è mostrato nella web-gui al client che ha fatto la richiesta                           |
| R5    | Led lampeggiante durante lo stato _engaged_                                            | `led_mock` (solo log)                  | Led del Pico W                                                                                 |
| R6    | Container nell'area del sonar entro il tempo prefissato; rilevamento con `D < DFREE/2` | `sonar_mock`                           | Sonar HC-SR04 del Pico W                                                                       |
| R7    | Trasporto con il cargorobot                                                            | Realizzato                             | Invariato, con in più la gestione del fallimento di un movimento                               |
| R8    | Display: stato della hold, `Service working`, `Out of service`                         | Non realizzato                         | Display nella web-gui: stato di ogni slot (aggiornato a ogni cambiamento) e stato del servizio |
| R9    | `Out of service` se `D > DFREE` per almeno 3 secondi                                   | Non realizzato                         | Rilevato dal Pico W e gestito dal `cargoservice`                                               |

## Analisi del Problema

Il sistema è **distribuito ed eterogeneo**: il PC ospita il `cargoservice` e il web server (Kotlin/Java), il Pico W ospita sonar e led (MicroPython), il browser del cliente esegue la web-gui (HTML/JavaScript) e l'ambiente del robot è quello fornito dal committente. Come stabilito nello Sprint0, _web-gui_ è il dispositivo con pushbutton e display, mentre _IOPort_ resta la zona della hold dove il robot ritira il container.

Il sonar (HC-SR04) misura la distanza `D`: se `D < DFREE/2` per un tempo ragionevole (circa 3 secondi) il container è presente nell'area del sensore, se `D > DFREE` per almeno 3 secondi il sonar è considerato guasto e il sistema è _Out of service_. Il led del Pico W lampeggia per tutta la durata dello stato _engaged_ e termina di lampeggiare in caso di cambio di stato.

Il testo dei requisiti lascia alcuni punti non specificati. Per ciascuno è stata adottata un'assunzione da confermare con il committente; la numerazione prosegue quella dello Sprint1 (Q1–Q7). Per `DFREE` (Q8) assumiamo che sia un parametro del programma del Pico W: il `cargoservice` non lo conosce e riceve solo l'esito della misura; il valore adottato è 0.8, nell'unità restituita dal sensore (metri), quindi un container è rilevato sotto 0.4. Lo stato _Out of service_ è considerato irreversibile (Q9): una volta rilevato il guasto il servizio rimane disattivato. Il display mostra lo stato di ciascuno slot e non solo il numero di slot liberi (Q10); oltre a `slot1–slot4` mostra anche `slot5` e l'`ioport`, perché sono aree in cui il container sosta. Più client web-gui possono essere collegati contemporaneamente (Q11): tutti vedono lo stesso stato della hold e del servizio, mentre l'esito di una richiesta è mostrato solo a chi l'ha inviata. Le finestre temporali di 3 e 30 secondi sono misurate dal Pico W, che invia al PC solo l'esito (Q12). Il sonar è interrogato soltanto nello stato _engaged_ e non a riposo (Q13): il guasto viene quindi scoperto durante l'attesa del container e segnalato subito alla web-gui. Al termine di ogni richiesta, assumiamo (Q14) che il robot torni in `home`, si riallinei e attenda la nuova richiesta di carico. Infine, il caso lasciato aperto nello Sprint1 sul fallimento di un movimento del robot (Q6) è ora gestito come descritto più avanti.

### Strategie e tecnologie

Le scelte tengono conto delle competenze del team e dei tempi di sviluppo. Gli attori restano espressi in Qak, che permette di dichiarare in modo nativo i messaggi e le interazioni fra i componenti, senza il codice di contorno che servirebbe con oggetti Java. Il web server usa Javalin con WebSocket in modo che gli aggiornamenti vengano inviati in modo asincrono al browser. Il Pico W è programmato in MicroPython con `asyncio` e la libreria `picozero`, come presentato nel Protobook, perché permette di gestire con un solo programma i due servizi (sonar e led) e il lampeggio del led senza bloccare la misura.

### Integrazione del Pico W

Il Pico W non è un nodo Qak: si raggiunge via rete con un proprio protocollo di messaggi. Il `cargoservice` non deve conoscerne indirizzo e protocollo, perché nello Sprint1 dipendeva solo dal contratto verso i mock. Per questo `sonar_mock` e `led_mock` sono sostituiti da due attori nel Context del `cargoservice`, `sonar_handler` e `led_handler` che fungono da interfaccia verso il Pico W. In questo modo indirizzo e protocollo del dispositivo restano confinati negli handler e il `cargoservice` non cambia se cambia il dispositivo. Sonar e led sono funzioni indipendenti, quindi sono due servizi e due attori distinti, e l'interfaccia verso il `cargoservice` resta quella dei mock, estesa solo dove serve.

### Logica temporale del sonar

Le regole sul sonar contengono tempi (3 s di presenza, 30 s concessi al cliente, 3 s di guasto) e si può scegliere se applicarli sul PC, facendo inviare al Pico W le misure, oppure sul Pico W, facendogli inviare solo l'esito. Siccome i filtri lavorano su campioni frequenti e conviene tenerli sul sensore senza far transitare un flusso di misure sulla rete, perché il `cargoservice` resta privo di conoscenza su `D` e `DFREE` e ragiona solo in termini di esiti del dominio, e perché `detect_container` resta una Request con più Reply, a cui si aggiunge soltanto l'esito di guasto. Per questi motivi (tenere i campioni sul Pico W e limitare il numero di messaggi) la seconda scelta secondo la nostra analisi è la più conveniente. Il costo della scelta è che `DFREE` e i tempi risiedono in un programma esterno al progetto Qak.(Q12)

### Revisione del contratto dei mock

Rispetto allo Sprint1 la revisione introduce `sonar_failure`, un terzo esito della Request `detect_container`, emesso quando `D > DFREE` per almeno 3 secondi (R9); è una Reply e non un evento perché cambia il comportamento del chiamante. Gli altri messaggi verso i dispositivi (`start_blinking`, `stop_blinking`, `detect_container`, `container_detected`, `sonar_timeout`) sono invariati. Le novità legate alla web-gui, ossia gli eventi di stato, il dispatch di collegamento e la sessione del client, sono discusse nelle sezioni seguenti.

### Stato _Out of service_

Alla segnalazione di guasto del sonar il sistema entra in _Out of service_ e vi rimane (Q9). La richiesta in corso, che il cliente aveva già visto accettata, non può più essere servita: viene quindi rifiutata, e lo slot prenotato e l'`ioport` tornano liberi. Da quel momento ogni nuova richiesta riceve `retrylater` (R2), con lo stesso esito già previsto per l'IOPort occupata, e il nuovo stato del servizio è comunicato al display.

### Gestione del led

Per il led bastano due comandi, uno di inizio e uno di fine lampeggio, inviati come dispatch senza risposta: la cadenza del lampeggio è gestita dal Pico W e non attraversa la rete. Il `cargoservice` comanda lo spegnimento a ogni ritorno a riposo, quindi il led si spegne in tutti i casi di uscita dallo stato _engaged_ (carico concluso, timeout, guasto).

### Fallimento del movimento del robot

Lo Sprint1 non gestiva il fallimento di un movimento del robot (Q6). Senza gestione, un movimento fallito lascerebbe il `cargoservice` in attesa di una reply che non arriverà più. Al primo fallimento il robot torna in `home`, tenta di riallinearsi (`tuneAtHome`, fornita da `robotsmart` per riposizionare il robot in `home`) e riprende dal punto che era fallito. Se il fallimento si ripete il carico è abbandonato e il sistema torna a riposo.

### Display: stato della hold e del servizio

Il display deve mostrare lo stato della hold e quello del servizio (R8). Esistono due modi di ottenere queste informazioni: la web-gui, o il componente che la serve, può interrogare periodicamente la `hold` e il `cargoservice`, oppure questi possono pubblicare le variazioni. dato che lo stato cambia a ogni passo del ciclo di carico e un'interrogazione periodica sarebbe in ritardo o inutilmente frequente, e perché pubblicare un evento lascia `hold` e `cargoservice` ignari di chi lo osserva, la nostra analisi suggerisce di adottare la seconda soluzione,in coerenza con quanto fatto nello Sprint1 per l'IOPort occupata. Sono quindi introdotti due eventi: `hold_status`, emesso dalla `hold` a ogni cambio di stato di uno slot, e `service_status`, emesso dal `cargoservice` quando il servizio entra in _Out of service_ (e al collegamento del display). Ogni `hold_status` contiene lo stato completo di tutti gli slot e non solo la variazione, così un client appena collegato può allinearsi con l'ultimo messaggio ricevuto. Per poter mostrare anche dove sosta il container, la `hold` tratta come slot a tutti gli effetti, con lo stesso ciclo `FREE`, `BOOKED`, `OCCUPIED`, anche l'`ioport` e `slot5`, senza che questi siano mai assegnabili a un carico. Il `cargoservice` prenota l'`ioport` mentre attende il container, lo segna occupato al rilevamento e lo libera quando il robot lo ha prelevato, e segna `slot5` occupato per la durata della marcatura. L'evento `ioport_occupied` dello Sprint1 diventa così superfluo, perché la stessa informazione è contenuta nello stato dell'`ioport`.

### Web-gui e collegamento con il cargoservice

Un browser non parla con il Context Qak: serve un componente intermedio, il web server, che serve la pagina, riceve la pressione del pushbutton e diffonde gli aggiornamenti ai browser. Il web server non invia direttamente la `request_to_load` al `cargoservice`, perché l'attore `ioport` (che nello Sprint1 si chiamava `io_port`) ha già questo compito: la web-gui sostituisce solo il mittente di `press_button`, e il contratto verso il `cargoservice` non cambia. L'attore `ioport` diventa quindi l'unico punto di contatto fra il Context e il web server, e anche l'unico osservatore degli eventi di stato, che traduce nel formato della web-gui.

Il web server e il Context possono essere lanciati in qualsiasi ordine, e la comunicazione deve passare in entrambi i versi. Serve quindi un meccanismo di collegamento: il web server si collega al Context non appena questo è disponibile, e solo allora `ioport`, `hold` e `cargoservice` pubblicano il proprio stato, così che il display sia allineato fin dall'inizio; il `cargoservice` non accetta richieste prima del collegamento, perché non avrebbe un display su cui pubblicare il proprio stato. Il traffico verso la web-gui è di due tipi: l'esito di una singola richiesta, destinato a un solo client, e lo stato della hold e del servizio, destinato a tutti. I due tipi viaggiano su canali distinti. Il web server conserva l'ultimo stato noto e lo invia a ogni browser che si collega, così anche un client entrato in ritardo vede subito lo stato corrente.

### Più client e sessioni

Con più web-gui collegate (Q11) l'esito di una richiesta deve arrivare al client che l'ha fatta: se fosse diffuso a tutti, un client mostrerebbe lo slot assegnato a un altro. Il `cargoservice` risponde a `ioport` e non conosce i browser, quindi a ogni client è associato un identificativo di sessione che accompagna la richiesta e che il `cargoservice` restituisce senza interpretarlo in tutte le reply (`engaged(Session, SLOT)`, `rejected(Session)`, `retrylater(Session)`). Il web server lo usa per recapitare l'esito alla sola sessione corrispondente. Al termine del ciclo il `cargoservice` comunica con `loading_completed(Session)` che la richiesta è conclusa, e la web-gui di quel client torna allo stato iniziale, perché non continui a mostrare un'accettazione già evasa.

### Il modello dell'analisi

![modello dell'Architettura Ottenuto dalla fase di analisi](../img/sprint2_prj_arch.svg)

Le novità del vocabolario Qak rispetto allo Sprint1 sono:

```text
Reply    engaged            : engaged(Session, SLOT)  for request_to_load      // con la sessione
Reply    sonar_failure      : sonar_failure(ARG)      for detect_container
Request  tuneAtHome         : tuneAtHome(ARG)                                  // fornito da robotsmart
Reply    tuneDone           : tuneDone(ARG)           for tuneAtHome
Event    service_status     : service_status(ARG)                              // true se Out of service
Event    hold_status        : hold_status(STATUS)                              // stato di tutti gli slot
Dispatch loading_completed  : loading_completed(ARG, MSG)
Dispatch link_webgui        : link_webgui(ARG)
```

`request_to_load`, `rejected` e `retrylater` trasportano ora la sessione nel payload; `ioport_occupied` è eliminato.

Il `cargoservice` e la `hold` mantengono il ruolo dello Sprint1, il primo con la gestione aggiuntiva di `sonar_failure`, dello stato _Out of service_, del fallimento del robot e della sessione, la seconda con la pubblicazione di `hold_status`. `ioport` è il proxy della web-gui, mentre `sonar_handler` e `led_handler` sono gli adattatori dei dispositivi. Il modello completo è in [sprint2.qak](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak).

## Piano di Test

Il piano è definito sul modello dell'analisi. I casi 7–11 richiedono il Pico W.

| #   | Stimolo                                       | Risultato atteso                                                                                               | Req.       |
| --- | --------------------------------------------- | -------------------------------------------------------------------------------------------------------------- | ---------- |
| 1   | Pulsante della web-gui, sistema a riposo      | La web-gui mostra `Accepted` e lo slot                                                                         | R1, R4     |
| 2   | Pulsante con hold piena                       | La web-gui mostra `Rejected`                                                                                   | R3         |
| 3   | Pulsante con IOPort occupata                  | La web-gui mostra `Retry later`                                                                                | R2         |
| 4   | Due web-gui collegate, pressione in una       | L'esito compare solo nel client che ha premuto; lo stato della hold in entrambi                                | R1, R8     |
| 5   | Nuovo browser collegato a sistema già avviato | Mostra subito stato della hold e del servizio correnti                                                         | R8         |
| 6   | Durante un carico                             | La tabella degli slot segue `FREE`, `BOOKED`, `OCCUPIED` per `ioport`, `slot5` e slot                          | R8         |
| 7   | `D < DFREE/2` per ~3 s dopo l'accettazione    | `container_detected`: il robot inizia il trasporto                                                             | R6         |
| 8   | Nessun container entro 30 s                   | `sonar_timeout`: torna a riposo, slot e `ioport` `FREE`, led spento                                            | R6         |
| 9   | `D > DFREE` per almeno 3 s                    | `sonar_failure`: richiesta in corso rifiutata, display `Out of service`; nuove richieste ricevono `retrylater` | R2, R8, R9 |
| 10  | `D > DFREE` per meno di 3 s                   | Nessun cambio di stato                                                                                         | R9         |
| 11  | Stato _engaged_                               | Il led lampeggia; si spegne al ritorno a riposo                                                                | R5         |
| 12  | Fallimento di un movimento del robot          | Il robot torna in `home` e ritenta una volta; a un ulteriore fallimento il carico è abbandonato                | R7         |

Il piano comprende anche la verifica del collegamento tra web server e Context: l'avvio dei due processi in ordine diverso e la chiusura del canale tra i due devono portare, in entrambi i casi, a un collegamento stabilito o ripristinato.

## Project

Il Project specializza il modello in `sprint2.qak` per gli attori, in `WebServer.java` e nelle risorse `webgui/` per la web-gui, in `picow/tcp_server.py` per il Pico W. Il codice in `src/it/unibo` è generato dalla software factory Qak.

### Modifiche al cargoservice

Il ciclo di carico è quello dello Sprint1; cambiano l'avvio, l'attesa del container, il percorso del robot e il suo completamento. In `setup` il `cargoservice` attende `link_webgui` e passa a `send_status`, dove pubblica il primo `service_status`; da `disengaged` può riceverlo di nuovo, se il web server si ricollega. In `start_engage` memorizza la sessione contenuta in `request_to_load`. In `request_sonar` segna l'`ioport` come `BOOKED` e invia `detect_container` al `sonar_handler`; in `wait_sonar` alle reply `container_detected` e `sonar_timeout` si aggiunge `sonar_failure`. Al rilevamento del container l'`ioport` diventa `OCCUPIED`; quando il robot lo ha raggiunto e orientato torna `FREE`. In `handle_sonar_timeout` si liberano lo slot prenotato e l'`ioport`. Il fallimento del sonar porta in `handle_sonar_failure`, dove si imposta `System_out_of_service`, si liberano lo slot prenotato e l'`ioport`, si risponde `rejected(Session)` alla richiesta in corso e si pubblica `service_status`; il flag non viene più azzerato, quindi `start_engage` risponde `retrylater` a ogni richiesta successiva.

Il percorso del robot si consuma dopo il raggiungimento del punto (`setdirectiondone`) e non all'invio del movimento. Alla reply `moverobotfailed` lo stato `handle_error` antepone `home` al percorso residuo e, al primo fallimento (contatore `robotFailed`), riprende da `get_point`, altrimenti torna in `disengaged`. All'arrivo in `home` il robot è riallineato con `tuneAtHome` (stati `check_tune` e `tune_done`), e a ogni ritorno in `disengaged` il `cargoservice` comunica al robot la posizione `home` con `setrobotstate`, e non solo all'avvio. Durante la marcatura `slot5` è `OCCUPIED`. Al termine, in `loading_completed`, si invia `loading_completed(Session)` a `ioport`. La guardia `Io_port_occupied || System_out_of_service` di `start_engage`, già presente nello Sprint1, diventa raggiungibile anche nel secondo termine.

### Hold

La `hold` include nell'oggetto di dominio `ioport` e `slot5` come slot, in modo che `change_slot_status` ne aggiorni lo stato, ma `getFreeSlot` li esclude dai candidati all'assegnazione. A ogni `change_slot_status` l'attore emette `hold_status` con lo stato di tutti gli slot in formato JSON (ad esempio `{"slot1":"FREE","ioport":"BOOKED",...}`); lo stesso evento è emesso all'arrivo di `link_webgui`. Il punto `ioport` di `HoldMap.json` è ora chiamato `ioport`, come l'attore. Il percorso del file di configurazione è costruito con `Paths.get`, indipendente dal sistema operativo.

### Handler

Il **`sonar_handler`** comunica con il Pico W tramite una connessione TCP (porta `8012`) e messaggi `ApplMessage` di `basicomm23`, le cui reply hanno identificatori con prefisso `p_`. Alla `detect_container` invia la Request `start_measure` e traduce la reply: `p_container_detected` in `container_detected`, `p_sonar_timeout` in `sonar_timeout`, `p_sonar_failure` in `sonar_failure`. L'attesa della reply è sincrona: durante la misura l'attore non elabora altri messaggi, ed è accettabile perché il `cargoservice` in quel momento attende soltanto quell'esito. Il codice è [qui](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak#L529-L569).

Il **`led_handler`** si collega alla porta `8014` del Pico W e ha due stati: in `off`, iniziale, invia il dispatch `stop_blink`, in `on` invia `blink_led`; `start_blinking` porta in `on` e `stop_blinking` in `off`. Il codice è [qui](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak#L571-L599).

L'attore **`ioport`** gestisce tre flussi. Alla `press_button(Session)` invia `request_to_load(Session)` al `cargoservice` e, alla reply, inoltra al web server `accepted(Session, slot)`, `rejected(Session)` o `retrylater(Session)` sul canale `/ioport`. Al `loading_completed` inoltra `completed(Session)` sullo stesso canale. Agli eventi `hold_status` e `service_status` risponde con `update_hold` e `update_service` sul canale `/display`; per il servizio traduce il valore booleano in `Service working` oppure `Out of service`. Allo `link_webgui` apre i due canali WebSocket verso `localhost:8010` e propaga `link_webgui` a `hold` e `cargoservice`. Il codice è [qui](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak#L392-L527).

### Web-gui e web server

Il web server (`WebServer.java`, Javalin, porta `8010`) comunica con `ioport` su tre canali. Verso il Context usa una connessione TCP sulla porta `8000` per `press_button` e `link_webgui`. Da `ioport` riceve due WebSocket: `/ioport` per l'esito di una singola richiesta (`accepted`, `rejected`, `retrylater`, `completed`), indirizzato a un solo client, e `/display` per lo stato della hold e del servizio, destinato a tutti. Poiché Context e web server possono partire in qualsiasi ordine, un thread dedicato tenta la connessione TCP a `localhost:8000` ogni 2 secondi e, a connessione riuscita, invia `link_webgui`; alla chiusura di `/ioport` la ricerca ricomincia.

La web-gui (`webgui.html` e `websocket.js`) contiene l'indicazione dello stato del servizio, una tabella con lo stato di `ioport` e degli slot da `slot1` a `slot5`, il pulsante _Request to load_ e due campi, `Request status` e `Slot assigned`. Il pulsante invia `request_to_load` sulla WebSocket `/webgui`; il file `websocket.js` si aspetta di ricevere messaggi in formato JSON per facilitare l'elaborazione dei messaggi lato client e a ogni nuovo messaggio ricevuto la pagina aggiorna i campi corrispondenti.

Il web server serve la pagina alla richiesta `GET /`. Sull'endpoint `/webgui` registra le sessioni dei browser per identificativo (quello della WebSocket), invia a ciascun nuovo browser l'ultimo stato noto di servizio e hold e, alla ricezione di `request_to_load`, invia a `ioport` il dispatch `press_button` con l'identificativo della sessione. Sull'endpoint `/ioport` riceve gli esiti, ne ricava la sessione, li traduce in JSON (`state`, `slot`) e li invia al solo browser corrispondente. Sull'endpoint `/display` riceve `update_service` e `update_hold`, li traduce in JSON, li memorizza e li invia a tutti i browser; alla chiusura del canale l'ultimo stato memorizzato è dimenticato. Il flusso è riassunto dal diagramma. Il codice del WebServer è disponibile [qui](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/main/java/webserver/WebServer.java) e quello della Web GUI è disponibile [qui](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/main/resources/webgui/websocket.js)

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser (web-gui)
    participant W as Web server
    participant IO as ioport
    participant CS as cargoservice
    participant H as hold

    W->>IO: link_webgui(0) (TCP)
    IO-->>W: apre i WebSocket /ioport e /display
    IO->>H: link_webgui(0)
    IO->>CS: link_webgui(0)
    H-)IO: evento hold_status
    CS-)IO: evento service_status
    IO->>W: update_hold, update_service (/display)
    W->>B: stato di hold e servizio a tutti i browser
    B->>W: "request_to_load" (WebSocket /webgui)
    W->>IO: press_button(sessione) (TCP)
    IO->>CS: request_to_load(sessione)
    CS-->>IO: engaged(sessione, slotN) | rejected(sessione) | retrylater(sessione)
    IO->>W: accepted(sessione, slotN) | rejected | retrylater (/ioport)
    W->>B: {"state": ..., "slot": ...} solo alla sessione
    Note over CS,H: durante il carico: change_slot_status verso hold, che emette hold_status
    CS->>IO: loading_completed(sessione)
    IO->>W: completed(sessione) (/ioport)
```

### Programma del Pico W

Il programma [tcp_server.py](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/main/resources/picow/tcp_server.py) è in MicroPython con `asyncio` e `picozero`. Si collega alla rete Wi-Fi con credenziali lette dal modulo locale `secrets.py` (non versionato) e avvia due server TCP, sonar sulla porta `8012` e led sulla porta `8014`. Il sonar è un HC-SR04 con `trigger` sul pin 14 ed `echo` sul pin 15; `DFREE` vale 0.8.

Alla Request `start_measure` il servizio del sonar campiona la distanza una volta al secondo per al massimo 30 secondi. Se `D < DFREE/2` per tre campioni consecutivi risponde `p_container_detected`, se `D > DFREE` per tre campioni consecutivi risponde `p_sonar_failure`; una misura nella fascia intermedia azzera entrambi i conteggi. Trascorsi i 30 secondi senza che nessuna delle due condizioni si verifichi risponde `p_sonar_timeout`. Le reply sono messaggi `ApplMessage` testuali, con payload `<identificatore>(0)`, destinatario `sonar_handler` e un numero progressivo. Il servizio del led, alla ricezione di `blink_led`, avvia un task che commuta il led ogni 0.3 secondi, e alla ricezione di `stop_blink` lo annulla e spegne il led; un `blink_led` ripetuto non avvia un secondo task.


### Modello Architetturale di Progetto

Siccome il modello architetturale non è stato modificato nella parte di progetto, rimandiamo a quello elaborato nella parte di [Analisi](#il-modello-dellanalisi)

## Testing

Non è stata realizzata una classe di test dedicata allo Sprint2. I casi del piano dipendono da stimoli fisici (ostacoli davanti al sonar per durate precise, fallimenti del robot) e dal tempo, e sono quindi stati verificati in fase di deployment sul sistema completo, replicando uno per uno i casi elencati nel Piano di Test. Per la web-gui si sono avviati Context e web server, aperti uno o due browser e osservati i campi e la tabella della pagina. Per sonar e led, con il Pico W collegato, si sono posti ostacoli davanti al sonar per le durate indicate e si sono osservati le console (`SONAR_HANDLER | Container detected`, `timeout`, `failure`, `CARGOSERVICE | Retry later: service unavailable`), il display e il led.

Tutti i casi hanno dato l'esito atteso: il ciclo di carico si conclude correttamente, compresa la gestione dei casi di errore (timeout del sonar, guasto del sonar, fallimento del movimento del robot). Per il core business restano di riferimento i test dello Sprint1, eseguiti sul progetto `cargoservice_sprint1`; la copia di `Sprint1Test.java` presente nel progetto dello Sprint2 non è stata adattata ai nuovi attori e non fa parte delle verifiche di questo sprint.

## Deployment

Il sistema gira su tre nodi. L'ambiente del robot, fornito dal committente, si avvia con `robotsmart26.yaml` (Docker) e comprende broker MQTT, `wenv` (porta 8090), la GUI (8085) e `robotsmart26` (8020, Context `ctx_smartrobot`). Il PC ospita il Context `ctx_cargoservice` (8000) e il web server (8010). Il Pico W esegue `tcp_server.py` con i due servizi TCP, sonar (8012) e led (8014). Il programma si carica con Thonny, insieme alla libreria `picozero` e a un file `secrets.py` con `WIFI_SSID` e `WIFI_PASSWORD`, dopo aver installato il firmware MicroPython come indicato nel capitolo _PicoW_ del Protobook. L'indirizzo IP del Pico W (`172.20.10.2`) è scritto sia nel programma sia negli handler, e va adattato alla rete in uso; Pico W e PC devono stare nella stessa rete.

Dalla cartella `project_Cargoservice/cargoservice_sprint2`:

```bash
docker compose -f robotsmart26.yaml up      # ambiente del robot
./gradlew run                               # Context cargoservice (Windows: gradlew.bat run)
./gradlew webgui                            # web server; poi aprire http://localhost:8010
```

Il Pico W va acceso prima del Context, perché gli handler aprono la connessione TCP alla creazione. L'ordine di avvio fra Context e web server è invece indifferente, grazie al ciclo di collegamento; il `cargoservice` resta in attesa del collegamento prima di accettare richieste.

### Esecuzione in container Docker

 In alternativa all'avvio con Gradle, il nodo PC può girare in un container Docker. L'immagine `cargoservice:sprint2` contiene il Context `ctx_cargoservice` (porta 8000) e il web server con la web-gui (porta 8010) nello stesso container: i due processi si parlano su `localhost`, come nell'esecuzione con Gradle, e non serve alcuna modifica al modello. Resta fuori dal container il codice del Pico W, ma siccome le interfaccie sono incluse nel container, è sufficiente seguire le indicazioni riportate sotto per ottenere un programma eseguibile.

I file si trovano in `project_Cargoservice/cargoservice_sprint2`:

| File                   | Contenuto                                                                                                                                                                                                                                  |
| ---------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `Dockerfile`           | Build in due fasi: compilazione con `gradle installDist` (JDK 17) e immagine finale con solo il JRE 17, le librerie, `sprint2.pl`, `sysRules.pl` e `src/main/resources` (letti a runtime con percorso relativo, ad esempio `HoldMap.json`) |
| `docker-entrypoint.sh` | Imposta l'host del robot nella copia di `sprint2.pl` dentro il container, avvia il web server in background e il Context in primo piano                                                                                                    |
| `docker-compose.yml`   | Costruisce l'immagine, pubblica le porte 8010 (web-gui) e 8000 (Context) e passa i parametri di rete                                                                                                                                       |

Il contesto di build è la cartella `project_Cargoservice`, perché `build.gradle` legge le librerie Unibo da `../unibolibs`.

Gli indirizzi dei nodi esterni sono scritti nel codice e nel modello (`127.0.0.1` per il Context del robot in `sprint2.pl`, `172.20.10.2` per il Pico W negli handler). Per non modificare i sorgenti sono quindi parametrizzati dall'esterno:

| Parametro    | Quando            | Default                | Significato                                                                                                                           |
| ------------ | ----------------- | ---------------------- | ------------------------------------------------------------------------------------------------------------------------------------- |
| `ROBOT_HOST` | Avvio             | `host.docker.internal` | Host del Context `ctx_smartrobot` (porta 8020): sostituisce `127.0.0.1` in `sprint2.pl`. Il default raggiunge il robot avviato sul PC |
| `PICO_IP`    | Build (`--build`) | `172.20.10.2`          | IP del Pico W: sostituisce l'indirizzo nel codice di `Sonar_handler` e `Led_handler` prima della compilazione                         |

Dalla cartella `project_Cargoservice/cargoservice_sprint2`:

```bash

docker compose up --build                   # container del cargoservice; poi aprire http://localhost:8010
```

Per usare un Pico W con un IP diverso: `PICO_IP=192.168.1.50 docker compose up --build` (in PowerShell: `$env:PICO_IP="192.168.1.50"; docker compose up --build`) e inserire nel Pico W un nuovo file `secrets.py` con il seguente formato:

```python
WIFI_SSID = "wifi_network_name"
WIFI_PASSWORD = "wifi_password"
```

Valgono le stesse regole di avvio del caso senza container: il Pico W va acceso prima, perché il Context apre la connessione verso il Pico W alla creazione degli attori. L'immagine compila il codice Kotlin generato in `src/it/unibo`, non il modello: dopo ogni modifica a `sprint2.qak` il codice va rigenerato e l'immagine ricostruita con `--build`.

## Piano di lavoro

Lo sprint è stato condotto analizzando prima i requisiti del sottoinsieme (R1–R9, assunzioni Q8–Q14) e il problema dell'integrazione dei dispositivi: gli handler per il Pico W, la collocazione della logica temporale sul dispositivo, la revisione del contratto, lo stato _Out of service_, il display come pubblicazione di eventi di stato, la gestione di più client con le sessioni e il fallimento del movimento del robot. Il risultato è stato formalizzato nel modello `sprint2.qak` e, prima del codice, è stato definito il Piano di Test. Il Project ha poi realizzato `sonar_handler`, `led_handler`, l'estensione del `cargoservice` e della `hold`, l'attore `ioport`, il web server, la web-gui e il programma del Pico W, seguito dalla verifica dei casi del piano in fase di deployment. Con questo sprint tutti i requisiti R1–R9 risultano realizzati.

## Team di lavoro

**Francesco Cenerini, Niccolò Leoncini, Pietro Milo Tasinato**.
Tutti e tre i componenti del team hanno partecipato attivamente a tutte le fasi di sviluppo e di stesura dello sprint.
