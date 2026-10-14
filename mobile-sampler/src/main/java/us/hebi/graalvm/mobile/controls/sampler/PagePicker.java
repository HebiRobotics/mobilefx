package us.hebi.graalvm.mobile.controls.sampler;

import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import us.hebi.graalvm.mobile.controls.sampler.SamplerPages.SamplerPage;

/**
 * The phone sampler's page picker: a choice box of the pages, each group below its title
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
final class PagePicker {

    /**
     * @return a box whose items are the pages and, before each group, a separator that shows the group's name,
     * from the second group on after a menu's group line
     */
    static ChoiceBox<Object> create() {
        var picker = new ChoiceBox<>();
        String group = null;
        for (SamplerPage page : SamplerPages.all()) {
            if (!page.getGroup().equals(group)) {
                if (group != null) {
                    picker.getItems().add(new Separator());
                }
                group = page.getGroup();
                picker.getItems().add(title(group));
            }
            picker.getItems().add(page);
        }
        return picker;
    }

    /**
     * @param index among the pages, without the titles
     */
    static SamplerPage page(ChoiceBox<Object> picker, int index) {
        return picker.getItems().stream().filter(SamplerPage.class::isInstance).map(SamplerPage.class::cast)
                .skip(index).findFirst().orElseThrow();
    }

    // a ChoiceBox's item cannot be a MenuItem, the themes draw the label as a menu's section title
    private static SeparatorMenuItem title(String group) {
        var label = new Label(group);
        label.getStyleClass().add("title");
        var title = new SeparatorMenuItem();
        title.setContent(label);
        return title;
    }

    private PagePicker() {
    }

}
