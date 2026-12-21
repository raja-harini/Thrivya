"""Train and evaluate the C0ldSmi1e resume-category Linear SVM.

Primary evaluation:
    Stratified 80/20 holdout from the cleaned training dataset.

Secondary evaluation:
    Provided eval.csv, restricted to categories represented in training.

Final model:
    Trained on all cleaned training records.

This is resume-category classification, not ATS or hiring prediction.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path

import joblib
import pandas as pd

from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics import accuracy_score, classification_report, f1_score
from sklearn.model_selection import train_test_split
from sklearn.pipeline import Pipeline
from sklearn.svm import LinearSVC


BASE = Path(__file__).resolve().parents[1]

SELECTED_C = 2.0


def make_model():
    return Pipeline([
        (
            "tfidf",
            TfidfVectorizer(
                ngram_range=(1, 2),
                min_df=2,
                max_features=180000,
                strip_accents="unicode",
                sublinear_tf=True,
            ),
        ),
        (
            "classifier",
            LinearSVC(
                C=SELECTED_C,
                class_weight="balanced",
                random_state=42,
            ),
        ),
    ])


def load_dataset(path: str) -> pd.DataFrame:
    df = pd.read_csv(path).fillna("")

    required = {"text", "category"}

    if not required.issubset(df.columns):
        raise SystemExit(
            f"Dataset must contain columns: {sorted(required)}"
        )

    df = df[
        df["text"].astype(str).str.strip().ne("")
        & df["category"].astype(str).str.strip().ne("")
    ].copy()

    df["text"] = df["text"].astype(str)
    df["category"] = df["category"].astype(str).str.strip()

    return df


def normalized_text(text: str) -> str:
    return " ".join(text.split()).casefold()


def validate_no_duplicate_texts(df: pd.DataFrame):
    duplicate_count = int(
        df["text"].map(normalized_text).duplicated().sum()
    )

    if duplicate_count:
        raise SystemExit(
            f"Training dataset contains {duplicate_count} duplicate "
            "resume texts. Use the cleaned dataset."
        )


def calculate_metrics(y_true, predictions):
    labels = sorted(pd.Series(y_true).unique())

    return {
        "accuracy": float(accuracy_score(y_true, predictions)),
        "macro_f1": float(
            f1_score(
                y_true,
                predictions,
                labels=labels,
                average="macro",
                zero_division=0,
            )
        ),
        "weighted_f1": float(
            f1_score(
                y_true,
                predictions,
                labels=labels,
                average="weighted",
                zero_division=0,
            )
        ),
        "classification_report": classification_report(
            y_true,
            predictions,
            labels=labels,
            output_dict=True,
            zero_division=0,
        ),
    }


def main():
    parser = argparse.ArgumentParser()

    parser.add_argument(
        "--train",
        default=str(
            BASE / "data/processed/c0ldsmi1e_train_cleaned.csv"
        ),
    )

    parser.add_argument(
        "--eval",
        default=str(BASE / "data/raw/c0ldsmi1e/eval.csv"),
    )

    parser.add_argument(
        "--out",
        default=str(
            BASE / "artifacts/resume_classifier_svm_c2.joblib"
        ),
    )

    parser.add_argument("--seed", type=int, default=42)

    args = parser.parse_args()

    train = load_dataset(args.train)
    test = load_dataset(args.eval)

    validate_no_duplicate_texts(train)

    class_counts = train["category"].value_counts()

    if class_counts.min() < 2:
        raise SystemExit(
            "Every training category needs at least two records."
        )

    print("\n--- DATASET INFORMATION ---")
    print("Training rows:", len(train))
    print("Training categories:", train["category"].nunique())
    print("Smallest category:", class_counts.min())
    print("Provided evaluation rows:", len(test))
    print("Selected LinearSVC C:", SELECTED_C)

    # Primary evaluation: stratified holdout.
    x_fit, x_val, y_fit, y_val = train_test_split(
        train["text"],
        train["category"],
        test_size=0.20,
        random_state=args.seed,
        stratify=train["category"],
    )

    validation_model = make_model()
    validation_model.fit(x_fit, y_fit)

    validation_predictions = validation_model.predict(x_val)

    validation = calculate_metrics(
        y_val,
        validation_predictions,
    )

    # Identify categories absent from training.
    known_categories = set(train["category"].unique())

    shared_mask = test["category"].isin(known_categories)

    shared_eval = test[shared_mask].copy()
    unseen_eval = test[~shared_mask].copy()

    if shared_eval.empty:
        raise SystemExit(
            "No evaluation categories overlap with training categories."
        )

    # Train final model on all cleaned training records.
    final_model = make_model()
    final_model.fit(train["text"], train["category"])

    # External diagnostic uses the final model.
    eval_predictions = final_model.predict(shared_eval["text"])

    provided_eval_metrics = calculate_metrics(
        shared_eval["category"],
        eval_predictions,
    )

    unseen_categories = sorted(
        unseen_eval["category"].unique().tolist()
    )

    # Save the model separately from the Logistic Regression baseline.
    output_path = Path(args.out)
    output_path.parent.mkdir(parents=True, exist_ok=True)

    joblib.dump(final_model, output_path)

    metrics_path = output_path.with_name(
        output_path.stem + "_metrics.json"
    )

    payload = {
        "task": "resume_category_classification",
        "model": "TF-IDF + LinearSVC",
        "classifier": {
            "type": "LinearSVC",
            "C": SELECTED_C,
            "class_weight": "balanced",
            "random_state": args.seed,
        },
        "vectorizer": {
            "ngram_range": [1, 2],
            "min_df": 2,
            "max_features": 180000,
            "strip_accents": "unicode",
            "sublinear_tf": True,
        },
        "dataset": "C0ldSmi1e/resume-dataset",
        "training_file": args.train,
        "evaluation_file": args.eval,
        "train_rows": int(len(train)),
        "train_class_count": int(train["category"].nunique()),
        "provided_eval_rows": int(len(test)),
        "provided_eval_shared_category_rows": int(len(shared_eval)),
        "provided_eval_unseen_category_rows": int(len(unseen_eval)),
        "provided_eval_unseen_categories": unseen_categories,
        "final_model_training_rows": int(len(train)),
        "primary_validation_method": (
            "Stratified 80/20 split from cleaned training dataset"
        ),
        "random_seed": args.seed,
        "validation": validation,
        "provided_eval_shared_categories_diagnostic": (
            provided_eval_metrics
        ),
        "model_selection_notes": {
            "selection": "LinearSVC C=2.0",
            "reason": (
                "Five-fold CV macro-F1 was 0.6242 for C=2.0 "
                "and 0.6244 for C=5.0. C=2.0 had lower "
                "fold-to-fold variation."
            ),
            "five_fold_cv_macro_f1_C2": 0.6242,
            "five_fold_cv_std_C2": 0.0124,
            "five_fold_cv_macro_f1_C5": 0.6244,
            "five_fold_cv_std_C5": 0.0147,
        },
        "warning": (
            "This model classifies resume categories only. "
            "It does not predict ATS scores, role fit, employability, "
            "skill proficiency, or hiring outcomes. Categories absent "
            "from training cannot be reliably classified. The supplied "
            "evaluation dataset has a restricted and shifted category "
            "distribution, so its results are diagnostic only."
        ),
    }

    metrics_path.write_text(
        json.dumps(payload, indent=2),
        encoding="utf-8",
    )

    print("\n--- PRIMARY VALIDATION ---")
    print("Accuracy:", round(validation["accuracy"], 4))
    print("Macro F1:", round(validation["macro_f1"], 4))
    print("Weighted F1:", round(validation["weighted_f1"], 4))

    print("\n--- PROVIDED EVALUATION DIAGNOSTIC ---")
    print("Shared-category rows:", len(shared_eval))
    print("Unseen-category rows:", len(unseen_eval))
    print("Unseen categories:", unseen_categories)
    print("Accuracy:", round(provided_eval_metrics["accuracy"], 4))
    print("Macro F1:", round(provided_eval_metrics["macro_f1"], 4))

    print("\n--- SAVED ARTIFACTS ---")
    print("Model:", output_path)
    print("Metrics:", metrics_path)


if __name__ == "__main__":
    main()
