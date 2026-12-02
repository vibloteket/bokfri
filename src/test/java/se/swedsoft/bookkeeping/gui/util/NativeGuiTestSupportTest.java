package se.swedsoft.bookkeeping.gui.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class NativeGuiTestSupportTest {
    @Test
    void windowsActivationCommandPreservesCSharpAndPowerShellQuoting() {
        var command = NativeGuiTestSupport.windowsActivationCommand(1234);
        assertEquals("-EncodedCommand", command.get(command.size() - 2));
        assertFalse(command.contains("-Command"));
        String script = new String(Base64.getDecoder().decode(command.getLast()), StandardCharsets.UTF_16LE);
        assertTrue(script.startsWith("$ErrorActionPreference = 'Stop'"));
        assertTrue(script.contains("[DllImport(\"user32.dll\")]"));
        assertTrue(script.contains("throw \"Foreground process is $owner, expected Java GUI $wanted\""));
        assertTrue(script.contains("$wanted = [uint32]1234"));
    }
}
