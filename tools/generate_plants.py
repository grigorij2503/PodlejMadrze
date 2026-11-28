"""Build or verify the UTF-8 catalogue bundled with the Android app."""

import argparse
import json
import re
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "tools" / "plants_catalogue.txt"
ASSET = ROOT / "app" / "src" / "main" / "assets" / "plants_db.json"
DEFAULTS = {
    "SUCCULENT": (1, "S", 1.5),
    "TROPICAL": (2, "B", 1.2),
    "FERN": (3, "B", 1.1),
    "CACTUS": (1, "S", 1.65),
    "HERB": (3, "S", 1.15),
    "FLOWERING": (2, "B", 1.2),
}
LIGHT = {"L": "LOW", "M": "MEDIUM", "B": "BRIGHT_INDIRECT", "S": "DIRECT_SUN"}


def read_source():
    records = []
    category = ""
    for raw in SOURCE.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("["):
            category = line.removeprefix("[").removesuffix("]")
            continue
        latin, en, pl, de, days, *overrides = (part.strip() for part in line.split("|"))
        aliases = []
        if overrides and overrides[-1].startswith("aliases="):
            aliases = [name.strip() for name in overrides.pop().removeprefix("aliases=").split(",")]
        moisture, light, winter = DEFAULTS[category]
        if overrides:
            moisture = int(overrides[0])
        if len(overrides) >= 2:
            light = overrides[1]
        if len(overrides) == 3:
            winter = float(overrides[2])
        if len(overrides) > 3:
            raise ValueError(f"Unexpected columns for {latin}")
        slug_text = unicodedata.normalize("NFKD", latin.replace("×", "x")).casefold()
        plant = {
            "id": "_".join(re.findall(r"[a-z0-9]+", slug_text)),
            "latinName": latin,
            "commonNameEn": en,
            "commonNamePl": pl,
            "commonNameDe": de,
            "category": category,
            "baseIntervalDays": int(days),
            "preferredMoistureBeforeWatering": moisture,
            "lightPreference": LIGHT[light],
            "winterMultiplier": winter,
        }
        if aliases:
            plant["latinAliases"] = aliases
        records.append(plant)
    return records


def validate(records):
    if not isinstance(records, list) or not records:
        raise ValueError("The catalogue must contain at least one plant.")
    ids, latin_names = set(), set()
    for plant in records:
        key = plant["id"]
        if not re.fullmatch(r"[a-z]+[a-z0-9_]*", key) or key in ids:
            raise ValueError(f"Invalid or duplicate ID: {key}")
        ids.add(key)
        for name in [plant["latinName"], *plant.get("latinAliases", [])]:
            latin = unicodedata.normalize("NFC", name.strip().casefold())
            if not latin or latin in latin_names:
                raise ValueError(f"Empty or duplicate Latin name or synonym: {name}")
            latin_names.add(latin)
        for locale in ("En", "Pl", "De"):
            name = plant[f"commonName{locale}"]
            if not isinstance(name, str) or not name.strip():
                raise ValueError(f"Missing {locale} translation for {key}")
        if (plant["category"] not in DEFAULTS
                or plant["lightPreference"] not in LIGHT.values()
                or type(plant["baseIntervalDays"]) is not int
                or not 2 <= plant["baseIntervalDays"] <= 60
                or type(plant["preferredMoistureBeforeWatering"]) is not int
                or not 1 <= plant["preferredMoistureBeforeWatering"] <= 3
                or not isinstance(plant["winterMultiplier"], (int, float))
                or not 1 <= plant["winterMultiplier"] <= 2):
            raise ValueError(f"Invalid care defaults for {key}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Verify without overwriting the JSON.")
    args = parser.parse_args()
    expected = read_source()
    validate(expected)
    if not args.check:
        ASSET.parent.mkdir(parents=True, exist_ok=True)
        ASSET.write_text(json.dumps(expected, ensure_ascii=False, indent=2) + "\n",
                         encoding="utf-8", newline="\n")
    records = json.loads(ASSET.read_text(encoding="utf-8"))
    validate(records)
    if records != expected:
        raise ValueError("Bundled JSON differs from catalogue source, regenerate it without --check.")
    print(f"Validated {len(records)} unique plants with EN, PL and DE names.")


if __name__ == "__main__":
    main()
