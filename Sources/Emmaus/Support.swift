import Foundation

/// Where to send people who want to support the app. Set `donationURL` once a
/// page exists (GitHub Sponsors, Ko-fi, Liberapay). Until then the support
/// card only points at the project, so the app never shows a dead link.
enum Support {
    static let donationURL = "https://paypal.me/nordicnomad73"
    static let projectURL = "https://github.com/helioryn/emmaus"

    static var donationLink: URL? {
        donationURL.isEmpty ? nil : URL(string: donationURL)
    }

    static var projectLink: URL? {
        URL(string: projectURL)
    }

    static var licensingLink: URL? {
        URL(string: projectURL + "/blob/main/COMMERCIAL.md")
    }

    static var sponsorsLink: URL? {
        URL(string: projectURL + "/blob/main/SPONSORS.md")
    }
}
