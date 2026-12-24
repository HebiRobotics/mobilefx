package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.ActionSheet;
import us.hebi.mobilefx.controls.ActionStyle;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Popover;
import us.hebi.mobilefx.controls.RichTooltip;
import us.hebi.mobilefx.controls.SceneDialog;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SideSheet;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.Tip;
import us.hebi.mobilefx.sampler.SamplerPages.SamplePage;

import static us.hebi.mobilefx.sampler.SamplerPages.LOGS;
import static us.hebi.mobilefx.sampler.SamplerPages.MODULE;
import static us.hebi.mobilefx.sampler.SamplerPages.chip;
import static us.hebi.mobilefx.sampler.SamplerPages.closeWithPage;
import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.flow;
import static us.hebi.mobilefx.sampler.SamplerPages.group;
import static us.hebi.mobilefx.sampler.SamplerPages.joined;
import static us.hebi.mobilefx.sampler.SamplerPages.logsPage;
import static us.hebi.mobilefx.sampler.SamplerPages.nameField;
import static us.hebi.mobilefx.sampler.SamplerPages.opening;
import static us.hebi.mobilefx.sampler.SamplerPages.section;
import static us.hebi.mobilefx.sampler.SamplerPages.undoSnackbar;

/**
 * Dialogs, sheets, a popover, menus, snackbars, tooltips and tips, and the checks of dialog layouts, stacked
 * overlays and the compact popover
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class DialogsPage {

    static Region create() {
        return joined(group("Dialogs", "SceneDialog"), overlays(),
                group("Sheets", "BottomSheet · ActionSheet"), sheets(),
                group("Detents and popover", "BottomSheet · Popover"), detents(),
                group("Menus", "MenuButton"), MenusPage.menus(),
                group("Context menu", "ContextMenu · Menus"), MenusPage.contextMenu(),
                group("Snackbars", "Snackbar"), snackbars(),
                group("Tooltips and tips", "Tooltip · Tip"), tooltips(),
                group("Custom content in a sheet", "BottomSheet"), sheetContent());
    }

    // A tooltip and rich tooltips, each shown by a long press on its button. A rich tooltip's action puts the tooltip's
    // title into the Last action row. One rich tooltip goes below its button where it has no room above, one is plain,
    // and one has a caret. The snapshots show the one with the caret open over the rows above it. Between them is a
    // Tip, shown by its button three times at most, or until its action.
    private static Region tooltips() {
        var last = new ListItem();
        last.setTitle("Last action");
        last.setValue("None");

        var below = new Button("Hold at the top edge");
        below.setTooltip(richTooltip("Below its button", "A card that does not fit above its button shows below it.", last));
        var withTooltip = new Button("Hold for a tooltip");
        withTooltip.setTooltip(new Tooltip("A tooltip"));
        // the look of a tooltip without its window, so the snapshots show it
        var tooltip = new Label("A tooltip");
        tooltip.getStyleClass().add("tooltip");

        var withAction = new Button("Hold for a rich tooltip");
        withAction.setTooltip(richTooltip("Save for later", PIN_ACTIONS, last));

        var withCaret = new Button("Hold for one with a caret");
        var caret = richTooltip("Points at its button", PIN_ACTIONS, last);
        caret.setCaretVisible(true);
        withCaret.setTooltip(caret);
        withCaret.setId(SamplerPages.OPEN);

        var tip = new Tip("sampler.tips.pin");
        tip.setTitle("Pin actions");
        tip.setText(PIN_ACTIONS);
        tip.setActionText("Got it");
        tip.setMaxDisplayCount(3);
        var showTip = new Button("Show the tip");
        showTip.setOnAction(event -> tip.show(showTip));
        var shown = new ListItem();
        shown.setTitle("Tip");
        shown.valueProperty().bind(Bindings.createStringBinding(() -> tip.isInvalidated()
                ? "invalidated" : "shown " + tip.getDisplayCount() + " of 3", tip.displayCountProperty(), tip.invalidatedProperty()));
        return column(withTooltip, flow(tooltip), withAction, below, showTip, shown, last, withCaret);
    }

    private static RichTooltip richTooltip(String title, String text, ListItem last) {
        var tip = new RichTooltip(title, text);
        tip.setActionText("Learn more");
        tip.setOnAction(event -> last.setValue(title));
        return tip;
    }

    private static Region overlays() {
        // The look of a dialog without its window, so the snapshots show it. It is a destructive alert without a
        // preferred action.
        // JavaFX's DialogPane has no content bias, so a parent sizes it at prefHeight(-1), and outside a Dialog its
        // layoutChildren then grows it past its slot
        var pane = new DialogPane() {
            @Override
            public Orientation getContentBias() {
                return Orientation.HORIZONTAL;
            }
        };
        pane.setHeaderText("Delete item?");
        pane.setContentText("This cannot be undone.");
        var deleteType = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
        pane.getButtonTypes().addAll(deleteType, ButtonType.CANCEL);
        var deleteButton = (Button) pane.lookupButton(deleteType);
        deleteButton.getStyleClass().add(Styles.DESTRUCTIVE);
        deleteButton.setDefaultButton(false);
        var cancelButton = (Button) pane.lookupButton(ButtonType.CANCEL);
        cancelButton.getStyleClass().add("cancel");
        var update = new Button("Open a dialog");
        update.setOnAction(event -> {
            var dialog = new Dialog<ButtonType>();
            dialog.setTitle("Dialog");
            dialog.setHeaderText("A dialog");
            dialog.setContentText("Its content, with the buttons below.");
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            // in the scene as on a phone, which has no windows
            closeWithPage(update, SceneDialog.show(update, dialog, result -> {
            }));
        });
        // an app's Alert in the scene
        var alert = new Button("Open an alert");
        alert.setOnAction(event -> closeWithPage(alert, SceneDialog.show(alert,
                new Alert(Alert.AlertType.CONFIRMATION, "Its content, with the buttons below."),
                result -> {
                })));
        var delete = new Button("Delete");
        delete.setOnAction(event -> closeWithPage(delete, SceneDialog.confirm(delete, "Destructive", "Body text",
                "Delete", null, () -> Sampler.log("sampler: deleted"), ActionStyle.DESTRUCTIVE)));
        var rename = new Button("Rename");
        rename.setOnAction(event -> closeWithPage(rename, SceneDialog.prompt(rename, "Prompt", "Name", "Text",
                text -> Sampler.log("sampler: renamed to " + text))));
        var secure = new Button("Password");
        secure.setOnAction(event -> closeWithPage(secure, SceneDialog.securePrompt(secure, "Secure prompt", "Password",
                text -> Sampler.log("sampler: signed in"))));
        var message = new Button("Message");
        message.setOnAction(event -> closeWithPage(message, SceneDialog.alert(message, "Message", "Saved",
                result -> Sampler.log("sampler: dismissed with " + result))));
        return column(pane, flow(update, alert, delete, rename, secure, message));
    }

    // Dialogs in roots of their own, so each shows in the place of the sample over its scrim: plain, with two actions
    // that do not fit side by side, and with fields
    static Region dialogLayouts() {
        // a root of its own, so the dialog shows in the place of the sample
        var host = new MobileRoot();
        host.setPrefHeight(300);
        SceneDialog.alert(host, "SceneDialog", "In the scene over a scrim, instead of a window.", ButtonType.OK, ButtonType.CANCEL);
        // two actions that do not fit side by side, which stack on iOS
        var longActions = new MobileRoot();
        longActions.setPrefHeight(300);
        SceneDialog.confirm(longActions, "Long actions", "Two that do not fit side by side.", "Delete all downloaded files",
                null, () -> {
                }, ActionStyle.DESTRUCTIVE);
        // text fields in the content, one group on iOS, a login the system fills in
        var user = new TextField();
        user.setPromptText("User name");
        InputTraits.setContentType(user, InputTraits.ContentType.USERNAME);
        var password = new PasswordField();
        password.setPromptText("Password");
        var fields = new VBox(user, password);
        fields.getStyleClass().add("alert-fields");
        var signIn = new DialogPane();
        signIn.setHeaderText("Sample sign-in");
        signIn.setContent(fields);
        signIn.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        var withFields = new MobileRoot();
        withFields.setPrefHeight(300);
        new SceneDialog(signIn).show(withFields, result -> {
        });
        return column(section("Scene dialogs", "SceneDialog"), host, longActions, withFields);
    }

    // Overlays over one another and with a text field for the keyboard. Each opens from a row of a shell's page, so
    // back and the keyboard go through the root. They are a snackbar at the theme's edge or the one picked with
    // -mobile-side, a sheet that opens a dialog and a snackbar over itself, a dialog, a popover (a sheet on a phone), and
    // a side sheet. The rows fit both phones without scrolling.
    static Shell stackedOverlays() {
        var shell = new Shell();
        var snackbar = new ListItem("Snackbar");
        var side = new SegmentedControl("Top", "Bottom");
        snackbar.setTrailing(side);
        snackbar.setOnAction(event -> {
            var shown = undoSnackbar("Item deleted");
            if (side.getSelectedIndex() >= 0) {
                shown.setStyle("-mobile-side: " + (side.getSelectedIndex() == 0 ? "top" : "bottom"));
            }
            shown.show(shell);
        });
        var sheet = new ListItem("Sheet with field");
        sheet.setOnAction(e -> {
            var name = nameField();
            VBox.setMargin(name, new Insets(0, 20, 12, 20));
            var over = new Button("Snackbar");
            over.setOnAction(event -> undoSnackbar("Over the sheet").show(shell));
            var content = new BottomSheet("Sheet with field").message("The keyboard lifts the sheet.");
            content.getChildren().add(name);
            content.buttons(alertButton(shell), over).show(shell);
        });
        var dialog = new ListItem("Dialog with field");
        dialog.setOnAction(event -> {
            var pane = new DialogPane();
            pane.setHeaderText("Dialog with field");
            // in a pane, which takes the dialog's content padding around the field
            pane.setContent(new VBox(nameField()));
            pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            new SceneDialog(pane).show(shell, result -> {
            });
        });
        var bubble = new VBox(8, new Label("A popover"), alertButton(shell));
        bubble.setPadding(new Insets(16));
        var popover = new Popover(bubble);
        var pointed = new ListItem("Popover");
        pointed.setOnAction(event -> popover.show(pointed));
        var sideSheet = new ListItem("Side sheet");
        sideSheet.setOnAction(event -> new SideSheet("Side sheet", new VBox(nameField())).show(shell));
        var rows = new VBox(snackbar, sheet, dialog, pointed, sideSheet);
        shell.addTab("First", Icons.CHECK, new Page("Stacked overlays", rows));
        shell.addTab("Second", Icons.REFRESH, new SamplePage("Second"));
        return shell;
    }

    // opens a dialog over whatever shows the button
    private static Button alertButton(Shell shell) {
        var alert = new Button("Alert");
        alert.setOnAction(event -> SceneDialog.alert(shell, "Alert", "Over what opened it.", ButtonType.OK, ButtonType.CANCEL));
        return alert;
    }

    // the look of the sheets without their overlays, so the snapshots show them
    private static Region sheets() {
        var sheet = new BottomSheet("Bottom sheet")
                .section("Section header")
                .action(Icons.REFRESH, "Action with detail", "Detail", () -> {
                })
                .action(Icons.EDIT, "Action", () -> {
                })
                .action(Icons.CLOSE, "Destructive action", () -> {
                }, ActionStyle.DESTRUCTIVE);
        var actions = new ActionSheet("Action sheet", "Message")
                .action("Action", () -> {
                })
                .action("Destructive action", () -> {
                }, ActionStyle.DESTRUCTIVE);
        var done = new Button("Done");
        var save = new Button("Save");
        save.getStyleClass().add(Styles.ACCENT);
        var edit = new BottomSheet("Edit item")
                .closeAction(() -> {
                })
                .headerAction(done)
                .message("The header holds an action beside the title, the footer the main button.")
                .footer(save);
        return new VBox(16, onGray(sheet), actions, onGray(edit));
    }

    // A white iOS sheet has no visible edges on the white page. A real sheet opens over a dimmed page
    private static Region onGray(BottomSheet sheet) {
        var surface = new StackPane(sheet);
        surface.getStyleClass().addAll(Styles.GROUPED, "sheet-sample");
        surface.getStylesheets().add(SamplerPages.STYLESHEET);
        return surface;
    }

    // a sheet with two detents, a pushed page's standard sheet, a page in a sheet, and a popover, which is a bubble on a
    // tablet and a sheet on a phone
    private static Region detents() {
        var detents = new Button("Sheet with detents");
        detents.setOnAction(event -> detentSheet().show(detents));
        var standard = new Button("Standard sheet");
        standard.setOnAction(event -> {
            var page = new SamplePage("Standard sheet");
            page.setBottomSheet(standardSheet());
            Shell.of(standard).push(page);
        });
        var popover = filtersPopover();
        var pointed = new Button("Popover");
        pointed.setOnAction(event -> popover.show(pointed));
        var paged = new Button("Page in a sheet");
        paged.setOnAction(event -> MobileRoot.of(paged).showSheet(settingsPage()));
        return column(flow(detents, standard, paged, pointed));
    }

    // a page with a page behind a row, which opens in the same sheet
    private static Page settingsPage() {
        var sounds = new ListGroup("Sounds", ListItem.toggle("Vibrate", new SimpleBooleanProperty(true)),
                ListItem.toggle("Mute", new SimpleBooleanProperty()));
        var page = new Page("Settings");
        page.setContent(Page.groupedScrollPane(new VBox(sounds, new ListGroup("Account",
                ListItem.disclosure("Profile", () -> page.getShell().push(new SamplePage("Profile")))))));
        return page;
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
        var sheet = new BottomSheet("Nearby devices").detents(BottomSheet.Detent.height(STANDARD_SHEET_PEEK),
                        BottomSheet.Detent.MEDIUM, BottomSheet.Detent.LARGE)
                .message("12 devices in reach");
        // docked, so a tapped choice moves the check and the sheet stays
        for (int i = 1; i <= 12; i++) {
            sheet.choice("Device " + i, i == 1, () -> {
            });
        }
        return sheet;
    }

    // in a bottom sheet on a phone, as it opens from the bar's button
    static Shell popoverCompact() {
        var shell = new Shell();
        var popover = filtersPopover();
        var filters = new Button("Filters");
        filters.getStyleClass().add(Styles.FLAT);
        filters.setOnAction(event -> popover.show(filters));
        var page = new SamplePage("Modules");
        page.getTopAppBar().getActions().setAll(filters);
        shell.addTab("Modules", MODULE, page);
        shell.addTab("Logs", LOGS, logsPage());
        return opening(shell, () -> popover.show(filters));
    }

    private static Popover filtersPopover() {
        var apply = new Button("Apply");
        var content = new VBox(8, new CheckBox("Only connected"), new CheckBox("Only with problems"), apply);
        content.setPadding(new Insets(16));
        var popover = new Popover(content);
        apply.setOnAction(event -> popover.hide());
        return popover;
    }

    // The look of the snackbar, also with its dismiss action, without its overlay. Within the page's margins, the bar
    // keeps 8 px of its own to the screen's sides on iOS and 16 on Android.
    private static Region snackbars() {
        var snackbar = new Snackbar("Snackbar with action").action("Undo", () -> {
        });
        var dismissible = new Snackbar("Snackbar with dismiss").action("View", () -> {
        });
        dismissible.setDismissActionVisible(true);
        var content = new VBox(snackbar, dismissible);
        content.setPadding(new Insets(0, 8, 0, 8));
        return content;
    }

    // a sheet whose content is the app's own, chips to filter by
    private static Region sheetContent() {
        var open = new Button("Chips in a sheet");
        open.setOnAction(event -> {
            var chips = new FlowPane(8, 8, chip("Unread", true), chip("Starred", false), chip("Shared", true),
                    chip("Archived", false), chip("Drafts", false), chip("Flagged", false));
            chips.setPadding(new Insets(8, 16, 8, 16));
            new BottomSheet("Chips").content(chips).show(open);
        });
        return column(open);
    }

    private static final String PIN_ACTIONS = "Pin frequently used actions so they stay one tap away.";

    // [px] the standard sheet's peek, its handle and title
    private static final double STANDARD_SHEET_PEEK = 96;

    private DialogsPage() {
    }

}
