import Foundation
import UserNotifications

struct ReminderSettings {
    var planOn: Bool
    var verseOn: Bool
    var hour: Int
    var minute: Int
    var planName: String
    var planLength: Int
    var completedDays: Int
}

enum DailyVerses {
    static let all: [(reference: String, text: String)] = [
        ("John 3:16", "For God so loved the world, that he gave his only begotten Son."),
        ("Psalm 23:1", "The LORD is my shepherd; I shall not want."),
        ("Psalm 46:10", "Be still, and know that I am God."),
        ("Proverbs 3:5", "Trust in the LORD with all thine heart."),
        ("Isaiah 40:31", "They that wait upon the LORD shall renew their strength."),
        ("Matthew 11:28", "Come unto me, all ye that labour and are heavy laden."),
        ("Romans 8:28", "All things work together for good to them that love God."),
        ("Philippians 4:6", "Be careful for nothing; but in every thing by prayer."),
        ("Joshua 1:9", "Be strong and of a good courage; be not afraid."),
        ("Psalm 119:105", "Thy word is a lamp unto my feet, and a light unto my path."),
        ("Lamentations 3:23", "Great is thy faithfulness."),
        ("Micah 6:8", "To do justly, and to love mercy, and to walk humbly with thy God."),
        ("John 14:6", "I am the way, the truth, and the life."),
        ("2 Timothy 1:7", "God hath not given us the spirit of fear; but of power, and of love.")
    ]

    static func forOffset(_ offset: Int) -> (reference: String, text: String) {
        let day = Calendar.current.ordinality(of: .day, in: .era, for: Date()) ?? 0
        return all[(day + offset) % all.count]
    }
}

/// Schedules the next two weeks of local notifications. There is no server and
/// no account; everything is computed from the local plan progress.
@MainActor
final class ReminderService {
    static let shared = ReminderService()
    /// Nil when the process is not an .app bundle (unit tests run inside a plain
    /// xctest bundle), where UNUserNotificationCenter would raise.
    private var center: UNUserNotificationCenter? {
        Bundle.main.bundleURL.pathExtension == "app" ? UNUserNotificationCenter.current() : nil
    }
    private let prefix = "emmaus-daily-"
    private let days = 14

    func requestAuthorization() async -> Bool {
        guard let center else { return false }
        return await withCheckedContinuation { continuation in
            center.requestAuthorization(options: [.alert, .sound]) { granted, _ in
                continuation.resume(returning: granted)
            }
        }
    }

    func reschedule(_ settings: ReminderSettings) {
        let ids = (0..<days).map { prefix + "\($0)" }
        center?.removePendingNotificationRequests(withIdentifiers: ids)
        guard settings.planOn || settings.verseOn else { return }

        let calendar = Calendar.current
        for offset in 0..<days {
            guard let date = calendar.date(byAdding: .day, value: offset, to: Date()) else { continue }
            var components = calendar.dateComponents([.year, .month, .day], from: date)
            components.hour = settings.hour
            components.minute = settings.minute

            let content = UNMutableNotificationContent()
            content.title = title(settings, offset: offset)
            content.body = body(settings, offset: offset)
            content.sound = .default

            let trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
            center?.add(UNNotificationRequest(
                identifier: prefix + "\(offset)",
                content: content,
                trigger: trigger
            ))
        }
    }

    func sendTest(_ settings: ReminderSettings) {
        let content = UNMutableNotificationContent()
        content.title = title(settings, offset: 0)
        content.body = body(settings, offset: 0)
        content.sound = .default
        center?.add(UNNotificationRequest(
            identifier: "emmaus-test-\(UUID().uuidString)",
            content: content,
            trigger: nil
        ))
    }

    private func title(_ settings: ReminderSettings, offset: Int) -> String {
        guard settings.planOn else { return "Verse for today" }
        let day = min(settings.completedDays + offset + 1, settings.planLength)
        return "Day \(day) of \(settings.planName)"
    }

    private func body(_ settings: ReminderSettings, offset: Int) -> String {
        let verse = DailyVerses.forOffset(offset)
        if settings.verseOn && settings.planOn {
            return "\(verse.reference) — \(verse.text)"
        }
        if settings.verseOn {
            return "\(verse.reference) — \(verse.text)"
        }
        if settings.completedDays >= settings.planLength {
            return "Plan complete. Pick the next one in Reading Plans whenever you are ready."
        }
        return "\(settings.completedDays) of \(settings.planLength) days done. Continue where you left off."
    }
}
