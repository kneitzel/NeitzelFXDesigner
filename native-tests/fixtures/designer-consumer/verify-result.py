#!/usr/bin/env python3
"""Verify that the current Maven invocation ran the required distribution case."""

import argparse
from pathlib import Path
import shutil
import sys
import xml.etree.ElementTree as ET


CASE_CLASS = "de.neitzel.fxdesigner.nativefixture.DesignerConsumerIT"
CASE_METHOD = "appliesAnEditInPackagedProgram"


def start(target: Path, run: str) -> None:
    """Create the run marker and clear artifacts owned by this invocation."""
    target.mkdir(parents=True, exist_ok=True)
    reports = target / "failsafe-reports"
    if reports.exists():
        shutil.rmtree(reports)
    (target / "app" / "designer-consumer").unlink(missing_ok=True)
    (target / "native-test.run").write_text(run, encoding="utf-8")


def verify(target: Path, run: str) -> None:
    """Require one fresh Failsafe report with an executed and passing case."""
    marker = target / "native-test.run"
    report = target / "failsafe-reports" / f"TEST-{CASE_CLASS}.xml"
    if marker.read_text(encoding="utf-8") != run:
        raise ValueError(f"{marker}: does not identify this invocation")
    if report.stat().st_mtime_ns < marker.stat().st_mtime_ns:
        raise ValueError(f"{report}: predates run {run}")

    suite = ET.parse(report).getroot()
    run_properties = suite.findall("./properties/property[@name='native.tests.run']")
    if [prop.get("value") for prop in run_properties] != [run]:
        raise ValueError(f"{report}: does not identify run {run}")
    cases = [
        case for case in suite.findall("./testcase")
        if case.get("classname") == CASE_CLASS
        and case.get("name", "").partition("(")[0] == CASE_METHOD
    ]
    if len(cases) != 1 or any(
        cases[0].find(tag) is not None for tag in ("failure", "error", "skipped")
    ):
        raise ValueError(f"{report}: required case {CASE_CLASS}#{CASE_METHOD} did not pass")
    print(f"[native-test] PASS run={run} runtime=distribution case={CASE_CLASS}#{CASE_METHOD}")


def main() -> int:
    """Prepare or verify the artifacts belonging to a single Maven invocation."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("phase", choices=("start", "verify"))
    parser.add_argument("target", type=Path)
    parser.add_argument("run")
    args = parser.parse_args()
    try:
        operation = start if args.phase == "start" else verify
        operation(args.target, args.run)
    except (OSError, ValueError, ET.ParseError) as error:
        print(f"[native-test] {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
