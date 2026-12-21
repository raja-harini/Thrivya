
from pathlib import Path
import pandas as pd
import json

BASE = Path(__file__).resolve().parents[1]
RAW = BASE / "data" / "raw"

for file in sorted(RAW.rglob("*")):

    if not file.is_file():
        continue

    print("\n" + "=" * 70)
    print("FILE:", file.relative_to(RAW))
    print("SIZE:", round(file.stat().st_size / 1024, 2), "KB")

    try:
        suffix = file.suffix.lower()

        if suffix == ".csv":
            df = pd.read_csv(file, nrows=5)
            print("COLUMNS:", df.columns.tolist())
            print(df.head(2).to_string(index=False))

        elif suffix == ".parquet":
            df = pd.read_parquet(file)
            print("COLUMNS:", df.columns.tolist())
            print("ROWS:", len(df))
            print(df.head(2).to_string(index=False))

        elif suffix == ".json":
            with open(file, encoding="utf-8") as f:
                data = json.load(f)
            print("JSON TYPE:", type(data).__name__)
            if isinstance(data, dict):
                print("KEYS:", list(data.keys())[:30])

        elif suffix in [".xlsx", ".xls"]:
            xls = pd.ExcelFile(file)
            print("SHEETS:", xls.sheet_names)

        else:
            print("FORMAT: Not inspected automatically")

    except Exception as e:
        print("ERROR:", str(e))
