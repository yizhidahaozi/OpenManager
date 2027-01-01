#!/usr/bin/env python3
"""Derive the fork version from upstream's app/build.gradle.

Rule: fork version = upstream version + ".1" (or ".2", ... if upstream already
uses a dotted suffix), fork versionCode = upstream versionCode + 1. Rewrites
fork app/build.gradle defaults, the V2075 version-guard test assertions and the
FORK_NOTES.md heading so CI and the release job stay consistent.

Usage: python3 scripts/fork_version.py [path/to/upstream_build.gradle]
Without an argument it re-asserts the current fork version everywhere.
"""
import io
import re
import sys

FORK_GRADLE = "app/build.gradle"
FORK_TEST = "app/src/test/java/me/zhanghai/android/files/filelist/V2075StabilityAndSplitInstallTest.kt"
FORK_NOTES = "FORK_NOTES.md"
UPSTREAM_NAME = None


def read(path):
    with io.open(path, encoding="utf-8") as f:
        return f.read()


def write(path, content):
    with io.open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(content)


def upstream_version(text):
    code = re.search(r"versionCode[^\n]*?:\s*(\d+)", text)
    name = re.search(r"versionName[^\n]*?:\s*'([^']+)'", text)
    if not code or not name:
        raise SystemExit("Cannot parse upstream versionCode/versionName")
    return int(code.group(1)), name.group(1).strip()


def derive(upstream_code, upstream_name):
    """3.8.44 (283) -> 3.8.44.1 (284); 3.8.44.1 -> 3.8.44.2, etc.

    A name counts as already fork-suffixed only when it has 4+ segments and a
    single-digit final segment (e.g. 3.8.44.1); anything else gets ".1" appended.
    """
    parts = upstream_name.split(".")
    if len(parts) >= 4 and len(parts[-1]) == 1 and parts[-1].isdigit():
        new_name = ".".join(parts[:-1]) + ".%d" % (int(parts[-1]) + 1)
    else:
        new_name = upstream_name + ".1"
    return upstream_code + 1, new_name


def main():
    global UPSTREAM_NAME
    if len(sys.argv) > 1:
        up_code, up_name = upstream_version(read(sys.argv[1]))
        new_code, new_name = derive(up_code, up_name)
        UPSTREAM_NAME = up_name
        print("Upstream: %s (%d) -> Fork: %s (%d)" % (up_name, up_code, new_name, new_code))
    else:
        fork = read(FORK_GRADLE)
        m = re.search(r"versionCode[^\n]*?:\s*(\d+)", fork)
        n = re.search(r"versionName[^\n]*?:\s*'([^']+)'", fork)
        if not m or not n:
            raise SystemExit("Cannot parse current fork version")
        new_code, new_name = int(m.group(1)), n.group(1).strip()
        # old version for the guard test: current fork minus its fork suffix
        mm = re.match(r"^(\d+(?:\.\d+)*)\.\d+$", new_name)
        UPSTREAM_NAME = mm.group(1) if mm else new_name
        print("Re-asserting fork version: %s (%d)" % (new_name, new_code))

    gradle = read(FORK_GRADLE)
    gradle = re.sub(r"(versionCode[^\n]*?:\s*)\d+", r"\g<1>%d" % new_code, gradle, count=1)
    gradle = re.sub(r"(versionName[^\n]*?:\s*)'[^']+'", r"\g<1>'%s'" % new_name, gradle, count=1)
    write(FORK_GRADLE, gradle)

    test = read(FORK_TEST)
    test = re.sub(r'(must default to versionCode )\d+', r"\g<1>%d" % new_code, test)
    test = re.sub(r'(buildGradle\.contains\(": )\d+(")', r"\g<1>%d\g<2>" % new_code, test)
    test = re.sub(r"(must default to versionName ')[^']+(')",
                  r"\g<1>%s\g<2>" % new_name.replace("\\", "\\\\"), test)
    test = re.sub(r"(buildGradle\.contains\(\": ')[^']+('\))",
                  r"\g<1>%s\g<2>" % new_name.replace("\\", "\\\\"), test)
    test = re.sub(r'UpdateChecker\.isVersionNewer\("[0-9.]+", "[0-9.]+"\)',
                  'UpdateChecker.isVersionNewer("%s", "%s")' % (new_name, UPSTREAM_NAME), test)
    write(FORK_TEST, test)

    try:
        notes = read(FORK_NOTES)
        notes = re.sub(r"^# OpenManager v[0-9.]+:", "# OpenManager v%s:" % new_name, notes, count=1)
        notes = re.sub(r"- versionCode \d+, versionName [0-9.]+ ",
                       "- versionCode %d, versionName %s " % (new_code, new_name), notes, count=1)
        write(FORK_NOTES, notes)
    except FileNotFoundError:
        pass

    print("OK: version %s (code %d) asserted in build.gradle, guard test and FORK_NOTES.md" % (new_name, new_code))


if __name__ == "__main__":
    main()
