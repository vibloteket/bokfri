package se.swedsoft.bookkeeping.gui.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Point;
import java.awt.Rectangle;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class NativeGuiTestSupportTest {
    @Test
    void hoverMovesWithinTheButtonWhenThePointerAlreadySitsAtItsCenter() {
        var visible = new Rectangle(640, 320, 100, 40);
        var center = new Point(690, 340);
        assertEquals(center, NativeGuiTestSupport.hoverPoint(visible, new Point(20, 20)));
        var moved = NativeGuiTestSupport.hoverPoint(visible, center);
        assertFalse(center.equals(moved));
        assertTrue(visible.contains(moved));
    }

    @Test
    void windowsActivationUsesNativeForegroundThreadHandoff() {
        var command = NativeGuiTestSupport.windowsActivationCommand(1234);
        String script = new String(Base64.getDecoder().decode(command.getLast()), StandardCharsets.UTF_16LE);
        assertTrue(script.contains("AttachThreadInput(current, foreground, true)"));
        assertTrue(script.contains("SetForegroundWindow(target)"));
        assertTrue(script.contains("finally"));
        assertTrue(script.contains("AttachThreadInput(current, foreground, false)"));
        assertTrue(script.contains("if ($owner -eq $wanted) { exit 0 }"));
    }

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
