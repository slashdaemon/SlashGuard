#!/usr/bin/env python3
"""Upload the seven SlashGuard jars to Modrinth or CurseForge, one store version per jar.

Run by .github/workflows/publish.yml on a GitHub-hosted runner (CurseForge uploads never go out from
the home connection). Standard library only, so the release path pulls in no third-party packages.

    python scripts/publish.py --store modrinth   --version 1.2.0 --jars dist --dry-run
    python scripts/publish.py --store curseforge --version 1.2.0 --jars dist --only fabric-1.21.2-1.21.8

Tokens come from MODRINTH_TOKEN / CURSEFORGE_TOKEN. A dry run still calls the read-only endpoints
(project lookup, CurseForge's version catalog), so it checks the token and every tag before anything
is uploaded. The changelog is the "## [<version>]" section of CHANGELOG.md.

Modrinth skips a jar whose version already exists. CurseForge has no listing in its upload API, so
the script cannot check there: never upload a jar CurseForge already has (it rejects the copy as a
duplicate and that can cost the project its moderation standing). To resume after a failure, pass
--only with the jars that did not upload.
"""
import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
import uuid
from pathlib import Path

MODRINTH_PROJECT = "slashguard"
CURSEFORGE_PROJECT = 1886691
MODRINTH_API = "https://api.modrinth.com/v2"
CURSEFORGE_API = "https://minecraft.curseforge.com/api"
USER_AGENT = "slashdaemon/slashguard publish script (github.com/slashdaemon/slashguard)"

# Jar range label -> (loader, Minecraft versions it ships for). Must match versions/*/gradle.properties
# and the smoke matrix; widening a range needs a matrix run first (CLAUDE.md).
JARS = {
    "fabric-1.20.5-1.21.1": ("fabric", ["1.20.5", "1.20.6", "1.21", "1.21.1"]),
    "fabric-1.21.2-1.21.8": ("fabric", ["1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8"]),
    "fabric-1.21.9-1.21.11": ("fabric", ["1.21.9", "1.21.10", "1.21.11"]),
    "neoforge-1.20.6-1.21.1": ("neoforge", ["1.20.6", "1.21", "1.21.1"]),
    "neoforge-1.21.2-1.21.11": ("neoforge", ["1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7",
                                             "1.21.8", "1.21.9", "1.21.10", "1.21.11"]),
    # MinecraftForge has no 1.20.5 or 1.21.2 build
    "forge-1.20.6-1.21.1": ("forge", ["1.20.6", "1.21", "1.21.1"]),
    "forge-1.21.3-1.21.11": ("forge", ["1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9",
                                       "1.21.10", "1.21.11"]),
}
LOADER_NAME = {"fabric": "Fabric", "neoforge": "NeoForge", "forge": "Forge"}  # Quilt is untested: not tagged


def request(method, url, headers=None, body=None, content_type=None):
    h = {"User-Agent": USER_AGENT, **(headers or {})}
    if content_type:
        h["Content-Type"] = content_type
    req = urllib.request.Request(url, data=body, headers=h, method=method)
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            return r.status, r.read()
    except urllib.error.HTTPError as e:
        return e.code, e.read()


def multipart(parts):
    """parts: list of (field name, filename or None, content type, bytes)."""
    boundary = uuid.uuid4().hex
    out = bytearray()
    for name, filename, ctype, data in parts:
        out += f"--{boundary}\r\n".encode()
        disp = f'form-data; name="{name}"' + (f'; filename="{filename}"' if filename else "")
        out += f"Content-Disposition: {disp}\r\nContent-Type: {ctype}\r\n\r\n".encode()
        out += data + b"\r\n"
    out += f"--{boundary}--\r\n".encode()
    return bytes(out), f"multipart/form-data; boundary={boundary}"


def changelog_section(version):
    text = Path(__file__).resolve().parent.parent.joinpath("CHANGELOG.md").read_text(encoding="utf-8")
    m = re.search(rf"^## \[{re.escape(version)}\][^\n]*\n(.*?)(?=^## |\Z)", text, re.M | re.S)
    if not m or not m.group(1).strip():
        sys.exit(f"ERR: no '## [{version}]' section in CHANGELOG.md")
    return m.group(1).strip()


def find_jars(jar_dir, version, only):
    jars = {}
    for label in JARS:
        if only and label not in only:
            continue
        p = Path(jar_dir) / f"slashguard-{version}-{label}.jar"
        if not p.is_file():
            sys.exit(f"ERR: missing {p}")
        jars[label] = p
    unknown = set(only or []) - set(JARS)
    if unknown:
        sys.exit(f"ERR: unknown jar label(s) {sorted(unknown)}; expected {list(JARS)}")
    return jars


def modrinth(jars, version, changelog, token, dry):
    auth = {"Authorization": token}
    st, body = request("GET", f"{MODRINTH_API}/project/{MODRINTH_PROJECT}", auth)
    if st != 200:
        sys.exit(f"ERR: Modrinth project lookup {st}: {body.decode(errors='replace')}")
    project_id = json.loads(body)["id"]
    st, body = request("GET", f"{MODRINTH_API}/project/{MODRINTH_PROJECT}/version", auth)
    if st != 200:
        sys.exit(f"ERR: Modrinth version list {st}: {body.decode(errors='replace')}")
    existing = {v["version_number"] for v in json.loads(body)}
    st, body = request("GET", f"{MODRINTH_API}/tag/game_version")
    known = {v["version"] for v in json.loads(body)} if st == 200 else set()
    rc = 0
    for label, path in jars.items():
        loader, mc = JARS[label]
        number = f"{version}+{label}"
        print(f"\n== Modrinth {number}")
        missing = [v for v in mc if known and v not in known]
        if missing:
            print(f"  ERR: Modrinth does not know game versions {missing}")
            rc = 1
            continue
        if number in existing:
            print("  SKIP: already on Modrinth")
            continue
        lo, hi = label.split("-", 1)[1].split("-")
        meta = {
            "name": f"SlashGuard {version} ({LOADER_NAME[loader]} {lo}–{hi})",
            "version_number": number,
            "changelog": changelog,
            "dependencies": [],
            "game_versions": mc,
            "version_type": "release",
            "loaders": [loader],
            "featured": True,
            "project_id": project_id,
            "file_parts": [path.name],
            "primary_file": path.name,
        }
        print(json.dumps({k: v for k, v in meta.items() if k != "changelog"}, indent=2))
        if dry:
            continue
        data, ctype = multipart([("data", None, "application/json", json.dumps(meta).encode()),
                                 (path.name, path.name, "application/java-archive", path.read_bytes())])
        st, body = request("POST", f"{MODRINTH_API}/version", auth, data, ctype)
        if st >= 400:
            print(f"  ERR: Modrinth {st}: {body.decode(errors='replace')}")
            rc = 1
        else:
            print(f"  OK id={json.loads(body)['id']}")
    return rc


def curseforge(jars, version, changelog, token, dry):
    auth = {"X-Api-Token": token}
    st, body = request("GET", f"{CURSEFORGE_API}/game/version-types", auth)
    if st != 200:
        sys.exit(f"ERR: CurseForge version types {st}: {body.decode(errors='replace')}")
    types = {t["slug"]: t["id"] for t in json.loads(body)}
    st, body = request("GET", f"{CURSEFORGE_API}/game/versions", auth)
    if st != 200:
        sys.exit(f"ERR: CurseForge game versions {st}: {body.decode(errors='replace')}")
    catalog = {(v["gameVersionTypeID"], v["name"]): v["id"] for v in json.loads(body)}

    def tag_id(name):
        if name in ("Fabric", "NeoForge", "Forge"):
            slug = "modloader"
        elif name == "Client":
            slug = "environment"
        elif name.startswith("Java "):
            slug = "java"
        else:
            major, minor = name.split(".")[:2]
            slug = f"minecraft-{major}-{minor}"
        return catalog.get((types.get(slug), name))

    rc = 0
    for label, path in jars.items():
        loader, mc = JARS[label]
        names = [*mc, LOADER_NAME[loader], "Java 21", "Client"]
        ids = {n: tag_id(n) for n in names}
        print(f"\n== CurseForge {path.name}")
        missing = [n for n, i in ids.items() if i is None]
        if missing:
            print(f"  ERR: CurseForge catalog has no tag for {missing}")
            rc = 1
            continue
        meta = {
            "changelog": changelog,
            "changelogType": "markdown",
            "displayName": path.name,
            "gameVersions": list(ids.values()),
            "releaseType": "release",
        }
        print(json.dumps({**{k: v for k, v in meta.items() if k != "changelog"}, "tags": names}, indent=2))
        if dry:
            continue
        data, ctype = multipart([("metadata", None, "application/json", json.dumps(meta).encode()),
                                 ("file", path.name, "application/java-archive", path.read_bytes())])
        st, body = request("POST", f"{CURSEFORGE_API}/projects/{CURSEFORGE_PROJECT}/upload-file", auth, data, ctype)
        if st >= 400:
            print(f"  ERR: CurseForge {st}: {body.decode(errors='replace')}")
            rc = 1
        else:
            print(f"  OK fileID={json.loads(body).get('id')}")
    return rc


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--store", required=True, choices=["modrinth", "curseforge"])
    ap.add_argument("--version", required=True)
    ap.add_argument("--jars", required=True, help="directory holding the seven release jars")
    ap.add_argument("--only", default="", help="comma-separated jar labels, e.g. fabric-1.21.2-1.21.8")
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args()
    only = [s for s in a.only.split(",") if s]
    jars = find_jars(a.jars, a.version, only)
    changelog = changelog_section(a.version)
    var = "MODRINTH_TOKEN" if a.store == "modrinth" else "CURSEFORGE_TOKEN"
    token = os.environ.get(var)
    if not token:
        sys.exit(f"ERR: {var} is not set")
    print(f"{a.store}: {len(jars)} jar(s), version {a.version}{' (DRY RUN)' if a.dry_run else ''}")
    fn = modrinth if a.store == "modrinth" else curseforge
    return fn(jars, a.version, changelog, token, a.dry_run)


if __name__ == "__main__":
    sys.exit(main())
