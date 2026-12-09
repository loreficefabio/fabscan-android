# FabScan

[English version](README.en.md)

**Scarica l'APK:** [ultima versione](https://github.com/loreficefabio/fabscan/releases/latest) (Android 10 o successivo; va consentita l'installazione da fonti sconosciute).

App Android open source per scansionare documenti e lavorare sui PDF, tutto offline sul telefono
(nessun permesso internet: lo controlla `android\verifica.ps1`).
Licenza MIT (vedi `LICENSE`); librerie di terzi in `NOTICE.md`. Interfaccia in italiano.
Nata come app personale, è pubblicata così com'è, senza garanzie: nessun supporto garantito.

## Funzioni (versione 1.1.0)
- **Scansione** (ML Kit) con filtri Originale / Grigi / Bianco e nero / Colori, cursori Luminosità, Contrasto e
  "Più scuro" (bianco e nero).
- **Un solo pulsante "Scansiona"** nell'archivio: toccandolo si apre verso l'alto un piccolo menu con
  *Pagine normali*, *Documento d'identità*, *Passaporto* e *Scansione rapida e condividi* (dallo scatto al menu di
  condivisione senza passi intermedi). Un tocco fuori o il tasto indietro chiudono il menu. Le stesse funzioni
  sono anche in Strumenti.
- **Documento d'identità**: fronte e retro (carta d'identità, tessera sanitaria, patente, altra tessera) scansionati
  uno alla volta e messi su un solo foglio A4, a dimensione reale o ingrandita. Resta a colori.
- **Passaporto**: si scansiona solo la pagina con foto e dati (125 × 88 mm); finisce su un foglio A4, a dimensione
  reale o ingrandita.
- **Archivio** (scansioni e PDF), importazione PDF anche da "Condividi" (i PDF con password si sbloccano scrivendola),
  **cestino** a 30 giorni con "Annulla" subito dopo l'eliminazione.
- **Copia di sicurezza** dell'archivio in un file .zip (documenti, cestino e firme) e ripristino che non sovrascrive.
  Un promemoria nell'archivio compare dopo 30 giorni dall'ultima copia (7 se non è mai stata fatta).
- Strumenti PDF: Immagini in PDF, Unisci, Dividi, **Comprimi** (per livello oppure **a una dimensione massima**:
  prova da sola i livelli e sceglie il più fedele sotto il limite), Ruota, Organizza, Ritaglia, OCR, Modifica,
  Firma (firme salvate), PDF in JPG, PDF in Markdown, **Proteggi con password** (AES 256; la copia si salva o si
  condivide, non entra nell'archivio).
- "Archivio e impostazioni" (icona ingranaggio): copia/ripristino, spazio occupato e documenti più pesanti, cestino,
  versione e data di compilazione.
- Salva in una cartella a scelta o condividi con qualsiasi app. Interfaccia adattata a orizzontale e tablet
  (colonne automatiche, larghezza massima 900 dp).

### Cose da sapere
- **Oscura** (ex "Riquadro bianco") toglie davvero il testo coperto: le pagine oscurate diventano un'immagine a
  200 dpi (il testo su quelle pagine non è più selezionabile); le altre pagine non cambiano.
- **OCR** aggiunge solo il testo invisibile alle pagine fatte di immagini: le pagine restano quelle originali
  (stessa qualità e peso); le pagine che hanno già testo non vengono toccate. Riconosce solo l'alfabeto latino.
- Il **bianco e nero** va nel PDF come immagine a 1 bit a 250 dpi (poche decine di KB a pagina, testo nitido).
  Il filtro lavora a strisce di righe: la memoria usata non cresce con l'altezza della pagina.
- L'elenco dell'archivio rilegge un documento solo se il suo file è cambiato.
- Il numero di versione interno (`versionCode`) è data e ora della compilazione (aammggoo): cresce da solo, ogni
  APK si può installare sopra il precedente. Il nome (`versionName`) si cambia a mano in `app/build.gradle.kts`.

## Compilare e installare (Windows, PowerShell)
- Controllo completo (test, compilazione, nessun permesso internet): `android\verifica.ps1`.
- Debug e test: `android\build.ps1 testDebugUnitTest assembleDebug` (copia in `C:\Build\FabScan`, fuori da Drive).
  La versione debug si chiama "FabScan (test)" (`it.lorefice.fabscan.debug`) e non tocca l'app installata.
- Test sul telefono: `build.ps1 connectedDebugAndroidTest` (con `ANDROID_SERIAL=<dispositivo>` se i telefoni sono
  più d'uno). I test di logica sui PDF e sulle immagini non richiedono lo schermo; quelli dell'interfaccia
  (`ui/UiScreensTest`) richiedono il telefono sbloccato e salvano le foto delle schermate in
  `Android/data/it.lorefice.fabscan.debug/files/ux/`. Per escludere l'interfaccia:
  `-Pandroid.testInstrumentationRunnerArguments.notClass=it.lorefice.fabscan.ui.UiScreensTest`.
- Versione firmata (APK installabile): serve una **tua** chiave di firma, da creare una volta sola e da non
  condividere mai:
  `keytool -genkeypair -keystore fabscan.p12 -storetype PKCS12 -alias fabscan -keyalg RSA -keysize 4096 -validity 9125`
  Poi crea `android\keystore.properties` con `storeFile=C:/percorso/fabscan.p12`, `storePassword=...`,
  `keyAlias=fabscan`, `keyPassword=...` (il file è escluso da Git) ed esegui `android\release.ps1`.
  Installazione: `adb install -r C:\Build\FabScan\app\build\outputs\apk\release\app-release.apk`.
  Conserva la chiave: se la perdi non potrai più aggiornare l'app già installata.
- Requisiti: Windows con PowerShell, Android Studio (per il suo JDK) e Android SDK 35. Per compilare altrove
  (Linux/macOS) basta usare `./gradlew testDebugUnitTest assembleDebug` nella cartella `android`.

## Sviluppo
Scritta con l'aiuto di assistenti di programmazione basati su IA (Claude e Qwen Code) e verificata con test
automatici sul computer e su un telefono reale. Chi vuole può farne una copia (fork) e modificarla liberamente; le segnalazioni su GitHub (Issues) sono disattivate.
