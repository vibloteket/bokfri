package org.fribok.bookkeeping.app;

import java.util.ResourceBundle;

/**
 * Class holding constants with version information.
 */
public final class Version {
    public final static String APP_TITLE = "Bokfri";

    public final static String APP_BUILD = buildDateTime();
    public final static String APP_VERSION = version();

    /** Build identity displayed in the status bar and About dialog. */
    public static final String BUILD_LABEL = buildLabel();

    public static String buildDateTime() {
	return ResourceBundle.getBundle("version").getString("build.date");
    }

    public static String version() {
        ResourceBundle bundle = ResourceBundle.getBundle("version");
        return withCommit(bundle.getString("version"), bundle);
    }

    private static String buildLabel() {
        ResourceBundle bundle = ResourceBundle.getBundle("version");
        String title = "dev".equals(bundle.getString("build.variant")) ? APP_TITLE + "-dev" : APP_TITLE;
        return title + " " + withCommit(bundle.getString("build.version"), bundle);
    }

    private static String withCommit(String version, ResourceBundle bundle) {
        String hash = bundle.getString("git.hash");
        if (!hash.isEmpty() && !hash.startsWith("${")) {
            return version + " (" + hash + ")";
        }
        return version;
    }

    public final static boolean CAN_DELETE_VOUCHERS = false;

    private Version() {} // prevents instantiation
}
