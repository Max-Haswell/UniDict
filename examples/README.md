# Примеры конфигурации UniDict (1.7.10)

- `UniDict.cfg.example` — фрагмент `config/UniDict/UniDict.cfg` с полезными опциями.
  Настоящий файл создаётся сам при первом запуске; правьте его, а не этот пример.
- `unidict-example.zs` — скрипт CraftTweaker (MineTweaker3): удаление рецептов по kind
  и шаблоны рецептов. Положить в `<сервер>/scripts/`.

## Быстрый старт

1. Запустить сервер один раз — появятся `config/UniDict/UniDict.cfg` и
   `config/UniDict/IntegrationModule.cfg`.
2. В `UniDict.cfg` задать `S:ownerOfEveryThing` (приоритет модов) и, при желании,
   `B:keepOneEntry=true`.
3. Интеграции, которые не нужны, выключить в `IntegrationModule.cfg` (флаг на каждую).
4. Скрипт `unidict-example.zs` положить в `scripts/` и раскомментировать нужные строки.

## Как подключить мод, для которого нет dev-jar

Если реестр рецептов мода — статическое поле:

```cfg
S:reflectiveRecipeRegistries <
    my.mod.Recipes#recipeList
 >
```

Если реестр лежит в синглтоне:

```cfg
S:reflectiveRecipeRegistries <
    zmaster587.libVulpes.recipe.RecipesMachine#getInstance#recipeList
 >
```

Из кода мода (в `preInit`):

```java
UniDictAPI.registerReflectiveRecipeRegistry("my.mod.Recipes", "recipeList");
UniDictAPI.registerReflectiveRecipeRegistry("my.mod.Recipes", "getInstance", "recipeList");
```

Обходятся `Collection`, `Map` (значения), массивы и вложенные списки; `ItemStack`
заменяются на «главный» предмет ресурса. Ошибки не роняют игру — в debug-логе
пишется, чего не нашлось.

## Проверка после запуска

- в логе нет `IC2 uses the 1.12.2 package layout`;
- при IC2-форке есть `IC2 recipe API flavour: legacy`;
- в NEI у записи (например `ingotIron`) один вариант, если включён `keepOneEntry`;
- удалённые/созданные скриптом рецепты видны в NEI сразу.
