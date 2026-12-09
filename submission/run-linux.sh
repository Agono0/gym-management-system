#!/bin/sh
# Compile and run the JavaFX app without Gradle. Usage: ./run-linux.sh
cd "$(dirname "$0")" || exit 1

if ! command -v javac >/dev/null 2>&1; then
    echo "[ERROR] JDK 21 or newer is required (javac was not found on PATH)."
    exit 1
fi

mkdir -p out
find src -name '*.java' > out/sources.txt
echo main.java >> out/sources.txt
javac --release 21 -encoding UTF-8 -cp "lib/*" -d out @out/sources.txt || exit 1

(cd src && find . -type f ! -name '*.java' -exec cp --parents {} ../out/ \;)

exec java -Dfile.encoding=UTF-8 -cp "out:lib/*" main
