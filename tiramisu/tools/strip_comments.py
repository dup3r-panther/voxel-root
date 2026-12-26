import sys, os, re

SRC_EXT = {".kt", ".java", ".rs", ".c", ".h", ".cpp", ".cc", ".js"}
HASH_EXT = {".sh", ".py", ".mk"}

def strip_c_like(text, rust=False):
    out = []
    i, n = 0, len(text)
    state = "normal"
    while i < n:
        c = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if state == "normal":
            if c == "/" and nxt == "/":
                state = "line"
                i += 2
                continue
            if c == "/" and nxt == "*":
                state = "block"
                i += 2
                continue
            if c == '"':
                if text[i:i + 3] == '"""' and not rust:
                    state = "raw3"
                    out.append('"""')
                    i += 3
                    continue
                if rust and re.match(r'r#*"', text[i:]):
                    m = re.match(r'r(#*)"', text[i:])
                    state = "rawstr"
                    out.append(m.group(0))
                    i += len(m.group(0))
                    continue
                state = "str"
                out.append(c)
                i += 1
                continue
            if c == "'":
                if rust:
                    m = re.match(r"'([^'\\]|\\.|\\u\{[^}]*\})'", text[i:])
                    if m:
                        out.append(m.group(0))
                        i += len(m.group(0))
                        continue
                else:
                    m = re.match(r"'([^'\\]|\\.)'", text[i:])
                    if m:
                        out.append(m.group(0))
                        i += len(m.group(0))
                        continue
                out.append(c)
                i += 1
                continue
            out.append(c)
            i += 1
        elif state == "line":
            if c == "\n":
                state = "normal"
                out.append("\n")
            i += 1
        elif state == "block":
            if c == "*" and nxt == "/":
                state = "normal"
                i += 2
            else:
                if c == "\n":
                    out.append("\n")
                i += 1
        elif state == "str":
            if c == "\\":
                out.append(text[i:i + 2])
                i += 2
                continue
            if c == '"':
                state = "normal"
            out.append(c)
            i += 1
        elif state == "raw3":
            if text[i:i + 3] == '"""':
                state = "normal"
                out.append('"""')
                i += 3
                continue
            out.append(c)
            i += 1
        elif state == "rawstr":
            hashes = out[-1]
            m = re.match(r'"#*', text[i:])
            if m and m.group(0) == '"' + hashes[1:]:
                state = "normal"
                out.append(m.group(0))
                i += len(m.group(0))
                continue
            out.append(c)
            i += 1
    return "".join(out)

def strip_hash_file(text):
    lines = text.split("\n")
    kept = []
    for idx, line in enumerate(lines):
        stripped = line.lstrip()
        if stripped.startswith("#"):
            if idx == 0 and stripped.startswith("#!"):
                kept.append(line)
            continue
        kept.append(line)
    out = "\n".join(kept)
    out = re.sub(r"\n{3,}", "\n\n", out)
    return out

def process(path):
    ext = os.path.splitext(path)[1].lower()
    if ext in SRC_EXT:
        with open(path, "r", encoding="utf-8", newline="") as f:
            text = f.read()
        stripped = strip_c_like(text, rust=(ext == ".rs"))
        stripped = re.sub(r"\n{4,}", "\n\n\n", stripped)
    elif ext in HASH_EXT:
        with open(path, "r", encoding="utf-8", newline="") as f:
            text = f.read()
        stripped = strip_hash_file(text)
    else:
        return False
    if stripped != text:
        with open(path, "w", encoding="utf-8", newline="") as f:
            f.write(stripped)
        return True
    return False

def main():
    roots = sys.argv[1:]
    changed = 0
    skip = ("ref-relapse", "ref-singularity", "ref_", "/ref", "\\ref")
    for root in roots:
        if os.path.isfile(root):
            if process(root):
                changed += 1
            continue
        for dirpath, dirnames, filenames in os.walk(root):
            dirnames[:] = [d for d in dirnames if not any(s in (dirpath + os.sep + d).replace(os.sep, "/").lower() for s in skip)]
            for name in filenames:
                p = os.path.join(dirpath, name)
                if process(p):
                    changed += 1
    print(f"stripped comments in {changed} files")

main()
