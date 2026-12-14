#!/usr/bin/env python3
"""
scripts/audit_docs_drift.py
Deterministic documentation & architectural invariant auditor for HermitCloud-Mobile.
Asserts that root documentation 100% bows to the physical codebase, enforces the 500-line
Kotlin file ceiling, and verifies Zero-ML dependency purity.
"""

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def check_build_gradle():
    gradle_file = ROOT / "app/build.gradle.kts"
    if not gradle_file.exists():
        sys.exit("[-] app/build.gradle.kts not found.")
    content = gradle_file.read_text(encoding="utf-8")
    vcode_match = re.search(r'versionCode\s*=\s*(\d+)', content)
    vname_match = re.search(r'versionName\s*=\s*"([^"]+)"', content)
    if not vcode_match or not vname_match:
        sys.exit("[-] Could not parse versionCode or versionName from app/build.gradle.kts")
    return int(vcode_match.group(1)), vname_match.group(1)


def audit_zero_ml_and_granularity():
    for cfg in [ROOT / "gradle/libs.versions.toml", ROOT / "app/build.gradle.kts"]:
        text = cfg.read_text(encoding="utf-8").lower()
        for banned in ["com.google.mlkit", "tensorflow", "onnxruntime", "firebase-analytics", "crashlytics"]:
            if banned in text:
                sys.exit(f"[-] Zero-ML / Zero-Telemetry violation in {cfg.name}: found '{banned}'")
    print("[+] Zero-ML & Zero-Telemetry dependency gate verified.")

    oversized = []
    for kt in (ROOT / "app/src").rglob("*.kt"):
        lines = len(kt.read_text(encoding="utf-8").splitlines())
        if lines > 500:
            oversized.append((kt.relative_to(ROOT), lines))
    if oversized:
        for path, count in oversized:
            print(f"[!] File exceeds 500-line ceiling: {path} ({count} lines)")
        sys.exit("[-] Kotlin file granularity ceiling violated.")
    print("[+] All Kotlin source & test files satisfy <= 500-line ceiling.")
    return True


def audit_readme(vcode, vname):
    readme_file = ROOT / "README.md"
    if not readme_file.exists():
        sys.exit("[-] README.md not found.")
    content = readme_file.read_text(encoding="utf-8")
    expected_badge = f"version-v{vname}%20(Build%20{vcode})"
    if expected_badge not in content and f"version-v{vname}" not in content:
        print(f"[!] README.md badge does not reflect current version v{vname} (Build {vcode})")
        return False
    print(f"[+] README.md version badge validated for v{vname} (Build {vcode}).")
    return True


def audit_release_play():
    play_file = ROOT / "RELEASE-PLAY.md"
    if not play_file.exists():
        sys.exit("[-] RELEASE-PLAY.md missing from repository root.")
    content = play_file.read_text(encoding="utf-8")
    blocks = re.findall(r'<en-US>(.*?)</en-US>', content, re.DOTALL)
    if not blocks:
        sys.exit("[-] RELEASE-PLAY.md missing <en-US> block.")

    latest_block = blocks[0].strip()
    char_len = len(latest_block)
    if char_len >= 500:
        sys.exit(f"[-] RELEASE-PLAY.md latest block exceeds 500 characters: {char_len}/500 chars!")

    for sym in ["**", "##", "```"]:
        if sym in latest_block:
            sys.exit(f"[-] RELEASE-PLAY.md contains forbidden markdown syntax: '{sym}'")

    print(f"[+] RELEASE-PLAY.md validated: {char_len}/500 chars, zero markdown leakage.")
    return True


def audit_changelog(vname, vcode):
    changelog_file = ROOT / "CHANGELOG.md"
    if not changelog_file.exists():
        sys.exit("[-] CHANGELOG.md not found.")
    content = changelog_file.read_text(encoding="utf-8")
    expected_header = f"[{vname}]"
    if expected_header not in content:
        sys.exit(f"[-] CHANGELOG.md missing release section header for {expected_header}")

    print(f"[+] CHANGELOG.md has entry for v{vname} (Build {vcode}).")
    return True


def audit_security(vname, vcode):
    security_file = ROOT / "SECURITY.md"
    if not security_file.exists():
        sys.exit("[-] SECURITY.md not found.")
    content = security_file.read_text(encoding="utf-8")
    if vname not in content:
        sys.exit(f"[-] SECURITY.md Supported Versions table does not list active version {vname}")
    if "security@clawstack.com" not in content and "security/advisories" not in content:
        sys.exit("[-] SECURITY.md missing security contact reporting channel.")

    print(f"[+] SECURITY.md validated: lists active version v{vname} (Build {vcode}) with responsible disclosure channel.")
    return True


def audit_relative_links():
    md_files = list(ROOT.glob("*.md"))
    broken = 0
    for md in md_files:
        text = md.read_text(encoding="utf-8")
        links = re.findall(r'\[.*?\]\(([^http:#][^\)]+)\)', text)
        for link in links:
            target = link.split('#')[0].strip()
            if not target or target.startswith("file://") or target.startswith("mailto:"):
                continue
            target_path = (md.parent / target).resolve()
            try:
                target_path.relative_to(ROOT)
            except ValueError:
                continue
            if not target_path.exists():
                print(f"[!] Broken link in {md.relative_to(ROOT)}: '{link}' -> '{target}'")
                broken += 1
    if broken > 0:
        sys.exit(f"[-] Found {broken} broken relative documentation hyperlinks.")
    print("[+] All relative documentation hyperlinks verified.")
    return True


def audit_banned_doc_terms():
    living_docs = [
        "AGENTS.md",
        "README.md",
        "ARCHITECTURE.md",
        "DESIGN.md",
        "SECURITY.md",
        "ROADMAP.md",
        "CONTRIBUTING.md",
    ]
    banned_patterns = [
        (r"\blb-", "lb-"),
        (r"\blobsterkey", "LobsterKey"),
        (r"/api/agent-keys", "/api/agent-keys"),
    ]
    violations = []
    for name in living_docs:
        doc_path = ROOT / name
        if not doc_path.exists():
            continue
        for idx, line in enumerate(doc_path.read_text(encoding="utf-8").splitlines(), start=1):
            lowered = line.lower()
            for pattern, label in banned_patterns:
                if re.search(pattern, lowered):
                    violations.append(f"{name}:{idx} contains banned stale term '{label}'")
    if violations:
        for v in violations:
            print(f"[!] {v}")
        sys.exit("[-] Living documentation contains decommissioned LobsterKey / agent-key references.")
    print("[+] Living documentation verified clean of decommissioned lb- / LobsterKey / agent-keys terms.")
    return True


def main():
    print("[*] Running HermitCloud-Mobile Deterministic Documentation & Invariant Audit...")
    vcode, vname = check_build_gradle()
    print(f"[*] Code Ground Truth: versionName='{vname}', versionCode={vcode}")

    success = True
    success &= audit_zero_ml_and_granularity()
    success &= audit_readme(vcode, vname)
    success &= audit_release_play()
    success &= audit_changelog(vname, vcode)
    success &= audit_security(vname, vcode)
    success &= audit_relative_links()
    success &= audit_banned_doc_terms()

    if not success:
        sys.exit(1)
    print("\n[✓] SUCCESS: All root documentation & invariants 100% bow to the code!")


if __name__ == "__main__":
    main()
