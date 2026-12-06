# Совместимость UniDict 1.7.10

Документ описывает, что нужно (и что не нужно) делать для совместной работы UniDict
с модами и серверными сборками Max-Haswell. Проверялось по исходникам репозиториев
на 2026-12-06.

## Сводная таблица

| Проект | Нужна правка кода UniDict | Почему |
|---|---|---|
| EventHelper 1.7.10 (`Max-Haswell/EventHelper`) | **Нет** | Библиотека про приваты и права (`cantBreak`, `cantPlace`, `cantInteract`, `cantAttack`, fake players, WorldGuard/GriefPreventionPlus). UniDict не трогает блоки, сущности и права — пересечений нет. Сетевые ожидания совпадают: мод обязателен на клиенте и необязателен на сервере (у нас `matchModVersions`). |
| HaswellCore (`Max-Haswell/HaswellCore`) | **Нет** | Гибридный сервер (Forge + Bukkit) грузит моды штатным FML: `OreDictionary`, `CraftingManager`, `Loader` стандартные. UniDict подменяет только содержимое OreDict и список рецептов, никаких NMS/ASM-хуков у нас нет. |
| IC2 (`Max-Haswell/Industrial-Craft-2`) | **Да, частично — уже сделано** | Форк переносит API 1.12.2: в рабочей ветке `ic2/api` пока содержит только `Direction.java`, а рецепты переезжают из `ic2.core.AdvRecipe` в `ic2.core.recipe.AdvRecipe`. UniDict 2.9.27 подключает IC2-ресёрчер только при наличии `ic2.core.AdvRecipe` и пишет предупреждение при 1.12.2-раскладке; `IC2Integration` ловит `NoSuchMethodError`/`NoSuchFieldError`/`NoClassDefFoundError` и не роняет загрузку. |
| Immersive Engineering (`Max-Haswell/Immersive-Engineering`) | **Нет** | Форк сохраняет пакет `blusunrize.immersiveengineering.api.crafting` и все классы, которые использует UniDict: `ArcFurnaceRecipe`, `BlastFurnaceRecipe`, `CrusherRecipe`, `MetalPressRecipe`, `blusunrize.immersiveengineering.api.ComparableItemStack`. |

## Что проверить на живом сервере HaswellCore

1. Загрузка без клиентского UniDict: сервер должен стартовать, в логе — сообщение
   `matchModVersions` о необязательности мода на клиенте.
2. Рецепты плагинов Bukkit: интеграции работают на `postInit`/`loadComplete`, плагины
   регистрируют крафты позже, поэтому их рецепты не пересобираются и не удаляются.
   Проверить, что `recipeToRemoveList` не задел плагинные крафты.
3. `keepOneEntry`: после `OreDictionary.rebakeMap()` плагины, кэширующие `getOres`,
   должны видеть актуальные списки. Если плагин кэширует до `loadComplete`, ему нужен
   собственный сброс кэша — это ограничение плагина, а не UniDict.
4. Timings и fake players ядра не конфликтуют с UniDict: у нас нет ни своих событий,
   ни тиков.

## Что проверить на форке IC2

1. В логе при старте не должно быть `Couldn't load the Mekanism...`/IC2-предупреждений,
   если форк ещё держит `ic2.core.AdvRecipe` (совместимость с 2.2.x).
2. Если появилось сообщение `IC2 uses the 1.12.2 package layout` — продвинутые
   верстаки IC2 (`AdvRecipe`/`AdvShapelessRecipe`) не унифицируются, машины (`macerator`,
   `compressor` и т.д.) продолжают работать, если форк сохранил `Recipes.*.getRecipes()`.
3. Когда форк закончит перенос на `ic2.core.recipe.*` и `getRecipeMap()` — нужен
   отдельный ресёрчер под 1.12.2-API; это отдельная задача, отслеживается в
   `docs/PORT-1.12.2-3.0.10.md` (пункт 12).

## Интеграции №15 из 3.0.10 без dev-jar (рефлексия)

В `libs/` нет jar-ов этих модов, поэтому интеграции работают через рефлексию
(`ReflectionUnifier`): находят статический реестр рецептов по имени класса и поля,
заменяют `ItemStack` на «главный» предмет ресурса. Если мод поменял API — интеграция
молча пропускает шаг (в debug-логе пишется, какого поля не нашлось), падений нет.

| Мод | ModID | Что унифицируется |
|---|---|---|
| Actually Additions | `ActuallyAdditions` | `ActuallyAdditionsAPI`: `crusherRecipes`, `ballOfFurReturnItems`, `treasureChestLoot`, `reconstructorLensNoneRecipes`, `coffeeMachineIngredients` |
| TechReborn | `TechReborn` | `RecipeHandler.recipeList` (все машинные рецепты, поля `inputs`/`outputs`) |
| Blood Magic | `AWWayofTime` | `AltarRecipeRegistry.altarRecipes`/`orbMap`, `AlchemyRecipeRegistry.recipes`, `BindingRegistry.bindingRecipes` |

Не поддерживаются осознанно (проверено по исходникам 1.7.10-веток):

- **Draconic Evolution** — в ветке `1.7.10` нет отдельного класса/реестра fusion-рецептов
  (`grep -i fusion` по дереву даёт только `ShapedOreEnergyRecipe`), рецепты заданы иначе;
- **Advanced Rocketry** — машинные рецепты регистрируются через `RecipesMachine` из
  библиотеки, которой нет в репозитории мода (в ветке `MC1.7` есть только `util/RecipeHandler`).

Включаются/выключаются в `config/UniDict/UniDict.cfg`, категория `reflectionIntegrations`
(`actuallyAdditions`, `techReborn`, `bloodMagic`) и в `config/UniDict/IntegrationModule.cfg`.

## Слежение за форком IC2

Состояние на 2026-12-06 (ветка `arena/dd5a6d9a-industrial-craft-2`):

- `src/main/java/ic2/api` содержит только `Direction.java`;
- в `src/main/java/ic2/core` каталога `recipe` ещё нет;
- зато появился `ic2/core/BasicMachineRecipeManager.java` — он реализует
  `IMachineRecipeManagerExt` и по-прежнему отдаёт
  `Map<IRecipeInput, RecipeOutput> getRecipes()`, то есть машинные рецепты совместимы
  со старым API, и `IC2Integration` продолжает работать без изменений.

Пока это так, `IC2Integration` работает через старый API (`Recipes.*.getRecipes()`),
а `IC2CraftingResearcher` подключается только при наличии `ic2.core.AdvRecipe`.
Как только в форке появятся `ic2.core.recipe.AdvRecipe` и `Recipes.getRecipeMap()`,
UniDict запишет в лог `IC2 uses the 1.12.2 package layout` — это сигнал, что нужен
ресёрчер под 1.12.2-API (пункт 12 в `docs/PORT-1.12.2-3.0.10.md`).

## Проверка выполнения задания форком IC2 (2026-12-06, релиз форка v2.2.880)

Задание из `docs/IC2-FORK-TASK.md` разобрано агентом форка; что проверено по
репозиторию `Max-Haswell/Industrial-Craft-2` (ветка `arena/dd5a6d9a-industrial-craft-2`,
HEAD `fcd955c`):

| Требование | Статус | Чем подтверждается |
|---|---|---|
| Маркер раскладки API | **есть** | `ic2/api/info/Info.java` и `ic2/api/recipe/RecipeApiVersion.java` объявляют `public static final String API_FLAVOUR = "legacy"` |
| Старые менеджеры машин | **есть** | `ic2/core/BasicMachineRecipeManager implements IMachineRecipeManagerExt`, метод `Map<IRecipeInput, RecipeOutput> getRecipes()` сохранён |
| `getRecipeMap()` с 1.12.2-типами | **не вводится** (и не нужен) | комментарий в `RecipeApiVersion` |
| Классы `Recipes`, `IRecipeInput`, `RecipeOutput`, `AdvRecipe`, `AdvShapelessRecipe` | **есть в релизных jar** | jar'ы собираются оверлеем поверх `lib/industrialcraft-2-2.2.828-experimental.jar` (`from(zipTree(...))`); в этом jar'е физически лежат `ic2/core/AdvRecipe.class`, `ic2/core/AdvShapelessRecipe.class`, `ic2/api/recipe/{Recipes,IRecipeInput,RecipeOutput,IMachineRecipeManager}.class` |
| Поля `Recipes` | **на месте** | `macerator`, `extractor`, `compressor`, `centrifuge`, `blastfurance` (с исторической опечаткой), `metalformerExtruding`, `metalformerCutting`, `metalformerRolling`, `oreWashing` |
| Dev-jar для аддонов | **публикуется** | в релизе `v2.2.880`: `Industrial.Craft.2-v2.2.880-dev.jar` (отдельная задача `devJar`, оверлей над upstream `-dev.jar`, MCP-имена, без реобфускации) |

Замечания на будущее:

- API-классы не лежат в исходниках форка — они наследуются из upstream-jar'а в `lib/`
  и попадают в релиз оверлеем. Удалять `lib/industrialcraft-2-*-experimental.jar`
  нельзя, иначе аддоны получат `NoClassDefFoundError`.
- В 2.2.828 поле называется `metalformerCutting` (не `blockCutter`); UniDict его не использует.
- Dev-jar нельзя класть в `mods` (это compile-time classpath, у него `IC2-Variant: dev`).
- UniDict 2.9.38 пишет в лог `IC2 recipe API flavour: legacy` — по этой строке сразу
  видно, что форк совместим; замену выходов машин делает через `Map#put`, чтобы не
  зависеть от поддержки `Entry#setValue` во внутренней обёртке форка.

## Что нового в UniDict 2.9.40–2.9.42

- **CraftTweaker: шаблоны рецептов по kind** —
  `mods.unidict.newShapedRecipeTemplate("block", 1, [["ingot","ingot","ingot"], ...])`
  и `mods.unidict.newShapelessRecipeTemplate("nugget", 9, ["ingot"])`.
  В отличие от 1.12.2, ячейки задаются только именами kind'ов: UniDict создаёт рецепт
  для каждого ресурса, у которого есть все эти kind'и (конкретные предметы в шаблоне
  в 1.7.10 не поддерживаются — нет именованного реестра рецептов).
- **Деревенские жители** (`villagerIntegration`, по умолчанию включено): раз в 100 тиков
  UniDict проходит по загруженным `EntityVillager` и заменяет предметы в сделках
  (`itemToBuy`, `secondItemToBuy`, `itemToSell`) на «главные» из ресурса. Список сделок
  в 1.7.10 создаётся лениво, поэтому ловить спавн бесполезно — нужен периодический проход.

## Мониторинг форков Max-Haswell (обновление 2026-12-06, вечер)

| Форк | Состояние | Вывод |
|---|---|---|
| **IC2** `Max-Haswell/Industrial-Craft-2`, `v2.2.881` | в исходники добавлен `src/main/java/ic2/api/recipe/Recipes.java` со всеми полями 2.2.828 + `@Deprecated blockCutter` (алиас `metalformerCutting`); `scripts/check_api_contract.py` проверяет API-контракт во всех релизных jar'ах; отдельные шаги «API flavour consistency» и «recipe mutability» (`getRecipes()` + `put`); опциональный «Smoke test with UniDict» в CI | P1–P4 и P6 из `docs/IC2-FORK-TASK-2.md` закрыты, **P5** (отдельный `-api.jar`) пока нет |
| **Immersive Engineering** `Max-Haswell/Immersive-Engineering`, `v0.8.11` | `blusunrize.immersiveengineering.api.crafting.{CrusherRecipe,BlastFurnaceRecipe,ArcFurnaceRecipe,MetalPressRecipe}` и `api.ComparableItemStack` на месте, поля и конструкторы совпадают с 0.7.7 (`oreInputString`, `output`, `input`, `energy`, `secondaryOutput`, `secondaryChance`, `slag`, `time`, `energyPerTick`, `additives`, `mold`, `recipeList` — включая `ArrayListMultimap` у MetalPress) | интеграция `IEIntegration` работает **без изменений** |
| **NuclearCraft** `Max-Haswell/Nuclear-Craft` | `nc/crafting/NCRecipeHelper` (`recipeList` через геттер), `nc/crafting/machine/CrusherRecipes.instance()`, `nc/crafting/machine/CrusherRecipesOld.smelting().getSmeltingList()` сохранены; `nc/config/NCConfig` отсутствует | `NuclearCraftIntegration` совместим; правка конфига NuclearCraft теперь пишет `info`, а не `error` |

Что осталось попросить у форка IC2: **P5** — публиковать `Industrial.Craft.2-<ver>-api.jar`
(только `ic2/api/**` + `ic2/core/AdvRecipe*.class`, из того же `zipTree`), чтобы аддонам
не тащить 6 МБ dev-jar'а в `libs/`.
