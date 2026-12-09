#!/bin/sh
# Starts the Gym Management System desktop app (JavaFX).
#
# Usage: ./run-gui.sh
#
# It uses the JDK already installed on this machine and never downloads one.
# If no JDK 21 or newer is found it says what to install and stops, so the
# person running it decides what happens next.

cd "$(dirname "$0")" || exit 1

# Look for a JDK 21+ that is already here: JAVA_HOME first, then the usual
# install locations of the JDK distributions and IDEs. Nothing is fetched.
find_jdk() {
    for candidate in \
        "$JAVA_HOME" \
        /usr/lib/jvm/* \
        "$HOME"/.jdks/* \
        /opt/*jdk* \
        /opt/java/* \
        /usr/local/opt/openjdk*/libexec/openjdk.jdk/Contents/Home \
        /Applications/IntelliJ*/Contents/jbr/Contents/Home \
        /Applications/*JDK*/Contents/Home \
        "$HOME"/.sdkman/candidates/java/*
    do
        [ -n "$candidate" ] || continue
        [ -x "$candidate/bin/javac" ] || continue
        [ -x "$candidate/bin/java" ] || continue
        version=$("$candidate/bin/javac" -version 2>&1 | sed -n 's/^javac \([0-9][0-9]*\).*/\1/p')
        if [ -n "$version" ] && [ "$version" -ge 21 ]; then
            echo "$candidate"
            return 0
        fi
    done
    return 1
}

JDK=$(find_jdk)
if [ -z "$JDK" ]; then
    echo
    echo "[ERROR] No JDK 21 or newer was found on this machine, so the app was not started."
    echo
    echo "Install a JDK 21 (Eclipse Temurin 21 from https://adoptium.net is one option), then"
    echo "either set JAVA_HOME to the JDK folder or put its bin folder on PATH, and run this"
    echo "script again."
    echo
    echo "This script does not download anything."
    exit 1
fi

# Compile only when something actually changed: the classes in out/ are reused
# otherwise, so a normal run starts the app straight away.
stale=0
if [ ! -f out/.compiled ] || [ ! -f out/main.class ]; then
    stale=1
elif [ -n "$(find src main.java -newer out/.compiled -print -quit 2>/dev/null)" ]; then
    stale=1
fi

if [ "$stale" = 1 ]; then
    echo "Compiling..."
    mkdir -p out
    find src -name '*.java' > out/sources.txt
    echo main.java >> out/sources.txt
    "$JDK/bin/javac" --release 21 -encoding UTF-8 -cp "lib/*" -d out @out/sources.txt || {
        echo
        echo "[ERROR] Compilation failed. Check the messages above."
        exit 1
    }
    (cd src && find . -type f ! -name '*.java' -exec cp --parents {} ../out/ \;)
    : > out/.compiled
fi

echo "Starting the Gym Management System..."
exec "$JDK/bin/java" -Dfile.encoding=UTF-8 -cp "out:lib/*" main
