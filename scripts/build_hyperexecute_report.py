#!/usr/bin/env python3
"""Merge HyperExecute per-task Cucumber JSON artifacts into one step-level Cucumber JSON report.

Usage:
    python3 scripts/build_hyperexecute_report.py [artifacts_dir] [output.json] [job_id]

TestRunner writes one report per tag run and browser:
    target/cucumber-reports/CucumberTestReport__<tag>__<browser>__<version>__<platform>.json
HyperExecute uploads them under these names (with uploadArtefacts path target/cucumber-reports/*.json);
if a task-ID suffix such as -HYPW-1350616-...OIY is present, it is used for the OS and a @task-<id> tag.

Every scenario is copied with its real steps, durations, hooks and errors. Each one is renamed
"<scenario> [<os> | <browser> <version> / <platform>]" and tagged @<os>, @<browser> and
@task-<id>, so runs on different browsers stay distinct.
"""
import glob
import json
import os
import re
import sys

ART = sys.argv[1] if len(sys.argv) > 1 else "artifacts"
OUT = sys.argv[2] if len(sys.argv) > 2 else "reports/hyperexecute_cucumber.json"
JOB = sys.argv[3] if len(sys.argv) > 3 else ""
OS_OF = {"HYPL": "linux", "HYPW": "win", "HYPM": "mac"}
NAME = re.compile(r"CucumberTestReport__(?P<tag>[^_]+)__(?P<browser>[^_]+)__(?P<version>[^_]+)"
                  r"__(?P<platform>.+?)(?:-(?P<task>HYP[A-Z]-[\w-]+))?\.json$")


def os_name(task, platform):
    if task and task[:4] in OS_OF:
        return OS_OF[task[:4]]
    return "win" if "windows" in platform else "mac" if ("mac" in platform) else "linux"


def slug(s):
    return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")


files = sorted(glob.glob(f"{ART}/**/CucumberTestReport__*.json", recursive=True))
if not files:
    sys.exit(f"No CucumberTestReport__*.json files under {ART}/")

features, stats = {}, {"passed": 0, "failed": 0, "steps": 0}
for path in files:
    m = NAME.search(os.path.basename(path))
    if not m:
        print(f"skipping unrecognised file name: {path}", file=sys.stderr)
        continue
    task = m["task"]
    osn = os_name(m["task"], m["platform"])
    browser = f"{m['browser']} {m['version']} / {m['platform']}"
    for feat in json.load(open(path)):
        tgt = features.setdefault(feat["uri"], {k: v for k, v in feat.items() if k != "elements"} | {"elements": []})
        stem = slug(os.path.basename(feat["uri"]).rsplit(".", 1)[0])
        for el in feat["elements"]:
            if el.get("type") == "background":
                tgt["elements"].append(el)
                continue
            el["name"] = f"{el['name']} [{osn} | {browser}]"
            el["id"] = ";".join(x for x in (stem, el["id"], task and task.lower(), slug(browser)) if x)
            el["tags"] = el.get("tags", []) + [{"name": t, "line": 0} for t in
                                               (f"@{osn}", f"@{m['browser']}") + ((f"@task-{task}",) if task else ())]
            tgt["elements"].append(el)
            results = [s["result"]["status"] for s in el["steps"]] + \
                      [h["result"]["status"] for h in el.get("before", []) + el.get("after", [])]
            stats["passed" if all(r == "passed" for r in results) else "failed"] += 1
            stats["steps"] += len(el["steps"])

report = list(features.values())
if JOB:
    for f in report:
        f["description"] = f"HyperExecute job {JOB}: https://hyperexecute.lambdatest.com/hyperexecute/task?jobId={JOB}"
os.makedirs(os.path.dirname(OUT) or ".", exist_ok=True)
json.dump(report, open(OUT, "w"), indent=2)
print(f"{OUT}: {len(files)} report files, {stats['passed'] + stats['failed']} scenario runs "
      f"({stats['passed']} passed, {stats['failed']} failed), {stats['steps']} steps")
