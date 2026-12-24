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
import us.hebi.mobilefx.sampler.SampleLayouts.RowsPage;

import static us.hebi.mobilefx.sampler.SampleLayouts.LOGS;
import static us.hebi.mobilefx.sampler.SampleLayouts.MODULE;
import static us.hebi.mobilefx.sampler.SampleLayouts.createFilterChip;
import static us.hebi.mobilefx.sampler.SampleLayouts.closeWithPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createFlow;
import static us.hebi.mobilefx.sampler.SampleLayouts.createGroupHeader;
import static us.hebi.mobilefx.sampler.SampleLayouts.createPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createLogsPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createNameField;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;
import static us.hebi.mobilefx.sampler.SampleLayouts.createUndoSnackbar;
import static us.hebi.mobilefx.sampler.Samples.runOnceOpened;

/**
 * Dialogs, sheets, a popover, menus, snackbars, tooltips, and tips. The checks cover dialog layouts, stacked overlays,
 * and the compact popover.
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class DialogsPage {

    static Region create() {
        return createPage(createGroupHeader("Dialogs", "SceneDialog"), createDialogs(),
                createGroupHeader("Sheets", "BottomSheet · ActionSheet"), createSheets(),
                createGroupHeader("Detents and popover", "BottomSheet · Popover"), createSheetButtons(),
                createGroupHeader("Menus", "MenuButton"), MenusPage.createMenus(),
                createGroupHeader("Context menu", "ContextMenu · Menus"), MenusPage.createContextMenu(),
                createGroupHeader("Snackbars", "Snackbar"), createSnackbars(),
                createGroupHeader("Tooltips and tips", "Tooltip · Tip"), createTooltips(),
                createGroupHeader("Custom content in a sheet", "BottomSheet"), createSheetContent());
    }

    // A tooltip, three rich tooltips, and a tip. A long press on a button shows the tooltip, and the action of a rich
    // tooltip puts its title into the "Last action" row. The first rich tooltip has the default look. The second one is
    // shown below the button if there is no room above, and the third one has a caret. The snapshots show the one with
    // the caret, which covers the rows above the button. The tip is shown by a button, up to three times or until the
    // user taps the action.
    private static Region createTooltips() {
        var last = new ListItem();
        last.setTitle("Last action");
        last.setValue("None");

        var below = new Button("Hold at the top edge");
        below.setTooltip(createRichTooltip("Below its button", "A card that does not fit above its button shows below it.", last));
        var withTooltip = new Button("Hold for a tooltip");
        withTooltip.setTooltip(new Tooltip("A tooltip"));
        // the look of a tooltip without the window, so it is visible in the snapshots
        var tooltip = new Label("A tooltip");
        tooltip.getStyleClass().add("tooltip");

        var withAction = new Button("Hold for a rich tooltip");
        withAction.setTooltip(createRichTooltip("Save for later", PIN_ACTIONS, last));

        var withCaret = new Button("Hold for one with a caret");
        var caret = createRichTooltip("Points at its button", PIN_ACTIONS, last);
        caret.setCaretVisible(true);
        withCaret.setTooltip(caret);
        withCaret.setId(Samples.OPEN);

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
        return createColumn(withTooltip, createFlow(tooltip), withAction, below, showTip, shown, last, withCaret);
    }

    private static RichTooltip createRichTooltip(String title, String text, ListItem last) {
        var tip = new RichTooltip(title, text);
        tip.setActionText("Learn more");
        tip.setOnAction(event -> last.setValue(title));
        return tip;
    }

    private static Region createDialogs() {
        // The look of a dialog without the window, so it is visible in the snapshots. It is a destructive alert without
        // a preferred action.
        // The DialogPane of JavaFX has no content bias, so a parent sizes it with prefHeight(-1). Outside of a Dialog,
        // layoutChildren then makes it taller than the space that it got.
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
            // shown in the scene like on a phone, which has no windows
            closeWithPage(update, SceneDialog.show(update, dialog, result -> {
            }));
        });
        // a standard Alert, also shown in the scene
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
        secure.setOnAction(event -> closeWithPage(secure, SceneDialog.promptPassword(secure, "Secure prompt", "Password",
                text -> Sampler.log("sampler: signed in"))));
        var message = new Button("Message");
        message.setOnAction(event -> closeWithPage(message, SceneDialog.alert(message, "Message", "Saved",
                result -> Sampler.log("sampler: dismissed with " + result))));
        return createColumn(pane, createFlow(update, alert, delete, rename, secure, message));
    }

    // Dialogs in separate roots, so each one shows in place of the sample with a scrim. One is plain, one has two
    // actions that do not fit side by side, and one has text fields.
    static Region createDialogLayouts() {
        var host = new MobileRoot();
        host.setPrefHeight(300);
        SceneDialog.alert(host, "SceneDialog", "In the scene over a scrim, instead of a window.", ButtonType.OK, ButtonType.CANCEL);
        // two actions that do not fit side by side, which stack on iOS
        var longActions = new MobileRoot();
        longActions.setPrefHeight(300);
        SceneDialog.confirm(longActions, "Long actions", "These two buttons do not fit side by side.", "Delete all downloaded files",
                null, () -> {
                }, ActionStyle.DESTRUCTIVE);
        // text fields as the content, which are a single group on iOS. The system can fill in the login.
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
        return createColumn(createSectionTitle("Scene dialogs", "SceneDialog"), host, longActions, withFields);
    }

    // Overlays above each other, and with a text field for the keyboard. Each one opens from a row on a page of the
    // shell, so the back action and the keyboard go through the root. The rows fit on both phones without scrolling:
    // - a snackbar at the default edge of the theme, or at the edge picked with -mobile-snackbar-side
    // - a sheet that opens a dialog and a snackbar above itself
    // - a dialog, a popover (a sheet on a phone), and a side sheet
    static Shell createStackedOverlays() {
        var shell = new Shell();
        var snackbar = new ListItem("Snackbar");
        var side = new SegmentedControl("Top", "Bottom");
        snackbar.setTrailing(side);
        snackbar.setOnAction(event -> {
            var shown = createUndoSnackbar("Item deleted");
            if (side.getSelectedIndex() >= 0) {
                shown.setStyle("-mobile-snackbar-side: " + (side.getSelectedIndex() == 0 ? "top" : "bottom"));
            }
            shown.show(shell);
        });
        var sheet = new ListItem("Sheet with field");
        sheet.setOnAction(e -> {
            var name = createNameField();
            VBox.setMargin(name, new Insets(0, 20, 12, 20));
            var over = new Button("Snackbar");
            over.setOnAction(event -> createUndoSnackbar("Over the sheet").show(shell));
            var content = new BottomSheet("Sheet with field").addMessage("The keyboard lifts the sheet.");
            content.getChildren().add(name);
            content.addButtons(createAlertButton(shell), over).show(shell);
        });
        var dialog = new ListItem("Dialog with field");
        dialog.setOnAction(event -> {
            var pane = new DialogPane();
            pane.setHeaderText("Dialog with field");
            // in a pane, which gets the content padding of the dialog around the field
            pane.setContent(new VBox(createNameField()));
            pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            new SceneDialog(pane).show(shell, result -> {
            });
        });
        var bubble = new VBox(8, new Label("A popover"), createAlertButton(shell));
        bubble.setPadding(new Insets(16));
        var popover = new Popover(bubble);
        var pointed = new ListItem("Popover");
        pointed.setOnAction(event -> popover.show(pointed));
        var sideSheet = new ListItem("Side sheet");
        sideSheet.setOnAction(event -> new SideSheet("Side sheet", new VBox(createNameField())).show(shell));
        var rows = new VBox(snackbar, sheet, dialog, pointed, sideSheet);
        shell.addTab("First", Icons.CHECK, new Page("Stacked overlays", rows));
        shell.addTab("Second", Icons.REFRESH, new RowsPage("Second"));
        return shell;
    }

    // opens a dialog above the overlay that contains the button
    private static Button createAlertButton(Shell shell) {
        var alert = new Button("Alert");
        alert.setOnAction(event -> SceneDialog.alert(shell, "Alert", "This alert is above the overlay that opened it.", ButtonType.OK, ButtonType.CANCEL));
        return alert;
    }

    // the look of the sheets without the overlays, so they are visible in the snapshots
    private static Region createSheets() {
        var sheet = new BottomSheet("Bottom sheet")
                .addSection("Section header")
                .addAction(Icons.REFRESH, "Action with detail", "Detail", () -> {
                })
                .addAction(Icons.EDIT, "Action", () -> {
                })
                .addAction(Icons.CLOSE, "Destructive action", () -> {
                }, ActionStyle.DESTRUCTIVE);
        var actions = new ActionSheet("Action sheet", "Message")
                .addAction("Action", () -> {
                })
                .addAction("Destructive action", () -> {
                }, ActionStyle.DESTRUCTIVE);
        var done = new Button("Done");
        var save = new Button("Save");
        save.getStyleClass().add(Styles.ACCENT);
        var edit = new BottomSheet("Edit item")
                .setCloseAction(() -> {
                })
                .setHeaderAction(done)
                .addMessage("The header has an action beside the title, and the footer has the main button.")
                .setFooter(save);
        return new VBox(16, placeOnGray(sheet), actions, placeOnGray(edit));
    }

    // A white iOS sheet has no visible edges on the white page. A real sheet opens above a dimmed page.
    private static Region placeOnGray(BottomSheet sheet) {
        var surface = new StackPane(sheet);
        surface.getStyleClass().addAll(Styles.GROUPED, "sheet-sample");
        surface.getStylesheets().add(SampleLayouts.STYLESHEET);
        return surface;
    }

    // buttons for a sheet with two detents, a page with a standard sheet, a page in a sheet, and a popover, which is a
    // bubble on a tablet and a sheet on a phone
    private static Region createSheetButtons() {
        var detents = new Button("Sheet with detents");
        detents.setOnAction(event -> createDetentSheet().show(detents));
        var standard = new Button("Standard sheet");
        standard.setOnAction(event -> {
            var page = new RowsPage("Standard sheet");
            page.setBottomSheet(createStandardSheet());
            Shell.of(standard).push(page);
        });
        var popover = createFiltersPopover();
        var pointed = new Button("Popover");
        pointed.setOnAction(event -> popover.show(pointed));
        var paged = new Button("Page in a sheet");
        paged.setOnAction(event -> MobileRoot.of(paged).showSheet(createSettingsPage()));
        return createColumn(createFlow(detents, standard, paged, pointed));
    }

    // a page with a row that opens another page in the same sheet
    private static Page createSettingsPage() {
        var sounds = new ListGroup("Sounds", ListItem.toggle("Vibrate", new SimpleBooleanProperty(true)),
                ListItem.toggle("Mute", new SimpleBooleanProperty()));
        var page = new Page("Settings");
        page.setContent(Page.createGroupedScrollPane(new VBox(sounds, new ListGroup("Account",
                ListItem.disclosure("Profile", () -> page.getShell().push(new RowsPage("Profile")))))));
        return page;
    }

    // a sheet with a medium and a large detent that opens at the medium one
    private static BottomSheet createDetentSheet() {
        var sheet = new BottomSheet("Sheet with detents").setDetents(BottomSheet.Detent.MEDIUM, BottomSheet.Detent.LARGE)
                .addMessage("Drag up for the whole list, which scrolls from there.");
        for (int i = 1; i <= 16; i++) {
            sheet.addChoice("Item " + i, i == 1, () -> {
            });
        }
        // the button stays at the bottom of the screen at both detents and while the list scrolls
        var done = new Button("Done");
        done.getStyleClass().add(Styles.ACCENT);
        done.setOnAction(event -> sheet.hide());
        return sheet.setFooter(done);
    }

    // The standard sheet of a page. It peeks out at the bottom of the page and can be dragged up to a medium and a
    // large detent.
    private static BottomSheet createStandardSheet() {
        var sheet = new BottomSheet("Nearby devices").setDetents(BottomSheet.Detent.height(STANDARD_SHEET_PEEK),
                        BottomSheet.Detent.MEDIUM, BottomSheet.Detent.LARGE)
                .addMessage("12 devices in reach");
        // a docked sheet stays open, so a tap only moves the check mark
        for (int i = 1; i <= 12; i++) {
            sheet.addChoice("Device " + i, i == 1, () -> {
            });
        }
        return sheet;
    }

    // a popover that opens from a button in the top bar. On a phone it is shown as a bottom sheet.
    static Shell createCompactPopover() {
        var shell = new Shell();
        var popover = createFiltersPopover();
        var filters = new Button("Filters");
        filters.getStyleClass().add(Styles.FLAT);
        filters.setOnAction(event -> popover.show(filters));
        var page = new RowsPage("Modules");
        page.getTopAppBar().getActions().setAll(filters);
        shell.addTab("Modules", MODULE, page);
        shell.addTab("Logs", LOGS, createLogsPage());
        return runOnceOpened(shell, () -> popover.show(filters));
    }

    private static Popover createFiltersPopover() {
        var apply = new Button("Apply");
        var content = new VBox(8, new CheckBox("Only connected"), new CheckBox("Only with problems"), apply);
        content.setPadding(new Insets(16));
        var popover = new Popover(content);
        apply.setOnAction(event -> popover.hide());
        return popover;
    }

    // The look of the snackbar without the overlay, once with a dismiss action. The bar already keeps a distance to the
    // sides of the screen, 8 px on iOS and 16 px on Android, in addition to the padding of the page.
    private static Region createSnackbars() {
        var snackbar = new Snackbar("Snackbar with action").setAction("Undo", () -> {
        });
        var dismissible = new Snackbar("Snackbar with dismiss").setAction("View", () -> {
        });
        dismissible.setDismissActionVisible(true);
        var content = new VBox(snackbar, dismissible);
        content.setPadding(new Insets(0, 8, 0, 8));
        return content;
    }

    // a sheet with custom content, here chips for a filter
    private static Region createSheetContent() {
        var open = new Button("Chips in a sheet");
        open.setOnAction(event -> {
            var chips = new FlowPane(8, 8, createFilterChip("Unread", true), createFilterChip("Starred", false), createFilterChip("Shared", true),
                    createFilterChip("Archived", false), createFilterChip("Drafts", false), createFilterChip("Flagged", false));
            chips.setPadding(new Insets(8, 16, 8, 16));
            new BottomSheet("Chips").add(chips).show(open);
        });
        return createColumn(open);
    }

    private static final String PIN_ACTIONS = "Pin frequently used actions so they stay one tap away.";

    // [px] the visible part of the standard sheet at the bottom, with the handle and the title
    private static final double STANDARD_SHEET_PEEK = 96;

    private DialogsPage() {
    }

}
