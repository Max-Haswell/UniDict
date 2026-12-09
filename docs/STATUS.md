# Статус UniDict 1.7.10

Сводка того, что реализовано в ветке `arena/9cf3eae9-unidict` (версию см. в
`gradle.properties`, актуальный релиз — в GitHub Releases).

## 1. Возможности 3.0.10 (портировано 17 из 20)

| № | Возможность | Статус |
|---:|---|---|
| 1 | kinds как `int` (лимит 64 снят) | готово |
| 2 | конфиг в стиле 3.0.10 | готово |
| 3 | `keepOneEntry` + блэклисты | готово |
| 4 | дампы в `config/UniDict/dump/*.txt` | готово |
| 5 | `specificEntrySorting.json` | готово |
| 6 | `userOreDictEntries` | готово |
| 7 | отдельный конфиг и `@Integration` на каждую интеграцию | готово |
| 8 | `ModConfigModule` (NuclearCraft, TConstruct) | готово |
| 9 | удаление/игнор рецептов (`recipeToRemoveList`, regex, `ignoreModIdRecipes`) | готово |
| 10 | `registerNewCraftingIngredientsAsItemStacks` (`itemStacksOnly`) | готово |
| 11 | Mekanism-ресёрчер (`Shaped/ShapelessMekanismRecipe`) | готово |
| 12 | IC2 Classic | работает через IC2 API; отдельный путь под 1.12.2-API не нужен, пока форк держит `API_FLAVOUR = "legacy"` |
| 13 | автоскрытие дублей в NEI | готово |
| 14 | плагин CraftTweaker (MineTweaker3) | готово: удаление по kind + шаблоны рецептов |
| 15 | новые интеграции | AA, TechReborn, Blood Magic, Draconic Evolution, Advanced Rocketry (рефлексия) |
| 16 | API v3 | готово |
| 17 | `matchModVersions`, `UniOreDictionary` | готово |
| 18 | CoreMod/ASM | не переносится (по решению) |
| 19 | `RecipeBookClient` | аналог — скрытие в NEI |
| 20 | Villager 1:1 | готово (`VillagerTradeHandler`) |

## 2. Интеграции

**Компилируются против dev-jar из `libs/`:** ваниль (верстак, печь, сундуки),
AbyssalCraft, Applied Energistics 2, Electrical Age, Ender IO, Flaxbeard's Steam Power,
Forestry, Foundry, Hydraulicraft, IC2, Immersive Engineering, Magneticraft, Mekanism,
NuclearCraft, Railcraft, Tinkers' Construct, Thermal Expansion.

**Через рефлексию (dev-jar не нужен):** Actually Additions, TechReborn, Blood Magic,
Draconic Evolution, Advanced Rocketry (через LibVulpes).

Добавить свой мод можно без пересборки: `S:reflectiveRecipeRegistries` (форматы
`класс#поле` и `класс#геттер#поле`) или `UniDictAPI.registerReflectiveRecipeRegistry(...)`.

## 3. CraftTweaker (MineTweaker3 3.5.0)

```zs
mods.unidict.removeRecipesByKind("ingot");
mods.unidict.removeRecipesByKind("ingot", ["ore"]);
mods.unidict.removeFurnaceRecipesByKind("ore");
mods.unidict.newShapedRecipeTemplate("block", 1, [["ingot","ingot","ingot"], ...]);
mods.unidict.newShapelessRecipeTemplate("nugget", 9, ["ingot"]);
```

Ячейки: имя kind'а, OreDict-имя или предмет CT (`<item:...>`, `<oredict:...>`).
Пустая строка/`null` — пустая ячейка. Рецепт создаётся для каждого ресурса,
у которого есть все использованные kind'и.

## 4. Java API (`wanion.unidict.api.UniDictAPI`)

`getResource`, `getResources(String...)`, `getResources(int)`, `getResources(int...)`,
`getKind`, `getResourceHandler`, `getOreEntries`, `getOreMainEntry`,
`addItemStackToBlackList`, `addModIdToCraftingIntegrationBlackList`,
`addCurrentModToCraftingIntegrationBlackList`, `registerReflectiveRecipeRegistry`.

Для интеграций: `@UniDict.Integration` на `public`-наследнике `AbstractIntegrationThread`
или `IntegrationModule.registerIntegration(Class)` в `preInit`.

## 5. Конфигурация

* `config/UniDict/UniDict.cfg` — general (в том числе `checkForUpdates` — проверка
  новой версии на GitHub Releases: клиент пишет в чат, сервер — в консоль после полного
  запуска), inputReplacement, resources, dump, vanillaIntegrations,
  reflectionIntegrations, integrations, modules.
* `config/UniDict/IntegrationModule.cfg` — флаг на каждую интеграцию.
* `config/UniDict/ModConfigModule.cfg` — правка конфигов NuclearCraft/TConstruct.
* `config/UniDict/specificEntrySorting.json`, `config/UniDict/jsonFormatGuide.txt`,
  `config/UniDict/dump/*.txt`.

Пример с комментариями — `examples/UniDict.cfg.example`.

## 6. Компиляционные версии

В `libs/` лежат закреплённые dev-jar'ы (для локальной сборки), а CI **перед каждой
релизной сборкой** запускает `.github/scripts/refresh-deps.sh`: он спрашивает последние
версии (maven GTNH + релизы форков), подменяет jar'ы и пишет таблицу
«Мод | Было | Стало | Источник» в Summary. Если версия недоступна — остаётся закреплённая
из `libs/` и печатается предупреждение, сборка не падает.
Автообновление можно выключить при ручном запуске (`latest_deps = false`).
Наборы проверены workflow `Probe GTNH deps` — компилируются:

| Мод | В `libs/` | В CI (GTNH) |
|---|---|---|
| NotEnoughItems | 1.0.5.120-dev | 2.9.28-GTNH |
| CodeChickenCore | 1.0.7.47-dev | 1.5.2 |
| EnderIO / EnderCore | 2.3.0.428 / 0.2.0.36 | 2.11.3 / 0.6.1 |
| Forestry | 4.2.14.62 | 4.12.3 |
| Railcraft | 9.12.2.0 | 9.18.2 |
| Tinkers' Construct / Mantle | 1.8.8 / 0.3.2b | 1.15.7-GTNH / 0.6.0 |
| Applied Energistics 2 | rv3-beta-6-dev | rv3-beta-999-GTNH |
| IC2 | 2.2.823-experimental-dev | api-jar последнего релиза форка (`v2.2.884`) |
| Immersive Engineering | 0.7.7-deobf | release-jar форка (`v0.8.17`) |
| NuclearCraft | 1.9c | release-jar форка (`v1.9.17`) |

Артефактов CoFH/Thermal Expansion, Mekanism, Foundry, Flaxbeard's, Magneticraft,
Hydraulicraft, AbyssalCraft, Electrical Age в maven GTNH нет — для них остаются версии
из `libs/`. IC2, IE, NuclearCraft и AE2 подтягиваются из релизов GitHub (AE2 — напрямую
из GTNH, потому что `<latest>` в их maven отстаёт: metadata отдавала `rv3-beta-999-GTNH`,
а актуальный релиз — `rv3-beta-1107-GTNH`). Для CoFH/Thermal с 1.7.10 артефактов нет
ни в maven GTNH, ни в maven CoFH (covers1624), а CurseForge закрыт от автоматических
загрузок — поэтому их jar'ы обновляются только вручную в `libs/`.

CodeChickenLib в maven GTNH не публикуется — с CodeChickenCore 1.5.x он **вшит** в CodeChickenCore
(`codechicken/lib` внутри jar), поэтому отдельный `CodeChickenLib` из `libs/` в CI удаляется,
чтобы не было дублей классов. Локальная сборка по-прежнему использует пару
CodeChickenCore 1.0.7.47 + CodeChickenLib 1.1.3.138.

## 7. Совместимость

* **HaswellCore** (Forge + Bukkit) — штатный FML, NMS/ASM-хуков у UniDict нет;
  рецепты плагинов регистрируются позже наших интеграций и не пересобираются.
* **EventHelper** — пересечений нет (приваты/права против OreDict).
* **Форк IC2** (`Max-Haswell/Industrial-Craft-2`) — контракт API зафиксирован с двух
  сторон, сборка UniDict идёт против `Industrial.Craft.2-<ver>-api.jar`, в лог пишется
  `IC2 recipe API flavour: legacy`.
* **Форк IE** (`Max-Haswell/Immersive-Engineering`) — API рецептов совпадает с 0.7.7.
* **Форк NuclearCraft** (`Max-Haswell/Nuclear-Craft`) — `NCRecipeHelper`, `CrusherRecipes`,
  `CrusherRecipesOld` сохранены; `nc.config.NCConfig` отсутствует — правка конфига пропускается.

Подробности — `docs/COMPATIBILITY.md`.

## 8. Что осталось (опционально)

1. Смоук-тест в игре на реальном сервере (NEI без дублей, лог без ошибок UniDict).
2. Ресёрчер IC2 под 1.12.2-API — только если форк сменит `API_FLAVOUR` на `"modern"`.
3. Chickens (1.7.10) — API не проверено, репозиторий 1.7.10 недоступен.
4. Расширение CT-плагина: удаление рецептов машин других модов (сейчас верстак и печь).
