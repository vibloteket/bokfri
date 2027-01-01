/** Keep generated report classes in one tracing session; Windows can lock them during agent merges. */
public final class NativeTraining {
    private NativeTraining() {}

    public static void main(String[] args) throws Exception {
        CliSmokeTest.main(new String[] {args[0]});
        System.setProperty("bokfri.reportDate", "2026-03-15");
        PdfGallery.main(args);
    }
}
