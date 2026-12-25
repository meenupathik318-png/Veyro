"""Copies the word tables and test sentences from the PC version, so phone and PC can't drift apart.
    python tools/export_shared.py ../JARVIS"""
import json, sys
from pathlib import Path
pc = Path(sys.argv[1]).resolve(); sys.path.insert(0, str(pc))
from ai import hinglish as h, repair as r
from ai.intent_parser import COMMAND_VERBS
from computer.app_index import ALIASES, BUILTINS
from integrations.browser import KNOWN_SITES
from tests.eval import dev, holdout
here = Path(__file__).resolve().parent.parent / "core"

def j(s): return json.dumps(s, ensure_ascii=True)
def table(name, d): 
    rows = [f"{k}={v}" for k, v in d.items()]
    return f"    static final String[] {name} = {{\n" + "".join(f"        {j(x)},\n" for x in rows) + "    };\n"
names = sorted(set(ALIASES) | set(BUILTINS) | set(r.APP_WORDS))
out = ["package in.veyro.core;\n\n/** Generated from the PC version by tools/export_shared.py. Don't edit. */\nfinal class Tables {\n    private Tables() {}\n",
       table("WORDS", h.WORDS), table("NUMBERS", h.NUMBERS), table("FRACTIONS", h.FRACTIONS), table("HEADS", r.HEAD), table("SITES", KNOWN_SITES)]
for name, items in (("STRONG", h.STRONG), ("WEAK", h.WEAK), ("ENGLISH_HEADS", h.ENGLISH_HEADS), ("VERBS", COMMAND_VERBS), ("APPS", names)):
    out.append(f"    static final String {name} = {j('|'.join(sorted(items)))};\n")
out.append("}\n")
(here / "src/in/veyro/core/Tables.java").write_text("".join(out))
cases = lambda c: [[t, turns, [[tool, args] for tool, args in want]] for t, turns, want in c]
(here / "test/assets/cases.json").write_text(json.dumps({"dev": cases(dev.CASES), "holdout": cases(holdout.CASES)}, ensure_ascii=True))
print("words", len(h.WORDS), "cases", len(dev.CASES) + len(holdout.CASES))
