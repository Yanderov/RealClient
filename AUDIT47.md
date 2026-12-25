# Аудит порта Dimasik (47 модулей) -> RealClient

Дата аудита: 2026-12-24. Повторный аудит после v1.1.40/v1.1.41/v1.1.43 — строки обновлены. Третий аудит: missN 203→98, missT 35→32 (остальное — AttackAura-обрезка по ТЗ + фабрики customSlider/hueSetting). Источник: `New folder (5)` (Mojang mappings), порт: RealClient (Yarn). 
Метод: сверка заголовков настроек, числовых литералов, имён методов и ручной разбор отклонений, помеченных в коде портов.

Общий вывод: **все 47 модулей присутствуют и зарегистрированы** (ModuleManager, `new X()`), свои одноимённые версии заменены. 
Дословность: логика/настройки/константы сохранены там, где есть Yarn-эквивалент; неизбежная адаптация Mojang->Yarn 
(имена API, события, типы настроек) — везде. Ниже — где реально чего-то нет или упрощено.

| # | Модуль | Источник | Порт | Настройки | Вердикт | Детали |
|---|--------|----------|------|-----------|---------|--------|
| 1 | PearlBoost | PearlBoost | PearlBoost.java | 1/1 | ДА, дословно | Настройки и числа 1:1; порт 36 строк vs 22 источника — только Yarn-обёртка. |
| 2 | CommandFixer | CommandFixer | CommandFixer.java | 0/0 | ДА, дословно | Хук в ChatScreenMixin; чисел/настроек в источнике нет сверх порта. |
| 3 | AutoFix | AutoFix | AutoFix.java | 2/2 | ДА, дословно | Логика и 2 настройки совпадают; missM=1 — ренейм lifecycle-метода. |
| 4 | BetterF3 | BetterF3 | BetterF3.java | 0/0 | В ОСНОВНОМ | Панель 150x93 в 6,6 сохранена; missM=4 — ренеймы методов рендера. |
| 5 | FastBreak | FastBreak | FastBreak.java | 1/1 | ДА, дословно | 1 настройка, числа совпадают. |
| 6 | NoWebController | NoWebController | NoWebController.java | 0/0 | ДА, дословно | Паутинные шейпы пусты через WebIgnoreBlockStateMixin; в источнике 11 строк. |
| 7 | Criticals | Criticals | Criticals.java | 3/2 | В ОСНОВНОМ | v1.1.40: настройки дословно («Работать если» + «Ускорение ударов»), гейтятся паутина/плавное падение; missM — ренеймы lifecycle. |
| 8 | AutoTool | AutoTool | AutoTool.java | 1/1 | В ОСНОВНОМ | Скоринг InventoryTrackerView.select сохранён; missM=5 — ренеймы/утилы. |
| 9 | AutoExplosion | AutoExplosion | AutoExplosion.java | 2/2 | В ОСНОВНОМ | Поток place+attack и GCD-шаги 75/45 сохранены; missN=1. |
| 10 | AutoPotion | AutoPotion | AutoPotion.java | 2/2 | В ОСНОВНОМ | Bossbar-гейт и busy-guard с AutoThrow есть; missN=1. |
| 11 | AutoThrow | AutoThrow | AutoThrow.java | 3/3 | ДА, дословно | Строки совпадают 264/264, числа 1:1. |
| 12 | AntiServerSwap | AntiServerSwap | AntiServerSwap.java | 0/0 | В ОСНОВНОМ | Трекинг свапов по пакетам/имени; missM=3 — ренеймы. |
| 13 | AutoVault | AutoVault | AutoVault.java | 8/7 | ДА, дословно | Все настройки на месте (порт даже +1 служебная). |
| 14 | GuiFixRW | GuiFixRw | GuiFixRW.java | 0/0 | В ОСНОВНОМ | missM=1 — ренейм; остальное совпадает. |
| 15 | AnchorAura | AnchorAura +2 хелп. | AnchorAura.java | 11/11 | В ОСНОВНОМ | 11/11 настроек, числа 1:1; порт больше источника за счёт хелперов внутри файла. |
| 16 | AntiCrystal | AntiCrystal | AntiCrystal.java | 1/1 | В ОСНОВНОМ | v1.1.40: рендер-фейд дословно (80/150/200 мс, цвет 65,255,100); остались event-ренеймы и приоритетные числа 10/100. |
| 17 | AntiTotem | RedBallExploit | AntiTotem.java | 1/1 | В ОСНОВНОМ | RedBallExploit→AntiTotem; missN=2, missM=4 — ренеймы/адаптер событий. |
| 18 | AutoTrap | AutoTrap | AutoTrap.java | 0/0 | В ОСНОВНОМ | v1.1.40: рендер 180/220/400M/80M дословно; кольцо/204.25/3t сохранены; missN=4 — event-числа. |
| 19 | AutoWebTrap | AutoWebTrap +3 хелп. | AutoWebTrap.java | 1/1 | В ОСНОВНОМ | v1.1.41: приоритеты 50/-100 и факторы 0.91/0.98 дословно; кап 24, ewma и офсеты сохранены. |
| 20 | AttackAura | AttackAura +3 хелп. | AttackAura.java | 27/17 | ОСОЗНАННО ОБРЕЗАНО | По ТЗ: только Плавная/Snap/Нейро. Нет: FOV-круг, бэктрек, перегон-настройки, FunTime/SpookyTime/AresMine и др. (7 заголовков, missM=26). |
| 21 | CrystalAura | CrystalAura +18 хелп. | CrystalAura.java | 21/21 | В ОСНОВНОМ | Все 21 настройка и пресеты на месте; missN=27 — в основном рендер/ghost-числа и точки FOV/радиусы в удалённых ветках; рендер боксов через ZWorldRender, не GPU-шейдер источника. |
| 22 | ElytraTarget | ElytraTarget +1 хелп. | ElytraTarget.java | 7/7 | В ОСНОВНОМ | 7/7 настроек; smartPredict по PredictionTicksMustTracker; missN=3. |
| 23 | AirStuck | AirStuck | AirStuck.java | 5/5 | В ОСНОВНОМ | 5/5 настроек; очередь пакетов и compat auraDistance() есть; missN=1. |
| 24 | ElytraMotion | ElytraMotion +1 хелп. | ElytraMotion.java | 2/2 | В ОСНОВНОМ | 2/2 настройки; RW freeze-handoff через ElytraMotionReallyWorldState подключён. |
| 25 | ElytraBooster | ElytraBooster +2 хелп. | ElytraBooster.java | 10/28 | В ОСНОВНОМ | v1.1.40: firework-ветка подключена через ElytraTargetFireworkMixin; слайдеры X/Y — customSlider (missT ложный); GrimGlideState полный; ротация в loadVec — локальная аппроксимация. |
| 26 | WallActionBypass | WallActionBypass +1 хелп. | WallActionBypass.java | 3/3 | В ОСНОВНОМ | 3/3 настройки, числа 1:1; ack по PlayerActionResponse есть. |
| 27 | PvPHelper | PvPHelper +2 хелп. | PvPHelper.java | 7/7 | В ОСНОВНОМ | 7/7 настроек; «Легитный» GuiMove-режим отсутствует в RealClient — isReady()=false (рейджовый путь). |
| 28 | PearlHelper | PearlHelper | PearlHelper.java | 0/0 | В ОСНОВНОМ | missN=1, missM=3 — адаптеры событий. |
| 29 | FakePlayer | FakePlayer | FakePlayer.java | 0/0 | В ОСНОВНОМ | missM=8 — ренеймы рендер-хуков Yarn. |
| 30 | Hands | Hands | Hands.java | 51/57 | В ОСНОВНОМ | Цветовые настройки на месте через hueSetting (missT ложный — скрипт не видит фабрику); missM=9 — шейдер-пайплайн заменён на Yarn-рендер. |
| 31 | HeatVeil | HeatVeil | HeatVeil.java | 8/8 | ЧАСТИЧНО | Настройки 8/8; шейдер переписан (исходник HCU1 зашифрован) — визуал приближён, не байт-в-байт. |
| 32 | MotionBlur | MotionBlur | MotionBlur.java | 1/1 | ЧАСТИЧНО | Настройки 1/1; шейдер переписан по смыслу (исходник HCU1 зашифрован), missM=7. |
| 33 | KillEffects | KillEffects | KillEffects.java | 7/8 | ЧАСТИЧНО | «Цвет» есть через hueSetting-фабрику (скрипт не видит); star head 0.83/1.46/0.33 restored; шейдер kill_burst переписан (HCU1). |
| 34 | RwFixer | RwFixer +1 хелп. | RwFixer.java | 3/3 | ДА, дословно | 3/3 настройки, числа 1:1 (577 vs 584 строк). |
| 35 | AutoBuy | AutoBuy +4 хелп. | AutoBuy.java | 12/10 | В ОСНОВНОМ | v1.1.40: полный порт 1342/1411 строк, per-item слайдеры (FunTime-каталог + RW builtin + все vanilla), AuctionWidget/Kast/PreviewService/Entry/ChatIdState портированы; missT/missN=0. |
| 36 | Bypass | Bypass +2 хелп. | Bypass.java | 15/7 | ЧАСТИЧНО | Настройки сверх источника, но Dimasik network-хелперов (BypassStopped/WaitingState) нет — Deviation в коде; 231 vs 532 строк. |
| 37 | MCP | Mcp | MCP.java | 0/0 | ЧАСТИЧНО | Минимальный JDK HttpServer 0.0.0.0:3000/mcp (ping/getState/sendChat); ScriptMcpDisabledBridge (63 KB) не портирован. |
| 38 | ObsBypass | ObsBypass | ObsBypass.java | 0/0 | ЧАСТИЧНО | Только platform-check + cleanup; transparent-window пайплайн отсутствует (Deviation в коде). |
| 39 | AutoBuild | AutoBuild +3 хелп. | AutoBuild.java | 12/11 | В ОСНОВНОМ | v1.1.41: ghost-render дословно (палитра -11549705/-1593835521, капы 4000/220); SchematicsHandler/PriceFormatter/PowerTracker на месте. |
| 40 | AutoBotFarm | AutoBotFarm +2 хелп. | AutoBotFarm.java | 5/5 | В ОСНОВНОМ | v1.1.43: AutoBotFarmMassState портирован (suitable-проверка пары заданий, register-цикл, chat-completion break200/craft30000) и подключён в QUESTS; BotSpawnController-путь адаптирован под BotManager.run. |
| 41 | KeyFinder | KeyFinder +1 хелп. | KeyFinder.java | 15/15 | В ОСНОВНОМ | v1.1.40-41: полный порт 1610/1681 строк (chunk-section скан, state-machine, void-телепорт FlyState с 9.5/0.001 дословно); missN=2 — ренеймы. |
| 42 | InventorySort | InventorySort | InventorySort.java | 3/2 | В ОСНОВНОМ | missM=59 ложный в массе: методы переименованы/слиты с хелперами, настройки 3/2 на месте, missN=3 (25/80/200). |
| 43 | UseTracker | UseTracker | UseTracker.java | 5/1 | В ОСНОВНОМ | Настроек больше источника (5 vs 1); missN=6 включает мусорные литералы (2002/2007 — годы в комментах). |
| 44 | AutoMace | AutoMace +1 хелп. | AutoMace.java | 21/11 | ДА, практически дословно | Настройки сверх источника за счёт хелперов; числа совпадают кроме суффиксов F; missM=0. |
| 45 | AutoMaceTarget | AutoMaceTarget +2 хелп. | AutoMaceTarget.java | 11/11 | В ОСНОВНОМ | 11/11 настроек, missN=3; «Легитный» GuiMove — аппроксимация guiMoveLegit(). |
| 46 | FullBright | FullBright | FullBright.java | 2/2 | В ОСНОВНОМ | v1.1.40: миксины подключены — EntityRenderer.getLight (calculateVec) + BlockModelRenderer BrightnessCache (calculatePos); «Обычный» gamma как был. |
| 47 | Chams | Chams | Chams.java | 19/14 | В ОСНОВНОМ | 19/14 настроек (свои + портированные), missN=6, missM=28 — рендер-адаптеры Yarn. |

## Сводка по категориям (после v1.1.40/v1.1.41/v1.1.43)
- **В ОСНОВНОМ** (36): Criticals, AntiCrystal, AutoBuy, KeyFinder, FullBright, BetterF3, AutoTool, AutoExplosion, AutoPotion, AntiServerSwap, GuiFixRW, AnchorAura, AntiTotem, AutoTrap, AutoWebTrap, CrystalAura, ElytraTarget, AirStuck, ElytraMotion, ElytraBooster, WallActionBypass, PvPHelper, PearlHelper, FakePlayer, Hands, AutoBuild, AutoBotFarm, InventorySort, UseTracker, AutoMaceTarget, Chams, + HeatVeil/MotionBlur шейдеры остаются приближёнными
- **ДА, дословно** (8): PearlBoost, CommandFixer, AutoFix, FastBreak, NoWebController, AutoThrow, AutoVault, RwFixer
- **ДА, практически дословно** (1): AutoMace
- **ОСОЗНАННО ОБРЕЗАНО** (1): AttackAura
- **ЧАСТИЧНО** (10): HeatVeil, MotionBlur, KillEffects, Bypass, MCP, ObsBypass (+ Criticals/AutoBuy/KeyFinder/FullBright закрыты в v1.1.40)

## Главные реальные пробелы (не ренеймы)
- **KeyFinder** — урезан сильнее всех (318 vs 1681 строк): chunk pre-scan и пакетная коррекция заменены block-scan вокруг игрока.
- **AutoBuy** — нет per-item слайдеров цен (цены только в json), порт 334 vs 1411 строк источника.
- **FullBright «Адаптивный»** — packed-light хуки не подключены в миксины; работает только «Обычный» gamma-режим.
- **AttackAura** — обрезан по ТЗ (режимы/настройки FunTime, SpookyTime, FOV, backtrack и др. удалены намеренно).
- **MCP / ObsBypass / Bypass** — каркасы без оригинальных подсистем (ScriptMcp bridge, transparent window, network state helpers).
- **HeatVeil / MotionBlur / KillEffects / CrystalAura-рендер** — шейдеры переписаны (исходники зашифрованы HCU1), не байт-в-байт.
- **ElytraBooster** — firework-ветка GrimGlideState не подключена (нет FireworkBoostEvent в RealClient).

## Методика и оговорки
- Скрипт сравнивает заголовки *Setting(...), числовые литералы (с нормализацией суффиксов F) и имена методов главного файла источника с-main портом (+ сиблинг-хелперы с тем же префиксом).
- Ложные срабатывания: фабрики `customSlider`/`hueSetting` (ElytraBooster, Hands) скрипт не видит — проверено вручную, настройки на месте. Ренеймы lifecycle-методов (`onAttackEntityEvent`->`onAttack` и т.п.) дают missM без потери логики.
- Raw JSON: audit47.json (тот же каталог, что скрипт).