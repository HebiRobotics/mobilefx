package us.hebi.mobilefx.controls;

import javafx.beans.Observable;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Shows the open source licenses of an app. The name, the version, and the legalese of the app are at the top, followed
 * by a row for each license that opens the full text. The page already contains the licenses of the library, and apps
 * can add more to {@link #getLicenses()}.
 * <p>
 * Similar to LicensePage in Flutter, the oss-licenses screen on Android, and the Acknowledgements of iOS apps.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
@Reachable(resources = {"licenses/*.txt", "theme/fonts/OFL.txt"})
public class LicensesPage extends ListDetailPage {

    /**
     * Creates a page with the licenses of the library. The version and the legalese can be null. Similar to
     * showLicensePage in Flutter.
     */
    public LicensesPage(String appName, String version, String legalese) {
        super(new Page(Messages.get("licenses.title")), new Page(null));
        var header = new VBox(centerText(TextRole.TITLE_LARGE.createLabel(appName)));
        for (String line : new String[]{version, legalese, Messages.format("licenses.powered-by", "MobileFX")}) {
            if (line != null) {
                header.getChildren().add(centerText(TextRole.SUBHEADLINE.createLabel(line)));
            }
        }
        header.setAlignment(Pos.TOP_CENTER);
        header.setPadding(new Insets(16));
        getList().setContent(Page.createGroupedScrollPane(new VBox(header, group)));
        licenses.addListener((Observable observable) -> updateRows());
        licenses.setAll(
                License.fromResource("MobileFX", "Apache License 2.0", "Copyright 2026 HEBI Robotics", LicensesPage.class, "licenses/apache-2.0.txt"),
                License.fromResource("OpenJFX", "GPLv2 with Classpath Exception", ORACLE, LicensesPage.class, "licenses/gpl-2.0-classpath-exception.txt"),
                License.fromResource("OpenJDK", "GPLv2 with Classpath Exception", ORACLE, LicensesPage.class, "licenses/gpl-2.0-classpath-exception.txt"),
                License.fromResource("AtlantaFX", "MIT License", "Copyright (c) 2022 mkpaz", LicensesPage.class, "licenses/mit-atlantafx.txt"),
                License.fromResource("Roboto", "SIL Open Font License 1.1", null, LicensesPage.class, "theme/fonts/OFL.txt"),
                License.fromResource("Material Color Utilities", "Apache License 2.0", "Copyright 2021 Google LLC", LicensesPage.class, "licenses/apache-2.0.txt"));
        License graalVm = createGraalVmLicense(System.getProperty("java.vendor.version", ""));
        if (graalVm != null) {
            licenses.add(3, graalVm);
        }
    }

    // Creates the license of the GraalVM that built the native image, which is Oracle GraalVM or the Community Edition.
    // The image still has the java.vendor.version of that GraalVM. Returns null for any other JDK.
    static License createGraalVmLicense(String vendorVersion) {
        if (vendorVersion.startsWith("Oracle GraalVM")) {
            return License.fromResource("Oracle GraalVM", "GraalVM Free Terms and Conditions", ORACLE, LicensesPage.class, "licenses/graalvm-free-terms.txt");
        } else if (vendorVersion.contains("GraalVM")) {
            return License.fromResource("GraalVM Community Edition", "GPLv2 with Classpath Exception", ORACLE, LicensesPage.class, "licenses/gpl-2.0-classpath-exception.txt");
        }
        return null;
    }

    /**
     * The licenses in the order of the rows, starting with those of the library
     */
    public final ObservableList<License> getLicenses() {
        return licenses;
    }

    private static String read(URL resource) {
        try (InputStream in = resource.openStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(resource.toString(), e);
        }
    }

    private void updateRows() {
        group.getRows().clear();
        for (License license : licenses) {
            group.getRows().add(ListItem.disclosure(license.getName(), license.getLicenseName(), () -> {
                if (!isShown(license)) {
                    showDetail(createDetailPage(license));
                }
            }));
        }
    }

    private static Page createDetailPage(License license) {
        var column = new VBox(16);
        if (license.getNotice() != null) {
            column.getChildren().add(wrapText(TextRole.BODY.createLabel(license.getNotice())));
        }
        if (license.getText() != null) {
            column.getChildren().add(wrapText(TextRole.SUBHEADLINE.createLabel(reflow(license.getText()))));
        }
        column.setPadding(new Insets(16));
        var scroller = Page.createScrollPane(column);
        scroller.getProperties().put(License.class, license);
        return new Page(license.getName(), scroller);
    }

    // a re-tap of the shown row keeps its page and scroll position
    private boolean isShown(License license) {
        return getDetail() != null && getDetail().getContent().getProperties().get(License.class) == license;
    }

    // License files break their lines at about 80 columns, but the label wraps them at the width of the page instead.
    // Rules of dashes end a paragraph, and a short first line in capitals is a heading. If all lines of a paragraph
    // stop well short of the usual width, such as in a title block or an address, the paragraph keeps its lines.
    static String reflow(String text) {
        if (text.isBlank()) {
            return "";
        }
        var lines = new ArrayList<>(text.strip().lines().map(String::stripTrailing).toList());
        int[] lengths = lines.stream().filter(line -> !line.isBlank()).mapToInt(String::length).sorted().toArray();
        int width = lengths[lengths.length / 2];
        lines.add("");
        var paragraphs = new ArrayList<String>();
        var paragraph = new ArrayList<String>();
        for (String line : lines) {
            if (!line.isBlank() && !RULE.matcher(line).matches()) {
                paragraph.add(line);
                continue;
            }
            if (!paragraph.isEmpty()) {
                if (paragraph.size() > 1 && paragraph.getFirst().chars().noneMatch(Character::isLowerCase) && paragraph.getFirst().strip().length() * 2 < width) {
                    paragraphs.add(paragraph.removeFirst().strip());
                }
                boolean wrapped = paragraph.subList(0, paragraph.size() - 1).stream().anyMatch(each -> each.length() * 5 >= width * 4);
                paragraphs.add(String.join(wrapped ? " " : "\n", paragraph.stream().map(String::strip).toList()));
                paragraph.clear();
            }
        }
        return String.join("\n\n", paragraphs);
    }

    private static Label centerText(Label label) {
        label.setTextAlignment(TextAlignment.CENTER);
        return wrapText(label);
    }

    private static Label wrapText(Label label) {
        label.setWrapText(true);
        return label;
    }

    /**
     * A row of the page with the name of the licensed component, the short name of the license, the copyright lines,
     * and the full text
     */
    public static final class License {

        public License(String name, String licenseName, String notice, String text) {
            this(name, licenseName, notice, text, null);
        }

        private License(String name, String licenseName, String notice, String text, URL resource) {
            this.name = name;
            this.licenseName = licenseName;
            this.notice = notice;
            this.text = text;
            this.resource = resource;
        }

        /**
         * Creates a license with a UTF-8 file next to the given class as the full text. The file is read once when a
         * row first opens it. A missing file throws an UncheckedIOException.
         */
        public static License fromResource(String name, String licenseName, String notice, Class<?> anchor, String resource) {
            URL url = anchor.getResource(resource);
            if (url == null) {
                throw new UncheckedIOException(new IOException("Missing resource " + resource + " of " + anchor.getName()));
            }
            return new License(name, licenseName, notice, null, url);
        }

        public String getName() {
            return name;
        }

        /**
         * The short name of the license, such as Apache License 2.0. The row shows it below the name.
         */
        public String getLicenseName() {
            return licenseName;
        }

        /**
         * The copyright lines, or null
         */
        public String getNotice() {
            return notice;
        }

        /**
         * The full text of the license, or null
         */
        public String getText() {
            return resource == null ? text : TEXTS.computeIfAbsent(resource.toExternalForm(), key -> read(resource));
        }

        private final String name;
        private final String licenseName;
        private final String notice;
        private final String text;
        private final URL resource;

    }

    private final ObservableList<License> licenses = FXCollections.observableArrayList();
    private final ListGroup group = new ListGroup(null);

    private static final String ORACLE = "Copyright Oracle and/or its affiliates";
    private static final Pattern RULE = Pattern.compile("\\s*[-=]{3,}\\s*");
    private static final Map<String, String> TEXTS = new ConcurrentHashMap<>();

}
