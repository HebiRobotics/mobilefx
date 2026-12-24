package us.hebi.mobilefx.sampler;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SceneDialog;
import us.hebi.mobilefx.controls.Shell;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static us.hebi.mobilefx.sampler.SampleLayouts.closeWithPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createNameField;
import static us.hebi.mobilefx.sampler.SampleLayouts.createReadingRow;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;
import static us.hebi.mobilefx.sampler.SampleLayouts.createShell;

/**
 * The interactive on-screen keyboard with the Done strip, the globe, and a held key. The checks cover a fixed page that
 * moves up for the keyboard, and whether the focus and the keyboard stay when a dialog opens or a tab changes.
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class KeyboardPage {

    static Region create() {
        var keys = new ChoiceBox<>(FXCollections.observableArrayList(
                Arrays.stream(KeyboardType.values()).filter(value -> value != KeyboardType.NONE).toList()));
        keys.setValue(KeyboardType.TEXT);
        var returnKey = new ChoiceBox<>(FXCollections.observableArrayList(ReturnKey.values()));
        returnKey.setValue(ReturnKey.DEFAULT);
        var typed = createReadingRow("Typed", "");
        var text = new StringBuilder();
        var live = OnScreenKeyboardLooksPage.createKeyboard(KeyboardType.TEXT);
        live.keyboardTypeProperty().bind(keys.valueProperty());
        live.returnKeyProperty().bind(returnKey.valueProperty());
        live.setOnType(key -> typed.setValue(text.append(key).toString()));
        live.setOnDelete(() -> typed.setValue(text.delete(Math.max(0, text.length() - 1), text.length()).toString()));
        live.setOnReturn(() -> typed.setValue(text.delete(0, text.length()).toString()));

        var nodes = new ArrayList<Node>(List.of(
                createSectionTitle("Layout and return key", "OnScreenKeyboard"),
                ListItem.control("Keys", keys),
                ListItem.control("Return key", returnKey),
                typed,
                live));
        nodes.addAll(OnScreenKeyboardLooksPage.createLooks());
        return createColumn(nodes.toArray(Node[]::new));
    }

    // Two fields that keep the focus and the keyboard while the user taps the button that opens the dialog, a tab, or
    // an empty area of a tab
    static Region createFocusChecks() {
        var field = new TextField();
        field.setPromptText("Focus, then open the dialog");
        var dialog = new Button("Open a dialog");
        dialog.setOnAction(event -> closeWithPage(dialog, SceneDialog.confirm(dialog, "A dialog", "Over a focused field.",
                () -> Sampler.log("sampler: confirmed"))));
        var tabsField = new TextField();
        tabsField.setPromptText("Focus, then tap a tab");
        var tabs = new TabPane(new Tab("First", new Label("The first tab")), new Tab("Second", new Label("The second tab")),
                new Tab("Third"));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.setPrefHeight(120);
        return createColumn(createSectionTitle("Dialog over the keyboard"), field, dialog, createSectionTitle("Tabs beside a focused field"), tabsField, tabs);
    }

    // A page that cannot scroll. If the keyboard covers the focused field, Android moves the whole page up including
    // the bars, and UIKit leaves it in place. The first field (Name) stays above the keyboard on both phones. The
    // second field (Note) is covered, on the iPhone because of the margin above Name, and on the Galaxy S20 because of
    // the space above Note.
    // On the S20 the bottom of Note is above the tab bar, and Name stays below the status bar when the page moves up by
    // the overlap. The distance from Name to Note can therefore be at most 434 dp, which is the 458 of the S20 minus
    // the status bar.
    // The rows open a sheet and a dialog above the focused field. The field gets the focus back when they close, but on
    // Android the keyboard stays down.
    static Shell createKeyboardPan() {
        var name = createNameField();
        VBox.setMargin(name, new Insets(32, 16, 16, 16));
        var note = new TextField();
        note.setPromptText("Note");
        VBox.setMargin(note, new Insets(16));
        var sheet = new ListItem("Sheet", "Over the focused field");
        var dialog = new ListItem("Dialog", "Over the focused field");
        var space = new Region();
        space.setMinHeight(125);
        var rows = new VBox(name, sheet, dialog, space, note);
        var shell = createShell(new Page("Keyboard pan", rows));
        sheet.setOnAction(event -> new BottomSheet("Sheet").addMessage("The field has the focus back when it closes.").show(shell));
        dialog.setOnAction(event -> SceneDialog.alert(shell, "Dialog", "The field has the focus back when it closes."));
        return shell;
    }

    private KeyboardPage() {
    }

}
