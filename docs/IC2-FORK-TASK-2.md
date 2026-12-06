# Задание №2 для агента форка IC2 (`Max-Haswell/Industrial-Craft-2`)

Первое задание (`docs/IC2-FORK-TASK.md`) выполнено: `API_FLAVOUR = "legacy"` добавлен,
`getRecipes()` сохранён, dev-jar публикуется, API-классы остаются в релизных jar'ах
через оверлей над upstream-jar'ом. Ниже — что ещё нужно, по приоритетам.

## P1. Защита от «тихого» исчезновения API в CI

Сейчас совместимость держится на том, что `from(zipTree(ic2OriginalJar))` копирует
`ic2/api/**` и `ic2/core/AdvRecipe*.class` из `lib/industrialcraft-2-*-experimental.jar`.
Любая правка порядка копирования, `duplicatesStrategy` или замена upstream-jar'а
ломает аддоны молча. Добавить в workflow шаг «проверка API-контракта» для **каждого**
релизного jar'а (client, server, dev):

```bash
for JAR in build/release/*.jar; do
  for C in ic2/api/recipe/Recipes.class ic2/api/recipe/IRecipeInput.class \
           ic2/api/recipe/RecipeOutput.class ic2/api/recipe/IMachineRecipeManager.class \
           ic2/core/AdvRecipe.class ic2/core/AdvShapelessRecipe.class \
           ic2/api/recipe/RecipeApiVersion.class; do
    unzip -l "$JAR" | grep -q "$C" || { echo "::error::$JAR: отсутствует $C"; exit 1; }
  done
done
```

Плюс проверка полей `Recipes` (`macerator`, `compressor`, `extractor`, `centrifuge`,
`oreWashing`, `metalformerRolling`, `metalformerExtruding`, `metalformerCutting`,
`blastfurance`) — через `javap -p` или маленький Java-класс, читающий поля рефлексией.

## P2. Согласованность маркера `API_FLAVOUR`

CI-проверка: если в дереве появился `ic2/core/recipe/AdvRecipe.java`, а
`API_FLAVOUR` всё ещё `"legacy"` — сборка должна падать с сообщением
«обнови маркер и уведоми UniDict». И наоборот: `"modern"` при отсутствии новых
классов — тоже ошибка.

## P3. Мутабельность `getRecipes()`

UniDict заменяет выходы машин через `map.put(key, newValue)` (в 2.9.38 отказались от
`Entry#setValue`, потому что в форке `getRecipes()` отдаёт обёртку). Нужен
CI-тест: «взять `Recipes.macerator.getRecipes()`, сделать `put` существующего ключа,
прочитать обратно — значение изменилось». Если `put` когда-нибудь перестанет работать —
UniDict перестанет унифицировать выходы машин, не заметив этого.

## P4. Алиас `blockCutter` (низкий приоритет)

В 2.2.828 поле называется `metalformerCutting`; часть старых аддонов 1.7.10
обращается к `blockCutter`. Если такие аддоны важны — добавить в `Recipes`
`@Deprecated public static IMachineRecipeManager blockCutter` (тот же объект, что
`metalformerCutting`) и отметить в javadoc, что это совместимость.

## P5. Удобство для аддонов: API-only артефакт

Публиковать кроме `-dev.jar` маленький `Industrial.Craft.2-<ver>-api.jar`
(только `ic2/api/**` + `ic2/core/AdvRecipe*.class`). Для UniDict это значит, что
интеграцию можно компилировать напрямую, не таща в `libs/` 6 МБ dev-jar'а.
Обязательное условие: этот артефакт собирается из **того же** `zipTree`, что и релизные jar'ы.

## P6. Смоук-тест вместе с UniDict

Добавить необязательный CI-job: скачать последний релизный jar UniDict
(`https://github.com/Max-Haswell/UniDict/releases/latest`), положить его в `mods/`
вместе с серверным jar'ом форка, поднять dedicated server и проверить лог:

- есть строка `IC2 recipe API flavour: legacy`;
- нет `IC2 uses the 1.12.2 package layout`;
- нет `This IC2 build uses the 1.12.2 recipe API`;
- сервер дошёл до `Done`.

Это единственный способ ловить несовместимость автоматически, а не по жалобам игроков.

## P7. Если/когда будет переход на 1.12.2-API

Порядок, при котором UniDict (и другие аддоны) не сломаются:

1. Сначала добавить новые классы **рядом** (`ic2/core/recipe/AdvRecipe` как наследник
   `ic2/core/AdvRecipe`), старые оставить с публичным полем `input`.
2. Потом добавить `getRecipeMap()` рядом с `getRecipes()`; `getRecipes()` оставить
   `@Deprecated`-делегатом.
3. Только после этого сменить `API_FLAVOUR` на `"modern"` и прислать в задаче типы
   ключа/значения `getRecipeMap()` — UniDict добавит второй путь и переключится по маркеру.

## Что делает UniDict со своей стороны

- читает `API_FLAVOUR` (`Info` → `RecipeApiVersion`) и пишет в лог
  `IC2 recipe API flavour: legacy`;
- унифицирует выходы машин (`Recipes.macerator/compressor/centrifuge/metalformerRolling/blastfurance`)
  через `put`;
- пересобирает `AdvRecipe`/`AdvShapelessRecipe` в Forge-рецепты (`IC2RecipeResearcher`);
- ничего не делает с энергосетями, NBT, гуи и типами — там можно менять свободно.
