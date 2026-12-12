#!/bin/bash
# Build app/assets/idx.bin from the datasets in data/ — no network, no downloads.
#
#   bash build/make-index.sh
#
# Everything the index needs is committed under data/ as gzip: the HPO ontology,
# the HPO Arabic translation, the HPO disease annotations, and two Wikidata
# queries. The build date is pinned in data/BUILD_DATE so the same commit
# produces the same bytes.
set -eu
ROOT="${DYD_ROOT:-$(cd "$(dirname "$0")/.." && pwd)}"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

for f in hp.obo hp-ar.babelon.tsv phenotype.hpoa wd.json wd_key.json wd_omim.json wd_orph.json; do
    gunzip -c "$ROOT/data/$f.gz" > "$TMP/$f"
done

export DYD_DATA="$TMP/"
export DYD_WD="$TMP/wd.json"
export DYD_WDKEY="$TMP/wd_key.json"
export DYD_WD_OMIM="$TMP/wd_omim.json"
export DYD_WD_ORPH="$TMP/wd_orph.json"
export DYD_DB="$TMP/disease.db"
export DYD_DBGZ="$TMP/disease.db.gz"
export DYD_CAT="$TMP/common_catalogue.json"
export DYD_IDX="${DYD_IDX:-$ROOT/app/assets/idx.bin}"
export DYD_BUILD_DATE="${DYD_BUILD_DATE:-$(cat "$ROOT/data/BUILD_DATE")}"

python3 "$ROOT/build/mkdb.py"
python3 "$ROOT/build/ar_diseases.py" "$DYD_DB"
python3 "$ROOT/build/patch_common.py"
# مرة تانية بعد patch_common: هو بيضيف الحالات الشائعة، والمرة دي بتدّيها أسماءها العربية
python3 "$ROOT/build/ar_diseases.py" "$DYD_DB"
python3 "$ROOT/build/mkidx.py"
