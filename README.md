# اكتشف مرضك — Discover Your Disease

Android app (Arabic, RTL, fully offline): pick the symptoms you have and the app lists the
scientifically documented diseases that include them, each with its official source link.

- **No diagnosis.** The app is information only; it says so on the first screen, in the results screen
  and in the store description. No drug doses, no treatment advice.
- **Red flags first.** Chest pain, severe breathlessness, stroke signs, bleeding and other emergency
  symptoms raise an "call an ambulance (123)" card before any result.
- **Every disease has a source link**: Orphanet (ORPHA) or OMIM, plus a MedlinePlus search link.
- **Offline**: the whole index ships inside the APK. The app has no INTERNET permission.

## Data (built into `app/assets/disease.db.gz`)

| Source | What we use | Licence |
| --- | --- | --- |
| Human Phenotype Ontology | `phenotype.hpoa` 2026-09-02 (267,580 disease-phenotype links, 12,867 diseases), `hp.obo` 2026-09-01 | HPO project licence: cite the HPO Consortium, show the file version/date, do not alter the content or its logical relations — https://hpo.jax.org/app/license |
| HPO Arabic translation (`hpo-translations`) | official Arabic labels for 11,493 of 11,560 symptoms | same HPO licence |
| Orphanet / Orphadata | rare-disease source links, attribution | CC BY 4.0 — https://www.orphadata.com/ |
| MedlinePlus (NLM) | search links only, no copied text | U.S. Government work, "Source: National Library of Medicine" |
| Wikidata | Arabic disease display names only | CC0 |

Common Arabic labels for the symptoms people actually pick are reviewed by hand (`build/ar_over.py`);
the rest are the official HPO Arabic translation shown next to the English HPO term.

## Build (no Gradle)

`ci/build_ci.sh` builds with the Android command line tools only:
`aapt2 compile/link` → `ecj` → `d8` → `zipalign` → `apksigner`.
Release signing uses a permanent key kept outside this repo; `ci/build_ci.sh` signs with a throwaway
debug key because its APK is only for the emulator test.

## Test

`.github/workflows/emulator.yml` builds the APK, boots an API 30 emulator, installs it and drives the
real UI with `ci/drive.py` (uiautomator), asserting the disclaimer, the two-symptom result flow, the
emergency card for chest pain, the disease detail dialog and the sources screen, and saving screenshots
as artifacts. Exit codes are not trusted: every check reads the screen.
