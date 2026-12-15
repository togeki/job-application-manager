import argparse
import os
import re
import stat
import subprocess
import sys

from pathlib import Path


PROJECT_ROOT = Path(__file__).resolve().parents[1]

EXPECTED_DATABASE = "jobmanager"

MAX_FILE_BYTES = 10 * 1024 * 1024

OBJECT_KEY_PATTERN = re.compile(
    r"[0-9a-f]{8}-[0-9a-f]{4}-"
    r"[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
)

METADATA_SQL = """
START TRANSACTION READ ONLY;

SELECT DATABASE();

SELECT
    a.id,
    HEX(a.object_key),
    a.size_bytes,
    CASE
        WHEN a.note_id IS NOT NULL
            AND (
                n.id IS NULL
                OR n.application_id <> a.application_id
            )
        THEN 1
        ELSE 0
    END
FROM attachments a
LEFT JOIN notes n ON n.id = a.note_id
ORDER BY a.id;

COMMIT;
"""


def load_metadata():
    """Read metadata from the dedicated development database."""

    command = [
        "docker",
        "compose",
        "-f",
        "compose.multi-user.yaml",
        "-p",
        "jobmanager-multi-user",
        "exec",
        "-T",
        "mysql",
        "sh",
        "-c",
        (
            'export MYSQL_PWD="$MYSQL_PASSWORD"; '
            'exec mysql '
            '-u "$MYSQL_USER" '
            '--database="$MYSQL_DATABASE" '
            '--batch --raw --skip-column-names '
            '-e "$1"'
        ),
        "sh",
        METADATA_SQL,
    ]

    result = subprocess.run(
        command,
        cwd=PROJECT_ROOT,
        capture_output=True,
        text=True,
        encoding="utf-8",
        check=True,
        timeout=60,
    )

    lines = result.stdout.splitlines()

    # Refuse to inspect another database
    if not lines or lines[0] != EXPECTED_DATABASE:
        raise RuntimeError(
            "Unexpected database. Inspection stopped."
        )

    rows = []

    for line in lines[1:]:
        fields = line.split("\t")

        if len(fields) != 4:
            raise RuntimeError(
                "Unexpected attachment metadata."
            )

        attachment_id, hex_key, size, invalid_link = fields

        object_key = bytes.fromhex(hex_key).decode(
            "ascii", errors="replace"
        )

        rows.append((
            int(attachment_id),
            object_key,
            int(size),
            bool(int(invalid_link)),
        ))

    return rows


def scan_storage(root):
    """Inspect immediate directory entries without following links."""

    objects = {}
    unexpected = []

    try:
        root_info = root.lstat()

    except FileNotFoundError:
        # The directory may not exist before the first upload
        return objects, unexpected

    if not stat.S_ISDIR(root_info.st_mode):
        raise RuntimeError(
            "Storage root is not a regular directory."
        )

    with os.scandir(root) as entries:
        for entry in entries:

            info = entry.stat(follow_symlinks=False)

            if (
                not OBJECT_KEY_PATTERN.fullmatch(entry.name)
                or not stat.S_ISREG(info.st_mode)
            ):
                unexpected.append(repr(entry.name))
                continue

            objects[entry.name] = info.st_size

    return objects, sorted(unexpected)


def audit(root, rows):
    """Compare database metadata and physical storage."""

    objects, unexpected = scan_storage(root)

    issues = {
        "Missing objects": [],
        "Orphaned objects": [],
        "Size mismatches": [],
        "Invalid metadata": [],
        "Invalid note associations": [],
        "Unexpected storage entries": unexpected,
    }

    expected_keys = set()

    for attachment_id, key, expected_size, invalid_link in rows:

        if invalid_link:
            issues["Invalid note associations"].append(
                f"attachment_id={attachment_id}"
            )

        if not OBJECT_KEY_PATTERN.fullmatch(key):
            issues["Invalid metadata"].append(
                f"attachment_id={attachment_id}: invalid object key"
            )
            continue

        if key in expected_keys:
            issues["Invalid metadata"].append(
                f"attachment_id={attachment_id}: duplicate object key"
            )

        expected_keys.add(key)

        if expected_size <= 0 or expected_size > MAX_FILE_BYTES:
            issues["Invalid metadata"].append(
                f"attachment_id={attachment_id}: "
                f"invalid size={expected_size}"
            )

        if key not in objects:
            issues["Missing objects"].append(
                f"attachment_id={attachment_id}, key={key}"
            )
            continue

        actual_size = objects[key]

        if actual_size != expected_size:
            issues["Size mismatches"].append(
                f"attachment_id={attachment_id}, "
                f"key={key}, "
                f"expected={expected_size}, "
                f"actual={actual_size}"
            )

    for key in sorted(set(objects) - expected_keys):
        issues["Orphaned objects"].append(
            f"key={key}, size={objects[key]}"
        )

    return issues


def main():
    parser = argparse.ArgumentParser(
        description="Read-only attachment storage inspection."
    )

    parser.add_argument(
        "--storage-root",
        required=True,
        help="The actual storage directory used by Spring Boot.",
    )

    parser.add_argument(
        "--offline",
        action="store_true",
        help="Confirm that all application instances are stopped.",
    )

    args = parser.parse_args()

    if not args.offline:
        parser.error(
            "Stop all application instances and use --offline."
        )

    root = Path(
        args.storage_root
    ).expanduser().absolute()

    try:
        rows = load_metadata()
        issues = audit(root, rows)

    except subprocess.CalledProcessError as exc:
        print(
            f"Database inspection failed (exit {exc.returncode}). "
            "Check the development MySQL container.",
            file=sys.stderr,
        )
        return 2

    except (
        OSError,
        ValueError,
        RuntimeError,
        subprocess.TimeoutExpired,
    ) as exc:
        print(
            f"Inspection failed: {exc}",
            file=sys.stderr,
        )
        return 2

    print("Attachment storage inspection")
    print(f"Database: {EXPECTED_DATABASE}")
    print(f"Storage root: {root}")
    print(f"Attachment metadata rows: {len(rows)}")
    print()

    for category, entries in issues.items():
        print(f"{category}: {len(entries)}")

        for entry in entries:
            print(f"  - {entry}")

    print()

    if any(issues.values()):
        print(
            "RESULT: INCONSISTENT "
            "(no files or records were changed)"
        )
        return 1

    print("RESULT: OK (read-only inspection)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
