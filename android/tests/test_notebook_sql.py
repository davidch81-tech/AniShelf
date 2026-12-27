"""Exercise the production Room queries against in-memory SQLite."""
import re
import sqlite3
import unittest
from pathlib import Path


DAO = (
    Path(__file__).resolve().parents[1]
    / "app/src/main/java/dev/davidhua/anishelf/data/Daos.kt"
).read_text()


def query(method):
    pattern = r'@Query\((?:"""((?:(?!""").)*)"""|"([^"]*)")\)\s+suspend fun ' + method + r'\('
    match = re.search(pattern, DAO, re.DOTALL)
    if match is None:
        raise AssertionError(f"Missing Room query for {method}")
    return match.group(1) or match.group(2)


class NotebookSqlTest(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.addCleanup(self.db.close)
        self.db.executescript("""
            CREATE TABLE entries(id INTEGER PRIMARY KEY, notes TEXT, notesEditedAt INTEGER, updatedAt INTEGER,
                score REAL, dateStarted TEXT, dateFinished TEXT, favorite INTEGER, tmdbId INTEGER, mediaType TEXT,
                posterPath TEXT, matchConfidence REAL, metadataFetchedAt INTEGER, nextAirAtMillis INTEGER, notifiedAirDate TEXT);
            INSERT INTO entries(id, notes, favorite) VALUES(1, '', 0);
            CREATE TABLE episode_notes(entryId INTEGER, seasonNumber INTEGER, episodeNumber INTEGER,
                text TEXT, updatedAt INTEGER, PRIMARY KEY(entryId, seasonNumber, episodeNumber));
            INSERT INTO episode_notes VALUES(1, 0, 2, 'note', 300);
        """)

    def test_metadata_writes_preserve_the_review_and_its_attachment_reference(self):
        review = "![photo](anishelf-image:" + "a" * 32 + ")"
        self.db.execute(query("updateNotes"), dict(id=1, text=review, time=100))
        updates = {
            "updateScore": dict(score=8),
            "updateDates": dict(started="2026-12-28", finished=None),
            "toggleFavorite": {},
            "clearTmdbMatch": {},
            "applyTmdbMatch": dict(tmdbId=42, mediaType="tv", posterPath=None, confidence=0.8),
            "markAiringNotified": dict(through=200),
            "markAirNotified": dict(airDate="2026-12-28"),
        }
        for method, params in updates.items():
            with self.subTest(method=method):
                self.db.execute(query(method), dict(id=1, time=200, **params))
                self.assertEqual(self.db.execute("SELECT notesEditedAt FROM entries").fetchone(), (100,))
                self.assertEqual(self.db.execute(query("textsWithImages")).fetchall(), [(review,)])
        self.assertEqual(self.db.execute("SELECT score, favorite, tmdbId FROM entries").fetchone(), (8, 1, 42))

    def test_deletion_advances_an_equal_or_future_timestamp(self):
        for clock in (200, 300, 400):
            with self.subTest(clock=clock):
                self.db.execute("UPDATE episode_notes SET text = 'note', updatedAt = 300")
                args = dict(entryId=1, season=0, episode=2, time=clock)
                self.db.execute(query("markDeleted"), args)
                self.assertEqual(
                    self.db.execute("SELECT text, updatedAt FROM episode_notes").fetchone(),
                    ("", max(clock, 301)),
                )
                self.db.execute(query("writeNote"), dict(args, text="rewritten"))
                self.assertEqual(
                    self.db.execute("SELECT text, updatedAt FROM episode_notes").fetchone(),
                    ("rewritten", max(clock, 301) + 1),
                )
