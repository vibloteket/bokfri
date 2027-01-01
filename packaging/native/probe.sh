#!/usr/bin/env bash
set -euo pipefail
jar=(target/*-jar-with-dependencies.jar)
[[ ${#jar[@]} == 1 && -f $jar ]]
work=target/native-probe
mkdir -p "$work"/{home/lib,home/conf,data,config}
sep=:
exe=target/native-bin/bokfri
if [[ ${RUNNER_OS:-} == Windows || $OSTYPE == msys* ]]; then
    export MSYS2_ARG_CONV_EXCL="*"
    base=$(cygpath -am "$work")
    export LOCALAPPDATA=$base/data APPDATA=$base/config
    sep=';'
    exe+=.exe
else
    base=$PWD/$work
    export XDG_DATA_HOME=$base/data XDG_CONFIG_HOME=$base/config
fi
profile=(-Duser.home="$base/home")
agent=(java "${profile[@]}" -agentlib:native-image-agent=config-merge-dir=target/native-meta,experimental-class-define-support)
cli=(--config "$base/config/demo.config" --data-dir "$base/data/demo" --format json)
classpath="$jar$sep$(tr -d '\r\n' <target/native-cp.txt)"
case ${1:-} in
trace)
    mkdir target/native-meta
    mkdir -p "$work/data/demo"
    "${agent[@]}" -jar "$jar" --gui-smoke-test
    javac -cp "$jar" -d "$work" scripts/NativeDesktopTrace.java
    "${agent[@]}" -cp "$work$sep$jar" NativeDesktopTrace
    javac -cp "$classpath" -d "$work" scripts/CliSmokeTest.java scripts/PdfGallery.java
    training=("${agent[@]}" -Djava.awt.headless=true -Dbokfri.traceInProcess=true
        -Dlogback.configurationFile=logback-cli.xml -cp "$work$sep$classpath")
    time "${training[@]}" CliSmokeTest "$jar"
    time "${training[@]}" -Dbokfri.reportDate=2026-03-15 PdfGallery "$jar" target/jvm-gallery
    grep -q JasperDocument target/native-meta/predefined-classes-config.json
    ;;
gui) "$exe" "${profile[@]}" -Djava.home="${base%/*}/native-bin" --gui-smoke-test ;;
cli)
    native=("$exe" "${profile[@]}" -Djava.home="${base%/*}/native-bin" "${cli[@]}")
    "${native[@]}" version
    "${native[@]}" company list | grep -F 'Bokfri Demo AB'
    "${native[@]}" company use 0
    "${native[@]}" --company-id 0 --year-id 1 trial-balance | grep -F 'Kundfordringar'
    ;;
pdf)
    java -cp "$jar$sep$(tr -d '\r\n' <target/native-cp.txt)" scripts/NativePdfLocaleTest.java "$jar" "$exe"
    ;;
smoke) java -Dbokfri.native=true scripts/CliSmokeTest.java "$exe" ;;
gallery)
    java -Dbokfri.native=true -cp "$classpath" scripts/PdfGallery.java "$exe" target/native-gallery
    java scripts/PdfGalleryImages.java compare target/native-gallery target/jvm-gallery
    ;;
*) exit 2 ;;
esac
