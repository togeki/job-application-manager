import tempfile
import unittest
import uuid

from pathlib import Path

from check_attachment_storage import audit


class AttachmentStorageAuditTest(unittest.TestCase):

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)

        self.root = Path(self.temp.name)

    def create_object(self, content):
        key = str(uuid.uuid4())

        (self.root / key).write_bytes(content)

        return key

    def test_consistent_storage(self):
        key = self.create_object(b"abc")

        rows = [
            (1, key, 3, False)
        ]

        issues = audit(self.root, rows)

        self.assertFalse(any(issues.values()))

    def test_missing_and_orphaned_objects(self):
        missing_key = str(uuid.uuid4())
        orphan_key = self.create_object(b"orphan")

        rows = [
            (1, missing_key, 3, False)
        ]

        issues = audit(self.root, rows)

        self.assertEqual(
            1, len(issues["Missing objects"])
        )

        self.assertEqual(
            1, len(issues["Orphaned objects"])
        )

        # Inspection must not remove the orphan
        self.assertEqual(
            b"orphan",
            (self.root / orphan_key).read_bytes()
        )

    def test_size_mismatch(self):
        key = self.create_object(b"abc")

        issues = audit(
            self.root,
            [(1, key, 100, False)]
        )

        self.assertEqual(
            1, len(issues["Size mismatches"])
        )

        self.assertEqual(
            b"abc",
            (self.root / key).read_bytes()
        )

    def test_invalid_metadata_and_unexpected_entries(self):
        key = self.create_object(b"abc")

        (self.root / "unexpected.txt").write_bytes(
            b"protected"
        )

        rows = [
            (1, key, 3, True),
            (2, "../outside.txt", 3, False),
        ]

        issues = audit(self.root, rows)

        self.assertEqual(
            1, len(issues["Invalid metadata"])
        )

        self.assertEqual(
            1, len(issues["Invalid note associations"])
        )

        self.assertEqual(
            1, len(issues["Unexpected storage entries"])
        )

        self.assertTrue(
            (self.root / "unexpected.txt").exists()
        )

    def test_symbolic_link_is_not_followed(self):
        target = self.root / "protected.txt"
        target.write_bytes(b"protected")

        key = str(uuid.uuid4())

        (self.root / key).symlink_to(target)

        issues = audit(
            self.root,
            [(1, key, 9, False)]
        )

        self.assertEqual(
            1, len(issues["Missing objects"])
        )

        self.assertEqual(
            2, len(issues["Unexpected storage entries"])
        )

        self.assertEqual(
            b"protected",
            target.read_bytes()
        )

    def test_rejects_symbolic_link_root(self):
        target = self.root / "actual"
        target.mkdir()

        link = self.root / "linked-root"
        link.symlink_to(target, target_is_directory=True)

        with self.assertRaises(RuntimeError):
            audit(link, [])

    def test_missing_root_with_no_attachments(self):
        missing_root = self.root / "not-created"

        issues = audit(missing_root, [])

        self.assertFalse(any(issues.values()))
        self.assertFalse(missing_root.exists())


if __name__ == "__main__":
    unittest.main()
