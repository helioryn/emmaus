import AppKit
import Foundation

/// Everything a chapter handout needs, gathered once so the Markdown and PDF
/// exports cannot drift apart. Mirrors android/.../data/HandoutInputs.
struct HandoutContent {
    var reference: String
    var translationName: String
    var credit: String
    var verses: [(number: Int, text: String)]
    var notes: [Int: String]
    var exportedOn: Date

    func markdown() -> String {
        var out = ""
        out += "# \(reference)\n\n"
        out += "*\(translationName)*\n\n"
        for verse in verses {
            out += "**\(verse.number)** \(verse.text.trimmingCharacters(in: .whitespacesAndNewlines))\n\n"
        }
        if !notes.isEmpty {
            out += "## Notes\n\n"
            for number in notes.keys.sorted() {
                out += "- **\(number)** \(noteText(number))\n"
            }
            out += "\n"
        }
        out += "---\n\n"
        if !credit.isEmpty { out += "Scripture: \(credit)\n" }
        out += "Prepared with Emmaus on \(Handout.dayString(exportedOn))."
        return out
    }

    /// The same content with reading type, for the PDF.
    func attributedText() -> NSAttributedString {
        let body = NSFont.systemFont(ofSize: 11)
        let bold = NSFont.boldSystemFont(ofSize: 11)
        let text = NSMutableAttributedString()
        func add(_ value: String, _ font: NSFont, size: CGFloat? = nil) {
            text.append(NSAttributedString(string: value, attributes: [
                .font: size.map { NSFont.systemFont(ofSize: $0, weight: font.fontDescriptor.symbolicTraits.contains(.bold) ? .bold : .regular) } ?? font,
                .foregroundColor: NSColor(calibratedWhite: 0.13, alpha: 1),
            ]))
        }
        add("\(reference)\n", bold, size: 26)
        add("\(translationName)\n\n", body, size: 13)
        for verse in verses {
            add("\(verse.number) ", bold)
            add("\(verse.text.trimmingCharacters(in: .whitespacesAndNewlines))\n\n", body)
        }
        if !notes.isEmpty {
            add("Notes\n", bold, size: 15)
            for number in notes.keys.sorted() {
                add("\(number)  ", bold)
                add("\(noteText(number))\n", body)
            }
            add("\n", body)
        }
        if !credit.isEmpty { add("Scripture: \(credit)\n", body, size: 9) }
        add("Prepared with Emmaus on \(Handout.dayString(exportedOn)).", body, size: 9)
        return text
    }

    private func noteText(_ number: Int) -> String {
        (notes[number] ?? "").trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "\n", with: " ")
    }
}

enum Handout {
    static func chapter(
        reference: String,
        translationName: String,
        credit: String,
        verses: [(number: Int, text: String)],
        notes: [Int: String],
        exportedOn: Date
    ) -> String {
        HandoutContent(reference: reference, translationName: translationName, credit: credit,
                       verses: verses, notes: notes, exportedOn: exportedOn).markdown()
    }

    static func dayString(_ date: Date) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: date)
    }

    /// Writes the handout as a paginated Letter PDF.
    static func writePDF(_ content: HandoutContent, to url: URL) -> Bool {
        let margin: CGFloat = 56
        let pageWidth: CGFloat = 612
        let width = pageWidth - 2 * margin

        let info = NSPrintInfo()
        info.paperSize = NSSize(width: pageWidth, height: 792)
        info.topMargin = margin
        info.bottomMargin = margin
        info.leftMargin = margin
        info.rightMargin = margin
        info.horizontalPagination = .fit
        info.verticalPagination = .automatic
        info.jobDisposition = .save
        info.dictionary()[NSPrintInfo.AttributeKey.jobSavingURL] = url

        let textView = NSTextView(frame: NSRect(x: 0, y: 0, width: width, height: 100))
        textView.textContainerInset = .zero
        textView.textContainer?.lineFragmentPadding = 0
        textView.textStorage?.setAttributedString(content.attributedText())
        guard let container = textView.textContainer, let layout = textView.layoutManager else { return false }
        container.containerSize = NSSize(width: width, height: .greatestFiniteMagnitude)
        layout.ensureLayout(for: container)
        let used = layout.usedRect(for: container)
        textView.frame = NSRect(x: 0, y: 0, width: width, height: ceil(used.height))

        let operation = NSPrintOperation(view: textView, printInfo: info)
        operation.showsPrintPanel = false
        operation.showsProgressPanel = false
        return operation.run()
    }
}
