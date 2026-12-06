#!/usr/bin/env bash
#
# Генерирует Markdown-описание релиза для GitHub Release:
#   * шапка со ссылками на ветку/коммит/предыдущую сборку;
#   * таблица всех коммитов с кликабельными ссылками на страницы коммитов;
#   * статистика по каждому коммиту (сколько файлов затронуто, +/-, -);
#   * список самых «тяжёлых» изменённых файлов со ссылками на blob конкретного коммита;
#   * ссылка на полный diff между предыдущей и текущей сборкой.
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
# Ищем последний тег сборки этой же ветки. Если он указывает ровно на текущий
# коммит (перезапуск workflow), берём тег перед ним.
previous_tag() {
    local pattern="build-${SLUG}-*" t
    if t="$(git describe --tags --abbrev=0 --match "$pattern" HEAD 2>/dev/null)"; then
        if [ "$(git rev-parse "$t^{commit}")" = "$(git rev-parse HEAD)" ]; then
            t="$(git describe --tags --abbrev=0 --match "$pattern" "${t}^" 2>/dev/null || true)"
        fi
    else
        t=""
    fi
    printf '%s' "$t"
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
    subject="${subject//|/\\|}"
    subject="${subject:-_(без описания)_}"

    read -r files add del <<EOF
$(git show --numstat --format='' "$csha" \
    | awk -F'\t' '$1 ~ /^[0-9]+$/ && $2 ~ /^[0-9]+$/ {f++; a+=$1; d+=$2} END {printf "%d %d %d", f, a, d}')
EOF

    printf '| %d | [%s](%s/commit/%s) | %s | %s | %s | %s | +%s / −%s |\n' \
        "$n" "$cshort" "$repo_url" "$csha" "$subject" "$author" "$date" \
        "${files:-0}" "${add:-0}" "${del:-0}" >>"$ROWS"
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
{
    printf '# UniDict — сборка `%s`\n\n' "$TAG"

    printf '| Параметр | Значение |\n|---|---|\n'
    printf '| Ветка | [`%s`](%s/tree/%s) |\n' "$BRANCH" "$repo_url" "$BRANCH"
    printf '| Коммит | [`%s`](%s/commit/%s) — %s |\n' "$SHORT" "$repo_url" "$SHA" \
        "$(git show -s --format='%s' "$SHA" | sed 's/|/\\|/g')"
    printf '| Дата сборки | %s |\n' "$NOW"
    if [ -n "${MOD_VERSION:-}" ]; then
        printf '| Версия мода | %s |\n' "$MOD_VERSION"
    fi
    if [ -n "$PREV" ]; then
        printf '| Предыдущая сборка | [`%s`](%s/releases/tag/%s) |\n' "$PREV" "$repo_url" "$PREV"
    else
        printf '| Предыдущая сборка | — (первая сборка ветки) |\n'
    fi
    printf '| Диапазон | %s |\n' "$RANGE_TITLE"
    printf '| Коммитов | %s |\n' "$COMMIT_COUNT"
    printf '| Файлов / строк | %s / +%s / −%s |\n\n' "${TOTAL_FILES:-0}" "${TOTAL_ADD:-0}" "${TOTAL_DEL:-0}"

    printf '## Что изменилось\n\n'
    if [ "$COMMIT_COUNT" -gt 0 ]; then
        printf '| # | Коммит | Описание изменения | Автор | Дата | Файлов | Строки |\n'
        printf '|---:|---|---|---|---|---:|---|\n'
        cat "$ROWS"
        printf '\nКаждый хеш — ссылка на страницу коммита с полным diff.\n\n'
    else
        printf '_Новых коммитов с прошлой сборки нет — пересборка того же кода._\n\n'
    fi

    if [ -s "$FILE_ROWS" ]; then
        printf '## Затронутые файлы (топ-25 по объёму изменений)\n\n'
        cat "$FILE_ROWS"
        printf '\n_Файлы `libs/*.jar` и бинарные файлы не перечислены._\n\n'
    fi

    printf '## Ссылки\n\n'
    if [ -n "$PREV" ]; then
        printf -- '- Полный diff: [%s...%s](%s/compare/%s...%s)\n' "$PREV" "$SHORT" "$repo_url" "$PREV" "$SHA"
    else
        printf -- '- Полный diff: [вся история до %s](%s/commits/%s)\n' "$SHORT" "$repo_url" "$BRANCH"
    fi
    printf -- '- Исходники на этом коммите: [%s](%s/tree/%s)\n' "$SHORT" "$repo_url" "$SHA"
    if [ -n "${GITHUB_RUN_ID:-}" ]; then
        printf -- '- Лог сборки: [run #%s](%s/actions/runs/%s)\n' "$GITHUB_RUN_ID" "$repo_url" "$GITHUB_RUN_ID"
    fi
    printf '\n---\n\n_Сборка и описание сгенерированы автоматически (GitHub Actions, `%s`)._\n' "$TAG"
} >"$OUT"

printf 'Release notes: %s (%s коммитов, %s файлов)\n' "$OUT" "$COMMIT_COUNT" "${TOTAL_FILES:-0}"
