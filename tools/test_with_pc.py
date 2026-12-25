"""Phone code and PC code tested against each other: the same focus rules, and a real encrypted connection between them.
    python tools/test_with_pc.py ../JARVIS /path/to/classes"""
import json, random, re, socket, ssl, subprocess, sys, tempfile, time, threading
from pathlib import Path
pc = Path(sys.argv[1]).resolve(); sys.path.insert(0, str(pc))
from core.phone_link import PhoneLink, SyncBook, VeyroSource
from memory.store import MemoryStore
from modes.engine import FocusEngine, Refused, POMODORO

class Phone:
    def __init__(self):
        self.dir = tempfile.mkdtemp()
        self.p = subprocess.Popen(["java", "-cp", sys.argv[2], "PhoneSim", self.dir], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=open(self.dir + "/err", "w"), text=True, encoding="utf-8")
    def __call__(self, *c):
        self.p.stdin.write(json.dumps(c) + "\n"); self.p.stdin.flush()
        line = self.p.stdout.readline()
        assert line, c and open(self.dir + "/err").read()[-1500:]
        return json.loads(line)
passed = 0
def check(name, ok, extra=""):
    global passed
    if not ok: print("FAILED:", name, extra); sys.exit(1)
    passed += 1

# ------------------------------------------------------------------ 1. the same focus rules, step for step
class T: t = 1_766_640_000.0
rnd = random.Random(5); steps = 0; refusals = 0
for game in range(60):
    phone, e = Phone(), FocusEngine(None, clock=lambda: T.t)
    phone("clock", int(T.t * 1000)); phone("open")
    for _ in range(60):
        r = rnd.random(); names = ["maths", "physics notes", "write essay", "chapter 3", "Read Hindi"]
        ops = [(("start", rnd.choice([1, 25, 50, 500, 0]), rnd.choice(["easy", "hard", None])), lambda c: e.start(c[1], strict=c[2])),
               (("pomodoro", rnd.choice([None, 25, 50]), rnd.choice([None, 5, 0]), None, rnd.choice([None, 2, 5, 13]), rnd.choice(["easy", "hard"])), lambda c: e.start(kind=POMODORO, work=c[1], short=c[2], cycles=c[4], strict=c[5])),
               (("preset", rnd.choice(["quick", "deep work", "exam", "sprint"]), None), lambda c: e.start_preset(c[1])),
               (("stop",), lambda c: e.stop()), (("pause",), lambda c: e.pause()), (("resume",), lambda c: e.resume()), (("skip",), lambda c: e.skip_break()), (("harden",), lambda c: e.harden()),
               (("mode", rnd.choice(["creative", "productivity"])), lambda c: e.set_mode(c[1])), (("task", rnd.choice(names)), lambda c: e.add_task(c[1])),
               (("done", rnd.choice(names + ["first", "last", "physcs", None])), lambda c: e.complete_task(c[1])), (("undone", rnd.choice(names)), lambda c: e.complete_task(c[1], False)),
               (("drop", rnd.choice(names + ["second"])), lambda c: e.remove_task(c[1])), (("block", rnd.choice(["https://www.Foo.com/a/", "bad site", "x.com"])), lambda c: e.block_site(c[1])),
               (("unblock", rnd.choice(["foo.com/a", "x.com"])), lambda c: e.unblock_site(c[1])), (("channel", rnd.choice(["Khan Academy", "@khanacademy", "PW"])), lambda c: e.add_channel(c[1]))]
        if r < .45:
            T.t += rnd.choice([1, 30, 299, 300, 1500, 1501, 4000, 30000]); phone("clock", int(T.t * 1000)); c = ("tick",); f = lambda c: e.tick()
        else: c, f = rnd.choice(ops)
        try: f(c); want = None
        except Refused as x: want = str(x); refusals += 1
        got = phone(*c); got = got.get("refused") if isinstance(got, dict) else None
        check("same answer", got == want, (c, want, got))
        s = e.status(); a = s.active
        py = [s.mode, a, s.kind if a else "", s.strict if a else "", s.phase, s.cycle, s.cycles, s.left, s.session_left, s.paused, s.blocking, s.current_task, [[t["text"], t["done"]] for t in s.tasks]]
        check("same state", phone("status") == py, (c, py, phone("status"))); steps += 1
    phone.p.kill()
print(f"focus rules: {steps} random steps, {refusals} refusals, identical on both")

# ------------------------------------------------------------------ 2. a real connection
folder = Path(tempfile.mkdtemp()); store = MemoryStore(folder / "memory.db"); engine = FocusEngine(folder / "focus.json")
store.remember("my physics exam is on 14 January"); store.teach("study time", "start a 50 minute focus timer"); store.save_routine("morning", "open brave then search weather")
store.add_reminder("drink water", time.time() + 3600); engine.unblock_site("netflix.com"); engine.set_prefs(goal_min=180)
for i in range(80): store.put_history(time.time() - 1000 + i, f"old {i}", "x", True, "ok")
ran = []
book = SyncBook(folder / "sync.json", VeyroSource(store, engine))
link = PhoneLink(folder, book, engine, run_command=lambda t: ran.append(t) or f"PC did: {t}", port=0)
link.start()
phone = Phone(); phone("open")
phone("remember", "locker is number 12"); phone("block", "pinterest.com"); phone("log", "torch jalao", "Torch on.")
check("no pairing open", "waiting" in phone("pair", f"veyro://pair?h=127.0.0.1&p={link.port}&c=AAAABBBBCCCC&f={link.fingerprint}")["refused"])
p = link.begin_pairing()
check("code shape", re.fullmatch(r"[A-Z2-7]{4}(-[A-Z2-7]{4}){2}", p["code"]))
wrong = p["link"].replace(p["host"], "127.0.0.1").replace("&c=" + p["code"].replace("-", ""), "&c=AAAABBBBCCCC")
check("wrong code refused", "refused" in phone("pair", wrong))
check("other certificate refused", "io" in phone("pair", p["link"].replace(p["host"], "127.0.0.1").replace(link.fingerprint, "0" * 64)))
good = phone("pair", p["link"].replace(p["host"], "127.0.0.1"))
check("paired", isinstance(good, list), good)
check("a code works once", "refused" in phone("pair", p["link"].replace(p["host"], "127.0.0.1")))
check("only a hash of the key is kept", good[2] not in (folder / "phone_link.json").read_text() and len(good[2]) == 64)
check("commands allowed", phone("connect") is True)
n = phone("sync")
check("first sync brings things over", n > 60, n)
facts = phone("facts")
check("facts both ways", set(facts) == {"my physics exam is on 14 January", "locker is number 12"} == {f["text"] for f in store.facts()}, facts)
check("taught phrase works on the phone", phone("read", "study time") == [["start_focus", {"minutes": 50}]])
sites = {k for k, v in phone("items").items() if k.startswith("site|") and v[1]}
check("your block list choices beat the defaults", "site|netflix.com" not in sites and "site|pinterest.com" in sites and "pinterest.com" in engine.state["blocked_sites"] and "netflix.com" not in engine.state["blocked_sites"])
check("both agree", phone("digest") == link._digest())
check("phone talk is in the PC's list", any(h["said"] == "torch jalao" for h in store.history(100)))
check("old talk isn't deleted", len(store.history(500)) == 81, len(store.history(500)))
check("nothing left to send", phone("sync") == 0)
time.sleep(.02)
phone("forget", "locker"); store.remember("wifi is slow upstairs"); time.sleep(.02)
phone("hangup"); phone("connect"); phone("sync")
check("a deletion travels, new things too", phone("facts") == ["wifi is slow upstairs", "my physics exam is on 14 January"] or set(phone("facts")) == {"wifi is slow upstairs", "my physics exam is on 14 January"}, phone("facts"))
check("deleted on the PC", not any("locker" in f["text"] for f in store.facts()))
odd = 'tab\there "quoted" \u0928\u092e\u0938\u094d\u0924\u0947 \U0001f600 back\\slash'
phone("remember", odd); phone("hangup"); phone("connect"); phone("sync")
check("odd characters", phone("digest") == link._digest() and any("\U0001f600" in f["text"] for f in store.facts()))
check("secrets are refused", "refused" in phone("remember", "my card number is 4111 1111 1111 1111"))

# a clock that's five minutes wrong
phone("hangup"); phone("shift", 300_000); phone("connect"); phone("teach", "chai", "remind me in 5 minutes to have tea"); phone("sync")
time.sleep(.05); store.teach("chai", "play lofi"); phone("hangup"); phone("connect"); phone("sync")
check("the later change wins even with a wrong clock", phone("read", "chai")[0][0] == "play_youtube", phone("read", "chai"))

# focus on both devices
engine.start(25, strict="easy", tasks=["maths"]); phone("focus_sync"); s = phone("status")
check("a session started on the PC runs on the phone", s[1] and abs(s[7] - 1500) <= 2 and s[10] and s[11] == "maths", s)
check("sites are blocked on the phone", phone("site_blocked", "https://m.youtube.com/watch?v=1") is True and phone("site_blocked", "notyoutube.com") is False)
phone("done", "maths"); phone("focus_sync")
check("ticked on the phone, ticked on the PC", engine.status().tasks[0]["done"])
engine.pause(); time.sleep(.2); phone("listen", 500); phone("listen", 300); phone("listen", 300)
check("a pause arrives by itself", phone("status")[9], phone("status"))
phone("resume"); phone("focus_sync"); check("resumed from the phone", not engine.status().paused)
phone("stop"); phone("focus_sync"); check("stopped from the phone", not engine.status().active)
phone("start", 30, "hard"); phone("focus_sync"); st = engine.status()
check("a hard session reaches the PC", st.active and st.strict == "hard")
try: engine.stop(); check("hard can't be stopped", False)
except Refused: check("hard can't be stopped", True)
sess = json.loads(json.dumps(engine.share()))
for name, bad in {"ended": {"ended": {"id": sess["session"]["id"], "at": time.time()}, "session": None}, "easy": {"session": {**sess["session"], "strict": "easy", "stamp": time.time() + 9}},
                  "shorter": {"session": {**sess["session"], "work": 60, "stamp": time.time() + 9}}, "paused": {"session": {**sess["session"], "paused_left": 5, "stamp": time.time() + 9}},
                  "another": {"session": {**sess["session"], "id": "0" * 12, "started": 1, "work": 60}}, "junk": {"session": {"id": 5}}, "text": "x"}.items():
    engine.adopt(bad); phone("adopt", bad, 0)
    check(f"hard survives '{name}'", engine.status().strict == "hard" and engine.status().session_left > 1700 and phone("status")[3] == "hard" and phone("status")[8] > 1700)
engine.block_site("example.com"); phone("hangup"); phone("connect"); phone("sync")
check("unblocking is refused in hard mode", "refused" in phone("unblock", "example.com"))

# commands, strangers
check("a command reaches the PC", phone("command", "open notepad") == "PC did: open notepad" and ran == ["open notepad"])
link.run_command = None
check("commands off", "switched off" in phone("command", "open notepad")["refused"] and len(ran) == 1)
def raw(*lines):
    c = ssl.create_default_context(); c.check_hostname = False; c.verify_mode = ssl.CERT_NONE
    with c.wrap_socket(socket.create_connection(("127.0.0.1", link.port), 5)) as s:
        s.settimeout(3); out = b""
        try:
            for l in lines: s.sendall(l + b"\n")
            while (d := s.recv(65536)): out += d
        except (OSError, ssl.SSLError): pass
        return out
check("a stranger gets nothing", b"refused" in raw(json.dumps({"t": "auth", "id": good[0], "key": "0" * 64}).encode()) and raw(b'{"t":"sync"}') == b"" and raw(b"\x00garbage") == b"" and raw(b"[1]") == b"")
check("still working after junk", phone("focus_sync") == "ok")
p = link.begin_pairing(); link_url = p["link"].replace(p["host"], "127.0.0.1")
def bad_try():
    c = ssl.create_default_context(); c.check_hostname = False; c.verify_mode = ssl.CERT_NONE
    with c.wrap_socket(socket.create_connection(("127.0.0.1", link.port), 5)) as s:
        f = s.makefile("rwb"); f.write(json.dumps({"t": "pair", "nonce": "a" * 32}).encode() + b"\n"); f.flush(); f.readline(); f.write(b'{"t":"proof","proof":"00"}\n'); f.flush(); return f.readline()
for _ in range(5): bad_try()
check("five wrong tries end the pairing", link._pairing() is None and "refused" in phone("pair", link_url))
p = link.begin_pairing(); check("typing the code works too", phone("pair_typed", p["code"].lower(), link.port) == link.fingerprint)
check("connects as the new pairing", phone("connect") is False)
phone("fake_pin", "ab" * 32); check("an impostor PC is refused", "io" in phone("connect"))
phone("fake_pin", link.fingerprint); [link.unpair(d) for d in list(link.devices)]; check("unpaired phones are out", "Pair again" in phone("connect")["refused"])
link.stop(); time.sleep(.5); check("off means off", "io" in phone("connect")); phone.p.kill()
print("connection:", passed - 2 * steps, "checks passed")
