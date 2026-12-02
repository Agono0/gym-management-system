# Proving these files open in Scene Builder

The FXML files in this folder are meant to be opened, edited and saved in Gluon's Scene Builder. The
test suite (`SceneBuilderContractTest`) checks the loader path a design tool uses, but it is a proxy.
This file is how to run the real tool against the real files, including on a machine with no display,
which is how it was last verified.

Everything below was run against Scene Builder **27.0.0** (the Linux `.deb` from the Gluon release page)
on a headless Linux box with Xvfb. It takes about ten minutes the first time.

## 1. Get the tool and unpack it

```bash
curl -sSL -o /tmp/sb.deb \
  https://github.com/gluonhq/scenebuilder/releases/download/27.0.0/SceneBuilder-27.0.0.deb
dpkg-deb -x /tmp/sb.deb /tmp/sb
# the launcher is /tmp/sb/opt/scenebuilder/bin/SceneBuilder
```

The `.deb` is the only Linux artefact for 27.x (no plain zip). `dpkg-deb -x` unpacks it without
installing anything and without root.

## 2. Put the app's controls on its classpath

Scene Builder knows the JDK and JavaFX. It does **not** know `io.m3fx.*`, so out of the box every file
fails with:

```
Caused by: java.lang.ClassNotFoundException: io.m3fx.controls.button.M3Button
WARNING: Failed to open 1 of 1 files!
```

In the GUI you would add the jars through *JAR/FXML Manager* (the "user library"), which is a
GUI-only setting and cannot be scripted. The equivalent, and what was used here, is to put them on the
app's own classpath:

```bash
cd <repo>
./gradlew :m3fx-core:jar :m3fx-controls:jar
cp m3fx-core/build/libs/m3fx-core-*.jar m3fx-controls/build/libs/m3fx-controls-*.jar \
   /tmp/sb/opt/scenebuilder/lib/app/
```

Then add them to the `app.classpath` line in `/tmp/sb/opt/scenebuilder/lib/app/SceneBuilder.cfg`
(`$APPDIR` is that same directory):

```
app.classpath=$APPDIR/scenebuilder-27.0.0-all.jar:$APPDIR/m3fx-core-0.1.1.jar:$APPDIR/m3fx-controls-0.1.1.jar
```

Adjust the version numbers to whatever `build/libs` produced. A large heap helps when several files are
open at once (`java-options=-Xmx600m` in the same file); opening all twenty in one window at the default
heap ends in `OutOfMemoryError`.

## 3. Open the files and read the verdict

```bash
export HOME=/tmp/sbhome        # keep its preferences out of your real home
xvfb-run -a -s "-screen 0 1600x1000x24" \
  /tmp/sb/opt/scenebuilder/bin/SceneBuilder \
  src/main/resources/fxml/*.fxml
```

Scene Builder takes the files as arguments and writes one line per file to stdout:

```
INFO: Successfully opened file .../fxml/dashboard.fxml
```

A file that fails prints `WARNING: Failed to open file: <path>` followed by the exception. Grep for
`Failed to open` and for `Exception` and you have the verdict; no screenshots needed.

Open four to six files per launch. Twenty at once exhausts the heap.

## 4. What the log says when nothing is wrong

- `WARNING: System can't support ConditionalFeature.SCENE3D` and `WARNING: System can't support
  antiAliasing` — the Xvfb software pipeline. Not about the files.
- `%keys` appear literally in the design surface until you set the bundle: *Preview >
  Internationalization > Set Resource > `messages.properties`*.
- `NullPointerException ... userLibrary is null` from Scene Builder's own uncaught-exception handler —
  its own bug after the classpath was patched by hand, not a file problem.

Anything else is worth reading. Two real defects were found this way and fixed: `main.fxml` could not be
loaded at all (`<items>` on a control whose default property is `options`), and two nodes carried inline
`style=` attributes naming theme tokens, which the editor reports as
`ClassCastException: String cannot be cast to Paint`.

## 5. What this does not prove

Saving an unmodified document leaves the file byte-identical, which is what you want, but an
**edit-and-save round trip needs a person at a desktop**: drag a node, save, diff, and confirm the
markup still loads. That has not been automated here and should not be claimed as verified.
