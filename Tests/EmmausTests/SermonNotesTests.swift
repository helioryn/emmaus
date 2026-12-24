import XCTest
@testable import Emmaus

/// Sermon Notes mode: shared model semantics (matching the Android/desktop
/// Kotlin tests), reference scanning/hints/ranges, export, grouping and the
/// `sermon_notes` store + local photo copies.
final class SermonNotesTests: XCTestCase {
    private let hasVerse: (Int, Int, Int) -> Bool = { book, chapter, verse in
        switch (book, chapter) {
        case (43, 3): return (1...36).contains(verse)
        case (45, 8): return (1...39).contains(verse)
        case (46, 13): return (1...13).contains(verse)
        case (19, 23): return (1...6).contains(verse)
        case (65, 1): return (1...25).contains(verse)
        default: return false
        }
    }

    private func makeStore() throws -> (UserStore, URL) {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-sermon-notes-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        let file = dir.appendingPathComponent("user.db")
        return (UserStore(path: file), file)
    }

    // MARK: - Entries and prefixes

    func testPrefixShortcutsSetTheEntryKind() {
        XCTAssertEqual(SermonNotes.parsePrefix("* Stay in Christ").kind, SermonNotes.kindPoint)
        XCTAssertEqual(SermonNotes.parsePrefix("* Stay in Christ").text, "Stay in Christ")
        XCTAssertEqual(SermonNotes.parsePrefix("[ ] Call the family").kind, SermonNotes.kindTodo)
        XCTAssertEqual(SermonNotes.parsePrefix("- [ ] Read Psalm 23").kind, SermonNotes.kindTodo)
        XCTAssertEqual(SermonNotes.parsePrefix("? Why now?").kind, SermonNotes.kindQuestion)
        XCTAssertEqual(SermonNotes.parsePrefix("! For the sick").kind, SermonNotes.kindPrayer)
        XCTAssertNil(SermonNotes.parsePrefix("Plain note").kind)
        XCTAssertEqual(SermonNotes.parsePrefix("Plain note").text, "Plain note")
        XCTAssertNil(SermonNotes.parsePrefix("*emphasis*").kind)

        var note = SermonNote()
        note = SermonNotes.addEntry(note, kind: SermonNotes.kindNote, raw: "* Grace is free", now: 100)
        XCTAssertEqual(note.entries.count, 1)
        XCTAssertEqual(note.entries.first?.kind, SermonNotes.kindPoint)
        XCTAssertEqual(note.entries.first?.text, "Grace is free")
        XCTAssertEqual(note.entries.first?.created, 100)
        let blank = SermonNotes.addEntry(note, kind: SermonNotes.kindTodo, raw: "   ", now: 200)
        XCTAssertEqual(blank.entries.count, note.entries.count)
    }

    func testEntryHelpersRemoveUpdateKindAndPhotos() {
        var base = SermonNote(title: "Sunday")
        base = SermonNotes.addEntry(base, kind: SermonNotes.kindTodo, raw: "Call Bob")
        base = SermonNotes.addEntry(base, kind: SermonNotes.kindNote, raw: "Grace in John 3:16", now: 5)
        let first = base.entries[0]
        let kind = SermonNotes.setEntryKind(base, entryId: first.id, kind: SermonNotes.kindPrayer)
        XCTAssertEqual(kind.entries[0].kind, SermonNotes.kindPrayer)
        XCTAssertEqual(kind.entries[1].kind, SermonNotes.kindNote)
        let edited = SermonNotes.updateEntry(kind, entryId: first.id, text: "Call Bob tonight")
        XCTAssertEqual(edited.entries[0].text, "Call Bob tonight")
        let removed = SermonNotes.removeEntry(edited, entryId: first.id)
        XCTAssertEqual(removed.entries.count, 1)

        let withPhoto = SermonNotes.addPhoto(SermonNote(), path: "/tmp/slide.jpg")
        XCTAssertEqual(withPhoto.photos, ["/tmp/slide.jpg"])
        XCTAssertEqual(SermonNotes.addPhoto(withPhoto, path: "/tmp/slide.jpg").photos, ["/tmp/slide.jpg"])
        XCTAssertTrue(SermonNotes.removePhoto(withPhoto, path: "/tmp/slide.jpg").photos.isEmpty)

        XCTAssertTrue(SermonNotes.needsSave(withPhoto, stored: nil))
        var stamped = withPhoto
        stamped.updated = 10
        XCTAssertFalse(SermonNotes.needsSave(stamped, stored: withPhoto))
        var changed = withPhoto
        changed.title = "Changed"
        XCTAssertTrue(SermonNotes.needsSave(changed, stored: withPhoto))
    }

    // MARK: - Scanner, hints and ranges

    func testScannerFindsReferencesAndRejectsInvalidOnes() {
        let text = "Grace in John 3:16-18 and Rom 8:1 today"
        let segments = SermonNotes.splitSegments(text, hasVerse: hasVerse)
        XCTAssertEqual(segments.count, 5)
        XCTAssertEqual(segments[0], .text("Grace in "))
        guard case .chip(let first) = segments[1] else {
            return XCTFail("expected first chip")
        }
        XCTAssertEqual(first.reference, SermonVerseRef(book: 43, chapter: 3, verse: 16, endVerse: 18))
        XCTAssertEqual(first.label, "John 3:16–18")
        let ns = text as NSString
        XCTAssertEqual(ns.substring(with: NSRange(location: first.start, length: first.end - first.start)), "John 3:16-18")
        XCTAssertEqual(segments[2], .text(" and "))
        guard case .chip(let second) = segments[3] else {
            return XCTFail("expected second chip")
        }
        XCTAssertEqual(second.reference, SermonVerseRef(book: 45, chapter: 8, verse: 1, endVerse: nil))
        XCTAssertEqual(second.label, "Romans 8:1")
        XCTAssertEqual(segments[4], .text(" today"))

        XCTAssertEqual(
            SermonNotes.chips("read ps 23 and 1 cor 13:4-7", hasVerse: hasVerse).map { $0.label },
            ["Psalms 23", "1 Corinthians 13:4–7"]
        )
        let jude = SermonNotes.chips("Jude 3", hasVerse: hasVerse)
        XCTAssertEqual(jude.count, 1)
        XCTAssertEqual(jude.first?.reference, SermonVerseRef(book: 65, chapter: 1, verse: 3, endVerse: nil))
        XCTAssertEqual(SermonNotes.chips("Song of Solomon 2:1", hasVerse: hasVerse).first?.label, "Song of Solomon 2:1")
        XCTAssertTrue(SermonNotes.chips("I am 6 years old and read 3 books", hasVerse: hasVerse).isEmpty)
        XCTAssertTrue(SermonNotes.chips("we waited 2 days", hasVerse: hasVerse).isEmpty)
        XCTAssertTrue(SermonNotes.chips("John 99:1", hasVerse: hasVerse).isEmpty)
        XCTAssertTrue(SermonNotes.chips("John 3:999", hasVerse: hasVerse).isEmpty)
        XCTAssertTrue(SermonNotes.chips("John 3:16-999", hasVerse: hasVerse).isEmpty)
        XCTAssertTrue(SermonNotes.chips("John 3:18-16", hasVerse: hasVerse).isEmpty)
        XCTAssertTrue(SermonNotes.chips("John 3:16-4:2", hasVerse: hasVerse).isEmpty)
        XCTAssertTrue(SermonNotes.chips("John 3-4", hasVerse: hasVerse).isEmpty)
    }

    func testNormalizeAndHintsMatchTheScanner() {
        XCTAssertEqual(
            SermonNotes.normalizeReferences("Read john 3:16-18 and rom 8:1", hasVerse: hasVerse),
            "Read John 3:16–18 and Romans 8:1"
        )
        XCTAssertEqual(
            SermonNotes.normalizeReferences("John 99:1 stays as typed", hasVerse: hasVerse),
            "John 99:1 stays as typed"
        )
        XCTAssertNil(SermonNotes.referenceHint("", hasVerse: hasVerse))
        XCTAssertNil(SermonNotes.referenceHint("just some words", hasVerse: hasVerse))
        XCTAssertNil(SermonNotes.referenceHint("John 3:16-18", hasVerse: hasVerse))
        XCTAssertEqual(SermonNotes.referenceHint("Read John 99:1", hasVerse: hasVerse), Optional(SermonReferenceIssue.badChapter))
        XCTAssertEqual(SermonNotes.referenceHint("John 3:999", hasVerse: hasVerse), Optional(SermonReferenceIssue.missingVerse))
        XCTAssertEqual(SermonNotes.referenceHint("John 3:18-16", hasVerse: hasVerse), Optional(SermonReferenceIssue.badRange))
        XCTAssertEqual(SermonNotes.referenceHint("John 3:1-51", hasVerse: hasVerse), Optional(SermonReferenceIssue.badRange))
        XCTAssertNil(SermonNotes.referenceHint("I am 6", hasVerse: hasVerse))
        XCTAssertNil(SermonNotes.referenceHint("Ps 23", hasVerse: hasVerse))
    }

    func testChipRangesCanBeAdjustedAndValidated() {
        let text = "Read John 3:16 today"
        guard let chip = SermonNotes.chips(text, hasVerse: hasVerse).first else {
            return XCTFail("expected chip")
        }
        let extended = SermonNotes.setChipRange(
            text, start: chip.start, end: chip.end, reference: chip.reference,
            newEndVerse: 18, hasVerse: hasVerse
        )
        XCTAssertEqual(extended, "Read John 3:16–18 today")
        guard let extended, let back = SermonNotes.chips(extended, hasVerse: hasVerse).first else {
            return XCTFail("expected extended chip")
        }
        XCTAssertEqual(
            SermonNotes.setChipRange(
                extended, start: back.start, end: back.end, reference: back.reference,
                newEndVerse: nil, hasVerse: hasVerse
            ),
            "Read John 3:16 today"
        )
        XCTAssertEqual(
            SermonNotes.setChipRange(
                extended, start: back.start, end: back.end, reference: back.reference,
                newEndVerse: 16, hasVerse: hasVerse
            ),
            "Read John 3:16 today"
        )
        XCTAssertNil(SermonNotes.setChipRange(text, start: chip.start, end: chip.end, reference: chip.reference, newEndVerse: 15, hasVerse: hasVerse))
        XCTAssertNil(SermonNotes.setChipRange(text, start: chip.start, end: chip.end, reference: chip.reference, newEndVerse: 37, hasVerse: hasVerse))
        XCTAssertNil(SermonNotes.setChipRange(text, start: chip.start, end: chip.end, reference: chip.reference, newEndVerse: 999, hasVerse: hasVerse))
        XCTAssertNil(SermonNotes.setChipRange(text, start: -1, end: chip.end, reference: chip.reference, newEndVerse: 18, hasVerse: hasVerse))
    }

    // MARK: - JSON and Markdown

    func testJsonRoundTripAndSafeParsing() throws {
        var original = SermonNote(
            id: "n1",
            title: "The true vine",
            series: "Abide",
            preacher: "Pastor Ada",
            church: "Grace Chapel",
            dateISO: "2026-12-24",
            photos: ["/data/slide.jpg"],
            updated: 42
        )
        original = SermonNotes.addEntry(original, kind: SermonNotes.kindPoint, raw: "Stay in the vine", now: 7)
        original = SermonNotes.addEntry(original, kind: SermonNotes.kindNote, raw: "John 15:1-11", now: 8)
        let restored = SermonNotes.fromDictionary(SermonNotes.toDictionary(original))
        XCTAssertEqual(restored, original)

        let entries = SermonNotes.decodeEntries(SermonNotes.encodeEntries(original.entries))
        XCTAssertEqual(entries, original.entries)
        var badEntries = original.entries.map { ["id": $0.id, "kind": "nonsense", "text": $0.text, "created": $0.created] as [String: Any] }
        badEntries.append(["id": "blank", "kind": "bogus", "text": "   ", "created": 0])
        let encodedBad = try JSONSerialization.data(withJSONObject: badEntries, options: [])
        let decodedBad = SermonNotes.decodeEntries(String(data: encodedBad, encoding: .utf8))
        XCTAssertEqual(decodedBad.count, 2)
        XCTAssertEqual(decodedBad.last?.kind, SermonNotes.kindNote)

        let exported = SermonNotes.exportJson(original)
        let object = try XCTUnwrap(JSONSerialization.jsonObject(with: Data(exported.utf8)) as? [String: Any])
        XCTAssertEqual(object["title"] as? String, "The true vine")
        XCTAssertEqual((object["entries"] as? [[String: Any]])?.count, 2)
        XCTAssertNil(SermonNotes.fromDictionary(["title": "no id"]))
    }

    func testMarkdownExportGroupsByKindAndEscapesTheTitle() {
        var note = SermonNote(
            title: "The *true* vine",
            series: "Abide",
            preacher: "Pastor Ada",
            church: "Grace Chapel",
            dateISO: "2026-12-24",
            photos: ["/home/ada/slide.jpg"]
        )
        note.entries = [
            SermonNoteEntry(id: "1", kind: SermonNotes.kindPoint, text: "Stay in the vine"),
            SermonNoteEntry(id: "2", kind: SermonNotes.kindNote, text: "Read john 3:16-18\nand rest"),
            SermonNoteEntry(id: "3", kind: SermonNotes.kindTodo, text: "Call the family"),
            SermonNoteEntry(id: "4", kind: SermonNotes.kindQuestion, text: "What does fruit mean?"),
            SermonNoteEntry(id: "5", kind: SermonNotes.kindPrayer, text: "For the sick")
        ]
        let md = SermonNotes.markdown(note)
        XCTAssertTrue(md.hasPrefix("# The \\*true\\* vine\n"))
        XCTAssertTrue(md.contains("*Abide*"))
        XCTAssertTrue(md.contains("**Pastor Ada · Grace Chapel**"))
        XCTAssertTrue(md.contains("**Date:** 2026-12-24"))
        XCTAssertTrue(md.contains("## Main points\n\n1. Stay in the vine"))
        XCTAssertTrue(md.contains("## Notes\n\nRead John 3:16–18\nand rest"))
        XCTAssertTrue(md.contains("## To-dos\n\n- [ ] Call the family"))
        XCTAssertTrue(md.contains("## Questions\n\n- What does fruit mean?"))
        XCTAssertTrue(md.contains("## Prayers\n\n- For the sick"))
        XCTAssertTrue(md.contains("## Photos\n\n- /home/ada/slide.jpg"))
        XCTAssertTrue(md.hasSuffix("\n"))
        XCTAssertEqual(SermonNotes.markdown(SermonNote()), "# Untitled sermon note\n")
    }

    // MARK: - Grouping, tags and backlinks

    func testReferencedVersesBacklinksDatesAndTags() {
        var first = SermonNote(
            id: "a",
            title: "Abide",
            series: "Vine",
            preacher: "Ada",
            church: "Grace",
            dateISO: "2026-12-24",
            updated: 10
        )
        first.entries = [
            SermonNoteEntry(id: "1", kind: SermonNotes.kindNote, text: "John 3:16-18 and John 3:16"),
            SermonNoteEntry(id: "2", kind: SermonNotes.kindNote, text: "Ps 23")
        ]
        var second = SermonNote(
            id: "b",
            title: "Second",
            series: "Vine",
            preacher: "Ben",
            church: "Grace",
            dateISO: "2026-12-24",
            updated: 20
        )
        second.entries = [SermonNoteEntry(id: "3", kind: SermonNotes.kindNote, text: "Romans 8:1")]
        let older = SermonNote(id: "c", title: "Older", dateISO: "2026-12-10", updated: 5)

        XCTAssertEqual(
            SermonNotes.referencedVerses(first, hasVerse: hasVerse).map { $0.label },
            ["John 3:16–18", "John 3:16", "Psalms 23"]
        )
        let links = SermonNotes.backlinks([first, second, older])
        XCTAssertEqual(links["43-3-16"], ["Abide"])
        XCTAssertEqual(links["43-3-18"], ["Abide"])
        XCTAssertNil(links["19-23-1"])
        XCTAssertEqual(links["45-8-1"], ["Second"])

        let grouped = SermonNotes.groupByDate([first, second, older])
        XCTAssertEqual(grouped.map { $0.date }, ["2026-12-24", "2026-12-10"])
        XCTAssertEqual(grouped.first?.notes.map { $0.id }, ["b", "a"])
        XCTAssertEqual(SermonNotes.tagValues([first, second], field: "preacher"), ["Ada", "Ben"])
        XCTAssertEqual(SermonNotes.tagValues([first, second], field: "series"), ["Vine"])
        XCTAssertTrue(SermonNotes.hasTag(first, field: "church", value: "grace"))
        XCTAssertFalse(SermonNotes.hasTag(older, field: "series", value: "Vine"))
    }

    // MARK: - Store and photos

    func testStorePersistsSermonNotesAndReloadsFromDisk() throws {
        let (store, file) = try makeStore()
        var note = SermonNote(title: "Sunday", series: "Vine", preacher: "Ada", church: "Grace", dateISO: "2026-12-24")
        note = SermonNotes.addEntry(note, kind: SermonNotes.kindNote, raw: "John 3:16", now: 1)
        note = SermonNotes.addPhoto(note, path: "/tmp/slide.jpg")
        XCTAssertTrue(store.saveSermonNote(note))
        XCTAssertEqual(store.sermonNotes.count, 1)
        XCTAssertGreaterThan(store.sermonNotes.first?.updated ?? 0, 0)
        XCTAssertEqual(store.sermonNote(id: note.id)?.entries.first?.text, "John 3:16")

        let reopened = UserStore(path: file)
        XCTAssertNil(reopened.lastError)
        XCTAssertEqual(reopened.sermonNotes.count, 1)
        XCTAssertEqual(reopened.sermonNotes.first?.title, "Sunday")
        XCTAssertEqual(reopened.sermonNotes.first?.series, "Vine")
        XCTAssertEqual(reopened.sermonNotes.first?.entries.first?.text, "John 3:16")
        XCTAssertEqual(reopened.sermonNotes.first?.photos, ["/tmp/slide.jpg"])

        reopened.deleteSermonNote(note.id)
        XCTAssertTrue(reopened.sermonNotes.isEmpty)
        XCTAssertTrue(UserStore(path: file).sermonNotes.isEmpty)
    }

    func testPhotosAreCopiedLocallyAndOnlyOwnedCopiesAreRemoved() throws {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-sermon-photos-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        let source = dir.appendingPathComponent("slide.png")
        try Data([1, 2, 3]).write(to: source)
        let photos = dir.appendingPathComponent("sermon-photos", isDirectory: true)

        guard let imported = SermonPhotoStore.importPhoto(from: source, into: photos) else {
            return XCTFail("photo should import")
        }
        XCTAssertTrue(FileManager.default.fileExists(atPath: imported))
        XCTAssertTrue(imported.hasPrefix(photos.path))

        let text = dir.appendingPathComponent("notes.txt")
        try Data("hello".utf8).write(to: text)
        XCTAssertNil(SermonPhotoStore.importPhoto(from: text, into: photos))
        XCTAssertNil(SermonPhotoStore.importPhoto(from: dir.appendingPathComponent("missing.jpg"), into: photos))

        XCTAssertTrue(SermonPhotoStore.removeOwned(imported, in: photos))
        XCTAssertFalse(FileManager.default.fileExists(atPath: imported))
        XCTAssertTrue(FileManager.default.fileExists(atPath: source.path))
        XCTAssertFalse(SermonPhotoStore.removeOwned(source.path, in: photos))
        XCTAssertTrue(FileManager.default.fileExists(atPath: source.path))
    }
}
