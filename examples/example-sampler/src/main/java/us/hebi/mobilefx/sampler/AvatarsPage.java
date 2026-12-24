package us.hebi.mobilefx.sampler;

import javafx.geometry.Pos;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.AvatarGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Tag;

import static us.hebi.mobilefx.sampler.SampleLayouts.createAvatar;
import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createGroupHeader;
import static us.hebi.mobilefx.sampler.SampleLayouts.createPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;

/**
 * Avatars, an avatar group, and status tags in rows
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class AvatarsPage {

    static Region create() {
        return createPage(createGroupHeader("Avatars"), createAvatars(), createGroupHeader("Tags in rows"), createTagRows());
    }

    // rows with status tags at the end: OK with a warning, an error, and one that is switched off
    private static Region createTagRows() {
        var shoulder = new ListItem("Row", "OK and warning tags");
        shoulder.setTrailing(new HBox(6, new Tag(Tag.Kind.OK, "OK"), new Tag(Tag.Kind.WARNING, "40 °C")));
        var elbow = new ListItem("Row", "Error tag");
        elbow.setTrailing(new Tag(Tag.Kind.ERROR, "ERR"));
        var wrist = new ListItem("Row", "Muted tag");
        wrist.setTrailing(new Tag(Tag.Kind.MUTED, "OFF"));
        var content = new VBox(shoulder, elbow, wrist);
        return content;
    }

    // The robots and actuators of a lab with pictures, and a new robot with initials. The sections show the sizes, an
    // avatar in a list row, and a group with more robots than it shows.
    private static Region createAvatars() {
        var small = createAvatar("Tready");
        small.setSize(Avatar.Size.SMALL);
        var large = createAvatar("Rosie");
        large.setSize(Avatar.Size.LARGE);
        var initials = new Avatar("Mobile Base");
        initials.setColorByName(true);
        initials.setSize(Avatar.Size.LARGE);
        var sizes = new HBox(16, small, createAvatar("Maggie"), large, initials);
        sizes.setAlignment(Pos.CENTER_LEFT);
        var actuators = new HBox(16);
        for (String name : SamplePhotos.ACTUATORS) {
            actuators.getChildren().add(createAvatar(name));
        }
        var robot = new ListItem("Treadward", "Avatar in a row");
        robot.setAccessory(ListItem.Accessory.DISCLOSURE);
        robot.setLeading(createAvatar("Treadward"));
        var group = new AvatarGroup(SamplePhotos.getCaptions().stream().map(SampleLayouts::createAvatar).toArray(Avatar[]::new));
        return createColumn(
                createSectionTitle("Sizes and initials", "Avatar"), sizes,
                createSectionTitle("Actuators", "Avatar"), actuators,
                createSectionTitle("In a list row", "Avatar"), robot,
                createSectionTitle("Avatar group", "AvatarGroup"), group);
    }

    private AvatarsPage() {
    }

}
