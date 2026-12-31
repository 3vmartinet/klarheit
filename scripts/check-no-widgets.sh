#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

pattern='AppWidgetHost|AppWidgetManager|AppWidgetProviderInfo|BIND_APPWIDGET|REQUEST_PIN_APPWIDGET'
targets=("app/src" "app/src/main/AndroidManifest.xml")

if grep -RInE "$pattern" "${targets[@]}" 2>/dev/null; then
    echo "ERROR: widget capability reference found above. Klarheit must not support widgets." >&2
    exit 1
fi

echo "OK: no widget capability is reachable from app sources."
