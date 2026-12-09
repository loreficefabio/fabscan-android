# Third-party software / Software di terzi

FabScan's own code is released under the MIT License (see `LICENSE`).
It uses the following libraries, each under its own license, as published by their authors.
Il codice di FabScan è sotto licenza MIT (vedi `LICENSE`); usa queste librerie, ciascuna con la propria licenza.

| Library | Used for | License |
|---|---|---|
| AndroidX (Core, Activity, Lifecycle, Navigation) | Android base | Apache License 2.0 |
| Jetpack Compose and Material 3 | User interface | Apache License 2.0 |
| [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) (Tom Roush) | PDF operations | Apache License 2.0 |
| [Reorderable](https://github.com/Calvin-LL/Reorderable) (Calvin Liang) | Drag to reorder pages | Apache License 2.0 |
| kotlinx.serialization, kotlinx.coroutines | Data and background work | Apache License 2.0 |
| Google ML Kit Document Scanner and Text Recognition | Scanning and OCR | [ML Kit Terms of Service](https://developers.google.com/ml-kit/terms) (not open source) |

Only for tests (not part of the app): JUnit 4 (Eclipse Public License 1.0), Apache PDFBox 3 (Apache License 2.0).

Note: ML Kit is a Google component and is **not** open source; it is the only non-open-source part.
The app needs Google Play services to scan documents. / L'app richiede i servizi Google Play per la scansione.
