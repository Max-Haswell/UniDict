#!/usr/bin/env bash
#
# Генерирует Markdown-описание релиза для GitHub Release в общем стиле
# релизов Max-Haswell (NuclearCraft, IC2, IE):
#   ### Внесённые изменения
#   | # | Описание изменения | Коммит |
#   ---
#   ### Установка
#   1. ... (5 шагов под конкретный файл UniDict-v<версия>.jar)
#
# Использование:
#   generate-release-notes.sh <output.md> [tag]
#
# Переменные окружения (в GitHub Actions задаются автоматически):
#   GITHUB_REPOSITORY, GITHUB_SERVER_URL, GITHUB_REF_NAME, GITHUB_SHA, GITHUB_RUN_ID
#   RELEASE_TAG — альтернатива второму аргументу.
#
# Скрипт идемпотентен и не требует сети: только git.

set -euo pipefail

OUT="${1:?usage: generate-release-notes.sh <output.md> [tag]}"
TAG="${2:-${RELEASE_TAG:-build-local}}"

# ---------------------------------------------------------------- контекст сборки
detect_repo() {
    if [ -n "${GITHUB_REPOSITORY:-}" ]; then
        printf '%s' "$GITHUB_REPOSITORY"
        return
    fi
    git config --get remote.origin.url 2>/dev/null \
        | sed -E 's#^.*github\.com[:/]##; s#\.git$##'
}

REPO="$(detect_repo)"
SERVER="${GITHUB_SERVER_URL:-https://github.com}"
BRANCH="${GITHUB_REF_NAME:-$(git rev-parse --abbrev-ref HEAD)}"
SHA="${GITHUB_SHA:-$(git rev-parse HEAD)}"
SHORT="$(git rev-parse --short=7 "$SHA")"
NOW="$(date -u '+%Y-%m-%d %H:%M UTC')"
SLUG="$(printf '%s' "$BRANCH" | tr '/ _' '---' | tr -cd '[:alnum:].-')"

if [ -z "$REPO" ]; then
    echo "\$GITHUB_REPOSITORY не задан и remote.origin.url не похож на GitHub" >&2
    exit 1
fi

repo_url="$SERVER/$REPO"

# ------------------------------------------------------------- предыдущая сборка
# Ищем последний тег релиза (v<версия>, затем старый build-<ветка>-*).
# Если тег указывает ровно на текущий коммит (перезапуск workflow), берём тег перед ним.
previous_tag() {
    # Тег релиза теперь v<версия>; для релизов, выпущенных до перехода,
    # остаются теги build-<ветка>-<дата>-<номер> — их используем как запасной вариант.
    local pattern t
    for pattern in "v[0-9]*" "build-${SLUG}-*"; do
        if t="$(git describe --tags --abbrev=0 --match "$pattern" HEAD 2>/dev/null)"; then
            if [ "$(git rev-parse "$t^{commit}")" = "$(git rev-parse HEAD)" ]; then
                t="$(git describe --tags --abbrev=0 --match "$pattern" "${t}^" 2>/dev/null || true)"
            fi
            if [ -n "$t" ]; then
                printf '%s' "$t"
                return
            fi
        fi
    done
    printf ''
}

PREV="$(previous_tag)"

EMPTY_TREE="$(git hash-object -t tree /dev/null)"

if [ -n "$PREV" ]; then
    RANGE="${PREV}..HEAD"
    DIFF_RANGE="$RANGE"
    RANGE_TITLE="\`$PREV\` → \`$SHORT\`"
else
    RANGE="HEAD"
    DIFF_RANGE="${EMPTY_TREE}..HEAD"
    RANGE_TITLE="вся история ветки"
fi

COMMIT_COUNT="$(git rev-list --count --no-merges "$RANGE")"

# ---------------------------------------------------------------- статистика
read -r TOTAL_FILES TOTAL_ADD TOTAL_DEL <<EOF
$(git diff --numstat "$DIFF_RANGE" -- . ':(exclude)libs/**' \
    | awk -F'\t' '$1 ~ /^[0-9]+$/ && $2 ~ /^[0-9]+$/ {f++; a+=$1; d+=$2} END {printf "%d %d %d", f, a, d}')
EOF

# ---------------------------------------------------------------- строки таблицы
ROWS="$(mktemp)"
FILE_ROWS="$(mktemp)"
trap 'rm -f "$ROWS" "$FILE_ROWS"' EXIT

n=0
while IFS=$'\x1f' read -r csha cshort subject author date; do
    [ -n "${csha:-}" ] || continue
    n=$((n + 1))
    # Хвост «(+1 изменение: 2.9.70 → 2.9.71)» — служебный, в таблице релиза он не нужен.
    subject="$(printf '%s' "$subject" | sed -E 's/[[:space:]]*\(\+[0-9]+ изменение:[^)]*\)$//')"
    subject="${subject//|/\\|}"
    subject="${subject:-_(без описания)_}"

    read -r files add del <<EOF
$(git show --numstat --format='' "$csha" \
    | awk -F'\t' '$1 ~ /^[0-9]+$/ && $2 ~ /^[0-9]+$/ {f++; a+=$1; d+=$2} END {printf "%d %d %d", f, a, d}')
EOF

    # Колонки как в релизах остальных модов Max-Haswell: описание, затем коммит.
    printf '| %d | %s | [%s](%s/commit/%s) |\n' \
        "$n" "$subject" "$cshort" "$repo_url" "$csha" >>"$ROWS"
done < <(git log --reverse --no-merges --date=short \
    --pretty=tformat:'%H%x1f%h%x1f%s%x1f%an%x1f%ad' "$RANGE")

# Топ изменённых файлов (бинарники и libs/ исключены — они не читаются в diff).
while IFS=$'\t' read -r add del path; do
    [ -n "${path:-}" ] || continue
    url_path="${path// /%20}"
    printf -- '- [`%s`](%s/blob/%s/%s) — +%s / −%s\n' \
        "$path" "$repo_url" "$SHA" "$url_path" "$add" "$del" >>"$FILE_ROWS"
done < <(git diff --numstat "$DIFF_RANGE" -- . ':(exclude)libs/**' \
    | awk -F'\t' '$1 ~ /^[0-9]+$/ && $2 ~ /^[0-9]+$/ {print $1+$2"\t"$1"\t"$2"\t"$3}' \
    | sort -rn | head -25 | cut -f2-)

# ---------------------------------------------------------------- сам документ
# Формат как у релизов остальных модов (NuclearCraft, IC2, IE):
#   ### Внесённые изменения  — таблица «# | Описание изменения | Коммит»
#   ---
#   ### Установка            — нумерованные шаги под конкретный файл релиза
# Никаких SHA-шапок, статистики по файлам и списков изменённых файлов в описании нет:
# всё это есть на странице коммита и в GitHub Actions.

VERSION="${MOD_VERSION:-$(sed -n 's/^mod_version=//p' gradle.properties 2>/dev/null | head -1)}"
VERSION="${VERSION:-$(printf '%s' "$TAG" | sed -E 's/^v//')}"

{
    printf '### Внесённые изменения\n\n'
    if [ "$COMMIT_COUNT" -gt 0 ]; then
        printf '| # | Описание изменения | Коммит |\n'
        printf '| :- | :- | :- |\n'
        cat "$ROWS"
        printf '\n'
    else
        printf '_Новых коммитов с прошлой сборки нет — пересборка того же кода._\n\n'
    fi
    printf -- '---\n\n'
    printf '### Установка\n\n'
    printf '1. Установите Minecraft 1.7.10 и совместимый Forge (сборка использует Forge 10.13.4.1614).\n'
    printf '2. Поместите `UniDict-v%s.jar` в папку `mods`.\n' "$VERSION"
    printf '3. Удалите предыдущие версии UniDict из папки `mods`, если таковые имеются.\n'
    printf '4. При первом запуске появится `config/UniDict/UniDict.cfg`: задайте приоритет модов (`S:ownerOfEveryThing`) и, при необходимости, включите `B:keepOneEntry=true`.\n'
    printf '5. Необязательно: интеграции отключаются в `config/UniDict/IntegrationModule.cfg`, примеры скриптов [<ins>CraftTweaker</ins>](https://github.com/GTNewHorizons/CraftTweaker/releases) — в [examples](%s/blob/%s/examples/README.md).\n' "$repo_url" "$SHA"
    printf '\n'
} >"$OUT"

printf 'Release notes: %s (%s коммитов, %s файлов)\n' "$OUT" "$COMMIT_COUNT" "${TOTAL_FILES:-0}"
