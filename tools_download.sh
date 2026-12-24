#!/bin/bash
# Download the texts tools/import_bible.py reads. A file already on disk is
# kept when it is large enough to be a real download. A failed transfer is
# removed, and the script exits non-zero so the importer is not run against a
# half-fetched tree.
set -u
cd "$(dirname "$0")"
mkdir -p data/raw/stepbible data/raw/web/usfm data/raw/dict data/raw/ebible

fail=0
pids=()

dl() {
  local url="$1" dest="$2" min="${3:-1000}"
  local size=0
  if [ -f "$dest" ]; then
    size=$(wc -c < "$dest" | tr -d '[:space:]')
  fi
  if [ "$size" -ge "$min" ]; then
    echo "KEEP $dest"
    return 0
  fi
  if [ -f "$dest" ]; then
    echo "RETRY $dest (had ${size} bytes)"
    rm -f "$dest"
  fi
  mkdir -p "$(dirname "$dest")"
  if curl -fsSL --retry 3 --retry-delay 2 -m 900 -o "$dest.partial" "$url"; then
    mv "$dest.partial" "$dest"
    echo "OK $dest $(du -h "$dest" | cut -f1)"
  else
    rm -f "$dest.partial"
    echo "FAIL $url" >&2
    return 1
  fi
}

launch() {
  dl "$@" &
  pids+=("$!")
}

BASE="https://raw.githubusercontent.com/STEPBible/STEPBible-Data/master"
SM="https://raw.githubusercontent.com/scrollmapper/bible_databases/master"

launch "$BASE/Translators%20Amalgamated%20OT%2BNT/TAHOT%20Gen-Deu%20-%20Translators%20Amalgamated%20Hebrew%20OT%20-%20STEPBible.org%20CC%20BY.txt" data/raw/stepbible/TAHOT-Gen-Deu.txt 100000
launch "$BASE/Translators%20Amalgamated%20OT%2BNT/TAHOT%20Job-Sng%20-%20Translators%20Amalgamated%20Hebrew%20OT%20-%20STEPBible.org%20CC%20BY.txt" data/raw/stepbible/TAHOT-Job-Sng.txt 100000
launch "$BASE/Translators%20Amalgamated%20OT%2BNT/TAHOT%20Isa-Mal%20-%20Translators%20Amalgamated%20Hebrew%20OT%20-%20STEPBible.org%20CC%20BY.txt" data/raw/stepbible/TAHOT-Isa-Mal.txt 100000
launch "$BASE/Translators%20Amalgamated%20OT%2BNT/TAHOT%20Jos-Est%20-%20Translators%20Amalgamated%20Hebrew%20OT%20-%20STEPBible.org%20CC%20BY.txt" data/raw/stepbible/TAHOT-Jos-Est.txt 100000
launch "$BASE/Translators%20Amalgamated%20OT%2BNT/TAGNT%20Mat-Jhn%20-%20Translators%20Amalgamated%20Greek%20NT%20-%20STEPBible.org%20CC-BY.txt" data/raw/stepbible/TAGNT-Mat-Jhn.txt 100000
launch "$BASE/Translators%20Amalgamated%20OT%2BNT/TAGNT%20Act-Rev%20-%20Translators%20Amalgamated%20Greek%20NT%20-%20STEPBible.org%20CC-BY.txt" data/raw/stepbible/TAGNT-Act-Rev.txt 100000
launch "$BASE/Lexicons/TBESH%20-%20Translators%20Brief%20lexicon%20of%20Extended%20Strongs%20for%20Hebrew%20-%20STEPBible.org%20CC%20BY.txt" data/raw/stepbible/TBESH.txt 10000
launch "$BASE/Lexicons/TBESG%20-%20Translators%20Brief%20lexicon%20of%20Extended%20Strongs%20for%20Greek%20-%20STEPBible.org%20CC%20BY.txt" data/raw/stepbible/TBESG.txt 10000
launch "$BASE/Morphology%20codes/TEGMC%20-%20Translators%20Expansion%20of%20Greek%20Morphhology%20Codes%20-%20STEPBible.org%20CC%20BY.txt" data/raw/stepbible/TEGMC.txt 10000
launch "$BASE/Morphology%20codes/TEHMC%20-%20Translators%20Expansion%20of%20Hebrew%20Morphology%20Codes%20-%20STEPBible.org%20CC%20BY.txt" data/raw/stepbible/TEHMC.txt 10000
launch "https://raw.githubusercontent.com/openscriptures/strongs/master/hebrew/strongs-hebrew-dictionary.js" data/raw/strongs-hebrew.js 100000
launch "https://raw.githubusercontent.com/openscriptures/strongs/master/greek/strongs-greek-dictionary.js" data/raw/strongs-greek.js 100000
launch "https://ebible.org/Scriptures/eng-web_usfm.zip" data/raw/web/eng-web_usfm.zip 1000000
# eBible.org public-domain Greek USFM: Textus Receptus (grctr) and
# Robinson-Pierpont Byzantine Textform (grcmt). Replaces scrollmapper's
# TR.json / Byz.json, whose READMEs labelled them CC BY-NC-SA 4.0.
launch "https://ebible.org/Scriptures/grctr_usfm.zip" data/raw/ebible/grctr_usfm.zip 100000
launch "https://ebible.org/Scriptures/grcmt_usfm.zip" data/raw/ebible/grcmt_usfm.zip 100000

# Plain texts and the KJV OSIS file. import_bible.py reads these paths directly.
# The first build failed because KJV.json was never fetched, then the empty
# database it had already created made the next run refuse to start.
launch "$SM/sources/en/KJV/KJV.json" data/raw/KJV.json 1000000
launch "$SM/sources/en/KJV/KJV-osis.json" data/raw/KJV-osis.json 1000000
launch "$SM/formats/json/ASV.json" data/raw/ASV.json 1000000
launch "$SM/formats/json/BSB.json" data/raw/BSB.json 1000000
launch "$SM/formats/json/YLT.json" data/raw/YLT.json 1000000
launch "$SM/formats/json/VulgClementine.json" data/raw/VulgClementine.json 1000000
launch "$SM/formats/json/WLC.json" data/raw/WLC.json 1000000
launch "$SM/sources/extras/cross_references.txt" data/raw/cross_references.txt 1000000
launch "https://raw.githubusercontent.com/bradystephenson/bible-data/main/HitchcocksBibleNamesDictionary.csv" data/raw/Hitchcock.json 10000
launch "https://raw.githubusercontent.com/bradystephenson/bible-data/main/NavesTopicalDictionary.csv" data/raw/Naves.json 10000
launch "https://raw.githubusercontent.com/maatheusgois/bible/main/versions/ar/svd.json" data/raw/arabic.json 1000000

# neuu merged dictionary letters (Easton + Smith + Hitchcock)
for L in a b c d e f g h i j k l m n o p q r s t u v w y z; do
  launch "https://raw.githubusercontent.com/neuu-org/bible-dictionary-dataset/main/data/01_parsed/$L.json" "data/raw/dict/$L.json" 200
done

for pid in "${pids[@]}"; do
  wait "$pid" || fail=1
done

if [ "$fail" -ne 0 ]; then
  echo "DOWNLOADS FAILED. Fix the failures above and run this script again." >&2
  exit 1
fi

python3 - <<'PY'
import zipfile
from pathlib import Path
dest = Path("data/raw/web/usfm")
if any(dest.glob("*eng-web*.usfm")):
    print(f"KEEP {dest}")
else:
    dest.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile("data/raw/web/eng-web_usfm.zip") as z:
        count = 0
        for info in z.infolist():
            if not info.filename.lower().endswith(".usfm"):
                continue
            info.filename = Path(info.filename).name
            z.extract(info, dest)
            count += 1
    print(f"OK unpacked {count} WEB usfm files")
PY

echo "ALL DOWNLOADS FINISHED"
