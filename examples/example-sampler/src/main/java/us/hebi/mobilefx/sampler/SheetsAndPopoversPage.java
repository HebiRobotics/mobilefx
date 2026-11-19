package us.hebi.mobilefx.sampler;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Popover;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.sampler.SamplerPages.SamplePage;

import static us.hebi.mobilefx.sampler.SamplerPages.LOGS;
import static us.hebi.mobilefx.sampler.SamplerPages.MODULE;
import static us.hebi.mobilefx.sampler.SamplerPages.logsPage;
import static us.hebi.mobilefx.sampler.SamplerPages.opening;

/**
 * Bottom sheets with detents, a page's standard sheet and a popover, which is a sheet on a phone
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class SheetsAndPopoversPage {

    // pointing at the bar's button on a tablet, the arrow only on iOS
    static Shell create() {
        return popoverShell(true);
    }

    // a sheet with a medium and a large detent, which opens at the medium one
    private static BottomSheet detentSheet() {
        var sheet = new BottomSheet("Sheet with detents").detents(BottomSheet.Detent.MEDIUM, BottomSheet.Detent.LARGE)
                .message("Drag up for the whole list, which scrolls from there.");
        for (int i = 1; i <= 16; i++) {
            sheet.choice("Item " + i, i == 1, () -> {
            });
        }
        // stays at the bottom of the screen at either detent and while the list scrolls
        var done = new Button("Done");
        done.getStyleClass().add(Styles.ACCENT);
        done.setOnAction(event -> sheet.hide());
        return sheet.footer(done);
    }

    // a page's standard sheet, which peeks at the bottom of the page and drags up to a medium and a large detent
    private static BottomSheet standardSheet() {
        var sheet = new BottomSheet("Nearby modules").detents(BottomSheet.Detent.height(STANDARD_SHEET_PEEK),
                        BottomSheet.Detent.MEDIUM, BottomSheet.Detent.LARGE)
                .message("12 modules in reach of this phone");
        // docked, so a tapped choice moves the check and the sheet stays
        for (int i = 0; i < 12; i++) {
            sheet.choice(INDEXED_MODULES[INDEXED_MODULES.length - 12 + i], i == 0, () -> {
            });
        }
        return sheet;
    }

    // in a bottom sheet on a phone
    static Shell popoverCompact() {
        return popoverShell(false);
    }

    // the width class decides between the bubble and the sheet, rows: a page's standard sheet and a row that opens a
    // sheet with two detents, under a popover that opens only from its button
    private static Shell popoverShell(boolean rows) {
        var shell = new Shell();
        var content = new VBox(8, new CheckBox("Only connected"), new CheckBox("Only with problems"), new Button("Apply"));
        content.setPadding(new Insets(16));
        var popover = new Popover(content);
        var filters = new Button("Filters");
        filters.getStyleClass().add(Styles.FLAT);
        filters.setOnAction(event -> popover.show(filters));
        var page = new SamplePage("Modules");
        page.getTopAppBar().getActions().setAll(filters);
        shell.addTab("Modules", MODULE, page);
        shell.addTab("Logs", LOGS, logsPage());
        if (rows) {
            var add = new ListItem("Sheet with two detents");
            add.setOnAction(event -> detentSheet().show(shell));
            page.content.getChildren().add(add);
            page.setBottomSheet(standardSheet());
            return shell;
        }
        return opening(shell, () -> popover.show(filters));
    }

    // [px] the standard sheet's peek, its handle and title
    private static final double STANDARD_SHEET_PEEK = 96;

    private static final String[] INDEXED_MODULES = {"Ankle left", "Ankle right", "Arm base", "Base left wheel",
            "Base right wheel", "Camera mast", "Elbow", "End effector", "Gripper", "Gripper camera", "Hip left", "Hip right",
            "Knee left", "Knee right", "Shoulder", "Spool", "Wheel front", "Wrist 1", "Wrist 2", "Wrist 3"};

    private SheetsAndPopoversPage() {
    }

}
