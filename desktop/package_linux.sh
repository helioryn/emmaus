#!/bin/bash
# Build the Linux distributables: .deb, .rpm, a real AppImage and a portable
# tarball. Run on Linux; the AppImage tool is downloaded and checksum-verified.
#
#   bash package_linux.sh            # version from build.gradle.kts
#   bash package_linux.sh 1.0.6      # explicit version
#   EMMAUS_DIST=/tmp/out bash package_linux.sh
set -euo pipefail
cd "$(dirname "$0")"

VERSION="${1:-$(grep -m1 '^version = ' build.gradle.kts | sed -E 's/.*"([^"]+)".*/\1/')}"
OUT="${EMMAUS_DIST:-../dist}"
mkdir -p "$OUT"

echo "Building Linux packages for $VERSION..."
./gradlew test packageDeb packageRpm createDistributable \
    --no-daemon --stacktrace

DEB=$(find build/compose/binaries/main/deb -maxdepth 1 -name '*.deb' | head -1)
RPM=$(find build/compose/binaries/main/rpm -maxdepth 1 -name '*.rpm' | head -1)
APPDIR=$(find build/compose/binaries/main/app -maxdepth 1 -mindepth 1 -type d | head -1)

for artifact in "$DEB" "$RPM" "$APPDIR"; do
    [ -e "$artifact" ] || {
        echo "missing package output: ${artifact:-<none>}" >&2
        echo "check that rpm and dpkg-dev are installed" >&2
        exit 1
    }
done

WORK="$(mktemp -d)"
APP_ROOT=""
cleanup() {
    rm -rf "$WORK"
    [ -z "$APP_ROOT" ] || rm -rf "$APP_ROOT"
}
trap cleanup EXIT

# A standard freedesktop launcher in /usr/share/applications; jpackage relies on
# xdg-desktop-menu in the postinst instead, which fails when no XDG menu
# directories exist (headless installs, minimal containers).
#
# X-EmmausBible is not a registered category: the menu integration below uses
# it to put Emmaus in its own "Emmaus Bible" submenu, while Education and
# Literature keep it discoverable on desktops that ignore XFCE's menu layout.
write_desktop_entry() {
    local root="$1" applications="$1/usr/share/applications"
    mkdir -p "$applications"
    chmod 755 "$root/usr" "$root/usr/share" "$applications"
    cat > "$applications/emmaus.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=Emmaus
Comment=A free, offline study Bible
Exec=/opt/emmaus/bin/Emmaus
Icon=/opt/emmaus/lib/Emmaus.png
Terminal=false
Categories=Education;Literature;X-EmmausBible;
StartupNotify=true
EOF
    chmod 644 "$applications/emmaus.desktop"
}

# XFCE's applications menu (/etc/xdg/menus/xfce-applications.menu) ends with
# <DefaultMergeDirs/>, which merges every *.menu file in
# $XDG_CONFIG_DIRS/menus/applications-merged (garcon treats xfce-applications.menu
# as the applications menu when XDG_MENU_PREFIX is unset) and
# ~/.config/menus/applications-merged. That lets us add a top-level "Emmaus
# Bible" submenu without replacing the vendor menu file, so package upgrades of
# xfce4-panel/xfdesktop keep their menu and uninstalling removes the submenu.
#
# The merged file also re-opens the existing Education submenu to exclude
# emmaus.desktop: garcon consolidates submenus with the same name, so Emmaus is
# not listed twice (once under "Emmaus Bible" and once under Education).
write_menu_integration() {
    local root="$1"
    local merged="$1/etc/xdg/menus/applications-merged"
    local directories="$1/usr/share/desktop-directories"
    mkdir -p "$merged" "$directories"
    chmod 755 "$root/etc" "$root/etc/xdg" "$root/etc/xdg/menus" "$merged" \
        "$root/usr" "$root/usr/share" "$directories"
    cat > "$directories/emmaus-bible.directory" <<'EOF'
[Desktop Entry]
Version=1.0
Type=Directory
Name=Emmaus Bible
Comment=A free, offline study Bible
EOF
    chmod 644 "$directories/emmaus-bible.directory"
    cat > "$merged/emmaus-bible.menu" <<'EOF'
<!DOCTYPE Menu PUBLIC "-//freedesktop//DTD Menu 1.0//EN"
  "http://www.freedesktop.org/standards/menu-spec/1.0/menu.dtd">
<Menu>
  <Name>Applications</Name>
  <!-- Top-level "Emmaus Bible" submenu with the Emmaus launcher. -->
  <Menu>
    <Name>EmmausBible</Name>
    <Directory>emmaus-bible.directory</Directory>
    <Include>
      <Category>X-EmmausBible</Category>
    </Include>
  </Menu>
  <!-- Keep Education (GNOME, KDE, ...) but not as a second XFCE entry. -->
  <Menu>
    <Name>Education</Name>
    <Exclude>
      <Filename>emmaus.desktop</Filename>
    </Exclude>
  </Menu>
</Menu>
EOF
    chmod 644 "$merged/emmaus-bible.menu"
}

# jpackage maps libjpeg.so.62 to Debian's libjpeg62-turbo, but Ubuntu ships the
# same library as libjpeg62. Repack the .deb so either package satisfies the
# dependency, add /usr/bin/emmaus pointing at the bundled launcher, and install
# a standard desktop launcher (dropping jpackage's xdg-desktop-menu postinst
# calls, which fail when no menu directories exist).
repack_deb() {
    local src="$1" dest="$2" pkg="$WORK/deb" control
    mkdir -p "$pkg"
    dpkg-deb -R "$src" "$pkg"
    control="$pkg/DEBIAN/control"
    if [ ! -f "$control" ]; then
        echo "unexpected .deb layout: no DEBIAN/control in $src" >&2
        exit 1
    fi
    sed -i -E 's/(^|[ ,])libjpeg62-turbo([ ,]|$)/\1libjpeg62-turbo | libjpeg62\2/' "$control"
    mkdir -p "$pkg/usr/bin"
    chmod 755 "$pkg/usr" "$pkg/usr/bin"
    ln -sf /opt/emmaus/bin/Emmaus "$pkg/usr/bin/emmaus"
    write_desktop_entry "$pkg"
    write_menu_integration "$pkg"
    for script in postinst prerm; do
        if [ -f "$pkg/DEBIAN/$script" ]; then
            sed -i '/xdg-desktop-menu \(install\|uninstall\) /d' "$pkg/DEBIAN/$script"
        fi
    done
    dpkg-deb --root-owner-group -b "$pkg" "$dest" >/dev/null
}

# Rebuild the .rpm from jpackage's payload with /usr/bin/emmaus and the desktop
# launcher added, keeping its metadata and requirements. jpackage does not
# expose extra files for its Linux packages, and its RPM only used scriptlets
# to call xdg-desktop-menu, which the standard launcher replaces.
repack_rpm() {
    local src="$1" dest="$2"
    local root="$WORK/rpm-root" top="$WORK/rpmbuild"
    local name version release arch summary license group vendor description spec
    mkdir -p "$root" "$top/BUILD" "$top/BUILDROOT" "$top/RPMS" "$top/SOURCES" "$top/SPECS" "$top/SRPMS"
    rpm2cpio "$src" | (cd "$root" && cpio -idm --quiet --no-absolute-filenames)
    mkdir -p "$root/usr/bin"
    chmod 755 "$root/usr" "$root/usr/bin"
    ln -sf /opt/emmaus/bin/Emmaus "$root/usr/bin/emmaus"
    write_desktop_entry "$root"
    write_menu_integration "$root"

    query() {
        rpm -qp --queryformat "%{$1}" "$src" 2>/dev/null
    }
    name="$(query NAME)"
    version="$(query VERSION)"
    release="$(query RELEASE)"
    arch="$(query ARCH)"
    summary="$(query SUMMARY)"
    license="$(query LICENSE)"
    group="$(query GROUP)"
    vendor="$(query VENDOR)"
    description="$(query DESCRIPTION)"
    [ -n "$name" ] && [ -n "$version" ] && [ -n "$release" ] || {
        echo "could not read metadata from $src" >&2
        exit 1
    }

    spec="$top/SPECS/$name.spec"
    {
        cat <<EOF
Name: $name
Version: $version
Release: $release
Summary: $summary
License: $license
Group: $group
Vendor: $vendor
AutoReqProv: no
BuildArch: $arch

%global debug_package %{nil}
%global __os_install_post %{nil}
%global _build_id_links none

%description
$description

%prep

%install
mkdir -p %{buildroot}
cp -a "$root/." %{buildroot}/

EOF
        cat <<'EOF'
%files
%defattr(-,root,root,-)
/opt/emmaus
/usr/bin/emmaus
/usr/share/applications/emmaus.desktop
/usr/share/desktop-directories/emmaus-bible.directory
%dir /etc/xdg/menus/applications-merged
/etc/xdg/menus/applications-merged/emmaus-bible.menu
EOF
    } > "$spec"

    if ! rpmbuild -bb --define "_topdir $top" "$spec" >"$top/rpmbuild.log" 2>&1; then
        cat "$top/rpmbuild.log" >&2
        exit 1
    fi
    local built
    built=$(find "$top/RPMS" -maxdepth 2 -name '*.rpm' | head -1)
    [ -n "$built" ] || {
        echo "rpmbuild did not produce a package" >&2
        exit 1
    }
    cp "$built" "$dest"
}

repack_deb "$DEB" "$OUT/emmaus_${VERSION}_amd64.deb"
repack_rpm "$RPM" "$OUT/emmaus_${VERSION}_x86_64.rpm"

tar -czf "$OUT/emmaus_${VERSION}_amd64.tar.gz" \
    -C "$(dirname "$APPDIR")" "$(basename "$APPDIR")"

# Compose's "AppImage" target is jpackage's app-image directory, not an
# AppImage file. Build the real one from that directory with appimagetool.
APPIMAGETOOL_VERSION="1.9.1"
APPIMAGETOOL_SHA256="ed4ce84f0d9caff66f50bcca6ff6f35aae54ce8135408b3fa33abfc3cb384eb0"
TOOL_DIR="${EMMAUS_APPIMAGETOOL_DIR:-$HOME/.cache/emmaus/appimagetool/$APPIMAGETOOL_VERSION}"
TOOL="$TOOL_DIR/appimagetool-x86_64.AppImage"
if [ ! -x "$TOOL" ]; then
    mkdir -p "$TOOL_DIR"
    echo "Downloading appimagetool $APPIMAGETOOL_VERSION..."
    curl -L --fail --retry 3 --max-time 300 -o "$TOOL" \
        "https://github.com/AppImage/appimagetool/releases/download/$APPIMAGETOOL_VERSION/appimagetool-x86_64.AppImage"
    ACTUAL=$(sha256sum "$TOOL" | cut -d' ' -f1)
    if [ "$ACTUAL" != "$APPIMAGETOOL_SHA256" ]; then
        echo "appimagetool checksum mismatch: $ACTUAL" >&2
        exit 1
    fi
    chmod +x "$TOOL"
fi

ICON="../docs/play/icon-512.png"
[ -f "$ICON" ] || { echo "missing AppImage icon: $ICON" >&2; exit 1; }

APP_ROOT="$(mktemp -d)"
cp -a "$APPDIR"/. "$APP_ROOT"/
cat > "$APP_ROOT/AppRun" <<'EOF'
#!/bin/sh
HERE="$(dirname "$(readlink -f "$0")")"
exec "$HERE/bin/Emmaus" "$@"
EOF
chmod +x "$APP_ROOT/AppRun"
cat > "$APP_ROOT/Emmaus.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=Emmaus
Comment=A free, offline study Bible
Exec=Emmaus
Icon=emmaus
Categories=Education;Literature;
Terminal=false
EOF
cp "$ICON" "$APP_ROOT/emmaus.png"
APPIMAGE_EXTRACT_AND_RUN=1 ARCH=x86_64 \
    "$TOOL" "$APP_ROOT" "$OUT/Emmaus-${VERSION}-x86_64.AppImage"

ls -lh \
    "$OUT/emmaus_${VERSION}_amd64.deb" \
    "$OUT/emmaus_${VERSION}_x86_64.rpm" \
    "$OUT/Emmaus-${VERSION}-x86_64.AppImage" \
    "$OUT/emmaus_${VERSION}_amd64.tar.gz"
