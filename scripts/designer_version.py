"""Read the artifact version used by the root Maven reactor."""

from pathlib import Path
from xml.etree import ElementTree


_POM = Path(__file__).resolve().parent.parent / "pom.xml"
VERSION = ElementTree.parse(_POM).getroot().findtext("{http://maven.apache.org/POM/4.0.0}version")
if not VERSION:
    raise ValueError(f"No Designer reactor version in {_POM}")
