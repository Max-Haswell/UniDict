#!/usr/bin/env bash
# Обновление компиляционных зависимостей перед релизной сборкой.
#
# Что делает:
#   1. Для каждого мода ищет последнюю версию:
#        - GTNH:   maven-метаданные nexus.gtnewhorizons.com (репозиторий public;
#                  maven.gtnewhorizons.com отдаёт 525) → <Artifact>-<ver>-dev.jar;
#        - RELEASE: последний GitHub-релиз указанного репозитория → ассет по маске;
#   2. Если версия найдена и jar скачался — заменяет им старый jar в libs/;
#      если нет — остаётся закреплённая версия из libs/ (с предупреждением);
#   3. Пишет таблицу «Мод | Было | Стало | Источник» в GITHUB_STEP_SUMMARY
#      и по строке-аннотации на каждый мод (аннотации читаются через API check-runs).
#
# Скрипт никогда не валит сборку: максимум — ::warning:: и откат на libs/.
# Используется в .github/workflows/release.yml перед «Релизная сборка».

set -u

MAVEN="${GTNH_MAVEN:-https://nexus.gtnewhorizons.com/repository/public}"
G="com/github/GTNewHorizons"
SUMMARY="${GITHUB_STEP_SUMMARY:-/dev/null}"
LIBS="libs"
mkdir -p "$LIBS"

# --- артефакты maven GTNH: "артефакт:маска старых jar в libs" -------------------
GTNH_SETS="
CodeChickenCore:CodeChickenCore-*
NotEnoughItems:NotEnoughItems-*
EnderCore:EnderCore-*
EnderIO:EnderIO-*
ForestryMC:forestry_*
Railcraft:Railcraft_*
TinkersConstruct:TConstruct-*
Mantle:Mantle-*
"

# --- релизы форков: "репозиторий:маска ассета:маска старых jar (пусто = не удалять)"
RELEASE_SETS="
Max-Haswell/Industrial-Craft-2:Industrial.Craft.2-*-api.jar:industrialcraft-2-*
Max-Haswell/Immersive-Engineering:Immersive.Engineering-*-client.jar:ImmersiveEngineering-*
Max-Haswell/Nuclear-Craft:NuclearCraft-*-client.jar:NuclearCraft-*
GTNewHorizons/Applied-Energistics-2-Unofficial:appliedenergistics2-*-GTNH-dev.jar:appliedenergistics2-*
"

# --- моды без источника автообновления (только для отчёта) ----------------------
PINNED_SETS="
CoFHCore:CoFHCore-*
ThermalExpansion:ThermalExpansion-*
ThermalFoundation:ThermalFoundation-*
Mekanism:Mekanism-*
Foundry:Foundry-*
Flaxbeards-Steam-Power:FSP-*
Magneticraft:magneticraft-*
k4lib:k4lib-*
Hydraulicraft:HydCraft-*
AbyssalCraft:AbyssalCraft-*
Electrical-Age:ElectricalAge*
"

ROWS=""
note() { echo "::notice title=$1::$2"; }
warn() { echo "::warning title=$1::$2"; }
first_jar() { ls -1 $LIBS/$1 2>/dev/null | head -1; }
name_or_dash() { if [ -n "$1" ]; then basename "$1"; else echo "—"; fi; }
add_row() { ROWS="${ROWS}| $1 | $2 | $3 | $4 |"$'\n'; }

remove_old() { # $1 = маска; пустая маска — ничего не удаляем
  local pat="$1" f
  [ -z "$pat" ] && return 0
  for f in $LIBS/$pat; do
    [ -e "$f" ] && rm -f "$f"
  done
  return 0
}

updated=0
pinned=0

for pair in $GTNH_SETS; do
  art="${pair%%:*}"
  pat="${pair#*:}"
  oldname="$(name_or_dash "$(first_jar "$pat")")"

  meta="$(curl -fsSL -m 45 "$MAVEN/$G/$art/maven-metadata.xml" 2>/dev/null)"
  if [ -z "$meta" ]; then
    warn "$art" "нет maven-метаданных GTNH — используется $oldname"
    add_row "$art" "$oldname" "$oldname" "libs/ (maven GTNH недоступен)"
    pinned=$((pinned+1)); continue
  fi
  # <latest> в maven GTNH бывает устаревшим (например, у AE2 он отставал на сотни сборок),
  # поэтому версию выбираем как максимум по списку <versions>.
  ver="$(printf '%s' "$meta" | grep -o '<version>[^<]*</version>' | sed -E 's:</*version>::g' | sort -V | tail -1)"
  if [ -z "$ver" ]; then
    ver="$(printf '%s' "$meta" | sed -n 's:.*<latest>\(.*\)</latest>.*:\1:p' | head -1)"
  fi
  if [ -z "$ver" ]; then
    ver="$(printf '%s' "$meta" | sed -n 's:.*<release>\(.*\)</release>.*:\1:p' | head -1)"
  fi
  if [ -z "$ver" ]; then
    warn "$art" "в метаданных нет версии — используется $oldname"
    add_row "$art" "$oldname" "$oldname" "libs/ (версия не определена)"
    pinned=$((pinned+1)); continue
  fi

  tmp="/tmp/dep-$art-$ver-dev.jar"
  if curl -fsSL -m 300 -o "$tmp" "$MAVEN/$G/$art/$ver/$art-$ver-dev.jar" 2>/dev/null \
     && [ "$(stat -c%s "$tmp" 2>/dev/null || echo 0)" -gt 10000 ]; then
    remove_old "$pat"
    newname="$art-$ver-dev.jar"
    cp -f "$tmp" "$LIBS/$newname"
    # С CodeChickenCore 1.5.x CodeChickenLib вшит (codechicken/lib внутри jar):
    # отдельный CCL убираем, чтобы не было дублей классов.
    if [ "$art" = "CodeChickenCore" ]; then
      remove_old "CodeChickenLib-*"
      echo "GTNH: CodeChickenCore $ver содержит codechicken.lib — отдельный CodeChickenLib убран"
    fi
    note "$art" "$oldname → $newname"
    add_row "$art" "$oldname" "$newname" "maven GTNH"
    updated=$((updated+1))
  else
    warn "$art" "dev-jar $ver не скачался — используется $oldname"
    add_row "$art" "$oldname" "$oldname" "libs/ (скачивание не удалось)"
    pinned=$((pinned+1))
  fi
done

for spec in $RELEASE_SETS; do
  repo="${spec%%:*}"; rest="${spec#*:}"
  asset="${rest%%:*}"; pat="${rest#*:}"
  oldname="$(name_or_dash "$(first_jar "$pat")")"
  if [ "$oldname" = "—" ]; then
    oldname="$(name_or_dash "$(first_jar "$asset")")"
  fi

  tag="$(gh api "repos/$repo/releases/latest" --jq .tag_name 2>/dev/null)"
  if [ -z "$tag" ]; then
    warn "$repo" "нет доступного релиза — используется $oldname"
    add_row "${repo##*/}" "$oldname" "$oldname" "libs/ (релиз недоступен)"
    pinned=$((pinned+1)); continue
  fi
  rm -rf /tmp/deprel && mkdir -p /tmp/deprel
  gh release download "$tag" -R "$repo" -p "$asset" -D /tmp/deprel >/dev/null 2>&1 || true
  jar="$(ls -1 /tmp/deprel/*.jar 2>/dev/null | head -1)"
  if [ -n "$jar" ] && [ "$(stat -c%s "$jar")" -gt 10000 ]; then
    remove_old "$pat"
    newname="$(basename "$jar")"
    cp -f "$jar" "$LIBS/$newname"
    note "$repo" "$oldname → $newname (релиз $tag)"
    add_row "${repo##*/}" "$oldname" "$newname" "release $tag"
    updated=$((updated+1))
  else
    warn "$repo" "ассет $asset ($tag) не скачался — используется $oldname"
    add_row "${repo##*/}" "$oldname" "$oldname" "libs/ (ассет не скачался)"
    pinned=$((pinned+1))
  fi
done

for pair in $PINNED_SETS; do
  name="${pair%%:*}"; pat="${pair#*:}"
  j="$(first_jar "$pat")"
  add_row "$name" "$(name_or_dash "$j")" "$(name_or_dash "$j")" "нет источника автообновления"
done

echo "--- обновлено: $updated, осталось закреплённых: $pinned ---"
echo "--- итоговый classpath libs/ ---"
for f in $LIBS/*.jar; do [ -e "$f" ] && basename "$f"; done

{
  echo "### Свежие версии зависимостей (перед релизной сборкой)"
  echo
  echo "| Мод | Было | Стало | Источник |"
  echo "|---|---|---|---|"
  printf '%s' "$ROWS"
  echo
  echo "Обновлено: **$updated**, осталось на закреплённых версиях: **$pinned**."
} >> "$SUMMARY"

exit 0
