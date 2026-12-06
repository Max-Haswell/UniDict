# Автоматические релизные сборки

На каждый push в любую ветку GitHub Actions собирает мод и публикует **GitHub Release** с автоматически сгенерированным описанием: таблицей коммитов с кликабельными ссылками, статистикой по каждому измене­нию и ссылкой на полный diff.

Файлы:

| Файл | Назначение |
|---|---|
| `.github/workflows/release.yml` | пайплайн: checkout → JDK 8 → кэш → `gradlew build` → артефакт → заметки → релиз |
| `.github/scripts/generate-release-notes.sh` | генератор Markdown-описания из `git log` (без сети, только git) |
| `gradle.properties` | память для Gradle/ForgeGradle, отключение демона |
| `gradle/wrapper/…` | Gradle 5.6.4 — минимальная версия для форка ForgeGradle 1.2 |
| `build.gradle` | подключены `libs/*.jar` (без этого проект не компилируется), Forge-репозиторий переведён на HTTPS |

---

## 1. Что происходит на каждый push

```
push в любую ветку
   │
   ├─ checkout (fetch-depth: 0)  — вся история и теги нужны для changelog
   ├─ JDK 8 (temurin)            — ForgeGradle 1.2 / Gradle 2.0 работают только на 8
   ├─ кэш ~/.gradle (modules-2, minecraft, wrapper)
   ├─ ./gradlew --no-daemon --stacktrace build
   │     └─ build/libs/UniDict-1.7.10-2.9.2.jar
   ├─ upload-artifact  (хранится 90 дней)
   ├─ generate-release-notes.sh → release-notes.md
   │     ├─ предыдущий тег этой ветки → диапазон коммитов
   │     ├─ таблица: #, коммит-ссылка, сообщение, автор, дата, файлов, +/−
   │     ├─ топ-25 изменённых файлов со ссылками на blob этого коммита
   │     └─ ссылки: полный diff, дерево исходников, лог сборки
   └─ gh release create <tag> jar release-notes.md --prerelease
```

**Тег:** `build-<ветка>-<ГГГГ.ММ.ДД>-<номер запуска>`, например
`build-1.7.10-2026.12.06-17` или `build-arena-9cf3eae9-unidict-2026.12.06-3`.
Ветка в теге нужна, чтобы у каждой ветки была своя история релизов и свой «предыдущий релиз».

**Релиз:** prerelease, чтобы автоматические сборки не помечались как «Latest»
(для настоящих релизов см. §5), к нему прикладываются:
`UniDict-*.jar`, `release-notes.md`.

## 2. Как выглядит описание релиза

```markdown
# UniDict — сборка `build-1.7.10-2026.12.06-17`

| Параметр | Значение |
|---|---|
| Ветка | `1.7.10` |
| Коммит | `a1b2c3d` — Fix IC2 Recipe Researcher |
| Предыдущая сборка | `build-1.7.10-2026.12.05-16` |
| Коммитов | 3 |

## Внесённые изменения

| # | Коммит | Описание изменения | Автор | Дата | Файлов | Строки |
|---:|---|---|---|---|---:|---|
| 1 | [a1b2c3d](…/commit/a1b2c3d…) | Fix IC2 Recipe Researcher | WanionCane | 2016-09-13 | 2 | +31 / −7 |
| 2 | [d4e5f6a](…/commit/d4e5f6a…) | docs: обновить README | … | … | 1 | +4 / −0 |

## Затронутые файлы (топ-25 по объёму изменений)
- [`src/main/java/…/IC2RecipeResearcher.java`](…/blob/<sha>/…) — +31 / −7

## Ссылки
- Полный diff: `build-…-16...a1b2c3d`
- Исходники на коммите, лог сборки
```

Каждый хеш ведёт на страницу коммита (`/commit/<sha>`) — там виден полный diff и можно оставить комментарий к строкам; ссылка на файл ведёт на blob **именно этого коммита**.

## 3. Ручной запуск и отключение релиза

* Actions → **Release build** → **Run workflow**:
  * галочка «Опубликовать GitHub Release» снята — соберётся только артефакт, без тега и релиза;
  * полезно для проверки пайплайна/сборки без «мусора» в релизах.
* Полностью отключить автоматику: закомментировать блок `on.push` в
  `.github/workflows/release.yml`.

## 4. Локальная проверка описания

```bash
GITHUB_REPOSITORY=Max-Haswell/UniDict \
GITHUB_REF_NAME=1.7.10 \
GITHUB_SHA=$(git rev-parse HEAD) \
  ./.github/scripts/generate-release-notes.sh release-notes.md build-test-1
cat release-notes.md
```

Скрипт не требует сети и работает в любом клоне; если тегов `build-*` ещё нет,
он покажет всю историю ветки относительно пустого дерева.

## 5. Настоящие версии вместо build-тегов

Сейчас тег — это идентификатор сборки, а не версия мода (версия задаётся в
`build.gradle` / `Reference.MOD_VERSION` / `mcmod.info`). Если нужны релизы по
версиям, замените триггер:

```yaml
on:
  push:
    tags: ['v*']            # вместо branches
```

и в шаге «Метаданные сборки» используйте `TAG="$GITHUB_REF_NAME"`, а в
`gh release create` уберите `--prerelease --latest=false`.

## 6. Ограничения и что делать, если сборка упала

1. **Legacy-toolchain.** Gradle 5.6.4 + JDK 8 + форк ForgeGradle 1.2
   (`com.anatawa12.forge:ForgeGradle:1.2-1.1.+`) — обязательная комбинация.
   Официальный `ForgeGradle:1.2-SNAPSHOT` для сборки не годится: он качает клиент
   Minecraft по мёртвому `http://s3.amazonaws.com/Minecraft.Download/...` и падает
   с `FileNotFoundException`. Форк берёт те же файлы из launchermeta Mojang по HTTPS.
   Первый запуск скачивает и декомпилирует Minecraft 1.7.10 (5–15 минут, поэтому
   включён кэш `~/.gradle/caches/minecraft`).
2. **Резолв ForgeGradle.** Плагин берётся из `mavenCentral()`, платформа — из
   `https://maven.minecraftforge.net/`. Если динамическая версия `1.2-1.1.+`
   когда-нибудь перестанет резолвиться, зафиксируйте конкретную (например
   `1.2-1.1.3`) и уберите `changing = true`.
3. **Зависимости модов.** Компилируются `libs/*.jar` (24 файла, ~99 МБ). Если файл
   повреждён/не совпадает по API — падение будет на `compileJava`, с текстом
   «package … does not exist»; это не проблема CI.
4. **`libs/` в git.** Пока jar лежат в репозитории, checkout в CI тяжёлый (~190 МБ).
   После выноса артефактов в релизы/кэш время старта сократится в разы.
5. **Нехватка памяти.** `gradle.properties` задаёт `-Xmx3g`; раннер даёт 7 ГБ, запас есть.
6. **Релизы не создаются.** Проверьте `permissions: contents: write` (уже задано) и что
   в настройках репозитория не запрещено создание релизов GitHub Actions
   (Settings → Actions → General → Workflow permissions → Read and write).

## 7. Проверка на практике

Первый зелёный прогон (ветка `arena/9cf3eae9-unidict`): сборка ≈ 53 с вместе с
ForgeGradle, на выходе `UniDict-1.7.10-2.9.2.jar` (≈ 150 КБ), релиз
`build-arena-9cf3eae9-unidict-2026.12.06-4` с описанием на 29 коммитов.

Пайплайн дополнительно проверяет, что в jar есть `wanion/unidict/UniDict.class`
и `mcmod.info` с `"modid": "UniDict"` — иначе job падает с понятной ошибкой.

Что уже проверено автоматикой: имя артефакта не должно содержать `/`
(поэтому в артефакте только `run_number`), а тег и ветка санитизируются
в `slug` (`/`, `_`, пробел → `-`).

## 8. Почему это вообще стало возможно

До этих изменений `./gradlew build` не мог пройти: в `build.gradle` блок
`dependencies` был пуст, хотя код импортирует пакеты IC2, Mekanism, Forestry,
Thermal Expansion, Immersive Engineering, AE2 и др. Подключение `libs/*.jar` —
обязательное условие любой автоматической сборки (см. `docs/ANALYSIS-1.7.10.md`, §3).
