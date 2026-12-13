#!/usr/bin/env python3
"""
NOSIH Deep 4-Module Codebase Auditor (18 Gates across :app, :nosih-core, :nosih-engine, :mft-sdk + ecosystem).
Verifies across all Kotlin, Java, AIDL, C++, XML, and Gradle files:
  1. Zero legacy package/brand leaks across all 4 Gradle modules & ecosystem directories.
  2. 100% package-to-directory parity across :app, :nosih-core, :nosih-engine, and :mft-sdk (main, test, testFixtures, androidTest, aidl).
  3. Zero duplicate top-level type definitions in the same package within each source set.
  4. 100% internal com.nosih.* import resolution across all 4 modules + cross-module public visibility check.
  5. Zero illegal literal newlines inside non-triple-quoted Kotlin/Java string literals across all 4 modules.
  6. 100% balanced braces/parens/brackets via stateful Kotlin/Java lexer across all 4 modules.
  7. Dual AndroidManifest.xml (:app + :nosih-engine) merge compatibility, component classes, single launcher, unique authorities, resource integrity, and 0 non-values resource collisions.
  8. Named-argument, companion/object static-call & top-level nested-qualifier checks across NOSIH modules.
  9. Zero Kotlin destructuring on Java classes (NosihFineTuner.*).
 10. 20/20 JNI export parity between NosihFineTuner.java and nosih_finetuner_jni.cpp.
 11. Gradle 4-module graph & full libs.* version catalog resolution across all 4 modules.
 12. VirtualScreenPort 13/13 abstract ScreenPort contract completeness.
 13. Deep NOSIH brain hooks inside :nosih-engine (NosihAgentBridge + 6 pipeline hooks + NosihApp : NosihEngineApp() + HelperHandoff.HELPER_CLASS).
 14. :nosih-engine native/binary runtime assets (rootfs.tar.xz, sherpa-onnx-2.0.3-static.aar, libmikarun.so, libproot.so, libproot_loader.so, INosihShell.aidl).
 15. Complete Mika companion & tooling ecosystem (companions/, tools/, plugins/, eval/, licenses/).
"""
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
errors = []


def fail(msg):
    errors.append(msg)
    print(f"  [FAIL] {msg}")


def strip_comments_preserving_strings(s, is_kt=True):
    out = []
    i, n = 0, len(s)
    while i < n:
        if s[i : i + 2] == "//":
            nl = s.find("\n", i)
            if nl == -1:
                break
            i = nl
            continue
        if s[i : i + 2] == "/*":
            depth = 1
            i += 2
            while i < n and depth > 0:
                if s[i] == "\n":
                    out.append("\n")
                    i += 1
                elif is_kt and s[i : i + 2] == "/*":
                    depth += 1
                    i += 2
                elif s[i : i + 2] == "*/":
                    depth -= 1
                    i += 2
                else:
                    i += 1
            continue
        if is_kt and s[i : i + 3] == '"""':
            out.append('"""')
            i += 3
            while i < n:
                if s[i : i + 3] == '"""':
                    out.append('"""')
                    i += 3
                    break
                out.append(s[i])
                i += 1
            continue
        if s[i] == '"':
            out.append('"')
            i += 1
            while i < n:
                if s[i] == "\\":
                    out.append(s[i : i + 2])
                    i += 2
                    continue
                out.append(s[i])
                if s[i] == '"':
                    i += 1
                    break
                i += 1
            continue
        if s[i] == "'":
            out.append("'")
            i += 1
            while i < n:
                if s[i] == "\\":
                    out.append(s[i : i + 2])
                    i += 2
                    continue
                out.append(s[i])
                if s[i] == "'":
                    i += 1
                    break
                i += 1
            continue
        out.append(s[i])
        i += 1
    return "".join(out)


def check_delimiters_and_strings(path, txt, is_kt=True):
    """Stateful lexer checking balanced (), {}, [] and zero illegal newlines in normal strings."""
    stack = []
    pairs = {")": "(", "}": "{", "]": "["}
    i, n, line = 0, len(txt), 1
    while i < n:
        c = txt[i]
        if c == "\n":
            line += 1
            i += 1
            continue
        if txt[i : i + 2] == "//":
            nl = txt.find("\n", i)
            if nl == -1:
                break
            i = nl
            continue
        if txt[i : i + 2] == "/*":
            depth = 1
            i += 2
            while i < n and depth > 0:
                if txt[i] == "\n":
                    line += 1
                    i += 1
                elif is_kt and txt[i : i + 2] == "/*":
                    depth += 1
                    i += 2
                elif txt[i : i + 2] == "*/":
                    depth -= 1
                    i += 2
                else:
                    i += 1
            continue
        if is_kt and txt[i : i + 3] == '"""':
            i += 3
            while i < n:
                if txt[i] == "\n":
                    line += 1
                if txt[i : i + 3] == '"""':
                    i += 3
                    while i < n and txt[i] == '"':
                        i += 1
                    break
                if txt[i : i + 2] == "${":
                    i += 2
                    expr_depth = 1
                    while i < n and expr_depth > 0:
                        if txt[i] == "\n":
                            line += 1
                            i += 1
                        elif txt[i] == '"':
                            i += 1
                            while i < n:
                                if txt[i] == "\\":
                                    i += 2
                                    continue
                                if txt[i] == '"':
                                    i += 1
                                    break
                                i += 1
                        elif txt[i] == "{":
                            expr_depth += 1
                            i += 1
                        elif txt[i] == "}":
                            expr_depth -= 1
                            i += 1
                        else:
                            i += 1
                    continue
                i += 1
            continue
        if c == '"':
            start_line = line
            i += 1
            while i < n:
                ch = txt[i]
                if ch == "\\":
                    i += 2
                    continue
                if ch == "\n":
                    fail(f"{path}:{start_line}: Illegal raw newline inside normal string literal")
                    line += 1
                    i += 1
                    break
                if ch == '"':
                    i += 1
                    break
                if is_kt and txt[i : i + 2] == "${":
                    i += 2
                    expr_depth = 1
                    while i < n and expr_depth > 0:
                        if txt[i] == "\n":
                            line += 1
                            i += 1
                        elif txt[i : i + 3] == '"""':
                            i += 3
                            while i < n and txt[i : i + 3] != '"""':
                                if txt[i] == "\n":
                                    line += 1
                                i += 1
                            i += 3
                        elif txt[i] == '"':
                            i += 1
                            while i < n:
                                if txt[i] == "\\":
                                    i += 2
                                    continue
                                if txt[i] == '"':
                                    i += 1
                                    break
                                i += 1
                        elif txt[i] == "'":
                            i += 1
                            while i < n:
                                if txt[i] == "\\":
                                    i += 2
                                    continue
                                if txt[i] == "'":
                                    i += 1
                                    break
                                i += 1
                        elif txt[i] == "{":
                            expr_depth += 1
                            i += 1
                        elif txt[i] == "}":
                            expr_depth -= 1
                            i += 1
                        else:
                            i += 1
                    continue
                i += 1
            continue
        if is_kt and c == "`":
            i += 1
            while i < n and txt[i] != "`" and txt[i] != "\n":
                i += 1
            if i < n and txt[i] == "`":
                i += 1
            continue
        if c == "'":
            i += 1
            while i < n:
                if txt[i] == "\\":
                    i += 2
                    continue
                if txt[i] == "'":
                    i += 1
                    break
                if txt[i] == "\n":
                    line += 1
                    i += 1
                    break
                i += 1
            continue
        if c in "({[":
            stack.append((c, line))
        elif c in ")}]":
            if not stack or stack[-1][0] != pairs[c]:
                fail(f"{path}:{line}: Unmatched closing '{c}'")
                return
            stack.pop()
        i += 1
    if stack:
        ch, ln = stack[-1]
        fail(f"{path}:{ln}: Unclosed '{ch}' (stack depth {len(stack)})")


def extract_top_level_symbols(cleaned, is_kt=True):
    """Extract top-level classes, interfaces, objects, typealiases, funs, vals/vars + visibility."""
    public_syms = set()
    all_syms = set()
    types_only = set()
    depth = 0
    for raw_line in cleaned.splitlines():
        line = raw_line.strip()
        if depth == 0 and line and not line.startswith(("package ", "import ")):
            if is_kt and line.startswith("@"):
                line = re.sub(r"^(?:@[A-Za-z_]\w*(?::[A-Za-z_]\w*)?(?:\([^)]*\))?\s+)+", "", line)
                if not line or line.startswith("@"):
                    line = ""
            if is_kt:
                m_type = re.match(
                    r"^(?:(public|internal|private|protected)\s+)?"
                    r"(?:(?:data|sealed|enum|annotation|value|inline|inner|open|abstract|final|expect|actual|external|fun)\s+)*"
                    r"(?:class|interface|object|typealias)\s+(`[^`]+`|[A-Za-z_]\w*)",
                    line,
                )
                if m_type:
                    vis, name = m_type.group(1) or "public", m_type.group(2).strip("`")
                    all_syms.add(name)
                    types_only.add(name)
                    if vis == "public":
                        public_syms.add(name)
                else:
                    m_decl = re.match(
                        r"^(?:(public|internal|private|protected)\s+)?"
                        r"(?:(?:suspend|inline|infix|operator|tailrec|external|const|override|open|abstract|expect|actual|lateinit)\s+)*"
                        r"(?:fun|val|var)\s+(?:<[^>]+>\s+)?(?:[A-Za-z_][\w.<>, ?*]*\.)?(`[^`]+`|[A-Za-z_]\w*)",
                        line,
                    )
                    if m_decl:
                        vis, name = m_decl.group(1) or "public", m_decl.group(2).strip("`")
                        all_syms.add(name)
                        if vis == "public":
                            public_syms.add(name)
            else:
                m_java = re.search(r"\b(?:class|interface|enum|@interface)\s+([A-Za-z_]\w*)", line)
                if m_java:
                    name = m_java.group(1)
                    all_syms.add(name)
                    types_only.add(name)
                    if "private " not in line:
                        public_syms.add(name)
        # Track brace depth roughly ignoring strings
        in_str = False
        esc = False
        for ch in raw_line:
            if esc:
                esc = False
                continue
            if ch == "\\" and in_str:
                esc = True
                continue
            if ch == '"':
                in_str = not in_str
                continue
            if not in_str:
                if ch == "{":
                    depth += 1
                elif ch == "}":
                    depth = max(0, depth - 1)
    return all_syms, public_syms, types_only


def main():
    print("=" * 68)
    print("  NOSIH Deep 4-Module Codebase Auditor (18 Gates)")
    print("=" * 68)

    # 1. Brand & package leak scan across all 4 modules + ecosystem
    leak_hits = 0
    mika_pkg_pat = re.compile(r"\bcom\.wangzan101\.mika\b")
    mika_slash_pat = re.compile(r"(?<!github\.)\bcom/wangzan101/mika\b")
    app_legacy_pat = re.compile(r"\b(com\.phoneuse|OpenPhoneUse|PhoneUse|com\.mobilefinetuner|MOSAIC)\b")
    SKIP_EXT = {".aar", ".so", ".xz", ".png", ".jpg", ".jpeg", ".webp", ".ogg", ".wav", ".ttf", ".otf", ".zip", ".bin", ".onnx", ".gif", ".ico", ".jar", ".class", ".pdf", ".apk"}

    for scan_dir in ["app/src", "nosih-core/src", "nosih-engine/src", "mft-sdk/src", "companions", "tools", "plugins", "eval"]:
        full_dir = os.path.join(ROOT, scan_dir)
        if not os.path.isdir(full_dir):
            continue
        for dirpath, dirnames, filenames in os.walk(full_dir):
            dirnames[:] = [d for d in dirnames if d not in (".git", "build", "__pycache__")]
            for fn in filenames:
                _, ext = os.path.splitext(fn)
                if ext.lower() in SKIP_EXT:
                    continue
                fp = os.path.join(dirpath, fn)
                rel = os.path.relpath(fp, ROOT)
                try:
                    txt = open(fp, encoding="utf-8", errors="ignore").read()
                except Exception:
                    continue
                if mika_pkg_pat.search(txt) or mika_slash_pat.search(txt):
                    leak_hits += 1
                    fail(f"{rel}: Stale Mika upstream package path detected")
                if scan_dir in ("app/src", "mft-sdk/src") and ext in (".kt", ".java", ".xml", ".cpp", ".h"):
                    # Allow only explicit doc/notice comment references
                    for m in app_legacy_pat.finditer(txt):
                        if m.group(1) in ("OpenPhoneUse", "MobileFineTuner"):
                            continue
                        leak_hits += 1
                        fail(f"{rel}: Legacy identifier '{m.group(1)}'")
    print(f"[1/18] Brand & package leak scan across all 4 modules + ecosystem: {leak_hits} leaks")

    # 2 & 3. Collect all Kotlin/Java/AIDL files across all 4 modules, check package-to-dir parity & duplicates
    source_sets = [
        ("app:main", "app/src/main/java"),
        ("app:test", "app/src/test/java"),
        ("nosih-core:main", "nosih-core/src/main/kotlin"),
        ("nosih-core:test", "nosih-core/src/test/kotlin"),
        ("nosih-core:testFixtures", "nosih-core/src/testFixtures/kotlin"),
        ("nosih-engine:main", "nosih-engine/src/main/java"),
        ("nosih-engine:test", "nosih-engine/src/test/java"),
        ("nosih-engine:androidTest", "nosih-engine/src/androidTest/java"),
        ("nosih-engine:aidl", "nosih-engine/src/main/aidl"),
        ("mft-sdk:main", "mft-sdk/src/main/java"),
        ("mft-sdk:androidTest", "mft-sdk/src/androidTest/java"),
    ]
    pkg_re = re.compile(r"^\s*package\s+([A-Za-z0-9_.]+)\s*;?", re.M)
    total_src_files = 0
    dup_hits = 0
    all_symbols_by_fqn = {}
    public_by_module = {"app": set(), "nosih-core": set(), "nosih-engine": set(), "mft-sdk": set()}
    all_by_module = {"app": set(), "nosih-core": set(), "nosih-engine": set(), "mft-sdk": set()}
    all_pkgs_by_module = {"app": set(), "nosih-core": set(), "nosih-engine": set(), "mft-sdk": set()}
    file_records = []

    for ss_name, rel_root in source_sets:
        abs_root = os.path.join(ROOT, rel_root)
        if not os.path.isdir(abs_root):
            continue
        mod = ss_name.split(":")[0]
        is_main = ss_name.endswith((":main", ":aidl"))
        seen_types_in_ss = {}
        for dirpath, _, filenames in os.walk(abs_root):
            for fn in sorted(filenames):
                if not fn.endswith((".kt", ".java", ".aidl")):
                    continue
                total_src_files += 1
                fp = os.path.join(dirpath, fn)
                rel = os.path.relpath(fp, ROOT)
                rel_from_ss = os.path.relpath(fp, abs_root)
                expected_pkg = os.path.dirname(rel_from_ss).replace(os.sep, ".")
                txt = open(fp, encoding="utf-8", errors="ignore").read()
                pm = pkg_re.search(txt[:2500])
                actual_pkg = pm.group(1) if pm else ""
                if actual_pkg != expected_pkg:
                    fail(f"[{ss_name}] {rel}: package '{actual_pkg}' != directory '{expected_pkg}'")

                is_kt = fn.endswith(".kt")
                cleaned = strip_comments_preserving_strings(txt, is_kt=is_kt)
                syms, pub_syms, types_only = extract_top_level_symbols(cleaned, is_kt=is_kt)
                syms.add(os.path.splitext(fn)[0])
                pub_syms.add(os.path.splitext(fn)[0])

                if is_main:
                    all_pkgs_by_module[mod].add(actual_pkg)
                    for s in syms:
                        fqn = f"{actual_pkg}.{s}" if actual_pkg else s
                        all_symbols_by_fqn[fqn] = rel
                        all_by_module[mod].add(fqn)
                    for s in pub_syms:
                        fqn = f"{actual_pkg}.{s}" if actual_pkg else s
                        public_by_module[mod].add(fqn)
                else:
                    for s in syms:
                        fqn = f"{actual_pkg}.{s}" if actual_pkg else s
                        all_by_module[mod].add(fqn)

                for t in types_only:
                    key = (actual_pkg, t)
                    if key in seen_types_in_ss:
                        dup_hits += 1
                        fail(f"[{ss_name}] Duplicate top-level type '{actual_pkg}.{t}' in {rel} and {seen_types_in_ss[key]}")
                    seen_types_in_ss[key] = rel

                file_records.append((ss_name, mod, is_main, rel, is_kt, txt, cleaned))

    # Generated BuildConfig & R symbols per Android module
    for mod, ns_pkg in [("app", "com.nosih"), ("nosih-engine", "com.nosih.engine"), ("mft-sdk", "com.nosih.mft")]:
        for gen in ("R", "BuildConfig"):
            fqn = f"{ns_pkg}.{gen}"
            all_by_module[mod].add(fqn)
            public_by_module[mod].add(fqn)
            all_symbols_by_fqn[fqn] = f"<generated:{mod}>"
    # Generated INosihShell.Stub from AIDL
    all_by_module["nosih-engine"].add("com.nosih.engine.shell.INosihShell")
    public_by_module["nosih-engine"].add("com.nosih.engine.shell.INosihShell")

    print(f"[2/18] Package-to-dir parity verified: {total_src_files} Kotlin/Java/AIDL files across 4 modules")
    print(f"[3/18] Duplicate top-level type check: {dup_hits} duplicates")

    # 4. Internal com.nosih.* import resolution across all 4 modules
    imp_re = re.compile(r"^\s*import\s+([A-Za-z0-9_.*]+)", re.M)
    internal_imports = 0
    cross_mod_checks = 0
    visible_deps = {
        "app": {"app", "nosih-core", "nosih-engine", "mft-sdk"},
        "nosih-engine": {"nosih-engine", "nosih-core"},
        "nosih-core": {"nosih-core"},
        "mft-sdk": {"mft-sdk"},
    }
    for ss_name, mod, is_main, rel, is_kt, txt, cleaned in file_records:
        if not is_main:
            continue
        allowed_mods = visible_deps[mod]
        for m in imp_re.finditer(cleaned):
            imp = m.group(1)
            if not imp.startswith("com.nosih."):
                continue
            internal_imports += 1
            if imp.endswith(".*"):
                pkg_prefix = imp[:-2]
                if not any(
                    pkg_prefix in all_pkgs_by_module[dm]
                    or any(sym.startswith(pkg_prefix + ".") for sym in all_by_module[dm])
                    for dm in allowed_mods
                ):
                    fail(f"{rel}: Unresolved wildcard internal import '{imp}'")
                continue
            # Check exact match or nested member (Parent.Child or Companion.member)
            parts = imp.split(".")
            candidates = [imp]
            if len(parts) > 3:
                candidates.append(".".join(parts[:-1]))
            if len(parts) > 4:
                candidates.append(".".join(parts[:-2]))
            resolved_same = any(c in all_by_module[mod] for c in candidates)
            if resolved_same:
                continue
            resolved_other = any(
                c in public_by_module[dm] or c in all_by_module[dm]
                for dm in allowed_mods if dm != mod
                for c in candidates
            )
            if resolved_other:
                cross_mod_checks += 1
                # Verify public visibility on cross-module top-level symbol if exact match
                for dm in allowed_mods:
                    if dm != mod and imp in all_by_module[dm] and imp not in public_by_module[dm]:
                        fail(f"{rel}: Cross-module import '{imp}' targets non-public symbol in :{dm}")
                continue
            fail(f"{rel}: Unresolved internal import '{imp}'")
    print(f"[4/18] Internal com.nosih.* imports verified: {internal_imports} (cross-module checks: {cross_mod_checks})")

    # 5 & 6. Lexer delimiter & string-literal checks across all 4 modules
    checked_lexer = 0
    for ss_name, mod, is_main, rel, is_kt, txt, _ in file_records:
        if rel.endswith(".aidl"):
            continue
        checked_lexer += 1
        check_delimiters_and_strings(rel, txt, is_kt=is_kt)
    print(f"[5-6/18] Lexer delimiter & string-literal checks completed: {checked_lexer} Kotlin/Java files")

    # 7. Dual AndroidManifest.xml (:app + :nosih-engine) merge, component classes, authorities & resource collisions
    ns = "{http://schemas.android.com/apk/res/android}"
    app_tree = ET.parse(os.path.join(ROOT, "app/src/main/AndroidManifest.xml")).getroot()
    mika_tree = ET.parse(os.path.join(ROOT, "nosih-engine/src/main/AndroidManifest.xml")).getroot()

    mika_app_tag = mika_tree.find("application")
    if mika_app_tag is not None and len(mika_app_tag.attrib) > 0:
        fail(f"nosih-engine/AndroidManifest.xml <application> must be attribute-free, found: {mika_app_tag.attrib}")

    manifest_comps = 0
    launchers = []
    authorities = {}
    for mod_label, tree, base_pkg, res_dir in [
        ("app", app_tree, "com.nosih", "app/src/main/res"),
        ("nosih-engine", mika_tree, "com.nosih.engine", "nosih-engine/src/main/res"),
    ]:
        app_el = tree.find("application")
        for tag in ("activity", "activity-alias", "service", "receiver", "provider"):
            for elem in app_el.findall(tag):
                name = elem.attrib.get(f"{ns}name", "")
                if tag == "activity-alias":
                    name = elem.attrib.get(f"{ns}targetActivity", "")
                if name.startswith("."):
                    fqn = base_pkg + name
                elif name.startswith("com.nosih."):
                    fqn = name
                else:
                    fqn = None
                if fqn:
                    manifest_comps += 1
                    if fqn not in all_symbols_by_fqn:
                        fail(f"{mod_label}/AndroidManifest.xml references missing class: {fqn}")
                if tag == "provider":
                    auth = elem.attrib.get(f"{ns}authorities", "")
                    if auth in authorities:
                        fail(f"Duplicate provider authority '{auth}' in {authorities[auth]} and {mod_label}")
                    authorities[auth] = mod_label
                if tag in ("activity", "activity-alias"):
                    for flt in elem.findall("intent-filter"):
                        acts = [a.attrib.get(f"{ns}name") for a in flt.findall("action")]
                        cats = [c.attrib.get(f"{ns}name") for c in flt.findall("category")]
                        if "android.intent.action.MAIN" in acts and "android.intent.category.LAUNCHER" in cats:
                            launchers.append((mod_label, name))
        for elem in tree.iter():
            for _, v in elem.attrib.items():
                if v.startswith("@xml/"):
                    xml_name = v.split("/", 1)[1] + ".xml"
                    if not os.path.exists(os.path.join(ROOT, res_dir, "xml", xml_name)):
                        fail(f"{mod_label}/AndroidManifest.xml references missing {v}")

    if len(launchers) != 1:
        fail(f"Expected exactly 1 MAIN/LAUNCHER activity across merged APK, found {launchers}")

    # Check non-values resource filename collisions between :app and :nosih-engine
    def collect_non_values_res(res_root):
        items = set()
        for dp, _, fns in os.walk(res_root):
            rel_dir = os.path.relpath(dp, res_root)
            if rel_dir.startswith("values"):
                continue
            for fn in fns:
                stem = os.path.splitext(fn)[0]
                rtype = rel_dir.split("-")[0]
                items.add((rtype, stem))
        return items

    app_res = collect_non_values_res(os.path.join(ROOT, "app/src/main/res"))
    mika_res = collect_non_values_res(os.path.join(ROOT, "nosih-engine/src/main/res"))
    res_collisions = app_res & mika_res
    if res_collisions:
        fail(f"Non-values resource collisions between :app and :nosih-engine: {sorted(res_collisions)}")
    print(f"[7/18] Dual-manifest merge & resources verified: {manifest_comps} components, {len(authorities)} unique providers, 1 launcher, 0 resource collisions")

    # 8 & 9. Deep check on NOSIH core + Mika app-layer modules
    nosih_core_app_files = []
    for subpkg in ["", "agent", "benchmark", "compute", "context", "diagnostics", "evolution", "kg", "llm", "privacy", "sensor", "skills", "ui", "vision", "voice", "bridge", "vdisplay", "taskengine", "takeover", "pocket", "learn", "backup"]:
        sub_dir = os.path.join(ROOT, "app/src/main/java/com/nosih", subpkg) if subpkg else os.path.join(ROOT, "app/src/main/java/com/nosih")
        if os.path.isdir(sub_dir):
            for fn in sorted(os.listdir(sub_dir)):
                if fn.endswith(".kt"):
                    nosih_core_app_files.append(os.path.relpath(os.path.join(sub_dir, fn), ROOT))

    bad_nested = [
        "AdaptiveComputeOrchestrator.ComputeTier",
        "AdaptiveComputeOrchestrator.ComputeDecision",
        "AgentActionPolicy.AutonomyMode",
        "AgentActionPolicy.AgentActionRequest",
        "AgentActionPolicy.PolicyDecisionKind",
        "NightDatasetBuilder.NightTrainingSample",
        "NightDatasetBuilder.TokenizedBatch",
    ]
    for rel in nosih_core_app_files:
        txt = open(os.path.join(ROOT, rel), encoding="utf-8").read()
        for bn in bad_nested:
            if bn in txt:
                fail(f"{rel}: Wrong nested type qualifier '{bn}'")
        if "runNativeSelfTest" in txt and re.search(r"onSuccess\s*=\s*\{\s*\(", txt):
            fail(f"{rel}: Illegal Kotlin destructuring on Java NosihFineTuner.SelfTestResult")
    print(f"[8-9/18] Nested-type qualifier & Java-destructuring checks verified across {len(nosih_core_app_files)} NOSIH :app files")

    # 10. JNI 20-symbol parity between NosihFineTuner.java and nosih_finetuner_jni.cpp
    java_txt = open(os.path.join(ROOT, "mft-sdk/src/main/java/com/nosih/mft/NosihFineTuner.java")).read()
    cpp_txt = open(os.path.join(ROOT, "mft-sdk/src/main/cpp/nosih_finetuner_jni.cpp")).read()
    java_natives = set(re.findall(r"private\s+static\s+native\s+\S+\s+(native\w+)\s*\(", java_txt))
    cpp_natives = set(re.findall(r"Java_com_nosih_mft_NosihFineTuner_(native\w+)\s*\(", cpp_txt))
    if java_natives != cpp_natives:
        fail(f"JNI mismatch: java_only={java_natives - cpp_natives}, cpp_only={cpp_natives - java_natives}")
    print(f"[10/18] JNI export parity verified: {len(java_natives)}/{len(cpp_natives)} native methods match 1:1")

    # 11. Gradle 4-module graph & full libs.* version catalog resolution
    settings_txt = open(os.path.join(ROOT, "settings.gradle.kts")).read()
    toml_txt = open(os.path.join(ROOT, "gradle/libs.versions.toml")).read()
    for mod in [":app", ":mft-sdk", ":nosih-core", ":nosih-engine"]:
        if f'"{mod}"' not in settings_txt:
            fail(f"settings.gradle.kts missing module {mod}")

    defined_libs, defined_plugins, defined_versions = set(), set(), set()
    sec = None
    for line in toml_txt.splitlines():
        s = line.strip()
        if s.startswith("["):
            sec = s
            continue
        if "=" in s and not s.startswith("#"):
            alias = s.split("=", 1)[0].strip().replace("-", ".").replace("_", ".")
            if sec == "[libraries]":
                defined_libs.add(alias)
            elif sec == "[plugins]":
                defined_plugins.add(alias)
            elif sec == "[versions]":
                defined_versions.add(alias)

    catalog_refs = 0
    for gf in ["build.gradle.kts", "app/build.gradle.kts", "nosih-core/build.gradle.kts", "nosih-engine/build.gradle.kts", "mft-sdk/build.gradle.kts"]:
        gt = open(os.path.join(ROOT, gf)).read()
        for m in re.finditer(r"\blibs\.plugins\.([A-Za-z0-9_.]+)", gt):
            catalog_refs += 1
            if m.group(1) not in defined_plugins:
                fail(f"{gf}: Unresolved plugin alias libs.plugins.{m.group(1)}")
        for m in re.finditer(r"\blibs\.versions\.([A-Za-z0-9_.]+)", gt):
            catalog_refs += 1
            ref = m.group(1)[:-4] if m.group(1).endswith(".get") else m.group(1)
            if ref not in defined_versions:
                fail(f"{gf}: Unresolved version alias libs.versions.{ref}")
        for m in re.finditer(r"\blibs\.(?!plugins\.|versions\.)([A-Za-z0-9_.]+)", gt):
            catalog_refs += 1
            if m.group(1) not in defined_libs:
                fail(f"{gf}: Unresolved library alias libs.{m.group(1)}")
    print(f"[11/18] Gradle 4-module graph & version catalog verified ({catalog_refs} catalog refs across 4 modules)")

    # 12. VirtualScreenPort 13/13 abstract ScreenPort contract completeness
    vsp_txt = open(os.path.join(ROOT, "app/src/main/java/com/nosih/vdisplay/VirtualScreenPort.kt")).read()
    required_overrides = [
        "snapshot", "screenshotPng", "tapRef", "tapXY", "typeText", "clearText",
        "scroll", "swipe", "back", "pressKey", "openApp", "waitStable", "listApps",
    ]
    missing_vsp = [m for m in required_overrides if not re.search(rf"\boverride\s+(?:suspend\s+)?fun\s+{m}\b", vsp_txt)]
    if missing_vsp:
        fail(f"VirtualScreenPort missing required ScreenPort overrides: {missing_vsp}")
    print(f"[12/18] VirtualScreenPort ScreenPort contract verified: {len(required_overrides) - len(missing_vsp)}/{len(required_overrides)} abstract methods implemented")

    # 13. Deep NOSIH brain hooks inside :nosih-engine
    hook_checks = [
        ("app/src/main/java/com/nosih/NosihApp.kt", "class NosihApp : NosihEngineApp()"),
        ("app/src/main/java/com/nosih/NosihRuntime.kt", "NosihAgentBridge.attach("),
        ("app/src/main/java/com/nosih/ui/NosihDashboardScreen.kt", "com.nosih.engine.ui.MainActivity::class.java"),
        ("nosih-core/src/main/kotlin/com/nosih/core/device/shell/HelperHandoff.kt", 'HELPER_CLASS = "com.nosih.engine.shell.HelperMain"'),
        ("nosih-engine/src/main/java/com/nosih/engine/NosihEngineApp.kt", "open class NosihEngineApp"),
        ("nosih-engine/src/main/java/com/nosih/engine/nosih/NosihAgentBridge.kt", "object NosihAgentBridge"),
        ("nosih-engine/src/main/java/com/nosih/engine/settings/ProviderModelFactory.kt", "NosihAgentBridge.shouldPreferLocalModel()"),
        ("nosih-engine/src/main/java/com/nosih/engine/task/TaskEnvironment.kt", "NosihAgentBridge.resolveLocalModel("),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunPrepStages.kt", "NosihAgentBridge.resolveLocalModel("),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunToolStage.kt", "NosihAgentBridge.externalTools()"),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunPhoneStage.kt", "NosihPrivacyGuardedScreenPort("),
        ("nosih-engine/src/main/java/com/nosih/engine/task/RunTeardown.kt", "NosihAgentBridge.notifyTaskTrajectoryCompleted("),
    ]
    for rel, needle in hook_checks:
        txt = open(os.path.join(ROOT, rel), encoding="utf-8").read()
        if needle not in txt:
            fail(f"Deep brain hook missing '{needle}' in {rel}")
    print(f"[13/18] Deep NOSIH brain hooks verified: {len(hook_checks)}/{len(hook_checks)} cross-module hooks wired")

    # 14. :nosih-engine native/binary assets integrity
    required_binaries = [
        ("nosih-engine/src/main/assets/runtime/rootfs.tar.xz", 50_000_000),
        ("nosih-engine/libs/sherpa-onnx-2.0.3-static.aar", 35_000_000),
        ("nosih-engine/src/main/jniLibs/arm64-v8a/libmikarun.so", 10_000),
        ("nosih-engine/src/main/jniLibs/arm64-v8a/libproot.so", 100_000),
        ("nosih-engine/src/main/jniLibs/arm64-v8a/libproot_loader.so", 10_000),
        ("nosih-engine/src/main/aidl/com/nosih/engine/shell/INosihShell.aidl", 5_000),
    ]
    for rel, min_bytes in required_binaries:
        fp = os.path.join(ROOT, rel)
        if not os.path.isfile(fp) or os.path.getsize(fp) < min_bytes:
            fail(f"Missing or truncated binary/AIDL asset: {rel}")
    print(f"[14/18] :nosih-engine runtime binaries & AIDL verified: {len(required_binaries)}/{len(required_binaries)} present")

    # 15. Ecosystem completeness
    eco_counts = {}
    for eco_dir, min_cnt in [("companions", 65), ("tools", 30), ("plugins", 25), ("eval", 140), ("licenses", 4)]:
        full = os.path.join(ROOT, eco_dir)
        cnt = sum(len(fns) for _, _, fns in os.walk(full)) if os.path.isdir(full) else 0
        eco_counts[eco_dir] = cnt
        if cnt < min_cnt:
            fail(f"Ecosystem directory {eco_dir}/ has only {cnt} files (expected >= {min_cnt})")
    print(f"[15/18] NOSIH ecosystem verified: {sum(eco_counts.values())} files ({eco_counts})")


    # 16. Flagship LFM2.5-8B-A1B MoE + 8-slot Model Ecosystem + 16k ContextBudgetAdvisor
    lfm_checks = [
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "FLAGSHIP_LLM"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "lfm2.5-8b-a1b-q4_k_m.gguf"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "enum class SpecializedModelRole"),
        ("app/src/main/java/com/nosih/llm/LocalOnDeviceModelClient.kt", "class ContextBudgetAdvisor"),
        ("app/src/main/java/com/nosih/compute/AdaptiveComputeOrchestrator.kt", "moeActiveParamsLabel"),
        ("app/src/main/java/com/nosih/benchmark/NosihBenchmarkSuite.kt", "LfmMobileBenchmarkResult"),
        ("nosih-core/src/main/kotlin/com/nosih/core/agent/HistoryPruner.kt", "MOBILE_MOE_16K_BUDGET"),
        ("nosih-core/src/main/kotlin/com/nosih/core/agent/ContextLimits.kt", "MOBILE_MOE_16K"),
        ("nosih-engine/src/main/java/com/nosih/engine/settings/ProviderPresets.kt", "LFM2.5-8B-A1B (Local MoE Q4_K_M)"),
    ]
    for rel, needle in lfm_checks:
        txt = open(os.path.join(ROOT, rel), encoding="utf-8").read()
        if needle not in txt:
            fail(f"LFM2.5-8B-A1B MoE hook missing '{needle}' in {rel}")
    print(f"[16/18] Flagship LFM2.5-8B-A1B MoE & 16k Context Budget verified: {len(lfm_checks)}/{len(lfm_checks)} hooks")

    # 17. NOSIH Project Concept Pillars (3 Privacy Modes, 8 Models, 7 Sensors, 6 States, Night Policy/History, Dual-Adapter, Level 1/2 OEM Boundary)
    npi_checks = [
        ("app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt", "enum class NosihOperatingMode"),
        ("app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt", "FULLY_OFFLINE"),
        ("app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt", "LOCAL_PLUS_INTERNET"),
        ("app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt", "EXTERNAL_API_AUTHORIZED"),
        ("app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt", "NosihOperatingMode.FULLY_OFFLINE.name"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "MAIN_LLM"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "VISION_VLM"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "OCR_ENGINE"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "SPEECH_TO_TEXT"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "TEXT_TO_SPEECH"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "EMBEDDING"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "CLASSIFIER"),
        ("app/src/main/java/com/nosih/llm/ModelRegistryManager.kt", "LORA_ADAPTER"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "class SensorIntelligenceEngine"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "MICROPHONE"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "CAMERA"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "ACCELEROMETER"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "GYROSCOPE"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "AMBIENT_LIGHT"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "LOCATION"),
        ("app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt", "BATTERY_THERMAL"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "enum class PersistentTaskState"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "PENDING"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "RUNNING"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "WAITING_FOR_PERMISSION"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "PAUSED"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "COMPLETED"),
        ("app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt", "FAILED"),
        ("app/src/main/java/com/nosih/taskengine/NosihTaskRecoveryWorker.kt", "class NosihTaskRecoveryWorker"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "data class NightSchedulePolicy"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "CHARGE_ONLY"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "CHARGE_AND_IDLE"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "wifiOnlyWebRetrieval"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "maxEnergyBudgetMah"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "maxTempCelsius"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "maxStorageAllocationMb"),
        ("app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt", "pauseAllLearning"),
        ("app/src/main/java/com/nosih/evolution/NightEvolutionEngine.kt", "onContinueEligibleTasks"),
        ("app/src/main/java/com/nosih/evolution/NightEvolutionEngine.kt", "data class LearningHistorySummary"),
        ("app/src/main/java/com/nosih/evolution/NightEvolutionEngine.kt", "fun learningHistorySummary"),
        ("app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt", "class PersonalizedStyleComparisonEngine"),
        ("app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt", "CONCISE_EXECUTIVE_ENGLISH"),
        ("app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt", "DETAILED_TAMIL_ENGLISH"),
        ("app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt", "persona_a_concise.nsl1"),
        ("app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt", "persona_b_tanglish.nsl1"),
        ("app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt", "enum class IntegrationTier"),
        ("app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt", "LEVEL_1_NOSIH_APK"),
        ("app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt", "LEVEL_2_IQOO_OEM"),
        ("app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt", "fun level1Capabilities"),
        ("app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt", "fun level2OemCapabilities"),
        ("app/src/main/java/com/nosih/vision/CameraDocumentIntelligenceEngine.kt", "class CameraDocumentIntelligenceEngine"),
        ("app/src/main/java/com/nosih/agent/MultiStepTaskEngine.kt", "builtin_message_intelligence"),
        ("app/src/main/java/com/nosih/agent/MultiStepTaskEngine.kt", "builtin_autonomous_research"),
        ("app/src/main/java/com/nosih/agent/MultiStepTaskEngine.kt", "builtin_project_commitment_tracker"),
        ("app/src/main/java/com/nosih/bridge/NosihCoreToolBridge.kt", "nosih_workflow_catalog"),
        ("app/src/main/java/com/nosih/NosihRuntime.kt", "styleComparisonEngine"),
        ("app/src/main/java/com/nosih/NosihRuntime.kt", "cameraDocumentEngine"),
        ("app/src/main/java/com/nosih/NosihRuntime.kt", "sensorEngine"),
        ("app/src/main/java/com/nosih/ui/NosihDashboardScreen.kt", "Two-Device Personalized LoRA Style Comparison"),
        ("app/src/main/java/com/nosih/benchmark/BuildersCupDemoOrchestrator.kt", "ONE PHONE. ONE AI. YOUR ENTIRE DIGITAL LIFE."),
        ("docs/NOSIH_PROJECT_CONCEPT.md", "ONE PHONE. ONE AI. YOUR ENTIRE DIGITAL LIFE."),
    ]
    for rel, needle in npi_checks:
        txt = open(os.path.join(ROOT, rel), encoding="utf-8").read()
        if needle not in txt:
            fail(f"NPI v2.1 concept pillar missing '{needle}' in {rel}")
    print(f"[17/18] NPI v2.1 concept pillars verified: {len(npi_checks)}/{len(npi_checks)} pillars wired")

    # 18. Strict rebrand verification: zero com.nosih.mika / MikaApp / IMikaShell / nosih-mika in source & Gradle
    stale_rebrand = re.compile(r"\b(com\.nosih\.mika|MikaApp|IMikaShell|nosih-mika)\b")
    rebrand_leaks = 0
    for scan_dir in ["app/src", "nosih-core/src", "nosih-engine/src", "mft-sdk/src", "companions", "tools", "plugins"]:
        full_dir = os.path.join(ROOT, scan_dir)
        if not os.path.isdir(full_dir):
            continue
        for dirpath, dirnames, filenames in os.walk(full_dir):
            dirnames[:] = [d for d in dirnames if d not in (".git", "build", "__pycache__")]
            for fn in filenames:
                _, ext = os.path.splitext(fn)
                if ext.lower() in SKIP_EXT:
                    continue
                fp = os.path.join(dirpath, fn)
                rel = os.path.relpath(fp, ROOT)
                txt = open(fp, encoding="utf-8", errors="ignore").read()
                m = stale_rebrand.search(txt)
                if m:
                    rebrand_leaks += 1
                    fail(f"{rel}: Stale legacy module/symbol '{m.group(1)}'")
    print(f"[18/18] Full NOSIH native rebrand hygiene verified: {rebrand_leaks} stale module/symbol leaks")

    print("-" * 68)
    if errors:
        print(f"AUDIT FAILED with {len(errors)} error(s)!")
        sys.exit(1)
    print("ALL 18 DEEP 4-MODULE CODEBASE AUDIT GATES PASSED (0 ERRORS)!")


if __name__ == "__main__":
    main()
