# Contribuire a PitLane

PitLane è un progetto personale: segnalazioni e proposte sono benvenute, senza tempi di risposta garantiti.

## Segnalare un problema

Apri una [issue](https://github.com/marco-calbucci/PitLane/issues) con il modello "Segnalazione". Non allegare dati personali: targhe, percorsi vicino a casa, foto riconoscibili.

## Proporre una modifica

1. Apri prima una issue per descrivere la modifica.
2. Crea un ramo da `master`.
3. Esegui i test: `./gradlew :domain:test :data:test :app:testDebugUnitTest`.
4. Apri la pull request.

## Regole del codice

- Nomi nel codice in inglese, testi per l'utente in italiano nelle risorse.
- `:domain` non dipende da Android.
- Ogni modifica allo schema del database richiede una migrazione scritta a mano e un test.
- Le nuove librerie vanno motivate nella issue.
