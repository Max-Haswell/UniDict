# UniDict

[![License: MPL 2.0](https://img.shields.io/badge/License-MPL%202.0-brightgreen.svg)](https://opensource.org/licenses/MPL-2.0)
[![Release build](https://github.com/Max-Haswell/UniDict/actions/workflows/release.yml/badge.svg?branch=arena%2F9cf3eae9-unidict)](https://github.com/Max-Haswell/UniDict/actions/workflows/release.yml)
[![Latest release](https://img.shields.io/github/v/release/Max-Haswell/UniDict?include_prereleases&label=release)](https://github.com/Max-Haswell/UniDict/releases)

Мод унификации руд для Minecraft.

Играли когда-нибудь в сборку с модами и замечали, что медь, олово и другие металлы
добавляют сразу несколько модов, и все они несовместимы друг с другом? UniDict решает
эту проблему гораздо проще и быстрее, чем правка десятков страниц рецептов в JEI.

**UniDict НЕ унифицирует генерацию руды!**

## Что делает мод

* Приводит «одинаковые» предметы из разных модов к одному «главному» предмету:
  слитки, пыль, самородки, блоки, пластины, шестерни и т. д. (список ресурсов и видов
  настраивается в `config/UniDict.cfg`).
* Чистит Ore Dictionary: в каждом словарном имени остаётся один эталонный предмет,
  дубликаты скрываются в NEI (опции `keepOneEntry`, `autoHideInNEI`).
* Переписывает входы и выходы рецептов в самом моде и в интеграциях, чтобы машины
  принимали унифицированные предметы.
* Добавляет рецепты сжатия «9 мелких → 1 крупный» и обратные.
* Может удалять «нестандартные» предметы из входов машин (`inputReplacement`).

## Статус интеграций

Помимо ванили, UniDict интегрируется с популярными модами. Список для этой ветки
(**Minecraft 1.7.10**), он соответствует тому, что реально реализовано в коде:

* **Ваниль** — верстак, печь, сундуки с добычей
* **AbyssalCraft** — трансмутатор
* **Applied Energistics 2** — жернов (Grindstone)
* **Electrical Age** — дробилка, плиточный станок
* **Ender IO** — плавильня сплавов, SAG Mill, Ore Dictionary Preferences
* **Flaxbeard's Steam Power** — тигель, паровой дробитель
* **Forestry** — плотницкие рецепты и ящики (crates), бронзовые предметы
* **Foundry** — плавильня сплавов, атомайзер, литьё
* **Hydraulicraft** — дробилка, промывочная машина
* **Industrial Craft 2** — дробилка, компрессор, доменная печь, центрифуга, металлоформер
* **Immersive Engineering** — дуговая печь, доменная печь, дробилка, пресс для металла
* **Magneticraft** — дробилка, мельница, сито
* **Mekanism** — дробилка, камера обогащения, металлургический инфузор
* **NuclearCraft** — дробилка, электрическая дробилка
* **Railcraft** — доменная печь
* **Tinkers' Construct** — литьё (касты), правка поведения плавильни
* **Thermal Expansion** — печь на красном камне, пульверизатор, индукционная плавильня

> Список интеграций для более новых версий мода (1.12.2 и т. д.) отличается —
> он указан в оригинальном репозитории и на [вики](https://github.com/WanionCane/UniDict/wiki).

## API для разработчиков

UniDict — не только унификация: в нём есть Java API (`wanion.unidict.api.UniDictAPI`)
и готовые helper-классы для сторонних модов — `ForestryUniHelper`, `FoundryUniHelper`,
`FurnaceUniHelper`, `IEUniHelper`, `TConUniHelper`. Через API можно получать ресурсы
и их «эталонные» предметы, удалять рецепты литья и штампов, скрывать предметы в NEI.

Интеграции с CraftTweaker в ветке 1.7.10 нет — только Java API.

## Сборка и релизы

* Требования: **JDK 8**, Gradle Wrapper 5.6.4, ForgeGradle 1.2 (форк
  `com.anatawa12.forge:ForgeGradle`, т. к. официальный качает Minecraft с мёртвого URL).
* Все зависимости модов лежат в `libs/` и подключаются в `build.gradle`.
* Локальная сборка:

  ```bash
  ./gradlew build          # результат: build/libs/UniDict-1.7.10-2.9.2.jar
  ```

* **CI:** каждый push собирается GitHub Actions, и по нему публикуется
  GitHub Release с автоматическим описанием: таблица коммитов со ссылками,
  статистика по файлам, полный diff. Подробности — [docs/RELEASES.md](docs/RELEASES.md).
* Технический разбор кодовой базы ветки 1.7.10 — [docs/ANALYSIS-1.7.10.md](docs/ANALYSIS-1.7.10.md).
* Сравнение с `UniDict-1.12.2-3.0.10` и план переноса его возможностей — [docs/PORT-1.12.2-3.0.10.md](docs/PORT-1.12.2-3.0.10.md).

## Сообщения об ошибках и предложения

Используйте [трекер задач](https://github.com/Max-Haswell/UniDict/issues) и шаблоны
issue. В отчёте полезно указать: версию мода, версию Forge, список модов,
шаги воспроизведения и `logs/fml-client-latest.log`.

## Участие в разработке

Хотите добавить свою интеграцию, исправить баг или падение, добавить новую функцию?
Форкните репозиторий, закоммитьте изменения и откройте pull request. Изменения будут
проверены, и при отсутствии проблем попадут в следующий релиз.

## Лицензия

Проект распространяется по [Mozilla Public License 2.0](LICENSE).
Это форк оригинального [UniDict](https://github.com/WanionCane/UniDict) от WanionCane;
исходная страница мода — [CurseForge](https://minecraft.curseforge.com/projects/unidict).
