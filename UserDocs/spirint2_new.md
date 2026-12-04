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

> **Sostituzione dei mock con i dispositivi reali**: l'IOPort diventa una **web-gui** (pushbutton e display) servita da un web server; sonar e led sono realizzati sul **Raspberry Pi Pico W**, come indicato dal committente nello [Sprint0](../UserDocs/sprint0.md). Lo Sprint2 analizza i dispositivi e le loro interazioni con il `cargoservice`, rivede il contratto di messaggi dei mock e rende raggiungibile lo stato _Out of service_ (R2, R9).

## Analisi dei requisiti

La tabella riassume lo stato dei requisiti R1–R9 prima e dopo lo Sprint2.

| Req.  | Contenuto                                                                              | Dopo lo Sprint1                        | Nello Sprint2                                                                                   |
| ----- | -------------------------------------------------------------------------------------- | -------------------------------------- | ----------------------------------------------------------------------------------------------- |
| R1    | Richiesta di carico tramite il pushbutton dell'IOPort                                  | Simulata da `io_port` (`press_button`) | Pushbutton reale nella web-gui                                                                  |
| R2    | `retrylater` se IOPort occupata o sistema _Out of service_                             | Solo IOPort occupata                   | Ramo _Out of service_ raggiungibile                                                             |
| R3–R4 | Rifiuto se hold piena; accettazione con slot riservato                                 | Realizzati                             | L'esito è mostrato nella web-gui                                                                |
| R5    | Led lampeggiante durante lo stato _engaged_                                            | `led_mock` (solo log)                  | Led del Pico W                                                                                  |
| R6    | Container nell'area del sonar entro il tempo prefissato; rilevamento con `D < DFREE/2` | `sonar_mock`                           | Sonar HC-SR04 del Pico W                                                                        |
| R7    | Trasporto con il cargorobot                                                            | Realizzato                             | Invariato                                                                                       |
| R8    | Display: stato della hold, `Service working`, `Out of service`                         | Non realizzato                         | Mostrati risposta e slot; **stato della hold e del servizio rinviati alla versione successiva** |
| R9    | `Out of service` se `D > DFREE` per almeno 3 secondi                                   | Non realizzato                         | Rilevato dal Pico W e gestito dal `cargoservice`                                                |

### Assunzioni (da confermare)

La numerazione prosegue quella dello Sprint1 (Q1–Q7). Per `DFREE` (Q8) assumiamo che sia un parametro del programma del Pico W: il `cargoservice` non lo conosce e riceve solo l'esito della misura (valore: **TODO**). Lo stato _Out of service_ è considerato reversibile (Q9): il `cargoservice` chiede la ricalibrazione del sonar e, alla conferma del Pico W, il servizio riparte. Il display mostrerà lo stato di ciascuno slot e non solo il numero di slot liberi (Q10), e più client web-gui possono essere collegati contemporaneamente, ricevendo tutti gli stessi aggiornamenti (Q11). Le finestre temporali di 3 e 30 secondi sono misurate dal Pico W, che invia al PC solo l'esito (Q12). Infine il sonar è interrogato soltanto nello stato _engaged_ e non a riposo (Q13): il guasto viene quindi scoperto alla prima richiesta accettata dopo che si è verificato.

## Analisi del Problema

Il sistema è **distribuito ed eterogeneo**: il PC ospita il `cargoservice` e il web server (Kotlin/Java), il Pico W ospita sonar e led (MicroPython), il browser del cliente esegue la web-gui (HTML/JavaScript) e l'ambiente del robot è quello fornito dal committente. Come stabilito nello Sprint0, _web-gui_ è il dispositivo con pushbutton e display, mentre _IOPort_ resta la zona della hold dove il robot ritira il container.

Il sonar (HC-SR04) misura la distanza `D`: se `D < DFREE/2` per un tempo ragionevole (circa 3 secondi) il container è presente nell'area del sensore, se `D > DFREE` per almeno 3 secondi il sonar è considerato guasto e il sistema è _Out of service_. Il led embedded del Pico W lampeggia per tutta la durata dello stato _engaged_.

### Integrazione del Pico W

Il Pico W non è un nodo Qak: si raggiunge via TCP con messaggi `ApplMessage` di `basicomm23`. Il `cargoservice` non deve conoscerne indirizzo e protocollo, perché nello Sprint1 dipendeva solo dal contratto verso i mock. Per questo `sonar_mock` e `led_mock` sono sostituiti da due attori adattatori nel Context del `cargoservice`, `sonar_handler` (connessione TCP alla porta `8012` del Pico W) e `led_handler` (porta `8014`). In questo modo indirizzo e protocollo del dispositivo, le cui reply hanno identificatori con prefisso `p_`, restano confinati negli handler e il `cargoservice` non cambia se cambia il dispositivo. Sonar e led sono funzioni indipendenti, quindi sono due servizi e due attori distinti, e l'interfaccia verso il `cargoservice` resta quella dei mock, estesa solo dove serve. Il Context `ctx_picow` è dichiarato nel modello solo per rappresentare il nodo del dispositivo: nessun QActor vi è allocato.

### Logica temporale del sonar

Le regole sul sonar contengono tempi (3 s di presenza, 30 s concessi al cliente, 3 s di guasto) e si può scegliere se applicarli sul PC, facendo inviare al Pico W le misure, oppure sul Pico W, facendogli inviare solo l'esito. Adottiamo la seconda (Q12), perché i filtri lavorano su campioni frequenti e conviene tenerli vicino al sensore senza far transitare un flusso di misure sulla rete, perché il `cargoservice` resta privo di conoscenza su `D` e `DFREE` e ragiona solo in termini di esiti del dominio, e perché `detect_container` resta una Request con più Reply, a cui si aggiunge soltanto l'esito di guasto. Il costo della scelta è che `DFREE` e i tempi risiedono in un programma esterno al progetto Qak.

### Revisione del contratto dei mock

Rispetto allo Sprint1 la revisione introduce quattro nuovi messaggi. `sonar_failure` è un terzo esito della Request `detect_container`, emesso quando `D > DFREE` per almeno 3 secondi (R9); è una Reply e non un evento perché cambia il comportamento del chiamante. `recalibrate_sonar` e la sua Reply `sonar_recalibrated` permettono al `cargoservice` di chiedere il ripristino del sonar dopo un guasto e di attenderne la conferma (Q9). `out_of_service` è un evento, perché segnala a chiunque sia interessato, in particolare al futuro display, che il sistema è fuori servizio senza che chi lo emette conosca gli osservatori. `link_webgui` è un dispatch con cui il web server avvisa `io_port` di aprire il canale di ritorno verso la web-gui. Gli altri messaggi (`press_button`, `start_blinking`, `stop_blinking`, `detect_container`, `container_detected`, `sonar_timeout`) sono invariati; `press_button` ora nasce dal web server.

### Stato _Out of service_

Alla reply `sonar_failure` il `cargoservice` pone il flag `System_out_of_service`: da quel momento `start_engage` risponde `retrylater` (R2), con lo stesso ramo già usato per l'IOPort occupata. Il `cargoservice` torna in `disengaged`, dove emette l'evento `out_of_service`, e invia `recalibrate_sonar`; alla reply `sonar_recalibrated` il flag torna falso (Q9). Poiché la ricalibrazione è una Request asincrona, nel frattempo il `cargoservice` resta reattivo e risponde `retrylater` alle nuove richieste.

### Gestione del led
Per il led bastano due comandi, `blink_led` e `stop_blink`, inviati come dispatch: la cadenza del lampeggio è gestita dal Pico W e non attraversa la rete. Poiché il `cargoservice` invia `stop_blinking` a ogni ritorno in `disengaged`, il led si spegne in tutti i casi di uscita dallo stato _engaged_ (carico concluso, timeout, guasto).

### Web-gui e collegamento con il cargoservice

Un browser non parla con il Context Qak, che usa TCP e il protocollo `basicomm23`, servono quindi tre componenti. La **web-gui** nel browser che offre pushbutton e display. Il **web server** (Javalin, porta `8010`) serve la pagina, riceve la pressione del pushbutton via WebSocket e diffonde gli esiti a tutti i browser collegati (Q11). L'attore **`io_port`** nel Context trasforma `press_button` in `request_to_load` e restituisce l'esito al web server. Il web server non invia direttamente la `request_to_load` perché `io_port` ha già questo compito dallo Sprint1: la web-gui sostituisce solo il mittente di `press_button`, e il contratto verso il `cargoservice` non cambia.

Il collegamento usa due canali: dal web server a `io_port` via TCP sulla porta `8000` (`press_button` e `link_webgui`) e da `io_port` al web server via WebSocket sull'endpoint `/ioport` (`accepted(slot)`, `rejected`, `retrylater`). Poiché Context e web server possono partire in qualsiasi ordine, il web server ritenta la connessione TCP ogni 2 secondi e, una volta connesso, invia `link_webgui`; se il canale `/ioport` si chiude, il ciclo ricomincia. Il web server traduce infine gli esiti in un JSON con `state` e `slot` (`Accepted` con lo slot, `Rejected`, `Retry later`), così la web-gui non conosce il vocabolario Qak.

### Il modello dell'analisi

**TODO: inserire modello qak dell'architettura**

Le novità del vocabolario Qak rispetto allo Sprint1 sono:

```text
Reply    sonar_failure      : sonar_failure(ARG)      for detect_container
Request  recalibrate_sonar  : recalibrate_sonar(ARG)
Reply    sonar_recalibrated : sonar_recalibrated(ARG) for recalibrate_sonar
Event    out_of_service     : out_of_service(ARG)
Dispatch link_webgui        : link_webgui(ARG)
```

Il protocollo con il Pico W non fa parte del vocabolario Qak ed è definito dagli handler. Il `sonar_handler` invia la Request `start_measure` e riceve `p_container_detected`, `p_sonar_timeout` oppure `p_sonar_failure`; invia la Request `recalibrate_sonar` e riceve `p_sonar_recalibrated`. Il `led_handler` invia i dispatch `blink_led` e `stop_blink`, senza risposta.

Il `cargoservice` e la `hold` mantengono il ruolo dello Sprint1, il primo con la gestione aggiuntiva di `sonar_failure`, dello stato _Out of service_ e della ricalibrazione. `io_port` è il proxy della web-gui, mentre `sonar_handler` e `led_handler` sono gli adattatori dei dispositivi. Il modello completo è in [sprint2.qak](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak).

## Piano di Test

Il piano è definito sul modello dell'analisi. I casi 5–10 richiedono il Pico W, mentre il caso 12 permette di verificare la logica degli handler senza hardware.

| #   | Stimolo                                                                | Risultato atteso                                                                | Req.   |
| --- | ---------------------------------------------------------------------- | ------------------------------------------------------------------------------- | ------ |
| 1   | Pulsante della web-gui, sistema a riposo                               | La web-gui mostra `Accepted` e lo slot                                          | R1, R4 |
| 2   | Pulsante con hold piena                                                | La web-gui mostra `Rejected`                                                    | R3     |
| 3   | Pulsante con IOPort occupata                                           | La web-gui mostra `Retry later`                                                 | R2     |
| 4   | Due web-gui collegate, pressione in una                                | Entrambe mostrano lo stesso esito                                               | R1     |
| 5   | `D < DFREE/2` per ~3 s dopo l'accettazione                             | `container_detected`: il robot inizia il trasporto                              | R6     |
| 6   | Nessun container entro 30 s                                            | `sonar_timeout`: torna _disengaged_, slot `FREE`, led spento                    | R6     |
| 7   | `D > DFREE` per almeno 3 s                                             | `sonar_failure`: nuove richieste ricevono `retrylater`; evento `out_of_service` | R2, R9 |
| 8   | `D > DFREE` per meno di 3 s                                            | Nessun cambio di stato                                                          | R9     |
| 9   | `D` rientra nel campo dopo _Out of service_                            | `sonar_recalibrated`: il servizio riparte                                       | R9     |
| 10  | Stato _engaged_                                                        | Il led lampeggia; si spegne al ritorno in _disengaged_                          | R5     |
| 11  | Avvio di Context e web server in ordine diverso; chiusura di `/ioport` | Il collegamento si stabilisce o si ripristina                                   | R1     |
| 12  | Sonar simulato: server TCP che risponde con i messaggi `p_*`           | Ciascuna reply è tradotta nell'esito Qak corrispondente                         | R6, R9 |

## Project

Il Project specializza il modello in `sprint2.qak` per gli attori, in `WebServer.java` e nelle risorse `webgui/` per la web-gui. Il codice in `src/it/unibo` è generato dalla software factory Qak.

### Modifiche al cargoservice

Il ciclo di carico è invariato; cambiano solo l'attesa del container e lo stato _Out of service_. In `request_sonar` la Request `detect_container` è inviata a `sonar_handler`; in `wait_sonar` alle reply `container_detected` e `sonar_timeout` si aggiunge `sonar_failure`, che porta nel nuovo stato `handle_sonar_failure`, dove si imposta `System_out_of_service`, si invia `recalibrate_sonar` e si torna a `disengaged`. In `disengaged`, se il sistema è fuori servizio, si emette `out_of_service` e si attende o una `request_to_load` o la reply `sonar_recalibrated`, che porta nel nuovo stato `sonar_reset`, dove il flag viene azzerato. La guardia `Io_port_occupied || System_out_of_service` di `start_engage`, già presente nello Sprint1, diventa così raggiungibile anche nel secondo termine.

### Handler

Il **`sonar_handler`**, alla `detect_container`, invia `start_measure` al Pico W e traduce la reply: `p_container_detected` in `container_detected`, `p_sonar_timeout` in `sonar_timeout`, `p_sonar_failure` in `sonar_failure`. Alla `recalibrate_sonar` inoltra la Request e, alla reply `p_sonar_recalibrated`, risponde `sonar_recalibrated`. L'attesa della reply è sincrona: durante la misura l'attore non elabora altri messaggi, ed è accettabile perché il `cargoservice` in quel momento attende soltanto quell'esito. Il codice è [qui](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak#L456-L512).

Il **`led_handler`** ha due stati: in `off`, iniziale, invia `stop_blink`, in `on` invia `blink_led`; `start_blinking` porta in `on` e `stop_blinking` in `off`. Il codice è [qui](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak#L514-L542).

L'attore **`io_port`** mantiene il comportamento dello Sprint1 e aggiunge lo stato `link_webgui`, che apre il client WebSocket verso `localhost:8010/ioport`; dopo ogni reply inoltra `accepted(slot)`, `rejected` o `retrylater`. I log conservano il prefisso `IOPORT_MOCK` ereditato dallo Sprint1. Il codice è [qui](https://github.com/PietroMiloTasinato/Project_ISS/blob/main/project_Cargoservice/cargoservice_sprint2/src/sprint2.qak#L353-L454).

### Web-gui e web server

La web-gui (`webgui.html` e `websocket.js`) contiene il pulsante _Request to load_, che invia `request_to_load` sulla WebSocket `/webgui`, e due campi, `Request status` e `Slot assigned`, che si aggiornano a ogni messaggio JSON ricevuto.

Il web server (`WebServer.java`, Javalin, porta `8010`) serve `webgui.html` e `websocket.js` alla richiesta `GET /`. Sull'endpoint WebSocket `/webgui` registra le sessioni dei browser e, alla ricezione di `request_to_load`, invia a `io_port` il dispatch `press_button(0)`. Sull'endpoint `/ioport` riceve gli esiti da `io_port`, li traduce in JSON e li invia a tutte le sessioni registrate. Un thread dedicato tenta la connessione TCP a `localhost:8000` ogni 2 secondi e, a connessione riuscita, invia `link_webgui`; alla chiusura di `/ioport` la ricerca ricomincia. Il flusso completo è il seguente.

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser (web-gui)
    participant W as Web server
    participant IO as io_port
    participant CS as cargoservice

    W->>IO: link_webgui(0) (TCP)
    IO-->>W: apre il WebSocket /ioport
    B->>W: "request_to_load" (WebSocket /webgui)
    W->>IO: press_button(0) (TCP)
    IO->>CS: request_to_load(0)
    CS-->>IO: engaged(slotN) | rejected(0) | retrylater(0)
    IO->>W: accepted(slotN) | rejected | retrylater
    W->>B: {"state": ..., "slot": ...} a tutte le sessioni
```

### Programma del Pico W

**TODO**: inserire il codice MicroPython del Pico W (servizio del sonar sulla porta `8012`, servizio del led sulla porta `8014`), il valore di `DFREE`, le soglie temporali (3 s, 30 s) e il cablaggio del sonar HC-SR04.

## Testing

`Sprint1Test.java` resta valido per hold e ciclo di carico. I test che attraversano il ciclo completo richiedono ora il Pico W, perché l'attesa del container passa dal `sonar_handler`, mentre `test_sonarMock` non è più applicabile perché `sonar_mock` è stato sostituito da `sonar_handler`.

I casi del piano sono verificati con prove di sistema. Per la web-gui si avviano Context e web server, si aprono uno o due browser e si osservano i campi della pagina. Per sonar e led, con il Pico W collegato, si pongono ostacoli davanti al sonar per le durate indicate e si osservano le console (`SONAR_HANDLER | Container detected`, `timeout`, `failure`, `Sonar operational`, `CARGOSERVICE | Retry later: service unavailable`) e il led.

Esiti: **TODO** da compilare dopo le prove, caso per caso (1–11); il caso 12 non è ancora automatizzato.

## Deployment

Il sistema gira su tre nodi. L'ambiente del robot, fornito dal committente, si avvia con `robotsmart26.yaml` (Docker) e comprende broker MQTT, `wenv` (porta 8090), la GUI (8085) e `robotsmart26` (8020, Context `ctx_smartrobot`). Il PC ospita il Context `ctx_cargoservice` (8000) e il web server (8010). Il Pico W esegue il programma MicroPython con due servizi TCP, sonar (8012) e led (8014), preparato secondo il capitolo _PicoW_ del Protobook (firmware MicroPython, caricamento con Thonny); **TODO**: procedura e file del programma. Pico W e PC devono stare nella stessa rete, e l'indirizzo del Pico W, scritto negli handler, va adattato.

Dalla cartella `project_Cargoservice/cargoservice_sprint2`:

```bash
docker compose -f robotsmart26.yaml up      # ambiente del robot
./gradlew cargoservice                      # Context cargoservice (Windows: gradlew.bat cargoservice)
./gradlew webgui                            # web server; poi aprire http://localhost:8010
```

L'ordine di avvio di Context e web server è indifferente, mentre `ctx_picow` non va avviato. I file `sprint2.pl` e `sysRules.pl` sono generati dalla software factory e vanno rigenerati dopo ogni modifica a `sprint2.qak`.

## Piano di lavoro

Lo sprint è stato condotto analizzando prima i requisiti del sottoinsieme (R1–R9, assunzioni Q8–Q13) e il problema dell'integrazione dei dispositivi: gli handler per il Pico W, la collocazione della logica temporale sul dispositivo, la revisione del contratto, lo stato _Out of service_ e l'architettura web-gui, web server e `io_port`. Il risultato è stato formalizzato nel modello `sprint2.qak` e, prima del codice, è stato definito il Piano di Test. Il Project ha poi realizzato `sonar_handler`, `led_handler`, l'estensione del `cargoservice`, il web server, la web-gui e il programma del Pico W, seguito dalla verifica dei casi del piano. Il display completo (R8), con lo stato della hold e i messaggi `Service working` e `Out of service`, è rinviato alla versione successiva.

## Team di lavoro

**Francesco Cenerini, Niccolò Leoncini, Pietro Milo Tasinato**.
Tutti e tre i componenti del team hanno partecipato attivamente a tutte le fasi di sviluppo e di stesura dello sprint.
