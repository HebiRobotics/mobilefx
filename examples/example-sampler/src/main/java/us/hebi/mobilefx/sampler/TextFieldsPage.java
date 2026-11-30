package us.hebi.mobilefx.sampler;

import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.FormField;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.InputMasks;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.OneTimeCodeField;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;

import java.util.List;
import java.util.stream.IntStream;

import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.joined;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Text fields and forms, and the input masks of a payment
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class TextFieldsPage {

    static Region create() {
        return joined(new ListSection("Text fields"), textInput(), new ListSection("Forms"), forms());
    }

    private static Region textInput() {
        var prompt = new TextField();
        prompt.setPromptText("Prompt text");
        // with text, so Android's floating label sits on the outline
        var labeled = new TextField("Labeled");
        labeled.setPromptText("Label");
        var disabled = new TextField("Disabled");
        disabled.setDisable(true);
        var password = new PasswordField();
        password.setText("secret");
        var area = new TextArea("Text area\nwith two lines");
        area.setPrefRowCount(3);
        var query = new SearchBar();
        query.setText("Query");
        // last, so the rows above stay where the phone scripts find them
        var readOnly = new TextField("Read-only field");
        readOnly.setEditable(false);
        var readOnlyArea = new TextArea("Read-only text area\nwith three lines");
        readOnlyArea.setEditable(false);
        readOnlyArea.setPrefRowCount(3);
        // Compose's slots inside the outline, after the rows above too
        var search = new FormField("Search", "");
        search.setLeadingIcon(Icons.SEARCH);
        var clearable = new FormField("Clearable", "Text");
        var clear = new IconButton(Icons.CLOSE, () -> clearable.setText(""));
        Nodes.bindShown(clear, clearable.textProperty().isNotEmpty());
        clearable.setTrailing(clear);
        var price = new FormField("Prefix", "12.50");
        price.setPrefix("$");
        var weight = new FormField("Suffix", "3.5");
        weight.setSuffix("kg");
        var description = new FormField("With supporting text", "Text");
        description.setSupportingText("Supporting text");
        description.setMaxLength(20);
        var secret = FormField.secure();
        secret.setLabel("Password");
        secret.setText("secret");
        // after the rows above too
        var code = new OneTimeCodeField();
        code.setAccessibleText("Verification code");
        code.setOnComplete(event -> code.setInvalid(code.getCode().equals("000000")));
        var serial = new FormField("Pattern mask", "11870042");
        InputMasks.install(serial.getField(), InputMasks.pattern("####-####"));
        var phone = new FormField("Phone mask", "+41 79 123 45 67");
        InputMasks.install(phone.getField(), InputMasks.phone());
        // a form whose return key moves on to the next field, after the rows above too, with a name in words and a
        // login the system fills in
        var formName = new FormField("Name", "");
        InputTraits.setContentType(formName.getField(), InputTraits.ContentType.NAME);
        InputTraits.setCapitalization(formName.getField(), InputTraits.Capitalization.WORDS);
        InputTraits.setAutocorrect(formName.getField(), false);
        InputTraits.setReturnKey(formName.getField(), InputTraits.ReturnKey.NEXT);
        var formEmail = new FormField("Email", "");
        InputTraits.setKeyboard(formEmail.getField(), InputTraits.Keys.EMAIL);
        InputTraits.setReturnKey(formEmail.getField(), InputTraits.ReturnKey.NEXT);
        InputTraits.setContentType(formEmail.getField(), InputTraits.ContentType.USERNAME);
        var formPassword = FormField.secure();
        formPassword.setLabel("Password");
        InputTraits.setReturnKey(formPassword.getField(), InputTraits.ReturnKey.DONE);
        // a chat composer, after the rows above too
        var composer = new TextArea("Growing text area\nwith two lines");
        composer.setWrapText(true);
        composer.setPrefRowCount(1);
        InputTraits.setMaxRows(composer, 4);
        return column(
                section("Fields", "TextField"), new TextField("Text"), prompt, labeled, disabled,
                section("Passwords", "PasswordField"), password,
                section("Text areas", "TextArea"), area,
                section("Search bars", "SearchBar"), new SearchBar(), query,
                section("Read only", "TextField · TextArea"), readOnly, readOnlyArea,
                section("Icons, prefix and suffix", "FormField"), search, clearable, price, weight, description, secret,
                section("One-time code, 000000 is wrong", "OneTimeCodeField"), code,
                section("Input masks", "InputMasks"), serial, phone,
                section("Return keys: Next, Next, Done", "InputTraits"), formName, formEmail, formPassword,
                section("Growing text area", "TextArea"), composer);
    }

    // the masks of a payment's fields, a card number that switches to American Express' groups and an IBAN, and a phone
    static Region inputMasks() {
        var card = new FormField("Card number", "");
        InputMasks.install(card.getField(), InputMasks.card());
        var iban = new FormField("IBAN", "DE89370400440532013000");
        InputMasks.install(iban.getField(), InputMasks.iban());
        var phone = new FormField("Phone", "+41 79 123 45 67");
        InputMasks.install(phone.getField(), InputMasks.phone());
        return column(section("Card, IBAN and phone", "InputMasks"), card, iban, phone);
    }

    // A tall text view in a scrolling page: a field at the page's top, where the edit menu has no room above
    // it, and a 600 pt area, whose Select All with the keyboard up has room neither above nor below
    static Region editMenu() {
        var area = new TextArea(String.join("\n", IntStream.rangeClosed(1, 60).mapToObj(i -> "Text line " + i).toList()));
        area.setMinHeight(600);
        area.setMaxHeight(600);
        return column(new TextField("Text field"), area);
    }

    private static Region forms() {
        var field = new FormField("Address", "10.0.0.");
        field.setProblem("Not an IP address");
        // Compose's filled TextField on Android, iOS's one field; last, so the rows above stay where they are
        var filledName = new TextField("Text");
        filledName.setPromptText("Label");
        var filledEmail = new TextField();
        filledEmail.setPromptText("Email");
        var filledPassword = new PasswordField();
        filledPassword.setPromptText("Password");
        for (TextField filled : List.of(filledName, filledEmail, filledPassword)) {
            filled.getStyleClass().add(Styles.FILLED);
        }
        // example text in the empty field, as Compose's placeholder, after the rows above too
        var address = new FormField("Address", "");
        address.setPromptText("10.0.0.1");
        var name = new FormField("Name", "");
        name.setPromptText("Example text");
        var notes = FormField.multiline();
        notes.setLabel("Notes");
        notes.setText("A note\nover two lines");
        notes.setSupportingText("Grows up to four lines");
        notes.setMaxLength(200);
        notes.setMaxRows(4);
        // the prefix on the first line, the icon in the middle
        var steps = FormField.multiline();
        steps.setLabel("Steps");
        steps.setLeadingIcon(Icons.EDIT);
        steps.setPrefix("1.");
        steps.setText("Home the arm\nPick the part\nPlace it");
        steps.setMaxRows(3);
        // three rows when empty, growing without a limit
        var comment = FormField.multiline();
        comment.setLabel("Comment");
        comment.setMinRows(3);
        // the keyboard's Send posts it instead of a new line
        InputTraits.setReturnKey(comment.getField(), InputTraits.ReturnKey.SEND);
        comment.setOnAction(event -> {
            if (comment.getText().isBlank()) {
                return;
            }
            Sampler.log("sampler: comment sent " + comment.getText().length() + " chars");
            Snackbar.show(comment, "Comment sent");
            comment.setText("");
        });
        return column(section("Form fields", "FormField"), new FormField("Name", "Alex"), field,
                section("Filled fields", "TextField"), filledName, filledEmail, filledPassword,
                section("Placeholders", "FormField"), address, name,
                section("Multiline", "FormField"), notes, steps, comment);
    }

    private TextFieldsPage() {
    }

}
