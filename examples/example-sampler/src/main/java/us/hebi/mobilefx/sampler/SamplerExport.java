package us.hebi.mobilefx.sampler;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import us.hebi.mobile.files.MobileFiles;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Export pages... of the {@link LookMenu}: a sheet to pick the styles, then every page of {@link SamplerPages#all()}
 * shown in turn in each style with animations off and written whole into one zip of the documents directory,
 * &lt;style&gt;/&lt;page&gt;@&lt;scale&gt;x.png as SamplerSnapshotTest names them, which a snackbar then shares
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
final class SamplerExport {

    static void showSheet(Node from) {
        var shell = Shell.of(from);
        var group = new ListGroup();
        var checks = new ArrayList<CheckBox>();
        for (String style : STYLES) {
            var check = new CheckBox();
            check.setSelected(style.equals(MobileTheme.getName()));
            check.setUserData(style);
            checks.add(check);
            group.getRows().add(ListItem.control(style, check));
        }
        var export = new Button("Export");
        export.setDefaultButton(true);
        export.disableProperty().bind(checks.stream()
                .map(check -> check.selectedProperty().not())
                .reduce((a, b) -> a.and(b))
                .orElseThrow());
        var sheet = new BottomSheet("Export pages").content(group).buttons(export);
        export.setOnAction(event -> {
            var styles = checks.stream().filter(CheckBox::isSelected).map(check -> (String) check.getUserData()).toList();
            sheet.hide(() -> new Run(shell, styles, file()).start());
        });
        sheet.show(from);
    }

    // a file per run would pile up, the share sends it before the next one
    private static Path file() {
        return (directory != null ? directory : MobilePlatform.getDocumentsDirectory()).resolve("sampler-pages.zip");
    }

    // One page per pulse: shown, laid out in the next pulse, written after it, then the next one replaces it
    private static final class Run {

        Run(Shell shell, List<String> styles, Path file) {
            this.shell = shell;
            this.styles = styles;
            this.file = file;
        }

        void start() {
            scale = shell.getScene().getWindow().getOutputScaleX();
            writer = SnapshotWriter.toZip(file);
            writer.setTimestamp(Instant.now());
            writer.setScale(scale);
            // transparent as SamplerSnapshotTest, so the pages diff against the JVM's
            writer.setFill(Color.TRANSPARENT);
            MobileTheme.setAnimations(Animations.OFF);
            startNanos = System.nanoTime();
            next();
        }

        private void next() {
            if (index == styles.size() * PAGES.size()) {
                finish(null);
                return;
            }
            try {
                String style = styles.get(index / PAGES.size());
                SamplerPage page = PAGES.get(index % PAGES.size());
                if (index % PAGES.size() == 0) {
                    apply(style);
                    writer.setDirectory(style);
                }
                long pageNanos = System.nanoTime();
                Region content = page.create();
                var detail = Sampler.detail(page, content);
                if (!pushed) {
                    shell.push(detail);
                    pushed = true;
                } else {
                    shell.replace(detail, true);
                }
                var scene = shell.getScene();
                scene.addPostLayoutPulseListener(new Runnable() {
                    @Override
                    public void run() {
                        scene.removePostLayoutPulseListener(this);
                        Platform.runLater(() -> {
                            try {
                                writer.write(fileName(page.getName()), content);
                            } catch (RuntimeException e) {
                                finish(e);
                                return;
                            }
                            System.out.println("sampler: export " + style + "/" + fileName(page.getName())
                                    + " in " + (System.nanoTime() - pageNanos) / 1_000_000 + " ms");
                            index++;
                            next();
                        });
                    }
                });
            } catch (RuntimeException e) {
                finish(e);
            }
        }

        private void finish(RuntimeException failure) {
            long millis = (System.nanoTime() - startNanos) / 1_000_000;
            try {
                writer.close();
            } catch (RuntimeException e) {
                failure = failure != null ? failure : e;
            }
            if (pushed) {
                shell.back();
            }
            MobileTheme.setPlatform(platform);
            MobileTheme.setAppearance(appearance);
            MobileTheme.setAnimations(animations);
            if (failure != null) {
                failure.printStackTrace();
                Snackbar.show(shell, "Export failed: " + failure.getMessage());
                return;
            }
            System.out.println("sampler: exported " + index + " pages at output scale " + scale + " in " + millis + " ms, "
                    + millis / Math.max(1, index) + " ms per page, " + size() + " bytes to " + file);
            if (MobileFiles.isAvailable()) {
                new Snackbar("Saved " + index + " pages")
                        .action("Share", () -> MobileFiles.shareFiles(List.of(file), "Sampler pages"))
                        .show(shell);
            } else {
                Snackbar.show(shell, "Saved " + index + " pages to " + file);
            }
        }

        private long size() {
            try {
                return Files.size(file);
            } catch (IOException e) {
                return -1;
            }
        }

        private final Shell shell;
        private final List<String> styles;
        private final Path file;
        private final MobileOs platform = MobileTheme.getPlatform();
        private final Appearance appearance = MobileTheme.getAppearance();
        private final Animations animations = MobileTheme.getAnimations();
        private SnapshotWriter writer;
        private double scale;
        private long startNanos;
        private int index;
        private boolean pushed;

    }

    // e.g. "android-dark"
    private static void apply(String style) {
        int dash = style.indexOf('-');
        MobileTheme.setPlatform(MobileOs.valueOf(style.substring(0, dash).toUpperCase(Locale.ROOT)));
        MobileTheme.setAppearance(style.endsWith("-dark") ? Appearance.DARK : Appearance.LIGHT);
    }

    static String fileName(String page) {
        return page.toLowerCase(Locale.ROOT).replace(" - ", "-").replace(' ', '-');
    }

    static final List<String> STYLES = List.of("ios-light", "ios-dark", "android-light", "android-dark");
    private static final List<SamplerPage> PAGES = SamplerPages.all();

    // the documents directory when null, a test's own otherwise
    static Path directory;

    private SamplerExport() {
    }

}
