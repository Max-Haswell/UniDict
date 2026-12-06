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
