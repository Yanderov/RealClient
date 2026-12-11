```md
# RealClient local Gradle build

Minecraft 1.21.11 Fabric Loader 0.18.4 Java 21. Gradle installs automatic through the verified Wrapper.

## Run on Windows / PowerShell

### IntelliJ IDEA

1. Open the root folder of the project where settings.gradle sits or open build.gradle as the project.
2. Wait until Gradle finishes the import. If the project is already open press Reload All Gradle Projects in the Gradle panel. If the panel is missing open build.gradle and choose Link Gradle Project.
3. In the configurations list at the top pick RealClient and press Run (Shift+F10).

The saved configuration lives in .run/RealClient.run.xml and starts the Gradle task runClient with a check before launch. On this machine the Project SDK and Gradle JVM point to the registered JDK 21 at C:/Program Files/Java/jdk-21.0.11. On another machine set your own JDK 21 under Settings → Build Execution Deployment → Build Tools → Gradle → Gradle JVM. Always use the Gradle Wrapper. Do not start any main class as a plain Java application. The entry point is Fabric only.

### Terminal

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11'
.\gradlew.bat runClient
```

Put your own path to JDK 21 if it is different. Gradle starts the client inside the run folder. Settings for this environment stay in run/realclient. The first run downloads Minecraft libraries and resources.

```powershell
.\gradlew.bat build
.\gradlew.bat securityCheck
```

The finished mod is build/libs/realclient-1.0.0-local.jar. To install it into a normal Minecraft instance you need Fabric 1.21.11 plus Fabric API. Baritone GeckoLib LuaJ JNA MediaPlayerInfo and the extra SOCKS Netty modules are already packed inside the JAR.

## What is connected

| Dependency | Purpose |
| --- | --- |
| Fabric API 0.141.6+1.21.11 | Events resources and Fabric integration |
| Baritone API Fabric 1.17.0 | Navigation and automation already used by the sources |
| NetherPathfinder 1.6 | Nested Baritone dependency also on the development classpath |
| GeckoLib 5.4.5 | CustomPet animations |
| LuaJ 3.0.1 | Hand animation scripts |
| JNA 5.17.0 | Discord RPC interfaces |
| MediaPlayerInfo 0.1.0 | Music HUD |
| Kotlin stdlib 1.9.22 / serialization 1.6.3 | Music HUD dependencies on Windows |
| Netty proxy / socks 4.2.7.Final | SOCKS proxy version matches Minecraft |
| Lombok 1.18.42 | Method generation at compile time |

Official sources:

- [Baritone](https://github.com/cabaletta/baritone/releases/tag/v1.17.0)
- [GeckoLib](https://modrinth.com/mod/geckolib/version/G1BvHQDL)
- [MediaPlayerInfo](https://github.com/Redstonecrafter0/MediaPlayerInfo)
- [Fabric](https://docs.fabricmc.net/develop/loom/)

Before runClient the task securityCheck runs automatic. It checks integrity of the downloaded JARs and tries a Windows Defender scan. When the antivirus is not available a warning appears. Absence of viruses is never confirmed. More details are in [SECURITY_REVIEW.md](SECURITY_REVIEW.md).

Automatic IRC Party Cloud connections to the developer server and the unchecked Discord DLL/SO files stay disabled by default. The closed protection SDK was not present in the sources. The folder compat/java holds only compile-time annotations and an empty local profile. Original service auth and subscription stay unavailable.

LuaJ is not a sandbox. Resource packs that contain Lua should come only from trusted places.
```
