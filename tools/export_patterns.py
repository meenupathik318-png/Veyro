"""Copies every sentence pattern from the PC version into Patterns.java, keyed by where it lives there.
    python tools/export_patterns.py ../JARVIS"""
import ast, json, re, sys
from pathlib import Path
pc = Path(sys.argv[1]).resolve(); sys.path.insert(0, str(pc))
from ai import focus_grammar, intent_parser, repair, skills_grammar, tab_grammar, understand
here = Path(__file__).resolve().parent.parent / "core/src/in/veyro/core"
rows = {}
def java(p):
    return p.replace("(?P<", "(?<")
def add(key, p):
    assert key not in rows, key
    re.compile(p); rows[key] = java(p)
def functions(mod, prefix):
    tree = ast.parse(Path(mod.__file__).read_text(encoding="utf-8"))
    for fn in [n for n in tree.body if isinstance(n, ast.FunctionDef)]:
        env = dict(vars(mod))
        for n in ast.walk(fn):
            if isinstance(n, ast.Assign) and isinstance(n.targets[0], ast.Name):
                try: env[n.targets[0].id] = ast.literal_eval(n.value)
                except ValueError: pass
        calls = [n for n in ast.walk(fn) if isinstance(n, ast.Call) and isinstance(n.func, ast.Attribute)
                 and isinstance(n.func.value, ast.Name) and n.func.value.id == "re" and n.func.attr in ("match", "fullmatch", "search", "sub", "split", "findall")]
        calls.sort(key=lambda n: (n.lineno, n.col_offset))
        for i, c in enumerate(calls):
            try: add(f"{prefix}.{fn.name.strip('_')}.{i}", eval(compile(ast.Expression(c.args[0]), "x", "eval"), env))
            except NameError: print("skip", prefix, fn.name, i, file=sys.stderr)
def compiled(holder, prefix):
    for name, v in list(vars(holder).items()):
        if isinstance(v, re.Pattern): add(f"{prefix}.{name}", v.pattern)
functions(focus_grammar, "f"); functions(tab_grammar, "t")
for m, p in ((focus_grammar, "f"), (tab_grammar, "t"), (skills_grammar, "s"), (intent_parser, "p"), (repair, "r"), (understand, "u")): compiled(m, p)
compiled(understand.Understander, "u")
order = []
for pat, fn in intent_parser.RULES:
    order.append(fn.__name__.strip("_")); add("rule." + order[-1], pat.pattern)
j = lambda s: json.dumps(s, ensure_ascii=True)
sub = lambda s: re.sub(r"\\(\d)", r"$\1", s)
arr = lambda name, items: f"    static final String[] {name} = {{\n" + "".join(f"        {j(x)},\n" for x in items) + "    };\n"
tab = lambda name, d: arr(name, [f"{k}={v}" for k, v in d.items()])
body = arr("RULES", order) + arr("ALL", [f"{k}\t{v}" for k, v in rows.items()]) \
    + arr("LOOSE", [f"{p}\t{sub(r)}" for p, r in repair.LOOSE]) + arr("PHRASES", [f"{p}\t{r}" for p, r in repair.PHRASES if r]) \
    + tab("FOLDERS", intent_parser.FOLDERS) + tab("BROWSERS", intent_parser.BROWSERS) + tab("ENGINES", intent_parser.ENGINES)
(here / "Patterns.java").write_text("package in.veyro.core;\n\n/** Generated from the PC version by tools/export_patterns.py. Don't edit. */\nfinal class Patterns {\n    private Patterns() {}\n" + body + "}\n")
print(len(rows), "patterns,", len(order), "rules")
for k in rows:
    if k[0] in "ft": print(k, rows[k][:60].replace("\n", " "))
