"""Compiles the app's own Java classes with small Android stand-ins and runs them."""
import os, pathlib, re, shutil, subprocess

HERE = pathlib.Path(__file__).resolve().parent
APP = "app/src/main/java/kg/aiu/smartjars/service"
# Two versions of the app code are tested: the published one and the one in this checkout.
VARIANT = os.environ.get("VARIANT", "patched")
PUBLISHED = "cf853d551c1d739ccabe1c389f1f0818e807eff8"
OUT, WORK = HERE / "results" / VARIANT, HERE / "build" / VARIANT


def tool(name):
    home = os.environ.get("JAVA_HOME")
    path = shutil.which(name, path=os.path.join(home, "bin") if home else None)
    if not path:
        raise SystemExit("A JDK (11 or later) is needed: set JAVA_HOME.")
    return path


def compile_app():
    shutil.rmtree(WORK, ignore_errors=True)
    gen = WORK / "src"
    gen.mkdir(parents=True)

    def read(name):
        if VARIANT == "published":
            text = subprocess.run(["git", "show", f"{PUBLISHED}:{APP}/{name}"], cwd=HERE.parent,
                                  check=True, capture_output=True).stdout.decode("utf-8")
        else:
            text = (HERE.parent / APP / name).read_text(encoding="utf-8")
        return text.replace("\r\n", "\n")

    (gen / "PiiSanitizer.java").write_text(read("PiiSanitizer.java"), encoding="utf-8")
    manager = read("MerchantRuleManager.java")
    assert "System.currentTimeMillis()" in manager
    (gen / "MerchantRuleManager.java").write_text(
        manager.replace("System.currentTimeMillis()", "SimClock.now"), encoding="utf-8")
    listener = read("BankNotificationListener.java")
    method = re.search(r"    private String classifyQuickCategory\(.*?\n    }\n", listener, re.S).group(0)
    bang = re.search(r"    private static final Pattern O_BANG_PATTERN = .*?;\n", listener, re.S).group(0)
    part = lambda pattern: re.search(pattern, listener, re.S).group(0)
    number = part(r"    private static final String NUMBER_REGEX =.*?;\n")
    amount = part(r"    private static final Pattern AMOUNT_PATTERN = .*?\n    \);\n")
    extract = part(r"    private double extractAmount.*?\n    }\n")
    parse = part(r"    private double parseAmountNumber.*?\n    }\n")
    (gen / "StaticRules.java").write_text(
        "package kg.aiu.smartjars.service;\nimport java.util.Locale;\nimport java.util.regex.*;\n"
        "public class StaticRules {\n" + bang + method.replace("private String", "public static String")
        + number + amount + extract.replace("private double", "public static double")
        + parse.replace("private double", "static double") + "}\n",
        encoding="utf-8")
    files = [str(p) for d in (gen, HERE / "java") for p in d.rglob("*.java")]
    subprocess.run([tool("javac"), "-encoding", "UTF-8", "-nowarn", "-d", str(WORK / "classes"), *files], check=True)


def java(*args):
    subprocess.run([tool("java"), "-Dfile.encoding=UTF-8", "-cp", str(WORK / "classes"),
                    "kg.aiu.smartjars.service.Harness", *map(str, args)], check=True)


def annotate(texts, name):
    """(accepted by the expense filter, sanitized text, keyword-rule label, amount) for each alert."""
    a, b = WORK / f"{name}.in", WORK / f"{name}.out"
    a.write_text("\n".join(texts), encoding="utf-8", newline="\n")
    java("annotate", a, b)
    rows = [l.split("\t") for l in b.read_text(encoding="utf-8").split("\n") if l]
    assert len(rows) == len(texts)
    return [(r[0] == "true", r[1], label(r[2]), float(r[3])) for r in rows]


def label(app_label):
    name = app_label.split(" ", 1)[-1]
    return name if name in ("Food", "Transport", "Bills & Tax") else "Other"
