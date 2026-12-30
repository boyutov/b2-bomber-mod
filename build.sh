#!/usr/bin/env bash
# Собирает мод и кладёт его в игру:   bash build.sh
# Если папка модов другая:            bash build.sh "/путь/к/папке/mods"
# Готовый файл: build/libs/strike-wing-<версия>.jar     Ход сборки: build.log
[ -n "${BASH_VERSION:-}" ] || exec bash "$0" "$@"
set -uo pipefail
cd "$(dirname "$0")" || exit 1
mods="${1:-$HOME/.minecraft/mods}"

works() { [ -x "$1" ] && [ "$("$1" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -1)" -ge 25 ] 2>/dev/null; }
fetch() { if command -v curl >/dev/null; then curl -fL --progress-bar "$1"; else wget -q --show-progress -O - "$1"; fi; }

java=""
for candidate in .jdk/bin/java .jdk/Contents/Home/bin/java "${JAVA_HOME:-/nowhere}/bin/java" "$(command -v java || true)" /usr/lib/jvm/*/bin/java "$HOME"/.jdks/*/bin/java; do
	if works "$candidate" && [ -x "$(dirname "$(readlink -f "$candidate")")/javac" ]; then java="$(readlink -f "$candidate")"; break; fi
done
if [ -z "$java" ]; then
	echo "Нужна Java 25 для сборки. Скачиваю её в папку .jdk этого проекта (около 200 МБ), систему не трогаю."
	case "$(uname -s)" in Darwin) os=mac ;; *) os=linux ;; esac
	case "$(uname -m)" in aarch64|arm64) cpu=aarch64 ;; *) cpu=x64 ;; esac
	rm -rf .jdk && mkdir .jdk
	if ! fetch "https://api.adoptium.net/v3/binary/latest/25/ga/$os/$cpu/jdk/hotspot/normal/eclipse" | tar -xz -C .jdk --strip-components=1; then
		echo "Не получилось скачать Java. Проверь интернет и запусти ещё раз."
		rm -rf .jdk
		exit 1
	fi
	java="$PWD/.jdk/bin/java"
	[ -d .jdk/Contents/Home ] && java="$PWD/.jdk/Contents/Home/bin/java"
fi

JAVA_HOME="$(dirname "$(dirname "$java")")"
export JAVA_HOME
echo "Java: $JAVA_HOME"
echo "Собираю. В первый раз скачиваются Gradle, Minecraft и Fabric, это несколько минут."
chmod +x gradlew
./gradlew build --stacktrace 2>&1 | tee build.log
if [ "${PIPESTATUS[0]}" -ne 0 ]; then
	echo
	echo "Сборка остановилась с ошибкой. Причина записана в build.log."
	exit 1
fi

jar="build/libs/strike-wing-$(sed -n 's/^version=//p' gradle.properties).jar"
echo
if [ -d "$mods" ]; then
	# до версии 1.6.2 файл назывался b2-bomber
	rm -f "$mods"/strike-wing-*.jar "$mods"/b2-bomber-*.jar
	cp "$jar" "$mods/" || exit 1
	echo "Готово. Мод лежит в папке игры: $mods"
	ls "$mods" | grep -qi '^fabric-api' || echo "Там не видно Fabric API, без неё мод не запустится: https://modrinth.com/mod/fabric-api (версия для 1.21.11)"
else
	echo "Готово: $PWD/$jar"
	echo "Папки «$mods» нет, поэтому скопируй этот файл в папку mods своей игры."
fi
