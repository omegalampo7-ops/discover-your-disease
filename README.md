# دليل الأعراض — Symptom Guide

`com.lampo.discoverdisease` — الاسم المعروض على الجهاز: «دليل الأعراض».

Android app (Arabic, RTL, fully offline): pick the symptoms you have and the app lists the
scientifically documented diseases that include them, each with its official source link.

- **No diagnosis.** The app is information only; it says so on the first screen, in the results screen
  and in the store description. No drug doses, no treatment advice.
- **Educational framing, stated with the results.** "مطابقة أو عدم مطابقة مش معناها إثبات أو نفي لأي مرض.
  ده مرجع تعليمي مش تشخيص." The catalogue describes documented associations between symptoms and
  diseases, not a probability that any person has a disease.
- **Neutral order.** Results are sorted alphabetically by name. No score, no percentage, no
  "most likely", no visual emphasis on any single result.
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

## Building the index (offline, from this repo)

`app/assets/idx.bin` is generated from the datasets committed under `data/` (gzip):
the HPO ontology, the HPO Arabic translation, the HPO disease annotations, and three
Wikidata queries. Nothing is downloaded at build time.

    bash build/make-index.sh

The script unpacks `data/` into a temp directory, runs `build/mkdb.py` →
`build/ar_diseases.py` → `build/patch_common.py` → `build/ar_diseases.py` → `build/mkidx.py`,
and writes `app/assets/idx.bin`. The build date is pinned in `data/BUILD_DATE`, so the
same commit produces the same index bytes.

Then `ci/build_ci.sh` turns `app/` into an APK.

## fastlane metadata

`fastlane/metadata/android/{ar,en-US}/` holds the store listing used by F-Droid-style
stores: title, short and full description, icon and phone screenshots.

## Test

`ci/drive.py` drives the real UI on any booted emulator or device through `adb` + uiautomator and saves
screenshots to `shots/`. It checks the first-run disclaimer, the two-symptom result flow, the mandated
emergency scenario (chest pain + shortness of breath, including after pressing back and re-entering),
the disease detail dialog, the no-match state and the sources screen. Exit codes are not trusted: every
check prints the text it actually read off the screen, and the screenshots are the proof.

## License

GPL-3.0-or-later. See `LICENSE` (the full text of GPL-3.0).

The app is free software: no ads, no tracking, no analytics, no third-party SDKs.
It requests no permissions at all and has no INTERNET permission, so nothing can leave
the device. The whole index ships inside the APK.

Third-party data keeps its own license, listed in the app's About screen and in the table
above: HPO (HPO project license), Orphanet (CC BY 4.0), Wikidata (CC0), MedlinePlus
(links only), U.S. government public-domain pages.
