#!/usr/bin/env python3
#
# Copyright (C) 2026 DevEmperor (Dictate)
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
"""Checks models/on-device-models.json, the catalog every installed app fetches (#549).

Run it before every change of the file is pushed, and once a month (see docs/on-device-models.md):

  1. against the file as it was in git: no model may vanish, change its engine or the names of its files, since
     somebody has it on their phone, and a changed file needs a higher revision to be fetched at all;
  2. against the addresses: each has to answer with a file of the stated size and checksum;
  3. against the sources: which of them have a newer file, and which files we do not list yet.

Downloads nothing but files under 4 MB whose checksum no server tells. Ends with 1 if something has to be fixed;
what is new at a source is only reported.

  tools/check_on_device_models.py [--against <git revision>] [--offline]
"""

import argparse
import hashlib
import json
import re
import subprocess
import sys
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CATALOG = "models/on-device-models.json"
RELEASE = re.compile(r"https://github\.com/([^/]+/[^/]+)/releases/download/([^/]+)/(.+)")
HUGGING_FACE = re.compile(r"https://huggingface\.co/([^/]+/[^/]+)/resolve/([^/]+)/(.+)")
SMALL = 4_000_000

# Left out on purpose: Telegram's own list of the packs does not have this one either.
IGNORED = {"models/en-fa.tzf.gz"}


class StayPut(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def request(url, method="GET", follow=True):
    opener = urllib.request.build_opener(*([] if follow else [StayPut]))
    try:
        return opener.open(urllib.request.Request(url, method=method, headers={"User-Agent": "catalog-check"}), timeout=60)
    except urllib.error.HTTPError as error:
        if not follow and 300 <= error.code < 400:
            return error
        raise


def get_json(url):
    with request(url) as response:
        return json.load(response)


def files_of(catalog):
    """Every file with the models that use it."""
    for name, file in catalog["shared"].items():
        yield f"shared {name}", file
    for model in catalog["models"]:
        for file in model["files"]:
            yield model["id"], file


def names_of(model, catalog):
    return sorted([f["as"] for f in model["files"]] + [catalog["shared"][u]["as"] for u in model.get("uses", [])])


def against_git(catalog, revision):
    shown = subprocess.run(["git", "show", f"{revision}:{CATALOG}"], cwd=ROOT, capture_output=True, text=True)
    if shown.returncode:
        return [], f"{revision} has no catalog yet"
    before = json.loads(shown.stdout)
    problems = []
    if before != catalog and catalog["revision"] <= before["revision"]:
        problems.append(f"changed, but the revision is still {catalog['revision']}: no app would fetch it")
    now = {model["id"]: model for model in catalog["models"]}
    for model in before["models"]:
        after = now.get(model["id"])
        if after is None:
            problems.append(f"{model['id']} is gone; keep it and point replacedBy at the new one")
        elif after["engine"] != model["engine"] or names_of(after, catalog) != names_of(model, before):
            problems.append(f"{model['id']} became a different kind of model; give it a new id and use replacedBy")
    return problems, f"compared with {revision}, revision {before['revision']} -> {catalog['revision']}"


class Sources:
    """What the servers say about their files, each of them asked once."""

    def __init__(self, urls):
        self.releases = {}
        self.trees = {}
        releases = {m.groups()[:2] for m in map(RELEASE.match, urls) if m}
        trees = {(m[1], revision) for m in map(HUGGING_FACE.match, urls) if m for revision in (m[2], "main")}
        with ThreadPoolExecutor(8) as pool:
            self.releases = dict(zip(releases, pool.map(lambda key: self.release(*key), releases)))
            self.trees = dict(zip(trees, pool.map(lambda key: self.tree(*key), trees)))

    @staticmethod
    def release(repository, tag):
        assets, page = {}, 1
        number = get_json(f"https://api.github.com/repos/{repository}/releases/tags/{tag}")["id"]
        while True:
            found = get_json(f"https://api.github.com/repos/{repository}/releases/{number}/assets?per_page=100&page={page}")
            for asset in found:
                digest = (asset.get("digest") or "").removeprefix("sha256:") or None
                assets[asset["name"]] = (asset["size"], digest)
            if len(found) < 100:
                return assets
            page += 1

    @staticmethod
    def tree(repository, revision):
        listed = get_json(f"https://huggingface.co/api/models/{repository}/tree/{revision}?recursive=true")
        return {f["path"]: (f["size"], f.get("lfs", {}).get("oid")) for f in listed if f["type"] == "file"}

    def look_up(self, url):
        """Size and checksum of the file at [url]; the checksum is None where the server does not tell."""
        if match := RELEASE.match(url):
            return self.releases[match.groups()[:2]].get(match[3])
        if match := HUGGING_FACE.match(url):
            return self.trees[(match[1], match[2])].get(match[3])
        with request(url, method="HEAD") as response:
            return int(response.headers["Content-Length"]), None


def check_file(job):
    sources, owner, file, url = job
    try:
        found = sources.look_up(url)
        if found is None:
            return f"{owner}: {url} does not exist"
        size, checksum = found
        if checksum is None and size <= SMALL:
            with request(url) as response:
                checksum = hashlib.sha256(response.read()).hexdigest()
        else:
            # listed is not yet served
            request(url, method="HEAD", follow=False).close()
        if size != file["size"]:
            return f"{owner}: {url} has {size} bytes, not {file['size']}"
        if checksum not in (None, file["sha256"]):
            return f"{owner}: {url} has the checksum {checksum}"
        if checksum is None:
            return f"?{owner}: {url} could only be compared by its size"
    except Exception as error:
        return f"{owner}: {url} failed: {error}"
    return None


def news(catalog, sources):
    """What the sources on Hugging Face have that the catalog does not."""
    found = []
    listed = {}
    for owner, file in files_of(catalog):
        if match := HUGGING_FACE.match(file["url"]):
            listed.setdefault(match[1], set()).add(match[3])
            latest = sources.trees[(match[1], "main")].get(match[3])
            pinned = sources.trees[(match[1], match[2])].get(match[3])
            if latest is None:
                found.append(f"{owner}: {match[3]} is no longer in {match[1]}")
            elif latest != pinned:
                found.append(f"{owner}: {match[1]} has a newer {match[3]}")
    for repository, paths in listed.items():
        endings = {re.sub(r"^[^.]*", "", path.rsplit("/", 1)[-1]) for path in paths if "token" not in path}
        known = {path.rsplit("/", 1)[0] for path in paths}
        for path in sources.trees[(repository, "main")]:
            folder, _, name = path.rpartition("/")
            if path not in paths | IGNORED and folder in known and re.sub(r"^[^.]*", "", name) in endings:
                found.append(f"{repository} also has {path}")
    return found


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--against", default="origin/main", help="the version phones have now (%(default)s)")
    parser.add_argument("--offline", action="store_true", help="only compare with git")
    options = parser.parse_args()

    catalog = json.loads((ROOT / CATALOG).read_text())
    problems, told = against_git(catalog, options.against)
    print(f"{len(catalog['models'])} models, {told}")

    if not options.offline:
        files = list(files_of(catalog))
        jobs = [(owner, file, url) for owner, file in files for url in (file["url"], file.get("mirror")) if url]
        sources = Sources([url for _, _, url in jobs])
        with ThreadPoolExecutor(12) as pool:
            results = [r for r in pool.map(check_file, [(sources, *job) for job in jobs]) if r]
        problems += [r for r in results if not r.startswith("?")]
        print(f"{len(jobs)} addresses asked")
        for line in results:
            if line.startswith("?"):
                print("  note:", line[1:])
        for line in news(catalog, sources):
            print("  new:", line)

    for line in problems:
        print("  WRONG:", line)
    print("has to be fixed" if problems else "all good")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
