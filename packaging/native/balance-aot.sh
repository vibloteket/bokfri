#!/usr/bin/env bash
# Balance-sheet-only Native Image experiment; run from the repository root.
set -euo pipefail

work=target/native-balance-aot
jar=(target/*-jar-with-dependencies.jar)
[[ ${#jar[@]} == 1 && -f $jar ]] || { echo 'Build the assembled JAR first' >&2; exit 1; }
base=$PWD/$work
classes=$work/classes
meta=$work/meta
bin=$work/bin
main=org.fribok.bookkeeping.Launcher
sep=:
builder=native-image
exe=$bin/bokfri
if [[ ${RUNNER_OS:-} == Windows || $OSTYPE == msys* ]]; then
    export MSYS2_ARG_CONV_EXCL='*'
    base=$(cygpath -am "$work")
    export LOCALAPPDATA=$base/data APPDATA=$base/config
    sep=';'
    builder=native-image.cmd
    exe+=.exe
else
    export XDG_DATA_HOME=$base/data XDG_CONFIG_HOME=$base/config
fi
classpath="$classes$sep$jar"
profile=(-Duser.home="$base/home" -Djava.awt.headless=true -Dbokfri.reportDate=2026-03-15)
aot=(-Dbokfri.experimental.buildTimeBalance=true)
cli=(--config "$base/config/demo.config" --data-dir "$base/data/demo" --format json)

render() {
    local mode=$1 tag=$2 fixture=$3 company=0 year=1 pdf
    local locale=(-Duser.language="${tag%-*}" -Duser.country="${tag#*-}")
    local launcher=()
    if [[ $fixture == empty ]]; then
        company=$(jq -er .id "$work/company-created.json")
        year=$(jq -er .id "$work/year-created.json")
    fi
    case $mode in
        jvm) launcher=(java "${profile[@]}" "${locale[@]}" -jar "$jar") ;;
        trace) launcher=(java "${profile[@]}" "${locale[@]}" "${aot[@]}"
            -agentlib:native-image-agent=config-merge-dir="$meta" -cp "$classpath" "$main") ;;
        native) launcher=("$exe" "${profile[@]}" "${locale[@]}" "${aot[@]}" -Djava.home="$base/bin") ;;
        *) return 2 ;;
    esac
    pdf=$base/$fixture-$tag-$mode.pdf
    "${launcher[@]}" "${cli[@]}" --company-id "$company" --year-id "$year" balance-sheet \
        --overwrite --output "$pdf" > "$pdf.json"
    if [[ $fixture == empty ]]; then
        jq -e '.rows == [] and .assets == "0.00" and .bytes > 0' "$pdf.json" >/dev/null
    else
        jq -e 'any(.rows[]; .account == 1510 and .balance == "9375.00") and .bytes > 0' "$pdf.json" >/dev/null
    fi
}

case ${1:-} in
    prepare)
        mkdir "$work" # Do not silently reuse metadata or an old fixture.
        mkdir -p "$work"/{home,data/demo,config} "$classes" "$meta" "$bin"
        java "${profile[@]}" -Dlogback.configurationFile=logback-cli.xml -cp "$jar" \
            scripts/BuildTimeBalanceReports.java "$classes" "$work/BalanceReportEvaluators.java"
        javac -cp "$classpath" -d "$classes" "$work/BalanceReportEvaluators.java"
        jvm=(java "${profile[@]}" -jar "$jar" "${cli[@]}")
        "${jvm[@]}" account-plan list > "$work/plans.json"
        plan=$(jq -er '.accountPlans[0].id' "$work/plans.json")
        printf '%s\n' '{"schemaVersion":1,"name":"Empty balance sheet ÅÄÖ"}' > "$work/company.json"
        "${jvm[@]}" company create --file "$work/company.json" > "$work/company-created.json"
        company=$(jq -er .id "$work/company-created.json")
        printf '{"from":"2026-01-01","to":"2026-12-31","accountPlanId":%s}\n' "$plan" > "$work/year.json"
        "${jvm[@]}" --company-id "$company" year create --file "$work/year.json" > "$work/year-created.json"
        for fixture in demo empty; do render trace en-US "$fixture"; done
        ;;
    build)
        shift
        test -f "$meta/reachability-metadata.json"
        test ! -e "$meta/predefined-classes-config.json" && test ! -e "$meta/agent-extracted-predefined-classes" || {
            echo 'Refusing to build with agent-captured classes' >&2; exit 1;
        }
        # Embed both reports, including the fallback which the empty-year fixture may not use.
        jq '.resources |= (. + [{glob:"reports/build-time/balance.jasper"},
            {glob:"reports/build-time/no-pages.jasper"}] | unique)' \
            "$meta/reachability-metadata.json" > "$meta/reachability-metadata.tmp"
        mv "$meta/reachability-metadata.tmp" "$meta/reachability-metadata.json"
        "$builder" @packaging/native/bokfri.args "$@" -H:ConfigurationFileDirectories="$meta" \
            -cp "$classpath" "$main" -o "$bin/bokfri"
        # The probe uses this directory as java.home; AWT requires the layout.
        mkdir -p "$bin"/{lib,conf}
        if [[ $builder == native-image.cmd ]]; then
            cp "$(cygpath -u "$JAVA_HOME")/lib/fontconfig.bfc" "$bin/lib/"
        fi
        ;;
    compare)
        test -x "$exe"
        pdfbox="$jar$sep$(tr -d '\r\n' <target/native-cp.txt)"
        for tag in en-US sv-SE; do
            for fixture in demo empty; do
                render jvm "$tag" "$fixture"
                render native "$tag" "$fixture"
                java -Djava.awt.headless=true -cp "$pdfbox" scripts/NativePdfLocaleTest.java \
                    --compare "$fixture/$tag" "$work/$fixture-$tag-jvm.pdf" "$work/$fixture-$tag-native.pdf"
            done
        done
        ;;
    *) echo "Usage: $0 prepare | build [native-image options] | compare" >&2; exit 2 ;;
esac
