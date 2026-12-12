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

## Второй проход (модули, API, CraftTweaker, интеграции)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 14 | `module/AbstractModule` | `ExecutorService` не закрывался: на каждый stage загрузки создавался новый пул потоков, и все они висели до выхода из игры (2 модуля × 4 стадии) | `shutdown()` в `finally`, потоков минимум 1 (`max(1, availableProcessors)`) |
| 15 | `plugin/crafttweaker/UniDictCraftTweakerPlugin` | `applyCrafting`/`applyFurnace` и шаблоны брали `UniDict.getResourceHandler()`/`getAPI()` заново, а после `loadComplete` зависимости обнуляются: скрипт, применённый позже (перезагрузка скриптов), молча ничего не делал | `ResourceHandler` и `UniDictAPI` кэшируются в `applyAll()`; при недоступности — `logError`, а шаблон не помечается применённым (можно повторить) |
| 16 | `plugin/crafttweaker/...` | Неизвестный kind в whitelist `removeRecipesByKind(kind, [...])` тихо превращался в «ничего не подходит» | Явное предупреждение в лог, некорректный kind не попадает в whitelist |
| 17 | `plugin/crafttweaker/...` | Дублирующийся импорт `TIntHashSet`, неиспользуемые `LinkedHashSet`/`Set` | Импорты почищены |
| 18 | `integration/HydraulicraftIntegration` | `inputArray[0]` без проверки длины, `(ItemStack) ((List) input).get(0)` и `(ItemStack) input` без `instanceof`, `uniOreDictionary.getName(input)` мог вернуть `null` и стать входом рецепта | Хелперы `mainStackOfInput`/`oreNameOrDefaultInput`, пустой вход пропускается, не-`ItemStack` значения передаются как есть |

## Третий проход (интеграции, правка чужих конфигов, resource/helper)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 20 | `UniOreDictionary` | `get(ItemStack)` брал `stackToId.get(id).get(0)` без проверок: пустой список id (после правок OreDict) — `IndexOutOfBoundsException`, отсутствующий id — `null` из `idToStack` и NPE у вызывающего | Проверка `thingId != 0`, пустого/отсутствующего списка id; дальше — общий `get(Integer)` с проверкой границ |
| 21 | `modconfig/AbstractModConfigThread` | `getPreferredMods()` строил массив по индексам `TObjectIntMap`: при дубле в `S:ownerOfEveryThing` (карта хранит последний индекс) появлялись дыры, и `null` уходил прямо в `ore_dict_priority` NuclearCraft | Список пар «modId → индекс» сортируется по индексу и упаковывается без дыр |
| 22 | `helper/ResourceHelper` | `UniDict.getAPI()` кэшировался в конструкторе (мог быть `null`, если хелпер создали до регистрации зависимостей), `getChild(kind)`/`getEntries()` без проверок → NPE в `prepare()` | API берётся в момент вызова, при недоступности — предупреждение в лог; null-контейнеры и пустые списки пропускаются |
| 23 | `integration/ForestryIntegration` | `MetaItem.get(getRaw(name))` без проверки: отсутствующий предмет давал `0` в списке удаления, а `new ItemStack(null)` в `bronzeThings()` — NPE; плюс отсутствие скобок у `if` скрывало, что `createCratesDefault()` выполняется всегда | Хелперы `addCrate`/`addBronzeRepairRecipe` с проверкой реестра, явные скобки, null-проверка контейнера бронзы |
| 24 | `integration/MekanismIntegration` | Дублирующиеся импорты `TIntSet` и `TIntHashSet` (остались после чистки №17) | Импорты приведены в порядок |
| 25 | `common/SpecificEntryItemStackComparator` | Разбор `specificEntrySorting.json` ждал строгий порядок полей `entryName` → `modIdPriorityList`: при другом порядке или лишнем поле запись молча игнорировалась | Разбор идёт по именам полей, неизвестные пропускаются через `skipValue()`, запись добавляется, если найдены оба поля |

## Четвёртый проход (API, хелперы, исследователи рецептов, модульная шина)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 26 | `api/UniDictAPI` | `getOreEntries()` возвращал **живой** список из `OreDictionary` (`idToStackUn`): случайная правка результата меняла сам Ore Dictionary | Возвращается копия (`new ArrayList<>(entries)`); для отсутствующей записи — пустой список |
| 27 | `api/helper/ForestryUniHelper` | `registerCratesAndCreateRecipes` регистрировал краты без проверки: повторный вызов (интеграция + вызов API) давал `GameRegistry.registerItem` с тем же именем и исключение FML | Имена зарегистрированных кратов запоминаются в `Set`, повторная регистрация пропускается (рецепты для них тоже не дублируются) |
| 28 | `integration/IntegrationModule` | `registerIntegration()` после `init()` тихо игнорировался: модуль собирает список интеграций один раз | Добавлен флаг `initialized` и предупреждение в лог, если интеграцию регистрируют позже |
| 29 | `recipe/*RecipeResearcher` (Vanilla, Forge, IC2, Mekanism) | Ключ группировки рецептов считался аддитивно (`key += 31 * value`): нечувствителен к порядку и легко даёт одинаковый ключ для разных наборов ингредиентов — разные рецепты склеивались и «терялись» | Общий хелпер `MetaItem.getRecipeKey(sortedKeys)` — полиномиальный хеш по отсортированному списку; все пять мест переведены на него |
| 30 | `module/AbstractModule` | `InterruptedException` ловился вместе с `ExecutionException` без восстановления флага прерывания — вызывающий код не знал, что поток прерван | Отдельный `catch (InterruptedException)` с `Thread.currentThread().interrupt()` и своим сообщением в лог |

## Пятый проход (сделки жителей, Crafting Integration, NEI-блэклисты)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 31 | `handler/VillagerTradeHandler` | Поля сделки искались по MCP-именам (`itemToBuy`, `secondItemToBuy`, `itemToSell`). В production-клиенте и на сервере они называются `field_7739x_` → унификация сделок там **молча не работала** (в dev-окружении всё выглядело исправным) | Поля больше не ищутся по имени: перебираются все объявленные поля `MerchantRecipe` типа `ItemStack` (их ровно три) и заменяются, если содержимое отличается. Работает и в deobf, и в obf-среде |
| 32 | `integration/CraftingIntegration` | Regex-фильтр `recipeToRemoveList` проверял только имя предмета, поэтому `#meta` в шаблоне ни на что не влиял: нельзя было удалить рецепты конкретного варианта (например, только `minecraft:dye#4`) | Шаблон проверяется и по имени, и по `имя#meta` |
| 33 | `resource/UniResourceContainer` | `hideInNEIResourceBlackSet` сравнивался с `name.replace(kindName, "")` — `replace` убирает **любое** вхождение: `dustTinyCopper` при kind `dust` превращался в `TinyCopper`, и ресурс `Copper` из конфига не срабатывал | Срезается только префикс kind'а (`startsWith` + `substring`), остальное имя не трогается |
| 34 | `resource/UniResourceHandler` | Признаком «блэклист уже построен» был `isEmpty()`: при пустом списке в конфиге `Util.stringListToItemStackList` вызывался на каждый запрос — а запрос идёт для каждого контейнера при скрытии в NEI | Добавлены флаги `kindBlackSetInitialized`/`neiItemBlackSetInitialized`, построение выполняется один раз |

## Шестой проход (компараторы, Config, шаблоны CraftTweaker)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 35 | `common/SpecificKindItemStackComparator` | `nullify()` присваивал статической карте `null`. Вызывается в `loadComplete`, поэтому любой поздний `getComparatorFor(kind)` — сортировка ресурса через API, перезагрузка скриптов CraftTweaker — падал с NPE на `kindSpecificComparators.containsKey(...)` | Карта очищается (`clear()`), а не обнуляется; компараторы при необходимости создаются заново |
| 36 | `Config.getOwnerOfEveryKindMap(int)` | `WordUtils.capitalize(Resource.getNameOfKind(kind))`: для kind `0` или неизвестного имени `getNameOfKind` возвращает `null` → NPE в компараторе и в любом API-вызове | При неизвестном kind пишется предупреждение и возвращается глобальный порядок `S:ownerOfEveryThing` |
| 37 | `plugin/crafttweaker/UniDictCraftTweakerPlugin` | `template.applied = true` выставлялся **до** создания рецептов: исключение в середине цикла (например, на «кривой» ячейке шаблона) оставляло половину рецептов и запрещало повторную попытку при перезагрузке скриптов — а `logInfo` при этом вообще не выводился | Создание обёрнуто в `try/catch`: при ошибке — `logError` с причиной и шаблон **не** помечается применённым (можно повторить); флаг ставится только после успешного прохода |

## Седьмой проход (сетевой обработчик, карта зависимостей)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 38 | `UniDict.matchModVersions` (`@NetworkCheckHandler`) | Условие было перевёрнуто относительно задуманного: `side` — это сторона **удалённого** узла. Получалось наоборот — клиент **без** мода спокойно подключался к серверу, а клиент **с** UniDict отказывался подключаться к серверу без мода (соединение с ванильным сервером блокировалось) | Отсутствие мода у удалённой стороны допускается только для сервера: `remoteVersion != null ? equals : side == Side.SERVER`. Несовпадение версий при наличии мода по-прежнему блокируется |
| 39 | `common/Dependencies` | `add(Class)` вызывал `dependenceWatcher.instantiate()` без защиты: исключение внутри «поставщика» вылетало из `get()` и роняло вызывающий код; ошибки создания зависимости печатались через `e.printStackTrace()` мимо лога; `get()` не имел состояния «карта освобождена» | `instantiate()` и создание через конструктор обёрнуты в `try/catch` с записью в лог мода (`logError`, с fallback на печать, если лог ещё не создан); добавлен флаг `released`, все `add`/`get`/`contains`/`subscribe` его уважают |
| 40 | `UniDict.loadComplete` | `dependencies = null`: любой поздний `UniDict.getDependencies()` (API-хелперы, сторонние интеграции, перезагрузка скриптов CraftTweaker) давал NPE на вызове `.get(...)`. При этом `getResourceHandler()`/`getAPI()` защищены проверкой, а сам геттер — нет | `dependencies.release()` вместо обнуления: геттер всегда возвращает живой объект, а `get(...)` после освобождения отдаёт `null` |

## Восьмой проход (дампы/файлы, правка чужих конфигов)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 41 | `resource/UniResourceHandler.createDumps` | Проверялось существование только **каталога** `config/UniDict/dump`. Если он остался от прошлого запуска (например, с одним `kinds.txt`), то включённые позже `entriesDump`/`unifiedEntriesDump` **никогда** не создавались — приходилось вручную удалять папку. Плюс `container.getMainEntry().getDisplayName()` без проверки на `null` в `unifiedEntries.txt` | Каждый дамп проверяется по своему файлу (`writeDumpFile` пропускает только существующий файл, остальные создаёт); каталог создаётся при отсутствии; основной предмет проверяется на `null` |
| 42 | `resource/UniResourceHandler` (запись файлов) | Дампы, `jsonFormatGuide.txt` и `kindDebugLog.txt` писались через `FileWriter` — в платформенной кодировке, и на Windows с cp1251 названия предметов превращались в «кракозябры». Ошибки записи шли в `printStackTrace()` мимо лога | Все четыре места пишутся в UTF-8 (`OutputStreamWriter` + `FileOutputStream`), ошибки — `UniDict.getLogger().error(...)` |
| 43 | `common/Util.setField` | Ошибки рефлексии гасились `printStackTrace()`: если мод менял тип поля (например, `ore_dict_priority` из `String[]` в `boolean`) или поле становилось `final`, правка конфига молча не применялась, и в `latest.log` не было ни строчки | Метод возвращает `boolean`, при ошибке пишет в лог мод предупреждение с именем класса, поля и типом переданного значения |

## Девятый проход (интеграции TE/Hydraulicraft, компаратор entry, модули)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 44 | `common/Util.getField` | Ошибка чтения поля (нет поля, другой тип, `null` вместо инстанса у нестатического поля) гасилась `printStackTrace()` и возвращала `null`: интеграция молча пропускала свой патч, а в `latest.log` не было ни строки | Причина пишется в лог мода с именем класса, поля и ожидаемого типа (fallback — печать, если лог ещё не создан) |
| 45 | `integration/TEIntegration`, `integration/HydraulicraftIntegration`, `integration/CraftingIntegration`, `common/SpecificEntryItemStackComparator` | 10 `e.printStackTrace()` в патчах рецептов и в чтении `specificEntrySorting.json`: ошибка на стороне TE/Hydraulicraft (изменился конструктор рецепта, битый JSON) видна только в stderr, а в `latest.log` — ничего; в `CraftingIntegration` ошибка печаталась дважды (лог + стек в stderr) | Все места переведены на `UniDict.getLogger()` с контекстом («конструктор рецепта изменился — патч пропущен», «не удалось прочитать поле» и т.п.); причина прикладывается как `Throwable` |
| 46 | `integration/HydraulicraftIntegration` | `correctOutput.stackSize = 1/2` мутировал стек напрямую. `getMainItemStack` возвращает **исходный** объект, если предмет не ресурсный (общий для других рецептов) — размер мог «поехать» и в чужих рецептах; при отсутствии выхода был NPE и вся интеграция Hydraulicraft пропускалась | Размер выставляется на **копии** (`copyWithSize`); `null`-выход не мутируется |
| 47 | `module/AbstractModule` | `Future.get()` вызывался в общем `try`: `ExecutionException` от первого упавшего треда вылетал из цикла — сообщения остальных модулей стадии терялись, хотя их работа уже выполнена. Плюс `printStackTrace()` в `Manager.getInstances` | Ошибка обрабатывается по каждому `Future` отдельно (`ExecutionException` с `getCause()`, `CancellationException`), остальные результаты логируются; создание модульного треда пишет в лог мода |

## Десятый проход (публичное API)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 48 | `api/UniDictAPI.getResourceHandler` | Метод помечен `@Nonnull`, но после `loadComplete` зависимости освобождаются и он возвращает `null`. Сторонний код, доверившись аннотации, падал с NPE | Аннотация снята, в javadoc прямо сказано: после завершения загрузки — `null` |
| 49 | `api/UniDictAPI.addItemStackToBlackList` | Метод только дописывал стек в `Config.itemStacksToIgnore`, а набор игнорируемых строился **один раз** в `populateIndividualStackAttributes()`. Любой вызов после инициализации (скрипт CraftTweaker, другой мод в postInit) не давал эффекта — предмет продолжал унифицироваться | Набор вынесен в поле, добавлен `ResourceHandler.addItemStackToIgnore`: он сразу снимает регистрацию хэша (предмет перестаёт унифицироваться и находится через `exists`). API вызывает его только если обработчик уже создан (`contains`) — иначе `getResourceHandler()` создал бы пустой обработчик досрочно, и он закэшировался бы |
| 50 | `api/UniDictAPI.getResources` | Вызов без аргументов (`getResources()`, `getResources(new String[0])`) возвращал **пустой** список: пустой набор kind'ов трактовался как «ничего не найдено». Типичная ловушка для сторонней интеграции | Пустой список аргументов означает «все ресурсы» (`new ArrayList<>(resources)`), для обеих перегрузок |

## Одиннадцатый проход (NEI-скрытие, уведомление об обновлении, обновление ресурсов)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 51 | `resource/UniResourceContainer.removeBadEntriesFromNEI` | `autoHideInNEI` прятал **все** записи кроме главной — включая те, что `keepOneEntry()` намеренно оставляет из-за `keepOneEntryModBlackList`. Предмет оставался в OreDict, но игрок его не видел в NEI: опция «оставить» работала наполовину | Хэши «оставляемых» стеков собираются в набор, и скрытие их пропускает |
| 52 | `handler/UpdateNoticeHandler` | `pendingTag` обнулялся **до** `buildMessage`/`addChatMessage` и читался `pendingPage` после сброса. Если построение или отправка сообщения бросали (выход из мира в том же тике), уведомление терялось безвозвратно, хотя игрок ещё вернётся в мир | Сначала читаются оба поля и строится сообщение, затем флаг сбрасывается и сообщение отправляется |
| 53 | `resource/Resource.updateEntries` | Флаг `updated` ставился **до** обхода детей: исключение на середине (NEI-скрытие, компаратор) оставляло часть детей необработанной навсегда — повторный вызов уже выходил по флагу | Флаг ставится после успешного обхода детей и копий |

## Двенадцатый проход (рефлексионная унификация реестров)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 54 | `integration/ReflectionUnifier.unifyValue` | `list.set(...)`, `collection.clear()/addAll(...)`, `entry.setValue(...)` вызывались без защиты. Неизменяемый список/карта (`Collections.unmodifiable*`, Guava `ImmutableList`) бросали `UnsupportedOperationException`, и это **обрывало унификацию всего реестра**: обработанные записи до сбоя оставались «полупатченными», остальные не трогались вовсе. Счётчик при этом показывал замены, которых не произошло | Каждая запись обрабатывается отдельно: неизменяемая структура просто пропускается (обход вложенных объектов всё равно выполняется), счётчик откатывается до значения на момент неудачной записи |
| 55 | `integration/ReflectionUnifier.unifyValue` (ветка `Map`) | Унифицировались только значения: рецепты, лежащие в `Map<ItemStack, Recipe>` (частое у TE/других модов), оставались с «чужим» ключом — вход такого рецепта не совпадал с унифицированным OreDict | Карта пересобирается с унифицированными ключами и значениями. Если ключи не менялись — правим только значения, без структурных изменений. Для неизменяемой карты — безопасный откат (с восстановлением исходных записей) и построчная правка значений |
| 56 | `integration/ReflectiveIntegration`, `ReflectionUnifier.unifyRegistry` | Один и тот же реестр мог быть указан и в `S:reflectiveRecipeRegistries`, и через `UniDictAPI.registerReflectiveRecipeRegistry`: унификация шла дважды. Второй проход ничего не улучшал, но заново пересобирал коллекции (`getMainItemStack` отдаёт новый `ItemStack`) и раздувал счётчик замен. Для **нестатического** поля `unifyRegistry` возвращал `0` молча — пользователь не понимал, почему реестр не обработан | Реестры дедуплицируются по «класс#поле» / «класс#геттер#поле»; для нестатического поля пишется предупреждение с подсказкой про формат `className#getterName#fieldName` |

## Тринадцатый проход (API-хелперы, рецепты сжатия)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 57 | `api/helper/FurnaceUniHelper` | Индекс «вход → список стеков» строился **один раз** в конструкторе. Рецепты плавки добавляются интеграциями и другими модами позже, и `remove(stack)` их уже не находил — предмет оставался в печке, хотя API сообщил об удалении. Плюс `remove(0)` (невалидный стек, `MetaItem` отдаёт `0` для `null` и незарегистрированных предметов) мог пройти по чужой записи индекса | Индекс перестраивается, когда размер живой карты изменился; `hash == 0` отсекается; удаление идёт по копии списка (без `ConcurrentModificationException`) |
| 58 | `api/helper/TConUniHelper.removeCast` | `MetaItem.get(removeTarget)` для невалидного стека равен `0`, а `MetaItem.get(castingRecipe.cast)` для рецепта **без формы** тоже `0` — метод вычищал все рецепты литья без формы | При `targetHash == 0` метод сразу выходит |
| 59 | `helper/RecipeHelper.singleWayCompressionRecipe` | `r.getChild(bigger).getMainEntry()` / `r.getChild(smaller).name` без проверок: у ресурса без нужного kind'а — NPE и обрыв регистрации остальных рецептов сжатия (в отличие от соседнего `resourcesToCompressionRecipes`, где проверки есть) | Оба child'а проверяются, ресурсы без нужного kind'а пропускаются; цикл заменён с `forEach`-лямбды на обычный `for` |

## Четырнадцатый проход (Crafting Integration)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 60 | `integration/CraftingIntegration.matchesRemovePattern` | `GameData.getItemRegistry().getNameForObject(...)` возвращает `null`, если предмет не регистрировался через `GameRegistry`. Дальше `itemName + "#meta"` давало `"null#0"`, а `Pattern.matcher(null)` — **NPE**, который обрывал всю Crafting Integration (включая уже начатое удаление рецептов) | При `itemName == null` рецепт считается «не подходящим» и пропускается |
| 61 | `integration/CraftingIntegration.doTheResearch` | Рецепты удаляются из живого `CraftingManager.getRecipeList()` в первом проходе, а замены создаются во втором. Исключение при пересборке группы (нестандартный рецепт, сбой ресёрчера) вылетало из лямбды: **вся группа исчезала из игры** — рецептов нет ни старых, ни новых | Пересборка группы обёрнута в `try/catch`: при ошибке исходный рецепт возвращается в список, в лог пишется причина |
| 62 | `integration/CraftingIntegration` (`API_IGNORED_MOD_IDS`) | Статический `HashSet` пополняется из `UniDictAPI.addModIdToCraftingIntegrationBlackList` (может вызвать любой мод из любого потока), а обходится в потоке интеграции — реальный шанс получить `ConcurrentModificationException` прямо во время обработки списка рецептов | Набор заменён на `CopyOnWriteArraySet` |

## Пятнадцатый проход (MetaItem, рефлексионные интеграции)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 63 | `MetaItem.toItemStack` | Обратное декодирование ключа было неверным: `key ^ (key & 65536)` снимал **только бит 16**, а meta считалась как `key >> 16` без вычитания единицы (в ключе хранится `damage + 1`). Для любого предмета с meta > 0 получался чужой id (часто `null` из реестра) и сдвинутая meta; размер стека выставлялся `0`, то есть пустой стек. Метод публичный — им пользуются сторонние моды | id берётся как `key & 0xFFFF`, meta — как `(key >>> 16) - 1`, при нулевых старших битах возвращается `WILDCARD_VALUE` (round-trip с `get(ItemStack)`), размер стека — 1, `null`-предмет отдаёт `null` вместо исключения |
| 64 | `MetaItem.getCumulative(Object[], ...)`, `MetaItem.getList(Object[], ...)` | Первый элемент входа-списка приводился к `ItemStack` безусловно. В списках бывают имена OreDict, `null` и смешанные наборы — `ClassCastException`/`NPE` вместо «неизвестный ингредиент» | Приведение только после проверки `instanceof ItemStack`; прочие элементы игнорируются |
| 65 | `integration/ReflectionUnifier.unifyRegistry`, `unifyInstanceRegistry` | Ловился только `Exception`. Чтение статического поля запускает инициализацию класса чужого мода, которая умеет падать с `NoClassDefFoundError`/`ExceptionInInitializerError` (выгруженная или отсутствующая зависимость) — `Throwable` пролетал наружу и ронял поток интеграции | Ловится `Throwable`, т.е. ровно то, что может дать рефлексия по чужим классам |

## Шестнадцатый проход (ресёрчеры рецептов Forge/Mekanism)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 66 | `recipe/ForgeRecipeResearcher.getNewShapelessRecipe`, `getNewShapelessFromShapedRecipe` | Вход, который не является `ItemStack` и не сопоставился с OreDict (собственный `List` вариантов от мода), **выкидывался** из рецепта: в новой `ShapelessOreRecipe` оставалось меньше ингредиентов. Рецепт «2 ингредиента → результат» превращался в «1 ингредиент → результат», то есть становился крафтящимся из меньшего набора — фактически эксплойт | Добавлен общий `unifyInput`: OreDict-список заменяется именем записи, предмет — именем контейнера, **всё остальное сохраняется как есть** |
| 67 | `recipe/ForgeRecipeResearcher.getNewShapedRecipe` | Массив `getInput()` копировался линейно (`i -> i`), хотя в Forge 1.7.10 он лежит построчно (`row * width + col`). Неквадратные рецепты **транспонировались**: рецепт 1×2 (вертикальный) становился 2×1 (горизонтальный), и крафт переставал совпадать. Плюс терялся флаг `mirrored = false` (рецепты, которые нельзя зеркалить) | Ширина и высота читаются из приватных полей `width`/`height` (сверено с исходником `ShapedOreRecipe` 1.7.10), раскладка идёт как `row * 3 + col`; если полей нет — прежнее линейное поведение; `mirrored` переносится через `setMirrored` |
| 68 | `recipe/MekanismRecipeResearcher` (`shapedInput`/`shapelessIngredients`) | Использовался `getClass().getDeclaredField("input")` — только собственное поле класса. У наследников (сторонние рецепты на базе Mekanism) поле лежит в суперклассе → рецепт молча не обрабатывался. Ошибка писалась в лог **на каждый** рецепт: при сотнях рецептов — спам и просадка скорости | Поле ищется по всей иерархии классов; диагностика — один раз на класс (`debug` для «поля нет», `error` с причиной для сбоя доступа) |

## Семнадцатый проход (IC2-ресёрчер, изоляция шагов интеграций)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 66 | `recipe/IC2RecipeResearcher.getNewShapelessRecipe`, `getNewShapedFromShapelessRecipe` | `((List) recipeInput).get(0)` вызывался **без проверки на пустой список** — в отличие от `getShapelessRecipeKey` и `getNewShapedRecipe`, где проверка есть. Пустой список во входе IC2-рецепта давал `IndexOutOfBoundsException`: рецепт не унифицировался, а ошибка уходила в общий `catch` | Пустой список пропускается, как и в остальных методах класса |
| 67 | все интеграции (`AE2`, `IE`, `EnderIO`, `Mekanism`, `Forestry`, `Foundry`, `Furnace`, `Railcraft`, `Magneticraft`, `FSP`, `NuclearCraft`, `AbyssalCraft`, `ElectricalAge`, `Hydraulicraft`, `TE`, `IC2`) | Ошибка логировалась строкой `error(threadName + e)`, то есть **без стектрейса**: в `latest.log` видно «Integration: java.lang.ClassCastException...», но не видно, в каком месте и на каком рецепте. Диагностика таких сбоев (а они почти всегда из-за обновления API мода) была почти невозможна | Везде передаётся сам `Throwable` вторым аргументом — 16 файлов |
| 68 | `AbstractIntegrationThread.runSafely` + `IE`, `Magneticraft`, `TE`, `Foundry`, `FSP`, `EnderIO` | Все шаги `call()` лежали в одном `try`: исключение на первом менеджере (например, изменился API плавильни) отменяло патч **остальных** рецептов мода, хотя они были в порядке. При этом часть уже удалённых рецептов оставалась удалённой | Добавлен `runSafely(имя шага, шаг)`: шаги выполняются независимо, сбой логируется отдельной строкой с именем шага. Переведены интеграции с несколькими менеджерами (IE — 4, EnderIO — 3, TE — 3, Foundry — 3, Magneticraft — 3, FSP — 2) |

## Восемнадцатый проход (построение ресурсов, userOreDictEntries)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 69 | `resource/UniResourceHandler.customEntries` | Запись `oreName-item#meta` убиралась из списка `idToStack`, но `stackToId` не пересобирался: `OreDictionary.getOreIDs(stack)` продолжал сообщать, что предмет принадлежит записи, из которой его удалили. Моды, проверяющие принадлежность через `getOreIDs`, видели старое состояние, а `keepOneEntry` (`rebakeMap`) маскировал проблему | После удалений вызывается `OreDictionary.rebakeMap()`, `stackToId` пересобирается по актуальным спискам |
| 70 | `resource/UniResourceHandler.createResources` | Если в сборке нет ни одной записи `^ingot` (например, пачка только с рудами/блоками), паттерн собирался как `()$` — он совпадает с **концом любого** имени. В результате каждый OreDict-нейм превращался в «ресурс» с kind, равным полному имени: мусорные ресурсы, лишние рецепты, лишние NEI-скрытия | При пустом списке пишется предупреждение и построение ресурсов пропускается |
| 71 | `resource/UniResourceHandler.createResources` | Имена ресурсов подставлялись в regex **без экранирования**. Метка вида `ingotNaquadah+` или `ingotSteel(2)` давала `PatternSyntaxException` в `Pattern.compile(...)` → падение `init()` и полная неработоспособность мода на такой сборке. Заодно дубликаты имён (несколько слитков одного ресурса) раздували паттерн | Каждое имя оборачивается в `Pattern.quote`, список дедуплицируется `LinkedHashSet` до построения паттерна |

## Девятнадцатый проход (API-хелперы Forestry/Foundry, действия CraftTweaker)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 72 | `api/helper/FoundryUniHelper.removeMold`, `removeCast` | Та же ловушка, что была в `TConUniHelper`: `MetaItem.get(removeTarget)` для невалидного стека равен `0`, а `MetaItem.get(GetInputMold())` и `MetaItem.get(GetOutputItem())` тоже дают `0` для `null`. Итог — метод вычищал **все** рецепты без формы (и литья без выхода), а `NEIHelper.hide(null)` получал `null` | При `targetHash == 0` метод сразу выходит |
| 73 | `api/helper/ForestryUniHelper.createCrates` | Публичный API-хелпер вызывал `UniDict.getResourceHandler().resources` без проверки: после `loadComplete` зависимости освобождаются, и хелпер падал с NPE (например, если сторонний мод зовёт его в postInit позже самого UniDict) | `null`-проверка с предупреждением и понятным сообщением вместо NPE |
| 74 | `plugin/crafttweaker/UniDictCraftTweakerPlugin.applyCrafting`, `applyFurnace` | `removal.applied = true` ставился **до** обхода списка рецептов. Исключение посередине (например, от «кривого» стороннего `IRecipe.getRecipeOutput()`) оставляло удаление частичным, а повторный вызов — в том числе при перезагрузке скриптов CraftTweaker — уже не выполнялся из-за флага | Флаг ставится после успешного обхода; ошибка логируется с причиной, и повторная попытка возможна |

## Двадцатый проход (создание контейнера, разбор конфига)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 75 | `resource/UniResourceContainer` (конструктор) | `UniOreDictionary.getId(name)` возвращает `Integer` и `null`, если записи нет. Авто-распаковка в `int` давала голый `NullPointerException` **до** задуманной проверки: вместо «записи не существует» в лог попадал NPE без единого указания на проблемную запись. Воспроизводится, например, когда `customUnifiedResources` ссылается на несуществующую запись | `Integer` проверяется на `null` до распаковки, сообщение содержит имя записи |
| 76 | `Config.getCustomUnifiedResourcesMap` | Строка `"Obsidian: dustTiny \| dust"` (а люди пишут именно так, с пробелами) давала kind'ы `" dustTiny "` и `" dust"` — с пробелами. `OreDictionary.doesOreNameExist(" dustTinyObsidian")` возвращает `false`, и кастомная унификация **молча не работала** | Элементы обрезаются (`trim`), пустые отбрасываются; имя ресурса тоже обрезается |
| 77 | `Config.getOwnerOfEveryThingMap`, `getOwnerOfEveryKindMap` | Пробелы вокруг modId в `S:ownerOfEveryThing` (`" IC2"` после ручной правки cfg) ломали приоритет молча: строка не совпадала с именем мода, приоритет уходил в `Integer.MAX_VALUE`. Пустые строки при этом занимали индекс | Значения обрезаются, пустые пропускаются — порядок остальных сохраняется |

## Двадцать первый проход (проверка обновлений)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 78 | `handler/UpdateChecker.check`, `handler/UpdateNoticeHandler` | Уведомление о новой версии писалось на уровне `INFO` и с двойным названием мода в каждой части строки («Доступна новая версия UniDict-v2.9.106, у вас UniDict-v2.9.104»). В консоли сообщение терялось среди строк загрузки, а «UniDict-» перед каждой версией читалось как шум; ссылка в чате вела на страницу релиза, но подпись была такой же громоздкой | Сообщение уходит через `warn` (видно в консоли и выделено в логе) в формате `Доступна новая версия UniDict: v2.9.106 (у вас v2.9.104) Скачать: <ссылка на тег>`; добавлен `shortVersion()` (только `vX.Y.Z`, без префикса Minecraft), им же подписаны наведение и текст чат-уведомления; неиспользуемый `displayVersion()` удалён |

## Двадцать второй проход (шум в логе от проверки обновлений)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 79 | `handler/UpdateChecker.check` | Строка «Проверка обновлений: установлена актуальная версия UniDict vX (последний релиз vX)» писалась на уровне `INFO` при **каждом** запуске игры, хотя никакого действия от пользователя не требует. В консоли это выглядело как ещё одно «сообщение об обновлении», хотя обновления нет | Сообщение переведено в `debug`: в обычном логе остаётся только настоящее уведомление о новой версии (уровень `warn`), а факт успешной проверки при необходимости виден с включённым debug |

## Двадцать третий проход (OreDictionary-хелпер, конфиг, JSON сортировки)

| № | Файл | Проблема | Как исправлено |
|---:|---|---|---|
| 80 | `UniOreDictionary.removeFromElsewhere` | Записи удалялись из `idToStack`, но `stackToId` не пересобирался: `OreDictionary.getOreIDs(stack)` продолжал сообщать id записи, из которой предмет только что убрали. Моды, проверяющие дубликаты через `getOreIDs`, видели старое состояние, и «удалено из записи» было правдой только наполовину | После фактического удаления вызывается `OreDictionary.rebakeMap()` (если ничего не удалено — лишней работы нет) |
| 81 | `Config` (9 списков) | `S:keepOneEntry*BlackList`, `S:autoHideInNEI*BlackList`, `S:metalsToUnify`, `S:childrenOfMetals`, `S:ignoreModIdRecipes` читались «как есть». Пробел в конце строки (обычное дело после ручной правки cfg) делал значение несовпадающим: `"Copper "` не равен `"Copper"` → опция молча не работала | Все наборы строятся через `trimmedSet()`: пробелы обрезаются, пустые строки отбрасываются, порядок сохраняется |
| 82 | `common/SpecificEntryItemStackComparator.init` | `specificEntrySorting.json` пишет пользователь, а разбор шёл потоковым `JsonReader` с жёсткой схемой: одна опечатка (`"entryName": 123`, `"modIdPriorityList": "ic2"`, объект вместо массива) роняла разбор **всего файла**, и все корректные записи тоже терялись. Причина была видна только как стектрейс | Файл разбирается в дерево Gson. Корень обязан быть массивом (иначе понятное сообщение с примером), а каждая запись проверяется отдельно: некорректная пропускается с номером и причиной, остальные продолжают работать. Пробелы в modId и пустые элементы списка отбрасываются |

## Регрессии, найденные уже в релизах

| № | Версия | Проблема | Как исправлено |
|---:|---|---|---|
| 19 | 2.9.84 (краш клиента) | Слушатель `TickEvent.ClientTickEvent` для показа сообщения об обновлении был объявлен как `private static final class` внутри `UpdateChecker`. FML генерирует ASM-адаптер события в пакете `cpw.mods.fml.common.eventhandler`, и к приватному вложенному классу он обратиться не может: `java.lang.IllegalAccessError: tried to access class wanion.unidict.handler.UpdateChecker$ChatNotifier from class cpw.mods.fml.common.eventhandler.ASMEventHandler_…` в первом тике клиента | Слушатель вынесен в отдельный **публичный top-level** класс `UpdateNoticeHandler` (2.9.85) |

## Проверено, менять не стал

| Место | Почему |
|---|---|
| `MetaItem.getCumulative` — ключ как сумма хешей | Коллизии возможны, но ключ используется только для группировки похожих рецептов внутри интеграций; смена формата ключа изменила бы поведение группировки |
| `MetaItem.toItemStack` — стеки с `stackSize = 0` | Используется только как «представление» записи, не для выдачи игроку |
| `CraftingIntegration.getShapedRecipeKey` — ключ по мультимножеству входов | Рецепты с одинаковым набором, но разной раскладкой сознательно схлопываются (иначе после унификации в NEI остаются дубли) |
| `ReflectionUnifier` — неизменяемые коллекции | `UnsupportedOperationException` ловится выше: интеграция логирует и продолжает работу, игра не падает |
| `UniResourceHandler.createResources` — разбор OreDict по regex | Работает на именах OreDict, где спецсимволы регулярок практически не встречаются; менять формат — ломать совместимость конфигов |
| `keepOneEntry`/`autoHideInNEI` — прямая правка списков OreDict | Так и задумано (совместимо с 3.0.10); после правки вызывается `OreDictionary.rebakeMap()` |
| `new TIntHashSet(n, 1)` в интеграциях | Второй аргумент — load factor; trove допускает `1.0`, поведение корректное (просто не расширяется заранее) |
| `common/Dependencies` — `IdentityHashMap` без синхронизации | Экземпляры создаются до запуска потоков интеграций (в `Manager.getInstances`), гонок в текущем порядке загрузки нет |
| `AbstractIntegrationThread` — `resourceHandler` из конструктора | Интеграции штатно работают на `POST_INIT`; при `LOAD_COMPLETE` поле было бы `null`, но таких интеграций в моде нет |
| `UniResourceContainer.updateEntries` — `keepOneEntry`/`autoHideInNEI` только при `sort == true` | Так было и в оригинале: скрытие и удаление дублей применяются к ресурсам из `metalsToUnify` (их контейнеры делятся с клонами и получают `sort = true`) и к `customUnifiedResources`; менять это — менять поведение мода по умолчанию |
| `ResourceHandler.keepOneEntryBlackSet` — `HashSet<ItemStack>` (сравнение по ссылке) | В набор попадают те же экземпляры, что лежат в списках OreDict (компараторы получают элементы этих списков), поэтому `contains` работает; переход на хеши изменил бы контракт `addToKeepOneEntryModBlackSet` |

## Что осталось непокрытым

* Юнит-тестов нет — проверка идёт сборкой в CI и прогонами на сервере.
* Часть интеграций (Foundry, FSP, Magneticraft, Hydraulicraft, AbyssalCraft, Electrical Age)
  проверяется только компиляцией: без запуска соответствующих модов их рецепты не протестировать.
