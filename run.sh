#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

mkdir -p out
find src -name '*.java' -print0 | xargs -0 javac -encoding UTF-8 -d out

# --demo — запуск с параметрами по умолчанию без интерактивного ввода.
# Без аргументов — интерактивная настройка параметров.
java -Dfile.encoding=UTF-8 -cp out elevator.Main "$@"
