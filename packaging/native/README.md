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
