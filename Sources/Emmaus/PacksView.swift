import SwiftUI

struct PacksView: View {
    @EnvironmentObject var app: AppState

    var body: some View {
        let t = app.theme
        VStack(spacing: 0) {
            SectionHeaderBar(
                title: "Translations",
                subtitle: "41 offline Bibles. The core is built in; add the rest as packs.",
                theme: t
            )
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    HStack(spacing: 10) {
                        Text("\(app.installedPackCount) imported packs")
                            .font(.system(size: 10.5))
                            .foregroundColor(t.secondary)
                        Spacer()
                        Button("Refresh") { app.loadPackCatalog(force: true) }
                            .buttonStyle(SoftButtonStyle(theme: t))
                    }

                    if let error = app.packCatalogError {
                        Text(error)
                            .font(.system(size: 11))
                            .foregroundColor(t.red)
                    }

                    if app.packCatalogLoading && app.packCatalog.isEmpty {
                        ProgressView().frame(maxWidth: .infinity).padding(.vertical, 40)
                    } else {
                        VStack(spacing: 7) {
                            ForEach(app.packCatalog) { pack in
                                row(pack, theme: t)
                            }
                        }
                    }

                    Text("Packs are data files with the same verses and search tables as the library. Downloads are checked against the manifest hash before they are installed.")
                        .font(.system(size: 9.5))
                        .foregroundColor(t.secondary.opacity(0.8))
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(.horizontal, 28)
                .padding(.vertical, 18)
                .frame(maxWidth: 860)
                .frame(maxWidth: .infinity)
            }
        }
        .background(t.bg)
        .onAppear { app.loadPackCatalog() }
    }

    private func row(_ pack: RemotePack, theme t: Theme) -> some View {
        let packInstalled = app.bible.packs?.isInstalled(pack.code) == true
        let bundled = !packInstalled && app.bible.isInstalled(pack.code)
        let downloading = app.downloadingPacks.contains(pack.code)
        return HStack(spacing: 10) {
            Text(pack.code)
                .font(.system(size: 9.5, weight: .bold, design: .monospaced))
                .foregroundColor(t.accent)
                .frame(width: 42, alignment: .leading)
            VStack(alignment: .leading, spacing: 2) {
                Text(pack.name)
                    .font(.system(size: 11.5, weight: .medium))
                    .foregroundColor(t.ink)
                    .lineLimit(1)
                Text(bundled ? "Bundled with this build" : pack.sizeLabel)
                    .font(.system(size: 9))
                    .foregroundColor(t.secondary)
            }
            Spacer()
            if downloading {
                ProgressView().controlSize(.small)
            } else if packInstalled {
                Button {
                    app.removePack(pack.code)
                } label: {
                    Image(systemName: "trash")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                }
                .buttonStyle(.plain)
                .help("Remove the \(pack.code) pack")
                .accessibilityLabel("Remove \(pack.name)")
            } else if !bundled {
                Button("Download") { app.downloadPack(pack) }
                    .buttonStyle(SoftButtonStyle(theme: t))
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .background(RoundedRectangle(cornerRadius: 9).fill(t.card))
        .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(t.border.opacity(0.6), lineWidth: 0.6))
    }
}
