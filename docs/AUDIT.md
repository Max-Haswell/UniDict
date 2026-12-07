# Аудит кода UniDict 1.7.10

Проверка всего кода мода (≈6 700 строк, 57 файлов) на ошибки: NPE/IOOBE, нарушения
контрактов коллекций и `Comparator`, потеря данных, перепутанная логика, лишние работы
в тиках. Ниже — что найдено и что с этим сделано.

## Исправлено

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 1 | `common/Util` | Компаратор `itemStackComparatorByModName` возвращал только `-1`/`0`: нарушал контракт `Comparator` (для «перевёрнутой» пары — `0` вместо `1`), равные приоритеты не имели детерминированного порядка | Возвращает `-1/1`, при равенстве приоритетов — сравнение по modId, затем по id и meta предмета |
| 2 | `common/Util` | `getModName` падал (`StringIndexOutOfBounds`/NPE), если у предмета нет `:` в имени или он не зарегистрирован | Возвращает `unknown`; используется в компараторах и логах |
| 3 | `UniOreDictionary` | `getFirstEntry`/`getLastEntry` бросали `IndexOutOfBoundsException`, если OreDict-запись существует, но список записей пуст (после `recipeToRemove`/`userOreDictEntries`) | Проверка `!oreList.isEmpty()` и `null`/пустого имени |
| 4 | `recipe/VanillaRecipeResearcher` | `recipeItems` читались как `col * 3 + row` вместо `row * 3 + col`: 3×3 рецепты транспонировались, вертикальные (width = 1) превращались в горизонтальные | Индексация по строкам/столбцам, как хранит `ShapedRecipes`; плюс защита от выхода за массив |
| 5 | `integration/CraftingIntegration` | Рецепт удалялся из `CraftingManager` **до** проверки, что для него будет создана унифицированная замена: при `recipeKey == 0` или `getRecipeSize() == 0` рецепт просто исчезал | `remove()` только внутри ветки, где рецепт попадает в группу и будет пересоздан |
| 6 | `UniDict` | `matchModVersions` перепутал стороны: на клиенте требовал UniDict у сервера, а на сервере пускал клиента без мода — наоборот относительно комментария и смысла мода | `side == Side.CLIENT` разрешает сервер без мода; если мод есть у обеих сторон — версии должны совпадать |
| 7 | `UniDict` | Поиск модулей: `mayBeAModule.getSuperclass().isAssignableFrom(AbstractModule.class)` не находил косвенных наследников и падал с NPE на аннотированном интерфейсе | `AbstractModule.class.isAssignableFrom(...)` + исключение самого `AbstractModule` |
| 8 | `resource/UniResourceContainer` | `hashes` заполнялись только при `sort == true`; `getHashes()` мог вернуть `null` → потенциальный NPE в `UniResourceHandler.populateIndividualStackAttributes` | `hashes` считаются всегда, `getHashes()` никогда не возвращает `null` |
| 9 | `resource/UniResourceHandler` | `resourceBlackList` применялся **после** построения `containerMap`/`individualStackAttributes`: blacklisted-ресурс (по умолчанию `Aluminium`) оставался доступен через `ResourceHandler` | Список применяется до построения карт |
| 10 | `resource/UniResourceHandler` | В `preInit` рефлексия `PHConstruct.tconComesFirst` ловила только `ClassNotFoundException`, любая другая ошибка (нет поля, SecurityException) валила preInit | Ловится `Exception`, пишется понятное сообщение |
| 11 | `common/FixedSizeList` | `get(index)` проверял `index > size` вместо `>=`; `add(int, E)` перезаписывал элемент и не менял `size`/`modCount` — нарушение контракта `List` | Корректные границы, вставка со сдвигом, `size`/`modCount` обновляются |
| 12 | `recipe/IC2RecipeResearcher` | `((IRecipeInput) x).getInputs().get(0)` без проверки: у `RecipeInputOreDict` список входов может быть пустым → `IndexOutOfBoundsException` во время исследования рецептов | Хелперы `firstInput`/`oreNameOrFirstInput`; пустые входы пропускаются, `List` в shapeless-ветке проверяется на пустоту |
| 13 | `handler/VillagerTradeHandler` | Каждые 100 тиков одинаковые стеки перезаписывались заново (лишние аллокации и обновление сделок) | Запись только если содержимое реально отличается (`ItemStack.areItemStacksEqual`) |

## Проверено, менять не стал

| Место | Почему |
|---|---|
| `MetaItem.getCumulative` — ключ как сумма хешей | Коллизии возможны, но ключ используется только для группировки похожих рецептов внутри интеграций; смена формата ключа изменила бы поведение группировки |
| `MetaItem.toItemStack` — стеки с `stackSize = 0` | Используется только как «представление» записи, не для выдачи игроку |
| `CraftingIntegration.getShapedRecipeKey` — ключ по мультимножеству входов | Рецепты с одинаковым набором, но разной раскладкой сознательно схлопываются (иначе после унификации в NEI остаются дубли) |
| `ReflectionUnifier` — неизменяемые коллекции | `UnsupportedOperationException` ловится выше: интеграция логирует и продолжает работу, игра не падает |
| `UniResourceHandler.createResources` — разбор OreDict по regex | Работает на именах OreDict, где спецсимволы регулярок практически не встречаются; менять формат — ломать совместимость конфигов |
| `keepOneEntry`/`autoHideInNEI` — прямая правка списков OreDict | Так и задумано (совместимо с 3.0.10); после правки вызывается `OreDictionary.rebakeMap()` |

## Что осталось непокрытым

* Юнит-тестов нет — проверка идёт сборкой в CI и прогонами на сервере.
* Часть интеграций (Foundry, FSP, Magneticraft, Hydraulicraft, AbyssalCraft, Electrical Age)
  проверяется только компиляцией: без запуска соответствующих модов их рецепты не протестировать.
