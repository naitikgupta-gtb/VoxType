#!/usr/bin/env python3
"""Rebrand a pristine copy of an upstream dictation app into your own project.

Usage:
    python3 rebrand.py --brand brand.json --upstream-config upstream.json \
                       --src /path/to/upstream --dst /path/to/project

Two configuration files, kept apart on purpose:

  --brand            your identity only: name, bundle id, domain, repo, author.
                     This file ships with the project (see tools/brand.json).
  --upstream-config  the identity being replaced. This file stays OUT of the
                     deliverable; it exists so the scrub is reproducible.

The script never edits the upstream tree. It copies it, renames every file and
folder that carries the old product name, then rewrites the brand strings in
every text file (sources, plist, Makefile, Cargo manifest, desktop entry,
website, docs, workflows). Binary assets (images, fonts, icns) are copied
untouched.

Because it always starts from a pristine copy, it is safe to re-run: change
brand.json, run again, get a fresh project.
"""

from __future__ import annotations

import argparse
import json
import re
import shutil
import sys
from pathlib import Path

TEXT_SUFFIXES = {
    ".swift", ".py", ".rs", ".html", ".js", ".mjs", ".css", ".toml",
    ".plist", ".entitlements", ".md", ".yml", ".yaml", ".json", ".txt",
    ".ps1", ".sh", ".desktop", ".conf", ".xml", ".svg", ".lock",
    ".dockerignore", ".properties", ".cfg", ".ini", ".webmanifest",
}
TEXT_FILENAMES = {
    "Makefile", "Dockerfile", "LICENSE", "CODEOWNERS", "robots.txt",
    ".gitignore", ".dockerignore", ".gitattributes", ".editorconfig",
}
BINARY_SUFFIXES = {
    ".png", ".jpg", ".jpeg", ".gif", ".webp", ".bmp", ".tif", ".tiff",
    ".icns", ".ico", ".ttf", ".otf", ".woff", ".woff2", ".zip", ".pdf",
    ".mp3", ".mp4", ".wav", ".m4a", ".ogg", ".ds_store",
}


def is_text_file(path: Path) -> bool:
    if path.name in TEXT_FILENAMES:
        return True
    return path.suffix.lower() in TEXT_SUFFIXES


def replacement_pairs(brand: dict, up: dict) -> list[tuple[str, str]]:
    """Ordered from most specific to least specific to avoid double substitution."""
    up_name = up["name"]
    up_lower = up["name_lower"]
    app = brand["app_name"]
    app_lower = brand["app_name_lower"]
    up_owner = up["repo"].rstrip("/").split("/")[-2]
    new_owner = brand["repo_url"].rstrip("/").split("/")[-2]
    up_repo = up["repo"].rstrip("/").split("/")[-1]
    new_repo = brand["repo_url"].rstrip("/").split("/")[-1]
    return [
        (up["repo"], brand["repo_url"]),
        (up["repo"].removeprefix("https://"), brand["repo_url"].removeprefix("https://")),
        # GitHub API paths and avatar URLs use the owner handle, not the full URL.
        (f"api.github.com/repos/{up_owner}/{up_repo}", f"api.github.com/repos/{new_owner}/{new_repo}"),
        (f"github.com/{up_owner}.png", f"github.com/{new_owner}.png"),
        (f"so.{up_lower}.dev", brand["bundle_id"]),
        (f"so.{up_lower}.linux", f"{brand['reverse_domain']}.linux"),
        (f"so.{up_lower}", brand["reverse_domain"]),
        (f"https://{up['domain']}", f"https://{brand['domain']}"),
        (up["domain"], brand["domain"]),
        (f"{up_name} Dev", f"{app} Dev"),
        (up_name.upper(), app.upper()),
        (up_name, app),
        (up_lower, app_lower),
        # Any surviving bare owner handle (labels, star-history URLs).
        (up_owner, new_owner),
    ]


def regex_rules(brand: dict) -> list[tuple[re.Pattern[str], str]]:
    """Patterns a plain substring replace cannot express."""
    app_lower = brand["app_name_lower"]
    new_owner = brand["repo_url"].rstrip("/").split("/")[-2]
    new_repo = brand["repo_url"].rstrip("/").split("/")[-1]
    return [
        # Any surviving "github.com/<someone>/<app>" belongs to this project.
        (
            re.compile(r"github\.com/[A-Za-z0-9_.-]+/" + re.escape(app_lower) + r"(?![A-Za-z0-9_.-])"),
            f"github.com/{new_owner}/{new_repo}",
        ),
    ]


def rename_paths(root: Path, pairs: list[tuple[str, str]]) -> int:
    """Rename files and directories whose names contain the old brand."""
    renamed = 0
    paths = sorted(root.rglob("*"), key=lambda p: len(p.parts), reverse=True)
    for path in paths:
        new_name = path.name
        for old, new in pairs:
            if old in new_name:
                new_name = new_name.replace(old, new)
        if new_name != path.name:
            target = path.with_name(new_name)
            if target.exists():
                raise SystemExit(f"rename collision: {path} -> {target}")
            path.rename(target)
            renamed += 1
    return renamed


def rewrite_text(root: Path, pairs: list[tuple[str, str]], patterns=None) -> tuple[int, int]:
    changed = 0
    scanned = 0
    for path in sorted(root.rglob("*")):
        if not path.is_file() or not is_text_file(path):
            continue
        try:
            text = path.read_text(encoding="utf-8")
        except (UnicodeDecodeError, OSError):
            continue
        scanned += 1
        new_text = text
        for old, new in pairs:
            if old in new_text:
                new_text = new_text.replace(old, new)
        for pattern, new in patterns or []:
            new_text = pattern.sub(new, new_text)
        if new_text != text:
            path.write_text(new_text, encoding="utf-8")
            changed += 1
    return changed, scanned


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--brand", required=True, help="path to your identity brand.json")
    parser.add_argument("--upstream-config", required=True, help="path to the upstream identity json")
    parser.add_argument("--src", required=True, help="pristine upstream checkout")
    parser.add_argument("--dst", required=True, help="output project directory")
    parser.add_argument("--force", action="store_true", help="overwrite an existing output directory")
    args = parser.parse_args()

    brand = json.loads(Path(args.brand).read_text(encoding="utf-8"))
    up = json.loads(Path(args.upstream_config).read_text(encoding="utf-8"))
    src = Path(args.src).resolve()
    dst = Path(args.dst).resolve()

    if not src.is_dir():
        raise SystemExit(f"upstream not found: {src}")
    if dst.exists():
        if not args.force:
            raise SystemExit(f"output exists (use --force): {dst}")
        shutil.rmtree(dst)

    shutil.copytree(src, dst, ignore=shutil.ignore_patterns(".git"))
    pairs = replacement_pairs(brand, up)
    renamed = rename_paths(dst, pairs)
    changed, scanned = rewrite_text(dst, pairs, regex_rules(brand))

    print(f"brand      {brand['app_name']} ({brand['bundle_id']})")
    print(f"output     {dst}")
    print(f"paths      {renamed} renamed")
    print(f"text       {changed} of {scanned} files rewritten")
    return 0


if __name__ == "__main__":
    sys.exit(main())
