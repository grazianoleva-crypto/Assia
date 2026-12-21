# Assia - Trova telefono Android

Repository pronto per GitHub Actions: app Android **Java + C (JNI/NDK)**, costruita con Gradle e CMake.

## Funzioni
- **Parola chiave** modificabile dal testo e tramite pulsante di registrazione vocale.
- **Avvia/ferma ascolto** con il riconoscitore vocale installato sul telefono.
- **Nascondi** mette l'app in background mantenendo un servizio in primo piano e una notifica permanente: dalla sua icona o dalla notifica la riapri.
- **Prova allarme**, **ferma allarme**, riproduzione ciclica con tentativo di volume allarme massimo e ripristino del volume precedente.
- Icona originale dell'utente convertita in icone launcher Android.
- `keyword.c` fornisce il confronto della frase in C via JNI. L'acquisizione e trascrizione vocale sono native Android.

## Compilazione GitHub
1. Crea un repository vuoto su GitHub (ad es. `assia-android`).
2. Estrai lo ZIP e carica **il contenuto della cartella `assia-android`**, includendo la sottocartella nascosta `.github`.
3. Nel repository apri **Actions > Compila Assia APK > Run workflow** oppure esegui il push su `main`.
4. Apri la procedura completata e scarica **Assia-APK-debug** dalla sezione **Artifacts**.
5. Estrai `app-debug.apk` e installalo sul tuo Android per i test.

Non e' incluso un APK gia' compilato. Il workflow richiede la rete di GitHub Actions e Google Maven.

## Limiti importanti
- Il riconoscimento dipende dal servizio vocale Android installato: non e' garantito offline o su emulatori privi di motore vocale.
- Lo SpeechRecognizer non e' progettato come *hotword engine* sempre acceso: Android puo' interromperlo anche con la notifica persistente, e la batteria puo' subire un consumo significativo.
- L'ascolto attivo **non e' invisibile**: Android segnala microfono e servizio in primo piano.
- Modalita' silenziosa e Non disturbare possono limitare l'audio: il sistema mantiene il controllo finale.
- Il pulsante **Nascondi** va premuto dopo avere autorizzato il microfono e avviato il servizio dalla finestra visibile.
- Questa e' una **build debug**, non una release per Play Store.

## Struttura
- `.github/workflows/build-apk.yml` - build automatico e artifact
- `android/app/src/main/java/com/example/assia/MainActivity.java` - interfaccia e preferenze
- `android/app/src/main/java/com/example/assia/ListenService.java` - ascolto visibile in background e allarme
- `android/app/src/main/java/com/example/assia/KeywordEngine.java` - ponte JNI
- `android/app/src/main/cpp/keyword.c` - confronta parola chiave in C
- `android/app/src/main/res/mipmap-*/` - icona allegata
- `android/app/src/main/res/raw/alarm.wav` - allarme

## Tecnologie
Il PDF proponeva SDL2, SDL2_mixer e SDL2_ttf ma le risposte contenevano funzioni vocali segnaposto e configurazioni Android incomplete. Questa revisione usa un'interfaccia Android nativa per collegare *davvero* il microfono al servizio, mantenendo codice C e la compilazione NDK richiesta. Non richiede SDK o librerie SDL2 da scaricare nel workflow.
