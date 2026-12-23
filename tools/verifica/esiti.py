"""Riassume i test dell'ultima esecuzione e mostra solo quelli falliti (utile nella prova di controllo).

Dalla cartella del progetto:
    python tools/verifica/esiti.py                          tutte le classi
    python tools/verifica/esiti.py RepeatTest LabelsTest    solo queste
Esce con 1 se qualcosa è fallito o se una classe chiesta non ha risultati.
"""
import glob
import os
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RESULTS = os.path.join(ROOT, "app", "build", "test-results", "testDebugUnitTest")

sys.stdout.reconfigure(encoding="utf-8")
total = failed = missing = 0
for name in sys.argv[1:] or ["*"]:
    files = glob.glob(os.path.join(RESULTS, f"TEST-*.{name}.xml"))
    if not files:
        print(f"{name}: NESSUN RISULTATO")
        missing += 1
    for path in files:
        suite = ET.parse(path).getroot()
        total += int(suite.get("tests"))
        for case in suite.iter("testcase"):
            problem = next((p for p in (case.find("failure"), case.find("error")) if p is not None), None)
            if problem is not None:
                failed += 1
                message = (problem.get("message") or "")[:160].replace("\n", " ")
                print(f"  - {case.get('classname').rsplit('.', 1)[-1]} | {case.get('name')} | {message}")
print(f"test {total}, falliti {failed}")
sys.exit(1 if failed or missing else 0)
