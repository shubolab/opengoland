#!/bin/sh
# Install only the branded command. The app bundle and shell configuration stay intact.
set -eu
if [ "$(/usr/bin/uname -s)" != Darwin ]; then
    echo "This installer is for macOS." >&2
    exit 1
fi
dest="$HOME/.local/bin"
target="$dest/opengoland"
mkdir -p "$dest"
tmp=$(mktemp "$dest/.opengoland.XXXXXXXX")
trap 'rm -f "$tmp"' EXIT
cat >"$tmp" <<'LAUNCHER'
#!/bin/sh
# open Goland command-line launcher
set -eu
app=${OPENGOLAND_APP:-"$HOME/Applications/open Goland.app"}
if [ -z "${OPENGOLAND_APP:-}" ] && [ ! -x "$app/Contents/bin/opengoland" ]; then
    app="/Applications/open Goland.app"
fi
launcher="$app/Contents/bin/opengoland"
if [ ! -x "$launcher" ]; then
    echo "opengoland: install open Goland.app in /Applications or ~/Applications, or set OPENGOLAND_APP to its path." >&2
    exit 127
fi

# Launch Services resolves existing paths from the caller's working directory and
# reuses a running IDE. Let the bundled launcher interpret switches and subcommands.
if [ "${1:-}" = -w ]; then
    shift
    set -- --wait "$@"
fi
for arg in "$@"; do
    case "$arg" in
        -*|diff|merge|format|inspect) exec "$launcher" "$@" ;;
    esac
    if [ ! -e "$arg" ]; then
        exec "$launcher" "$@"
    fi
done
exec /usr/bin/open -a "$app" -- "$@"
LAUNCHER
chmod 755 "$tmp"
# Link the fully written file atomically without replacing a user command.
if [ -L "$target" ] || { [ -e "$target" ] && { [ ! -f "$target" ] || ! cmp -s "$tmp" "$target"; }; }; then
    echo "A different file already exists at $target. Move it aside before installing." >&2
    exit 1
fi
if [ ! -e "$target" ]; then
    ln "$tmp" "$target"
elif [ ! -x "$target" ]; then
    chmod u+x "$target"
fi
echo "Installed $target"
case ":${PATH:-}:" in
    *":$dest:"*) echo 'Try opengoland . from a project directory.' ;;
    *) echo 'Add this line to ~/.zshrc (or your shell profile), then open a new terminal:'
       echo 'export PATH="$HOME/.local/bin:$PATH"' ;;
esac
