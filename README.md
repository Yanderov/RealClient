# RealClient — локальная Gradle-сборка

Minecraft **1.21.11**, Fabric Loader **0.18.4**, Java **21**. Gradle устанавливается автоматически через проверяемый Wrapper.

## Запуск в Windows / PowerShell

### IntelliJ IDEA

1. Откройте **корневую папку проекта** (где лежит `settings.gradle`), либо `build.gradle` как проект.
2. Дождитесь импорта Gradle. Если проект уже открыт, нажмите **Reload All Gradle Projects** в панели Gradle; при отсутствии панели откройте `build.gradle` и выберите **Link Gradle Project**.
3. В списке конфигураций сверху выберите **Vesence Client** и нажмите **Run** (Shift+F10).

Сохранённая конфигурация находится в `.run/Vesence Client.run.xml` и запускает Gradle-задачу `runClient`, включая проверку перед запуском. На этой машине Project SDK и Gradle JVM настроены на зарегистрированный JDK `21` (`C:/Program Files/Java/jdk-21.0.11`). На другой машине укажите свой JDK 21 в **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JVM**. Используйте Gradle Wrapper. Не запускайте `Vesence.java` как обычный Java main: это entrypoint Fabric.

### Терминал

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11'
.\gradlew.bat runClient
```

Укажите свой путь к JDK 21, если он отличается. Gradle запускает клиент в папке `run`; настройки этой среды хранятся в `run/vesence`. Первый запуск скачивает Minecraft, библиотеки и ресурсы.

```powershell
.\gradlew.bat build       # сборка и существующие тесты
.\gradlew.bat securityCheck
```

Готовый мод: `build/libs/vesence-1.0.0-local.jar`. Для установки в обычный Minecraft нужен Fabric 1.21.11 и Fabric API. Baritone, GeckoLib, LuaJ, JNA, MediaPlayerInfo и дополнительные SOCKS-модули Netty вложены в JAR.

## Что подключено

| Зависимость | Назначение |
| --- | --- |
| Fabric API 0.141.6+1.21.11 | События, ресурсы и интеграция Fabric |
| Baritone API Fabric 1.17.0 | Навигация и автоматизация, уже используемые исходниками |
| NetherPathfinder 1.6 | Вложенная зависимость Baritone, также подключена к classpath среды разработки |
| GeckoLib 5.4.5 | Анимации CustomPet |
| LuaJ 3.0.1 | Скрипты анимации рук |
| JNA 5.17.0 | Интерфейсы Discord RPC |
| MediaPlayerInfo 0.1.0 | Музыкальный HUD |
| Kotlin stdlib 1.9.22 / serialization 1.6.3 | Зависимости музыкального HUD в Windows |
| Netty proxy / socks 4.2.7.Final | SOCKS-прокси; версия совпадает с Minecraft |
| Lombok 1.18.42 | Генерация методов при компиляции |

Официальные источники: [Baritone](https://github.com/cabaletta/baritone/releases/tag/v1.17.0), [GeckoLib](https://modrinth.com/mod/geckolib/version/G1BvHQDL), [MediaPlayerInfo](https://github.com/Redstonecrafter0/MediaPlayerInfo), [Fabric](https://docs.fabricmc.net/develop/loom/).

Перед `runClient` автоматически выполняется `securityCheck`: проверка целостности загруженных JAR и попытка сканирования Windows Defender. При недоступном антивирусе выводится предупреждение; отсутствие вирусов не подтверждается. Подробности в [SECURITY_REVIEW.md](SECURITY_REVIEW.md).

Автоматические подключения IRC/Party/Cloud к серверу разработчиков и непроверенные Discord DLL/SO отключены по умолчанию. Закрытый SDK защиты отсутствовал в исходниках: каталог `compat/java` содержит только аннотации времени компиляции и пустой локальный профиль. Авторизация и подписка оригинального сервиса недоступны.

LuaJ не является песочницей: ресурс-паки с Lua следует брать только из доверенных источников.
