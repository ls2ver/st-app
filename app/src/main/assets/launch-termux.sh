#!/data/data/com.termux/files/usr/bin/bash
# SillyTavern Mobile launcher. This file is installed into Termux by the Android app.

PREFIX="/data/data/com.termux/files/usr"
HOME="/data/data/com.termux/files/home"
export PREFIX HOME PATH="$PREFIX/bin:$PATH" TMPDIR="$PREFIX/tmp"

APP_DIR="$HOME/.sillytavern-mobile"
LOG_DIR="$APP_DIR/logs"
PID_DIR="$APP_DIR/pids"
mkdir -p "$LOG_DIR" "$PID_DIR"
exec >> "$LOG_DIR/launcher.log" 2>&1

echo
echo "===== SillyTavern Mobile launch: $(date) ====="

if [ -x "$PREFIX/bin/termux-wake-lock" ]; then
    "$PREFIX/bin/termux-wake-lock" >/dev/null 2>&1 || true
fi

if [ ! -x "$PREFIX/bin/node" ] || [ ! -x "$PREFIX/bin/npm" ] || [ ! -x "$PREFIX/bin/npx" ]; then
    echo "ERROR: Node.js/npm/npx not found in Termux. Install Node.js first: pkg install nodejs-lts"
    exit 1
fi

if [ ! -f "$HOME/SillyTavern/package.json" ]; then
    echo "ERROR: $HOME/SillyTavern/package.json not found. SillyTavern must already be installed in ~/SillyTavern."
    exit 1
fi

http_ok() {
    local url="$1"
    if [ -x "$PREFIX/bin/curl" ]; then
        "$PREFIX/bin/curl" -fsS --max-time 2 "$url" >/dev/null 2>&1
    else
        "$PREFIX/bin/node" -e 'const http=require("http");const r=http.get(process.argv[1],s=>{s.resume();process.exitCode=s.statusCode<500?0:1});r.on("error",()=>process.exit(1));r.setTimeout(1800,()=>r.destroy());' "$url" >/dev/null 2>&1
    fi
}

pid_alive() {
    local file="$1"
    [ -s "$file" ] || return 1
    local pid
    pid="$(cat "$file" 2>/dev/null)"
    [[ "$pid" =~ ^[0-9]+$ ]] || return 1
    kill -0 "$pid" 2>/dev/null
}

# Start the Copilot-compatible API proxy first. Its default listener is port 4141.
if http_ok "http://127.0.0.1:4141/v1/models"; then
    echo "Copilot API already responds on 4141."
elif pid_alive "$PID_DIR/copilot-api.pid"; then
    echo "Copilot API launcher is already running (PID $(cat "$PID_DIR/copilot-api.pid")). Waiting for it to become ready."
else
    rm -f "$PID_DIR/copilot-api.pid"
    COPILOT_MAIN="$(find "$HOME/.npm/_npx" -path '*/node_modules/copilot-api/dist/main.js' -print -quit)"
    if [ -n "$COPILOT_MAIN" ] && [ -f "$COPILOT_MAIN" ]; then
        echo "Starting Copilot API directly: $COPILOT_MAIN"
        nohup "$PREFIX/bin/node" "$COPILOT_MAIN" start \
            >> "$LOG_DIR/copilot-api.log" 2>&1 < /dev/null &
        echo $! > "$PID_DIR/copilot-api.pid"
        echo "Copilot API PID: $(cat "$PID_DIR/copilot-api.pid")"
    else
        echo "ERROR: Copilot API main.js not found in npm cache."
    fi
fi

# Start SillyTavern only if the local web server is not already responding.
if http_ok "http://127.0.0.1:8000/"; then
    echo "SillyTavern already responds on 8000."
elif pid_alive "$PID_DIR/sillytavern.pid"; then
    echo "SillyTavern launcher is already running (PID $(cat "$PID_DIR/sillytavern.pid"))."
else
    rm -f "$PID_DIR/sillytavern.pid"
    echo "Starting SillyTavern from $HOME/SillyTavern with npm start"
    cd "$HOME/SillyTavern" || exit 1
    setsid -f "$PREFIX/bin/npm" start \
        >> "$LOG_DIR/sillytavern.log" 2>&1 < /dev/null &
    echo $! > "$PID_DIR/sillytavern.pid"
    echo "SillyTavern launcher PID: $(cat "$PID_DIR/sillytavern.pid")"
fi

echo "Launcher finished. Logs: $LOG_DIR"
exit 0
