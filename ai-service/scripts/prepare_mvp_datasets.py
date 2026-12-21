"""Build a small, curated set of MVP reference tables from the supplied datasets.

Run from ai-service:
  python -m scripts.prepare_mvp_datasets --as-of 2026-12-09

Only creates processed CSV/JSONL files. It does not overwrite raw data or
pretend that taxonomy rows are supervised ML labels.
"""
from __future__ import annotations
import argparse, json, re
from pathlib import Path
from datetime import date
import pandas as pd

BASE = Path(__file__).resolve().parents[1]
RAW = BASE/"data"/"raw"
OUT = BASE/"data"/"processed"

def read_csv(path, **kwargs):
    if not path.exists(): raise FileNotFoundError(path)
    return pd.read_csv(path, low_memory=False, **kwargs)

def split_aliases(value):
    if pd.isna(value): return []
    return [x.strip() for x in re.split(r"[\n|;]", str(value)) if x.strip()]

def write(df, name):
    path=OUT/name
    df.to_csv(path,index=False,encoding="utf-8")
    print(f"{name}: {len(df):,} rows")
    return path

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--as-of", default=date.today().isoformat(),
                    help="Do not use snapshots later than this date.")
    ap.add_argument("--skip-parquet", action="store_true",
                    help="Skip KeerthanShetty conversion if parquet engine is unavailable.")
    args=ap.parse_args()
    cutoff=pd.Timestamp(args.as_of).date()
    OUT.mkdir(parents=True,exist_ok=True)
    manifest={"as_of_cutoff":str(cutoff),"datasets":{},"outputs":{},"warnings":[]}

    # ESCO: main skills vocabulary, occupation vocabulary, and their relation table.
    esco=RAW/"esco/en"
    skills=read_csv(esco/"skills_en.csv")
    keep=[c for c in ["conceptUri","preferredLabel","altLabels","hiddenLabels","skillType","reuseLevel","status","description","definition"] if c in skills]
    esco_skills=skills[keep].copy()
    esco_skills["source"]="ESCO"
    esco_skills["aliases"]=esco_skills.get("altLabels",pd.Series(dtype=str)).apply(split_aliases)
    esco_skills["aliases"]=esco_skills["aliases"].apply(lambda x:" | ".join(x))
    write(esco_skills[["conceptUri","preferredLabel","aliases","skillType","reuseLevel","status","source"]].rename(
        columns={"conceptUri":"source_id","preferredLabel":"canonical_label"}),"esco_skills.csv")
    occ=read_csv(esco/"occupations_en.csv")
    occ_cols=[c for c in ["conceptUri","preferredLabel","altLabels","iscoGroup","code","status","description"] if c in occ]
    write(occ[occ_cols].rename(columns={"conceptUri":"source_id","preferredLabel":"occupation_label"}),"esco_occupations.csv")
    rel=read_csv(esco/"occupationSkillRelations_en.csv")
    rel_cols=["occupationUri","occupationLabel","relationType","skillType","skillUri","skillLabel"]
    rel=rel[[c for c in rel_cols if c in rel]].drop_duplicates()
    write(rel,"esco_occupation_skills.csv")
    manifest["datasets"]["ESCO"]={"use":["skills_en.csv","occupations_en.csv","occupationSkillRelations_en.csv"],
        "skip":["broaderRelationsSkillPillar_en.csv","dictionary_en.csv","skillGroups_en.csv","skillsHierarchy_en.csv"],
        "purpose":"Canonical skill labels/aliases and occupation-to-skill relationships."}

    # O*NET: use occupation list and the software technology + essential skills tables.
    onet=RAW/"onet"
    od=read_csv(onet/"occupation_data.csv")
    write(od.rename(columns={"O*NET-SOC Code":"onet_soc_code","Title":"occupation_title"}),"onet_occupations.csv")
    essential=read_csv(onet/"essential_skills.csv")
    essential=essential[(essential["Scale ID"]=="IM") & (essential["Recommend Suppress"].fillna("N")!="Y")].copy()
    essential_out=essential[["O*NET-SOC Code","Title","Element ID","Element Name","Data Value","Scale Name","Date"]].copy()
    essential_out["source"]="ONET_ESSENTIAL_SKILL"
    software=read_csv(onet/"software_skills.csv")
    software_out=software[["O*NET-SOC Code","Title","Workplace Example","Element ID","Element Name","Hot Technology","In Demand"]].copy()
    software_out["Data Value"]=pd.NA
    software_out["Scale Name"]="Technology mention"
    software_out["Date"]=pd.NA
    software_out["source"]="ONET_SOFTWARE_SKILL"
    combined=pd.concat([
        essential_out.rename(columns={"O*NET-SOC Code":"onet_soc_code","Title":"occupation_title","Element ID":"element_id","Element Name":"skill_label"}),
        software_out.rename(columns={"O*NET-SOC Code":"onet_soc_code","Title":"occupation_title","Element ID":"element_id","Element Name":"skill_group","Workplace Example":"skill_label"})
    ],ignore_index=True,sort=False)
    write(combined,"onet_role_skills.csv")
    manifest["datasets"]["O*NET"]={"use":["occupation_data.csv","essential_skills.csv (Scale ID=IM)","software_skills.csv"],
        "optional":["job_titles.csv (title synonyms only)"],
        "skip_for_first_MVP":["knowledge.csv","task_statements.csv"],
        "purpose":"Occupation catalogue, foundational skill importance, and technology examples. Keep O*NET scores as importance ratings, not student proficiency."}

    # Jobspiq: select the latest snapshot whose folder date equals its internal as_of,
    # and which is not later than the requested cutoff. This rejects misnamed/future folders.
    base=RAW/"jobspiq"
    candidates=[]
    for folder in base.iterdir():
        if not folder.is_dir(): continue
        try: folder_date=pd.Timestamp(folder.name).date()
        except Exception: continue
        f=folder/"skills-demand-india.csv"
        if not f.exists(): continue
        d=read_csv(f,nrows=1)
        if "as_of" not in d.columns or d.empty: continue
        internal=pd.Timestamp(d.iloc[0]["as_of"]).date()
        if folder_date==internal and internal<=cutoff: candidates.append((internal,folder))
        else: manifest["warnings"].append(f"Skipped Jobspiq folder {folder.name}: folder date and as_of do not match or snapshot is after cutoff.")
    if not candidates:
        raise SystemExit("No Jobspiq snapshot has a matching folder/as_of date at or before --as-of.")
    snapshot,folder=max(candidates,key=lambda x:x[0])
    demand=read_csv(folder/"skills-demand-india.csv")
    write(demand,"jobspiq_skill_demand.csv")
    salary_path=folder/"tech-salaries-stated-india.csv"
    if salary_path.exists():
        salary=read_csv(salary_path)
        write(salary,"jobspiq_salary_snapshot.csv")
    manifest["datasets"]["Jobspiq"]={"selected_snapshot":str(snapshot),"folder":folder.name,
        "use":["skills-demand-india.csv","tech-salaries-stated-india.csv (optional, display only)"],
        "purpose":"Market-demand context. Not candidate outcome labels; salary sample sizes and windows must be shown."}

    # KeerthanShetty: weakly-labelled job descriptions; preserve labels and provenance.
    parquet=RAW/"keerthanshetty/train-00000-of-00001.parquet"
    if not args.skip_parquet and parquet.exists():
        try:
            jd=pd.read_parquet(parquet)
            expected={"title","job_description","required_skills"}
            if not expected.issubset(jd.columns):
                manifest["warnings"].append(f"KeerthanShetty columns differ: {list(jd.columns)}")
            else:
                jd=jd.dropna(subset=["job_description"]).copy()
                jd["required_skills_json"]=jd["required_skills"].apply(lambda x:json.dumps(x if isinstance(x,list) else []))
                cols=[c for c in ["title","source","job_description","summary","required_skills_json"] if c in jd.columns]
                jd[cols].to_json(OUT/"keerthanshetty_jd_examples.jsonl",orient="records",lines=True,force_ascii=False)
                manifest["outputs"]["keerthanshetty_jd_examples.jsonl"]=int(len(jd))
                manifest["datasets"]["KeerthanShetty"]={"use":["train-00000-of-00001.parquet"],
                    "purpose":"JD skill-extraction examples only. required_skills/summary are LLM-generated weak labels; human-review a sample before treating as ground truth."}
        except ImportError:
            manifest["warnings"].append("Parquet engine missing. Install pyarrow (pip install pyarrow), then rerun.")
    elif parquet.exists():
        manifest["warnings"].append("Skipped KeerthanShetty parquet by request (--skip-parquet).")
    else:
        manifest["warnings"].append("KeerthanShetty parquet file not found.")

    # C0ldSmi1e is deliberately used by the separate classifier training script.
    for split in ["train","eval"]:
        p=RAW/"c0ldsmi1e"/f"{split}.csv"
        if not p.exists(): raise FileNotFoundError(p)
        header=pd.read_csv(p,nrows=0).columns.tolist()
        if not {"text","category"}.issubset(header):
            raise SystemExit(f"C0ldSmi1e {split}.csv missing text/category columns: {header}")
    manifest["datasets"]["C0ldSmi1e"]={"use":["train.csv","eval.csv"],
        "purpose":"Resume category classification only. Do not use category labels as ATS match, skill mastery, or hiring outcomes."}
    manifest["outputs"].update({
        "esco_skills.csv":int(len(esco_skills)),
        "esco_occupations.csv":int(len(occ)),
        "esco_occupation_skills.csv":int(len(rel)),
        "onet_occupations.csv":int(len(od)),
        "onet_role_skills.csv":int(len(combined)),
        "jobspiq_skill_demand.csv":int(len(demand))
    })
    (OUT/"dataset_manifest.json").write_text(json.dumps(manifest,indent=2),encoding="utf-8")
    print("\nManifest saved:",OUT/"dataset_manifest.json")
    for w in manifest["warnings"]: print("WARNING:",w)

if __name__=="__main__":
    main()
