# UniDict

[![License: MPL 2.0](https://img.shields.io/badge/License-MPL%202.0-brightgreen.svg)](https://opensource.org/licenses/MPL-2.0)
[![Release build](https://github.com/Max-Haswell/UniDict/actions/workflows/release.yml/badge.svg?branch=arena%2F9cf3eae9-unidict)](https://github.com/Max-Haswell/UniDict/actions/workflows/release.yml)
[![Latest release](https://img.shields.io/github/v/release/Max-Haswell/UniDict?include_prereleases&label=release)](https://github.com/Max-Haswell/UniDict/releases)

**UniDict для Minecraft 1.7.10** — мод, который объединяет одинаковые предметы, руды и
жидкости из разных модов в один ресурс и чинит под них рецепты. Это продолжение
оригинального [UniDict](https://github.com/WanionCane/UniDict) от WanionCane: возможности
свежих версий мода перенесены на 1.7.10, а найденные ошибки — исправлены.

Играли когда-нибудь в сборку с модами и замечали, что медь, олово и другие металлы
добавляют сразу несколько модов, и все они несовместимы друг с другом? UniDict решает
эту проблему гораздо проще и быстрее, чем правка десятков страниц рецептов в NEI.

**UniDict НЕ унифицирует генерацию руды!**

## Чем это продолжение отличается от оригинальной 1.7.10-версии

| | Оригинал `1.7.10-2.9.1` (2016) | Это продолжение (`v2.9.82`) |
|---|---|---|
| Виды ресурсов (kind'ы) | битовая маска `long`, жёсткий предел — 64 вида | последовательные `int`, предел снят |
| Конфигурация | один `UniDict.cfg` | + `IntegrationModule.cfg` (флаг на каждый мод), `ModConfigModule.cfg`, `specificEntrySorting.json`, дампы в `dump/*.txt` |
| Интеграции | 18 | 22: 21 мод + ваниль, из них 5 подключаются через рефлексию (dev-jar не нужен) |
| Рецепты | исследование и замена | + удаление по имени и regex, `ignoreModIdRecipes`, блэклисты по modId, `itemStacksOnly` |
| CraftTweaker | нет | плагин `mods.unidict`: удаление рецептов по kind и шаблоны shaped/shapeless |
| API | базовый | API v3 (`UniDictAPI`), `@UniDict.Integration`, регистрация рефлексионных реестров рецептов |
| Сделки жителей | не обрабатывались | `VillagerTradeHandler` приводит входы и выходы сделок к эталонным предметам |
| Ошибки | — | 18 задокументированных исправлений аудита + правки, вошедшие в релизы 2.9.3–2.9.82 |
| Сборка и релизы | вручную | CI на каждый push, релиз на каждое изменение, автообновление компиляционных зависимостей, тег `v<версия>` |
| Совместимость | — | форки IC2, Immersive Engineering и NuclearCraft (dev/api-jar берутся из них) |

За 2016–2026 годы выпущено 80 версий (`2.9.2` → `v2.9.82`); кодовая база выросла
с 53 до 68 Java-файлов и примерно с 4 300 до 6 800 строк.

## Что портировано из `UniDict-1.12.2-3.0.10`

Перенесено 17 возможностей из 20 — всё, что имеет смысл на 1.7.10:

* kinds как `int` и конфиг нового формата (совместимый со старыми значениями);
* `keepOneEntry`, блэклисты ресурсов и `userOreDictEntries` (`+`/`−` правки OreDictionary из конфига);
* дампы ресурсов в `config/UniDict/dump/*.txt` и `specificEntrySorting.json`;
* отдельный конфиг и аннотация `@Integration` на каждую интеграцию;
* `ModConfigModule` — правка конфигов NuclearCraft и Tinkers' Construct;
* удаление и игнорирование рецептов (`recipeToRemoveList`, regex, `ignoreModIdRecipes`);
* `registerNewCraftingIngredientsAsItemStacks` (`itemStacksOnly`) и Mekanism-ресёрчер;
* IC2 Classic (через IC2 API, пока форк держит `API_FLAVOUR = "legacy"`);
* автоскрытие дублей в NEI — аналог `RecipeBookClient` из 1.12.2;
* плагин CraftTweaker (MineTweaker3 3.5.0);
* пять новых интеграций через рефлексию: Actually Additions, TechReborn, Blood Magic,
  Draconic Evolution, Advanced Rocketry (через LibVulpes);
* API v3, `matchModVersions`, доработанный `UniOreDictionary`;
* обработка сделок деревенских жителей 1:1 (`VillagerTradeHandler`).

Не переносится осознанно: CoreMod/ASM (в 1.7.10 нет для него подходящей точки входа,
а без него мод остаётся самодостаточным) и полный `RecipeBookClient` — на 1.7.10 его роль
выполняет скрытие дублей в NEI. Подробный разбор — [docs/PORT-1.12.2-3.0.10.md](docs/PORT-1.12.2-3.0.10.md).

## Исправленные ошибки

Сквозной аудит кода (57 файлов на момент проверки) нашёл 18 ошибок — все исправлены,
список с «до/после» — в [docs/AUDIT.md](docs/AUDIT.md):

* **Падения (NPE / IndexOutOfBounds):** пустые списки входов рецептов IC2, пустые записи
  OreDictionary, предметы без `:` в имени, неполный `inputArray` в Hydraulicraft, `getHashes()`,
  возвращавший `null`.
* **Нарушенные контракты:** компаратор `itemStackComparatorByModName` возвращал `0` вместо `1`
  и не имел детерминированного порядка; `FixedSizeList` не обновлял `size`/`modCount`
  и путал границу `get(index)`.
* **Потеря данных и логика:** 3×3 рецепты транспонировались из-за `col * 3 + row`;
  рецепт удалялся из `CraftingManager` ещё до создания замены; `resourceBlackList`
  применялся слишком поздно; `matchModVersions` перепутал клиент и сервер.
* **Утечки и лишняя работа:** пул потоков не закрывался на каждой стадии загрузки
  (2 модуля × 4 стадии); сделки жителей переписывались каждые 100 тиков даже без изменений;
  `CraftTweaker`-плагин после `loadComplete` молча ничего не делал.

## Что делает мод

* Приводит «одинаковые» предметы из разных модов к одному «главному» предмету:
  слитки, пыль, самородки, блоки, пластины, шестерни и т. д. (список ресурсов и видов
  настраивается в `config/UniDict.cfg`).
* Чистит Ore Dictionary: в каждом словарном имени остаётся один эталонный предмет,
  дубликаты скрываются в NEI (опции `keepOneEntry`, `autoHideInNEI`).
* Переписывает входы и выходы рецептов в самом моде и в интеграциях, чтобы машины
  принимали унифицированные предметы.
* Добавляет рецепты сжатия «9 мелких → 1 крупный» и обратные.
* Может удалять «нестандартные» предметы из входов машин (`inputReplacement`).
* Сообщает о новой версии на [GitHub Releases](https://github.com/Max-Haswell/UniDict/releases):
  клиент — в чат, сервер — в консоль после полного запуска (отключается опцией
  `B:checkForUpdates=false` в `config/UniDict.cfg`).

## Статус интеграций

Помимо ванили, UniDict интегрируется с популярными модами. Список для этой ветки
(**Minecraft 1.7.10**), он соответствует тому, что реально реализовано в коде:

* **Ваниль** — верстак, печь, сундуки с добычей, сделки деревенских жителей
* **AbyssalCraft** — трансмутатор
* **Applied Energistics 2** — жернов (Grindstone)
* **Electrical Age** — дробилка, плиточный станок
* **Ender IO** — плавильня сплавов, SAG Mill, Ore Dictionary Preferences
* **Flaxbeard's Steam Power** — тигель, паровой дробитель
* **Forestry** — плотницкие рецепты и ящики (crates), бронзовые предметы
* **Foundry** — плавильня сплавов, атомайзер, литьё
* **Hydraulicraft** — дробилка, промывочная машина
* **Industrial Craft 2** — дробилка, компрессор, доменная печь, центрифуга, металлоформер,
  верстаки механика (совместим с форком `Max-Haswell/Industrial-Craft-2`, включая dev-API-артефакт)
* **Immersive Engineering** — дуговая печь, доменная печь, дробилка, пресс для металла
* **Magneticraft** — дробилка, мельница, сито
* **Actually Additions** — крашер, лут сундуков, шары из шерсти, реконструктор (рефлексия)
* **TechReborn** — все машинные рецепты (рефлексия)
* **Blood Magic** — алтарь, алхимия, привязка (рефлексия)
* **Draconic Evolution** — удвоение руды (рефлексия)
* **Advanced Rocketry** — машинные рецепты через LibVulpes (рефлексия)
* **Mekanism** — дробилка, камера обогащения, металлургический инфузор, верстаки Mekanism
* **NuclearCraft** — дробилка, электрическая дробилка
* **Railcraft** — доменная печь
* **Tinkers' Construct** — литьё (касты), правка поведения плавильни
* **Thermal Expansion** — печь на красном камне, пульверизатор, индукционная плавильня

> Список интеграций для более новых версий мода (1.12.2 и т. д.) отличается —
> он указан в оригинальном репозитории и на [вики](https://github.com/WanionCane/UniDict/wiki).

## API для разработчиков

UniDict — не только унификация: в нём есть Java API (`wanion.unidict.api.UniDictAPI`)
и готовые helper-классы для сторонних модов — `ForestryUniHelper`, `FoundryUniHelper`,
`FurnaceUniHelper`, `IEUniHelper`, `TConUniHelper`. Через API можно получать ресурсы
и их «эталонные» предметы, удалять рецепты литья и штампов, скрывать предметы в NEI.

Плагин CraftTweaker (MineTweaker3) есть:

```zs
mods.unidict.removeRecipesByKind("ingot");                 // удалить рецепты верстака по kind
mods.unidict.removeRecipesByKind("ingot", ["ore"]);        // только для ресурсов с kind "ore"
mods.unidict.removeFurnaceRecipesByKind("ore");            // то же для печи
mods.unidict.newShapedRecipeTemplate("block", 1, [["ingot","ingot","ingot"], ...]);
mods.unidict.newShapelessRecipeTemplate("nugget", 9, ["ingot"]);
```

Ячейки шаблонов принимают имена kind'ов, OreDict-имена и конкретные предметы CT
(`<item:minecraft:iron_ingot>`). Примеры — в [examples/](examples/README.md).

## Сборка и релизы

* Требования: **JDK 8**, Gradle Wrapper 5.6.4, ForgeGradle 1.2 (форк
  `com.anatawa12.forge:ForgeGradle`, т. к. официальный качает Minecraft с мёртвого URL).
* Все зависимости модов лежат в `libs/` и подключаются в `build.gradle`.
* Локальная сборка:

  ```bash
  ./gradlew build          # результат: build/libs/UniDict-1.7.10-<версия>.jar
  ```

* **CI:** каждый push собирается GitHub Actions, и по нему публикуется GitHub Release
  с описанием в общем стиле: раздел «Внесённые изменения» (таблица
  `# | Описание изменения | Коммит`) и раздел «Установка».
  В релизе ровно один файл `UniDict-v<версия>.jar`, тег — `v<версия>`.
  Подробности — [docs/RELEASES.md](docs/RELEASES.md).
* Полный статус возможностей, API и конфигурации — [docs/STATUS.md](docs/STATUS.md).
* Совместимость с серверными проектами (HaswellCore, EventHelper) и форками IC2/IE/NuclearCraft —
  [docs/COMPATIBILITY.md](docs/COMPATIBILITY.md).
* Технический разбор кодовой базы ветки 1.7.10 — [docs/ANALYSIS-1.7.10.md](docs/ANALYSIS-1.7.10.md).
* Сравнение с `UniDict-1.12.2-3.0.10` и план переноса его возможностей — [docs/PORT-1.12.2-3.0.10.md](docs/PORT-1.12.2-3.0.10.md).

## Сообщения об ошибках и предложения

Используйте [трекер задач](https://github.com/Max-Haswell/UniDict/issues) и шаблоны
issue. В отчёте полезно указать: версию мода, версию Forge, список модов,
шаги воспроизведения и `logs/fml-client-latest.log`.

## Участие в разработке

Хотите добавить свою интеграцию, исправить баг или падение, добавить новую функцию?
Форкните репозиторий, закоммитьте изменения и откройте pull request. Изменения будут
проверены, и при отсутствии проблем попадут в следующий релиз.

## Благодарности

| Кому | За что |
|---|---|
| **WanionCane** — автор UniDict | оригинальный мод для 1.7.10–1.12.2, 141 коммит в апстриме, дизайн унификации, ресурсов, kinds и OreDict-чистки; [вики](https://github.com/WanionCane/UniDict/wiki) и [CurseForge](https://www.curseforge.com/minecraft/mc-mods/unidict) |
| **ElektroKill** | второй по вкладу разработчик оригинала (80 коммитов): интеграции и правки ядра |
| **fangedhex, codewarrior0, Nedelosk, StevenSeegal, TonRZN, clienthax** | вклад в оригинальный UniDict |
| **Создатели модов, с которыми интегрируется UniDict** | открытые API и рецепты: IC2, Immersive Engineering, NuclearCraft, Mekanism, Thermal Expansion, Forestry, Tinkers' Construct, Railcraft, Applied Energistics 2, Ender IO, Foundry, Flaxbeard's Steam Power, Electrical Age, Hydraulicraft, Magneticraft, AbyssalCraft, Actually Additions, TechReborn, Blood Magic, Draconic Evolution, Advanced Rocketry/LibVulpes |
| **GTNewHorizons** | maven-репозиторий и актуальные форки зависимостей, используемых при сборке: NotEnoughItems, CodeChickenCore, Tinkers' Construct, Mantle, Forestry, Railcraft, Ender IO, EnderCore, Applied Energistics 2, CraftTweaker |
| **Сообщество Minecraft 1.7.10** | баг-репорты, тестирование сборок и предложения по интеграциям |

## Лицензия

Проект распространяется по [Mozilla Public License 2.0](LICENSE).
Это форк оригинального [UniDict](https://github.com/WanionCane/UniDict) от WanionCane;
исходная страница мода — [CurseForge](https://minecraft.curseforge.com/projects/unidict).
