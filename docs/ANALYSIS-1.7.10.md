# Анализ ветки `1.7.10` — UniDict 1.7.10-2.9.2

**Дата анализа:** 2026-12-06
**Репозиторий:** `Max-Haswell/UniDict` (форк `WanionCane/UniDict`)
**Ветка:** `1.7.10` (HEAD `c2fbef6d2a41b1659bcf8bb56c1a9a683bb6f32a`, «Fix IC2 Recipe Researcher», 13.09.2016)
**Версия мода:** `1.7.10-2.9.2` · Minecraft 1.7.10 · Forge 10.13.4.1614 · Java 8
**Рабочая ветка сессии:** `arena/9cf3eae9-unidict` (полностью совпадает с `origin/1.7.10`)

---

## 0. Паспорт ветки

| Параметр | Значение |
|---|---|
| Коммитов в ветке (по GitHub API) | 23 |
| Java-файлов | 53 |
| Строк Java | 4 324 |
| Пакетов | 9 |
| Интеграций с модами | 18 (+ Crafting/Chest/Furnace как «ванильные») |
| Исследователей рецептов | 3 |
| Внешних jar в `libs/` | 24 (≈ 99 МБ) |
| Размер `.git` | ≈ 89 МБ |
| Тесты / CI / линтеры | отсутствуют |
| Тег для 2.9.2 | отсутствует (последний — `UniDict-1.7.10-2.9.1`) |

**Важно про историю:** локальный клон shallow (1 коммит), поэтому эволюция кода диффами не анализировалась — только снимок состояния. Метаданные ветки (23 коммита, теги, соседние ветки `1.9.4`…`1.12.2`) получены через GitHub API.

---

## 1. Краткий вывод (TL;DR)

Ветка — это **зрелый по замыслу, но технически хрупкий** server-side мод-«унификатор» Ore Dictionary для 1.7.10: 4.3 тыс. строк, аккуратная слоистая структура, свой мини-DI, модульная система стадий загрузки и 18 ад-хок интеграций.

Главные проблемы:

1. **Проект в текущем виде не собирается**: в `build.gradle` пустой блок `dependencies`, при этом код импортирует пакеты IC2, Mekanism, Forestry, TE, IE, AE2 и др. из `libs/` (24 jar-файла лежат в репозитории, но не подключены).
2. **Пять дефектов уровня «портит данные/падает»**: 32-битная маска видов (`1 << n`), нарушение контракта `Comparator` с побочным эффектом в `compare()`, аддитивные ключи рецептов (потеря рецептов), отсутствие `shutdown()` у пула потоков + гонка при `parallelStream`-сортировке, инвертированная проверка `isAssignableFrom` при поиске модулей.
3. **Конфиг читается в статическом инициализаторе**, а миграция версии реализована как `delete()` уже загруженного файла — миграция не работает.
4. **Широкое использование reflection в приватные поля чужих модов** (28 обращений) — главный источник «тихих» отказов: при несовпадении версии мода `getField` возвращает `null`, и код молча выходит, оставляя рецепты неисправленными.
5. **Нет ни одного теста**, ошибки в 36 `catch`-блоках в основном логируются и проглатываются; при этом мод переписывает глобальные реестры рецептов — цена ошибки высокая.

Оценка: архитектура — **7/10**, качество реализации — **5/10**, готовность к сборке и поддержке — **2/10**.

---

## 2. Что делает мод и как это устроено

UniDict приводит «одинаковые» предметы из разных модов к одному «главному» предмету: чистит Ore Dictionary, переписывает входы/выходы рецептов, скрывает дубликаты в NEI и добавляет рецепты сжатия (9 мелких → 1 крупный).

### 2.1. Модель данных

```
OreDictionary (name, [ItemStack...])
        │  (reflection в приватные поля)
        ▼
UniOreDictionary            — снимок name ↔ id ↔ List<ItemStack>, поиск по regex/ItemStack
        │
        ▼
Resource («Iron», «Copper», …)          — именованный ресурс
  └── children: bitmask (long) видов     — «ore», «dust», «ingot», «block» …
        └── UniResourceContainer         — конкретный ore-dict entry («ingotIron»)
              └── entries: List<ItemStack> (живой список OreDictionary)
              └── mainEntryItem/meta      — «эталонный» предмет
        │
        ▼
ResourceHandler — hash(ItemStack) → UniAttributes(Resource, Container)
        │
        ▼
Интеграции: getMainItemStack(stack) → эталон, перезапись рецептов
```

Ключевые приёмы:

* **«Главный» предмет** = первый элемент списка Ore Dictionary после сортировки по владельцу мода (`ownerOfEveryThing` / `ownerOfEvery<Kind>`).
* **Сортировка делается на живых списках Ore Dictionary** (`idToStackUn`), т.е. мод меняет глобальное состояние игры, а не свою копию.
* **Признак «ничего не изменилось»** — сравнение ссылок (`correctOutput == recipe.getOutput()`), что работает только потому, что `getMainItemStack` возвращает тот же объект, если маппинга нет.

### 2.2. Жизненный цикл

```
preInit      Config.init(); поиск модулей через ASMDataTable; UniResourceHandler.preInit()
             └─ TCon: removeFromElsewhere("oreberry…"), tconComesFirst=false
init         createResources(): regex-обход Ore Dictionary → виды → Resource → фильтр metalsToUnify
postInit     updateEntries(): сортировка списков, выбор main entry, NEI-hide, keepOneEntry,
             заполнение ResourceHandler, rebakeMap(), применение resourceBlackList
             затем ModuleHandler.startModules(POST_INIT) — 17 интеграций
loadComplete ModuleHandler.startModules(LOAD_COMPLETE) — TE (спец. стадия), затем
             SpecificKindItemStackComparator.nullify(); dependencies = null
```

### 2.3. Карта пакетов

| Пакет | Файлов | LOC | Роль |
|---|---|---|---|
| `wanion.unidict` | 5 | 612 | точка входа, `Config`, `UniOreDictionary`, `MetaItem`, `LoadStage` |
| `wanion.unidict.resource` | 5 | 688 | `Resource`, `UniResourceContainer`, `ResourceHandler`, `UniAttributes`, `UniResourceHandler` |
| `wanion.unidict.integration` | 20 | 1 527 | 18 интеграций + `AbstractIntegrationThread` + `IntegrationModule` |
| `wanion.unidict.recipe` | 4 | 518 | `IRecipeResearcher` + 3 реализации (Vanilla/Forge/IC2) |
| `wanion.unidict.common` | 6 | 351 | DI-контейнер, `Util` (reflection), компараторы, `FixedSizeList` |
| `wanion.unidict.api` (+helper) | 6 | 290 | публичный API + 5 helper-классов для сторонних модов |
| `wanion.unidict.helper` | 3 | 150 | `RecipeHelper`, `ResourceHelper`, `NEIHelper` |
| `wanion.unidict.module` | 4 | 188 | модули, менеджер стадий, пул потоков |

### 2.4. Интеграции

| Интеграция | Что переписывает | Reflection |
|---|---|---|
| Crafting | `CraftingManager` — дедуп и пересборка shaped/shapeless | — |
| Furnace | `FurnaceRecipes` (+ режим `inputReplacement`) | — |
| Chest | `ChestGenHooks.chestInfo` | ✔ |
| IC2 | `Recipes.centrifuge/metalformer/blastfurnace/compressor/macerator` | — |
| IE | arc/blast/crusher/metal press | — |
| Mekanism | crusher, enrichment chamber, metallurgic infuser | — |
| TE (`LOAD_COMPLETE`) | furnace/pulverizer/smelter managers | ✔ |
| Forestry | carpenter-рецепты, ящики (crates), бронза | ✔ |
| EnderIO | alloy smelter, sag mill, `OreDictionaryPreferences` | ✔ |
| AE2 | grindstone | — |
| Railcraft | blast furnace | ✔ |
| NuclearCraft | crusher / electric crusher | ✔ |
| Magneticraft | crusher/grinder/sifter | — |
| Hydraulicraft | crusher/washer + пересчёт выходов (ore→chunk=1, chunk→dust=2) | — |
| Foundry | alloy furnace, atomizer, casting | — |
| FSP / Electrical Age / AbyssalCraft | паровые/электрические/трансмутационные рецепты | — |

Плюсы: единый интерфейс `AbstractIntegrationThread`, регистрация по стадиям, у каждого модуля свой `try/catch` и человекочитаемое сообщение в лог.
Минусы: логика «исправить рецепты» продублирована 18 раз почти без общих абстракций; каждая интеграция — отдельный набор знаний о приватных полях конкретной версии мода.

---

## 3. Сборка, воспроизводимость, релиз-инженерия

### 3.1. Блокер: зависимости не подключены

`build.gradle` содержит **пустой** блок:

```groovy
dependencies {
    // you may put jars on which you depend on in ./libs
    // ...
}
```

При этом код импортирует `ic2.core.AdvRecipe`, `mekanism.common.recipe.RecipeHandler`, `forestry.core.recipes.ShapedRecipeCustom`, `cofh.thermalexpansion.util.crafting.*`, `blusunrize.immersiveengineering.api.*`, `appeng.api.*`, `crazypants.enderio.*`, `nc.crafting.*`, `mods.railcraft.*` и т.д.

Вывод: **`./gradlew build` на чистом клоне упадёт** на сотнях `package does not exist`. Минимум нужно:

```groovy
dependencies {
    compile fileTree(dir: 'libs', include: ['*.jar'])
}
```

(а лучше — `deobfCompile`/`compileOnly` с Maven-координатами и без бинарников в git).

### 3.2. Остальная инфраструктура сборки

* **Gradle 2.0** (`gradle-wrapper.properties`) + `ForgeGradle:1.2-SNAPSHOT` из `http://files.minecraftforge.net/maven` — HTTP-репозиторий, сегодня фактически нерабочий; Gradle 2.0 не запустится на современных JDK (нужен JDK 8). Сборка **не воспроизводима** без ручной археологии.
* Нет `settings.gradle`, нет `gradle.properties`, нет lock-файлов, нет CI-конфигурации.
* `processResources` подставляет только `${mcversion}`; версия в `mcmod.info` захардкожена `2.9.2`, `build.gradle` — `1.7.10-2.9.2`, `Reference.MOD_VERSION` — `1.7.10-2.9.2`. **Три источника истины**, рассинхронизация гарантирована.
* Нет `manifest`-атрибутов, нет `jar`-задачи с `FMLAT`/access transformer — весь доступ к приватным полям идёт через reflection в рантайме (см. §5).
* **`libs/` (≈99 МБ, 24 сторонних jar) закоммичены в git** — раздувание репозитория и правовые риски (перераспространение модов без явного разрешения). Это же и причина того, что `.git` весит 89 МБ.
* `README.md` — две строки, документации по 30+ опциям конфига нет (ср. issue #200 «More documentation for configs»).

---

## 4. Дефекты и риски

Уровни: **P0** — ломает сборку/данные, **P1** — заметный баг или нестабильность, **P2** — латентный дефект/долг.

### P0

#### 4.1. Битая сборка (см. §3.1)
`build.gradle:27-45` — нет зависимостей при 20+ внешних пакетах.

#### 4.2. 32-битная маска видов
`Resource.java:197, 206`:

```java
final int kind = 1 << totalKindsRegistered++;
```

* `kind` объявлен `long`, но сдвиг выполняется в `int`: после 31-го вида значение уходит в знаковый бит, после 32-го — `1 << 32 == 1`, т.е. **вид получает уже занятый бит**.
* Виды регистрируются из `Config.childrenOfMetals` (9 по умолчанию) **плюс** все найденные виды Ore Dictionary (`allTheKinds`); в крупной сборке их легко больше 31 → ресурсы начинают «склеиваться» и перезаписывать друг друга в `TLongObjectHashMap`.
* Фикс: `1L << totalKindsRegistered++` + явная проверка `totalKindsRegistered < Long.SIZE` с внятной ошибкой.

Дополнительно `UniResourceHandler.java:64-66` суммирует биты (`childrenOfMetals += …`) вместо `|=` — при повторе имени даёт перенос в следующий бит.

#### 4.3. Нарушен контракт `Comparator`
`Util.java:33` и `SpecificKindItemStackComparator.java:52`:

```java
return getIndex(stack1ModName) < getIndex(itemStack2) ? -1 : 0;
```

* Компаратор **никогда не возвращает положительное значение** → не антисимметричен (`compare(a,b) == 0`, но `compare(b,a) == -1`). Для `Collections.sort` на JDK 7+ (TimSort) это прямой путь к `IllegalArgumentException: Comparison method violates its general contract!` — падение на этапе `postInit`.
* Внутри `compare()` есть **побочный эффект**: `ResourceHandler.addToKeepOneEntryModBlackSet(itemStack1)` пишет в обычный `HashSet`. Компаратор вызывается в том числе из `parallelStream`-сортировки (`UniResourceHandler.java:157`), т.е. **параллельная мутация несинхронизированной `HashSet`** — потеря записей/порча таблицы.
* Фикс: `Integer.compare`/`Long.compare` по индексу владельца, побочный эффект вынести в отдельный проход до сортировки, `keepOneEntryBlackSet` — в потокобезопасный set или заполнять однопоточно.

#### 4.4. Аддитивные ключи рецептов → потеря рецептов
`VanillaRecipeResearcher.java:38,49`, `ForgeRecipeResearcher.java:39,50`, `IC2RecipeResearcher.java:54,80`:

```java
recipeKeys.sort();
for (...) recipeKey += 31 * recipeKeysIterator.next();
```

* Ключ — **сумма** (порядконезависимая, 32-битная). Разные наборы входов легко дают одинаковую сумму → коллизия.
* `CraftingIntegration.java:73-110` группирует рецепты по `(контейнер выхода, recipeKey)` и **оставляет ровно один** рецепт из группы, остальные удаляет из `CraftingManager`. Коллизия ⇒ **молчаливая потеря рабочих рецептов**, а не «дедупликация».
* Комментарии в истории («try to decrease the likely of recipe key collision») подтверждают, что проблема известна и не решена.
* Фикс: 64-битный хеш от отсортированной последовательности (FNV/полиномиальный), а лучше — сравнение полной сигнатуры входов перед объединением; `0` не использовать как «нет ключа».

#### 4.5. Пул потоков: утечка и незащищённый параллелизм
`AbstractModule.java:41-58`:

```java
final ExecutorService moduleThreadExecutor = Executors.newFixedThreadPool(availableProcessors());
...
final List<Future<String>> futureOfThreads = moduleThreadExecutor.invokeAll(threadList);
```

* `shutdown()` отсутствует, потоки **не daemon** → после `postInit`/`loadComplete` живёт N бездействующих потоков; в теории это мешает завершению JVM, на практике — утечка на каждый вызов стадии.
* Интеграции исполняются параллельно и мутируют **глобальные реестры** (`CraftingManager.getRecipeList()`, `FurnaceRecipes`, списки TE/IE/Mekanism/Railcraft и т.д.) без синхронизации. Формально наборы данных у модов разные, но границы не проверяются, а через `@UniDict.Module` сторонний мод может добавить свою стадию в тот же пул.
* `postInit` параллельно сортирует живые списки Ore Dictionary и параллельно пишет в `HashSet` (см. 4.3).
* Фикс: `try { … } finally { pool.shutdown(); }`, daemon-фабрика потоков, либо **последовательное** исполнение интеграций (они и так читают/пишут глобальные структуры игры).

#### 4.6. Инвертированная проверка при сканировании модулей
`UniDict.java:111-121`:

```java
final Set<ASMDataTable.ASMData> modules = asmDataTable.getAll("wanion.unidict.UniDict$Module");
...
if (mayBeAModule.getSuperclass().isAssignableFrom(AbstractModule.class))
```

* Должно быть `AbstractModule.class.isAssignableFrom(mayBeAModule)` (и лучше `isAnnotationPresent`, а не только ASM-скан). В текущем виде проходит только класс, чей **прямой суперкласс** — сам `AbstractModule`; наследники второго уровня и любые расширения отсекаются.
* Дополнительно: аннотация `@UniDict.Module` **не используется ни в одном классе репозитория** — механизм мёртв, `IntegrationModule` добавляется вручную.

### P1

#### 4.7. Конфиг: статическая инициализация и неработающая миграция
`Config.java:31, 33-79, 83-121`:

* Все опции читаются в **статических инициализаторах** `Config`. Любое исключение при парсинге `.cfg` превращается в `ExceptionInInitializerError`, который `try/catch` внутри `init()` уже не поймает (инициализация класса происходит раньше).
* Миграция версии: `if (!defined.equals(loaded)) config.getConfigFile().delete();` — удаляется файл, но объект `Configuration` уже держит старые значения; `config.save()` затем **возвращает старые значения обратно**. Смена версии не сбрасывает конфиг.
* Фикс: читать конфиг в `init()` в обычные (не `final`) поля; при несовпадении версии — закрыть/пересоздать `Configuration` и загрузить заново.

#### 4.8. Off-by-one в проверке id Ore Dictionary
`UniOreDictionary.java:155`:

```java
return oreDictId != null && oreDictId <= idToStack.size();
```

id — 0-based индекс, поэтому корректно `<`. При `id == size` следующий `idToStack.get(id)` даёт `IndexOutOfBoundsException`.

#### 4.9. Мёртвый и неверный код в `UniOreDictionary`
* `get(Collection<String>)` (`:90-95`) создаёт пустой `HashSet`, в лямбде **ничего не добавляет** и возвращает пустой набор — метод-ловушка.
* `getFirstEntry` (`:78-83`) проверяет `!oreDictName.isEmpty()` вместо `!oreList.isEmpty()` → `IndexOutOfBoundsException: Index: 0, Size: 0`, если entry зарегистрирован, но список пуст. По симптому совпадает с issue #195 (`IE Integration: IndexOutOfBoundsException: Index: 0, Size: 0`) — там срабатывает `IEIntegration.java:83`.
* `getUn(String)` (`:73-76`) не проверяет id → NPE при отсутствующем имени.
* `get(final ItemStack)` (`:98-104`) берёт `stackToId.get(thingId).get(0)` без проверки на пустой список.

#### 4.10. Regex собирается из имён Ore Dictionary без экранирования
`UniResourceHandler.java:98-106`: имена ресурсов подставляются в `Pattern.compile("(" + join("|") + ")$")`. Ore-имена приходят от сторонних модов; символы `(`, `)`, `[`, `\`, `$` в них дают `PatternSyntaxException` и падение инициализации. Нужен `Pattern.quote`.

#### 4.11. `getHashes()` может быть `null`
`UniResourceContainer.java:78` заполняет `hashes` **только если `sort == true`**; `ResourceHandler.java:140` итерирует `container.getHashes()` без проверки. Сейчас спасает инвариант «все контейнеры в `resourceMap` сортируются», но он нигде не выражен и ломается при добавлении нового пути создания `Resource`. Нужен либо `hashes` по умолчанию, либо проверка.

#### 4.12. `loadComplete` обнуляет DI-контейнер
`UniDict.java:99`: `dependencies = null`. После `FMLLoadCompleteEvent` любой вызов `UniDict.getAPI()` / `getResourceHandler()` из стороннего мода даёт NPE (а API позиционируется как публичный — `api/UniDictAPI`, `api/helper/*`). Либо deprecate/закрывать API осознанно, либо оставить контейнер живым (память мизерная).

#### 4.13. Протокол «изменилось/не изменилось» по ссылке
18 мест вида `if (correctOutput == recipe.getOutput()) continue;` (AE2:47, EnderIO:62, IE:56, Railcraft:47, TE:59, Foundry, …). Это работает только потому, что `ResourceHandler.getMainItemStack` возвращает **тот же объект**, если маппинга нет (`ResourceHandler.java:89-93`). Любая правка (например, копирование стека) ломает всю логику «нужно ли переписывать рецепт» — причём молча: рецепты начнут дублироваться. Кроме того `getMainItemStack` создаёт `new ItemStack(..., thing.stackSize)`; при `stackSize == 0` получится некорректный стек.

#### 4.14. Forestry: потерянные фигурные скобки
`ForestryIntegration.java:60-63`:

```java
if (resourceHandler.containerExists("ingotBronze"))
    bronzeThings();
    createCratesDefault();                                   // выполняется всегда
    ForestryUniHelper.registerCratesAndCreateRecipes(...);   // выполняется всегда
```

Отступ говорит об обратном — классическая ошибка `if` без блока; поведение зависит от того, что задумывалось. Плюс `populateThingsToRemove()` вызывается из конструктора и дёргает `GameData.getItemRegistry().getRaw("Forestry:crated…")` — при отсутствии предмета вернётся `null` (обрабатывается), но привязка к именам реестра хрупкая.

#### 4.15. `MetaItem.toItemStack` неверная маска
`MetaItem.java:53-56`: `metaItemKey ^ (metaItemKey & 65536)` обнуляет **бит 16**, который является младшим битом поля `damage + 1`, т.е. портит meta у чётных damage. Должно быть `metaItemKey & 0xFFFF`. Метод сейчас нигде не используется — мёртвый код с багом (кандидат на удаление или фикс + тест).

#### 4.16. `Config` читается из нескольких потоков
`Config.getOwnerOfEveryKindMap(kind)` вызывается из компараторов (`SpecificKindItemStackComparator`), т.е. потенциально из параллельных сортировок, и каждый раз делает `config.getStringList(...)`. `Configuration` Forge не потокобезопасен. Кэш по `kind` (обычно их десятки) устранил бы и гонку, и лишние обращения к диску/пропертям.

### P2 (долг и стиль)

| # | Место | Проблема |
|---|---|---|
| 4.17 | `ResourceHelper.java:4-9` | заголовок «Mozilla Public License, v. 1.1» и ссылка `/MPL/1.1/`, хотя весь проект — MPL 2.0 |
| 4.18 | 15 мест | `e.printStackTrace()` вместо логгера; в `Dependencies`/`Util` ошибки печатаются в stderr и теряются |
| 4.19 | `FixedSizeList` | нарушает контракт `List`: `add(index, e)` перезаписывает без сдвига и не увеличивает `size`; `get(index)` возвращает `null` вместо `IndexOutOfBoundsException`; `remove` делает `modCount++`. Используется как «буфер фиксированной ёмкости», но опубликован `public` |
| 4.20 | `//`-стиль | `new Double(size * 1.3)` (IE, Railcraft), устаревший `WordUtils`, `new Integer` |
| 4.21 | `UniResourceContainer` | поле `entries` дублирует `getEntries()` (живой список), `initialSize`/`id` — без комментариев; `getMainEntry()` до `updateEntries()` даёт NPE |
| 4.22 | имена | `keepOneEntryBlackSet` по факту — **white**list исключений («оставить эти моды»), `hideInNEIBlackSet` — наоборот, «не скрывать» |
| 4.23 | магические числа | `65536`, `31`, `1.3`, `0x3`-индексация сетки 3×3 |
| 4.24 | `UniDictAPI` | публичное поле `resources` и live-коллекции; `@Nonnull` не проверяется |
| 4.25 | `LoadStage.getStage` | сравнение `loadStage.stage == stage` (Class identity) — корректно, но `null`-возврат не документирован |
| 4.26 | форматирование | смешение табов и пробелов (`NuclearCraftIntegration`, `IC2RecipeResearcher`), разъезжающиеся отступы (`MekanismIntegration`) |
| 4.27 | `VanillaRecipeResearcher.getNewShapedRecipe` | индекс `x*3+y` при обходе `x<width, y<height` — требует проверки на рецептах не 3×3 (нужен тест) |
| 4.28 | мертвечина | `UniDict.instance`, `IDependence`, `MetaItem.toItemStack`, `UniOreDictionary.getName(Integer)`, `FixedSizeList`-конструктор из коллекции |

---

## 5. Совместимость и «экосистемные» риски

1. **Reflection в приватные поля чужих модов (28 обращений)** — `OreDictionary.nameToId/idToStack/idToStackUn/stackToId`, `ChestGenHooks.chestInfo`, `FurnaceManager.recipeMap`, `PulverizerManager.recipeMap`, `SmelterManager.recipeMap`, `NCRecipeHelper.recipeList`, `CraftingManager`-обход и др.
   Поведение при несовпадении версии мода: `Util.getField` ловит исключение, печатает стек и возвращает `null`; интеграция молча завершается «успешно» (`return threadName + "…"`). Итог — рецепты остаются неунифицированными, а в логах только `printStackTrace`.
   Рекомендация: логировать на уровне `ERROR` с именем интеграции и версией мода; по возможности — публичные API (`MetalPressRecipe.recipeList`, `AEApi`, `Recipes.*` уже используются там, где есть).
2. **Порядок загрузки**: `dependencies = "after:*"` — мод грузится после всех; правильно для задачи, но увеличивает время старта и зависимость от порядка чужих `init`.
3. **`@NetworkCheckHandler`** (`UniDict.java:124-128`) требует **точного совпадения версии и наличия мода на обеих сторонах**; клиент без UniDict к серверу не подключится. Для мода, который в основном правит серверные реестры, это спорное решение (стоит `return true` для `Side.SERVER` или смягчить проверку).
4. **NEI/скрытие предметов** выполняется на сервере в `postInit` (`NEIHelper.hide` → `codechicken.nei.api.API`). На выделенном сервере классы NEI отсутствуют; сейчас спасает только то, что `autoHideInNEI` включается при `isModLoaded("NotEnoughItems")`, но прямая ссылка на `codechicken.nei` в общем коде — риск `NoClassDefFoundError` при нестандартной сборке.
5. **1.7.10 EOL**: инфраструктура (Gradle 2.0, ForgeGradle 1.2, HTTP-maven) деградировала; поддержка требует либо вендоринга toolchain, либо перехода на GTNH-форк ForgeGradle.

---

## 6. Наблюдаемость и отладка

Плюсы: у каждой стадии есть тайминг (`All N Integrations took X ms at load stage …`), у каждой интеграции — осмысленное сообщение, есть `kindDebugMode` с выгрузкой списка видов в `logs/kindDebugLog.txt`.

Минусы:
* ошибка внутри интеграции не меняет итоговое сообщение об успехе;
* нет счётчиков «сколько рецептов удалено/добавлено/пропущено» — а именно это нужно для диагностики «UniDict не убрал рецепт» (ср. issues #206, #193, #204);
* `printStackTrace` вместо структурного лога (15 мест);
* нет режима «dry-run» (только логировать планируемые изменения).

---

## 7. Приоритизированный план работ

### P0 — без этого ветка не считается рабочей
1. `build.gradle`: `compile fileTree(dir: 'libs', include: ['*.jar'])` (или maven-координаты), поднять/зафиксировать ForgeGradle, проверить сборку на JDK 8.
2. `Resource.java`: `1L << …` + guard; `childrenOfMetals |= …`.
3. Компараторы: `Long.compare(...)` без побочных эффектов; заполнение black-set отдельным проходом.
4. Ключи рецептов: 64-битный полиномиальный хеш + проверка равенства сигнатур; убрать «0 = нет ключа».
5. `AbstractModule.start`: `try/finally { pool.shutdown(); }`, daemon-потоки или последовательный режим.
6. `UniDict.searchForModules`: `AbstractModule.class.isAssignableFrom(...)` (или удалить мёртвый механизм).

### P1 — корректность и стабильность
7. `Config`: инициализация в `init()`, корректная миграция (пересоздание `Configuration`), кэш `ownerOfEvery*`.
8. `UniOreDictionary`: `checkId` → `<`; убрать/починить `get(Collection)`, `getFirstEntry`, `getUn(String)`.
9. `Pattern.quote` для имён ресурсов.
10. Гарантировать `hashes` (или проверять `null`).
11. Forestry: фигурные скобки; явная логика «есть ли бронза».
12. Зафиксировать и задокументировать контракт «`getMainItemStack` возвращает тот же объект, если маппинга нет» — или заменить на явный `boolean changed`.
13. Не обнулять `dependencies` в `loadComplete` (или сделать API «до-load-complete» с явной ошибкой).

### P2 — качество и поддержка
14. Логирование: везде `logger`, уровни, счётчики изменений, `dry-run`.
15. Тесты: `MetaItem` (hash/roundtrip), `Resource` (битовые маски, `getResources`), `RecipeHelper.rawShapeToShape`, `UniOreDictionary`-обёртки на моках; интеграционные smoke-тесты на `CraftingManager`.
16. CI: сборка + `checkstyle`/`spotless` (2 пробела, единый стиль), запрет `printStackTrace`.
17. Релиз-инженерия: один источник версии (`gradle.properties` → `Reference` генерируется/`mcmod.info` через `expand`), тег на 2.9.2, README с описанием 30+ опций.
18. Убрать `libs/` из git (артефакты в release/CI-кэш), уменьшить `.git` в 10+ раз.
19. API: `UniDictAPI` — неизменяемые представления, `Optional`/`null`-контракты, javadoc.

---

## 8. Что проверено и как (методика)

* `git log/status/branch -a`, сравнение `HEAD` с `origin/1.7.10` — совпадают; рабочее дерево чистое.
* Полный обход 53 Java-файлов (4 324 строки) и `build.gradle`, `mcmod.info`, `gradle-wrapper.properties`, `.gitignore`.
* Метрики: `wc -l` по файлам/пакетам, `du -sh`, `grep` по `synchronized|volatile|Atomic|shutdown`, `printStackTrace`, `Util.getField`, `1 <<`, `+= 31 *`, `isAssignableFrom`, `<= idToStack.size()`, `dependencies = null`.
* GitHub API: описание репозитория (форк `WanionCane/UniDict`), список ветвей/тегов, 23 коммита в ветке, issue #195 (IOOBE в IE-интеграции) и #196 (рецепты без унифицируемого выхода) — использованы как подтверждение найденных закономерностей, а не как источник фактов о коде ветки.
* **Ограничения:** в песочнице нет JDK, а `files.minecraftforge.net` недоступен → фактическая сборка и запуск не выполнялись; вывод о неработоспособности сборки сделан статически (пустой `dependencies` vs. 20+ внешних пакетов). Локальный клон shallow — история изменений по диффам не анализировалась. Рантайм-дефекты (гонки, коллизии ключей) выведены из кода, а не воспроизведены.

---

## 9. Резюме

Ветка `1.7.10` — это законченный по функциональности, но «замороженный в 2016» мод: продуманная доменная модель (ресурсы → виды → контейнеры → эталонные стеки) и грамотное разделение на стадии загрузки сочетаются с шестью P0-дефектами, неработающей сборкой и полным отсутствием тестов. Наибольшую ценность при реанимации дадут: подключение зависимостей, исправление битовой маски видов и компаратора, замена аддитивных ключей рецептов на хеш с проверкой сигнатуры, корректное завершение пула потоков и жизненный цикл конфига. Всё остальное — управляемый технический долг.
