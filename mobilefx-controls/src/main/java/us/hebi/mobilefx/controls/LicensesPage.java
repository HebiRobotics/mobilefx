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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * The app's open source licenses, as Flutter's LicensePage, Android's oss-licenses screen and the Acknowledgements of
 * iOS apps: the app's name, version and legalese above a row per license, which opens its full text. It starts with
 * the library's own, the app adds its own to {@link #getLicenses()}.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
@Reachable(condition = Object.class, resources = {"licenses/*.txt", "theme/fonts/OFL.txt"})
public class LicensesPage extends ListDetailPage {

    /**
     * After Flutter's showLicensePage, the version and legalese may be null
     */
    public LicensesPage(String appName, String version, String legalese) {
        super(new Page(Strings.get("licenses.title")), new Page(null));
        var header = new VBox(centered(TextRole.TITLE.label(appName)));
        for (String line : new String[]{version, legalese, Strings.format("licenses.powered-by", "MobileFX")}) {
            if (line != null) {
                header.getChildren().add(centered(TextRole.SECONDARY.label(line)));
            }
        }
        header.setAlignment(Pos.TOP_CENTER);
        header.setPadding(new Insets(16));
        getList().setContent(Page.groupedScrollPane(new VBox(header, group)));
        licenses.addListener((Observable observable) -> showRows());
        licenses.setAll(
                new License("MobileFX", "Apache License 2.0", "Copyright 2026 HEBI Robotics", text(LicensesPage.class, "licenses/apache-2.0.txt")),
                new License("OpenJFX", "GPLv2 with Classpath Exception", ORACLE, text(LicensesPage.class, "licenses/gpl-2.0-classpath-exception.txt")),
                new License("OpenJDK", "GPLv2 with Classpath Exception", ORACLE, text(LicensesPage.class, "licenses/gpl-2.0-classpath-exception.txt")),
                new License("material-color-utilities", "Apache License 2.0", "Copyright 2021 Google LLC", text(LicensesPage.class, "licenses/apache-2.0.txt")),
                new License("AtlantaFX", "MIT License", "Copyright (c) 2022 mkpaz", text(LicensesPage.class, "licenses/mit-atlantafx.txt")),
                new License("Roboto", "SIL Open Font License 1.1", null, text(LicensesPage.class, "theme/fonts/OFL.txt")));
    }

    /**
     * The licenses in the order of their rows, the library's first
     */
    public final ObservableList<License> getLicenses() {
        return licenses;
    }

    /**
     * Reads a UTF-8 text file next to the anchor class, e.g. a license that the app carries
     */
    public static String text(Class<?> anchor, String resource) {
        try (InputStream in = anchor.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("Missing resource " + resource + " of " + anchor.getName());
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(resource, e);
        }
    }

    private void showRows() {
        group.getRows().clear();
        for (License license : licenses) {
            group.getRows().add(ListItem.disclosure(license.getName(), license.getLicense(), row -> showDetail(detail(license))));
        }
    }

    private static Page detail(License license) {
        var column = new VBox(16);
        if (license.getNotice() != null) {
            column.getChildren().add(wrapped(TextRole.BODY.label(license.getNotice())));
        }
        if (license.getText() != null) {
            column.getChildren().add(wrapped(TextRole.SECONDARY.label(reflow(license.getText()))));
        }
        column.setPadding(new Insets(16));
        return new Page(license.getName(), Page.scrollPane(column));
    }

    // license files break their lines at about 80 columns, the label wraps them at the page's width instead
    static String reflow(String text) {
        var paragraphs = new ArrayList<String>();
        for (String paragraph : text.strip().split("\n\\s*\n")) {
            paragraphs.add(String.join(" ", paragraph.strip().split("\\s*\n\\s*")));
        }
        return String.join("\n\n", paragraphs);
    }

    private static Label centered(Label label) {
        label.setTextAlignment(TextAlignment.CENTER);
        return wrapped(label);
    }

    private static Label wrapped(Label label) {
        label.setWrapText(true);
        return label;
    }

    /**
     * A row of the page: what it covers, the license's short name, its copyright lines and full text
     */
    public static final class License {

        public License(String name, String license, String notice, String text) {
            this.name = name;
            this.license = license;
            this.notice = notice;
            this.text = text;
        }

        public String getName() {
            return name;
        }

        /**
         * The license's short name, e.g. Apache License 2.0, which the row shows under the name
         */
        public String getLicense() {
            return license;
        }

        /**
         * The copyright lines, or null
         */
        public String getNotice() {
            return notice;
        }

        /**
         * The license's full text, or null
         */
        public String getText() {
            return text;
        }

        private final String name;
        private final String license;
        private final String notice;
        private final String text;

    }

    private final ObservableList<License> licenses = FXCollections.observableArrayList();
    private final ListGroup group = new ListGroup(null);

    private static final String ORACLE = "Copyright Oracle and/or its affiliates";

}
