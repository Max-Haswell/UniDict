# Порт `UniDict-1.12.2-3.0.10` → ветка 1.7.10

Документ отвечает на три вопроса:

1. **Чем отличается** наша ветка 1.7.10 от `UniDict-1.12.2-3.0.10`.
2. **Что нового** есть в 3.0.10 и чего у нас нет.
3. **Как всё это перенести** на 1.7.10 — по фазам, с оценкой риска, объёма и с явными N/A-пунктами.

---

## 0. Коротко (TL;DR)

* Между версиями не «несколько фич», а **другой каркас**: 3.0.10 построен на внешней библиотеке `wanionlib` (модули, стадии загрузки, `MetaItem`, `RecipeHelper`), у нас всё это лежит внутри мода.
* Главное техническое улучшение 3.0.10 — **kinds перестали быть битовой маской `long`** и стали последовательными `int`. У нас маска — это жёсткий предел **64 kind'ов** и завязка всей конфигурации/API на `long`-маски.
* Появились: **отдельный конфиг на каждую интеграцию** (`IntegrationModule.cfg`), **модуль правки чужих конфигов** (`ModConfigModule.cfg`), **JEI-скрытие**, **CraftTweaker-API**, **дампы**, **JSON-сортировка по каждому entry**, **`+`/`-` правки OreDictionary из конфига**, **удаление рецептов по имени/regex**, **16 новых интеграций** (Villager + 15 модовых).
* Часть 3.0.10 перенести **невозможно** (в 1.7.10 нет `Ingredient`/`OreIngredient`, `IRecipe` с registry-name, `ForgeRegistries.RECIPES`, JEI, CraftTweaker, `VillagerRegistry`-карьер): CoreMod/ASM, удаление рецептов по имени, JEI-плагин, CraftTweaker-плагин в исходном виде.
* Полный объём — примерно **30–50 человеко-дней**; MVP (kinds→int + конфиг v3 + конвейер рецептов + конфиги модулей) — **10–14 дней** и закрывает 80 % пользовательской ценности.
* В 3.0.10 остались баги, которые переносить **не надо**: контракт `Comparator.compare` (возвращает `0` вместо `1` для неравных), аддитивный ключ рецепта (`sum += 31 * key`), порядок регистрации сторонних интеграций.

---

## 1. Методика сравнения и её ограничения

| Что | Как |
|---|---|
| Артефакт `UniDict-1.12.2-3.0.10.jar` | **Скачать нельзя**: в релизах GitHub ассетов нет (только теги), CurseForge недоступен. |
| Чем заменён | Исходники ветки `1.12.2` репозитория `WanionCane/UniDict`, HEAD `1ef78ec` (2021-11-22, «1.12.2-3.0.10: moved our CraftTweaker Integration to happen at Post Init…»), `build.gradle: version = "1.12.2-3.0.10"`. Версия в коде и в commit message совпадает → **это ровно те исходники, из которых собран jar**. |
| Сравнение | Построчное чтение обеих кодовых баз + сравнение списков файлов и LOC. Байткод jar не сверялся (недоступен). |
| Наша сторона | ветка `arena/…`, база `c2fbef6` (HEAD апстрима `1.7.10`), мод-версия `1.7.10-2.9.2`. |

Объём кода:

| | 1.7.10 (наша) | 1.12.2-3.0.10 | дельта |
|---|---|---|---|
| Java-файлов | 53 | 62 | +9 |
| строк | 4 324 | 6 962 | +2 638 (+61 %) |
| интеграций | 18 | 28 | +10 нетто (16 новых, 6 только у нас) |
| рецепт-ресёрчеров | 3 (+интерфейс) | 5 (+интерфейс, +абстрактный) | +2 |
| плагинов (JEI/CT) | 0 (только NEI-хелпер) | 2 (+3 вспомогательных) | +5 |
| модулей | свой самописный (`module/*`) | `wanionlib` | архитектурная замена |

---

## 2. Архитектурная разница

### 2.1. Зависимости

| | 1.7.10 | 1.12.2-3.0.10 |
|---|---|---|
| Зависимость в `@Mod` | нет (самодостаточен) | `required-after:wanionlib@[1.12.2-2.5,);after:*` |
| Модульная шина | свои `module/ModuleHandler`, `AbstractModule`, `AbstractModuleThread`, `LoadStage`, `SpecifiedLoadStage` | `wanion.lib.module.*` |
| `MetaItem` (упаковка ItemStack в long) | свой `wanion/unidict/MetaItem.java` (128 стр.) | `wanion.lib.common.MetaItem` |
| `Dependencies` (DI-контейнер) | свой `common/Dependencies.java` (81 стр.) | `wanion.lib.common.Dependencies` |
| `Util` | свой `common/Util.java` (66 стр.) | `wanion.lib.common.Util` (рефлексия, `getModName`, списки) |
| `RecipeHelper` | свой `helper/RecipeHelper.java` (86 стр.), `rawShapeToShape → Object[]` | `wanion.lib.recipe.RecipeHelper`, `rawShapeToShape → RecipeAttributes` |
| `IRecipeResearcher` | свой `recipe/IRecipeResearcher.java` (42 стр.) | `wanion.lib.recipe.IRecipeResearcher` (обобщённый `<S extends IRecipe, L extends IRecipe>`) |

**Важный факт для плана:** WanionLib существует и для 1.7.10 — ветка `1.7.10`, версия `1.7.10-1.8`, 23 java-файла. В ней уже есть `Dependencies`, `ModuleHandler`, `AbstractModule(Thread)`, `LoadStage`, `SpecifiedLoadStage`, `MetaItem`, `Util`, `FixedSizeList`, `RecipeHelper`, `MineTweakerHelper`. **Но** в 1.7.10-версии библиотеки нет `RecipeAttributes` (там `rawShapeToShape` возвращает `Object[]`), нет `IRecipeResearcher`, и API модулей чуть беднее (в 1.12.2 добавлен `nameModuleMap`/`getModule(name)`/`getManager()`).

Отсюда развилка:

| Вариант | Плюсы | Минусы | Вердикт |
|---|---|---|---|
| A. Подключить WanionLib (`1.7.10-1.8` апстрим или **`1.11.0-GTNH`** — есть в целевой сборке, см. §12) | меньше кода у нас, «как у автора»; формат `MetaItem` совпадает с нашим | жёсткая зависимость; всё равно нужны локальные `RecipeAttributes`/`IRecipeResearcher` | **рекомендуется для сборок с WanionLib** |
| B. Оставить локальные классы и выровнять их API под 1.12.2-код | сохраняем самодостаточность; правки небольшие (~0,5–1 день) | код интеграций придётся писать против локальных классов (импорты) | запасной вариант, если WanionLib не гарантирован |

### 2.2. Состав пакетов

| Пакет | 1.7.10 файлов/строк | 1.12.2 файлов/строк | Комментарий |
|---|---|---|---|
| корень | 5 / 612 | 3 / 451 | у нас `LoadStage`, `MetaItem` — переехали в lib |
| `api` | 6 / 290 | 1 / 98 | у нас 5 хелперов (`Forestry`, `Foundry`, `Furnace`, `IE`, `TCon`) — в 1.12.2 удалены |
| `common` | 6 / 351 | 4 / 367 | появился `SpecificEntryItemStackComparator` |
| `core` | — | 2 / 116 | CoreMod + ASM-трансформер — только 1.12.2 |
| `integration` | 20 / 1 527 | 30 / 2 801 | +16 новых, −6 старых |
| `modconfig` | — | 4 / 169 | только 1.12.2 |
| `module` | 4 / 188 | — | заменено lib |
| `plugin` | — | 5 / 523 | JEI + CraftTweaker |
| `proxy` | — | 2 / 182 | у нас прокси нет вообще (всё в `UniDict`) |
| `recipe` | 4 / 518 | 6 / 1 216 | +абстрактный, +Mekanism, +IC2C |
| `resource` | 5 / 688 | 5 / 1 039 | kinds→int, dumps, JEI |
| `helper` | 3 / 150 | — | `NEIHelper`, `RecipeHelper`, `ResourceHelper` |

---

## 3. Карта соответствия файлов

Полная инвентаризация — в **Приложении A**. Здесь — смысловые группы.

### 3.1. Общие (есть в обеих версиях, но переписаны)

`Config`, `UniDict`, `UniOreDictionary`, `api/UniDictAPI`, `common/Reference`, `common/Util`, `common/SpecificKindItemStackComparator`, все 5 файлов `resource/*`, `integration/AbstractIntegrationThread`, `IntegrationModule` (у нас `integration/`, там же), а также 12 интеграций: `Crafting`, `Furnace`, `AE2`, `AbyssalCraft`, `EnderIO`, `Forestry`, `IC2`, `IE`, `Magneticraft`, `Mekanism`, `RailCraft`, `TE`.

### 3.2. Только в 1.12.2-3.0.10

* `common/SpecificEntryItemStackComparator` — сортировка по entry из JSON.
* `core/UniDictCoreMod` + `core/UniDictCoreModTransformer` — ASM: добавляет `oreName` в `OreIngredient` и переписывает `Util.getOreNameFromIngredient`.
* `proxy/CommonProxy` + `proxy/ClientProxy` — разнесение логики по сторонам (у нас `UniDict` делает всё).
* `plugin/UniDictJEIPlugin`, `plugin/crafttweaker/UniDictCraftTweakerPlugin` + `removalByKind/{RemovalByKind,Crafting,Furnace}`.
* `modconfig/{AbstractModConfigThread,ModConfigModule,NuclearCraftModConfig,TConstructModConfig}`.
* `recipe/{AbstractRecipeResearcher,MekanismRecipeResearcher,IC2CRecipeResearcher}`.
* 16 интеграций: `ActuallyAdditions`, `AdvancedRocketry`, `AdvancedSolarPanels`, `AstralSorcery`, `BaseMetals`, `BloodMagic`, `Chickens`, `DraconicEvolution`, `Embers`, `ForgeCraft`, `GadgetryCore`, `GadgetryMachines`, `IC2C`, `IndustrialForegoing`, `TechReborn`, `Villager`.

### 3.3. Только у нас (в 1.12.2 удалено или не имеет смысла)

| Файл | Что делает | Судьба при порте |
|---|---|---|
| `integration/ChestIntegration` | чинит лут в сундуках (в 1.12 лут — JSON) | **оставить**, в 1.12.2 аналога нет |
| `integration/ElectricalAgeIntegration` | рецепты Electrical Age | оставить (мода нет на 1.12) |
| `integration/FSPIntegration` | Flaxbeard's Steam Power | оставить |
| `integration/FoundryIntegration` | литейные рецепты | оставить (в 1.12.2 закомментирована в enum) |
| `integration/HydraulicraftIntegration` | рецепты Hydraulicraft | оставить |
| `integration/NuclearCraftIntegration` | машины NuclearCraft | оставить (в 1.12.2 заменено модулем `modconfig`) |
| `helper/NEIHelper` | скрытие в NEI | оставить и **развить** (аналог JEI-плагина) |
| `api/helper/*` (5 шт.) | публичные хелперы для модов-зависимостей | оставить, пометить deprecated в пользу API v3 |
| `module/*`, `common/{Dependencies,Instantiator,FixedSizeList}`, `LoadStage`, `MetaItem` | локальный каркас | оставить, выровнять API |

---

## 4. Что нового в 3.0.10 (то, чего у нас нет)

### 4.1. Модель ресурсов: kinds как последовательные `int`

**Было (у нас):** `Resource.register()` → `kind = 1 << totalKindsRegistered++`, всё хранится в `long`-масках: `filteredClone(long kinds)`, `getResources(Collection, long kinds)`, `ownerOfEveryThing : TObjectLongMap`, отдельная секция конфига `ownerOfEvery<Kind>` на каждый вид.

**Стало (3.0.10):** `kind = ++totalKindsRegistered` (`int`), `TObjectIntMap`/`TIntObjectMap`, наборы `TIntList`, `getKindFromName`, `kindNamesToKindList`, `copies` (клоны для `customUnifiedResources`).

Почему это важно: маска `long` — это предел **64 kind'а** и невозможность иметь «kind с тем же битом»; плюс вся конфигурация и публичное API завязаны на `long`-маски, что неудобно для сторонних модов. Перенос — **самая ценная и самая инвазивная** часть.

Сопутствующие изменения:
* `Config`: вместо секций `ownerOfEvery<Kind>` — один список `S:ownerOfEveryThing` (`minecraft, thermalfoundation, substratum, ic2, mekanism, immersiveengineering, techreborn`) + JSON-переопределения на entry/kind.
* `Config`: `metalsToUnify` (список металлов), `childrenOfMetals` (список kind'ов-«детей»), `resourceBlackList` (`Aluminium, Alumina, Chrome, Redstone`).
* `UniResourceContainer`: `getMainEntry()`, `getMainEntry(int size)`, `getMainEntry(ItemStack)`, `originalEntries`, `isSorted`, `sort()`, `getComparator()`, `getHashes()`.
* `ResourceHandler`: `getContainer(ItemStack)`, `getContainer(Resource, int kind)`, `getKind`, `getMainItemStack`, `getMainItemStacksChecked`, `setMainObjects`.

### 4.2. Конфиг v3 — полный список опций

Категории и дефолты 3.0.10 (файл `./config/unidict/UniDict.cfg`; у нас `./config/UniDict.cfg` из-за modid с большой буквы):

**general**

| Опция | Тип | Дефолт | Что делает |
|---|---|---|---|
| `libraryMode` | bool | `false` | мод грузится, API работает, унификация не выполняется (для модов-зависимостей) |
| `keepOneEntry` | bool | `false` | оставлять по одному ItemStack на entry |
| `keepOneEntryModBlackList` | list | — | моды-исключения для `keepOneEntry` |
| `keepOneEntryKindBlackList` | list | — | kinds-исключения |
| `keepOneEntryEntryBlackList` | list | — | entries-исключения |
| `keepOneEntryBlackListsAsWhiteLists` | bool | `false` | трактовать три списка выше как whitelist |
| `keepOneEntryDisableHideFromJEI` | bool | `false` | не скрывать в JEI то, что исключено из `keepOneEntry` |
| `itemStacksNamesToIgnore` | list | — | ItemStack'и, которые не унифицировать (`minecraft:iron_ingot#0`) |
| `registerNewCraftingIngredientsAsItemStacks` | bool | `false` | новые ингредиенты рецептов регистрировать как ItemStack (убирает «карусель» в JEI) |
| `autoHideInJEI` | bool | `true` (если JEI есть) | автоскрытие дублей в JEI |
| `autoHideInJEIKindBlackList` | list | `ore` | kinds, которые не скрывать |
| `autoHideInJEIEntryBlackList` | list | — | entries, которые не скрывать |
| `autoHideInJEIResourceBlackList` | list | — | ресурсы, которые не скрывать |
| `autoHideInJEIItemBlackList` | list | — | конкретные ItemStack'и, которые не скрывать |
| `userOreDictEntries` | list | — | правки OreDictionary до унификации: `weirdStone+minecraft:stone#1` (добавить), `weirdStone-minecraft:stone#1` (убрать) |

**dump**

| Опция | Тип | Дефолт | Что делает |
|---|---|---|---|
| `kindsDump` | bool | `false` | дамп всех kinds в `config/unidict/dump` |
| `entriesDump` | bool | `false` | дамп всех entries |
| `unifiedEntriesDump` | bool | `false` | дамп унифицированных entries |

**inputReplacement**

| Опция | Тип | Дефолт | Что делает |
|---|---|---|---|
| `furnace` | bool | `false` | убрать нестандартные входы в рецептах печи |
| `mekanism` | bool | `false` | то же для Mekanism |
| `ic2` | — | закомментировано | заготовка |

**resources**

| Опция | Тип | Дефолт | Что делает |
|---|---|---|---|
| `enableSpecificKindSort` | bool | `false` | включить сортировку по kind из JSON |
| `enableSpecificEntrySort` | bool | `false` | включить сортировку по entry из JSON |
| `ownerOfEveryThing` | list | `minecraft, thermalfoundation, substratum, ic2, mekanism, immersiveengineering, techreborn` | приоритет модов |
| `metalsToUnify` | list | 24 металла | какие металлы унифицировать |
| `childrenOfMetals` | list | `ore, dustTiny, dustSmall, chunk, dust, nugget, ingot, block, plate, gear, rod` | какие kind'ы считать «формами» металла |
| `resourceBlackList` | list | `Aluminium, Alumina, Chrome, Redstone` | ресурсы-исключения (влияет на API) |
| `recipeToIgnoreList` | list | 8 ванильных рецептов (`minecraft:iron_nugget` …) | имена рецептов, которые Crafting Integration не трогает |
| `recipeToRemoveList` | list | — | имена рецептов, которые надо удалить |
| `treatRecipeToRemoveAsRegex` | bool | `false` | считать `recipeToRemoveList` регулярками |
| `ignoreModIdRecipes` | list | `oreshrubs` | моды, чьи рецепты не трогать |
| `furnaceInputsToIgnore` | list | — | входы печи-исключения |
| `furnaceOutputsToIgnore` | list | — | выходы печи-исключения |
| `customUnifiedResources` | list | `Obsidian:dustTiny\|dust`, `Stone:dust`, … | ручные объединения ресурсов |
| `ieIntegrationDuplicateRemoval` | bool | `true` | убирать дубли в IE |

**modules**

| Опция | Дефолт |
|---|---|
| `integration` | `true` (выключить все интеграции) |
| `modConfig` | `true` (правка чужих конфигов) |

У нас по факту есть только часть: `keepOneEntry` (без blacklist-ов и whitelist-режима), `kindDebugMode` (вместо трёх дампов), `enableSpecificKindSort`, `ownerOfEvery<Kind>` (по секции на kind), `childrenOfMetals`, `customUnifiedResources`, `ownerOfEveryThing` в виде `TObjectLongMap`.

### 4.3. Модульная система и конфиги модулей

* `IntegrationModule` (112 стр.): enum из **29** интеграций c `modId`, `enabledByDefault`, `blackListedModId` (для `ic2` исключается `ic2-classic-spmod`), отдельный `config/unidict/IntegrationModule.cfg`, флаг на каждую интеграцию, имя ключа через `WordUtils.capitalizeFully(...)`.
* `registerIntegration(Class)` + аннотация `@UniDict.Integration` — **сторонний мод может зарегистрировать свою интеграцию**.
* `ModConfigModule` (60 стр.) + enum `NUCLEARCRAFT`/`TCONSTRUCT` + `config/unidict/ModConfigModule.cfg`.
* `ModConfig`-треды работают на стадии `INIT`, читают `ownerOfEveryThing` и **правят чужие конфиги рефлексией**:
  * NuclearCraft: `nc.config.NCConfig.ore_dict_priority`, `ore_dict_priority_bool = true`, `ore_dict_raw_material_recipes = true`;
  * TConstruct: `slimeknights.tconstruct.library.utils.RecipeUtil.orePreferences` + очистка `preferenceCache`.
* Аннотация `@SpecifiedLoadStage(stage = LoadStage.INIT)` для тредов модуля.

### 4.4. Конвейер рецептов

* `recipe/AbstractRecipeResearcher<S extends IRecipe, L extends IRecipe>`: общий `resourceHandler`, `uniOreDictionary`, `itemStacksOnly` и обязательный `postProcess()`.
* `CraftingIntegration` стал на 53 строки больше: фильтры `recipesToIgnore` / `ignoreModIdRecipes`, удаление исходных рецептов из `ForgeRegistry<IRecipe>` по `getRegistryName()`, регистрация новых с уникальным `ResourceLocation`, `postProcessResearchers()` после пересборки, кэш компараторов `IdentityHashMap`, `RecipeComparator`.
* Новые ресёрчеры:
  * `MekanismRecipeResearcher` (207 стр.) — `ShapedMekanismRecipe`/`ShapelessMekanismRecipe`, конверсия `Ingredient` → `Object[]`, `postProcess()` (перестройка карт Mekanism);
  * `IC2CRecipeResearcher` (310 стр.) — IC2 Classic (`ic2.api.classic.*`), рефлексия приватных полей `input`, `isInvisible()`, `craftinghammer` из `ic2c_extras`.
* `itemStacksOnly` (из `registerNewCraftingIngredientsAsItemStacks`) — в новых рецептах ингредиенты регистрируются как ItemStack, а не как OreDict-список.

### 4.5. JEI вместо NEI

* `plugin/UniDictJEIPlugin` (`@JEIPlugin`): статический `hide(ItemStack)`, чёрный список `IIngredientBlacklist`, список исключений из `MetaItem`.
* `UniResourceContainer.removeBadEntriesFromJEI()` — логика «что скрывать»: учитывает `keepOneEntry`, `keepOneEntryDisableHideFromJEI`, kind/entry/resource/item-блэклисты.
* Хук в `ClientProxy`: `RecipeBookClient.rebuildTable()` после правок.

### 4.6. CraftTweaker-плагин

`@ZenClass("mods.unidict.api")`:
* `newShapedRecipeTemplate(String kind, int size, Object[][] inputs)`;
* `newShapelessRecipeTemplate(...)`;
* `removalByKind` → `Crafting` (удаление crafting-рецептов по kind/entry) и `Furnace`;
* `RecipeHelper.rawShapeToShape`, `getResources(String... kinds)`, clamp размера стека;
* в 3.0.10 регистрация шаблонов **перенесена в Post Init** (см. commit message).

### 4.7. CoreMod/ASM (только 1.12.2)

`UniDictCoreMod` (`IFMLLoadingPlugin`) + `UniDictCoreModTransformer`:
* добавляет поле `oreName` в `net.minecraftforge.oredict.OreIngredient`;
* переписывает `Util.getOreNameFromIngredient(OreIngredient)`, чтобы вытащить имя OreDict-записи из `Ingredient`.

Причина: в 1.12 рецепты хранят `Ingredient`, а не `String`/`List<ItemStack>`, и без хака имя entry теряется. **В 1.7.10 `OreIngredient` не существует** → весь пункт N/A.

### 4.8. Дампы, JSON-сортировка, правки OreDict

* `UniResourceHandler.createAdditionalFiles()` — создаёт `config/unidict/jsonFormatGuide.txt` с примером формата.
* `common/SpecificEntryItemStackComparator` — читает `config/unidict/specificEntrySorting.json`:
  ```json
  [ { "entryName": "oreCopper",
      "modIdPriorityList": ["minecraft", "thermalfoundation", "ic2", "mekanism"] } ]
  ```
  и сортирует entries по приоритету мода; при `keepOneEntry` попутно пополняет `keepOneEntryModBlackSet`.
* `UniResourceHandler.customEntries()` — реализация `userOreDictEntries` (`+`/`-`), выполняется **до** унификации.
* `UniResourceHandler` также ведёт `keepOneEntryBlackSet`, `entryJEIBlackSet`, `kindJEIBlackSet`, `addToKeepOneEntryModBlackSet`.

### 4.9. Новые интеграции (16)

| Интеграция | Файл, строк | Что правит (по коду 3.0.10) |
|---|---|---|
| Actually Additions | 97 | `ActuallyAdditionsAPI`: crusher, empowerer, lens |
| Advanced Rocketry | 53 | `libVulpes.recipe.RecipesMachine` |
| Advanced Solar Panels | 48 | `IMolecularTransformerRecipeManager`, `ic2.api.recipe.MachineRecipe` |
| Astral Sorcery | 69 | `grindstone`-рецепты |
| Base Metals | 60 | `CrusherRecipeRegistry` (`mmdlib`) |
| Blood Magic | 53 | `BloodMagicAPI`, `BloodMagicRecipeRegistrar`, `RecipeAlchemyTable` |
| Chickens | 34 | `ChickensRegistry` |
| Draconic Evolution | 43 | `OreDoublingRegistry` |
| Embers | 31 | `RecipeRegistry` |
| Kitsu's ForgeCraft | 70 | `AnvilCrafting`, `CastingCrafting`, `ForgeCrafting` |
| Gadgetry Core | 31 | `AlloyRecipe` |
| Gadgetry Machines | 31 | `GrindingRecipe` |
| IC2 Classic | 96 | `ClassicRecipes`, `IMachineRecipeList`, `ScrapBoxManager` |
| Industrial Foregoing | 44 | `LaserDrillEntry`, `OreFluidEntrySieve` |
| TechReborn | 88 | `RecipeHandler`, `FusionReactorRecipeHelper`, `Recipes` |
| Villager | **154** | торговля: ванильные `VillagerRegistry` + IE (`buyingItem`/`sellingItem`) + RailCraft (`GenericTrade.sale/offers`) |

Для сравнения: `RailCraftIntegration` вырос с 53 до 139 строк, `IC2Integration` — с 42 до 185, `MekanismIntegration` — со 178 до 253, `TEIntegration` — со 119 до 198, `IEIntegration` — со 126 до 171. То есть **старые интеграции тоже переписаны**, а не только добавлены новые.

### 4.10. API v3

`api/UniDictAPI` (98 стр. против наших 57):

* `getInstance()`, `getResourceHandler()`, `getResources()`, `getResources(String... kinds)`, `getResource(String)`, `getResourceHandler().getContainer(ItemStack)`, `getKind(...)`;
* статические `addItemStackToBlackList(ItemStack)`, `addModIdToCraftingIntegrationBlackList(String)`, `addCurrentModToCraftingIntegrationBlackList()`;
* `customUnifiedResources` доступны из API (в связке с `resourceBlackList`).

### 4.11. Прочее

* `UniDict.matchModVersions` в 3.0.10: клиент **обязан** иметь мод, сервер — нет (`side == CLIENT ? containsKey : !containsKey || version.equals`). У нас проверка жёстче.
* `UniOreDictionary.checkId(int, List)` — в 3.0.10 **исправлен off-by-one** (проверяет и `null`, и `< size`), у нас `oreDictId < list.size()` без `null`-проверки.
* Убраны багованные методы `UniOreDictionary.get(Collection<…>)`.
* `loadComplete` + `proxy.clean()` — освобождение ссылок после загрузки.
* `math`/`WordUtils.capitalizeFully` — косметика логов и имён конфиг-ключей.

---

## 5. Чего у нас нет — по приоритетам

| # | Возможность | Ценность | Трудозатраты | Переносимость |
|---|---|---|---|---|
| 1 | kinds → `int` (снятие лимита 64) | высокая | 2,5–4 д | полностью |
| 2 | конфиг v3 (все опции §4.2) | высокая | 2–3 д | полностью |
| 3 | `keepOneEntry*` блэклисты/whitelist | высокая | 0,5 д | полностью |
| 4 | дампы + JSON-сортировка | средне-высокая | 1,5–2 д | полностью |
| 5 | `userOreDictEntries` (`+`/`-`) | высокая | 0,5 д | полностью |
| 6 | конфиг на каждую интеграцию + `@Integration` для сторонних | высокая | 1–1,5 д | полностью |
| 7 | `recipesToRemove`/`recipeToIgnore`/`ignoreModIdRecipes` | средняя | 1–2 д | **частично** (нет имён рецептов) |
| 8 | `inputReplacement` (печь, Mekanism) | средняя | 1 д | полностью |
| 9 | `libraryMode` | средняя (для модов-зависимостей) | 0,2 д | полностью |
| 10 | Mekanism/IC2C ресёрчеры | средняя | 2–3 д | Mekanism — да, IC2C — переписать под 1.7.10 API |
| 11 | NEI-скрытие по новым правилам | средняя | 1–1,5 д | да (через NEI, не JEI) |
| 12 | ModConfig-модуль | средняя | 1,5–2 д | частично (другие имена полей) |
| 13 | CraftTweaker-API | средняя | 3–4 д | да: CraftTweaker 3.5.0-GTNH есть в сборке (§12.2) |
| 14 | 16 новых интеграций | средняя (зависит от сборки) | 0,5–2 д каждая | 6–8 реально, 8 — N/A |
| 15 | API v3 | средне-высокая | 1–1,5 д | да |
| 16 | `matchModVersions` как в 3.0.10 | низкая | 0,1 д | да |
| 17 | CoreMod/ASM | — | — | **N/A** |
| 18 | JEI-плагин | — | — | **N/A** (JEI нет в 1.7.10) |
| 19 | Villager-интеграция | низкая-средняя | 2–3 д | переписать под 1.7.10 API торговли |

---

## 6. Полный план переноса

Обозначения риска: **Н** — низкий, **С** — средний, **В** — высокий.
Оценки — в человеко-днях для одного разработчика, знакомого с кодовой базой.

### Фаза 0. Подготовка — 0,5–1 д, риск Н

1. Ветка `port/3.0.10`, тег-бэкап, зелёный CI (у нас уже есть пайплайн).
2. Зафиксировать «эталон поведения»: лог текущей сборки с 5–10 модами (какие entries унифицированы, сколько рецептов пересоздано).
3. Решение по §2.1 — **вариант B** (локальные классы).
4. Решить судьбу modid: `UniDict` (наш) vs `unidict` (1.12.2) — **не менять**, иначе поедут конфиги и зависимые моды.
5. Завести `docs/MIGRATION-2.x-to-3.x.md` (для пользователей: переименования ключей конфига).

**DoD:** ветка собирается, релиз-пайплайн зелёный, есть эталонный лог.

---

### Фаза 1. Каркас: модули, зависимости, утилиты — 1,5–2,5 д, риск Н/С

| Задача | Файлы |
|---|---|
| `ModuleHandler`: `nameModuleMap`, `getModule(String)`, `getManager()` | `module/ModuleHandler` |
| `AbstractModule`: `getModuleName()`, `getManager()`, лог со стадией | `module/AbstractModule` |
| `Dependencies`: выровнять API (`get`, `add`, `loadAll`, `clean`) | `common/Dependencies` |
| `Util`: `getModName`, `getField`/`setField`, `getCumulative`, `getList`, `getSet`, `stringListToItemStackList` | `common/Util` |
| Новый `RecipeAttributes` (`shape`, `actualShape`, `width`, `height`) + `RecipeHelper.rawShapeToShape → RecipeAttributes` по алгоритму 1.12.2 (нумерация с `'A'`, обрезка пустых рядов) | `helper/RecipeHelper`, новый `helper/RecipeAttributes` |
| Обобщённый `IRecipeResearcher<S, L>` + `AbstractRecipeResearcher` | `recipe/*` |

Особенность: 1.7.10-версия WanionLib **не** содержит `RecipeAttributes`, значит этот класс пишем сами (по 1.12.2-исходнику lib, ~60 строк).

**DoD:** код 3.0.10-образца (интеграции, ресёрчеры) компилируется против локального каркаса без смысловых правок; все текущие 18 интеграций работают, эталонный лог совпадает.

---

### Фаза 2. kinds: маска → `int` — 2,5–4 д, риск **В**

| Задача | Файлы |
|---|---|
| `Resource`: `TObjectIntMap`/`TIntObjectMap`, `++totalKindsRegistered`, `TIntList` вместо `long`, `filteredClone(TIntList)`, `kindNamesToKindList`, `getChildrenCollection`, `copies`, `updateEntries()` | `resource/Resource` |
| `UniResourceContainer`: `getMainEntry()/(int)/(ItemStack)`, `originalEntries`, `isSorted`, `sort()`, `getComparator()`, `getHashes()`, `updateEntries()` c `sort`-логикой | `resource/UniResourceContainer` |
| `ResourceHandler`: `getContainer(ItemStack)`, `getContainer(Resource, int)`, `getKind`, `getMainItemStack`, `getMainItemStacksChecked`, `setMainObjects` | `resource/ResourceHandler` |
| `UniResourceHandler`: регистрация kinds через `registerAndGet(String) → int`, `customUnifiedResources`, `resourceBlackList` | `resource/UniResourceHandler` |
| `Config`: убрать `ownerOfEvery<Kind>`, ввести `ownerOfEveryThing` + миграция старых ключей | `Config` |
| API: новые `int`-методы, старые `long` — `@Deprecated` | `api/UniDictAPI`, `api/helper/*` |

Миграция конфига: при чтении, если найдены старые секции `resources.ownerOfEveryOre` и т. п., конвертировать в `ownerOfEveryThing` (первое вхождение побеждает) и записать предупреждение в лог.

**DoD:**
* искусственный тест с 80 kind'ами проходит (у нас сейчас на 65-м бит «уезжает»);
* `kindsDump` печатает непротиворечивые id;
* все 18 интеграций + API-хелперы собираются и работают;
* старый конфиг читается без потери настроек.

---

### Фаза 3. Конфиг v3 — 1,5–2,5 д, риск Н

1. Перенести все ключи §4.2 с теми же именами/категориями/комментариями (кроме JEI-специфичных — их вводим как «спящие», см. Фазу 8).
2. `userOreDictEntries` (`+`/`-`) — реализация в `UniResourceHandler` до `gatherResources()`.
3. `itemStacksNamesToIgnore` → `itemStacksToIgnore : List<ItemStack>` + фильтрация в `UniResourceContainer`.
4. `inputReplacement` (печь, Mekanism).
5. `libraryMode` — ранний выход из `gatherResources`/унификации, но с живым API.
6. `modules.integration` / `modules.modConfig`.
7. Три дампа (`kindsDump`, `entriesDump`, `unifiedEntriesDump`) в `config/UniDict/dump/` — вместо `kindDebugMode` (ключ оставить как алиас).
8. `recipeToIgnoreList` / `recipeToRemoveList` / `treatRecipeToRemoveAsRegex` / `ignoreModIdRecipes` — см. Фазу 4 (в 1.7.10 другой механизм).
9. `ieIntegrationDuplicateRemoval`.

**DoD:** структура cfg-файла совпадает с 3.0.10 (кроме JEI/CT-ключей), все ключи документированы в комментариях, миграция старых значений работает.

---

### Фаза 4. Конвейер рецептов — 2,5–4 д, риск С/В

| Задача | Комментарий |
|---|---|
| Перевести `ForgeRecipeResearcher`, `VanillaRecipeResearcher`, `IC2RecipeResearcher` на `AbstractRecipeResearcher` | в 1.7.10 входы рецептов — `Object[]` (`String`/`List<ItemStack>`/`ItemStack`), `Ingredient` нет |
| Новый `MekanismRecipeResearcher` | `ShapedMekanismRecipe`/`ShapelessMekanismRecipe` есть и в 1.7.10; конверсия `Object[]`; `postProcess()` для внутренних карт |
| `IC2CRecipeResearcher` | только если в целевой сборке есть IC2 Classic для 1.7.10 (API `ic2.api.classic.*` в 1.7.10 другой — переписать) |
| `CraftingIntegration`: фильтры и удаление | **главный N/A:** в 1.7.10 у рецептов нет registry-name и нет `ForgeRegistries.RECIPES`. Удаление — `CraftingManager.getInstance().getRecipeList().removeAll(...)`. Имена для `recipeToIgnoreList`/`recipeToRemoveList` заменить на: (а) фильтр по выходному ItemStack, (б) фильтр по пакету класса рецепта (`recipe.getClass().getPackage().getName()`), что эмулирует `ignoreModIdRecipes` |
| `itemStacksOnly` | заменять `String`/`List` ингредиенты на конкретный `ItemStack` (в 1.7.10 это просто элемент `Object[]`) |
| `postProcessResearchers()` | вызывать после пересоздания |
| `FurnaceIntegration`: `furnaceInputs/OutputsToIgnore`, `inputReplacementFurnace` | в 1.7.10 печные рецепты — `FurnaceRecipes.smelting().getSmeltingList()`, удаление/замена прямая |
| Ключ рецепта | **не копировать** `sum += 31 * key` (аддитивный, коллизии). Использовать полиномиальный хеш `h = 31*h + key` с сортировкой ключей, как и делается, но с умножением/сложением, а не чистым суммированием |

**DoD:** на сборке с 5–10 модами число пересозданных рецептов стабильно между запусками; нет дублей «один вход — два выхода»; `recipesToRemove` удаляет; в логе видно, сколько рецептов пропущено из-за фильтров.

---

### Фаза 5. Модуль Integration + конфиг на интеграцию — 1–1,5 д, риск Н

1. `IntegrationModule`: enum 29 записей (у нас: 18 минус 6 «наших» плюс 15 новых минус Foundry-комментарий — итоговый список ниже), `modId`, `blackListedModId`, `enabledByDefault`.
2. `config/unidict/IntegrationModule.cfg`, ключ на интеграцию.
3. `@UniDict.Integration` + `registerIntegration(Class)` для сторонних модов.
4. Перенести `Foundry` в комментарий? **Нет** — у нас Foundry есть и работает, оставляем включённым.

Итоговый enum для 1.7.10 (объединение обеих версий): `CRAFTING`, `FURNACE`, `CHEST`, `VILLAGER`, `ABYSSAL_CRAFT`, `ACTUALLY_ADDITIONS`, `ADVANCED_ROCKETRY`, `ADVANCED_SOLAR_PANELS`, `APPLIED_ENERGISTICS_2`, `BASE_METALS`, `BLOOD_MAGIC`, `CHICKENS`, `DRACONIC_EVOLUTION`, `ELECTRICAL_AGE`, `ENDER_IO`, `FORESTRY`, `FOUNDRY`, `FSP`, `HYDRAULICRAFT`, `IMMERSIVE_ENGINEERING`, `INDUSTRIAL_CRAFT_2`, `INDUSTRIAL_CRAFT_2_CLASSIC`, `MAGNETICRAFT`, `MEKANISM`, `NUCLEAR_CRAFT`, `RAILCRAFT`, `TECH_REBORN`, `THERMAL_EXPANSION`.

**DoD:** любую интеграцию можно выключить конфигом без правки кода; сторонний мод регистрирует свою интеграцию и она выполняется на нужной стадии.

---

### Фаза 6. ModConfig-модуль — 1,5–2 д, риск С

| Задача | Детали |
|---|---|
| `AbstractModConfigThread` + `getPreferredMods()` из `ownerOfEveryThing` | 1:1 |
| `ModConfigModule` + `ModConfigModule.cfg` | 1:1 |
| `TConstructModConfig` | в 1.7.10 нет `RecipeUtil.orePreferences`; есть `tconstruct.util.config.PHConstruct` и `TConstructRegistry` — писать отдельный 1.7.10-вариант (у нас уже есть правка `PHConstruct` в `preInit` — перенести в модуль) |
| `NuclearCraftModConfig` | в 1.7.10 NuclearCraft имеет другие имена полей (`NCConfig`), проверить по исходникам конкретной версии; реализовать с graceful-проверкой наличия полей |

**DoD:** при отсутствии мода/поля — только warn в лог, без краша; при наличии — приоритет OreDict реально меняется.

---

### Фаза 7. Дампы, JSON-сортировка, `userOreDictEntries` — 1,5–2 д, риск Н

1. `SpecificEntryItemStackComparator` + `specificEntrySorting.json` + `jsonFormatGuide.txt`.
2. Дампы kinds/entries/unifiedEntries.
3. `keepOneEntryBlackSet`, `entryJEIBlackSet`, `kindJEIBlackSet`, `addToKeepOneEntryModBlackSet`.
4. `keepOneEntry*` блэклисты/whitelist + `keepOneEntryDisableHideFromJEI` (флаг работает, скрытие — Фаза 8).

**DoD:** JSON-файл сортирует entry так, как указано; при ошибке в JSON — лог и работа без сортировки; дампы создаются один раз и не пересоздаются, пока файл не удалён (как в 3.0.10).

---

### Фаза 8. Игровые плагины — 4–7 д, риск В

**8a. NEI (1–1,5 д, риск Н).** Перенести правила скрытия на NEI:
* `hideInJEI*` переименовать в `hideInNEI*` (и оставить старые ключи алиасами);
* `UniResourceContainer.removeBadEntriesFromNEI()` → `codechicken.nei.api.API.hideItem(ItemStack)` через существующий `helper/NEIHelper`;
* `keepOneEntryDisableHideFromJEI` → `keepOneEntryDisableHideFromNEI`.

**8b. JEI (N/A).** JEI для 1.7.10 не существует (начинается с 1.8.9). Плагин и `@JEIPlugin` не переносятся. Если целевая сборка использует JEI-порт/форк — делать отдельным опциональным модулем через рефлексию, не в основном коде.

**8c. CraftTweaker (3–4 д, риск С).** В 1.7.10 это CraftTweaker 3.5.0-GTNH = MineTweaker 3 (`minetweaker.api.*`, `@ZenClass`, `MineTweakerAPI.registerClass`) — **в целевой сборке присутствует**, детали замен в §12.2. Перенос:
* `mods.unidict.api.newShapedRecipeTemplate(...)`, `newShapelessRecipeTemplate(...)`;
* `removalByKind` (Crafting/Furnace) — удаление из `CraftingManager`/`FurnaceRecipes`;
* `getResources(kinds)`;
* WanionLib 1.7.10 содержит `MineTweakerHelper` — можно взять оттуда идеи/код (MPL-2.0).

Если MineTweaker3 в целевой сборке не используется — фазу **отложить** (это не блокер для остального).

**DoD:** скрипт на MineTweaker3 создаёт шаблонный рецепт и удаляет рецепты по kind; без MineTweaker3 мод грузится и не падает.

---

### Фаза 9. Новые интеграции — 0,5–2 д каждая, риск С

Статус 1.7.10 (по состоянию на эпоху 1.7.10; окончательно подтверждать по исходникам конкретной версии мода):

| Интеграция | Мод на 1.7.10 | API | Решение |
|---|---|---|---|
| Actually Additions | да | `de.ellpeck.actuallyadditions.api` — есть, набор рецептов другой | переносить (переписать) |
| Advanced Rocketry | да | `zmaster587.*` — отличается | переносить (переписать) |
| Advanced Solar Panels | да | интерфейс из 1.12 (`IMolecularTransformerRecipeManager`) в 1.7.10 иной | переносить только молекулярный трансформер, если API позволит |
| Astral Sorcery | **нет** (1.10.2+) | — | **N/A** |
| Base Metals | да | `mmdlib` есть и в 1.7.10 | переносить |
| Blood Magic | да | `WayofTime.bloodmagic.api` есть | переносить |
| Chickens | да | `ChickensRegistry` | переносить (проверить поля) |
| Draconic Evolution | да | `OreDoublingRegistry` | переносить |
| Embers | **нет** (1.11+) | — | **N/A** |
| Kitsu's ForgeCraft | **нет** | — | **N/A** |
| Gadgetry Core/Machines | **нет** (1.12) | — | **N/A** |
| IC2 Classic | да (Speiger) | `ic2.api.classic.*` другой | переносить только после Фазы 4, с переписыванием |
| Industrial Foregoing | **нет** (1.12; в 1.7.10 аналог — MFR) | — | **N/A**; бонусом можно сделать MFR-интеграцию |
| TechReborn | да | `techreborn.api` другой | переносить (переписать) |
| Villager | ваниль есть, API иной | в 1.7.10 торги — `EntityVillager`/`VillagerRegistry`, карьер нет | переписать или отложить |
| RailCraft | да (уже есть) | обновить до 139-строчной версии | обновить |
| IC2 | да (уже есть) | обновить (42 → 185 строк) | обновить |
| Mekanism | да (уже есть) | 178 → 253 | обновить |
| TE / IE / Forestry / EnderIO / AE2 / Magneticraft / AbyssalCraft | да (уже есть) | переписаны | обновить |

**DoD (на каждую):** интеграция включается/выключается своим ключом; без мода — no-op; рецепты/торги реально меняются; нет NPE при нестандартных NBT.

---

### Фаза 10. API v3 — 1–1,5 д, риск С

1. `getInstance`, `getResourceHandler`, `getResources(...)`, `getResource(String)`, `getKind`.
2. `addItemStackToBlackList`, `addModIdToCraftingIntegrationBlackList`, `addCurrentModToCraftingIntegrationBlackList`.
3. Обратная совместимость: старые `long`-методы и `api/helper/*` оставить `@Deprecated`, но рабочими (минимум одну мажорную версию).
4. Javadoc + пример мода-зависимости в `docs/`.

**DoD:** пример-мод компилируется против API v3 и работает в `libraryMode`.

---

### Фаза 11. Стабилизация, документация, релиз — 3–5 д, риск С

1. Регресс-матрица: чистая ваниль; 5 модов; 30 модов; сервер без клиента; клиент без сервера.
2. Профилирование: модульные треды, `CraftingIntegration` (самое дорогое место).
3. Обновить `README.md`, `docs/ANALYSIS-1.7.10.md`, `docs/RELEASES.md`, CHANGELOG.
4. `docs/MIGRATION-2.x-to-3.x.md`: переименования конфига, новые ключи, что стало N/A.
5. Релиз 3.0.10-1.7.10 (или 2.10), тег, заметки.

---

## 7. Сводка оценок

| Фаза | Дни | Риск | Блокирует |
|---|---|---|---|
| 0. Подготовка | 0,5–1 | Н | — |
| 1. Каркас | 1,5–2,5 | Н/С | 2, 4, 5, 6 |
| 2. kinds → int | 2,5–4 | **В** | 3, 7, 10 |
| 3. Конфиг v3 | 1,5–2,5 | Н | 4, 7, 8 |
| 4. Рецепты | 2,5–4 | С/В | 9 (частично) |
| 5. Модуль интеграций | 1–1,5 | Н | 9 |
| 6. ModConfig | 1,5–2 | С | — |
| 7. Дампы/JSON | 1,5–2 | Н | 8a |
| 8. NEI/MineTweaker | 4–7 | **В** | — |
| 9. Новые интеграции | 6–12 | С | 11 |
| 10. API v3 | 1–1,5 | С | 11 |
| 11. Стабилизация/релиз | 3–5 | С | — |
| **Итого** | **26–46** | | |

**MVP (Фазы 0–4 + 5 + 10 частично): 10–14 дней** — снимает лимит kinds, даёт конфиг v3, `keepOneEntry`-блэклисты, дампы, `userOreDictEntries`, фильтры рецептов, конфиг на интеграцию. Это то, что реально заметят пользователи.

**Полный объём (все фазы, все реально существующие интеграции): 26–46 дней.**

Порядок выполнения жёсткий: 0 → 1 → 2 → 3 → 4 → далее можно параллелить (5/6/7/8a/9/10).

---

## 8. Технические ловушки 1.7.10 и обходы

| 1.12.2 | 1.7.10 | Как обходить |
|---|---|---|
| `ItemStack.getCount()/setCount()` | `stackSize` | прямой доступ к полю |
| `ItemStack.EMPTY`, `isEmpty()` | `null` | проверки на `null`; в новых рецептах `null` недопустим |
| `Ingredient`, `OreIngredient`, `IRecipe.getIngredients()` | `Object[]` (`String`, `List<ItemStack>`, `ItemStack`), `getInput()`, `ShapedRecipes.recipeItems` | вся логика рецептов через `Object[]`; вместо `OreIngredient` — `String` |
| CoreMod: `OreIngredient.oreName` + `Util.getOreNameFromIngredient` | нет класса | **N/A**, имя entry и так есть в `Object[]` |
| `ForgeRegistries.RECIPES`, `ResourceLocation` у рецепта, `RegistryManager` | `CraftingManager.getInstance().getRecipeList()` (`ArrayList`) без имён | фильтры по выходу/классу; удаление `removeAll`; имена — только для рецептов, созданных нами |
| `IIngredientBlacklist` (JEI) | `codechicken.nei.api.API.hideItem` | NEI-хелпер |
| `@ZenClass` (CraftTweaker) | `@ZenClass` (MineTweaker3), `IItemStack`, `minetweaker.MineTweakerAPI` | отдельная реализация, Фаза 8c |
| `VillagerRegistry.VillagerCareer`/`tradeList` | торги в `EntityVillager`/`VillagerRegistry` без карьер | рефлексия по `EntityVillager`-полям или отказ |
| `ForgeRegistries.VILLAGER_PROFESSIONS` | `VillagerRegistry` (числовые id) | id-маппинг |
| `MathHelper.clamp` | `MathHelper.clamp_int` | точечная замена |
| `RecipeUtil` (TCon 1.12) | `PHConstruct`, `TConstructRegistry` | свой вариант модуля |
| `net.minecraftforge.fml.*` | `cpw.mods.fml.*` | механические правки импортов |
| `ItemStack` в `MetaItem` | `MetaItem` свой, у нас совместим | не менять формат (иначе поедут конфиги) |
| `WordUtils.capitalizeFully` | commons-lang3 есть в 1.7.10 | ок |
| `Thread`/`ExecutorService` | то же | ок |

---

## 9. Чего в 3.0.10 не надо переносить

1. **Контракт компараторов.** `SpecificKindItemStackComparator.compare` и `SpecificEntryItemStackComparator.compare` возвращают `0` для «не меньше» вместо `1`. Это нарушает контракт `Comparator` (антисимметрия/транзитивность) и на TimSort может давать `IllegalArgumentException: Comparison method violates its general contract`. Переносить логику, но **исправить**: возвращать `-1/1`.
2. **Аддитивный ключ рецепта**: `recipeKey += 31 * key` — коммутативен, разные наборы дают одинаковые ключи. Заменить на `h = 31*h + key`.
3. **`furnaceInputsToIgnore`/`furnaceOutputsToIgnore` по умолчанию `{""}`** — пустая строка в списке; фильтровать пустые значения.
4. **`MOD_INTEGRATIONS` как `static` список** без синхронизации: `registerIntegration` после старта модуля не подхватится. Оставить, но задокументировать «регистрировать в preInit».
5. **`keepOneEntryDisableHideFromJEI`** — в коде есть, в комментарии смысл обратный; переписать комментарий.
6. `inputReplacementIC2` — закомментирован в 3.0.10. У нас IC2-интеграция есть; решать отдельно, не тащить «мертвый» код.

---

## 10. N/A-пункты (и почему)

| Пункт 3.0.10 | Почему N/A в 1.7.10 | Альтернатива |
|---|---|---|
| `core/UniDictCoreMod`, `UniDictCoreModTransformer` | нет `OreIngredient`, нет `Ingredient` | ничего не нужно: входы рецептов уже `String`/`List` |
| `Util.getOreNameFromIngredient` | нет `Ingredient` | есть прямой доступ к `String` |
| `plugin/UniDictJEIPlugin` | JEI нет в 1.7.10 | NEI-аналог (Фаза 8a) |
| `ClientProxy` + `RecipeBookClient.rebuildTable()` | книги рецептов нет | не требуется |
| `CraftTweaker`-плагин как есть | пакеты/методы 1.12 (`crafttweaker.*`, `@ZenRegister`) | MineTweaker3-вариант (Фаза 8c): CraftTweaker 3.5.0-GTNH есть в целевой сборке, см. §12.2 |
| `recipesToIgnore`/`recipeToRemoveList` по именам | у рецептов 1.7.10 нет имён | фильтры по ItemStack/классу; имена — для наших рецептов |
| `ignoreModIdRecipes` как «автор рецепта» | нет такой метаинформации | фильтр по пакету класса рецепта |
| `ForgeRegistry<IRecipe>.remove` | нет реестра рецептов | `CraftingManager.getRecipeList().removeAll` |
| `VillagerIntegration` 1:1 | другой API торговли | переписать/отложить |
| `FoundryIntegration` из enum 3.0.10 | у нас есть и работает | не переносить как «новое», оставить своё |
| 8 интеграций из §4.9 (Astral Sorcery, Embers, ForgeCraft, Gadgetry×2, Industrial Foregoing, IC2C-как-есть, Advanced Solar Panels-как-есть) | модов нет на 1.7.10 или API полностью другой | N/A / переписать при наличии мода в сборке |

---

## 11. Риски и меры

| Риск | Вероятность | Влияние | Мера |
|---|---|---|---|
| kinds→int ломает сторонние моды на API 0.9 | высокая | среднее | API v2 с `@Deprecated`-мостами, мажорная версия, миграционная инструкция |
| Конфиг-миграция теряет настройки | средняя | высокое | чтение старых ключей + запись в лог + бэкап cfg при первом запуске |
| Рецепты удаляются «не те» (нет имён) | средняя | высокое | сухой прогон с логом «что удалено/что пересоздано», фильтры по ItemStack |
| NEI/MineTweaker3 отсутствуют в сборке | высокая | низкое | опциональные модули через `Loader.isModLoaded`, без жёстких зависимостей |
| ModConfig-рефлексия падает на другой версии мода | средняя | среднее | `try/catch` на каждое поле, warn, без крашей |
| Дубли классов при наличии WanionLib в сборке | низкая (вариант B) | высокое | не шипить `wanion.lib.*`, только `wanion.unidict.*` |
| Потоки модулей и порядок загрузки | средняя | высокое | повторить стадийность 1.12.2 (`INIT`/`POST_INIT`/`LOAD_COMPLETE`), тесты с slow mods |
| Потеря 1.7.10-only функциональности при рефакторинге | средняя | высокое | регресс-чеклист из §3.3 (Chest, Foundry, EA, FSP, Hydraulicraft, NuclearCraft, NEI) |

---

## 12. Уточнение под целевую сборку: WanionLib 1.11.0-GTNH + CraftTweaker 3.5.0-GTNH

В сборке пользователя стоят:

* **WanionLib 1.11.0-GTNH** (`GTNewHorizons/WanionLib`, тег `1.11.0`, `modId = wanionlib`, MC 1.7.10 / Forge 10.13.4.1614) — 23 класса, набор тот же, что в ветке `1.7.10` апстрима, плюс `wanion.lib.common.MineTweakerHelper`;
* **CraftTweaker 3.5.0-GTNH** (`GTNewHorizons/CraftTweaker`, тег `3.5.0`, `modId = MineTweaker3`, пакет `minetweaker`) — это MineTweaker 3 с ZenScript-аннотациями (`@ZenClass`, `@ZenMethod`), `MineTweakerAPI.apply(IUndoableAction)`, `MineTweakerAPI.registerClass(Class)`, `minetweaker.mc1710.item.MCItemStack`, `minetweaker.mc1710.oredict.MCOreDictEntry`, `minetweaker/api/item/*`, `minetweaker/api/recipes/*`.

Это меняет два вывода из §2.1 и §8:

### 12.1. WanionLib: вариант A стал предпочтительным

| Что даёт 1.11.0 | Что это заменяет у нас |
|---|---|
| `wanion.lib.common.Dependencies` | `common/Dependencies`, `common/Instantiator` |
| `wanion.lib.module.{ModuleHandler,AbstractModule,AbstractModuleThread,LoadStage,SpecifiedLoadStage}` | весь пакет `module/*` + `LoadStage` |
| `wanion.lib.common.MetaItem` | `MetaItem` (наш — надмножество: те же `get`/`toItemStack` + `getCumulative` и пр.) |
| `wanion.lib.common.Util` | часть `common/Util` |
| `wanion.lib.recipe.RecipeHelper` | `helper/RecipeHelper` (наша версия — надмножество с UniDict-спецификой) |
| `wanion.lib.common.MineTweakerHelper` | — (новое: конверсия `IIngredient` → `String`/`ItemStack`/`List<ItemStack>`) |

Проверено сравнением исходников: наш `MetaItem` — это `wanion.lib.common.MetaItem` с добавленными методами, формат упаковки **совпадает**; наш `helper/RecipeHelper` — lib-версия с добавленной UniDict-логикой. То есть переход не ломает `MetaItem`-ключи (важно: на них завязаны `OreDictionary`-карты).

Чего в 1.11.0 **нет** и придётся оставить своим: `RecipeAttributes` (`RecipeHelper.rawShapeToShape` в 1.7.10 возвращает `Object[]`) и `IRecipeResearcher` (обобщённый интерфейс). Оба пишутся локально (~60 и ~40 строк).

Рекомендация: `required-after:wanionlib@[1.11.0,);after:*`, локальные классы-дубли удалить, `RecipeAttributes`/`IRecipeResearcher` оставить в `wanion.unidict.*`.

### 12.2. CraftTweaker-плагин: теперь переносим

Замены «1.12 → 1.7.10 (GTNH)»:

| 1.12.2 | 1.7.10 + CraftTweaker 3.5.0-GTNH |
|---|---|
| `@ZenRegister @ZenClass("mods.unidict.api")` | `MineTweakerAPI.registerClass(UniDictCraftTweakerPlugin.class)` в `preInit` (аннотации `@ZenRegister` в 3.5.0 нет) |
| `CraftTweakerAPI.apply(IAction)` | `MineTweakerAPI.apply(IUndoableAction)` |
| `MCItemStack` / `MCOreDictEntry` (`crafttweaker.mc1120.*`) | `minetweaker.mc1710.item.MCItemStack` / `minetweaker.mc1710.oredict.MCOreDictEntry`, либо `WanionLib.MineTweakerHelper.toObject/toStack` |
| `new ShapedOreRecipe(ResourceLocation, ItemStack, Object[])` | `new ShapedOreRecipe(ItemStack, Object[])` (без имени) |
| `ForgeRegistries.RECIPES.register(recipe.setRegistryName(...))` | `CraftingManager.getInstance().getRecipeList().add(recipe)` (в начало списка) |
| `itemStack.setCount(n)`, `MathHelper.clamp` | `stackSize = n`, `MathHelper.clamp_int` |
| `Resource.getKindFromName(...)` | наш `Resource.getKindOfName(...)` (после Фазы 2 — `getKindFromName`, `int`) |

Итого: плагин переносится почти 1:1 по логике (шаблоны `newShapedRecipeTemplate`/`newShapelessRecipeTemplate`, `removalByKind` Crafting/Furnace), меняются только имена пакетов/методов и способ регистрации рецепта. Оценка: **3–4 дня** вместо «отложить».

Отдельно: `removalByKind.Furnace` в 1.7.10 — работа с `FurnaceRecipes.smelting().getSmeltingList()`; `removalByKind.Crafting` — обход `CraftingManager.getRecipeList()` и сравнение по ItemStack/классу (имён рецептов нет).

### 12.3. Что остаётся N/A даже с этими библиотеками

* **JEI-плагин** — JEI для 1.7.10 нет; скрытие делаем через NEI (`codechicken.nei.api.API.hideItem`).
* **CoreMod/ASM** (`OreIngredient.oreName`) — нет `OreIngredient`/`Ingredient`.
* **Удаление/игнор рецептов по имени** и `ignoreModIdRecipes` «по автору» — у рецептов 1.7.10 нет ни имён, ни владельца.
* **`VillagerRegistry`-карьеры** — другой API торговли.

---

## Приложение A. Инвентаризация файлов

### A.1. Корень, `api`, `common`

| 1.7.10 | стр. | 1.12.2 | стр. | Статус |
|---|---|---|---|---|
| `Config` | 159 | `Config` | 180 | переписан (v3) |
| `LoadStage` | 35 | — | — | в lib |
| `MetaItem` | 128 | — | — | в lib |
| `UniDict` | 134 | `UniDict` | 121 | прокси вынесен, API/зависимости |
| `UniOreDictionary` | 156 | `UniOreDictionary` | 150 | фикс `checkId`, удалён баг `get(Collection)` |
| `api/UniDictAPI` | 57 | `api/UniDictAPI` | 98 | расширен |
| `api/helper/{Forestry,Foundry,Furnace,IE,TCon}` | 63/44/58/32/36 | — | — | удалены в 1.12.2 |
| `common/Dependencies` | 81 | — | — | в lib |
| `common/FixedSizeList` | 106 | — | — | в lib |
| `common/Instantiator` | 14 | — | — | в lib |
| `common/Reference` | 21 | `common/Reference` | 24 | +`DEPENDENCIES`, +прокси |
| `common/SpecificKindItemStackComparator` | 63 | `common/SpecificKindItemStackComparator` | 114 | переписан |
| `common/Util` | 66 | `common/Util` | 118 | расширен |
| — | — | `common/SpecificEntryItemStackComparator` | 111 | **новый** |
| — | — | `core/UniDictCoreMod` | 36 | **новый**, N/A |
| — | — | `core/UniDictCoreModTransformer` | 80 | **новый**, N/A |
| — | — | `proxy/CommonProxy` | 153 | **новый** |
| — | — | `proxy/ClientProxy` | 29 | **новый**, N/A-часть |

### A.2. `integration`

| 1.7.10 | стр. | 1.12.2 | стр. | Статус |
|---|---|---|---|---|
| `AE2Integration` | 61 | `AE2Integration` | 110 | переписан |
| `AbstractIntegrationThread` | 22 | `AbstractIntegrationThread` | 31 | на lib |
| `AbyssalCraftIntegration` | 36 | `AbyssalCraftIntegration` | 39 | почти без изменений |
| `ChestIntegration` | 53 | — | — | только у нас |
| `CraftingIntegration` | 127 | `CraftingIntegration` | 180 | переписан |
| `ElectricalAgeIntegration` | 42 | — | — | только у нас |
| `EnderIOIntegration` | 89 | `EnderIOIntegration` | 80 | правки |
| `FSPIntegration` | 52 | — | — | только у нас |
| `ForestryIntegration` | 105 | `ForestryIntegration` | 122 | правки (`RecipeAttributes`) |
| `FoundryIntegration` | 97 | — | — | только у нас |
| `FurnaceIntegration` | 72 | `FurnaceIntegration` | 95 | +ignore-листы |
| `HydraulicraftIntegration` | 80 | — | — | только у нас |
| `IC2Integration` | 42 | `IC2Integration` | 185 | сильно переписан |
| `IEIntegration` | 126 | `IEIntegration` | 171 | переписан |
| `IntegrationModule` | 61 | `IntegrationModule` | 112 | конфиг на интеграцию |
| `MagneticraftIntegration` | 65 | `MagneticraftIntegration` | 84 | правки |
| `MekanismIntegration` | 178 | `MekanismIntegration` | 253 | переписан |
| `NuclearCraftIntegration` | 47 | — | — | только у нас (в 1.12 — modconfig) |
| `RailcraftIntegration` | 53 | `RailCraftIntegration` | 139 | переписан |
| `TEIntegration` | 119 | `TEIntegration` | 198 | переписан |
| — | — | `ActuallyAdditionsIntegration` | 97 | **новый** |
| — | — | `AdvancedRocketryIntegration` | 53 | **новый** |
| — | — | `AdvancedSolarPanelsIntegration` | 48 | **новый** |
| — | — | `AstralSorceryIntegration` | 69 | **новый**, N/A |
| — | — | `BaseMetalsIntegration` | 60 | **новый** |
| — | — | `BloodMagicIntegration` | 53 | **новый** |
| — | — | `ChickensIntegration` | 34 | **новый** |
| — | — | `DraconicEvolutionIntegration` | 43 | **новый** |
| — | — | `EmbersIntegration` | 31 | **новый**, N/A |
| — | — | `ForgeCraftIntegration` | 70 | **новый**, N/A |
| — | — | `GadgetryCoreIntegration` | 31 | **новый**, N/A |
| — | — | `GadgetryMachinesIntegration` | 31 | **новый**, N/A |
| — | — | `IC2CIntegration` | 96 | **новый**, только при IC2C |
| — | — | `IndustrialForegoingIntegration` | 44 | **новый**, N/A |
| — | — | `TechRebornIntegration` | 88 | **новый** |
| — | — | `VillagerIntegration` | 154 | **новый**, переписать |

### A.3. `recipe`, `resource`, `module`, `plugin`, `modconfig`, `helper`

| 1.7.10 | стр. | 1.12.2 | стр. |
|---|---|---|---|
| `recipe/IRecipeResearcher` | 42 | — (в lib, обобщённый) | — |
| `recipe/ForgeRecipeResearcher` | 138 | `recipe/ForgeRecipeResearcher` | 216 |
| `recipe/IC2RecipeResearcher` | 214 | `recipe/IC2RecipeResearcher` | 227 |
| `recipe/VanillaRecipeResearcher` | 124 | `recipe/VanillaRecipeResearcher` | 233 |
| — | — | `recipe/AbstractRecipeResearcher` | 23 |
| — | — | `recipe/MekanismRecipeResearcher` | 207 |
| — | — | `recipe/IC2CRecipeResearcher` | 310 |
| `resource/Resource` | 210 | `resource/Resource` | 235 |
| `resource/ResourceHandler` | 144 | `resource/ResourceHandler` | 186 |
| `resource/UniAttributes` | 22 | `resource/UniAttributes` | 23 |
| `resource/UniResourceContainer` | 135 | `resource/UniResourceContainer` | 174 |
| `resource/UniResourceHandler` | 177 | `resource/UniResourceHandler` | 421 |
| `module/AbstractModule` | 98 | — | — |
| `module/AbstractModuleThread` | 20 | — | — |
| `module/ModuleHandler` | 48 | — | — |
| `module/SpecifiedLoadStage` | 22 | — | — |
| — | — | `modconfig/AbstractModConfigThread` | 37 |
| — | — | `modconfig/ModConfigModule` | 60 |
| — | — | `modconfig/NuclearCraftModConfig` | 30 |
| — | — | `modconfig/TConstructModConfig` | 42 |
| — | — | `plugin/UniDictJEIPlugin` | 49 |
| — | — | `plugin/crafttweaker/UniDictCraftTweakerPlugin` | 236 |
| — | — | `plugin/crafttweaker/removalByKind/RemovalByKind` | 110 |
| — | — | `plugin/crafttweaker/removalByKind/Crafting` | 72 |
| — | — | `plugin/crafttweaker/removalByKind/Furnace` | 56 |
| `helper/NEIHelper` | 20 | — | — |
| `helper/RecipeHelper` | 86 | — (в lib) | — |
| `helper/ResourceHelper` | 44 | — | — |

---

## Приложение B. Источники

* `WanionCane/UniDict`, ветка `1.12.2`, HEAD `1ef78ec` («1.12.2-3.0.10: moved our CraftTweaker Integration to happen at Post Init…», 2021-11-22), `version = "1.12.2-3.0.10"`.
* `WanionCane/UniDict`, ветка `1.7.10`, HEAD `c2fbef6` (наша база).
* `WanionCane/WanionLib`, ветки `1.7.10` (`1.7.10-1.8`, 23 файла) и `1.12.2` (в т. ч. `RecipeAttributes`, `IRecipeResearcher`, `CraftTweakerHelper`).
* Лицензия обеих кодовых баз — MPL-2.0; при переносе кода сохранять заголовки и указывать источник.

## 13. Проверка модов из п.15: что реально существует на 1.7.10

Проверено по ветками/тегам и `build.gradle` репозиториев (ForgeGradle 1.2 = 1.7.10, ForgeGradle 2.x = 1.8+).

| Интеграция 3.0.10 | Источник | Вывод для 1.7.10 |
|---|---|---|
| Actually Additions | `Ellpeck/ActuallyAdditions`, ветка `1.7.10` | **есть** — переносить |
| Advanced Rocketry | `Advanced-Rocketry/AdvancedRocketry`, ветка `MC1.7` (ForgeGradle 1.2) | **есть** — переносить |
| Advanced Solar Panels | `MrFuzzihead/AdvancedSolarPanels-Legacy` (IC2-аддон для 1.7.10) | мод **есть**, но API 1.12 (`IMolecularTransformerRecipeManager`) в 1.7.10 отсутствует → переписать или пропустить |
| Astral Sorcery | `HellFirePvP/AstralSorcery`, ветки с `1.10.2` | **нет** → N/A |
| Base Metals | `MinecraftModDevelopment/BaseMetals`, тег `v1.7.4` собирается ForgeGradle 2.1 (1.8.9) | **нет** (1.8+) → N/A |
| Blood Magic | `WayofTime/BloodMagic`, ветка `1.7.10` | **есть** — переносить |
| Chickens | `CreeperHost/Chickens` — только 1.19+; 1.7.10-версия была на CurseForge без публичных исходников | под вопросом: только рефлексия по jar, риск высокий → отложить |
| Draconic Evolution | `Draconic-Inc/Draconic-Evolution`, ветка `1.7.10` | **есть** — переносить |
| Embers | `MysticMods/Embers`, ветки с 1.14 / release 1.12.2 | **нет** → N/A |
| Kitsu's ForgeCraft | публичного репозитория нет, мод 1.12+ | **нет** → N/A |
| Gadgetry Core/Machines | репозиторий недоступен, мод 1.10+ | **нет** → N/A |
| IC2 Classic | `TinyModularThings/IC2Classic`, ветка `1.7.10` | **есть** — но API `ic2.api.classic.*` другой, переписывать |
| Industrial Foregoing | `InnovativeOnlineIndustries/Industrial-Foregoing`, ветки с `1.11.2` | **нет** (в 1.7.10 аналог — MFR) → N/A |
| TechReborn | `TechReborn/TechReborn`, ветка `1.7.10` | **есть** — переносить |
| Villager | ваниль 1.7.10, API торговли другой | переписать/отложить |
| RailCraft / IC2 / Mekanism / TE / IE / Forestry / EnderIO / AE2 / Magneticraft / AbyssalCraft | уже интегрированы у нас | обновить до версий из 3.0.10 |

**Итого по п.15:** из 16 «новых» интеграций 3.0.10 на 1.7.10 реально переносимы **6–7** (Actually Additions, Advanced Rocketry, Blood Magic, Draconic Evolution, TechReborn, IC2 Classic, возможно ASP), остальные — N/A или под вопросом.

## Статус портирования 17 из 20 (обновление 2026-12-06, версия 2.9.30)

| Пункт | Статус | Комментарий |
|---:|---|---|
| 1 | готово | kinds → `int`, лимит 64 снят |
| 2 | готово | конфиг 3.0.10: general/resources/dump/integrations/modules |
| 3 | готово | `keepOneEntry` + блэклисты, NEI-скрытие |
| 4 | готово | дампы `config/UniDict/dump/*.txt` |
| 5 | готово | `specificEntrySorting.json` |
| 6 | готово | `userOreDictEntries` |
| 7 | готово | `IntegrationModule.cfg`, `@UniDict.Integration`, `registerIntegration` |
| 8 | готово | `ModConfigModule` (NuclearCraft, TConstruct) |
| 9 | готово | `recipeToRemoveList`/`recipeToIgnoreList`/regex/`ignoreModIdRecipes` (по выходу и пакету класса) |
| 10 | готово | `registerNewCraftingIngredientsAsItemStacks` (`itemStacksOnly`) |
| 11 | готово | `MekanismRecipeResearcher` для `ShapedMekanismRecipe`/`ShapelessMekanismRecipe` |
| 12 | условно | IC2 Classic: интеграция включается через IC2 API; отдельный ресёрчер не нужен, пока IC2C держит `ic2.core.AdvRecipe` |
| 13 | готово | автоскрытие дублей в NEI |
| 14 | частично | плагин MineTweaker3: `mods.unidict.removeRecipesByKind/removeFurnaceRecipesByKind`. Шаблоны рецептов по kind не переносятся: в 1.7.10 нет реестра рецептов с именами |
| 15 | заблокировано | нужны jar-ы Actually Additions, Advanced Rocketry, Blood Magic, Draconic Evolution, TechReborn (1.7.10) |
| 16 | готово | `getKind`, `getResource`, `getResources`, `getResourceHandler`, `getOreEntries`, `getOreMainEntry`, `addItemStackToBlackList`, `addModIdToCraftingIntegrationBlackList`, `addCurrentModToCraftingIntegrationBlackList` |
| 17 | готово | `matchModVersions`, `UniOreDictionary` |

Совместимость с серверными проектами Max-Haswell — см. `docs/COMPATIBILITY.md`.
