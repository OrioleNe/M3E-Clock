#!/bin/sh
# One-shot Crowdin sync for Termux: installs the CLI, signs you in, uploads the English source and the
# translations already in the repo. Safe to run again. The token is never written anywhere by this script.
set -e
cd "$(dirname "$0")/.."

if ! command -v crowdin >/dev/null 2>&1; then
  command -v npm >/dev/null 2>&1 || pkg install -y nodejs
  npm install -g @crowdin/cli
fi
crowdin --version

# Signs in through the browser. Skipped when a session already exists.
crowdin project list >/dev/null 2>&1 || crowdin login
crowdin project list

printf 'Project ID of M3E-Clock (the number in the list above): '
read -r CROWDIN_PROJECT_ID
export CROWDIN_PROJECT_ID

crowdin config lint
crowdin upload sources
crowdin upload translations
echo "Done. Open https://crowdin.com/project/m3e-clock to check the languages."
