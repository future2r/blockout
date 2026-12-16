# Blockout

Remake of the DOS game *Blockout* (California Dreams, 1989) with Java 27 and JavaFX 27.

![Blockout: a block falling into the 5×5×12 pit, the layers below it filled in their colours](docs/screenshot.png)

Game rules, block shapes, falling speed, scoring and rotation behaviour follow the original
(factors taken from the measurements documented by BlockOut II by Jean-Luc Pons). The look is based
on the DOS VGA version: EGA palette, green wireframe, layer colours from the bottom up
blue, green, cyan, red, magenta, brown, grey.

## Requirements

- JDK 27, with `JAVA_HOME` pointing to it: Maven runs on it.
- An entry for this JDK in `~/.m2/toolchains.xml`: compiling, testing, running and packaging use it.

  ```xml
  <toolchains>
      <toolchain>
          <type>jdk</type>
          <provides>
              <version>27</version>
          </provides>
          <configuration>
              <jdkHome>/path/to/jdk-27</jdkHome>
          </configuration>
      </toolchain>
  </toolchains>
  ```

Maven itself is provided by the Maven Wrapper.

## Build and run

| Command | Result |
|---|---|
| `./mvnw verify` | Compiles (warnings are errors), checks the code style with Checkstyle, runs the tests, checks the Javadoc for completeness |
| `./mvnw compile exec:exec` | Starts the game |
| `./mvnw -Ppackage package` | Runtime image (`target/image`), application folder (`target/dist/Blockout`) and its ZIP |

On Windows use `mvnw.cmd` instead of `./mvnw`.

Render scenes as PNG: `./mvnw test -Dtest=ScreenshotTest "-Dshots=<directory>"`. The picture at the top of
this file is generated the same way: `./mvnw test -Dtest=ScreenshotTest "-Dscreenshot=docs/screenshot.png"`.
The quotes are needed in PowerShell.

## Controls

| Key | Action |
|---|---|
| Arrow keys / numpad 2,4,6,8 | Move block |
| Home, Page Up, End, Page Down / numpad 7,9,1,3 | Move diagonally |
| Q / W / E | Rotate around X / Y / Z |
| A / S / D | Rotate in the opposite direction |
| Space | Drop |
| P | Pause |
| Esc | Quit game |
| F11 / Alt+Enter | Full screen |

In the menus, up and down select an item, left and right change a value, Enter or Space confirms and Esc goes
back. Enter also finishes the name entry and closes the hall of fame.

The earlier a block is dropped, the more points it scores. An empty pit counts as two additional
layers.

## Data

Settings and hall of fame are stored with the Java Preferences API (`java.util.prefs`) in the user
node `name/ulbricht/blockout` (child nodes `settings` and `halloffame`). On Windows this is the
registry key `HKEY_CURRENT_USER\Software\JavaSoft\Prefs\name\ulbricht\blockout`, on Linux the
directory `~/.java/.userPrefs/name/ulbricht/blockout`.

## Releases

A release is a commit whose POM carries the version without `-SNAPSHOT`, with a tag `vX.Y.Z` on it (numbers only, as
jpackage requires). The next commit moves on to the next `-SNAPSHOT` version. The example releases `1.0.0` from an
up-to-date `main` without local changes; the quotes are needed in PowerShell.

1. Set the release version. The property `app.version` in `pom.xml` never has the suffix `-SNAPSHOT` and must already
   be the same version; if not, set it as in step 4.

   ```
   ./mvnw versions:set "-DnewVersion=1.0.0" "-DgenerateBackupPoms=false"
   ```

2. Check the build.

   ```
   ./mvnw verify
   ```

3. Commit and tag.

   ```
   git commit -am "Release 1.0.0"
   git tag v1.0.0
   ```

4. Set the next development version and commit it.

   ```
   ./mvnw versions:set "-DnewVersion=1.0.1-SNAPSHOT" "-DgenerateBackupPoms=false"
   ./mvnw versions:set-property "-Dproperty=app.version" "-DnewVersion=1.0.1" "-DgenerateBackupPoms=false"
   git commit -am "Start development of 1.0.1"
   ```

5. Push the branch and the tag.

   ```
   git push origin main v1.0.0
   ```

The tag starts the workflow `.github/workflows/release.yml`. It stops if the tag, the version of the project and
`app.version` differ. Otherwise it builds and tests the application with `-Ppackage` on Windows (x64) and Linux (x64),
and publishes a GitHub release with the two ZIPs `blockout-X.Y.Z-win.zip` and `blockout-X.Y.Z-linux.zip`. The ZIPs
contain the application folder with its own Java runtime; nothing needs to be installed. They are not signed.

Afterwards, complete the release notes on GitHub: the generated ones list only pull requests. If the workflow fails
because of the code or the configuration, fix it and release the next version instead of moving the tag.

## Icons

The application icon (the green pit seen from above with a red L-shaped block) is drawn by
`tools/IconGenerator.java`. Regenerate it from the project root with `java tools/IconGenerator.java`
(JDK 27). It overwrites the window icons `src/main/resources/name/ulbricht/blockout/icons/app-<size>.png`
(16 to 256 pixels) and the jpackage icons `src/packaging/windows/blockout.ico`,
`src/packaging/linux/blockout.png` and `src/packaging/macos/blockout.icns`.

## License

[MIT License](LICENSE)
