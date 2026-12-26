# PitLane

[![Android CI](https://github.com/marco-calbucci/PitLane/actions/workflows/android.yml/badge.svg)](https://github.com/marco-calbucci/PitLane/actions/workflows/android.yml)

App Android per tenere sotto controllo la propria moto: chilometri e ore, manutenzioni, lavori in officina e giri registrati con il GPS. Funziona senza account e senza server.

> **Versione 0.2.0, in sviluppo.** Disinstallando l'app o cancellandone i dati si perde tutto: esporta prima un backup dalle Impostazioni.

## Cosa fa

- **Più moto**, ognuna con i propri contatori di chilometri e (se servono) ore.
- **Manutenzioni** con scadenze a data, chilometri e ore, ripetizione periodica, chiusura e storico.
- **Lavori** organizzati in cartelle, con stato, checklist, smontaggio a passi, foto e video, ricerca e archivio.
- **Giri** registrati con il GPS: statistiche, mappa, cartelle, percorsi preferiti e proposta di aggiornamento dei chilometri.
- **Backup** manuale in un file ZIP, con allegati: esportazione e importazione per sostituzione.
- Tema chiaro e scuro.

L'interfaccia è in italiano.

## Privacy

I dati restano sul telefono. La connessione a internet serve solo a scaricare le tessere della mappa da OpenStreetMap, che quindi riceve le richieste relative alla zona visualizzata. La posizione si usa durante la registrazione di un giro. Il database e gli allegati sono esclusi dal backup automatico di Android.

## Installare l'app

Serve un telefono con Android 8.0 o superiore. La 0.2.0 è pensata come anteprima (pre-release) per chi vuole provarla.

1. Apri la pagina [Releases](https://github.com/marco-calbucci/PitLane/releases) dal telefono.
2. Scarica il file `.apk`.
3. Apri il file scaricato.
4. Se Android lo chiede, consenti l'installazione da quella fonte.
5. Apri PitLane e inserisci il nome della tua prima moto.

### Permessi

| Permesso | A cosa serve |
| --- | --- |
| Posizione | Registrare i giri. L'app non chiede la posizione in background. |
| Notifiche | Mostrare la notifica mentre un giro è in registrazione. |
| Internet | Scaricare la mappa. |

Per le foto l'app usa la fotocamera di sistema e non chiede il permesso fotocamera.

## Compilare l'app

Servono Android Studio (o l'SDK di Android) e Android 8.0 (API 26) o superiore sul dispositivo.

```bash
git clone https://github.com/marco-calbucci/PitLane.git
cd PitLane
./gradlew :app:assembleDebug
```

Su Windows usa `.\gradlew`. Aprendo la cartella in Android Studio, il percorso dell'SDK viene configurato da solo. Da terminale va indicato con la variabile `ANDROID_HOME` o con `sdk.dir` in `local.properties`.

L'APK di debug si trova in `app/build/outputs/apk/debug/`.

Per eseguire i test:

```bash
./gradlew :domain:test :data:test :app:testDebugUnitTest
```

## Struttura

| Modulo | Contenuto |
| --- | --- |
| `:domain` | Modelli, regole e casi d'uso in Kotlin, senza dipendenze da Android |
| `:data` | Database SQLite con SQLDelight, file e allegati |
| `:app` | Interfaccia in Jetpack Compose, servizio GPS e mappa (MapLibre) |

## Prossimi passi

Sono idee **da valutare**, non funzioni promesse.

**Dati**

- Fusione di un backup con i dati presenti.
- Promemoria periodico per il backup.

**Fogli per ricambi e acquisti**

- Fogli collegati a più lavori e manutenzioni.
- Prezzo unitario o totale, campi personalizzati, semplici formule e totali.
- Ricerca nei fogli.

**Giri**

- Pausa durante il giro, con il tempo in movimento separato.
- Confronto tra giri dello stesso percorso preferito, miglior tempo e andamento.
- Percorso di riferimento disegnato a mano.
- Esportazione GPX.
- Avvio e stop dalla notifica o dal pannello rapido.
- Riconoscimento automatico del preferito da partenza e arrivo.
- Fattore di calibrazione dei chilometri per moto.
- Promemoria se ci si dimentica di fermare il giro.

**Manutenzioni e lavori**

- Stato "non dichiarato" per i lavori appena abbozzati.
- In Home, da quanti giorni una manutenzione è scaduta.
- Duplicare un lavoro come modello.
- Riordino manuale delle cartelle.
- Costo del lavoro.
- Colore della moto.

**Allegati**

- Rotazione automatica delle foto in base ai dati di scatto.
- Apertura dei video con un'app di sistema.
- Barra di avanzamento per la compressione dei video.

**Altro**

- Esportazione PDF.
- Interfaccia in inglese.

## Contribuire

Vedi [CONTRIBUTING.md](CONTRIBUTING.md). Le modifiche sono elencate nel [CHANGELOG](CHANGELOG.md).

## Licenza

[MIT](LICENSE). Le librerie usate sono elencate in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md). I dati delle mappe sono © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright).
