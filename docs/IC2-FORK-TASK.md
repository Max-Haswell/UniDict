# Задание для агента, который работает с форком IC2 (`Max-Haswell/Industrial-Craft-2`)

Цель: чтобы UniDict (и другие аддоны под IC2 2.2.x) продолжали работать, пока в форке
идёт перенос API из 1.12.2. Ниже — что именно UniDict трогает в IC2 и какие требования
к форку из этого следуют.

## 1. Что UniDict использует сегодня (IC2 2.2.x, 1.7.10)

```java
// Машинные рецепты: macerator, compressor, centrifuge, metalformerRolling, blastfurance
Map<IRecipeInput, RecipeOutput> recipes = Recipes.macerator.getRecipes();
recipes.forEach((input, output) -> output.items = unite(output.items)); // замена выходов

// Верстаки IC2
AdvRecipe.input          // публичное поле Object[]
AdvShapelessRecipe.input // публичное поле List/массив
```

Конкретно:

| Класс | Что нужно |
|---|---|
| `ic2.api.recipe.Recipes` | публичные статические поля-менеджеры: `macerator`, `compressor`, `extractor`, `centrifuge`, `oreWashing`, `blockCutter`, `metalformerRolling`, `metalformerExtruding`, `blastfurance` (да, имя с опечаткой в 2.2.x — ломать его нельзя, иначе падают все аддоны) |
| менеджер рецептов | метод `Map<IRecipeInput, RecipeOutput> getRecipes()` |
| `ic2.api.recipe.IRecipeInput` | `List<ItemStack> getInputs()`, `boolean matches(ItemStack)`, `int getAmount()` |
| `ic2.api.recipe.RecipeOutput` | публичные поля `List<ItemStack> items`, `NBTTagCompound metadata`; конструктор `(NBTTagCompound, List<ItemStack>)` |
| `ic2.core.AdvRecipe` / `ic2.core.AdvShapelessRecipe` | публичное поле `input` (`Object[]` и `List`/массив соответственно), классы должны оставаться загружаемыми |

## 2. Требования при переносе на 1.12.2-раскладку

Если классы переезжают в `ic2.core.recipe.*` и `getRecipeMap()`:

1. **Не удалять старые классы.** `ic2.core.AdvRecipe` и `ic2.core.AdvShapelessRecipe`
   оставить как `@Deprecated`-наследники новых (или тонкие обёртки), сохранив
   публичное поле `input`. Это дешёвая совместимость для всех аддонов 1.7.10.
2. **Не удалять `getRecipes()`.** Добавить `getRecipeMap()` рядом, а `getRecipes()`
   оставить как `@Deprecated`-делегат, возвращающий `Map<IRecipeInput, RecipeOutput>`
   (или явно документировать, что он возвращает 1.12.2-типы, и сообщить нам — тогда
   UniDict переключится на новый путь).
3. **Сохранить пакет `ic2.api.recipe`** хотя бы как фасад: `Recipes`, `IRecipeInput`,
   `RecipeOutput`, `MachineRecipeInput`. В 1.12.2 это другой набор, но имена
   `Recipes`/`IRecipeInput`/`RecipeOutput` там тоже есть — важно, чтобы поля
   `Recipes.macerator` и т.п. остались публичными.
4. **Дать маркер версии API**, чтобы UniDict мог выбрать путь без «угадывания»:
   например `public static final String API_FLAVOUR = "legacy"` / `"modern"` в
   `ic2.api.info.Info` (или отдельный `ic2.api.recipe.RecipeApiVersion`).
   Тогда мы проверим одно поле вместо `Class.forName` по трём классам.
5. **Публиковать dev-jar** (`*-dev.jar`, деобфусцированный под MCP 1.7.10) в релизах
   форка — без него UniDict приходится собирать интеграцию на рефлексии, а не
   напрямую, и любые правки API проверяются только в рантайме.

## 3. Что UniDict делает с этими данными

- Все `ItemStack` в `RecipeOutput.items` заменяются на «главный» предмет ресурса
  (`ResourceHandler.getMainItemStack`), чтобы в NEI не было дублей одного и того же
  слитка/пыли из разных модов.
- Для верстаков `AdvRecipe`/`AdvShapelessRecipe` UniDict пересобирает рецепт в
  `ShapedOreRecipe`/`ShapelessOreRecipe` с унифицированными ингредиентами (это
  делает `IC2RecipeResearcher`).

Ничего другого (энергосети, типы, гуи, NBT-форматы) UniDict не трогает — перенос
остального API можно делать свободно.

## 4. Чек-лист приёмки для форка

1. `Recipes.macerator.getRecipes()` возвращает `Map` с рецептами после загрузки мира.
2. `ic2.core.AdvRecipe` и `ic2.core.AdvShapelessRecipe` загружаются, поле `input` доступно.
3. Рецепты в `OreDictionary`-форме (`IRecipeInput` с несколькими вариантами) корректно
   матчатся после `OreDictionary.rebakeMap()` (режим `keepOneEntry`).
4. В логе UniDict нет `IC2 uses the 1.12.2 package layout` и нет
   `This IC2 build uses the 1.12.2 recipe API`.
5. При появлении `getRecipeMap()` — сообщить в задаче, что именно он возвращает
   (типы ключа и значения), чтобы UniDict добавил второй путь.

## 5. Как UniDict узнает о переходе

- `IC2Integration` ловит `NoSuchMethodError`/`NoSuchFieldError`/`NoClassDefFoundError`
  и пишет предупреждение, не роняя загрузку сервера.
- `CraftingIntegration` подключает IC2-ресёрчер только при наличии `ic2.core.AdvRecipe`;
  если появился только `ic2.core.recipe.AdvRecipe` — пишет
  `IC2 uses the 1.12.2 package layout: IC2 Advanced Recipe Integration is skipped.`
- Состояние форка проверяется по дереву `src/main/java/ic2`: сейчас `api` содержит
  только `Direction.java`, каталога `core/recipe` нет.
