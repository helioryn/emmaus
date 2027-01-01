import Foundation

enum ThematicPlanLibrary {
    static let definitions: [PlanLibrary.Definition] = [
        PlanLibrary.Definition(id: "theme-anxiety", name: "When You're Anxious", subtitle: "Seven days of Scripture for a worried heart", days: 7, bookRange: 1...66),
        PlanLibrary.Definition(id: "theme-forgiveness", name: "Learning to Forgive", subtitle: "Mercy received, mercy given", days: 7, bookRange: 1...66),
        PlanLibrary.Definition(id: "theme-money", name: "Money and the Heart", subtitle: "What your spending says about your trust", days: 7, bookRange: 1...66),
        PlanLibrary.Definition(id: "theme-marriage-family", name: "Marriage & Family", subtitle: "Love at home, in ordinary moments", days: 7, bookRange: 1...66),
        PlanLibrary.Definition(id: "theme-work", name: "Work That Matters", subtitle: "Diligence, rest, and integrity", days: 7, bookRange: 1...66),
        PlanLibrary.Definition(id: "theme-grief", name: "Walking Through Grief", subtitle: "Lament, hope, and the God who keeps tears", days: 7, bookRange: 1...66),
        PlanLibrary.Definition(id: "theme-prayer", name: "Learning to Pray", subtitle: "Seven days of honest prayer", days: 7, bookRange: 1...66),
        PlanLibrary.Definition(id: "theme-following-jesus", name: "Following Jesus", subtitle: "The cost and the joy of discipleship", days: 7, bookRange: 1...66),
    ]

    static func days(for id: String, books: [Book]) -> [PlanDay]? {
        let source: [(String, String, [Location])]
        switch id {
        case "theme-anxiety": source = [
            ("God hears", "Name the worry out loud in prayer, the way the psalm does, instead of rehearsing it silently.", [Location(book: 19, chapter: 13, verse: nil), Location(book: 19, chapter: 42, verse: nil)]),
            ("Do not be anxious", "Pick one thing you keep gripping and practice handing it over today.", [Location(book: 40, chapter: 6, verse: nil)]),
            ("Peace that guards", "Swap one round of scrolling for prayer with thanksgiving.", [Location(book: 50, chapter: 4, verse: nil)]),
            ("Cast your cares", "Tell a trusted person one burden instead of carrying it alone.", [Location(book: 60, chapter: 5, verse: nil), Location(book: 19, chapter: 55, verse: nil)]),
            ("God is near", "When fear spikes, slow down and remember who is in the room.", [Location(book: 23, chapter: 41, verse: nil), Location(book: 5, chapter: 31, verse: nil)]),
            ("Be still", "Sit quietly for five minutes. No fixing, no planning.", [Location(book: 19, chapter: 46, verse: nil), Location(book: 19, chapter: 62, verse: nil)]),
            ("Jesus calms storms", "What storm are you treating as bigger than Jesus?", [Location(book: 41, chapter: 4, verse: nil), Location(book: 19, chapter: 107, verse: nil)]),
        ]
        case "theme-forgiveness": source = [
            ("Forgiven people forgive", "Where are you collecting a debt God already cancelled for you?", [Location(book: 40, chapter: 18, verse: nil)]),
            ("Joseph forgives", "What would it cost you to bless instead of punish?", [Location(book: 1, chapter: 45, verse: nil), Location(book: 1, chapter: 50, verse: nil)]),
            ("The prodigal father", "Who needs you to run toward them, not wait for an apology?", [Location(book: 42, chapter: 15, verse: nil)]),
            ("Bless your enemies", "Pray by name for one person who has wronged you.", [Location(book: 42, chapter: 6, verse: nil), Location(book: 45, chapter: 12, verse: nil)]),
            ("Confession frees", "Confess one hidden thing to God, and to a person if needed.", [Location(book: 19, chapter: 32, verse: nil), Location(book: 62, chapter: 1, verse: nil)]),
            ("Reconcile quickly", "Send the message you have been avoiding.", [Location(book: 40, chapter: 5, verse: nil), Location(book: 49, chapter: 4, verse: nil)]),
            ("Forgive as forgiven", "Let the size of God's mercy set the size of yours today.", [Location(book: 51, chapter: 3, verse: nil), Location(book: 19, chapter: 103, verse: nil)]),
        ]
        case "theme-money": source = [
            ("Money is a tool", "Check one account and ask what it says about your trust.", [Location(book: 40, chapter: 6, verse: nil), Location(book: 54, chapter: 6, verse: nil)]),
            ("The rich fool", "What are you storing up that cannot follow you?", [Location(book: 42, chapter: 12, verse: nil)]),
            ("Generosity loosens grip", "Give something away today on purpose, quietly.", [Location(book: 47, chapter: 9, verse: nil), Location(book: 44, chapter: 20, verse: nil)]),
            ("Contentment learned", "List three things you already have that money did not buy.", [Location(book: 50, chapter: 4, verse: nil), Location(book: 58, chapter: 13, verse: nil)]),
            ("Honest work, honest weights", "Is there a corner you cut that needs straightening?", [Location(book: 20, chapter: 11, verse: nil), Location(book: 20, chapter: 16, verse: nil)]),
            ("Care for the poor", "Notice one person in need and meet a concrete need.", [Location(book: 20, chapter: 19, verse: nil), Location(book: 59, chapter: 2, verse: nil)]),
            ("Treasure in heaven", "Spend time or money today on something that outlasts you.", [Location(book: 40, chapter: 6, verse: nil), Location(book: 19, chapter: 49, verse: nil)]),
        ]
        case "theme-marriage-family": source = [
            ("One flesh", "Treat your spouse as your own body today, not an opponent.", [Location(book: 1, chapter: 2, verse: nil), Location(book: 49, chapter: 5, verse: nil)]),
            ("Love that lays down", "Do one unseen act of service at home.", [Location(book: 49, chapter: 5, verse: nil), Location(book: 43, chapter: 13, verse: nil)]),
            ("Words that build", "Replace one criticism with a specific encouragement.", [Location(book: 49, chapter: 4, verse: nil), Location(book: 20, chapter: 15, verse: nil)]),
            ("Patience at home", "Slow your reply. Listen twice as long as you speak.", [Location(book: 59, chapter: 1, verse: nil), Location(book: 51, chapter: 3, verse: nil)]),
            ("Raising children", "Teach one true thing in an ordinary moment today.", [Location(book: 5, chapter: 6, verse: nil), Location(book: 19, chapter: 127, verse: nil)]),
            ("Honor your parents", "Call, thank, or forgive a parent today.", [Location(book: 2, chapter: 20, verse: nil), Location(book: 49, chapter: 6, verse: nil)]),
            ("A house on rock", "What is your home actually built on this week?", [Location(book: 40, chapter: 7, verse: nil), Location(book: 19, chapter: 101, verse: nil)]),
        ]
        case "theme-work": source = [
            ("Work as worship", "Do today's plainest task as an offering, not a performance.", [Location(book: 51, chapter: 3, verse: nil), Location(book: 1, chapter: 2, verse: nil)]),
            ("Diligence without panic", "Work steadily; leave the outcome where it belongs.", [Location(book: 20, chapter: 6, verse: nil), Location(book: 19, chapter: 127, verse: nil)]),
            ("Rest is commanded", "Stop working at a set time and trust God with the rest.", [Location(book: 2, chapter: 20, verse: nil), Location(book: 40, chapter: 11, verse: nil)]),
            ("Integrity when unseen", "Refuse one shortcut nobody would catch.", [Location(book: 20, chapter: 10, verse: nil), Location(book: 20, chapter: 11, verse: nil)]),
            ("Serving people, not ego", "Help a coworker succeed at your own expense of credit.", [Location(book: 41, chapter: 10, verse: nil), Location(book: 50, chapter: 2, verse: nil)]),
            ("When work is hard", "Bring the unfairness to God before bringing it to everyone else.", [Location(book: 19, chapter: 73, verse: nil), Location(book: 21, chapter: 3, verse: nil)]),
            ("Fruit that lasts", "Ask what your work is building that will still matter.", [Location(book: 43, chapter: 15, verse: nil), Location(book: 19, chapter: 90, verse: nil)]),
        ]
        case "theme-grief": source = [
            ("God keeps tears", "Let yourself grieve honestly; God is not embarrassed by it.", [Location(book: 19, chapter: 56, verse: nil), Location(book: 19, chapter: 34, verse: nil)]),
            ("Jesus wept", "Bring your loss to Jesus as it is, not tidied up.", [Location(book: 43, chapter: 11, verse: nil)]),
            ("Hope in the valley", "Walk, do not camp. Name one next small step.", [Location(book: 19, chapter: 23, verse: nil), Location(book: 19, chapter: 42, verse: nil)]),
            ("Lament is prayer", "Pray the complaint instead of swallowing it.", [Location(book: 25, chapter: 3, verse: nil), Location(book: 19, chapter: 13, verse: nil)]),
            ("Comfort received, comfort given", "Accept help today; offer it when you can.", [Location(book: 47, chapter: 1, verse: nil)]),
            ("Death is not the end", "Let resurrection, not the grave, have the last word today.", [Location(book: 46, chapter: 15, verse: nil), Location(book: 52, chapter: 4, verse: nil)]),
            ("All things new", "Picture the ending God promised and rest in it.", [Location(book: 66, chapter: 21, verse: nil), Location(book: 66, chapter: 22, verse: nil)]),
        ]
        case "theme-prayer": source = [
            ("The Lord's prayer", "Pray it slowly, one line at a time, meaning each.", [Location(book: 40, chapter: 6, verse: nil)]),
            ("Pray in secret", "Find a hidden place and be honest there.", [Location(book: 40, chapter: 6, verse: nil), Location(book: 19, chapter: 139, verse: nil)]),
            ("Persist", "Ask again for the thing you gave up asking for.", [Location(book: 42, chapter: 18, verse: nil), Location(book: 42, chapter: 11, verse: nil)]),
            ("Pray Scripture back", "Turn one verse from today into your own prayer.", [Location(book: 19, chapter: 19, verse: nil), Location(book: 19, chapter: 119, verse: nil)]),
            ("Intercede for others", "Pray by name for three people who cannot repay you.", [Location(book: 54, chapter: 2, verse: nil), Location(book: 49, chapter: 6, verse: nil)]),
            ("When words fail", "Sit in silence and let the Spirit carry it.", [Location(book: 45, chapter: 8, verse: nil), Location(book: 19, chapter: 62, verse: nil)]),
            ("Thanksgiving first", "Thank God for five specific things before asking for one.", [Location(book: 52, chapter: 5, verse: nil), Location(book: 19, chapter: 100, verse: nil)]),
        ]
        case "theme-following-jesus": source = [
            ("Come and see", "Follow first; understanding grows on the road.", [Location(book: 43, chapter: 1, verse: nil), Location(book: 41, chapter: 1, verse: nil)]),
            ("Count the cost", "What is following Jesus asking you to release?", [Location(book: 42, chapter: 14, verse: nil), Location(book: 41, chapter: 8, verse: nil)]),
            ("Deny yourself", "Choose someone else's good over your comfort once today.", [Location(book: 40, chapter: 16, verse: nil), Location(book: 50, chapter: 2, verse: nil)]),
            ("Abide", "Stay close instead of striving. Read slowly, pray honestly.", [Location(book: 43, chapter: 15, verse: nil)]),
            ("Love your neighbor", "Do a concrete kindness for a literal neighbor.", [Location(book: 42, chapter: 10, verse: nil), Location(book: 43, chapter: 13, verse: nil)]),
            ("Make disciples", "Share one true thing about Jesus with one person.", [Location(book: 40, chapter: 28, verse: nil), Location(book: 44, chapter: 1, verse: nil)]),
            ("Endure to the end", "Keep going. Faithfulness over feelings.", [Location(book: 58, chapter: 12, verse: nil), Location(book: 66, chapter: 2, verse: nil)]),
        ]
        default: return nil
        }
        return source.enumerated().map { index, day in
            PlanDay(plan: id, day: index + 1, readings: day.2, label: PlanLibrary.label(for: day.2, books: books), focus: day.0, prompt: day.1)
        }
    }
}
