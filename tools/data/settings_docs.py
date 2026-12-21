"""Generate the settings reference from Java declarations and the config labels."""

import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
COMMON = ROOT / "common/src/main/java"
GUIDE = ROOT / "common/src/main/resources/assets/siliconics/guide/en_gb"
TOKEN = re.compile(r'"(?:\\.|[^"\\])*"|[(),]')
CONFIG = r"Config\.(number|flag|choice|names|clientNumber|clientCount|clientFlag)"
WRAPPER = re.compile(
    r"private static Config\.Option<\w+> (\w+)\(([^)]*)\)\s*\{\s*return "
    + CONFIG + r"\(([^;]+)\);\s*\}"
)
DEFAULT = re.compile(r"(?:\w+\.)*\w+")


def arguments(source, start):
    """Read a Java argument list starting after its opening parenthesis."""
    depth = 0
    result = []
    for token in TOKEN.finditer(source, start):
        char = token.group()
        if char == "(":
            depth += 1
        elif char == ")" and depth:
            depth -= 1
        elif depth == 0 and char in {",", ")"}:
            part = source[start:token.start()].strip()
            if part:
                result.append(part)
            start = token.end()
            if char == ")":
                return result
    raise ValueError("Unclosed Java argument list")


def read_default(value, classes, aliases):
    if re.fullmatch(r"-?\d[\d_]*(?:\.\d[\d_]*)?[dDfFlL]?", value):
        return value.rstrip("dDfFlL").replace("_", "")
    if value in ("true", "false"):
        return value
    if value.startswith('"'):
        return json.loads(value)
    if value.startswith("List.of("):
        return json.dumps([json.loads(v) for v in arguments(value, len("List.of("))])
    methods = re.fullmatch(r"([\w.]+)((?:\.\w+\(\))+)", value)
    if methods:
        base, chain = methods.groups()
        owner, constant = aliases.get(base, base).split(".")
        source = classes[owner]
        start = re.search(rf"\b{constant}\s*=\s*new {owner}\(", source).end()
        fields = arguments(source, re.search(rf"\brecord {owner}\(", source).end())
        values = arguments(source, start)
        for method in re.findall(r"\.(\w+)\(\)", chain):
            value = dict(zip((field.split()[-1] for field in fields), values, strict=True))[method]
            child = re.match(r"new (\w+)\(", value)
            if child:
                name = child[1]
                fields = arguments(classes[name], re.search(rf"\brecord {name}\(", classes[name]).end())
                values = arguments(value, child.end())
        return read_default(value, classes, aliases)
    if DEFAULT.fullmatch(value) and "." in value:
        owner, member = value.split(".", 1)
        definition = re.search(rf"\b{member}\s*=\s*([^;]+);", classes[owner])
        return read_default(definition[1], classes, aliases) if definition else member
    raise ValueError(f"Unsupported config default {value}")


def declarations():
    files = [*COMMON.rglob("*.java"), *(ROOT / "neoforge/src/main/java").rglob("*.java")]
    sources = {p: p.read_text(encoding="utf-8") for p in files}
    classes = {p.stem: source for p, source in sources.items()}
    classes.update({p.stem: p.read_text(encoding="utf-8") for p in (ROOT / "core/src/main/java").rglob("*.java")})
    options = {}
    for file, source in sources.items():
        aliases = dict(re.findall(r"\b(\w+)\s*=\s*(\w+\.DEFAULTS?)\s*;", source))
        wrappers = {m[1]: m for m in WRAPPER.finditer(source)}
        calls = CONFIG + ("|" + "|".join(wrappers) if wrappers else "")
        for call in re.finditer(r"\b(?:" + calls + r")\s*\(", source):
            if any(m.start() <= call.start() < m.end() for m in wrappers.values()):
                continue
            args = arguments(source, call.end())
            kind = call[1]
            if kind is None and (not args or not args[0].startswith('"')):
                continue
            path, default = args[:2]
            if kind is None:
                wrapper = wrappers[call[0].split("(")[0].strip()]
                names = [param.split()[-1] for param in wrapper[2].split(",")]
                bindings = dict(zip(names, args, strict=True))
                kind = wrapper[3]
                path, default = arguments(wrapper[4] + ")", 0)[:2]
                path = json.dumps("".join(json.loads(bindings.get(piece.strip(), piece.strip())) for piece in path.split("+")))
                default = bindings.get(default, default)
            key = json.loads(path)
            if key in options:
                raise ValueError(f"{file}: duplicate option {key}")
            options[key] = ("Client" if kind.startswith("client") else "Server", read_default(default, classes, aliases))
    return options


# The guide page shows only the settings a server owner most often changes, since a page of 150 rows is no guide; the
# full table is in docs/PACKS.md and each option is explained in the config file itself.
GUIDE_KEYS = ("storage.driveFailure", "security.hacking", "network.itemsPerGb", "network.tickBudgetMs",
              "network.totalBudgetMs", "computer.operationsPerJob", "quantum.startFe", "terminal.needsComputer")


def write(labels, pages, server_settings):
    from lib import MOD

    options = declarations()
    prefix = f"{MOD}.config."
    documented = {key.removeprefix(prefix) for key in labels if key.startswith(prefix) and not key.endswith(".tooltip")}
    missing = options.keys() - documented
    extra = documented - options.keys()
    if missing or extra:
        raise ValueError(f"Missing option labels: {sorted(missing)}. Labels without options: {sorted(extra)}")

    def cell(value):
        return str(value).replace("|", r"\|").replace("\n", " ")

    rows = ["| Key | Setting | Side | Default | What it changes |", "|---|---|---|---|---|"]
    guide = ["| Setting | Default | What it changes |", "|---|---|---|"]
    for key, (side, default) in sorted(options.items()):
        label = labels[prefix + key]
        about = labels[prefix + key + ".tooltip"]
        rows.append("| " + " | ".join(map(cell, (f"`{key}`", label, side, f"`{default}`", about))) + " |")
        if key in GUIDE_KEYS:
            guide.append(f"| {key} | {cell(default)} | {cell(label)} |")

    packs = ROOT / "docs/PACKS.md"
    heading = "## Settings reference\n"
    intro = packs.read_text(encoding="utf-8").split(heading)[0]
    packs.write_text(intro + heading + "\n<!-- Generated by tools/data/build.py. -->\n\n" + "\n".join(rows) + "\n", encoding="utf-8")
    unknown = set(GUIDE_KEYS) - options.keys()
    if unknown:
        raise ValueError(f"Guide settings that do not exist: {sorted(unknown)}")
    tables = "\n".join(guide)
    (GUIDE / "server_settings.md").write_text(server_settings.format(table=tables), encoding="utf-8")
    for name, body in pages.items():
        (GUIDE / f"{name}.md").write_text(body, encoding="utf-8")
    print(f"{len(options)} settings documented")
