import Foundation

/// One stop on a guided path.
struct PathStop: Hashable {
    var book: Int
    var chapter: Int
    var verse: Int?
    var prompt: String

    init(book: Int, chapter: Int, verse: Int? = nil, prompt: String = "") {
        self.book = book
        self.chapter = chapter
        self.verse = verse
        self.prompt = prompt
    }
}

/// A short curated reading path with a clear theme.
struct GuidedPath: Identifiable, Hashable {
    let id: String
    let title: String
    let subtitle: String
    let intro: String
    let stops: [PathStop]
    let completionTitle: String
    let completionLine: String
}

/// Curated paths; the same stops and wording are used on Android and desktop.
enum GuidedPaths {
    static let all: [GuidedPath] = [
        GuidedPath(
            id: "emmaus-road",
            title: "The Emmaus Road",
            subtitle: "Luke 24 · Walking with the risen Christ",
            intro: "Two travellers meet a stranger on the road and find their hearts burning as he opens the Scriptures.",
            stops: [
                PathStop(book: 42, chapter: 24, verse: 13, prompt: "The road and the stranger"),
                PathStop(book: 42, chapter: 24, verse: 17, prompt: "He opens the Scriptures"),
                PathStop(book: 42, chapter: 24, verse: 25, prompt: "Slow of heart to believe"),
                PathStop(book: 42, chapter: 24, verse: 27, prompt: "Moses and all the prophets"),
                PathStop(book: 42, chapter: 24, verse: 30, prompt: "He breaks the bread"),
                PathStop(book: 42, chapter: 24, verse: 32, prompt: "Their eyes were opened"),
                PathStop(book: 42, chapter: 24, verse: 33, prompt: "Back to Jerusalem"),
            ],
            completionTitle: "Road Walker",
            completionLine: "You walked the Emmaus road."
        ),
        GuidedPath(
            id: "anxious-days",
            title: "Psalms for Anxious Days",
            subtitle: "Nine quiet places to breathe",
            intro: "A slow walk through the Psalms for days when the heart is heavy or the mind will not settle.",
            stops: [
                PathStop(book: 19, chapter: 23, verse: 1, prompt: "The Lord is my shepherd"),
                PathStop(book: 19, chapter: 4, verse: 8, prompt: "Lie down in peace"),
                PathStop(book: 19, chapter: 27, verse: 1, prompt: "The Lord is my light"),
                PathStop(book: 19, chapter: 34, verse: 4, prompt: "He heard me"),
                PathStop(book: 19, chapter: 42, verse: 11, prompt: "Hope in God"),
                PathStop(book: 19, chapter: 46, verse: 1, prompt: "A present help in trouble"),
                PathStop(book: 19, chapter: 55, verse: 22, prompt: "Cast your burden"),
                PathStop(book: 19, chapter: 94, verse: 19, prompt: "When anxiety is great within me"),
                PathStop(book: 19, chapter: 121, verse: 1, prompt: "I lift my eyes"),
            ],
            completionTitle: "Quiet Heart",
            completionLine: "You made room for peace."
        ),
        GuidedPath(
            id: "sermon-mount",
            title: "The Sermon on the Mount",
            subtitle: "Matthew 5–7 · The way of the kingdom",
            intro: "Jesus sits down on the mountain and describes a life turned toward God and neighbour.",
            stops: [
                PathStop(book: 40, chapter: 5, verse: 3, prompt: "Blessed are the poor in spirit"),
                PathStop(book: 40, chapter: 5, verse: 13, prompt: "Salt and light"),
                PathStop(book: 40, chapter: 5, verse: 43, prompt: "Love your enemies"),
                PathStop(book: 40, chapter: 6, verse: 9, prompt: "How to pray"),
                PathStop(book: 40, chapter: 6, verse: 25, prompt: "Do not be anxious"),
                PathStop(book: 40, chapter: 7, verse: 7, prompt: "Ask, seek, knock"),
                PathStop(book: 40, chapter: 7, verse: 24, prompt: "The house on the rock"),
            ],
            completionTitle: "Mountain Listener",
            completionLine: "You sat with the Sermon on the Mount."
        ),
        GuidedPath(
            id: "heroes-of-faith",
            title: "Heroes of Faith",
            subtitle: "Hebrews 11 · Faith that acted",
            intro: "A roll call of people who trusted God before they could see the end of the story.",
            stops: [
                PathStop(book: 58, chapter: 11, verse: 1, prompt: "What faith is"),
                PathStop(book: 58, chapter: 11, verse: 4, prompt: "Abel offered"),
                PathStop(book: 58, chapter: 11, verse: 8, prompt: "Abraham went out"),
                PathStop(book: 58, chapter: 11, verse: 17, prompt: "Abraham offered Isaac"),
                PathStop(book: 58, chapter: 11, verse: 24, prompt: "Moses chose"),
                PathStop(book: 58, chapter: 11, verse: 30, prompt: "The walls fell"),
                PathStop(book: 58, chapter: 11, verse: 39, prompt: "Commended by faith"),
            ],
            completionTitle: "Faith Walker",
            completionLine: "You walked with the heroes of faith."
        ),
        GuidedPath(
            id: "i-am",
            title: "The I AM Statements",
            subtitle: "John · Seven windows into Jesus",
            intro: "Seven times in John's Gospel Jesus says 'I am' and shows what he gives.",
            stops: [
                PathStop(book: 43, chapter: 6, verse: 35, prompt: "The bread of life"),
                PathStop(book: 43, chapter: 8, verse: 12, prompt: "The light of the world"),
                PathStop(book: 43, chapter: 10, verse: 9, prompt: "The door"),
                PathStop(book: 43, chapter: 10, verse: 11, prompt: "The good shepherd"),
                PathStop(book: 43, chapter: 11, verse: 25, prompt: "The resurrection and the life"),
                PathStop(book: 43, chapter: 14, verse: 6, prompt: "The way, the truth and the life"),
                PathStop(book: 43, chapter: 15, verse: 1, prompt: "The true vine"),
            ],
            completionTitle: "Seven Windows",
            completionLine: "You looked through all seven I AM windows."
        ),
        GuidedPath(
            id: "romans-road",
            title: "Romans: The Heart of the Gospel",
            subtitle: "Romans 1–12 · From need to new life",
            intro: "Paul lays out the problem, the gift and the shape of a life lived in response.",
            stops: [
                PathStop(book: 45, chapter: 1, verse: 16, prompt: "Not ashamed"),
                PathStop(book: 45, chapter: 3, verse: 23, prompt: "All have sinned"),
                PathStop(book: 45, chapter: 5, verse: 8, prompt: "God shows his love"),
                PathStop(book: 45, chapter: 6, verse: 23, prompt: "The free gift"),
                PathStop(book: 45, chapter: 8, verse: 1, prompt: "No condemnation"),
                PathStop(book: 45, chapter: 8, verse: 28, prompt: "All things work together"),
                PathStop(book: 45, chapter: 10, verse: 9, prompt: "Confess and believe"),
                PathStop(book: 45, chapter: 12, verse: 1, prompt: "Living sacrifice"),
            ],
            completionTitle: "Gospel Traveller",
            completionLine: "You walked through Romans."
        ),
    ]

    static func path(_ id: String) -> GuidedPath? { all.first { $0.id == id } }
}

/// A saved chain of passages the reader is following.
struct SavedThread: Identifiable, Hashable {
    var id: String
    var title: String
    var stops: [Location]
    var updatedAt: Double
}
