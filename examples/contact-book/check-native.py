#!/usr/bin/env python3
"""Exercise the actual ContactBook launcher twice under a fresh Xvfb display."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time

WINDOW_TITLE = "Kontaktverwaltung"
# Coordinates are within the example's default 860×560 Modena layout.
ADD_CONTACT = (80, 62)
SAVE_BOOK = (440, 62)
NAME_FIELD = (420, 234)
ADD_ADDRESS = (365, 396)
STREET_FIELD = (420, 456)


def xdotool(*args, **kwargs):
    return subprocess.run(("xdotool", *(str(arg) for arg in args)), check=True, timeout=5, **kwargs)


def wait_until(read, expected):
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        if result := read():
            return result
        time.sleep(0.1)
    raise RuntimeError(f"Timed out waiting for {expected}")


def find_window():
    try:
        return xdotool("search", "--onlyvisible", "--name", WINDOW_TITLE,
                       capture_output=True, text=True).stdout.splitlines()[0]
    except (subprocess.CalledProcessError, IndexError):
        return None


def click(window, point):
    xdotool("mousemove", "--window", window, *point, "click", "1")


def edit(window, point, text, append):
    click(window, point)
    xdotool("key", "End" if append else "ctrl+a")
    xdotool("type", text)


def launch(binary, home, run_dir, restart=False):
    run_dir.mkdir()
    document = home / ".contact-book" / "contacts.json"
    with (run_dir / "application.log").open("w+") as log:
        process = subprocess.Popen(
            (binary, "-XX:MissingRegistrationReportingMode=Exit", f"-Duser.home={home}"),
            cwd=run_dir, env={**os.environ, "GDK_BACKEND": "x11"}, stdout=log, stderr=subprocess.STDOUT,
        )
        try:
            def alive(read):
                if process.poll() is not None:
                    raise RuntimeError(f"ContactBook exited with status {process.returncode}")
                return read()

            window = wait_until(lambda: alive(find_window), "ContactBook window")
            xdotool("windowfocus", "--sync", window)
            if restart:
                # Appending proves the saved name and street were reloaded into their editors.
                edit(window, NAME_FIELD, " Lovelace", append=True)
                edit(window, STREET_FIELD, " Way", append=True)
                expected_name = "Native Ada Lovelace"
                expected_street = "Engine Way"
            else:
                click(window, ADD_CONTACT)
                edit(window, NAME_FIELD, "Native Ada", append=False)
                click(window, ADD_ADDRESS)
                edit(window, STREET_FIELD, "Engine", append=False)
                expected_name = "Native Ada"
                expected_street = "Engine"
            click(window, SAVE_BOOK)

            def saved_contact():
                if not document.is_file():
                    return False
                return json.loads(document.read_text()) == {
                    "contacts": [{
                        "name": expected_name,
                        "phoneNumbers": [],
                        "addresses": [{
                            "street": expected_street,
                            "houseNumber": "",
                            "postalCode": "",
                            "city": "",
                            "country": "",
                            "additionalInfo": "",
                        }],
                    }],
                }

            wait_until(lambda: alive(saved_contact), f"saved contact {expected_name!r}")
            log.seek(0)
            output = log.read()
            if "Exception" in output or "Error:" in output:
                raise RuntimeError(f"ContactBook reported an error in {log.name}")
        except Exception:
            log.seek(0)
            print(log.read(), file=sys.stderr)
            raise
        finally:
            if process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=3)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait(timeout=3)
            if document.is_file():
                shutil.copyfile(document, run_dir / "contacts.json")


def write_distribution_hashes(binary, evidence):
    artifacts = [binary, *sorted(binary.parent.glob("*.so"))]
    with (evidence / "SHA256SUMS").open("w", encoding="utf-8") as checksums:
        for path in artifacts:
            with path.open("rb") as artifact:
                digest = hashlib.file_digest(artifact, "sha256").hexdigest()
            checksums.write(f"{digest}  {path.name}\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("binary", type=Path)
    parser.add_argument("--evidence-dir", type=Path, required=True, help="directory to create for this run")
    args = parser.parse_args()
    binary = args.binary.resolve(strict=True)
    evidence = args.evidence_dir.resolve()
    evidence.mkdir(parents=True)
    print(f"Evidence directory: {evidence}", flush=True)
    write_distribution_hashes(binary, evidence)
    home = evidence / "home"
    home.mkdir()
    launch(binary, home, evidence / "first")
    launch(binary, home, evidence / "restart", restart=True)
    print("ContactBook saved a contact and restored its editable name and address in a fresh process.")


if __name__ == "__main__":
    main()
