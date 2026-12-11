import fnmatch
import py_compile
import re
import subprocess
import tempfile
import unittest
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

_FORBIDDEN_PATTERNS = (
    re.compile(r"/Users/[A-Za-z0-9_.-]+/"),
    re.compile(r"/home/[A-Za-z0-9_.-]+/"),
    re.compile(r"/mnt/" + r"wsl/"),
    re.compile(r"Drop" + r"box/"),
    re.compile(r"\b192\.168\.\d+\.\d+\b"),
    re.compile(r"\b10\.\d+\.\d+\.\d+\b"),
    re.compile(r"BEGIN [A-Z ]*PRIVATE KEY"),
)

_BINARY_EXTS = (
    "*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp", "*.pdf", "*.zip",
    "*.tar*", "*.dylib", "*.so", "*.jar", "*.ipa", "*.apk", "*.bin",
    "*.jks", "*.keystore", "*.class", "*.dex",
)
_BINARY_ALLOWLIST = frozenset()
_SKIP_DIRS = {".git", ".envs", "out", "build", "dist", "__pycache__", ".venv"}


def _iter_repo_files():
    if (ROOT / ".git").exists():
        out = subprocess.run(
            ["git", "ls-files"], cwd=ROOT, capture_output=True, text=True, check=True
        ).stdout.splitlines()
        return [rel for rel in out if (ROOT / rel).is_file()]
    files = []
    for p in ROOT.rglob("*"):
        if not p.is_file():
            continue
        rel = p.relative_to(ROOT)
        if any(part in _SKIP_DIRS for part in rel.parts):
            continue
        files.append(rel.as_posix())
    return sorted(files)


class RepoHygieneTests(unittest.TestCase):
    def test_sanitized_repo_files(self):
        hits = []
        for rel in _iter_repo_files():
            p = ROOT / rel
            for idx, line in enumerate(p.read_text(errors="ignore").splitlines(), 1):
                for pat in _FORBIDDEN_PATTERNS:
                    if pat.search(line):
                        hits.append(f"{rel}:{idx}: {pat.pattern}")
        self.assertEqual(hits, [], "Sanitization violation:\n" + "\n".join(hits))

    def test_binary_allowlist(self):
        unexpected = []
        for rel in _iter_repo_files():
            name = Path(rel).name
            if any(fnmatch.fnmatch(name, pat) for pat in _BINARY_EXTS):
                if rel not in _BINARY_ALLOWLIST:
                    unexpected.append(rel)
        self.assertEqual(unexpected, [], f"Unexpected binary files: {unexpected}")

    def test_inject_dex_idempotent(self):
        py_compile.compile(str(ROOT / "inject_dex.py"), doraise=True)
        with tempfile.TemporaryDirectory() as tmp:
            tmp_dir = Path(tmp)
            apk = tmp_dir / "test.apk"
            dex = tmp_dir / "classes.dex"
            dex.write_bytes(b"dex\n035\x00dummy")
            with zipfile.ZipFile(apk, "w") as zf:
                zf.writestr("AndroidManifest.xml", b"manifest")
            subprocess.run(
                ["python3", str(ROOT / "inject_dex.py"), str(apk), str(dex)],
                check=True,
            )
            subprocess.run(
                ["python3", str(ROOT / "inject_dex.py"), str(apk), str(dex)],
                check=True,
            )
            with zipfile.ZipFile(apk, "r") as zf:
                names = zf.namelist()
                self.assertEqual(names.count("classes.dex"), 1)
                self.assertEqual(zf.read("classes.dex"), b"dex\n035\x00dummy")


if __name__ == "__main__":
    unittest.main()
