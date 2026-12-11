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

### Assunzioni (da confermare)

La numerazione prosegue quella dello Sprint1 (Q1–Q7). Per `DFREE` (Q8) assumiamo che sia un parametro del programma del Pico W: il `cargoservice` non lo conosce e riceve solo l'esito della misura; il valore adottato è 0.8, nell'unità restituita dal sensore (metri), quindi un container è rilevato sotto 0.4. Lo stato _Out of service_ è considerato reversibile (Q9): il `cargoservice` chiede la ricalibrazione del sonar e, alla conferma del Pico W, il servizio riparte. Il display mostra lo stato di ciascuno slot e non solo il numero di slot liberi (Q10); oltre a `slot1–slot4` mostra anche `slot5` e l'`ioport`, perché sono aree in cui il container sosta. Più client web-gui possono essere collegati contemporaneamente (Q11): tutti vedono lo stesso stato della hold e del servizio, mentre l'esito di una richiesta è mostrato solo a chi l'ha inviata. Le finestre temporali di 3 e 30 secondi sono misurate dal Pico W, che invia al PC solo l'esito (Q12). Il sonar è interrogato soltanto nello stato _engaged_ e non a riposo (Q13): il guasto viene quindi scoperto alla prima richiesta accettata dopo che si è verificato. Infine, il testo non dice come comportarsi se il robot non riesce a completare un movimento, caso lasciato aperto nello Sprint1 (Q6): assumiamo (Q14) che il robot torni in `home`, si riallinei e ritenti il percorso una volta, e che a un ulteriore fallimento il carico sia abbandonato.

## Analisi del Problema

Il sistema è **distribuito ed eterogeneo**: il PC ospita il `cargoservice` e il web server (Kotlin/Java), il Pico W ospita sonar e led (MicroPython), il browser del cliente esegue la web-gui (HTML/JavaScript) e l'ambiente del robot è quello fornito dal committente. Come stabilito nello Sprint0, _web-gui_ è il dispositivo con pushbutton e display, mentre _IOPort_ resta la zona della hold dove il robot ritira il container.

Il sonar (HC-SR04) misura la distanza `D`: se `D < DFREE/2` per un tempo ragionevole (circa 3 secondi) il container è presente nell'area del sensore, se `D > DFREE` per almeno 3 secondi il sonar è considerato guasto e il sistema è _Out of service_. Il led embedded del Pico W lampeggia per tutta la durata dello stato _engaged_.

### Strategie e tecnologie

Le scelte tengono conto delle competenze del team e dei tempi di sviluppo. Gli attori restano espressi in Qak, che permette di dichiarare in modo nativo i messaggi e le interazioni fra i componenti, senza il codice di contorno che servirebbe con oggetti Java. Il web server usa Javalin con WebSocket, perché consente di inviare gli aggiornamenti al browser senza che questo debba interrogare il server. Il Pico W è programmato in MicroPython con `asyncio` e la libreria `picozero`, come presentato nel Protobook, perché permette di gestire con un solo programma i due servizi (sonar e led) e il lampeggio del led senza bloccare la misura.

### Integrazione del Pico W

Il Pico W non è un nodo Qak: si raggiunge via TCP con messaggi `ApplMessage` di `basicomm23`. Il `cargoservice` non deve conoscerne indirizzo e protocollo, perché nello Sprint1 dipendeva solo dal contratto verso i mock. Per questo `sonar_mock` e `led_mock` sono sostituiti da due attori adattatori nel Context del `cargoservice`, `sonar_handler` (connessione TCP alla porta `8012` del Pico W) e `led_handler` (porta `8014`). In questo modo indirizzo e protocollo del dispositivo, le cui reply hanno identificatori con prefisso `p_`, restano confinati negli handler e il `cargoservice` non cambia se cambia il dispositivo. Sonar e led sono funzioni indipendenti, quindi sono due servizi e due attori distinti, e l'interfaccia verso il `cargoservice` resta quella dei mock, estesa solo dove serve.

### Logica temporale del sonar

Le regole sul sonar contengono tempi (3 s di presenza, 30 s concessi al cliente, 3 s di guasto) e si può scegliere se applicarli sul PC, facendo inviare al Pico W le misure, oppure sul Pico W, facendogli inviare solo l'esito. Adottiamo la seconda (Q12), perché i filtri lavorano su campioni frequenti e conviene tenerli vicino al sensore senza far transitare un flusso di misure sulla rete, perché il `cargoservice` resta privo di conoscenza su `D` e `DFREE` e ragiona solo in termini di esiti del dominio, e perché `detect_container` resta una Request con più Reply, a cui si aggiunge soltanto l'esito di guasto. Il costo della scelta è che `DFREE` e i tempi risiedono in un programma esterno al progetto Qak.

### Revisione del contratto dei mock

Rispetto allo Sprint1 la revisione introduce `sonar_failure`, un terzo esito della Request `detect_container`, emesso quando `D > DFREE` per almeno 3 secondi (R9); è una Reply e non un evento perché cambia il comportamento del chiamante. `recalibrate_sonar` e la sua Reply `sonar_recalibrated` permettono al `cargoservice` di chiedere il ripristino del sonar dopo un guasto e di attenderne la conferma (Q9). Gli altri messaggi verso i dispositivi (`start_blinking`, `stop_blinking`, `detect_container`, `container_detected`, `sonar_timeout`) sono invariati. Le novità legate alla web-gui, ossia gli eventi di stato, il dispatch di collegamento e la sessione del client, sono discusse nelle sezioni seguenti.

### Stato _Out of service_

Alla reply `sonar_failure` il `cargoservice` pone il flag `System_out_of_service`: da quel momento `start_engage` risponde `retrylater` (R2), con lo stesso ramo già usato per l'IOPort occupata. Lo slot che era stato prenotato per la richiesta in corso torna libero, il nuovo stato del servizio è pubblicato e il `cargoservice` invia `recalibrate_sonar` prima di tornare in `disengaged`. Alla reply `sonar_recalibrated` il flag torna falso e il nuovo stato è di nuovo pubblicato (Q9). Poiché la ricalibrazione è una Request asincrona, nel frattempo il `cargoservice` resta reattivo e risponde `retrylater` alle nuove richieste.

### Gestione del led

Per il led bastano due comandi, `blink_led` e `stop_blink`, inviati come dispatch: la cadenza del lampeggio è gestita dal Pico W e non attraversa la rete. Poiché il `cargoservice` invia `stop_blinking` a ogni ritorno in `disengaged`, il led si spegne in tutti i casi di uscita dallo stato _engaged_ (carico concluso, timeout, guasto).

### Fallimento del movimento del robot

Lo Sprint1 non gestiva la reply `moverobotfailed` del robot (Q6). Senza gestione, un movimento fallito lascerebbe il `cargoservice` in attesa di una reply che non arriverà più. Con l'assunzione Q14, alla prima reply `moverobotfailed` il `cargoservice` antepone `home` al percorso residuo, in modo che il robot torni in `home`, si riallinei con la Request `tuneAtHome` (fornita da `robotsmart` per riposizionare il robot in `home`) e riprenda poi dal punto che era fallito. Al fallimento successivo il carico è abbandonato e il `cargoservice` torna in `disengaged`. Il percorso residuo non si consuma al momento della richiesta di movimento ma solo quando il robot ha raggiunto il punto, così che il punto fallito possa essere ritentato. Inoltre il `cargoservice` comunica al robot la posizione `home` (`setrobotstate`) a ogni ritorno in `disengaged`, e non solo all'avvio.

### Display: stato della hold e del servizio

Il display deve mostrare lo stato della hold e quello del servizio (R8). Esistono due modi di ottenere queste informazioni: la web-gui, o il componente che la serve, può interrogare periodicamente la `hold` e il `cargoservice`, oppure questi possono pubblicare le variazioni. Adottiamo la seconda soluzione, perché lo stato cambia a ogni passo del ciclo di carico e un'interrogazione periodica sarebbe in ritardo o inutilmente frequente, e perché pubblicare un evento lascia `hold` e `cargoservice` ignari di chi lo osserva, in coerenza con quanto fatto nello Sprint1 per l'IOPort occupata. Sono quindi introdotti due eventi: `hold_status`, emesso dalla `hold` a ogni cambio di stato di uno slot, e `service_status`, emesso dal `cargoservice` quando il servizio entra o esce da _Out of service_. Ogni `hold_status` contiene lo stato completo di tutti gli slot e non solo la variazione, così un client appena collegato può allinearsi con l'ultimo messaggio ricevuto. Per poter mostrare anche dove sosta il container, la `hold` tratta come slot a tutti gli effetti, con lo stesso ciclo `FREE`, `BOOKED`, `OCCUPIED`, anche l'`ioport` e `slot5`, senza che questi siano mai assegnabili a un carico. Il `cargoservice` prenota l'`ioport` mentre attende il container, lo segna occupato al rilevamento e lo libera quando il robot lo ha prelevato, e segna `slot5` occupato per la durata della marcatura. L'evento `ioport_occupied` dello Sprint1 diventa così superfluo, perché la stessa informazione è contenuta nello stato dell'`ioport`.

L'attore `ioport` è l'unico osservatore degli eventi nel Context: li traduce nel formato della web-gui e li inoltra al web server. Il messaggio sul servizio è `Service working` oppure `Out of service`.

### Web-gui e collegamento con il cargoservice

Un browser non parla con il Context Qak, che usa TCP e il protocollo `basicomm23`, servono quindi tre componenti. La **web-gui** nel browser offre pushbutton e display. Il **web server** (Javalin, porta `8010`) serve la pagina, riceve la pressione del pushbutton via WebSocket e diffonde gli aggiornamenti ai browser collegati. L'attore **`ioport`** nel Context trasforma `press_button` in `request_to_load` e restituisce l'esito al web server. Il web server non invia direttamente la `request_to_load` perché `ioport` ha già questo compito dallo Sprint1 (dove si chiamava `io_port`): la web-gui sostituisce solo il mittente di `press_button`, e il contratto verso il `cargoservice` non cambia.

Il collegamento usa canali distinti per tipi di traffico distinti. Dal web server a `ioport` va una connessione TCP sulla porta `8000` per `press_button` e `link_webgui`. Da `ioport` al web server vanno due WebSocket: `/ioport` per l'esito di una singola richiesta (`accepted`, `rejected`, `retrylater`, `completed`), indirizzato a un solo client, e `/display` per lo stato della hold e del servizio, destinato a tutti. Poiché Context e web server possono partire in qualsiasi ordine, il web server ritenta la connessione TCP ogni 2 secondi e, una volta connesso, invia `link_webgui`; se il canale `/ioport` si chiude, il ciclo ricomincia. All'arrivo di `link_webgui`, `ioport` apre i due canali WebSocket e inoltra `link_webgui` alla `hold` e al `cargoservice`, i quali pubblicano il proprio stato corrente: il display è così allineato fin dall'inizio. Per lo stesso motivo il `cargoservice` resta in `setup` finché non riceve `link_webgui`, perché non avrebbe un display su cui pubblicare il proprio stato. Il web server conserva l'ultimo stato della hold e del servizio e lo invia a ogni browser che si collega, così anche un client entrato in ritardo vede subito lo stato corrente.

### Più client e sessioni

Con più web-gui collegate (Q11) l'esito di una richiesta deve arrivare al client che l'ha fatta: se fosse diffuso a tutti, un client mostrerebbe lo slot assegnato a un altro. La Request `request_to_load` è inoltrata da `ioport` al `cargoservice`, che risponde a `ioport` e non conosce i browser. Il web server assegna a ogni browser l'identificativo di sessione della sua WebSocket e lo inserisce nel dispatch `press_button`; `ioport` lo include in `request_to_load` e il `cargoservice` lo memorizza e lo restituisce in tutte le reply (`engaged(Session, SLOT)`, `rejected(Session)`, `retrylater(Session)`) senza interpretarlo. Il web server lo legge dal messaggio ricevuto e recapita l'esito alla sola sessione corrispondente. Al termine del ciclo il `cargoservice` invia a `ioport` il dispatch `loading_completed(Session)`, che riporta la web-gui di quel client allo stato iniziale, perché non continui a mostrare un'accettazione già evasa.

### Il modello dell'analisi

**TODO: inserire modello qak dell'architettura**

Le novità del vocabolario Qak rispetto allo Sprint1 sono:

```text
Reply    engaged            : engaged(Session, SLOT)  for request_to_load      // con la sessione
Reply    sonar_failure      : sonar_failure(ARG)      for detect_container
Request  recalibrate_sonar  : recalibrate_sonar(ARG)
Reply    sonar_recalibrated : sonar_recalibrated(ARG) for recalibrate_sonar
Request  tuneAtHome         : tuneAtHome(ARG)                                  // fornito da robotsmart
Reply    tuneDone           : tuneDone(ARG)           for tuneAtHome
Event    service_status     : service_status(ARG)                              // true se Out of service
Event    hold_status        : hold_status(STATUS)                              // stato di tutti gli slot
Dispatch loading_completed  : loading_completed(ARG)
Dispatch link_webgui        : link_webgui(ARG)
```

`request_to_load`, `rejected` e `retrylater` trasportano ora la sessione nel payload; `ioport_occupied` è eliminato.

Il protocollo con il Pico W non fa parte del vocabolario Qak ed è definito dagli handler. Il `sonar_handler` invia la Request `start_measure` e riceve `p_container_detected`, `p_sonar_timeout` oppure `p_sonar_failure`; invia la Request `recalibrate_sonar` e riceve `p_sonar_recalibrated`. Il `led_handler` invia i dispatch `blink_led` e `stop_blink`, senza risposta.

Il `cargoservice` e la `hold` mantengono il ruolo dello Sprint1, il primo con la gestione aggiuntiva di `sonar_failure`, dello stato _Out of service_, del fallimento del robot e della sessione, la seconda con la pubblicazione di `hold_status`. `ioport` è il proxy della web-gui, mentre `sonar_handler` e `led_handler` sono gli adattatori dei dispositivi. Il modello completo è in [sprint2.qak](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak).

## Piano di Test

Il piano è definito sul modello dell'analisi. I casi 7–12 richiedono il Pico W, mentre il caso 14 permette di verificare la logica degli handler senza hardware.

| #   | Stimolo                                                      | Risultato atteso                                                                                | Req.       |
| --- | ------------------------------------------------------------ | ----------------------------------------------------------------------------------------------- | ---------- |
| 1   | Pulsante della web-gui, sistema a riposo                     | La web-gui mostra `Accepted` e lo slot                                                          | R1, R4     |
| 2   | Pulsante con hold piena                                      | La web-gui mostra `Rejected`                                                                    | R3         |
| 3   | Pulsante con IOPort occupata                                 | La web-gui mostra `Retry later`                                                                 | R2         |
| 4   | Due web-gui collegate, pressione in una                      | L'esito compare solo nel client che ha premuto; lo stato della hold in entrambi                 | R1, R8     |
| 5   | Nuovo browser collegato a sistema già avviato                | Mostra subito stato della hold e del servizio correnti                                          | R8         |
| 6   | Durante un carico                                            | La tabella degli slot segue `FREE`, `BOOKED`, `OCCUPIED` per `ioport`, `slot5` e slot           | R8         |
| 7   | `D < DFREE/2` per ~3 s dopo l'accettazione                   | `container_detected`: il robot inizia il trasporto                                              | R6         |
| 8   | Nessun container entro 30 s                                  | `sonar_timeout`: torna _disengaged_, slot `FREE`, led spento                                    | R6         |
| 9   | `D > DFREE` per almeno 3 s                                   | `sonar_failure`: display `Out of service`; nuove richieste ricevono `retrylater`                | R2, R8, R9 |
| 10  | `D > DFREE` per meno di 3 s                                  | Nessun cambio di stato                                                                          | R9         |
| 11  | `D` rientra nel campo dopo _Out of service_                  | `sonar_recalibrated`: display `Service working`, il servizio riparte                            | R8, R9     |
| 12  | Stato _engaged_                                              | Il led lampeggia; si spegne al ritorno in _disengaged_                                          | R5         |
| 13  | Fallimento di un movimento del robot                         | Il robot torna in `home` e ritenta una volta; a un ulteriore fallimento il carico è abbandonato | R7         |
| 14  | Sonar simulato: server TCP che risponde con i messaggi `p_*` | Ciascuna reply è tradotta nell'esito Qak corrispondente                                         | R6, R9     |

Il piano comprende anche la verifica del collegamento tra web server e Context: l'avvio dei due processi in ordine diverso e la chiusura del canale `/ioport` devono portare, in entrambi i casi, a un collegamento stabilito o ripristinato.

## Project

Il Project specializza il modello in `sprint2.qak` per gli attori, in `WebServer.java` e nelle risorse `webgui/` per la web-gui, in `tcp_server.py` per il Pico W. Il codice in `src/it/unibo` è generato dalla software factory Qak.

### Modifiche al cargoservice

Il ciclo di carico è quello dello Sprint1; cambiano l'avvio, l'attesa del container, il percorso del robot e il suo completamento. In `setup` il `cargoservice` attende `link_webgui` e passa a `send_status`, dove pubblica il primo `service_status`; da `disengaged` può riceverlo di nuovo, se il web server si ricollega. In `start_engage` memorizza la sessione contenuta in `request_to_load`. In `request_sonar` segna l'`ioport` come `BOOKED` e invia `detect_container` al `sonar_handler`; in `wait_sonar` alle reply `container_detected` e `sonar_timeout` si aggiunge `sonar_failure`. Al rilevamento del container l'`ioport` diventa `OCCUPIED`; quando il robot lo ha raggiunto e orientato torna `FREE`. Il fallimento del sonar porta in `handle_sonar_failure`, dove si imposta `System_out_of_service`, si libera lo slot prenotato, si pubblica `service_status` e si invia `recalibrate_sonar`; alla reply `sonar_recalibrated` lo stato `sonar_reset` azzera il flag e pubblica di nuovo `service_status`.

Il percorso del robot si consuma dopo il raggiungimento del punto (`setdirectiondone`) e non all'invio del movimento. Alla reply `moverobotfailed` lo stato `handle_error` antepone `home` al percorso e, al primo fallimento (contatore `robotFailed`), riprende da `get_point`, altrimenti torna in `disengaged`. All'arrivo in `home` il robot è riallineato con `tuneAtHome` (stati `tune_done` e `check_tune`). Durante la marcatura `slot5` è `OCCUPIED`. Al termine, in `loading_completed`, si invia `loading_completed(Session)` a `ioport`. La guardia `Io_port_occupied || System_out_of_service` di `start_engage`, già presente nello Sprint1, diventa raggiungibile anche nel secondo termine.

### Hold

La `hold` include nell'oggetto di dominio `ioport` e `slot5` come slot, in modo che `change_slot_status` ne aggiorni lo stato, ma `getFreeSlot` li esclude dai candidati all'assegnazione. A ogni `change_slot_status` l'attore emette `hold_status` con lo stato di tutti gli slot in formato JSON (ad esempio `{"slot1":"FREE","ioport":"BOOKED",...}`); lo stesso evento è emesso all'arrivo di `link_webgui`. Il punto `ioport` di `HoldMap.json` è ora chiamato `ioport`, come l'attore. Il percorso del file di configurazione è costruito con `Paths.get`, indipendente dal sistema operativo.

### Handler

Il **`sonar_handler`**, alla `detect_container`, invia `start_measure` al Pico W e traduce la reply: `p_container_detected` in `container_detected`, `p_sonar_timeout` in `sonar_timeout`, `p_sonar_failure` in `sonar_failure`. Alla `recalibrate_sonar` inoltra la Request e, alla reply `p_sonar_recalibrated`, risponde `sonar_recalibrated`. L'attesa della reply è sincrona: durante la misura l'attore non elabora altri messaggi, ed è accettabile perché il `cargoservice` in quel momento attende soltanto quell'esito. Il codice è [qui](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak#L537-L593).

Il **`led_handler`** ha due stati: in `off`, iniziale, invia `stop_blink`, in `on` invia `blink_led`; `start_blinking` porta in `on` e `stop_blinking` in `off`. Il codice è [qui](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak#L595-L623).

L'attore **`ioport`** gestisce tre flussi. Alla `press_button(Session)` invia `request_to_load(Session)` al `cargoservice` e, alla reply, inoltra al web server `accepted(Session, slot)`, `rejected(Session)` o `retrylater(Session)` sul canale `/ioport`. Al `loading_completed` inoltra `completed(Session)` sullo stesso canale. Agli eventi `hold_status` e `service_status` risponde con `update_hold` e `update_service` sul canale `/display`; per il servizio traduce il valore booleano in `Service working` oppure `Out of service`. Allo `link_webgui` apre i due canali WebSocket verso `localhost:8010` e propaga `link_webgui` a `hold` e `cargoservice`. Il codice è [qui](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak#L400-L535).

### Web-gui e web server

La web-gui (`webgui.html` e `websocket.js`) contiene l'indicazione dello stato del servizio, una tabella con lo stato di `ioport` e degli slot da `slot1` a `slot5`, il pulsante _Request to load_ e due campi, `Request status` e `Slot assigned`. Il pulsante invia `request_to_load` sulla WebSocket `/webgui`; a ogni messaggio JSON ricevuto la pagina aggiorna i campi corrispondenti: l'esito della richiesta e lo slot, oppure lo stato del servizio, oppure la tabella.

Il web server (`WebServer.java`, Javalin, porta `8010`) serve la pagina alla richiesta `GET /`. Sull'endpoint `/webgui` registra le sessioni dei browser per identificativo, invia a ciascun nuovo browser l'ultimo stato noto di servizio e hold e, alla ricezione di `request_to_load`, invia a `ioport` il dispatch `press_button` con l'identificativo della sessione. Sull'endpoint `/ioport` riceve gli esiti, ne ricava la sessione, li traduce in JSON (`state`, `slot`) e li invia al solo browser corrispondente. Sull'endpoint `/display` riceve `update_service` e `update_hold`, li traduce in JSON, li memorizza e li invia a tutti i browser; alla chiusura del canale l'ultimo stato memorizzato è dimenticato. Un thread dedicato tenta la connessione TCP a `localhost:8000` ogni 2 secondi e, a connessione riuscita, invia `link_webgui`; alla chiusura di `/ioport` la ricerca ricomincia. Il flusso è riassunto dal diagramma.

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

Il programma [tcp_server.py](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/main/resources/tcp_server.py) è in MicroPython con `asyncio` e `picozero`. Si collega alla rete Wi-Fi con credenziali lette dal modulo locale `secrets.py` (non versionato) e avvia due server TCP, sonar sulla porta `8012` e led sulla porta `8014`. Il sonar è un HC-SR04 con `trigger` sul pin 14 ed `echo` sul pin 15; `DFREE` vale 0.8.

Alla Request `start_measure` il servizio del sonar campiona la distanza una volta al secondo per al massimo 30 secondi. Se `D < DFREE/2` per tre campioni risponde `p_container_detected`, se `D > DFREE` per tre campioni risponde `p_sonar_failure`; trascorsi i 30 secondi senza che nessuna delle due condizioni si verifichi risponde `p_sonar_timeout`. Alla Request `recalibrate_sonar` attende, controllando ogni mezzo secondo, che la distanza rientri sotto `DFREE` e poi risponde `p_sonar_recalibrated`. Le reply sono messaggi `ApplMessage` testuali, con payload `<identificatore>(0)`, destinatario `sonar_handler` e un numero progressivo. Il servizio del led, alla ricezione di `blink_led`, avvia un task che commuta il led ogni 0.3 secondi, e alla ricezione di `stop_blink` lo annulla e spegne il led; un `blink_led` ripetuto non avvia un secondo task.

## Testing

`Sprint1Test.java` resta valido per la logica della hold e per i casi del ciclo di carico che non coinvolgono i dispositivi. Con lo Sprint2 non è più applicabile così com'è: `test_sonarMock` usa l'attore `sonar_mock`, sostituito da `sonar_handler`, e i test che inviano `press_button` a `io_port` devono usare ora l'attore `ioport` e la sessione nel payload; i test che attraversano il ciclo completo richiedono inoltre il Pico W, perché l'attesa del container passa dal `sonar_handler`.

**TODO**: adeguare `Sprint1Test` e scrivere la classe di test dello Sprint2.

I casi del piano sono verificati con prove di sistema. Per la web-gui si avviano Context e web server, si aprono uno o due browser e si osservano i campi e la tabella della pagina. Per sonar e led, con il Pico W collegato, si pongono ostacoli davanti al sonar per le durate indicate e si osservano le console (`SONAR_HANDLER | Container detected`, `timeout`, `failure`, `Sonar operational`, `CARGOSERVICE | Retry later: service unavailable`), il display e il led.

Esiti: **TODO** da compilare dopo le prove, caso per caso (1–13); il caso 14 non è ancora automatizzato.

## Deployment

Il sistema gira su tre nodi. L'ambiente del robot, fornito dal committente, si avvia con `robotsmart26.yaml` (Docker) e comprende broker MQTT, `wenv` (porta 8090), la GUI (8085) e `robotsmart26` (8020, Context `ctx_smartrobot`). Il PC ospita il Context `ctx_cargoservice` (8000) e il web server (8010). Il Pico W esegue `tcp_server.py` con i due servizi TCP, sonar (8012) e led (8014). Il programma si carica con Thonny, insieme alla libreria `picozero` e a un file `secrets.py` con `WIFI_SSID` e `WIFI_PASSWORD`, dopo aver installato il firmware MicroPython come indicato nel capitolo _PicoW_ del Protobook. L'indirizzo IP del Pico W (`172.20.10.2`) è scritto sia nel programma sia negli handler, e va adattato alla rete in uso; Pico W e PC devono stare nella stessa rete.

Dalla cartella `project_Cargoservice/cargoservice_sprint2`:

```bash
docker compose -f robotsmart26.yaml up      # ambiente del robot
./gradlew run                               # Context cargoservice (Windows: gradlew.bat run)
```

Il web server si avvia eseguendo la classe `webserver.WebServer`, dopo di che si apre `http://localhost:8010`. Il Pico W va acceso prima del Context, perché gli handler aprono la connessione TCP alla creazione. L'ordine di avvio fra Context e web server è invece indifferente, grazie al ciclo di collegamento; il `cargoservice` resta in attesa del collegamento prima di accettare richieste. I file `sprint2.pl` e `sysRules.pl` sono generati dalla software factory e vanno rigenerati dopo ogni modifica a `sprint2.qak`.

## Piano di lavoro

Lo sprint è stato condotto analizzando prima i requisiti del sottoinsieme (R1–R9, assunzioni Q8–Q14) e il problema dell'integrazione dei dispositivi: gli handler per il Pico W, la collocazione della logica temporale sul dispositivo, la revisione del contratto, lo stato _Out of service_, il display come pubblicazione di eventi di stato, la gestione di più client con le sessioni e il fallimento del movimento del robot. Il risultato è stato formalizzato nel modello `sprint2.qak` e, prima del codice, è stato definito il Piano di Test. Il Project ha poi realizzato `sonar_handler`, `led_handler`, l'estensione del `cargoservice` e della `hold`, l'attore `ioport`, il web server, la web-gui e il programma del Pico W, seguito dalla verifica dei casi del piano. Con questo sprint tutti i requisiti R1–R9 risultano realizzati.

## Team di lavoro

**Francesco Cenerini, Niccolò Leoncini, Pietro Milo Tasinato**.
Tutti e tre i componenti del team hanno partecipato attivamente a tutte le fasi di sviluppo e di stesura dello sprint.
