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

Render scenes as PNG: `./mvnw test -Dtest=ScreenshotTest -Dshots=<directory>`. The picture at the top of
this file is generated the same way: `./mvnw test -Dtest=ScreenshotTest -Dscreenshot=docs/screenshot.png`.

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

The earlier a block is dropped, the more points it scores. An empty pit counts as two additional
layers.

## Data

Settings and hall of fame are stored with the Java Preferences API (`java.util.prefs`) in the user
node `name/ulbricht/blockout` (child nodes `settings` and `halloffame`). On Windows this is the
registry key `HKEY_CURRENT_USER\Software\JavaSoft\Prefs\name\ulbricht\blockout`, on Linux the
directory `~/.java/.userPrefs/name/ulbricht/blockout`.

## Icons

The application icon (the green pit seen from above with a red L-shaped block) is drawn by
`tools/IconGenerator.java`. Regenerate it from the project root with `java tools/IconGenerator.java`
(JDK 27). It overwrites the window icons `src/main/resources/name/ulbricht/blockout/icons/app-<size>.png`
(16 to 256 pixels) and the jpackage icons `src/packaging/windows/blockout.ico`,
`src/packaging/linux/blockout.png` and `src/packaging/macos/blockout.icns`.

## License

[MIT License](LICENSE)
