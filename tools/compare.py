"""Runs the same sentences through the PC version and the phone version and lists every difference.
    python tools/compare.py ../JARVIS /path/to/classes"""
import ast, json, random, re, subprocess, sys, collections
from pathlib import Path
pc = Path(sys.argv[1]).resolve(); sys.path.insert(0, str(pc))
from ai.understand import Understander
from tests.eval import dev, holdout
PHONE = {"on_pc", "torch", "call", "send_text", "set_alarm", "set_brightness", "change_brightness", "do_not_disturb", "read_notifications", "open_panel", "phone_key", "play_on", "watch_shorts", "set_timer", "click_on", "scroll", "describe_screen"}
sents = set()
for f in (pc / "tests").glob("**/*.py"):
    for n in ast.walk(ast.parse(f.read_text(encoding="utf-8"))):
        if isinstance(n, ast.Constant) and isinstance(n.value, str) and 2 < len(n.value) < 160 and "\n" not in n.value and re.search(r"[a-z\u0900-\u097f]{3}", n.value) and "://" not in n.value:
            sents.add(n.value)
cases = [[s] for s in sorted(sents)]
cases += [t for _, t, _ in dev.CASES + holdout.CASES]
rnd = random.Random(7); base = [t[-1] for _, t, _ in dev.CASES + holdout.CASES]
things = ["chrome", "whatsapp", "youtube", "gwalior weather", "the lights", "maths", "physics and chemistry", "arijit singh", "my downloads", "notepad", "3 tabs", "instagram", "zomatto", "it", "that one"]
heads = ["open", "close", "search", "play", "block", "unblock", "add task", "remember that", "remind me in 10 minutes to", "start a 40 minute focus on", "switch to", "find", "schedule focus at 7 pm for", "tick", "type", "what is my",
         "every monday at 6:30 am focus for", "pomodoro 50 10 with tasks", "summarize", "when i say", "click", "forget"]
cases += [[f"{h} {t}"] for h in heads for t in things]
follow = ["again", "close it", "undo", "no chrome", "what about mumbai", "make it 50", "more", "too much", "nahi youtube", "not chrome, brave", "i meant thunder", "search it on youtube", "maximize it", "block it", "aur"]
cases += [[b, f] for b in base for f in follow]
for _ in range(1500):                                               # misspellings and joined commands
    s = rnd.choice(base); i = rnd.randrange(max(1, len(s) - 1))
    cases.append([rnd.choice([s[:i] + s[i + 1:], s[:i] + s[i] + s[i:], s + " and " + rnd.choice(base), s + " " + rnd.choice(["please", "now", "yaar", "for me"])])])
out = subprocess.run(["java", "-cp", sys.argv[2], "Dump"], input="\n".join(json.dumps(c) for c in cases), capture_output=True, text=True)
got = [json.loads(l) for l in out.stdout.splitlines()]
assert len(got) == len(cases), out.stderr[-2000:]
diff, phone = [], 0
def norm(acts):
    return [[t, {k: (round(v, 2) if isinstance(v, float) else v) for k, v in a.items() if k != "seconds" or v % 60 == 0}] for t, a in acts if t != "reply"]
for c, g in zip(cases, got):
    if any(t in PHONE for t, _ in g): phone += 1; continue
    u = Understander(store=None); w = []
    for t in c: w = u.intents(t)
    a, b = norm([[i.tool, i.args] for i in w]), norm(g)
    if json.loads(json.dumps(a)) != b: diff.append((c, a, b))
print(len(cases), "sentences,", phone, "phone-only,", len(diff), "differ")
for d in diff[:int(sys.argv[3]) if len(sys.argv) > 3 else 25]: print("  ", d)
