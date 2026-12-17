#!/usr/bin/env bash
# Check the index even when a sensitive path was added with git add --force.
set -euo pipefail
cd "$(dirname "$0")/.."
command -v gitleaks >/dev/null || { echo "Install Gitleaks v8.30.1 or later." >&2; exit 1; }
git diff --cached --check
blocked=0
while IFS= read -r -d '' path; do
    case "/$path" in
        */.env|*/.env.*|*/pass|*/local.properties|*/keystore.properties|*/signing.properties|*/secrets.properties|*/google-services.json|*/credentials*.json|*service-account*.json|*.apk|*.aab|*.idsig|*.jks|*.keystore|*.p12|*.pfx|*.key|*.pem|*.vis|*.db|*.db-*|*.sqlite*|*.pt|*.onnx|*/.gradle/*|*/build/*|*/dist/*)
            printf 'Unexpected tracked file: %q\n' "$path" >&2
            blocked=1 ;;
    esac
done < <(git ls-files -z)
if [[ "$blocked" != 0 ]]; then exit 1; fi
gitleaks git --log-opts=--all --redact --no-banner .
gitleaks git --pre-commit --staged --redact --no-banner .
