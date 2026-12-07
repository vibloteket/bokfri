package se.swedsoft.bookkeeping.gui.util.menu;

import java.io.InputStream;
import javax.swing.JMenuBar;
import javax.swing.KeyStroke;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression tests for loading the main menu from XML.
 */
class SSMenuLoaderTest {

    @Test
    void loadsMainMenu() {
        SSMenuLoader loader = new SSMenuLoader();

        try (InputStream stream = getClass().getResourceAsStream("/MainMenu.xml")) {
            assertThat(stream).isNotNull();
            loader.loadMenus(stream);
        } catch (Exception e) {
            throw new AssertionError("Could not load the main menu", e);
        }

        JMenuBar menuBar = loader.getMenuBar("MainMenu");
        assertThat(menuBar).isNotNull();
        assertThat(menuBar.getMenuCount()).isPositive();
    }

    @Test
    void accountPlanTemplatesAreOnlyUnderRegisterAndDoNotRequireAnActiveYear() throws Exception {
        var loader = new SSMenuLoader();
        try (InputStream stream = getClass().getResourceAsStream("/MainMenu.xml")) {
            assertThat(stream).isNotNull();
            loader.loadMenus(stream);
        }
        var bar = loader.getMenuBar("MainMenu");
        var menus = java.util.stream.IntStream.range(0, bar.getMenuCount()).mapToObj(bar::getMenu)
            .filter(java.util.Objects::nonNull).toList();
        var register = menus.stream().filter(menu -> "Register".equals(menu.getName())).findFirst().orElseThrow();
        var file = menus.stream().filter(menu -> "File".equals(menu.getName())).findFirst().orElseThrow();
        String label = "Kontoplaner (mallar)";
        assertThat(java.util.stream.IntStream.range(0, file.getItemCount()).mapToObj(file::getItem)
            .filter(java.util.Objects::nonNull).map(javax.swing.JMenuItem::getText)).doesNotContain(label, "Kontoplaner");
        var templates = register.getItem(1);
        assertThat(templates.getName()).isEqualTo("registermenu.accountplans");
        assertThat(templates.getText()).isEqualTo(label);
        assertThat(templates.getAccelerator()).isEqualTo(KeyStroke.getKeyStroke("control P"));
        assertThat(register.getItem(3).getName()).isEqualTo("registermenu.sru_mapping");
        loader.setEnabled("Company", false);
        loader.setEnabled("Year", false);
        assertThat(templates.isEnabled()).isTrue();
        assertThat(register.getItem(2).isEnabled()).isFalse();
        assertThat(register.getItem(3).isEnabled()).isFalse();
    }
}
