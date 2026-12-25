"""Package and publish TravelGo baseline dataset bundles to Firebase Storage and Firestore."""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import sys
import tempfile
import zipfile
from datetime import datetime
from pathlib import Path

REQUIRED_DATA_FILES = ("stops.json", "directions.json", "routes.json")
BUNDLE_ORDER = ("manifest.json", *REQUIRED_DATA_FILES)
SEMVER_RE = re.compile(r"^(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)$")
FIXED_ZIP_TIME = (2026, 1, 1, 0, 0, 0)
FIRESTORE_COLLECTION = "datasets"
FIRESTORE_DOCUMENT = "latest"
ROOT = Path(__file__).resolve().parents[2]
DEFAULT_ASSETS = ROOT / "app/src/main/assets/baseline"


def sha256_bytes(payload: bytes) -> str:
    return hashlib.sha256(payload).hexdigest()


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(8192), b""):
            digest.update(chunk)
    return digest.hexdigest()


def validate_semver(version: str) -> str:
    if not isinstance(version, str) or not SEMVER_RE.fullmatch(version):
        raise ValueError(f"Invalid semver version: {version!r}")
    return version


def validate_released_at(value: str) -> str:
    if not isinstance(value, str):
        raise ValueError(f"Invalid releasedAt timestamp: {value!r}")
    parsed = datetime.fromisoformat(value)
    if parsed.utcoffset() is None:
        raise ValueError(f"releasedAt must include timezone offset: {value!r}")
    return value


def package_baseline(
    assets_dir: Path,
    output_zip: Path,
    version_override: str | None = None,
    released_at_override: str | None = None,
) -> dict:
    if not assets_dir.is_dir():
        raise ValueError(f"Assets directory does not exist: {assets_dir}")

    for name in BUNDLE_ORDER:
        if not (assets_dir / name).is_file():
            raise ValueError(f"Missing required baseline file: {name}")

    manifest_raw = (assets_dir / "manifest.json").read_text(encoding="utf-8")
    manifest = json.loads(manifest_raw)
    if not isinstance(manifest, dict):
        raise ValueError("manifest.json must be a JSON object")

    files_meta = manifest.get("files")
    if not isinstance(files_meta, dict) or set(files_meta) != set(REQUIRED_DATA_FILES):
        raise ValueError("manifest.json must describe stops.json, directions.json, and routes.json")

    file_payloads: dict[str, bytes] = {}
    total_bytes = 0
    for name in REQUIRED_DATA_FILES:
        payload = (assets_dir / name).read_bytes()
        expected = files_meta[name]
        actual_hash = sha256_bytes(payload)
        if expected != {"sizeBytes": len(payload), "sha256": actual_hash}:
            raise ValueError(f"Size or checksum mismatch for {name}")
        file_payloads[name] = payload
        total_bytes += len(payload)

    if manifest.get("sizeBytes") != total_bytes:
        raise ValueError("manifest.json sizeBytes does not match sum of data files")

    version = validate_semver(version_override if version_override is not None else manifest.get("version"))
    released_at = validate_released_at(
        released_at_override if released_at_override is not None else manifest.get("releasedAt")
    )

    manifest["version"] = version
    manifest["releasedAt"] = released_at
    manifest_bytes = (json.dumps(manifest, ensure_ascii=False, indent=2) + "\n").encode("utf-8")

    output_zip.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(output_zip, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        entries = {"manifest.json": manifest_bytes, **file_payloads}
        for name in BUNDLE_ORDER:
            info = zipfile.ZipInfo(filename=name, date_time=FIXED_ZIP_TIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            archive.writestr(info, entries[name])

    return {
        "version": version,
        "releasedAt": released_at,
        "sizeBytes": output_zip.stat().st_size,
        "sha256": sha256_file(output_zip),
        "storagePath": f"baseline/baseline-{version}.zip",
    }


def build_latest_document(package_info: dict, bucket_name: str) -> dict:
    clean_bucket = bucket_name.strip().removeprefix("gs://").rstrip("/")
    if not clean_bucket:
        raise ValueError("Firebase Storage bucket name must not be empty")
    return {
        "version": package_info["version"],
        "releasedAt": package_info["releasedAt"],
        "sizeBytes": package_info["sizeBytes"],
        "sha256": package_info["sha256"],
        "url": f"gs://{clean_bucket}/{package_info['storagePath']}",
    }


def resolve_credentials_path() -> Path:
    raw = os.environ.get("GOOGLE_APPLICATION_CREDENTIALS") or os.environ.get("FIREBASE_SERVICE_ACCOUNT")
    if not raw:
        raise ValueError(
            "Missing service account path. Set GOOGLE_APPLICATION_CREDENTIALS or FIREBASE_SERVICE_ACCOUNT."
        )
    cred_path = Path(raw).expanduser()
    if not cred_path.is_file():
        raise ValueError(f"Service account file not found: {cred_path}")
    return cred_path


def publish_to_firebase(
    zip_path: Path,
    latest_doc: dict,
    bucket_name: str,
    storage_path: str,
    credentials_path: Path,
) -> None:
    import firebase_admin
    from firebase_admin import credentials, firestore, storage

    clean_bucket = bucket_name.strip().removeprefix("gs://").rstrip("/")
    app = firebase_admin.initialize_app(
        credentials.Certificate(str(credentials_path)),
        {"storageBucket": clean_bucket},
    )
    try:
        bucket = storage.bucket(clean_bucket, app=app)
        blob = bucket.blob(storage_path)
        blob.content_type = "application/zip"
        blob.metadata = {
            "version": latest_doc["version"],
            "sha256": latest_doc["sha256"],
            "sizeBytes": str(latest_doc["sizeBytes"]),
        }
        blob.upload_from_filename(str(zip_path))

        db = firestore.client(app=app)
        db.collection(FIRESTORE_COLLECTION).document(FIRESTORE_DOCUMENT).set(latest_doc)
    finally:
        firebase_admin.delete_app(app)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--assets", type=Path, default=DEFAULT_ASSETS, help="Normalized baseline assets directory")
    parser.add_argument("--bucket", required=True, help="Firebase Storage bucket name (without gs:// or with gs://)")
    parser.add_argument("--output-zip", type=Path, default=None, help="Output zip path (defaults to temp file)")
    parser.add_argument("--version", dest="version_override", default=None, help="Override semver inside zip manifest")
    parser.add_argument("--released-at", dest="released_at_override", default=None, help="Override ISO-8601 releasedAt")
    parser.add_argument("--dry-run", action="store_true", help="Package and print latest document without uploading")
    args = parser.parse_args(argv)

    try:
        if args.output_zip is not None:
            info = package_baseline(args.assets, args.output_zip, args.version_override, args.released_at_override)
            latest_doc = build_latest_document(info, args.bucket)
            if not args.dry_run:
                creds = resolve_credentials_path()
                publish_to_firebase(args.output_zip, latest_doc, args.bucket, info["storagePath"], creds)
        else:
            with tempfile.TemporaryDirectory() as tmp:
                zip_path = Path(tmp) / "baseline.zip"
                info = package_baseline(args.assets, zip_path, args.version_override, args.released_at_override)
                latest_doc = build_latest_document(info, args.bucket)
                if not args.dry_run:
                    creds = resolve_credentials_path()
                    publish_to_firebase(zip_path, latest_doc, args.bucket, info["storagePath"], creds)
    except (ValueError, OSError, KeyError, json.JSONDecodeError) as error:
        print(f"Publish failed: {error}", file=sys.stderr)
        return 1

    print(json.dumps(latest_doc, indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
