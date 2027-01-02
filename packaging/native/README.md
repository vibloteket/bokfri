# Experimental Native Image options (Linux and Windows)

Use the shared argument file from the repository root. This is not a release build.
The caller must supply platform-specific reachability metadata, including the
traced JasperReports evaluator for the demo balance sheet. Do not copy metadata
between platforms. Keep macOS on the existing JVM packaging path.

```sh
native-image @packaging/native/bokfri.args -H:ConfigurationFileDirectories=target/native-meta -cp "$jar" org.fribok.bookkeeping.Launcher -o target/bokfri
```

Keep the generated libraries beside the executable. Include Swedish locale data
regardless of the builder's default language. This preserves report formatting
without changing the user's default locale. Charsets alone do not supply CLDR data.

Run the following with JDK 25 and the same fat JAR used to build the image:

```sh
mvn -q dependency:build-classpath -Dmdep.includeScope=test -Dmdep.outputFile=target/native-cp.txt
java -cp "$jar:$(cat target/native-cp.txt)" scripts/NativePdfLocaleTest.java "$jar" ./target/bokfri
```

On Windows use `;` as the classpath separator, `target/bokfri.exe` as the launcher,
and quote the `@packaging/native/bokfri.args` argument in PowerShell. The check uses
isolated demo data and compares extracted Swedish text and 120 DPI raster output
under en-US and sv-SE. It covers the balance sheet only, not the full PDF gallery.

## Build-time balance-sheet probe (#8)

This separate Linux and Windows probe uses the normal CLI with its standard balance-sheet
layout. The build JVM assembles the same layout as the runtime path and writes a
`.jasper` definition and an ordinary evaluator `.class` file. The `.jasper`
contains a class key rather than evaluator bytecode; the generated factory uses
ordinary constructor calls. The agent still records resource, reflection and
serialization metadata, but class-definition capture is disabled and the build
rejects captured-class files. Other reports and release packaging are unchanged.

From Bash at the repository root (Git Bash on Windows), with GraalVM 25, Maven
and `jq` on `PATH` and the platform's Native Image C compiler available:

```sh
mvn -B -ntp -Dmaven.test.skip=true package dependency:build-classpath \
  -Dmdep.includeScope=test -Dmdep.outputFile=target/native-cp.txt
bash packaging/native/balance-aot.sh prepare
bash packaging/native/balance-aot.sh build
bash packaging/native/balance-aot.sh compare
```

The probe uses only an isolated demo database and a synthetic empty accounting
year. It checks the CLI result and compares PDF text, page count and every pixel
at 120 DPI under `en-US` and `sv-SE`, against the default JVM path. The empty
year has no detail rows; it does not necessarily trigger Jasper's zero-page
fallback. To repeat from scratch, move aside `target/native-balance-aot` or run
a clean Maven build.
